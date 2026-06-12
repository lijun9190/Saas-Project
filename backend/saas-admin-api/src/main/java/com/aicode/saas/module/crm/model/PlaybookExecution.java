package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * Playbook 执行模型，保存检查项在具体 CRM 对象上的负责人、截止时间和完成或跳过结果。
 */
@TableName("crm_playbook_execution")
public class PlaybookExecution {
    @TableId
    private Long id;
    private Long tenantId;
    private Long checklistId;
    private String objectType;
    private Long objectId;
    private String executionStatus;
    private Long ownerUserId;
    private LocalDateTime dueAt;
    private String skipReason;
    private String recommendationReason;
    private Long completedByUserId;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PlaybookExecution() {
    }

    /**
     * 为对象创建待完成检查项，负责人和推荐原因由服务端计算。
     */
    public PlaybookExecution(Long id, Long tenantId, Long checklistId, String objectType, Long objectId,
                             Long ownerUserId, LocalDateTime dueAt, String recommendationReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.checklistId = checklistId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.executionStatus = "pending";
        this.ownerUserId = ownerUserId;
        this.dueAt = dueAt;
        this.recommendationReason = recommendationReason;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 记录完成结果，清理跳过原因避免状态与原因冲突。
     */
    public void complete(Long actorUserId) {
        this.executionStatus = "completed";
        this.skipReason = null;
        this.completedByUserId = actorUserId;
        this.completedAt = LocalDateTime.now();
        this.updatedAt = this.completedAt;
    }

    /**
     * 记录跳过结果，跳过原因必须由服务层提前校验。
     */
    public void skip(Long actorUserId, String skipReason) {
        this.executionStatus = "skipped";
        this.skipReason = skipReason;
        this.completedByUserId = actorUserId;
        this.completedAt = LocalDateTime.now();
        this.updatedAt = this.completedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getChecklistId() { return checklistId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public String getExecutionStatus() { return executionStatus; }
    public Long getOwnerUserId() { return ownerUserId; }
    public LocalDateTime getDueAt() { return dueAt; }
    public String getSkipReason() { return skipReason; }
    public String getRecommendationReason() { return recommendationReason; }
    public Long getCompletedByUserId() { return completedByUserId; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
