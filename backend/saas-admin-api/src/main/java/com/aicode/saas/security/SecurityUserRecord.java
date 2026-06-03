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
    private Long sessionVersion;

    /**
     * 创建安全用户记录，passwordHash 仅用于登录校验，不对外输出。
     */
    public SecurityUserRecord(Long userId, Long tenantId, String email, String name,
                              String userType, String roleCode, String passwordHash) {
        this(userId, tenantId, email, name, userType, roleCode, passwordHash, 0L);
    }

    /**
     * 创建带会话版本的安全用户记录，签发 JWT 时写入用户当前版本。
     */
    public SecurityUserRecord(Long userId, Long tenantId, String email, String name,
                              String userType, String roleCode, String passwordHash, Long sessionVersion) {
        this.userId = userId;
        this.tenantId = tenantId;
        this.email = email;
        this.name = name;
        this.userType = userType;
        this.roleCode = roleCode;
        this.passwordHash = passwordHash;
        this.sessionVersion = sessionVersion == null ? 0L : sessionVersion;
    }

    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public String getEmail() { return email; }
    public String getName() { return name; }
    public String getUserType() { return userType; }
    public String getRoleCode() { return roleCode; }
    public Long getSessionVersion() { return sessionVersion; }
}
