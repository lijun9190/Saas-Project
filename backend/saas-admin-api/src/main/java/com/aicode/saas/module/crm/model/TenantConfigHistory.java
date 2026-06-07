package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户配置历史模型，结构化记录配置变更前后值、原因、影响范围和操作者。
 */
@TableName("crm_tenant_config_history")
public class TenantConfigHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private String configCategory;
    private String configKey;
    private String changeType;
    private String beforeValue;
    private String afterValue;
    private String reason;
    private String impactScope;
    private Long actorUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantConfigHistory() {
    }

    /**
     * 创建配置历史记录，敏感内容由上层服务脱敏后再传入。
     */
    public TenantConfigHistory(Long id, Long tenantId, String configCategory, String configKey,
                               String changeType, String beforeValue, String afterValue,
                               String reason, String impactScope, Long actorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.configCategory = configCategory;
        this.configKey = configKey;
        this.changeType = changeType;
        this.beforeValue = beforeValue;
        this.afterValue = afterValue;
        this.reason = reason;
        this.impactScope = impactScope;
        this.actorUserId = actorUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getConfigCategory() { return configCategory; }
    public String getConfigKey() { return configKey; }
    public String getChangeType() { return changeType; }
    public String getBeforeValue() { return beforeValue; }
    public String getAfterValue() { return afterValue; }
    public String getReason() { return reason; }
    public String getImpactScope() { return impactScope; }
    public Long getActorUserId() { return actorUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
