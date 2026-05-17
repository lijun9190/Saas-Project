package com.aicode.saas.security;

/**
 * 安全用户记录，区分租户用户和 SaaS 厂商平台用户。
 */
public class SecurityUserRecord {
    private Long userId;
    private Long tenantId;
    private String email;
    private String name;
    private String userType;
    private String roleCode;
    private String passwordHash;

    /**
     * 创建安全用户记录，passwordHash 仅用于登录校验，不对外输出。
     */
    public SecurityUserRecord(Long userId, Long tenantId, String email, String name,
                              String userType, String roleCode, String passwordHash) {
        this.userId = userId;
        this.tenantId = tenantId;
        this.email = email;
        this.name = name;
        this.userType = userType;
        this.roleCode = roleCode;
        this.passwordHash = passwordHash;
    }

    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public String getEmail() { return email; }
    public String getName() { return name; }
    public String getUserType() { return userType; }
    public String getRoleCode() { return roleCode; }
    public String getPasswordHash() { return passwordHash; }
}
