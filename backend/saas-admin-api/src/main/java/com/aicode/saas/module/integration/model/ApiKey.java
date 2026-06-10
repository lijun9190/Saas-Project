package com.aicode.saas.module.integration.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户 API Key 模型，保存哈希密钥、权限范围、状态和最近使用时间。
 */
@TableName("integration_api_key")
public class ApiKey {
    @TableId
    private Long id;
    private Long tenantId;
    private String keyName;
    private String keyHash;
    private String scopeConfig;
    private String keyStatus;
    private Long createdByUserId;
    private LocalDateTime lastUsedAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApiKey() {
    }

    /**
     * 创建 API Key，明文只在服务响应中返回，数据库仅保存哈希。
     */
    public ApiKey(Long id, Long tenantId, String keyName, String keyHash, String scopeConfig,
                  String keyStatus, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.keyName = keyName;
        this.keyHash = keyHash;
        this.scopeConfig = scopeConfig;
        this.keyStatus = keyStatus;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 标记最近使用时间，便于开发者设置查看接口活跃度。
     */
    public void markUsed(LocalDateTime lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }

    /**
     * 替换为已校验的规范 scope 配置，用于管理端更新和历史数据兼容迁移。
     */
    public void replaceScopeConfig(String scopeConfig) {
        this.scopeConfig = scopeConfig;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getKeyName() { return keyName; }
    public String getKeyHash() { return keyHash; }
    public String getScopeConfig() { return scopeConfig; }
    public String getKeyStatus() { return keyStatus; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getLastUsedAt() { return lastUsedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
