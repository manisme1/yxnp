package com.yxnp.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码校验配置。
 * 仅注册 BCryptPasswordEncoder，不启用完整的 Spring Security 过滤链。
 */
@Configuration
public class PasswordConfig {

    /**
     * 注册 BCrypt 密码编码器 Bean。
     *
     * @return BCryptPasswordEncoder 实例
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
