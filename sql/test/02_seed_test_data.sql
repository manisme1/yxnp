-- ============================================================
-- 粤乡农品 第四阶段第4项：独立测试库 yxnp_order_test 专用测试数据
-- 仅允许在 yxnp_order_test 执行；不得复制到 yxnp。
-- 数据统一使用 TEST_ORDER_ 前缀标识（ID 从 20001 起）。
-- 登录口令为独立随机测试口令，只保存 BCrypt 哈希，不保存明文。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp_order_test`;
START TRANSACTION;

-- 1 个启用采购商、1 个启用农户、1 个启用管理员
INSERT INTO `sys_user`
  (`id`, `username`, `password`, `real_name`, `role`, `phone`, `email`, `avatar`, `status`)
VALUES
  (20001, 'TEST_ORDER_buyer', '$2a$10$vqHAyneHmR3tKvWAwobQP.Js2X5/o9pjr5OIuEl8APRCk3c01FlDy', 'TEST_ORDER_采购商', 2, '19900002001', 'TEST_ORDER_buyer@example.test', NULL, 1),
  (20002, 'TEST_ORDER_farmer', '$2a$10$vZb9yD1GS2kjtwvXAnJ2yOtfWzJnkr1aFpF1CQJL2iBwtLj7rnJtO', 'TEST_ORDER_农户', 1, '19900002002', 'TEST_ORDER_farmer@example.test', NULL, 1),
  (20003, 'TEST_ORDER_admin', '$2a$10$tBt1b.JXKBQCKZ4lxZb9V.4js2/dN3m0LmhSf/YyxNrtGdEHGDlwK', 'TEST_ORDER_管理员', 3, '19900002003', 'TEST_ORDER_admin@example.test', NULL, 1);

-- 测试分类
INSERT INTO `product_category`
  (`id`, `category_name`, `description`, `sort_order`, `status`)
VALUES
  (20001, 'TEST_ORDER_测试分类', 'TEST_ORDER_订单集成测试专用分类', 900, 1);

-- 测试商品：有效在售 / 待审核 / 已驳回 / 已下架 / 故障注入专用有效商品
INSERT INTO `supply_info`
  (`id`, `farmer_id`, `category_id`, `product_name`, `description`, `price`, `stock`, `unit`, `origin`, `image_url`, `audit_status`, `audit_remark`, `shelf_status`)
VALUES
  (20001, 20002, 20001, 'TEST_ORDER_红富士苹果', 'TEST_ORDER_有效在售测试商品', 10.00, 50000.00, '箱', 'TEST_ORDER_产地', NULL, 1, 'TEST_ORDER_审核通过', 1),
  (20002, 20002, 20001, 'TEST_ORDER_待审核梨', 'TEST_ORDER_待审核测试商品', 8.00, 50000.00, '箱', 'TEST_ORDER_产地', NULL, 0, NULL, 1),
  (20003, 20002, 20001, 'TEST_ORDER_已驳回香蕉', 'TEST_ORDER_已驳回测试商品', 6.50, 50000.00, '箱', 'TEST_ORDER_产地', NULL, 2, 'TEST_ORDER_审核驳回', 1),
  (20004, 20002, 20001, 'TEST_ORDER_已下架葡萄', 'TEST_ORDER_已下架测试商品', 15.00, 50000.00, '箱', 'TEST_ORDER_产地', NULL, 1, 'TEST_ORDER_审核通过', 0),
  (20005, 20002, 20001, 'TEST_ORDER_故障注入大米', 'TEST_ORDER_故障注入测试专用有效商品', 5.50, 50000.00, '袋', 'TEST_ORDER_产地', NULL, 1, 'TEST_ORDER_审核通过', 1);

COMMIT;
