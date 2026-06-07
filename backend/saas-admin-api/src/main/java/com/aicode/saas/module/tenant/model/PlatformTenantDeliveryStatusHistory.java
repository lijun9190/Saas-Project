package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 平台租户交付状态历史模型，保存每次交付阶段流转的前后状态和操作依据。
 */
@TableName("platform_tenant_delivery_status_history")
public class PlatformTenantDeliveryStatusHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private String fromStatus;
    private String toStatus;
    private String reason;
    private Long changedByUserId;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PlatformTenantDeliveryStatusHistory() {
    }

    /**
     * 创建交付状态历史记录，平台运营每次手动流转都必须留痕。
     */
    public PlatformTenantDeliveryStatusHistory(Long id, Long tenantId, String fromStatus, String toStatus,
                                               String reason, Long changedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.reason = reason;
        this.changedByUserId = changedByUserId;
        this.changedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getReason() { return reason; }
    public Long getChangedByUserId() { return changedByUserId; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
