package com.aicode.saas.security;

import org.springframework.security.core.Authentication;

/**
 * 当前登录用户工具，统一从 Spring Security 上下文中提取租户和用户身份。
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * 从认证对象中获取登录用户，避免 Controller 分散处理类型转换。
     */
    public static LoginUser from(Authentication authentication) {
        return (LoginUser) authentication.getPrincipal();
    }

    /**
     * 从认证对象中获取租户编号，租户后台接口必须以该值作为数据边界。
     */
    public static Long tenantId(Authentication authentication) {
        LoginUser user = from(authentication);
        if (user.getTenantId() == null) {
            throw new IllegalStateException("当前用户未绑定租户");
        }
        return user.getTenantId();
    }

    /**
     * 从认证对象中获取当前用户编号，业务写入和审计都应使用服务端登录态中的操作者。
     */
    public static Long userId(Authentication authentication) {
        LoginUser user = from(authentication);
        if (user.getUserId() == null) {
            throw new IllegalStateException("当前用户身份无效");
        }
        return user.getUserId();
    }
}
