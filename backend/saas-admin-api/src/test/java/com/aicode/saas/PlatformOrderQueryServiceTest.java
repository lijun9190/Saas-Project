package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformOrderQueryService;
import com.aicode.saas.service.RuntimeModeGuard;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台订单查询服务测试，验证订单列表和详情读模型从控制台巨型服务中独立出来。
 */
class PlatformOrderQueryServiceTest {

    /**
     * 验证独立服务能读取真实订单表，并补齐租户和套餐展示字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryPlatformOrdersFromDedicatedServiceWithTenantAndPlanName() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Order(501L, 88L, "SO-REAL-001", "professional", "wechat", 29900)
        ));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        PlatformOrderQueryService service = orderQueryService(orderMapperProvider, planMapperProvider,
                tenantMapperProvider, userAccountMapperProvider, missingProvider(),
                null, null, null);

        List<Map<String, Object>> orders = service.platformOrders();

        assertEquals(1, orders.size());
        assertEquals(501L, orders.get(0).get("orderId"));
        assertEquals(88L, orders.get(0).get("tenantId"));
        assertEquals("SO-REAL-001", orders.get(0).get("orderNo"));
        assertEquals("真实企业", orders.get(0).get("tenantName"));
        assertEquals("professional", orders.get(0).get("planCode"));
        assertEquals("专业版", orders.get(0).get("planName"));
        assertEquals("wechat", orders.get(0).get("channel"));
        assertEquals(29900, orders.get(0).get("amountCent"));
        assertEquals("pending", orders.get(0).get("status"));
    }

    /**
     * 验证真实模式订单表为空时返回空集合，不再生成演示订单号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnEmptyOrdersWhenRealDatabaseIsEmpty() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        PlatformOrderQueryService service = orderQueryService(orderMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), null, null, null);
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        assertEquals(Collections.emptyList(), service.platformOrders());
        assertEquals(Collections.emptyList(), service.fallbackPlatformOrders());
    }

    /**
     * 验证真实模式订单 Mapper 缺失时明确失败，不用固定订单掩盖装配故障。
     */
    @Test
    void shouldRejectMissingOrderMapperInRealMode() {
        PlatformOrderQueryService service = orderQueryService(missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), null, null, null);
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        com.aicode.saas.common.RuntimeDependencyUnavailableException error = assertThrows(
                com.aicode.saas.common.RuntimeDependencyUnavailableException.class,
                service::platformOrders);

        assertEquals("订单数据服务不可用", error.getMessage());
    }

    /**
     * 验证独立服务能聚合订单主信息、人工处理历史、支付回调和退款记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryPlatformOrderDetailWithOperationalTimeline() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        OrderHandlingRecordMapper orderHandlingRecordMapper = mock(OrderHandlingRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        Order failedOrder = new Order(701L, 88L, "SO-FAIL-DETAIL", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-detail", "余额不足");
        failedOrder.updateHandling("resolved", "已联系客户改用对公转账", 2L);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(failedOrder);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台运营",
                "platform-admin@example.com", "[REDACTED]"));
        when(orderHandlingRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new OrderHandlingRecord(801L, 88L, "SO-FAIL-DETAIL", "resolved",
                        "已联系客户改用对公转账", 2L)
        ));
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(901L, 88L, "SO-FAIL-DETAIL", "wechat",
                        "failed", "wx-fail-detail", "余额不足", "tenant_mock_failed", "state_changed")
        ));
        when(refundRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RefundRecord(1001L, 88L, "SO-FAIL-DETAIL", 9900,
                        "failed", "支付渠道拒绝退款", 2L)
        ));
        PlatformOrderQueryService service = orderQueryService(orderMapperProvider, planMapperProvider,
                tenantMapperProvider, userAccountMapperProvider, missingProvider(),
                paymentCallbackRecordMapper, refundRecordMapper, orderHandlingRecordMapper);

        Map<String, Object> detail = service.platformOrderDetail("SO-FAIL-DETAIL");

        assertEquals("SO-FAIL-DETAIL", detail.get("orderNo"));
        assertEquals("真实企业", detail.get("tenantName"));
        assertEquals("基础版", detail.get("planName"));
        assertEquals("failed", detail.get("status"));
        assertEquals("平台运营", detail.get("handledByName"));
        List<Map<String, Object>> timeline = (List<Map<String, Object>>) detail.get("handlingTimeline");
        assertEquals(1, timeline.size());
        assertEquals(801L, timeline.get(0).get("id"));
        assertEquals("平台运营", timeline.get(0).get("actor"));
        assertEquals("resolved", timeline.get(0).get("handlingStatus"));
        List<Map<String, Object>> callbacks = (List<Map<String, Object>>) detail.get("paymentCallbacks");
        assertEquals(1, callbacks.size());
        assertEquals(901L, callbacks.get(0).get("id"));
        assertEquals("matched", callbacks.get(0).get("reconciliationStatus"));
        List<Map<String, Object>> refundRecords = (List<Map<String, Object>>) detail.get("refundRecords");
        assertEquals(1, refundRecords.size());
        assertEquals(1001L, refundRecords.get(0).get("id"));
        assertEquals(9900, refundRecords.get(0).get("refundAmountCent"));
        assertFalse(refundRecords.get(0).containsKey("providerTradeNo"));
        assertFalse(refundRecords.get(0).containsKey("token"));
    }

    /**
     * 验证独立订单查询服务提供平台统计兜底订单，避免旧控制台服务继续保存订单演示数据。
     */
    @Test
    void shouldProvideFallbackOrdersForPlatformMetrics() {
        PlatformOrderQueryService service = orderQueryService(missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), null, null, null);
        service.setRuntimeModeGuard(new RuntimeModeGuard("demo"));

        List<Map<String, Object>> orders = service.fallbackPlatformOrders();

        assertEquals(2, orders.size());
        assertEquals("SO-DEMO-001", orders.get(0).get("orderNo"));
        assertEquals("pending", orders.get(0).get("status"));
        assertEquals("SO-DEMO-002", orders.get(1).get("orderNo"));
        assertEquals("paid", orders.get(1).get("status"));
    }

    /**
     * 创建平台订单查询服务测试实例，显式注入详情页所需的可选轨迹 Mapper。
     */
    private PlatformOrderQueryService orderQueryService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                        ObjectProvider<PlanMapper> planMapperProvider,
                                                        ObjectProvider<TenantMapper> tenantMapperProvider,
                                                        ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                        PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                                        RefundRecordMapper refundRecordMapper,
                                                        OrderHandlingRecordMapper orderHandlingRecordMapper) {
        return new PlatformOrderQueryService(orderMapperProvider, planMapperProvider,
                auditLogMapperProvider, paymentCallbackRecordMapper, refundRecordMapper, orderHandlingRecordMapper,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));
    }

    /**
     * 返回不可用的 Mapper Provider，模拟当前测试不关心的可选依赖。
     */
    private <T> ObjectProvider<T> missingProvider() {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return null;
            }

            @Override
            public T getIfAvailable() {
                return null;
            }

            @Override
            public T getIfUnique() {
                return null;
            }

            @Override
            public T getObject() {
                return null;
            }
        };
    }
}
