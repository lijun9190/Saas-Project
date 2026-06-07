package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户业务配置模型，保存平台默认配置和租户覆盖配置的分类、键、值与版本。
 */
@TableName("crm_tenant_business_config")
public class TenantBusinessConfig {
    @TableId
    private Long id;
    private Long tenantId;
    private String configCategory;
    private String configKey;
    private String configValue;
    private Boolean enabled;
    private Integer version;
    @TableField("config_source")
    private String source;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantBusinessConfig() {
    }

    /**
     * 创建配置记录，平台默认配置 tenantId 为空，租户覆盖配置绑定当前登录租户。
     */
    public TenantBusinessConfig(Long id, Long tenantId, String configCategory, String configKey,
                                String configValue, Boolean enabled, Integer version, String source) {
        this.id = id;
        this.tenantId = tenantId;
        this.configCategory = configCategory;
        this.configKey = configKey;
        this.configValue = configValue;
        this.enabled = enabled == null || enabled;
        this.version = version == null || version <= 0 ? 1 : version;
        this.source = source == null || source.trim().isEmpty() ? "tenant" : source.trim();
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新租户覆盖配置值并递增版本，平台默认配置不通过该方法变更。
     */
    public void changeTenantValue(String configValue, Boolean enabled) {
        this.configValue = configValue;
        this.enabled = enabled == null || enabled;
        this.version = getVersion() + 1;
        this.source = "tenant";
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getConfigCategory() { return configCategory; }
    public String getConfigKey() { return configKey; }
    public String getConfigValue() { return configValue; }
    public Boolean getEnabled() { return enabled == null || enabled; }
    public Integer getVersion() { return version == null || version <= 0 ? 1 : version; }
    public String getSource() { return source == null ? "tenant" : source; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
