-- ============================================================
-- 粤乡农品供应状态与聊天商品外键修正
-- 适用数据库：yxnp（正式库）；MySQL 5.7.33；InnoDB；utf8mb4
-- 说明：
--   1. 新建供应默认未上架；待审核和已驳回记录不保留历史遗留的上架值。
--   2. 聊天消息保留商品快照，不用 SET NULL 丢失商品关联，改为 RESTRICT 阻止删除。
--   3. 本脚本不修改旧05/06脚本，不新增表或字段；仅由有权限人员在复核后执行一次。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp`;

ALTER TABLE `supply_info`
  MODIFY COLUMN `shelf_status` TINYINT NOT NULL DEFAULT 0
  COMMENT '上架状态：1-已上架，0-未上架或已下架';

UPDATE `supply_info`
  SET `shelf_status` = 0
  WHERE `audit_status` IN (0, 2)
    AND `shelf_status` = 1;

ALTER TABLE `chat_message`
  DROP FOREIGN KEY `fk_chat_message_supply`;

ALTER TABLE `chat_message`
  ADD CONSTRAINT `fk_chat_message_supply`
  FOREIGN KEY (`supply_info_id`) REFERENCES `supply_info` (`id`)
  ON DELETE RESTRICT ON UPDATE CASCADE;
