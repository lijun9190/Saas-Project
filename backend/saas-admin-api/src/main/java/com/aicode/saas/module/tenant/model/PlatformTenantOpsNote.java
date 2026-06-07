package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 平台租户运营备注模型，记录平台运营对租户交付问题、处理结果和下一步跟进的内部备注。
 */
@TableName("platform_tenant_ops_note")
public class PlatformTenantOpsNote {
    @TableId
    private Long id;
    private Long tenantId;
    private String noteType;
    private String content;
    private String issue;
    private String result;
    private LocalDateTime nextFollowAt;
    private Long createdByUserId;
    private Boolean deleted;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询平台运营备注时由框架填充字段。
     */
    public PlatformTenantOpsNote() {
    }

    /**
     * 创建平台运营备注，租户、操作者和跟进时间均来自服务端已校验的平台上下文。
     */
    public PlatformTenantOpsNote(Long id, Long tenantId, String noteType, String content, String issue,
                                 String result, LocalDateTime nextFollowAt, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.noteType = noteType == null || noteType.trim().isEmpty() ? "follow_up" : noteType.trim();
        this.content = content;
        this.issue = issue;
        this.result = result;
        this.nextFollowAt = nextFollowAt;
        this.createdByUserId = createdByUserId;
        this.deleted = false;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新下一步跟进时间，用于平台运营调整备注关联待办的截止时间。
     */
    public void updateNextFollowAt(LocalDateTime nextFollowAt, LocalDateTime updatedAt) {
        this.nextFollowAt = nextFollowAt;
        this.updatedAt = updatedAt;
    }

    /**
     * 标记运营备注软删除，保留创建信息便于平台审计追溯。
     */
    public void markDeleted(Long actorUserId, LocalDateTime deletedAt) {
        this.deleted = true;
        this.deletedBy = actorUserId;
        this.deletedAt = deletedAt;
        this.updatedAt = deletedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getNoteType() { return noteType; }
    public String getContent() { return content; }
    public String getIssue() { return issue; }
    public String getResult() { return result; }
    public LocalDateTime getNextFollowAt() { return nextFollowAt; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public boolean isDeleted() { return Boolean.TRUE.equals(deleted); }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public Long getDeletedBy() { return deletedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
