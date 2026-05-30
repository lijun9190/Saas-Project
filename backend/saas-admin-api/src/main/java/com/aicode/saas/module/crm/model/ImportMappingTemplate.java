package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 导入字段映射模板模型，保存租户级 CSV 表头到业务字段的映射配置。
 */
@TableName("crm_import_mapping_template")
public class ImportMappingTemplate {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String templateName;
    private String fieldMappingJson;
    private Long createdByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ImportMappingTemplate() {
    }

    /**
     * 创建租户导入字段映射模板，模板只能在当前租户和对象类型内复用。
     */
    public ImportMappingTemplate(Long id, Long tenantId, String objectType, String templateName,
                                 String fieldMappingJson, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.templateName = templateName;
        this.fieldMappingJson = fieldMappingJson;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getTemplateName() { return templateName; }
    public String getFieldMappingJson() { return fieldMappingJson; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
