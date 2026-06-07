package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户字段显示配置模型，保存列表字段白名单内的显隐、排序和敏感字段标记。
 */
@TableName("crm_tenant_field_config")
public class TenantFieldConfig {
    @TableId
    private Long id;
    private Long tenantId;
    private Long userId;
    private String objectType;
    private String fieldCode;
    private String displayName;
    private Boolean visible;
    private Integer sortOrder;
    private Boolean defaultHidden;
    @TableField("sensitive_field")
    private Boolean sensitive;
    private String scope;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantFieldConfig() {
    }

    /**
     * 创建字段显示配置，scope 为 tenant 时 userId 为空，scope 为 user 时绑定当前用户。
     */
    public TenantFieldConfig(Long id, Long tenantId, Long userId, String objectType, String fieldCode,
                             String displayName, Boolean visible, Integer sortOrder, Boolean defaultHidden,
                             Boolean sensitive, String scope) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.objectType = objectType;
        this.fieldCode = fieldCode;
        this.displayName = displayName;
        this.visible = visible == null || visible;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.defaultHidden = defaultHidden != null && defaultHidden;
        this.sensitive = sensitive != null && sensitive;
        this.scope = scope == null || scope.trim().isEmpty() ? "tenant" : scope.trim();
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getUserId() { return userId; }
    public String getObjectType() { return objectType; }
    public String getFieldCode() { return fieldCode; }
    public String getDisplayName() { return displayName; }
    public Boolean getVisible() { return visible == null || visible; }
    public Integer getSortOrder() { return sortOrder == null ? 0 : sortOrder; }
    public Boolean getDefaultHidden() { return defaultHidden != null && defaultHidden; }
    public Boolean getSensitive() { return sensitive != null && sensitive; }
    public String getScope() { return scope == null ? "tenant" : scope; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
