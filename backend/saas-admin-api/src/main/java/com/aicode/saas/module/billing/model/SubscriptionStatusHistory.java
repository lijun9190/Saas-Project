package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 订阅状态历史模型，记录平台每次订阅状态变更的前后状态、原因和操作者。
 */
@TableName("billing_subscription_status_history")
public class SubscriptionStatusHistory {
    @TableId
    private Long id;
    private Long subscriptionId;
    private Long tenantId;
    private String fromStatus;
    private String toStatus;
    private Long actorUserId;
    private String reason;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询订阅状态历史时由框架填充字段。
     */
    public SubscriptionStatusHistory() {
    }

    /**
     * 创建订阅状态历史记录，状态变更必须保留原因和操作者以支持平台追溯。
     */
    public SubscriptionStatusHistory(Long id, Long subscriptionId, Long tenantId, String fromStatus,
                                     String toStatus, Long actorUserId, String reason, LocalDateTime changedAt) {
        this.id = id;
        this.subscriptionId = subscriptionId;
        this.tenantId = tenantId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.actorUserId = actorUserId;
        this.reason = reason;
        this.changedAt = changedAt == null ? LocalDateTime.now() : changedAt;
    }

    public Long getId() { return id; }
    public Long getSubscriptionId() { return subscriptionId; }
    public Long getTenantId() { return tenantId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public Long getActorUserId() { return actorUserId; }
    public String getReason() { return reason; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
