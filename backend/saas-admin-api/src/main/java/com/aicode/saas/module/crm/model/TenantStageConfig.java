package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户阶段配置模型，保存销售、生命周期、工单和合同状态展示口径。
 */
@TableName("crm_tenant_stage_config")
public class TenantStageConfig {
    @TableId
    private Long id;
    private Long tenantId;
    private String stageGroup;
    private String stageCode;
    private String stageName;
    private String stageType;
    private Integer sortOrder;
    private Boolean defaultStage;
    private Boolean enabled;
    private Boolean builtIn;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantStageConfig() {
    }

    /**
     * 创建阶段配置，阶段组限定在受控 CRM 业务流程内。
     */
    public TenantStageConfig(Long id, Long tenantId, String stageGroup, String stageCode, String stageName,
                             String stageType, Integer sortOrder, Boolean defaultStage, Boolean enabled,
                             Boolean builtIn) {
        this.id = id;
        this.tenantId = tenantId;
        this.stageGroup = stageGroup;
        this.stageCode = stageCode;
        this.stageName = stageName;
        this.stageType = stageType;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.defaultStage = defaultStage != null && defaultStage;
        this.enabled = enabled == null || enabled;
        this.builtIn = builtIn != null && builtIn;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 调整阶段启停状态，默认阶段停用前必须由服务层校验依赖。
     */
    public void changeEnabled(boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getStageGroup() { return stageGroup; }
    public String getStageCode() { return stageCode; }
    public String getStageName() { return stageName; }
    public String getStageType() { return stageType; }
    public Integer getSortOrder() { return sortOrder == null ? 0 : sortOrder; }
    public Boolean getDefaultStage() { return defaultStage != null && defaultStage; }
    public Boolean getEnabled() { return enabled == null || enabled; }
    public Boolean getBuiltIn() { return builtIn != null && builtIn; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
