package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.service.PaymentResultVerifier;
import com.aicode.saas.service.TrustedPaymentResult;
import com.aicode.saas.service.TrustedPaymentResultService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 可信支付结果服务测试，验证支付写入默认关闭、账务字段校验和订单条件抢占。
 */
class TrustedPaymentResultServiceTest {

    /**
     * 验证未接入真实支付验证器时保持关闭，不允许任何结果进入正式订单状态机。
     */
    @Test
    void shouldRejectPaymentResultWhenTrustedChannelIsDisabled() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        TrustedPaymentResultService service = service(orderMapper, mock(SubscriptionMapper.class),
                mock(PaymentCallbackRecordMapper.class), mock(AuditLogMapper.class), result -> false);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.process(result("SO-001", "wechat", "wx-001", 29900, "CNY", "paid")));

        assertEquals("可信支付结果处理未启用或验证失败", error.getMessage());
        verify(orderMapper, never()).selectOne(any(QueryWrapper.class));
    }

    /**
     * 验证可信支付结果的金额、币种和渠道必须与服务端订单完全一致。
     */
    @Test
    void shouldRejectMismatchedPaymentAmountBeforeWritingCallback() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        PaymentCallbackRecordMapper callbackMapper = mock(PaymentCallbackRecordMapper.class);
        when(orderMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Order(801L, 88L, "SO-001", "professional", "renewal", "wechat", 29900));
        TrustedPaymentResultService service = service(orderMapper, mock(SubscriptionMapper.class),
                callbackMapper, mock(AuditLogMapper.class), result -> true);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.process(result("SO-001", "wechat", "wx-001", 1, "CNY", "paid")));

        assertEquals("支付金额与订单不一致", error.getMessage());
        verify(callbackMapper, never()).insertTrustedCallbackIfAbsent(any(PaymentCallbackRecord.class));
    }

    /**
     * 验证成功结果只有抢占 pending 订单成功的请求会续期订阅。
     */
    @Test
    void shouldRenewSubscriptionOnlyAfterConditionalOrderClaimSucceeds() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper callbackMapper = mock(PaymentCallbackRecordMapper.class);
        Order order = new Order(801L, 88L, "SO-001", "professional", "renewal", "wechat", 29900);
        Subscription subscription = new Subscription(901L, 88L, "professional", "payment");
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(callbackMapper.insertTrustedCallbackIfAbsent(any(PaymentCallbackRecord.class))).thenReturn(1);
        when(orderMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        TrustedPaymentResultService service = service(orderMapper, subscriptionMapper, callbackMapper,
                mock(AuditLogMapper.class), result -> true);

        Map<String, Object> processed = service.process(
                result("SO-001", "wechat", "wx-001", 29900, "CNY", "paid"));

        assertEquals("state_changed", processed.get("handledResult"));
        verify(orderMapper).update(any(), any(UpdateWrapper.class));
        verify(subscriptionMapper).updateById(subscription);
        verify(callbackMapper).updateHandlingResult(any(PaymentCallbackRecord.class));
    }

    /**
     * 验证重复回调未取得唯一键时只返回幂等结果，不再更新订单或订阅。
     */
    @Test
    void shouldIgnoreDuplicateTrustedCallbackBeforeChangingOrder() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper callbackMapper = mock(PaymentCallbackRecordMapper.class);
        Order order = new Order(801L, 88L, "SO-001", "professional", "renewal", "wechat", 29900);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(callbackMapper.insertTrustedCallbackIfAbsent(any(PaymentCallbackRecord.class))).thenReturn(0);
        TrustedPaymentResultService service = service(orderMapper, subscriptionMapper, callbackMapper,
                mock(AuditLogMapper.class), result -> true);

        Map<String, Object> processed = service.process(
                result("SO-001", "wechat", "wx-001", 29900, "CNY", "paid"));

        assertEquals("idempotent_ignored", processed.get("handledResult"));
        verify(orderMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
    }

    /**
     * 创建可信支付结果服务测试实例，显式注入状态机依赖。
     */
    private TrustedPaymentResultService service(OrderMapper orderMapper,
                                                SubscriptionMapper subscriptionMapper,
                                                PaymentCallbackRecordMapper callbackMapper,
                                                AuditLogMapper auditLogMapper,
                                                PaymentResultVerifier verifier) {
        return new TrustedPaymentResultService(provider(orderMapper), provider(subscriptionMapper),
                provider(callbackMapper), provider(auditLogMapper), verifier);
    }

    /**
     * 构造测试支付结果，签名和来源只交给验证器判断，不在测试中记录真实凭据。
     */
    private TrustedPaymentResult result(String orderNo, String channel, String tradeNo,
                                        int amountCent, String currency, String status) {
        return new TrustedPaymentResult(orderNo, channel, tradeNo, amountCent, currency, status,
                "trusted_test", "[REDACTED]", null);
    }

    /**
     * 返回固定依赖的 ObjectProvider，模拟 Spring 注入。
     */
    private <T> ObjectProvider<T> provider(T value) {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return value;
            }

            @Override
            public T getIfAvailable() {
                return value;
            }

            @Override
            public T getIfUnique() {
                return value;
            }

            @Override
            public T getObject() {
                return value;
            }
        };
    }
}
