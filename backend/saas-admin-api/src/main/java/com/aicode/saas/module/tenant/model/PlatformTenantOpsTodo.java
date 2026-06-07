package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 平台租户运营待办模型，承载由运营备注下一步跟进时间生成的内部平台待办。
 */
@TableName("platform_tenant_ops_todo")
public class PlatformTenantOpsTodo {
    @TableId
    private Long id;
    private Long tenantId;
    private Long noteId;
    private Long ownerUserId;
    private String title;
    private String content;
    private LocalDateTime dueAt;
    private String status;
    private Long completedByUserId;
    private Long canceledByUserId;
    private LocalDateTime completedAt;
    private LocalDateTime canceledAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询平台运营待办时由框架填充字段。
     */
    public PlatformTenantOpsTodo() {
    }

    /**
     * 创建平台运营待办，待办只绑定平台运营备注，不进入租户 CRM 跟进任务。
     */
    public PlatformTenantOpsTodo(Long id, Long tenantId, Long noteId, Long ownerUserId, String title,
                                 String content, LocalDateTime dueAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.noteId = noteId;
        this.ownerUserId = ownerUserId;
        this.title = title;
        this.content = content;
        this.dueAt = dueAt;
        this.status = "pending";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 重新排期待办，保持待完成状态并清理完成或取消信息，避免重复生成同备注待办。
     */
    public void reschedule(LocalDateTime dueAt, String content, LocalDateTime updatedAt) {
        this.dueAt = dueAt;
        this.content = content;
        this.status = "pending";
        this.completedByUserId = null;
        this.canceledByUserId = null;
        this.completedAt = null;
        this.canceledAt = null;
        this.updatedAt = updatedAt;
    }

    /**
     * 标记平台运营待办完成，完成状态只影响平台后台待办队列。
     */
    public void complete(Long actorUserId, LocalDateTime completedAt) {
        this.status = "completed";
        this.completedByUserId = actorUserId;
        this.completedAt = completedAt;
        this.canceledByUserId = null;
        this.canceledAt = null;
        this.updatedAt = completedAt;
    }

    /**
     * 取消无需继续跟进的运营待办，取消状态只在平台后台筛选展示。
     */
    public void cancel(Long actorUserId, LocalDateTime canceledAt) {
        this.status = "canceled";
        this.canceledByUserId = actorUserId;
        this.canceledAt = canceledAt;
        this.updatedAt = canceledAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getNoteId() { return noteId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public LocalDateTime getDueAt() { return dueAt; }
    public String getStatus() { return status == null ? "pending" : status; }
    public Long getCompletedByUserId() { return completedByUserId; }
    public Long getCanceledByUserId() { return canceledByUserId; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public LocalDateTime getCanceledAt() { return canceledAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
