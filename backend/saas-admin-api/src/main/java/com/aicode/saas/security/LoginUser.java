package com.aicode.saas.security;

/**
 * 登录用户上下文，保存 JWT 中解析出的用户身份、租户和角色信息。
 */
public class LoginUser {
    private final Long userId;
    private final Long tenantId;
    private final String email;
    private final String userType;
    private final String roleCode;

    /**
     * 创建登录用户上下文，用于 Spring Security 认证对象和业务接口取当前用户。
     */
    public LoginUser(Long userId, Long tenantId, String email, String userType, String roleCode) {
        this.userId = userId;
        this.tenantId = tenantId;
        this.email = email;
        this.userType = userType;
        this.roleCode = roleCode;
    }

    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public String getEmail() { return email; }
    public String getUserType() { return userType; }
    public String getRoleCode() { return roleCode; }
}
