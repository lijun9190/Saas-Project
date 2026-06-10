package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 数据质量治理任务模型，统一承载扫描和导入后产生的非破坏性治理建议。
 */
@TableName("crm_data_quality_task")
public class CrmDataQualityTask {
    @TableId
    private Long id;
    private Long tenantId;
    private String taskKey;
    private String ruleCode;
    private String issueType;
    private String issueLabel;
    private String objectType;
    private Long objectId;
    private Long ownerUserId;
    private String fieldCode;
    private String issueSummary;
    private String suggestedAction;
    private String status;
    private String sourceType;
    private Long sourceId;
    private Integer sourceLineNumber;
    private Long createdByUserId;
    private Long handledByUserId;
    private LocalDateTime handledAt;
    private String handleRemark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public CrmDataQualityTask() {
    }

    /**
     * 创建数据质量治理任务，任务键由服务端生成用于幂等扫描。
     */
    public CrmDataQualityTask(Long id, Long tenantId, String taskKey, String issueType, String issueLabel,
                              String objectType, Long objectId, Long ownerUserId, String fieldCode,
                              String issueSummary, String suggestedAction, String status,
                              String sourceType, Long sourceId, Integer sourceLineNumber, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.taskKey = taskKey;
        this.ruleCode = issueType;
        this.issueType = issueType;
        this.issueLabel = issueLabel;
        this.objectType = objectType;
        this.objectId = objectId;
        this.ownerUserId = ownerUserId;
        this.fieldCode = fieldCode;
        this.issueSummary = issueSummary;
        this.suggestedAction = suggestedAction;
        this.status = status == null ? "pending" : status;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.sourceLineNumber = sourceLineNumber;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getTaskKey() { return taskKey; }
    public String getRuleCode() { return ruleCode; }
    public String getIssueType() { return issueType; }
    public String getIssueLabel() { return issueLabel; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getFieldCode() { return fieldCode; }
    public String getIssueSummary() { return issueSummary; }
    public String getSuggestedAction() { return suggestedAction; }
    public String getStatus() { return status; }
    public String getSourceType() { return sourceType; }
    public Long getSourceId() { return sourceId; }
    public Integer getSourceLineNumber() { return sourceLineNumber; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public Long getHandledByUserId() { return handledByUserId; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public String getHandleRemark() { return handleRemark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
