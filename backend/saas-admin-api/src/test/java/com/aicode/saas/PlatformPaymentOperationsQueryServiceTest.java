package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.service.PlatformPaymentOperationsQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台支付运营查询服务测试，验证支付对账和试用运营检查从控制台巨型服务中独立出来。
 */
class PlatformPaymentOperationsQueryServiceTest {

    /**
     * 验证独立服务会按对账状态聚合支付回调，并只列出需要运营关注的异常回调。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildPaymentReconciliationSummaryFromDedicatedService() {
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-DUPLICATE", "wechat",
                        "paid", "wx-duplicate", null, "tenant_mock_success", "idempotent_ignored"),
                new PaymentCallbackRecord(703L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时", "tenant_mock_failed", "rejected_paid_terminal"),
                new PaymentCallbackRecord(704L, 88L, "SO-PENDING", "manual",
                        "failed", null, "待人工确认", "manual_import", "manual_pending")
        ));
        PlatformPaymentOperationsQueryService service = paymentOperationsService(missingProvider(),
                missingProvider(), missingProvider(), paymentCallbackRecordMapper, null);

        Map<String, Object> summary = service.platformPaymentReconciliationSummary();

        Map<String, Object> statusCounts = (Map<String, Object>) summary.get("statusCounts");
        assertEquals(4, summary.get("totalCallbackCount"));
        assertEquals(3, summary.get("issueCallbackCount"));
        assertEquals(1, statusCounts.get("matched"));
        assertEquals(1, statusCounts.get("duplicate"));
        assertEquals(1, statusCounts.get("conflict"));
        assertEquals(1, statusCounts.get("pending"));
        List<Map<String, Object>> issueCallbacks = (List<Map<String, Object>>) summary.get("issueCallbacks");
        assertEquals(3, issueCallbacks.size());
        assertEquals("SO-DUPLICATE", issueCallbacks.get(0).get("orderNo"));
        assertEquals("duplicate", issueCallbacks.get(0).get("reconciliationStatus"));
        assertFalse(issueCallbacks.get(0).containsKey("providerTradeNo"));
        assertFalse(issueCallbacks.get(0).containsKey("rawSource"));
    }

    /**
     * 验证查看支付对账汇总只写入聚合计数，不把订单号、流水或异常原文写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteSafeAuditWhenViewingPaymentReconciliationSummary() {
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-DUPLICATE", "wechat",
                        "paid", "wx-duplicate", null, "tenant_mock_success", "idempotent_ignored"),
                new PaymentCallbackRecord(703L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时 token=abc password=secret", "tenant_mock_failed",
                        "rejected_paid_terminal"),
                new PaymentCallbackRecord(704L, 88L, "SO-PENDING", "manual",
                        "failed", null, "连接失败 jdbc:mysql://127.0.0.1:3306/app select * from billing_order",
                        "manual_import", "manual_pending")
        ));
        PlatformPaymentOperationsQueryService service = paymentOperationsService(missingProvider(),
                missingProvider(), provider(auditLogMapper), paymentCallbackRecordMapper, null);

        Map<String, Object> summary = service.platformPaymentReconciliationSummary(2L);

        assertEquals(4, summary.get("totalCallbackCount"));
        assertEquals(3, summary.get("issueCallbackCount"));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        String detail = auditLogCaptor.getValue().getDetail();
        assertTrue(detail.contains("totalCallbackCount=4"));
        assertTrue(detail.contains("issueCallbackCount=3"));
        assertFalse(detail.contains("SO-CONFLICT"));
        assertFalse(detail.contains("wx-conflict"));
        assertFalse(detail.contains("支付超时"));
        assertFalse(detail.toLowerCase().contains("token"));
        assertFalse(detail.toLowerCase().contains("jdbc:mysql"));
    }

    /**
     * 验证试用运营检查会聚合订单、回调、退款和付费订阅到期风险。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTrialOperationChecklistFromDedicatedService() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        Order failedOrder = new Order(801L, 88L, "SO-FAILED-PENDING", "professional", "wechat", 29900);
        failedOrder.markFailed("wx-failed", "余额不足");
        Order paidOrder = new Order(802L, 88L, "SO-PAID", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid");
        Subscription expiringSubscription = new Subscription(901L, 88L, "professional", "payment");
        ReflectionTestUtils.setField(expiringSubscription, "expiresAt", LocalDateTime.now().plusDays(3));
        Subscription expiredSubscription = new Subscription(902L, 99L, "basic", "payment");
        ReflectionTestUtils.setField(expiredSubscription, "expiresAt", LocalDateTime.now().minusDays(1));
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(failedOrder, paidOrder));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                expiringSubscription, expiredSubscription));
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时", "tenant_mock_failed", "rejected_paid_terminal")
        ));
        when(refundRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RefundRecord(1001L, 88L, "SO-PAID", 9900, "succeeded", "客户申请退款", 2L),
                new RefundRecord(1002L, 88L, "SO-PAID", 9900, "needs_info", "缺少材料", 2L)
        ));
        PlatformPaymentOperationsQueryService service = paymentOperationsService(provider(orderMapper),
                provider(subscriptionMapper), missingProvider(), paymentCallbackRecordMapper, refundRecordMapper);

        Map<String, Object> checklist = service.platformTrialOperationChecklist();

        assertEquals(1, checklist.get("failedPendingOrderCount"));
        assertEquals(1, checklist.get("issueCallbackCount"));
        assertEquals(1, checklist.get("pendingRefundReviewCount"));
        assertEquals(1, checklist.get("needsInfoRefundCount"));
        assertEquals(1, checklist.get("expiringSubscriptionCount"));
        assertEquals(1, checklist.get("expiredSubscriptionCount"));
        List<Map<String, Object>> riskItems = (List<Map<String, Object>>) checklist.get("riskItems");
        assertEquals(6, riskItems.size());
        assertTrue(riskItems.stream().anyMatch(row -> "failedPendingOrders".equals(row.get("key"))
                && Integer.valueOf(1).equals(row.get("count"))));
    }

    /**
     * 创建平台支付运营查询服务测试实例，显式注入对账和检查所需可选 Mapper。
     */
    private PlatformPaymentOperationsQueryService paymentOperationsService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                                           ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                                           PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                                                           RefundRecordMapper refundRecordMapper) {
        return new PlatformPaymentOperationsQueryService(orderMapperProvider, subscriptionMapperProvider,
                auditLogMapperProvider, paymentCallbackRecordMapper, refundRecordMapper);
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
