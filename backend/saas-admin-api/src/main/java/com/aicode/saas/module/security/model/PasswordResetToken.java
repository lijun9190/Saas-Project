package com.aicode.saas.module.security.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 密码重置令牌模型，只持久化一次性令牌摘要和账号上下文，避免服务重启导致待处理请求全部失效。
 */
@TableName("auth_password_reset_token")
public class PasswordResetToken {
    @TableId(value = "token_hash", type = IdType.INPUT)
    private String tokenHash;
    private String email;
    private Long userId;
    private Long tenantId;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询重置令牌表时由框架填充字段。
     */
    public PasswordResetToken() {
    }

    /**
     * 创建密码重置令牌记录，tokenHash 必须是不可逆摘要，不能传入令牌原文。
     */
    public PasswordResetToken(String tokenHash, String email, Long userId, Long tenantId, LocalDateTime expiresAt) {
        this.tokenHash = tokenHash;
        this.email = email;
        this.userId = userId;
        this.tenantId = tenantId;
        this.expiresAt = expiresAt;
        this.createdAt = LocalDateTime.now();
    }

    public String getTokenHash() { return tokenHash; }
    public String getEmail() { return email; }
    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
