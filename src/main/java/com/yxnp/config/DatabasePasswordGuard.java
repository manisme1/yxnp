package com.yxnp.config;

import org.springframework.context.annotation.Configuration;

/**
 * 数据库口令环境变量守卫。
 * 在 Spring 容器启动阶段检查 YXNP_DB_PASSWORD，缺失时明确终止启动，
 * 避免把未解析的占位符或空口令当作数据库口令使用。
 */
@Configuration
public class DatabasePasswordGuard {

    /**
     * 检查数据库口令环境变量是否已设置且不为空。
     */
    public DatabasePasswordGuard() {
        String databasePassword = System.getenv("YXNP_DB_PASSWORD");
        if (databasePassword == null || databasePassword.trim().isEmpty()) {
            throw new IllegalStateException(
                    "缺少数据库口令环境变量 YXNP_DB_PASSWORD，请设置该环境变量后再启动应用");
        }
    }
}
