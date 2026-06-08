package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.InternalBillMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.InternalBill;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.InternalBillService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 内部账单服务测试，验证内部应收口径、状态流转、平台审计和非发票边界。
 */
class InternalBillServiceTest {

    /**
     * 验证平台创建内部账单时保存租户、订阅、账期、套餐金额、折扣、应收金额、创建人和备注。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateInternalBillWithReceivableAmountAndAuditBoundary() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        InternalBillMapper billMapper = mock(InternalBillMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        Subscription subscription = new Subscription(31L, 88L, "growth", "formal",
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2027, 6, 30, 23, 59),
                false, LocalDateTime.of(2027, 6, 1, 9, 0), "正式订阅", "pilot_conversion");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(subscriptionMapper.selectById(31L)).thenReturn(subscription);
        when(planMapper.selectById("growth")).thenReturn(new Plan("growth", "增长版", 199900,
                80, 8000, true, true));
        InternalBillService service = service(tenantMapper, subscriptionMapper, planMapper, billMapper,
                auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.createBill(7L, "platform", "platform_operator", map(
                "tenantId", 88L,
                "subscriptionId", 31L,
                "periodStart", "2026-07-01T00:00:00",
                "periodEnd", "2027-06-30T23:59:59",
                "planAmountCent", 199900,
                "discountCent", 20000,
                "status", "pending_confirm",
                "remark", "年度合同商务折扣后内部应收"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals(31L, row.get("subscriptionId"));
        assertEquals("growth", row.get("planCode"));
        assertEquals(199900, row.get("planAmountCent"));
        assertEquals(20000, row.get("discountCent"));
        assertEquals(179900, row.get("receivableAmountCent"));
        assertEquals("pending_confirm", row.get("status"));
        assertEquals(7L, row.get("createdByUserId"));
        assertFalse(row.containsKey("invoiceNo"));
        assertFalse(row.containsKey("taxNo"));
        assertFalse(row.containsKey("externalFinanceId"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<InternalBill> billCaptor = ArgumentCaptor.forClass(InternalBill.class);
        verify(billMapper).insert(billCaptor.capture());
        InternalBill bill = billCaptor.getValue();
        assertEquals(88L, bill.getTenantId());
        assertEquals(31L, bill.getSubscriptionId());
        assertEquals("growth", bill.getPlanCode());
        assertEquals(199900, bill.getPlanAmountCent());
        assertEquals(20000, bill.getDiscountCent());
        assertEquals(179900, bill.getReceivableAmountCent());
        assertEquals("pending_confirm", bill.getStatus());
        assertEquals(7L, bill.getCreatedByUserId());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog auditLog = auditCaptor.getValue();
        assertEquals("internal_bill.created", auditLog.getAction());
        assertEquals("internal_bill", auditLog.getObjectType());
        assertTrue(auditLog.getDetail().contains("internalOnly=true"));
        assertTrue(auditLog.getDetail().contains("notRealInvoice=true"));
        assertFalse(auditLog.getDetail().contains("paymentChannel"));
        assertFalse(auditLog.getDetail().contains("taxNo"));
    }

    /**
     * 验证内部账单可由草稿或待确认进入已确认，再由已确认进入已归档，并保留审计。
     */
    @Test
    void shouldConfirmAndArchiveInternalBillWithAudit() {
        InternalBillMapper billMapper = mock(InternalBillMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        InternalBill bill = new InternalBill(41L, 88L, 31L, "growth",
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2027, 6, 30, 23, 59),
                199900, 20000, "pending_confirm", 7L, "待确认账单");
        when(billMapper.selectById(41L)).thenReturn(bill);
        InternalBillService service = service(mock(TenantMapper.class), mock(SubscriptionMapper.class),
                mock(PlanMapper.class), billMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> confirmed = service.confirmBill(8L, "platform", "platform_operator", 41L, map(
                "reason", "商务确认应收金额"
        ));
        Map<String, Object> archived = service.archiveBill(8L, "platform", "platform_operator", 41L, map(
                "reason", "账期已完成商务归档"
        ));

        assertEquals("confirmed", confirmed.get("status"));
        assertEquals("archived", archived.get("status"));
        verify(billMapper, org.mockito.Mockito.times(2)).updateById(bill);
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.times(2)).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(audit -> "internal_bill.confirmed".equals(audit.getAction())));
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(audit -> "internal_bill.archived".equals(audit.getAction())));
    }

    /**
     * 验证作废内部账单必须填写原因，状态变更和作废原因都必须写入高风险审计。
     */
    @Test
    void shouldRequireVoidReasonAndWriteHighRiskAudit() {
        InternalBillMapper billMapper = mock(InternalBillMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        InternalBill bill = new InternalBill(41L, 88L, 31L, "growth",
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2027, 6, 30, 23, 59),
                199900, 20000, "confirmed", 7L, "待作废账单");
        when(billMapper.selectById(41L)).thenReturn(bill);
        InternalBillService service = service(mock(TenantMapper.class), mock(SubscriptionMapper.class),
                mock(PlanMapper.class), billMapper, auditLogMapper, rbacPermissionService);

        assertThrows(IllegalArgumentException.class,
                () -> service.voidBill(8L, "platform", "platform_operator", 41L, map(
                        "reason", "  "
                )));

        Map<String, Object> row = service.voidBill(8L, "platform", "platform_operator", 41L, map(
                "reason", "客户合同取消，内部应收作废"
        ));

        assertEquals("voided", row.get("status"));
        assertEquals("客户合同取消，内部应收作废", row.get("voidReason"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("internal_bill.voided", auditCaptor.getValue().getAction());
        assertEquals("high", auditCaptor.getValue().getRiskLevel());
        assertTrue(auditCaptor.getValue().getDetail().contains("客户合同取消"));
    }

    /**
     * 验证租户侧不能维护内部账单，且真实发票、税务和外部财务字段会被拒绝。
     */
    @Test
    void shouldRejectTenantMutationAndExternalInvoiceFields() {
        InternalBillMapper billMapper = mock(InternalBillMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        InternalBillService service = service(mock(TenantMapper.class), mock(SubscriptionMapper.class),
                mock(PlanMapper.class), billMapper, auditLogMapper, rbacPermissionService);

        AccessDeniedException denied = assertThrows(AccessDeniedException.class,
                () -> service.createBill(8L, "tenant", "owner", map(
                        "tenantId", 88L,
                        "subscriptionId", 31L,
                        "planAmountCent", 199900,
                        "discountCent", 0
                )));
        assertEquals("内部账单只能由平台维护，租户只读", denied.getMessage());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
        verify(billMapper, never()).insert(any(InternalBill.class));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createBill(7L, "platform", "platform_operator", map(
                        "tenantId", 88L,
                        "subscriptionId", 31L,
                        "planAmountCent", 199900,
                        "discountCent", 0,
                        "invoiceNo", "INV-001",
                        "taxNo", "TAX-001",
                        "externalFinanceId", "FIN-001",
                        "paymentChannel", "wechat"
                )));
        assertEquals("内部账单不是发票，不能写入税务或外部财务字段", exception.getMessage());
        verify(billMapper, never()).updateById(any(InternalBill.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 创建内部账单服务测试实例，统一注入可控 Mapper 和平台权限服务。
     */
    private InternalBillService service(TenantMapper tenantMapper,
                                        SubscriptionMapper subscriptionMapper,
                                        PlanMapper planMapper,
                                        InternalBillMapper billMapper,
                                        AuditLogMapper auditLogMapper,
                                        RbacPermissionService rbacPermissionService) {
        return new InternalBillService(provider(tenantMapper), provider(subscriptionMapper), provider(planMapper),
                provider(billMapper), provider(auditLogMapper), rbacPermissionService);
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(bean);
        return provider;
    }

    /**
     * 构造测试请求 Map，保持用例聚焦内部账单字段语义。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
