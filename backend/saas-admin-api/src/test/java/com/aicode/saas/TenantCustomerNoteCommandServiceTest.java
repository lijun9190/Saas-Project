package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.service.TenantCustomerNoteCommandService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户备注命令服务测试，验证客户内部备注创建从旧控制台门面迁入独立领域服务。
 */
class TenantCustomerNoteCommandServiceTest {

    /**
     * 验证客户负责人可以为本人客户添加内部备注，租户、客户和操作人都由服务端决定。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerNoteForReadableCustomerWithinCurrentTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        TenantCustomerNoteCommandService service = new TenantCustomerNoteCommandService(provider(customerMapper),
                provider(noteMapper), provider(auditLogMapper));

        Map<String, Object> result = service.createTenantCustomerNote(88L, 20L, "member", 501L, map(
                "tenantId", 999L,
                "customerId", 999L,
                "actorUserId", 999L,
                "content", "客户需要法务确认合同条款"
        ));

        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(customerQueryCaptor.capture());
        String customerSqlSegment = customerQueryCaptor.getValue().getSqlSegment();
        assertTrue(customerSqlSegment.contains("tenant_id"));
        assertTrue(customerSqlSegment.contains("id"));
        assertTrue(customerSqlSegment.contains("owner_user_id"));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
        ArgumentCaptor<CustomerNote> noteCaptor = ArgumentCaptor.forClass(CustomerNote.class);
        verify(noteMapper).insert(noteCaptor.capture());
        CustomerNote note = noteCaptor.getValue();
        assertEquals(88L, note.getTenantId());
        assertEquals(501L, note.getCustomerId());
        assertEquals(20L, note.getActorUserId());
        assertEquals("客户需要法务确认合同条款", note.getContent());
        assertEquals("客户需要法务确认合同条款", result.get("content"));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证普通销售不能给他人负责客户添加内部备注，即使异常 Mapper 返回了不符合负责人范围的数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerNoteForUnauthorizedOwner() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 21L, null, "陈总"));
        TenantCustomerNoteCommandService service = new TenantCustomerNoteCommandService(provider(customerMapper),
                provider(noteMapper), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createTenantCustomerNote(88L, 20L, "member", 501L, map("content", "越权备注")));

        assertEquals("无权读取该 CRM 数据", exception.getMessage());
        verify(noteMapper, never()).insert(any(CustomerNote.class));
    }

    /**
     * 验证删除客户备注采用软删除更新，保留数据库记录并写入操作者审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSoftDeleteCustomerNoteAndWriteAudit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        CustomerNote note = new CustomerNote(601L, 88L, 501L, 20L, "待删除备注");
        when(noteMapper.selectOne(any(QueryWrapper.class))).thenReturn(note);
        TenantCustomerNoteCommandService service = new TenantCustomerNoteCommandService(provider(customerMapper),
                provider(noteMapper), provider(auditLogMapper));

        Map<String, Object> result = service.deleteTenantCustomerNote(88L, 20L, "member", 501L, 601L);

        ArgumentCaptor<CustomerNote> updateCaptor = ArgumentCaptor.forClass(CustomerNote.class);
        verify(noteMapper).update(updateCaptor.capture(), any(QueryWrapper.class));
        CustomerNote updated = updateCaptor.getValue();
        assertTrue(updated.isDeleted());
        assertEquals(20L, updated.getDeletedBy());
        assertEquals(601L, result.get("noteId"));
        assertEquals(true, result.get("deleted"));
        verify(noteMapper, never()).deleteById((java.io.Serializable) any());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
