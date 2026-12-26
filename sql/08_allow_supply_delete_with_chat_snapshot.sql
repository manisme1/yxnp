-- ============================================================
-- 粤乡农品：允许删除供应后保留聊天商品卡片快照
-- 适用数据库：yxnp（正式库）；MySQL 5.7.33；InnoDB；utf8mb4
-- 说明：
--   1. chat_message 已保存商品名称、图片、价格、单位、产地、分类和描述快照。
--   2. 删除供应时仅将 chat_message.supply_info_id 自动置为 NULL，不删除聊天消息。
--   3. 本脚本只调整外键删除规则，不修改旧迁移，不修改或删除任何业务数据。
--   4. 由有权限人员在核对实际外键名称和结构后执行一次。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp`;

ALTER TABLE `chat_message`
  DROP FOREIGN KEY `fk_chat_message_supply`,
  ADD CONSTRAINT `fk_chat_message_supply`
  FOREIGN KEY (`supply_info_id`) REFERENCES `supply_info` (`id`)
  ON DELETE SET NULL ON UPDATE CASCADE;
