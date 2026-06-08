package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点问题处理历史模型，记录问题状态流转、处理备注和操作人。
 */
@TableName("platform_pilot_issue_history")
public class PilotIssueHistory {
    @TableId
    private Long id;
    private Long issueId;
    private Long tenantId;
    private String fromStatus;
    private String toStatus;
    private Long changedByUserId;
    private String changeRemark;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotIssueHistory() {
    }

    /**
     * 创建问题处理历史，记录状态变更前后和处理备注。
     */
    public PilotIssueHistory(Long id, Long issueId, Long tenantId, String fromStatus, String toStatus,
                             Long changedByUserId, String changeRemark) {
        this.id = id;
        this.issueId = issueId;
        this.tenantId = tenantId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedByUserId = changedByUserId;
        this.changeRemark = changeRemark;
        this.changedAt = LocalDateTime.now();
    }

    /**
     * 返回历史记录主键。
     */
    public Long getId() { return id; }

    /**
     * 返回问题编号。
     */
    public Long getIssueId() { return issueId; }

    /**
     * 返回租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回原状态。
     */
    public String getFromStatus() { return fromStatus; }

    /**
     * 返回目标状态。
     */
    public String getToStatus() { return toStatus; }

    /**
     * 返回操作人用户编号。
     */
    public Long getChangedByUserId() { return changedByUserId; }

    /**
     * 返回处理备注。
     */
    public String getChangeRemark() { return changeRemark; }

    /**
     * 返回状态变更时间。
     */
    public LocalDateTime getChangedAt() { return changedAt; }
}
