-- ============================================================
-- 粤乡农品：独立用户操作日志表
-- 适用数据库：yxnp（正式库）；MySQL 5.7.33；InnoDB；utf8mb4
-- 说明：
--   1. 本脚本只新增 sys_operation_log 表，不修改任何已有表或业务数据。
--   2. user_id、username、role 为操作时的身份快照，不设置用户外键，
--      用户后续修改或删除不会影响历史日志。
--   3. user_id、username、role 可为空，以兼容匿名操作场景。
--   4. request_path 只保存请求路径，不保存查询字符串、请求体、密码、
--      Cookie、Token 等敏感信息。
--   5. 由有权限人员在确认目标数据库为 yxnp 后执行一次。
-- ============================================================

SET NAMES utf8mb4;
USE `yxnp`;

CREATE TABLE IF NOT EXISTS `sys_operation_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '操作日志ID，主键',
  `user_id` BIGINT DEFAULT NULL COMMENT '操作时的用户ID快照；匿名操作为空，不设置外键',
  `username` VARCHAR(50) DEFAULT NULL COMMENT '操作时的用户名快照；匿名操作为空',
  `role` TINYINT DEFAULT NULL COMMENT '操作时的角色快照：1-农户，2-采购商，3-管理员；匿名操作为空',
  `operation_type` VARCHAR(50) NOT NULL COMMENT '稳定的操作类型编码',
  `description` VARCHAR(255) NOT NULL COMMENT '服务端生成的中文操作说明',
  `request_method` VARCHAR(10) NOT NULL COMMENT 'HTTP请求方法',
  `request_path` VARCHAR(255) NOT NULL COMMENT '请求路径，不包含查询字符串',
  `ip` VARCHAR(45) DEFAULT NULL COMMENT '客户端IP地址，兼容IPv4和IPv6',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作日志创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_sys_operation_log_create_time` (`create_time`),
  KEY `idx_sys_operation_log_user_time` (`user_id`, `create_time`),
  KEY `idx_sys_operation_log_type_time` (`operation_type`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='独立用户操作日志表';
