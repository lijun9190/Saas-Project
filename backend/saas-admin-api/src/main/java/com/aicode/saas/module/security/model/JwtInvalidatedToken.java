package com.aicode.saas.module.security.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * JWT 失效令牌模型，只保存令牌不可逆摘要和自然过期时间，用于服务重启后继续拒绝已登出 Token。
 */
@TableName("auth_jwt_invalidated_token")
public class JwtInvalidatedToken {
    @TableId(value = "token_hash", type = IdType.INPUT)
    private String tokenHash;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询失效令牌表时由框架填充字段。
     */
    public JwtInvalidatedToken() {
    }

    /**
     * 创建失效令牌记录，业务层只传入摘要，避免数据库保存 JWT 原文。
     */
    public JwtInvalidatedToken(String tokenHash, LocalDateTime expiresAt) {
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = LocalDateTime.now();
    }

    public String getTokenHash() { return tokenHash; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
