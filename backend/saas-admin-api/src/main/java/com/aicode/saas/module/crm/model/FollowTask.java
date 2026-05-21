package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 跟进任务模型，承载销售每天需要完成的线索、客户或商机跟进行动。
 */
@TableName("crm_follow_task")
public class FollowTask {
    @TableId
    private Long id;
    private Long tenantId;
    private Long ownerUserId;
    private String sourceType;
    private Long sourceId;
    private String title;
    private String content;
    private LocalDateTime dueAt;
    private String status;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_follow_task 表时由框架填充字段。
     */
    public FollowTask() {
    }

    /**
     * 创建跟进任务，租户、负责人和来源对象必须由服务端可信上下文或已校验业务对象决定。
     */
    public FollowTask(Long id, Long tenantId, Long ownerUserId, String sourceType, Long sourceId,
                      String title, String content, LocalDateTime dueAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.ownerUserId = ownerUserId;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.title = title;
        this.content = content;
        this.dueAt = dueAt;
        this.status = "pending";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 标记任务完成，保留完成时间用于今日已完成列表和团队过程统计。
     */
    public void complete(LocalDateTime completedAt) {
        this.status = "completed";
        this.completedAt = completedAt;
        this.updatedAt = completedAt;
    }

    /**
     * 延期未完成任务，保留 pending 状态，让销售稍后继续在待办范围内处理。
     */
    public void postpone(LocalDateTime dueAt, LocalDateTime updatedAt) {
        this.status = "pending";
        this.dueAt = dueAt;
        this.updatedAt = updatedAt;
    }

    /**
     * 同步自动任务的新截止时间，保持 pending 状态用于今日待办继续追踪。
     */
    public void reschedule(LocalDateTime dueAt, LocalDateTime updatedAt) {
        this.status = "pending";
        this.dueAt = dueAt;
        this.updatedAt = updatedAt;
    }

    /**
     * 关闭无需继续处理的任务，避免它继续出现在今日待办和逾期列表中。
     */
    public void close(LocalDateTime updatedAt) {
        this.status = "closed";
        this.completedAt = null;
        this.updatedAt = updatedAt;
    }

    /**
     * 重开已完成或已关闭任务，重新进入待办队列并清除完成时间。
     */
    public void reopen(LocalDateTime updatedAt) {
        this.status = "pending";
        this.completedAt = null;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getSourceType() { return sourceType; }
    public Long getSourceId() { return sourceId; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public LocalDateTime getDueAt() { return dueAt; }
    public String getStatus() { return status; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
