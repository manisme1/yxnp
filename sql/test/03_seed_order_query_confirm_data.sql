-- ============================================================
-- 粤乡农品 第四阶段第5项：订单查询与农户确认真实集成测试补充夹具
-- 仅允许在独立测试库 yxnp_order_test 执行；不得在 yxnp 执行。
-- 所有数据使用 TEST_ORDER_ 前缀，密码哈希复制现有测试账号，
-- 不修改原有 2026-12-22 基线中的 3 个测试用户和 5 个测试商品。
-- 用途：跨采购商/跨农户隔离、禁用用户确认等真实集成测试。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp_order_test`;
START TRANSACTION;

-- 第二个启用采购商：TEST_ORDER_buyer2（角色 2，id=20004）
INSERT INTO `sys_user`
  (`id`, `username`, `password`, `real_name`, `role`, `phone`, `email`, `avatar`, `status`)
SELECT 20004, 'TEST_ORDER_buyer2', `password`, 'TEST_ORDER_采购商二',
       2, '19900002004', 'TEST_ORDER_buyer2@example.test', NULL, 1
FROM `sys_user` WHERE `id` = 20001;

-- 第二个启用农户：TEST_ORDER_farmer2（角色 1，id=20005）
INSERT INTO `sys_user`
  (`id`, `username`, `password`, `real_name`, `role`, `phone`, `email`, `avatar`, `status`)
SELECT 20005, 'TEST_ORDER_farmer2', `password`, 'TEST_ORDER_农户二',
       1, '19900002005', 'TEST_ORDER_farmer2@example.test', NULL, 1
FROM `sys_user` WHERE `id` = 20002;

-- 禁用场景专用农户：TEST_ORDER_farmer_disable（角色 1，id=20006）
-- 初始启用以便登录建立 Session；集成测试会在受控步骤将 status 改为 0 并还原。
INSERT INTO `sys_user`
  (`id`, `username`, `password`, `real_name`, `role`, `phone`, `email`, `avatar`, `status`)
SELECT 20006, 'TEST_ORDER_farmer_disable', `password`, 'TEST_ORDER_禁用场景农户',
       1, '19900002006', 'TEST_ORDER_farmer_disable@example.test', NULL, 1
FROM `sys_user` WHERE `id` = 20002;

-- 第二个农户的审核通过且在售商品：id=20006，仅用于 farmer2 的查询/归属测试
INSERT INTO `supply_info`
  (`id`, `farmer_id`, `category_id`, `product_name`, `description`, `price`, `stock`, `unit`, `origin`, `image_url`, `audit_status`, `audit_remark`, `shelf_status`)
VALUES
  (20006, 20005, 20001, 'TEST_ORDER_二号农户商品', 'TEST_ORDER_农户隔离测试商品',
   12.00, 50000.00, '箱', 'TEST_ORDER_产地', NULL, 1, 'TEST_ORDER_审核通过', 1);

-- 禁用场景专用农户的审核通过且在售商品：id=20007
INSERT INTO `supply_info`
  (`id`, `farmer_id`, `category_id`, `product_name`, `description`, `price`, `stock`, `unit`, `origin`, `image_url`, `audit_status`, `audit_remark`, `shelf_status`)
VALUES
  (20007, 20006, 20001, 'TEST_ORDER_禁用场景商品', 'TEST_ORDER_禁用用户确认测试商品',
   7.00, 50000.00, '袋', 'TEST_ORDER_产地', NULL, 1, 'TEST_ORDER_审核通过', 1);

COMMIT;
