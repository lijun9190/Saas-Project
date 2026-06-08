package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点租户版本升级历史模型，保存租户每次被纳入试点版本发布时的升级前后版本。
 */
@TableName("platform_pilot_tenant_version_history")
public class PilotTenantVersionHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long releaseVersionId;
    private String previousVersionNo;
    private String versionNo;
    private Long upgradedByUserId;
    private LocalDateTime upgradedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotTenantVersionHistory() {
    }

    /**
     * 创建租户版本升级历史，记录升级前版本、升级后版本和操作人。
     */
    public PilotTenantVersionHistory(Long id, Long tenantId, Long releaseVersionId, String previousVersionNo,
                                     String versionNo, Long upgradedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.releaseVersionId = releaseVersionId;
        this.previousVersionNo = previousVersionNo;
        this.versionNo = versionNo;
        this.upgradedByUserId = upgradedByUserId;
        this.upgradedAt = LocalDateTime.now();
    }

    /**
     * 返回升级历史主键。
     */
    public Long getId() { return id; }

    /**
     * 返回租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回关联发布记录编号。
     */
    public Long getReleaseVersionId() { return releaseVersionId; }

    /**
     * 返回升级前版本号。
     */
    public String getPreviousVersionNo() { return previousVersionNo; }

    /**
     * 返回升级后版本号。
     */
    public String getVersionNo() { return versionNo; }

    /**
     * 返回升级操作人。
     */
    public Long getUpgradedByUserId() { return upgradedByUserId; }

    /**
     * 返回升级时间。
     */
    public LocalDateTime getUpgradedAt() { return upgradedAt; }
}
