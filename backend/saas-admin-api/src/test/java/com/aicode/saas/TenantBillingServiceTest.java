package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.service.PlatformOrderQueryService;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.TenantBillingService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户账单服务测试，验证订阅订单和模拟支付能力从控制台巨型服务中独立出来。
 */
class TenantBillingServiceTest {

    /**
     * 验证续费订单只使用当前服务端订阅套餐，忽略前端传入的 planCode 和金额。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalOrderFromCurrentSubscriptionPlan() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        Subscription subscription = new Subscription(901L, 88L, "professional", "payment");
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        TenantBillingService service = tenantBillingService(provider(orderMapper), provider(subscriptionMapper),
                provider(planMapper), missingProvider(), missingProvider(), null);

        Map<String, Object> result = service.createTenantRenewalOrder(88L, map(
                "planCode", "enterprise",
                "amountCent", 1,
                "channel", "wechat"
        ));

        assertEquals("professional", result.get("planCode"));
        assertEquals("renewal", result.get("orderType"));
        assertEquals(29900, result.get("amountCent"));
        assertEquals(true, result.get("renewal"));
        org.mockito.ArgumentCaptor<Order> orderCaptor = org.mockito.ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(orderCaptor.capture());
        assertEquals(88L, orderCaptor.getValue().getTenantId());
        assertEquals("professional", orderCaptor.getValue().getPlanCode());
        assertEquals("renewal", orderCaptor.getValue().getOrderType());
        assertEquals(29900, orderCaptor.getValue().getAmountCent());
    }

    /**
     * 验证模拟支付成功会写支付回调、更新订单状态、续期当前订阅并写租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantOrderPaidAndRenewSubscription() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        Order order = new Order(801L, 88L, "SO-RENEW-PAID", "professional", "renewal", "wechat", 29900);
        Subscription subscription = new Subscription(901L, 88L, "professional", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDateTime.now().plusDays(5));
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        TenantBillingService service = tenantBillingService(provider(orderMapper), provider(subscriptionMapper),
                provider(planMapper), missingProvider(), provider(auditLogMapper), paymentCallbackRecordMapper);

        Map<String, Object> result = service.markTenantOrderPaid(88L, 10L, "SO-RENEW-PAID", map(
                "providerTradeNo", "wx-renew-paid"
        ));

        assertEquals("paid", result.get("status"));
        assertEquals("state_changed", result.get("handledResult"));
        verify(orderMapper).updateById(order);
        verify(subscriptionMapper).updateById(subscription);
        org.mockito.ArgumentCaptor<PaymentCallbackRecord> callbackCaptor =
                org.mockito.ArgumentCaptor.forClass(PaymentCallbackRecord.class);
        verify(paymentCallbackRecordMapper).insert(callbackCaptor.capture());
        assertEquals("SO-RENEW-PAID|paid|wx-renew-paid", callbackCaptor.getValue().getCallbackKey());
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals(88L, auditLogCaptor.getValue().getTenantId());
        assertEquals("payment.succeeded", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证自动关单只处理超过 mock 支付有效期的 pending 订单，不回退已支付订单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseOnlyExpiredPendingBillingOrdersWithDatabaseExpiryCondition() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Order expiredPending = new Order(801L, 88L, "SO-EXPIRED", "professional", "wechat", 29900);
        ReflectionTestUtils.setField(expiredPending, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(expiredPending));
        when(orderMapper.update(any(Order.class), any(UpdateWrapper.class))).thenReturn(1);
        TenantBillingService service = tenantBillingService(provider(orderMapper), missingProvider(),
                missingProvider(), missingProvider(), provider(auditLogMapper), null);

        Map<String, Object> result = service.closeExpiredPendingBillingOrders(LocalDateTime.of(2026, 5, 20, 10, 31));

        assertEquals(1, result.get("checkedCount"));
        assertEquals(1, result.get("closedCount"));
        assertEquals("closed", expiredPending.getStatus());
        List<String> closedOrderNos = (List<String>) result.get("closedOrderNos");
        assertEquals(Arrays.asList("SO-EXPIRED"), closedOrderNos);
        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(orderMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("status"));
        assertTrue(sqlSegment.contains("created_at"));
        org.mockito.ArgumentCaptor<UpdateWrapper> updateCaptor = org.mockito.ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(orderMapper).update(any(Order.class), updateCaptor.capture());
        String updateSegment = updateCaptor.getValue().getSqlSegment();
        assertTrue(updateSegment.contains("id"));
        assertTrue(updateSegment.contains("status"));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertTrue(auditLogCaptor.getValue().getDetail().contains("SO-EXPIRED"));
    }

    /**
     * 创建租户账单服务测试实例，显式注入账单领域所需 Mapper 和平台展示服务。
     */
    private TenantBillingService tenantBillingService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                      ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                      ObjectProvider<PlanMapper> planMapperProvider,
                                                      ObjectProvider<TenantMapper> tenantMapperProvider,
                                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                      PaymentCallbackRecordMapper paymentCallbackRecordMapper) {
        PlatformPlanQueryService platformPlanQueryService = new PlatformPlanQueryService(planMapperProvider);
        PlatformOrderQueryService platformOrderQueryService = new PlatformOrderQueryService(orderMapperProvider,
                planMapperProvider, tenantMapperProvider, auditLogMapperProvider,
                (PaymentCallbackRecordMapper) null, (RefundRecordMapper) null, (OrderHandlingRecordMapper) null,
                new ConsoleDisplayNameResolver(tenantMapperProvider, missingProvider()));
        return new TenantBillingService(tenantMapperProvider, planMapperProvider, subscriptionMapperProvider,
                orderMapperProvider, auditLogMapperProvider, paymentCallbackRecordMapper,
                platformPlanQueryService, platformOrderQueryService);
    }

    /**
     * 构造测试用参数 Map，保持测试输入和控制器 JSON 结构一致。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 返回包含指定依赖的 ObjectProvider，模拟 Spring 可选注入。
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

    /**
     * 返回不可用的 Mapper Provider，模拟当前测试不关心的可选依赖。
     */
    private <T> ObjectProvider<T> missingProvider() {
        return provider(null);
    }
}
