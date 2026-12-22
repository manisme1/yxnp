package com.yxnp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 粤乡农品农产品供需对接管理系统启动类。
 * 本阶段仅启动基础 Web 工程，不加载业务模块。
 */
@SpringBootApplication
@MapperScan("com.yxnp.mapper")
public class YxnpApplication {

    /**
     * 启动 Spring Boot 应用。
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(YxnpApplication.class, args);
    }
}
