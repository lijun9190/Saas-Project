package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.CommercialFollowupMapper;
import com.aicode.saas.module.billing.mapper.InternalBillMapper;
import com.aicode.saas.module.billing.model.CommercialFollowup;
import com.aicode.saas.module.billing.model.InternalBill;
import com.aicode.saas.service.CommercialInvoiceService;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商业内账跟进服务测试，验证待确认内部账单生成平台侧跟进待办且不产生真实发票。
 */
class CommercialInvoiceServiceTest {

    /**
     * 验证待确认内部账单可生成平台商业跟进待办，输出和审计都明确不是发票。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePlatformFollowupTodoForPendingInternalBillWithoutRealInvoiceFields() {
        InternalBillMapper billMapper = mock(InternalBillMapper.class);
        CommercialFollowupMapper followupMapper = mock(CommercialFollowupMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        InternalBill bill = new InternalBill(41L, 88L, 31L, "growth",
                LocalDateTime.parse("2026-07-01T00:00:00"),
                LocalDateTime.parse("2027-06-30T23:59:59"),
                199900, 20000, "pending_confirm", 7L, "待确认内部应收");
        when(billMapper.selectById(41L)).thenReturn(bill);
        CommercialInvoiceService service = new CommercialInvoiceService(provider(billMapper), provider(followupMapper),
                provider(auditLogMapper), rbacPermissionService);

        Map<String, Object> row = service.createPendingBillFollowupTodo(8L, "platform", "platform_operator", 41L, map(
                "pendingItems", "确认账期、折扣原因和应收金额",
                "nextFollowAt", "2026-06-11T14:00:00"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals(41L, row.get("internalBillId"));
        assertEquals("bill_pending_confirm", row.get("sourceType"));
        assertEquals("pending", row.get("todoStatus"));
        assertEquals(true, row.get("internalOnly"));
        assertEquals(true, row.get("notRealInvoice"));
        assertFalse(row.containsKey("invoiceNo"));
        assertFalse(row.containsKey("taxNo"));
        assertFalse(row.containsKey("externalFinanceId"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<CommercialFollowup> followupCaptor = ArgumentCaptor.forClass(CommercialFollowup.class);
        verify(followupMapper).insert(followupCaptor.capture());
        assertEquals(88L, followupCaptor.getValue().getTenantId());
        assertEquals(41L, followupCaptor.getValue().getInternalBillId());
        assertEquals("bill_pending_confirm", followupCaptor.getValue().getSourceType());
        assertEquals("pending", followupCaptor.getValue().getTodoStatus());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("commercial_invoice.pending_bill_followup_created", auditCaptor.getValue().getAction());
        assertEquals("commercial_followup", auditCaptor.getValue().getObjectType());
        assertFalse(auditCaptor.getValue().getDetail().contains("invoiceNo"));
        assertFalse(auditCaptor.getValue().getDetail().contains("taxNo"));
    }

    /**
     * 验证非待确认内部账单不能生成待确认跟进待办，避免重复商务动作。
     */
    @Test
    void shouldRejectFollowupTodoWhenInternalBillAlreadyConfirmed() {
        InternalBillMapper billMapper = mock(InternalBillMapper.class);
        InternalBill bill = new InternalBill(41L, 88L, 31L, "growth",
                LocalDateTime.parse("2026-07-01T00:00:00"),
                LocalDateTime.parse("2027-06-30T23:59:59"),
                199900, 20000, "confirmed", 7L, "已确认内部应收");
        when(billMapper.selectById(41L)).thenReturn(bill);
        CommercialInvoiceService service = new CommercialInvoiceService(provider(billMapper),
                provider(mock(CommercialFollowupMapper.class)), provider(mock(AuditLogMapper.class)),
                mock(RbacPermissionService.class));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createPendingBillFollowupTodo(8L, "platform", "platform_operator", 41L, map(
                        "pendingItems", "重复确认",
                        "nextFollowAt", "2026-06-11T14:00:00"
                )));

        assertEquals("只有待确认内部账单可以生成商务跟进待办", exception.getMessage());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
