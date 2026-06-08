package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点租户当前版本模型，记录每个试点租户当前版本和最近一次升级记录引用。
 */
@TableName("platform_pilot_tenant_version_state")
public class PilotTenantVersionState {
    @TableId
    private Long id;
    private Long tenantId;
    private String currentVersionNo;
    private Long lastReleaseVersionId;
    private LocalDateTime lastUpgradedAt;
    private Long upgradedByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotTenantVersionState() {
    }

    /**
     * 创建租户版本状态，首次发布时当前版本即为本次发布版本。
     */
    public PilotTenantVersionState(Long id, Long tenantId, String currentVersionNo, Long lastReleaseVersionId,
                                   Long upgradedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.currentVersionNo = currentVersionNo;
        this.lastReleaseVersionId = lastReleaseVersionId;
        this.lastUpgradedAt = now;
        this.upgradedByUserId = upgradedByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 更新租户当前版本，并刷新最近升级人、升级时间和发布记录引用。
     */
    public void upgradeTo(String currentVersionNo, Long lastReleaseVersionId, Long upgradedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.currentVersionNo = currentVersionNo;
        this.lastReleaseVersionId = lastReleaseVersionId;
        this.upgradedByUserId = upgradedByUserId;
        this.lastUpgradedAt = now;
        this.updatedAt = now;
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }

    /**
     * 返回版本状态主键。
     */
    public Long getId() { return id; }

    /**
     * 返回租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回当前版本号。
     */
    public String getCurrentVersionNo() { return currentVersionNo; }

    /**
     * 返回最近发布记录编号。
     */
    public Long getLastReleaseVersionId() { return lastReleaseVersionId; }

    /**
     * 返回最近升级时间。
     */
    public LocalDateTime getLastUpgradedAt() { return lastUpgradedAt; }

    /**
     * 返回最近升级操作人。
     */
    public Long getUpgradedByUserId() { return upgradedByUserId; }

    /**
     * 返回记录创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 返回记录更新时间。
     */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
