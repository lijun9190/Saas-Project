package com.aicode.saas.config;

import com.aicode.saas.security.PlatformPermissionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 平台权限 MVC 配置，确保所有平台控制器统一经过细粒度权限拦截器。
 */
@Configuration
public class PlatformPermissionWebMvcConfig implements WebMvcConfigurer {
    private final PlatformPermissionInterceptor platformPermissionInterceptor;

    /**
     * 注入平台权限拦截器，用集中配置覆盖当前及后续平台控制器。
     */
    public PlatformPermissionWebMvcConfig(PlatformPermissionInterceptor platformPermissionInterceptor) {
        this.platformPermissionInterceptor = platformPermissionInterceptor;
    }

    /**
     * 注册平台路由拦截范围，具体权限由守卫中的显式矩阵决定。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(platformPermissionInterceptor)
                .addPathPatterns("/api/platform", "/api/platform/**");
    }
}
