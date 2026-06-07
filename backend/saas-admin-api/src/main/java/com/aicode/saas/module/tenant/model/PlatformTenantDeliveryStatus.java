package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 平台租户交付状态模型，记录平台运营侧当前交付阶段和最近一次流转依据。
 */
@TableName("platform_tenant_delivery_status")
public class PlatformTenantDeliveryStatus {
    @TableId
    private Long id;
    private Long tenantId;
    private String deliveryStatus;
    private String previousStatus;
    private String reason;
    private Long changedByUserId;
    private LocalDateTime changedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PlatformTenantDeliveryStatus() {
    }

    /**
     * 创建租户交付当前状态记录，首次创建时上一状态可以为空。
     */
    public PlatformTenantDeliveryStatus(Long id, Long tenantId, String deliveryStatus, String previousStatus,
                                        String reason, Long changedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.deliveryStatus = deliveryStatus;
        this.previousStatus = previousStatus;
        this.reason = reason;
        this.changedByUserId = changedByUserId;
        this.changedAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 流转交付状态，保留变更前状态并刷新操作者、原因和时间。
     */
    public void changeDeliveryStatus(String deliveryStatus, String reason, Long changedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.previousStatus = this.deliveryStatus;
        this.deliveryStatus = deliveryStatus;
        this.reason = reason;
        this.changedByUserId = changedByUserId;
        this.changedAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public String getPreviousStatus() { return previousStatus; }
    public String getReason() { return reason; }
    public Long getChangedByUserId() { return changedByUserId; }
    public LocalDateTime getChangedAt() { return changedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
