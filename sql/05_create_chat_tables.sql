-- ============================================================
-- 粤乡农品长期聊天基础表
-- 适用数据库：yxnp（正式库）；MySQL 5.7.33；InnoDB；utf8mb4
-- 说明：
--   1. 本脚本只新增三张聊天核心表，不修改旧 consult_message 表及旧咨询数据。
--   2. 本脚本只允许复核后由有权限人员在数据库执行；第十一阶段第1项未执行本脚本。
--   3. 普通会话使用 user_low_id / user_high_id 归一化后唯一。
--   4. 平台客服会话以 support_user_id 唯一；该会话的管理员侧共用一个成员和阅读位置。
--   5. 商品卡片字段为发送时商品快照，不依赖商品后续是否下架或删除。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp`;

-- ------------------------------------------------------------
-- 1. 会话表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `chat_conversation` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '会话ID，主键',
  `conversation_type` TINYINT NOT NULL COMMENT '会话类型：1-农户与采购商普通会话，2-平台客服会话',
  `user_low_id` BIGINT DEFAULT NULL COMMENT '普通会话双方中较小的用户ID；平台客服会话为空',
  `user_high_id` BIGINT DEFAULT NULL COMMENT '普通会话双方中较大的用户ID；平台客服会话为空',
  `support_user_id` BIGINT DEFAULT NULL COMMENT '平台客服会话所属的农户或采购商用户ID；普通会话为空',
  `last_message_time` DATETIME DEFAULT NULL COMMENT '最新消息时间，尚无消息时为空',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_conversation_normal` (`user_low_id`, `user_high_id`),
  UNIQUE KEY `uk_chat_conversation_support` (`support_user_id`),
  KEY `idx_chat_conversation_last_time` (`last_message_time`),
  CONSTRAINT `fk_chat_conversation_low_user`
    FOREIGN KEY (`user_low_id`) REFERENCES `sys_user` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_conversation_high_user`
    FOREIGN KEY (`user_high_id`) REFERENCES `sys_user` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_conversation_support_user`
    FOREIGN KEY (`support_user_id`) REFERENCES `sys_user` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='聊天会话表（普通会话与平台客服会话）';

-- ------------------------------------------------------------
-- 2. 聊天消息表
--    管理员客服回复的 sender_id 必须是当前登录管理员真实用户ID；
--    sender_role 保存发送时角色快照（1农户、2采购商、3管理员）。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `chat_message` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '消息ID，主键',
  `conversation_id` BIGINT NOT NULL COMMENT '所属聊天会话ID',
  `sender_id` BIGINT NOT NULL COMMENT '实际发送者用户ID；管理员客服回复时保存实际操作管理员ID，不接受客户端指定',
  `sender_role` TINYINT NOT NULL COMMENT '发送时角色快照：1-农户，2-采购商，3-管理员',
  `message_type` VARCHAR(20) NOT NULL DEFAULT 'TEXT' COMMENT '消息类型：TEXT-普通文本，PRODUCT_CARD-商品卡片（兼容旧值SUPPLY_CARD）',
  `content` TEXT NULL COMMENT '消息文本内容；商品卡片消息可以为空',
  `supply_info_id` BIGINT DEFAULT NULL COMMENT '关联供应信息ID，仅作历史关联；商品下架或删除后快照仍保留',
  `supply_name` VARCHAR(100) DEFAULT NULL COMMENT '商品快照：商品名称',
  `supply_image_url` VARCHAR(255) DEFAULT NULL COMMENT '商品快照：图片路径',
  `supply_price` DECIMAL(10,2) DEFAULT NULL COMMENT '商品快照：价格',
  `supply_unit` VARCHAR(20) DEFAULT NULL COMMENT '商品快照：计量单位',
  `supply_origin` VARCHAR(100) DEFAULT NULL COMMENT '商品快照：产地',
  `supply_category_name` VARCHAR(50) DEFAULT NULL COMMENT '商品快照：分类名称',
  `supply_description` TEXT NULL COMMENT '商品快照：必要的商品详情',
  `legacy_consult_message_id` BIGINT DEFAULT NULL COMMENT '旧咨询记录ID；仅迁移数据使用，便于核对旧记录与新消息',
  `legacy_message_kind` VARCHAR(16) DEFAULT NULL COMMENT '旧咨询迁移消息类型：INITIAL-旧咨询首条消息，REPLY-旧农户回复；非迁移消息为空',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_message_legacy` (`legacy_consult_message_id`, `legacy_message_kind`),
  KEY `idx_chat_message_conversation` (`conversation_id`, `id`),
  KEY `idx_chat_message_sender` (`sender_id`),
  KEY `idx_chat_message_supply` (`supply_info_id`),
  CONSTRAINT `fk_chat_message_conversation`
    FOREIGN KEY (`conversation_id`) REFERENCES `chat_conversation` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_message_sender`
    FOREIGN KEY (`sender_id`) REFERENCES `sys_user` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_message_supply`
    FOREIGN KEY (`supply_info_id`) REFERENCES `supply_info` (`id`)
    ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='聊天消息表（文本消息与商品卡片快照）';

-- ------------------------------------------------------------
-- 3. 会话成员及阅读位置表
--    普通会话：双方各一条 member_type=1 的成员记录。
--    平台客服会话：该用户一条 member_type=1；管理员侧只有一条
--    member_key='ADMIN_SUPPORT'、member_type=2、user_id=NULL 的共享记录，
--    所有管理员共用该行作为客服侧已读位置，不因管理员不同而分开。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `chat_conversation_member` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '会话成员记录ID，主键',
  `conversation_id` BIGINT NOT NULL COMMENT '会话ID',
  `member_key` VARCHAR(64) NOT NULL COMMENT '会话内成员唯一键：USER:<用户ID> 或 ADMIN_SUPPORT',
  `member_type` TINYINT NOT NULL COMMENT '成员类型：1-普通用户成员，2-管理员客服共享成员',
  `user_id` BIGINT DEFAULT NULL COMMENT '普通用户成员的用户ID；管理员共享成员为空',
  `last_read_message_id` BIGINT DEFAULT NULL COMMENT '该成员最后已读消息ID',
  `last_read_time` DATETIME DEFAULT NULL COMMENT '最后阅读时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_member_conversation_key` (`conversation_id`, `member_key`),
  KEY `idx_chat_member_user` (`user_id`, `conversation_id`),
  KEY `idx_chat_member_last_read` (`last_read_message_id`),
  CONSTRAINT `fk_chat_member_conversation`
    FOREIGN KEY (`conversation_id`) REFERENCES `chat_conversation` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_member_user`
    FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
    ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_member_last_read`
    FOREIGN KEY (`last_read_message_id`) REFERENCES `chat_message` (`id`)
    ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='聊天会话成员与最后已读位置表';
