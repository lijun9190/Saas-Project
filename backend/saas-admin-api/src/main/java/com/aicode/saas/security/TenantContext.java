package com.aicode.saas.security;

import org.springframework.security.core.Authentication;

/**
 * 租户上下文，集中保存租户后台接口需要的可信租户边界和当前操作者身份。
 */
public class TenantContext {
    private final Long tenantId;
    private final Long userId;
    private final String roleCode;

    /**
     * 创建租户上下文，调用方必须传入已通过服务端登录态校验的租户和用户编号。
     */
    private TenantContext(Long tenantId, Long userId, String roleCode) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.roleCode = roleCode;
    }

    /**
     * 从 Spring Security 认证对象解析租户上下文，租户后台统一以该方法作为数据边界入口。
     */
    public static TenantContext from(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
            throw new IllegalStateException("当前用户身份无效");
        }
        LoginUser user = (LoginUser) authentication.getPrincipal();
        if (user.getTenantId() == null) {
            throw new IllegalStateException("当前用户未绑定租户");
        }
        if (user.getUserId() == null) {
            throw new IllegalStateException("当前用户身份无效");
        }
        return new TenantContext(user.getTenantId(), user.getUserId(), user.getRoleCode());
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getRoleCode() {
        return roleCode;
    }
}
