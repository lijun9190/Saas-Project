package com.aicode.saas.service;

import com.aicode.saas.module.integration.mapper.WebhookDeliveryLogMapper;
import com.aicode.saas.module.integration.mapper.WebhookSubscriptionMapper;
import com.aicode.saas.module.integration.model.WebhookDeliveryLog;
import com.aicode.saas.module.integration.model.WebhookSubscription;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户 Webhook 服务，负责事件订阅和站内投递日志。
 */
@Service
public class TenantWebhookService {
    private final ObjectProvider<WebhookSubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<WebhookDeliveryLogMapper> deliveryLogMapperProvider;

    /**
     * 注入 Webhook 依赖，本轮只写站内投递日志，不发起外部网络请求。
     */
    @Autowired
    public TenantWebhookService(ObjectProvider<WebhookSubscriptionMapper> subscriptionMapperProvider,
                                ObjectProvider<WebhookDeliveryLogMapper> deliveryLogMapperProvider) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.deliveryLogMapperProvider = deliveryLogMapperProvider;
    }

    /**
     * 新增 Webhook 订阅，事件编码限制在当前支持范围内。
     */
    public Map<String, Object> subscribe(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String eventCode = required(body.get("eventCode"), "事件编码不能为空");
        if (!Arrays.asList("lead.created", "customer.created", "opportunity.won", "contract.created", "ticket.closed").contains(eventCode)) {
            throw new IllegalArgumentException("Webhook 事件不支持");
        }
        WebhookSubscription subscription = new WebhookSubscription(null, tenantId,
                required(body.get("subscriptionName"), "订阅名称不能为空"), eventCode,
                required(body.get("targetUrl"), "目标地址不能为空"), "active", actorUserId);
        requireSubscriptionMapper().insert(subscription);
        return subscriptionRow(subscription);
    }

    /**
     * 查询订阅列表，开发者设置页展示当前租户订阅。
     */
    public List<Map<String, Object>> subscriptions(Long tenantId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (WebhookSubscription subscription : requireSubscriptionMapper().selectList(new QueryWrapper<WebhookSubscription>().eq("tenant_id", tenantId))) {
            if (subscription != null && tenantId.equals(subscription.getTenantId())) {
                rows.add(subscriptionRow(subscription));
            }
        }
        return rows;
    }

    /**
     * 按事件生成站内投递日志，不依赖真实外部系统可达性。
     */
    public int enqueue(Long tenantId, String eventCode, Long objectId, String payloadJson) {
        int count = 0;
        List<WebhookSubscription> subscriptions = requireSubscriptionMapper().selectList(new QueryWrapper<WebhookSubscription>()
                .eq("tenant_id", tenantId).eq("event_code", eventCode).eq("subscription_status", "active"));
        for (WebhookSubscription subscription : subscriptions) {
            if (subscription == null || !tenantId.equals(subscription.getTenantId()) || !"active".equals(subscription.getSubscriptionStatus())) {
                continue;
            }
            requireDeliveryLogMapper().insert(new WebhookDeliveryLog(null, tenantId, subscription.getId(),
                    eventCode, objectId, payloadJson, "pending", null));
            count++;
        }
        return count;
    }

    private Map<String, Object> subscriptionRow(WebhookSubscription subscription) {
        return row("id", subscription.getId(), "tenantId", subscription.getTenantId(),
                "subscriptionName", subscription.getSubscriptionName(), "eventCode", subscription.getEventCode(),
                "targetUrl", subscription.getTargetUrl(), "subscriptionStatus", subscription.getSubscriptionStatus());
    }

    private WebhookSubscriptionMapper requireSubscriptionMapper() {
        WebhookSubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Webhook 订阅组件不可用");
        }
        return mapper;
    }

    private WebhookDeliveryLogMapper requireDeliveryLogMapper() {
        WebhookDeliveryLogMapper mapper = deliveryLogMapperProvider == null ? null : deliveryLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Webhook 投递组件不可用");
        }
        return mapper;
    }

    private String required(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
