-- ============================================================
-- 粤乡农品农产品供需对接管理系统
-- 文件：sql/02_create_tables.sql
-- 用途：仅在独立 MySQL 测试库 yxnp_order_test 中创建 7 张测试表（结构等值复制自 sql/02_create_tables.sql）
-- 依赖：yxnp_order_test 已由管理员创建并完成最小权限授权；原始 sql/02_create_tables.sql 未修改
-- 目标数据库：yxnp_order_test（仅测试库）；MySQL 5.7.33；InnoDB；utf8mb4；utf8mb4_general_ci
-- 说明：
--   1. 所有表均使用 CREATE TABLE IF NOT EXISTS，不删除、不修改已存在表。
--   2. 金额字段统一使用 DECIMAL，不使用 FLOAT/DOUBLE。
--   3. 不使用 MySQL 8 专属语法和 utf8mb4_0900_* 排序规则。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp_order_test`;

-- ------------------------------------------------------------
-- 1. 系统用户表：保存农户、采购商、管理员三类账号
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户ID，主键',
  `username` VARCHAR(50) NOT NULL COMMENT '登录账号，必须唯一',
  `password` VARCHAR(100) NOT NULL COMMENT '登录密码的 BCrypt 哈希，禁止保存明文密码',
  `real_name` VARCHAR(50) NOT NULL COMMENT '真实姓名或联系人姓名',
  `role` TINYINT NOT NULL COMMENT '角色：1-农户，2-采购商，3-管理员',
  `phone` VARCHAR(20) DEFAULT NULL COMMENT '联系电话',
  `email` VARCHAR(100) DEFAULT NULL COMMENT '电子邮箱',
  `avatar` VARCHAR(255) DEFAULT NULL COMMENT '头像图片路径，仅保存路径',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '账号状态：1-启用，0-禁用',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  KEY `idx_sys_user_role_status` (`role`, `status`),
  KEY `idx_sys_user_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统用户表（农户、采购商、管理员）';

-- ------------------------------------------------------------
-- 2. 农产品分类表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `product_category` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分类ID，主键',
  `category_name` VARCHAR(50) NOT NULL COMMENT '分类名称，必须唯一',
  `description` VARCHAR(255) DEFAULT NULL COMMENT '分类说明',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序值，数字越小越靠前',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '分类状态：1-启用，0-停用',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_category_name` (`category_name`),
  KEY `idx_product_category_status_sort` (`status`, `sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='农产品分类表';

-- ------------------------------------------------------------
-- 3. 农产品供应信息表
-- 说明：stock 为可售库存，订单创建时原子扣减；图片字段只保存图片路径。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `supply_info` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '供应信息ID，主键',
  `farmer_id` BIGINT NOT NULL COMMENT '发布农户的用户ID，关联 sys_user.id',
  `category_id` BIGINT NOT NULL COMMENT '农产品分类ID，关联 product_category.id',
  `product_name` VARCHAR(100) NOT NULL COMMENT '农产品名称',
  `description` TEXT NULL COMMENT '农产品详细介绍',
  `price` DECIMAL(10,2) NOT NULL COMMENT '销售单价（元），必须大于0，由应用层校验',
  `stock` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '可售库存数量，0表示暂不可购买',
  `unit` VARCHAR(20) NOT NULL DEFAULT '斤' COMMENT '计量单位，如斤、箱、袋',
  `origin` VARCHAR(100) DEFAULT NULL COMMENT '产地，例如广东省湛江市徐闻县',
  `image_url` VARCHAR(255) DEFAULT NULL COMMENT '农产品图片路径，仅保存路径，不保存图片文件',
  `audit_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审核状态：0-待审核，1-审核通过，2-审核驳回',
  `audit_remark` VARCHAR(255) DEFAULT NULL COMMENT '审核意见或驳回原因',
  `shelf_status` TINYINT NOT NULL DEFAULT 0 COMMENT '上架状态：1-已上架，0-未上架或已下架',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_supply_farmer` (`farmer_id`),
  KEY `idx_supply_category_status` (`category_id`, `audit_status`, `shelf_status`),
  KEY `idx_supply_audit_status` (`audit_status`, `shelf_status`),
  KEY `idx_supply_create_time` (`create_time`),
  CONSTRAINT `fk_supply_farmer` FOREIGN KEY (`farmer_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_supply_category` FOREIGN KEY (`category_id`) REFERENCES `product_category` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='农产品供应信息表';

-- ------------------------------------------------------------
-- 4. 采购需求表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `purchase_demand` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '采购需求ID，主键',
  `buyer_id` BIGINT NOT NULL COMMENT '采购商用户ID，关联 sys_user.id',
  `category_id` BIGINT NOT NULL COMMENT '农产品分类ID，关联 product_category.id',
  `title` VARCHAR(100) NOT NULL COMMENT '采购需求标题',
  `description` TEXT NULL COMMENT '采购需求详细说明',
  `quantity` DECIMAL(12,2) NOT NULL COMMENT '采购数量，必须大于0，由应用层校验',
  `expected_price` DECIMAL(10,2) DEFAULT NULL COMMENT '意向采购单价（元），可为空',
  `delivery_address` VARCHAR(255) DEFAULT NULL COMMENT '期望交货地址',
  `deadline` DATE DEFAULT NULL COMMENT '期望交货日期',
  `audit_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审核状态：0-待审核，1-审核通过，2-审核驳回',
  `audit_remark` VARCHAR(255) DEFAULT NULL COMMENT '审核意见或驳回原因',
  `buyer_approved_unread` TINYINT NOT NULL DEFAULT 0 COMMENT '采购商审核通过未读提示：0-已读，1-未读',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_demand_buyer` (`buyer_id`),
  KEY `idx_demand_category_audit` (`category_id`, `audit_status`),
  KEY `idx_demand_audit_status` (`audit_status`),
  KEY `idx_demand_deadline` (`deadline`),
  KEY `idx_demand_create_time` (`create_time`),
  CONSTRAINT `fk_demand_buyer` FOREIGN KEY (`buyer_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_demand_category` FOREIGN KEY (`category_id`) REFERENCES `product_category` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='采购需求表';

-- ------------------------------------------------------------
-- 5. 留言咨询表
-- 说明：sender_id 为留言的采购商，receiver_id 为供应信息所属农户；
--       业务层必须保证 receiver_id 与 supply_info.farmer_id 一致。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `consult_message` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '留言咨询ID，主键',
  `supply_info_id` BIGINT NOT NULL COMMENT '被咨询的供应信息ID，关联 supply_info.id',
  `sender_id` BIGINT NOT NULL COMMENT '留言人用户ID（采购商），关联 sys_user.id',
  `receiver_id` BIGINT NOT NULL COMMENT '接收人用户ID（农户），关联 sys_user.id',
  `content` TEXT NOT NULL COMMENT '咨询留言内容',
  `reply_content` TEXT NULL COMMENT '农户回复内容',
  `reply_time` DATETIME DEFAULT NULL COMMENT '回复时间',
  `is_read` TINYINT NOT NULL DEFAULT 0 COMMENT '接收方是否已读：0-未读，1-已读',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_consult_supply` (`supply_info_id`),
  KEY `idx_consult_sender` (`sender_id`),
  KEY `idx_consult_receiver_read` (`receiver_id`, `is_read`),
  KEY `idx_consult_create_time` (`create_time`),
  CONSTRAINT `fk_consult_supply` FOREIGN KEY (`supply_info_id`) REFERENCES `supply_info` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_consult_sender` FOREIGN KEY (`sender_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_consult_receiver` FOREIGN KEY (`receiver_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='留言咨询表';

-- ------------------------------------------------------------
-- 6. 虚拟订单主表
-- 说明：一个订单只关联一条供应信息、对应一条订单明细；
--       order_status 只能由后端业务逻辑修改，订单编号由后端生成且唯一。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `virtual_order` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单ID，主键',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单编号，全局唯一，由后端自动生成',
  `supply_info_id` BIGINT NOT NULL COMMENT '供应信息ID，关联 supply_info.id',
  `buyer_id` BIGINT NOT NULL COMMENT '采购商用户ID，关联 sys_user.id',
  `farmer_id` BIGINT NOT NULL COMMENT '农户用户ID，关联 sys_user.id',
  `order_amount` DECIMAL(12,2) NOT NULL COMMENT '订单总金额（元），由后端按明细计算，不信任前端提交的金额',
  `order_status` TINYINT NOT NULL DEFAULT 0 COMMENT '订单状态：0-待确认，1-已确认待支付，2-已支付待发货，3-已发货，4-已完成',
  `pay_status` TINYINT NOT NULL DEFAULT 0 COMMENT '支付状态：0-未支付，1-已支付',
  `pay_method` VARCHAR(20) NOT NULL DEFAULT 'SIMULATED' COMMENT '支付方式：SIMULATED-模拟支付，不接入真实支付',
  `pay_time` DATETIME DEFAULT NULL COMMENT '模拟支付时间',
  `contact_name` VARCHAR(50) NOT NULL COMMENT '收货联系人',
  `contact_phone` VARCHAR(20) NOT NULL COMMENT '收货联系电话',
  `shipping_address` VARCHAR(255) NOT NULL COMMENT '收货地址',
  `ship_time` DATETIME DEFAULT NULL COMMENT '农户发货时间',
  `receive_time` DATETIME DEFAULT NULL COMMENT '采购商确认收货时间',
  `farmer_completed_unread` TINYINT NOT NULL DEFAULT 0 COMMENT '农户完成订单未读提示：0-已读，1-未读',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_virtual_order_order_no` (`order_no`),
  KEY `idx_virtual_order_buyer_status` (`buyer_id`, `order_status`),
  KEY `idx_virtual_order_farmer_status` (`farmer_id`, `order_status`),
  KEY `idx_virtual_order_supply_info` (`supply_info_id`),
  KEY `idx_virtual_order_status_pay` (`order_status`, `pay_status`),
  KEY `idx_virtual_order_create_time` (`create_time`),
  CONSTRAINT `fk_virtual_order_buyer` FOREIGN KEY (`buyer_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_virtual_order_farmer` FOREIGN KEY (`farmer_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_virtual_order_supply_info` FOREIGN KEY (`supply_info_id`) REFERENCES `supply_info` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='虚拟订单主表（本科毕业设计本地演示）';

-- ------------------------------------------------------------
-- 7. 虚拟订单明细表
-- 说明：order_id 上的唯一索引确保一个订单只能对应一条订单明细；
--       商品名称、商品单价和计量单位均为下单时的快照。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `virtual_order_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单明细ID，主键',
  `order_id` BIGINT NOT NULL COMMENT '订单ID，关联 virtual_order.id，一个订单仅允许一条明细',
  `supply_info_id` BIGINT NOT NULL COMMENT '供应信息ID，关联 supply_info.id',
  `product_name` VARCHAR(100) NOT NULL COMMENT '下单时的商品名称快照',
  `product_price` DECIMAL(10,2) NOT NULL COMMENT '下单时的商品单价快照（元）',
  `quantity` DECIMAL(10,2) NOT NULL COMMENT '购买数量，必须大于0，由应用层校验',
  `unit` VARCHAR(20) NOT NULL DEFAULT '斤' COMMENT '下单时的计量单位快照',
  `subtotal` DECIMAL(12,2) NOT NULL COMMENT '商品小计（元），等于商品单价快照乘购买数量',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_virtual_order_item_order_id` (`order_id`),
  KEY `idx_virtual_order_item_supply_info` (`supply_info_id`),
  CONSTRAINT `fk_virtual_order_item_order` FOREIGN KEY (`order_id`) REFERENCES `virtual_order` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_virtual_order_item_supply_info` FOREIGN KEY (`supply_info_id`) REFERENCES `supply_info` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='虚拟订单明细表（一单一明细）';

-- ------------------------------------------------------------
-- 8. 购物车整次结算幂等记录表
-- 说明：一条记录对应 buyer_id + idempotency_key。
--       request_json 保存首次请求快照，checkout_result 保存首次完成的完整响应。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `cart_checkout_record` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '结算记录ID，主键',
  `buyer_id` BIGINT NOT NULL COMMENT '采购商用户ID，关联 sys_user.id',
  `idempotency_key` CHAR(36) NOT NULL COMMENT '规范化小写 UUID 幂等键',
  `request_fingerprint` CHAR(64) NOT NULL COMMENT '首次请求快照的SHA-256指纹，64位小写十六进制',
  `request_json` MEDIUMTEXT NOT NULL COMMENT '首次请求规范化快照JSON，用于恢复',
  `checkout_result` MEDIUMTEXT COMMENT '首次完成的 CartCheckoutResponse JSON',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0-处理中，1-已完成（结果可含失败项）',
  `processing_token` CHAR(36) NOT NULL COMMENT '当前执行者UUID令牌，用于防止旧执行者覆盖结果',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间，也用于处理中超时判断',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cart_checkout_buyer_key` (`buyer_id`, `idempotency_key`),
  KEY `idx_cart_checkout_status_updated` (`status`, `updated_at`),
  CONSTRAINT `fk_cart_checkout_buyer` FOREIGN KEY (`buyer_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='采购商购物车整次结算幂等记录';
