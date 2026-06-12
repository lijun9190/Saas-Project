package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 销售内容模型，统一保存站内话术、报价说明、续约模板和工单处理模板。
 */
@TableName("crm_sales_content")
public class SalesContent {
    @TableId
    private Long id;
    private Long tenantId;
    private String contentCode;
    private String contentType;
    private String title;
    private String contentBody;
    private String applicableIndustries;
    private String applicableStages;
    private String applicableCustomerTypes;
    private String visibleRoles;
    private Boolean enabled;
    private Integer versionNo;
    private Integer sortOrder;
    private Long createdByUserId;
    private Long updatedByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public SalesContent() {
    }

    /**
     * 创建租户销售内容，版本从 1 开始且默认启用。
     */
    public SalesContent(Long id, Long tenantId, String contentCode, String contentType, String title,
                        String contentBody, String applicableIndustries, String applicableStages,
                        String applicableCustomerTypes, String visibleRoles, Integer sortOrder,
                        Long actorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.contentCode = contentCode;
        this.contentType = contentType;
        this.title = title;
        this.contentBody = contentBody;
        this.applicableIndustries = applicableIndustries;
        this.applicableStages = applicableStages;
        this.applicableCustomerTypes = applicableCustomerTypes;
        this.visibleRoles = visibleRoles;
        this.enabled = true;
        this.versionNo = 1;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.createdByUserId = actorUserId;
        this.updatedByUserId = actorUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新内容并递增版本，历史使用记录仍引用同一内容编号。
     */
    public void update(String contentType, String title, String contentBody, String applicableIndustries,
                       String applicableStages, String applicableCustomerTypes, String visibleRoles,
                       Integer sortOrder, Long actorUserId) {
        this.contentType = contentType;
        this.title = title;
        this.contentBody = contentBody;
        this.applicableIndustries = applicableIndustries;
        this.applicableStages = applicableStages;
        this.applicableCustomerTypes = applicableCustomerTypes;
        this.visibleRoles = visibleRoles;
        this.sortOrder = sortOrder == null ? 0 : sortOrder;
        this.versionNo = this.versionNo == null ? 1 : this.versionNo + 1;
        this.updatedByUserId = actorUserId;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 调整启停状态，停用只影响后续推荐，不删除历史引用。
     */
    public void changeEnabled(boolean enabled, Long actorUserId) {
        this.enabled = enabled;
        this.updatedByUserId = actorUserId;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getContentCode() { return contentCode; }
    public String getContentType() { return contentType; }
    public String getTitle() { return title; }
    public String getContentBody() { return contentBody; }
    public String getApplicableIndustries() { return applicableIndustries; }
    public String getApplicableStages() { return applicableStages; }
    public String getApplicableCustomerTypes() { return applicableCustomerTypes; }
    public String getVisibleRoles() { return visibleRoles; }
    public Boolean getEnabled() { return enabled; }
    public Integer getVersionNo() { return versionNo; }
    public Integer getSortOrder() { return sortOrder; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public Long getUpdatedByUserId() { return updatedByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
