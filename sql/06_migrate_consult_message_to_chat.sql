-- ============================================================
-- 旧咨询 consult_message → 长期聊天 chat_* 迁移脚本（MySQL 5.7）
-- 重要：本文件仅为迁移 SQL 交付物，第十一阶段第1项未执行、未连接数据库。
-- 执行前必须由有权限人员备份正式库并复核旧 consult_message 数据。
-- 说明：
--   1. 每条旧咨询生成一条采购商 TEXT 消息；有旧回复再生成一条农户 TEXT 消息。
--   2. 保留旧消息时间、旧商品关联；旧商品关联不伪造成 SUPPLY_CARD。
--   3. 旧咨询记录与新消息通过 chat_message.legacy_consult_message_id +
--      legacy_message_kind 一一对应，便于核对。
--   4. 旧表 consult_message 保留且不修改，不删除旧数据。
--   5. 普通会话按 min(用户ID)/max(用户ID) 归一化；唯一索引 + INSERT IGNORE +
--      NOT EXISTS 双重保护，可重复执行而不重复生成会话或消息。
--   6. 重复执行只把仍为空或落后于迁移消息最大ID的成员阅读位置补到该最大ID；
--      不会覆盖已经读到迁移消息之后新消息的真实阅读位置。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp`;

START TRANSACTION;

-- 1. 为每一对不同角色用户建立唯一的普通会话（重复执行安全）。
INSERT IGNORE INTO `chat_conversation`
  (`conversation_type`, `user_low_id`, `user_high_id`)
SELECT
  1,
  LEAST(`sender_id`, `receiver_id`),
  GREATEST(`sender_id`, `receiver_id`)
FROM `consult_message`
GROUP BY LEAST(`sender_id`, `receiver_id`), GREATEST(`sender_id`, `receiver_id`);

-- 2. 为普通会话补齐双方成员；客服共享成员不属于旧咨询迁移范围。
INSERT IGNORE INTO `chat_conversation_member`
  (`conversation_id`, `member_key`, `member_type`, `user_id`)
SELECT
  c.`id`,
  CONCAT('USER:', c.`user_low_id`),
  1,
  c.`user_low_id`
FROM `chat_conversation` c
WHERE c.`conversation_type` = 1
  AND c.`user_low_id` IS NOT NULL
  AND c.`user_high_id` IS NOT NULL;

INSERT IGNORE INTO `chat_conversation_member`
  (`conversation_id`, `member_key`, `member_type`, `user_id`)
SELECT
  c.`id`,
  CONCAT('USER:', c.`user_high_id`),
  1,
  c.`user_high_id`
FROM `chat_conversation` c
WHERE c.`conversation_type` = 1
  AND c.`user_low_id` IS NOT NULL
  AND c.`user_high_id` IS NOT NULL;

-- 3. 旧咨询首条消息：采购商 TEXT 消息（保留旧商品ID，不生成商品卡片）。
INSERT IGNORE INTO `chat_message`
  (`conversation_id`, `sender_id`, `sender_role`, `message_type`, `content`,
   `supply_info_id`, `legacy_consult_message_id`, `legacy_message_kind`,
   `create_time`, `update_time`)
SELECT
  c.`id`,
  m.`sender_id`,
  2,
  'TEXT',
  m.`content`,
  m.`supply_info_id`,
  m.`id`,
  'INITIAL',
  m.`create_time`,
  m.`create_time`
FROM `consult_message` m
JOIN `chat_conversation` c
  ON c.`conversation_type` = 1
 AND c.`user_low_id` = LEAST(m.`sender_id`, m.`receiver_id`)
 AND c.`user_high_id` = GREATEST(m.`sender_id`, m.`receiver_id`)
WHERE m.`content` IS NOT NULL
  AND NOT EXISTS (
    SELECT 1
    FROM `chat_message` existing
    WHERE existing.`legacy_consult_message_id` = m.`id`
      AND existing.`legacy_message_kind` = 'INITIAL'
  );

-- 4. 旧回复：存在回复内容时生成农户 TEXT 消息；时间优先取旧 reply_time。
INSERT IGNORE INTO `chat_message`
  (`conversation_id`, `sender_id`, `sender_role`, `message_type`, `content`,
   `supply_info_id`, `legacy_consult_message_id`, `legacy_message_kind`,
   `create_time`, `update_time`)
SELECT
  c.`id`,
  m.`receiver_id`,
  1,
  'TEXT',
  m.`reply_content`,
  m.`supply_info_id`,
  m.`id`,
  'REPLY',
  COALESCE(m.`reply_time`, m.`update_time`, m.`create_time`),
  COALESCE(m.`reply_time`, m.`update_time`, m.`create_time`)
FROM `consult_message` m
JOIN `chat_conversation` c
  ON c.`conversation_type` = 1
 AND c.`user_low_id` = LEAST(m.`sender_id`, m.`receiver_id`)
 AND c.`user_high_id` = GREATEST(m.`sender_id`, m.`receiver_id`)
WHERE m.`reply_content` IS NOT NULL
  AND NOT EXISTS (
    SELECT 1
    FROM `chat_message` existing
    WHERE existing.`legacy_consult_message_id` = m.`id`
      AND existing.`legacy_message_kind` = 'REPLY'
  );

-- 5. 旧咨询迁移出的消息初始化为已读：空阅读位置和落后于迁移消息最大ID的
--    阅读位置都补齐到该最大ID，但不回退已经读到更新消息的真实阅读位置。
UPDATE `chat_conversation_member` member
JOIN (
  SELECT `conversation_id`, MAX(`id`) AS `max_legacy_message_id`
  FROM `chat_message`
  WHERE `legacy_consult_message_id` IS NOT NULL
  GROUP BY `conversation_id`
) legacy ON legacy.`conversation_id` = member.`conversation_id`
SET
  member.`last_read_message_id` = legacy.`max_legacy_message_id`,
  member.`last_read_time` = NOW()
WHERE member.`last_read_message_id` IS NULL
   OR member.`last_read_message_id` < legacy.`max_legacy_message_id`;

-- 6. 修正有旧咨询的会话的最新消息时间；只向前更新，不倒退。
UPDATE `chat_conversation` conversation
JOIN (
  SELECT `conversation_id`, MAX(`create_time`) AS `latest_message_time`
  FROM `chat_message`
  GROUP BY `conversation_id`
) latest ON latest.`conversation_id` = conversation.`id`
SET conversation.`last_message_time` = latest.`latest_message_time`
WHERE conversation.`conversation_type` = 1
  AND EXISTS (
    SELECT 1
    FROM `chat_message` historical
    WHERE historical.`conversation_id` = conversation.`id`
      AND historical.`legacy_consult_message_id` IS NOT NULL
  )
  AND (
    conversation.`last_message_time` IS NULL
    OR conversation.`last_message_time` < latest.`latest_message_time`
  );

COMMIT;
