package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 离线草稿模型，保存移动端表单业务字段、来源页面和提交状态，便于后续恢复与失败重试。
 */
@TableName("crm_offline_draft")
public class OfflineDraft {
    @TableId
    private Long id;
    private Long tenantId;
    private Long userId;
    private String objectType;
    private Long objectId;
    private String sourcePage;
    private String draftContentJson;
    private String submitStatus;
    private String failureReason;
    private LocalDateTime lastEditedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public OfflineDraft() {
    }

    /**
     * 创建离线草稿，只保存业务 JSON，不保存登录凭据、Token 或文件存储键。
     */
    public OfflineDraft(Long id, Long tenantId, Long userId, String objectType, Long objectId,
                        String sourcePage, String draftContentJson, String submitStatus, String failureReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.sourcePage = sourcePage;
        this.draftContentJson = draftContentJson;
        this.submitStatus = submitStatus == null ? "draft" : submitStatus;
        this.failureReason = failureReason;
        this.lastEditedAt = LocalDateTime.now();
        this.createdAt = this.lastEditedAt;
        this.updatedAt = this.lastEditedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getUserId() { return userId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public String getSourcePage() { return sourcePage; }
    public String getDraftContentJson() { return draftContentJson; }
    public String getSubmitStatus() { return submitStatus; }
    public String getFailureReason() { return failureReason; }
    public LocalDateTime getLastEditedAt() { return lastEditedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
