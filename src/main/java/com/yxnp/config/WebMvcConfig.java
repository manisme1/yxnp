package com.yxnp.config;

import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.CsrfInterceptor;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 拦截器配置。
 * CSRF 拦截器 order=1，仅拦截 /api/**；认证拦截器 order=2，拦截 /api/** 和角色页面。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final CsrfInterceptor csrfInterceptor;

    private final AuthInterceptor authInterceptor;

    private final String uploadDirectory;

    public WebMvcConfig(CsrfInterceptor csrfInterceptor, AuthInterceptor authInterceptor,
                        @Value("${yxnp.upload.dir:uploads}") String uploadDirectory) {
        this.csrfInterceptor = csrfInterceptor;
        this.authInterceptor = authInterceptor;
        this.uploadDirectory = uploadDirectory;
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

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path root = Paths.get(uploadDirectory).toAbsolutePath().normalize();
        String location = root.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
    }
}
