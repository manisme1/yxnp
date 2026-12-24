package com.yxnp.config;

import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.CsrfInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 拦截器配置。
 * CSRF 拦截器 order=1，仅拦截 /api/**；认证拦截器 order=2，拦截 /api/** 和角色页面。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final CsrfInterceptor csrfInterceptor;

    private final AuthInterceptor authInterceptor;

    public WebMvcConfig(CsrfInterceptor csrfInterceptor, AuthInterceptor authInterceptor) {
        this.csrfInterceptor = csrfInterceptor;
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(csrfInterceptor)
                .addPathPatterns("/api/**")
                .order(1);
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**", "/admin/**", "/buyer/**", "/farmer/**")
                .order(2);
    }
}
