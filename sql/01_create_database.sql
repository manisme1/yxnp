-- ============================================================
-- 粤乡农品农产品供需对接管理系统
-- 文件：sql/01_create_database.sql
-- 用途：创建 yxnp 数据库并指定默认字符集与排序规则
-- 目标数据库：MySQL 5.7.33
-- 说明：
--   1. 按 01 → 02 → 03 的顺序执行。
--   2. 本文件只创建数据库，不删除、不重建已有数据库对象或数据。
--   3. 字符集使用 utf8mb4，排序规则使用 utf8mb4_general_ci（兼容 MySQL 5.7）。
-- ============================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `yxnp`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE `yxnp`;
