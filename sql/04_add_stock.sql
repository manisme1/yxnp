-- 第七阶段第2项：为已有 supply_info 表补充库存字段（MySQL 5.7）。
-- 只修改表结构；已有供应记录默认库存为 0，不影响审核状态、上下架状态和历史订单。
SET @stock_column_exists := (
  SELECT COUNT(*)
  FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'supply_info'
    AND COLUMN_NAME = 'stock'
);
SET @add_stock_sql := IF(
  @stock_column_exists = 0,
  'ALTER TABLE `supply_info` ADD COLUMN `stock` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT ''可售库存数量，0表示暂不可购买'' AFTER `price`',
  'SELECT ''supply_info.stock already exists'' AS migration_note'
);
PREPARE add_stock_stmt FROM @add_stock_sql;
EXECUTE add_stock_stmt;
DEALLOCATE PREPARE add_stock_stmt;
