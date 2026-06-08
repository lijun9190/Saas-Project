package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点租户验收状态历史模型，记录每次验收状态变更的前后状态和处理结论。
 */
@TableName("platform_pilot_tenant_acceptance_history")
public class PilotTenantAcceptanceHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private String previousStatus;
    private String targetStatus;
    private Long acceptanceOwnerUserId;
    private LocalDateTime acceptanceAt;
    private String conclusion;
    private String remark;
    private Long changedByUserId;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotTenantAcceptanceHistory() {
    }

    /**
     * 创建验收状态历史，记录操作者、验收负责人、结论和备注。
     */
    public PilotTenantAcceptanceHistory(Long id, Long tenantId, String previousStatus, String targetStatus,
                                        Long acceptanceOwnerUserId, LocalDateTime acceptanceAt,
                                        String conclusion, String remark, Long changedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.previousStatus = previousStatus;
        this.targetStatus = targetStatus;
        this.acceptanceOwnerUserId = acceptanceOwnerUserId;
        this.acceptanceAt = acceptanceAt == null ? LocalDateTime.now() : acceptanceAt;
        this.conclusion = conclusion;
        this.remark = remark;
        this.changedByUserId = changedByUserId;
        this.changedAt = LocalDateTime.now();
    }

    /**
     * 返回历史主键。
     */
    public Long getId() { return id; }

    /**
     * 返回租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回变更前状态。
     */
    public String getPreviousStatus() { return previousStatus; }

    /**
     * 返回变更后状态。
     */
    public String getTargetStatus() { return targetStatus; }

    /**
     * 返回验收负责人用户编号。
     */
    public Long getAcceptanceOwnerUserId() { return acceptanceOwnerUserId; }

    /**
     * 返回验收时间。
     */
    public LocalDateTime getAcceptanceAt() { return acceptanceAt; }

    /**
     * 返回验收结论。
     */
    public String getConclusion() { return conclusion; }

    /**
     * 返回验收备注。
     */
    public String getRemark() { return remark; }

    /**
     * 返回状态变更人用户编号。
     */
    public Long getChangedByUserId() { return changedByUserId; }

    /**
     * 返回状态变更时间。
     */
    public LocalDateTime getChangedAt() { return changedAt; }
}
