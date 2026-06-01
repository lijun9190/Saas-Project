package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 审批操作记录模型，保存提交、通过和拒绝等关键审批动作。
 */
@TableName("crm_approval_action_record")
public class ApprovalActionRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private Long instanceId;
    private Long actorUserId;
    private String actionType;
    private String actionComment;
    private String fromStatus;
    private String toStatus;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApprovalActionRecord() {
    }

    /**
     * 创建审批操作记录，保留状态变化前后值便于审计和排障。
     */
    public ApprovalActionRecord(Long id, Long tenantId, Long instanceId, Long actorUserId,
                                String actionType, String actionComment, String fromStatus, String toStatus) {
        this.id = id;
        this.tenantId = tenantId;
        this.instanceId = instanceId;
        this.actorUserId = actorUserId;
        this.actionType = actionType;
        this.actionComment = actionComment;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getInstanceId() { return instanceId; }
    public Long getActorUserId() { return actorUserId; }
    public String getActionType() { return actionType; }
    public String getActionComment() { return actionComment; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
