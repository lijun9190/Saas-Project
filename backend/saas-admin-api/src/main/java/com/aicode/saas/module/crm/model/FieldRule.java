package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 字段规则模型，描述字段必填和条件显隐的服务端配置。
 */
@TableName("crm_field_rule")
public class FieldRule {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String ruleType;
    private String fieldCode;
    private String conditionStatus;
    private String conditionStage;
    private String conditionRole;
    private String ruleConfig;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public FieldRule() {
    }

    /**
     * 创建字段规则，条件为空表示对该对象类型全局生效。
     */
    public FieldRule(Long id, Long tenantId, String objectType, String ruleType, String fieldCode,
                     String conditionStatus, String conditionStage, String conditionRole,
                     String ruleConfig, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.ruleType = ruleType;
        this.fieldCode = fieldCode;
        this.conditionStatus = conditionStatus;
        this.conditionStage = conditionStage;
        this.conditionRole = conditionRole;
        this.ruleConfig = ruleConfig;
        this.status = status == null ? "active" : status;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getRuleType() { return ruleType; }
    public String getFieldCode() { return fieldCode; }
    public String getConditionStatus() { return conditionStatus; }
    public String getConditionStage() { return conditionStage; }
    public String getConditionRole() { return conditionRole; }
    public String getRuleConfig() { return ruleConfig; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
