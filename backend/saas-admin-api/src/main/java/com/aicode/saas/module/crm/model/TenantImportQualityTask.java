package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户导入数据质量任务模型，记录导入问题的对象上下文和受控处理状态。
 */
@TableName("crm_import_quality_task")
public class TenantImportQualityTask {
    @TableId
    private Long id;
    private Long tenantId;
    private Long importJobId;
    private String taskKey;
    private String objectType;
    private Long objectId;
    private Integer lineNumber;
    private String issueType;
    private String issueLabel;
    private String fieldCode;
    private String issueSummary;
    private String status;
    private String routePath;
    private Long createdByUserId;
    private Long resolvedByUserId;
    private LocalDateTime resolvedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantImportQualityTask() {
    }

    /**
     * 创建待处理质量任务，租户、任务键和问题摘要均由服务端生成。
     */
    public TenantImportQualityTask(Long id, Long tenantId, Long importJobId, String taskKey,
                                   String objectType, Long objectId, Integer lineNumber,
                                   String issueType, String issueLabel, String fieldCode,
                                   String issueSummary, String status, String routePath,
                                   Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.importJobId = importJobId;
        this.taskKey = taskKey;
        this.objectType = objectType;
        this.objectId = objectId;
        this.lineNumber = lineNumber;
        this.issueType = issueType;
        this.issueLabel = issueLabel;
        this.fieldCode = fieldCode;
        this.issueSummary = issueSummary;
        this.status = status;
        this.routePath = routePath;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新受控处理状态，重新打开任务时清除处理人和处理时间。
     */
    public void updateStatus(String status, Long actorUserId) {
        this.status = status;
        if ("pending".equals(status)) {
            this.resolvedByUserId = null;
            this.resolvedAt = null;
        } else {
            this.resolvedByUserId = actorUserId;
            this.resolvedAt = LocalDateTime.now();
        }
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getImportJobId() { return importJobId; }
    public String getTaskKey() { return taskKey; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Integer getLineNumber() { return lineNumber; }
    public String getIssueType() { return issueType; }
    public String getIssueLabel() { return issueLabel; }
    public String getFieldCode() { return fieldCode; }
    public String getIssueSummary() { return issueSummary; }
    public String getStatus() { return status; }
    public String getRoutePath() { return routePath; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public Long getResolvedByUserId() { return resolvedByUserId; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
