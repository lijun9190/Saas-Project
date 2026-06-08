package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点问题记录模型，保存试点问题分类、优先级、严重级别、状态和后续处理基础字段。
 */
@TableName("platform_pilot_issue")
public class PilotIssue {
    @TableId
    private Long id;
    private Long tenantId;
    private Long submittedByUserId;
    private String source;
    private String category;
    private String priority;
    private String severity;
    private String status;
    private String title;
    private String description;
    private String relatedModule;
    private Long ownerUserId;
    private Boolean blockingPilot;
    private Long duplicateOfIssueId;
    private String processingRemark;
    private String closeReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotIssue() {
    }

    /**
     * 创建试点问题，基础文本和枚举字段已由服务层完成安全校验。
     */
    public PilotIssue(Long id, Long tenantId, Long submittedByUserId, String source, String category,
                      String priority, String severity, String status, String title, String description,
                      String relatedModule) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.submittedByUserId = submittedByUserId;
        this.source = source;
        this.category = category;
        this.priority = priority;
        this.severity = severity;
        this.status = status;
        this.title = title;
        this.description = description;
        this.relatedModule = relatedModule;
        this.blockingPilot = false;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 更新问题处理扩展字段，供后续处理流程记录负责人、阻塞和关闭原因。
     */
    public void markHandling(Long ownerUserId, Boolean blockingPilot, Long duplicateOfIssueId,
                             String processingRemark, String closeReason) {
        this.ownerUserId = ownerUserId;
        this.blockingPilot = blockingPilot == null ? Boolean.FALSE : blockingPilot;
        this.duplicateOfIssueId = duplicateOfIssueId;
        this.processingRemark = processingRemark;
        this.closeReason = closeReason;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新问题处理流转字段，优先级、状态、负责人和阻塞标记由平台运营维护。
     */
    public void updateHandling(String priority, String status, Long ownerUserId, Boolean blockingPilot,
                               Long duplicateOfIssueId, String processingRemark, String closeReason) {
        this.priority = priority;
        this.status = status;
        markHandling(ownerUserId, blockingPilot, duplicateOfIssueId, processingRemark, closeReason);
    }

    /**
     * 返回问题主键。
     */
    public Long getId() { return id; }

    /**
     * 返回问题所属租户。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回提交人用户编号。
     */
    public Long getSubmittedByUserId() { return submittedByUserId; }

    /**
     * 返回问题来源。
     */
    public String getSource() { return source; }

    /**
     * 返回问题分类。
     */
    public String getCategory() { return category; }

    /**
     * 返回问题优先级。
     */
    public String getPriority() { return priority; }

    /**
     * 返回严重级别。
     */
    public String getSeverity() { return severity; }

    /**
     * 返回当前状态。
     */
    public String getStatus() { return status; }

    /**
     * 返回标题。
     */
    public String getTitle() { return title; }

    /**
     * 返回描述。
     */
    public String getDescription() { return description; }

    /**
     * 返回关联模块。
     */
    public String getRelatedModule() { return relatedModule; }

    /**
     * 返回负责人用户编号。
     */
    public Long getOwnerUserId() { return ownerUserId; }

    /**
     * 返回是否阻塞试点。
     */
    public Boolean getBlockingPilot() { return blockingPilot; }

    /**
     * 返回重复问题原问题编号。
     */
    public Long getDuplicateOfIssueId() { return duplicateOfIssueId; }

    /**
     * 返回处理备注。
     */
    public String getProcessingRemark() { return processingRemark; }

    /**
     * 返回关闭原因。
     */
    public String getCloseReason() { return closeReason; }

    /**
     * 返回创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 返回更新时间。
     */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
