package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 自定义字段值模型，保存具体客户、线索或商机上的扩展字段内容。
 */
@TableName("crm_custom_field_value")
public class CustomFieldValue {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private Long objectId;
    private Long fieldDefinitionId;
    private String fieldCode;
    private String fieldValue;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public CustomFieldValue() {
    }

    /**
     * 创建自定义字段值，租户、对象和字段定义共同决定值的隔离范围。
     */
    public CustomFieldValue(Long id, Long tenantId, String objectType, Long objectId,
                            Long fieldDefinitionId, String fieldCode, String fieldValue) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.fieldDefinitionId = fieldDefinitionId;
        this.fieldCode = fieldCode;
        this.fieldValue = fieldValue;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getFieldDefinitionId() { return fieldDefinitionId; }
    public String getFieldCode() { return fieldCode; }
    public String getFieldValue() { return fieldValue; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
