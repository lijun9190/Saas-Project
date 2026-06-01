package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 行业模板模型，保存预置字段、布局、销售阶段和自动化示例配置。
 */
@TableName("crm_industry_template")
public class IndustryTemplate {
    @TableId
    private Long id;
    private String templateCode;
    private String templateName;
    private String templateCategory;
    private String fieldConfig;
    private String layoutConfig;
    private String salesStageConfig;
    private String automationConfig;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public IndustryTemplate() {
    }

    /**
     * 创建行业模板，模板配置以 JSON 文本保存并由套用服务解释。
     */
    public IndustryTemplate(Long id, String templateCode, String templateName, String templateCategory,
                            String fieldConfig, String layoutConfig, String salesStageConfig,
                            String automationConfig) {
        this.id = id;
        this.templateCode = templateCode;
        this.templateName = templateName;
        this.templateCategory = templateCategory;
        this.fieldConfig = fieldConfig;
        this.layoutConfig = layoutConfig;
        this.salesStageConfig = salesStageConfig;
        this.automationConfig = automationConfig;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public String getTemplateCode() { return templateCode; }
    public String getTemplateName() { return templateName; }
    public String getTemplateCategory() { return templateCategory; }
    public String getFieldConfig() { return fieldConfig; }
    public String getLayoutConfig() { return layoutConfig; }
    public String getSalesStageConfig() { return salesStageConfig; }
    public String getAutomationConfig() { return automationConfig; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
