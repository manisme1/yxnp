-- ============================================================
-- 粤乡农品：完成订单与审核通过需求的未读提示字段
-- 适用数据库：yxnp（正式库）；MySQL 5.7.33；InnoDB；utf8mb4
-- 说明：
--   1. farmer_completed_unread：农户确认订单已完成后的未读提示，0-已读，1-未读。
--   2. buyer_approved_unread：采购需求审核通过后的未读提示，0-已读，1-未读。
--   3. 历史已完成订单和历史已审核需求保持默认0，不补发提示。
--   4. 本脚本只新增字段，不修改旧迁移，不修改或删除任何业务数据。
--   5. 由有权限人员在核对实际表结构后执行一次。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp`;

ALTER TABLE `virtual_order`
  ADD COLUMN `farmer_completed_unread`
  TINYINT NOT NULL DEFAULT 0
  COMMENT '农户完成订单未读提示：0-已读，1-未读'
  AFTER `receive_time`;

ALTER TABLE `purchase_demand`
  ADD COLUMN `buyer_approved_unread`
  TINYINT NOT NULL DEFAULT 0
  COMMENT '采购商审核通过未读提示：0-已读，1-未读'
  AFTER `audit_remark`;
