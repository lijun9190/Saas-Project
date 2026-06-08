package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点租户验收状态模型，记录每个试点租户当前验收状态、负责人、结论和备注。
 */
@TableName("platform_pilot_tenant_acceptance_state")
public class PilotTenantAcceptanceState {
    @TableId
    private Long id;
    private Long tenantId;
    private String acceptanceStatus;
    private Long acceptanceOwnerUserId;
    private LocalDateTime acceptanceAt;
    private String conclusion;
    private String remark;
    private Long updatedByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotTenantAcceptanceState() {
    }

    /**
     * 创建试点验收状态，验收时间缺失时使用当前时间作为状态记录时间。
     */
    public PilotTenantAcceptanceState(Long id, Long tenantId, String acceptanceStatus, Long acceptanceOwnerUserId,
                                      LocalDateTime acceptanceAt, String conclusion, String remark,
                                      Long updatedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.acceptanceStatus = acceptanceStatus;
        this.acceptanceOwnerUserId = acceptanceOwnerUserId;
        this.acceptanceAt = acceptanceAt == null ? now : acceptanceAt;
        this.conclusion = conclusion;
        this.remark = remark;
        this.updatedByUserId = updatedByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 更新试点验收状态，状态流转只改变验收字段，不影响租户主数据。
     */
    public void updateStatus(String acceptanceStatus, Long acceptanceOwnerUserId, LocalDateTime acceptanceAt,
                             String conclusion, String remark, Long updatedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.acceptanceStatus = acceptanceStatus;
        this.acceptanceOwnerUserId = acceptanceOwnerUserId;
        this.acceptanceAt = acceptanceAt == null ? now : acceptanceAt;
        this.conclusion = conclusion;
        this.remark = remark;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }

    /**
     * 返回验收状态主键。
     */
    public Long getId() { return id; }

    /**
     * 返回租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回当前验收状态。
     */
    public String getAcceptanceStatus() { return acceptanceStatus; }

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
     * 返回最近更新人用户编号。
     */
    public Long getUpdatedByUserId() { return updatedByUserId; }

    /**
     * 返回记录创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 返回记录更新时间。
     */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
