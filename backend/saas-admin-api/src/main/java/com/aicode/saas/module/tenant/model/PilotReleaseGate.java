package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点发布门禁模型，记录单个租户在准商业试点发布前每个准入项的检查状态和豁免依据。
 */
@TableName("platform_pilot_release_gate")
public class PilotReleaseGate {
    @TableId
    private Long id;
    private Long tenantId;
    private String gateItem;
    private String status;
    private Long checkedByUserId;
    private LocalDateTime checkedAt;
    private String blockReason;
    private String passRemark;
    private String waiverReason;
    private Long waiverApprovedByUserId;
    private LocalDateTime waiverValidUntil;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotReleaseGate() {
    }

    /**
     * 创建租户门禁项，首次初始化统一处于未检查状态。
     */
    public PilotReleaseGate(Long id, Long tenantId, String gateItem) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.gateItem = gateItem;
        this.status = "unchecked";
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 标记普通门禁状态，阻塞状态保存阻塞原因，非豁免状态会清空历史豁免字段。
     */
    public void markStatus(String status, Long checkedByUserId, String blockReason, String passRemark) {
        LocalDateTime now = LocalDateTime.now();
        this.status = status;
        this.checkedByUserId = checkedByUserId;
        this.checkedAt = now;
        this.blockReason = "blocked".equals(status) ? blockReason : null;
        this.passRemark = passRemark;
        this.waiverReason = null;
        this.waiverApprovedByUserId = null;
        this.waiverValidUntil = null;
        this.updatedAt = now;
    }

    /**
     * 标记门禁豁免，必须保留原因、审批人和有效期，便于试点发布前复核。
     */
    public void markWaived(Long checkedByUserId, String waiverReason, Long waiverApprovedByUserId,
                           LocalDateTime waiverValidUntil, String passRemark) {
        LocalDateTime now = LocalDateTime.now();
        this.status = "waived";
        this.checkedByUserId = checkedByUserId;
        this.checkedAt = now;
        this.blockReason = null;
        this.passRemark = passRemark;
        this.waiverReason = waiverReason;
        this.waiverApprovedByUserId = waiverApprovedByUserId;
        this.waiverValidUntil = waiverValidUntil;
        this.updatedAt = now;
    }

    /**
     * 重置门禁为未检查状态，清空检查结论和豁免字段，供平台重新启动准入核对。
     */
    public void resetUnchecked() {
        this.status = "unchecked";
        this.checkedByUserId = null;
        this.checkedAt = null;
        this.blockReason = null;
        this.passRemark = null;
        this.waiverReason = null;
        this.waiverApprovedByUserId = null;
        this.waiverValidUntil = null;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 返回门禁记录主键。
     */
    public Long getId() { return id; }

    /**
     * 返回门禁所属租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回门禁项编码。
     */
    public String getGateItem() { return gateItem; }

    /**
     * 返回当前门禁状态。
     */
    public String getStatus() { return status; }

    /**
     * 返回最近检查人用户编号。
     */
    public Long getCheckedByUserId() { return checkedByUserId; }

    /**
     * 返回最近检查时间。
     */
    public LocalDateTime getCheckedAt() { return checkedAt; }

    /**
     * 返回阻塞原因。
     */
    public String getBlockReason() { return blockReason; }

    /**
     * 返回通过或警告备注。
     */
    public String getPassRemark() { return passRemark; }

    /**
     * 返回豁免原因。
     */
    public String getWaiverReason() { return waiverReason; }

    /**
     * 返回豁免审批人用户编号。
     */
    public Long getWaiverApprovedByUserId() { return waiverApprovedByUserId; }

    /**
     * 返回豁免有效期。
     */
    public LocalDateTime getWaiverValidUntil() { return waiverValidUntil; }

    /**
     * 返回记录创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 返回记录更新时间。
     */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
