package com.aicode.saas.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 平台权限拦截器，在进入控制器前统一执行路径权限矩阵校验。
 */
@Component
public class PlatformPermissionInterceptor implements HandlerInterceptor {
    private final PlatformPermissionGuard platformPermissionGuard;

    /**
     * 注入平台权限守卫，拦截器只负责提取认证和规范化请求路径。
     */
    public PlatformPermissionInterceptor(PlatformPermissionGuard platformPermissionGuard) {
        this.platformPermissionGuard = platformPermissionGuard;
    }

    /**
     * 对所有平台业务请求执行细粒度权限校验，预检请求继续交给 CORS 处理。
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        platformPermissionGuard.requirePermission(authentication, applicationPath(request));
        return true;
    }

    /**
     * 去除上下文路径，只把应用内平台路由交给权限矩阵匹配。
     */
    private String applicationPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
