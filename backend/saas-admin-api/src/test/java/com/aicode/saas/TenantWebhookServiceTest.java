package com.aicode.saas;

import com.aicode.saas.module.integration.mapper.WebhookDeliveryLogMapper;
import com.aicode.saas.module.integration.mapper.WebhookSubscriptionMapper;
import com.aicode.saas.module.integration.model.WebhookDeliveryLog;
import com.aicode.saas.module.integration.model.WebhookSubscription;
import com.aicode.saas.service.TenantWebhookService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Webhook 服务测试，验证站内订阅和投递日志能力。
 */
class TenantWebhookServiceTest {

    /**
     * 验证订阅事件后可在站内投递队列生成日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateSubscriptionAndEnqueueDeliveryLog() {
        WebhookSubscriptionMapper subscriptionMapper = mock(WebhookSubscriptionMapper.class);
        WebhookDeliveryLogMapper deliveryLogMapper = mock(WebhookDeliveryLogMapper.class);
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new WebhookSubscription(1L, 88L, "客户创建", "customer.created", "internal://queue", "active", 10L)
        ));
        TenantWebhookService service = new TenantWebhookService(provider(subscriptionMapper), provider(deliveryLogMapper));

        Map<String, Object> row = service.subscribe(88L, 10L, map("subscriptionName", "客户创建",
                "eventCode", "customer.created", "targetUrl", "internal://queue"));
        int count = service.enqueue(88L, "customer.created", 501L, "{\"id\":501}");

        assertEquals("customer.created", row.get("eventCode"));
        assertEquals(1, count);
        verify(subscriptionMapper).insert(any(WebhookSubscription.class));
        verify(deliveryLogMapper).insert(any(WebhookDeliveryLog.class));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
