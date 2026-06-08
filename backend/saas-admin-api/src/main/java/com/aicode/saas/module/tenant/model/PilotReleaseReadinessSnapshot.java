package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点发布前检查快照模型，保存平台手动刷新时形成的脱敏准入摘要。
 */
@TableName("platform_pilot_release_readiness_snapshot")
public class PilotReleaseReadinessSnapshot {
    @TableId
    private Long id;
    private Long tenantId;
    private String readinessStatus;
    private Integer blockingCount;
    private Integer warningCount;
    private String summaryJson;
    private Long refreshedByUserId;
    private LocalDateTime refreshedAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotReleaseReadinessSnapshot() {
    }

    /**
     * 创建发布前检查快照，摘要 JSON 已由服务层裁剪为平台可见聚合字段。
     */
    public PilotReleaseReadinessSnapshot(Long id, Long tenantId, String readinessStatus, Integer blockingCount,
                                         Integer warningCount, String summaryJson, Long refreshedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.readinessStatus = readinessStatus;
        this.blockingCount = blockingCount == null ? 0 : blockingCount;
        this.warningCount = warningCount == null ? 0 : warningCount;
        this.summaryJson = summaryJson;
        this.refreshedByUserId = refreshedByUserId;
        this.refreshedAt = now;
        this.createdAt = now;
    }

    /**
     * 返回快照主键。
     */
    public Long getId() { return id; }

    /**
     * 返回快照所属租户。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回准入结论。
     */
    public String getReadinessStatus() { return readinessStatus; }

    /**
     * 返回阻塞项数量。
     */
    public Integer getBlockingCount() { return blockingCount; }

    /**
     * 返回警告项数量。
     */
    public Integer getWarningCount() { return warningCount; }

    /**
     * 返回脱敏聚合摘要 JSON。
     */
    public String getSummaryJson() { return summaryJson; }

    /**
     * 返回刷新人用户编号。
     */
    public Long getRefreshedByUserId() { return refreshedByUserId; }

    /**
     * 返回刷新时间。
     */
    public LocalDateTime getRefreshedAt() { return refreshedAt; }

    /**
     * 返回记录创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }
}
