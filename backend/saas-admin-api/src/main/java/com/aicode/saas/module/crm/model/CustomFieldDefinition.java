package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 自定义字段定义模型，描述租户在客户、线索和商机上的扩展字段配置。
 */
@TableName("crm_custom_field_definition")
public class CustomFieldDefinition {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String fieldCode;
    private String fieldName;
    private String fieldType;
    private String optionConfig;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public CustomFieldDefinition() {
    }

    /**
     * 创建自定义字段定义，字段编码在租户和对象类型内保持唯一。
     */
    public CustomFieldDefinition(Long id, Long tenantId, String objectType, String fieldCode,
                                 String fieldName, String fieldType, String optionConfig) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.fieldCode = fieldCode;
        this.fieldName = fieldName;
        this.fieldType = fieldType;
        this.optionConfig = optionConfig;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getFieldCode() { return fieldCode; }
    public String getFieldName() { return fieldName; }
    public String getFieldType() { return fieldType; }
    public String getOptionConfig() { return optionConfig; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
