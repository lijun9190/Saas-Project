package com.aicode.saas.module.integration.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * Webhook 订阅模型，记录租户订阅的站内事件和目标地址。
 */
@TableName("integration_webhook_subscription")
public class WebhookSubscription {
    @TableId
    private Long id;
    private Long tenantId;
    private String subscriptionName;
    private String eventCode;
    private String targetUrl;
    private String subscriptionStatus;
    private Long createdByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public WebhookSubscription() {
    }

    /**
     * 创建 Webhook 订阅，本轮只支持站内投递日志，不做真实外部请求。
     */
    public WebhookSubscription(Long id, Long tenantId, String subscriptionName, String eventCode,
                               String targetUrl, String subscriptionStatus, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.subscriptionName = subscriptionName;
        this.eventCode = eventCode;
        this.targetUrl = targetUrl;
        this.subscriptionStatus = subscriptionStatus;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getSubscriptionName() { return subscriptionName; }
    public String getEventCode() { return eventCode; }
    public String getTargetUrl() { return targetUrl; }
    public String getSubscriptionStatus() { return subscriptionStatus; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
