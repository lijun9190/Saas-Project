package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.service.PlatformOrderCommandService;
import com.aicode.saas.service.PlatformOrderQueryService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台订单命令服务测试，验证订单处理、人工退款和退款审核写操作从控制台巨型服务中独立出来。
 */
class PlatformOrderCommandServiceTest {

    /**
     * 验证平台可将失败订单标记为已处理，并写入结构化处理历史和平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateFailedOrderHandlingStatusAndWriteAuditLog() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        OrderHandlingRecordMapper orderHandlingRecordMapper = mock(OrderHandlingRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Order failedOrder = new Order(603L, 88L, "SO-FAIL-HANDLE", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-603", "余额不足");
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(failedOrder);
        PlatformOrderCommandService service = orderCommandService(orderMapperProvider, auditLogMapperProvider,
                null, orderHandlingRecordMapper);

        Map<String, Object> result = service.updatePlatformOrderHandlingStatus(2L, "SO-FAIL-HANDLE", map(
                "handlingStatus", "resolved",
                "handlingNote", "已联系客户改用对公转账"
        ));

        assertEquals("SO-FAIL-HANDLE", result.get("orderNo"));
        assertEquals("failed", result.get("status"));
        assertEquals("resolved", result.get("handlingStatus"));
        assertEquals("已联系客户改用对公转账", result.get("handlingNote"));
        assertEquals(2L, result.get("handledBy"));
        verify(orderMapper).updateById(failedOrder);
        ArgumentCaptor<OrderHandlingRecord> recordCaptor = ArgumentCaptor.forClass(OrderHandlingRecord.class);
        verify(orderHandlingRecordMapper).insert(recordCaptor.capture());
        OrderHandlingRecord handlingRecord = recordCaptor.getValue();
        assertEquals(88L, handlingRecord.getTenantId());
        assertEquals("SO-FAIL-HANDLE", handlingRecord.getOrderNo());
        assertEquals("resolved", handlingRecord.getHandlingStatus());
        assertEquals("已联系客户改用对公转账", handlingRecord.getHandlingNote());
        assertEquals(2L, handlingRecord.getOperatorUserId());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("order.handling_updated", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证平台只能对已支付订单记录人工退款，审计摘要不包含支付渠道流水。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordManualRefundForPaidOrderAndWriteAuditLog() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Order paidOrder = new Order(606L, 88L, "SO-PAID-REFUND", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid-refund");
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(paidOrder);
        PlatformOrderCommandService service = orderCommandService(orderMapperProvider, auditLogMapperProvider,
                refundRecordMapper, null);

        Map<String, Object> result = service.recordPlatformOrderRefund(2L, "SO-PAID-REFUND", map(
                "refundAmountCent", 9900,
                "refundStatus", "succeeded",
                "reason", "客户申请退款"
        ));

        assertEquals("SO-PAID-REFUND", result.get("orderNo"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals(9900, result.get("refundAmountCent"));
        assertEquals("succeeded", result.get("refundStatus"));
        assertEquals("客户申请退款", result.get("reason"));
        assertEquals(2L, result.get("operatorUserId"));
        ArgumentCaptor<RefundRecord> refundCaptor = ArgumentCaptor.forClass(RefundRecord.class);
        verify(refundRecordMapper).insert(refundCaptor.capture());
        assertEquals("SO-PAID-REFUND", refundCaptor.getValue().getOrderNo());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("order.refund_recorded", auditLogCaptor.getValue().getAction());
        assertFalse(auditLogCaptor.getValue().getDetail().contains("wx-paid-refund"));
    }

    /**
     * 验证未支付订单不能记录人工退款，避免人工流程绕过订单终态约束。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectRefundForNonPaidOrder() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Order(607L, 88L, "SO-PENDING-REFUND", "basic", "wechat", 9900));
        PlatformOrderCommandService service = orderCommandService(orderMapperProvider, missingProvider(),
                refundRecordMapper, null);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.recordPlatformOrderRefund(2L, "SO-PENDING-REFUND", map(
                        "refundAmountCent", 9900,
                        "refundStatus", "succeeded",
                        "reason", "客户申请退款"
                )));

        assertEquals("只有已支付订单允许记录退款", exception.getMessage());
        verify(refundRecordMapper, never()).insert(any(RefundRecord.class));
    }

    /**
     * 验证平台可以审核退款记录，并把审核结果写回退款状态和审计日志。
     */
    @Test
    void shouldReviewPlatformRefundRecordAndWriteAuditLog() {
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        RefundRecord refundRecord = new RefundRecord(1001L, 88L, "SO-PAID-REFUND", 9900,
                "succeeded", "客户申请退款", 2L);
        when(refundRecordMapper.selectById(1001L)).thenReturn(refundRecord);
        when(refundRecordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformOrderCommandService service = orderCommandService(missingProvider(), auditLogMapperProvider,
                refundRecordMapper, null);

        Map<String, Object> result = service.reviewPlatformRefund(9L, 1001L, map(
                "reviewStatus", "approved",
                "reviewNote", "已核对线下退款凭证"
        ));

        assertEquals(1001L, result.get("id"));
        assertEquals("SO-PAID-REFUND", result.get("orderNo"));
        assertEquals("approved", result.get("refundStatus"));
        assertEquals("客户申请退款；审核说明：已核对线下退款凭证", result.get("reason"));
        assertEquals(9L, result.get("reviewerUserId"));
        verify(refundRecordMapper).update(isNull(), any(UpdateWrapper.class));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("order.refund_reviewed", auditLogCaptor.getValue().getAction());
    }

    /**
     * 创建平台订单命令服务测试实例，复用订单查询服务生成安全返回行。
     */
    private PlatformOrderCommandService orderCommandService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                            RefundRecordMapper refundRecordMapper,
                                                            OrderHandlingRecordMapper orderHandlingRecordMapper) {
        return new PlatformOrderCommandService(orderMapperProvider, auditLogMapperProvider,
                refundRecordMapper, orderHandlingRecordMapper, orderQueryService(orderMapperProvider,
                auditLogMapperProvider, refundRecordMapper, orderHandlingRecordMapper));
    }

    /**
     * 创建平台订单查询服务测试实例，供命令服务在写操作后统一生成订单和退款返回行。
     */
    private PlatformOrderQueryService orderQueryService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                        RefundRecordMapper refundRecordMapper,
                                                        OrderHandlingRecordMapper orderHandlingRecordMapper) {
        return new PlatformOrderQueryService(orderMapperProvider, missingProvider(), missingProvider(),
                auditLogMapperProvider, null, refundRecordMapper, orderHandlingRecordMapper,
                new ConsoleDisplayNameResolver(missingProvider(), missingProvider()));
    }

    /**
     * 构造测试请求 Map，保持用例关注业务字段而不是集合初始化细节。
     */
    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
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
