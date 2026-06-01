package com.aicode.saas.module.integration.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * Webhook 投递日志模型，记录站内投递队列事件、载荷和处理状态。
 */
@TableName("integration_webhook_delivery_log")
public class WebhookDeliveryLog {
    @TableId
    private Long id;
    private Long tenantId;
    private Long subscriptionId;
    private String eventCode;
    private Long objectId;
    private String payloadJson;
    private String deliveryStatus;
    private String failureReason;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public WebhookDeliveryLog() {
    }

    /**
     * 创建站内投递日志，默认 pending 等待后续任务处理。
     */
    public WebhookDeliveryLog(Long id, Long tenantId, Long subscriptionId, String eventCode,
                              Long objectId, String payloadJson, String deliveryStatus, String failureReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.subscriptionId = subscriptionId;
        this.eventCode = eventCode;
        this.objectId = objectId;
        this.payloadJson = payloadJson;
        this.deliveryStatus = deliveryStatus;
        this.failureReason = failureReason;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getSubscriptionId() { return subscriptionId; }
    public String getEventCode() { return eventCode; }
    public Long getObjectId() { return objectId; }
    public String getPayloadJson() { return payloadJson; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public String getFailureReason() { return failureReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
