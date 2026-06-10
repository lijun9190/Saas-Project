package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantCustomerContactCommandService;
import com.aicode.saas.service.TenantDataScopeService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户联系人命令服务测试，验证联系人创建、编辑和删除从旧控制台门面迁入独立领域服务。
 */
class TenantCustomerContactCommandServiceTest {

    /**
     * 验证新增联系人使用服务端租户和路径客户编号，并在设置主联系人时只清理当前客户的旧主联系人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantCustomerContactWithinCurrentTenantAndClearPrimaryContact() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 20L)).thenReturn(true);
        TenantCustomerContactCommandService service = new TenantCustomerContactCommandService(
                provider(customerMapper), provider(contactMapper), provider(auditLogMapper));
        service.setTenantDataScopeService(dataScopeService);

        Map<String, Object> result = service.createTenantCustomerContact(88L, 10L, "member", 501L, map(
                "tenantId", 999L,
                "customerId", 999L,
                "name", "王经理",
                "title", "采购总监",
                "phone", "13800000001",
                "email", "wang@example.com",
                "decisionRole", "decision_maker",
                "decisionRelation", "直接决策",
                "influenceLevel", "high",
                "keyContact", true,
                "department", "采购部",
                "remark", "预算拍板人",
                "primary", true
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(501L, result.get("customerId"));
        assertEquals(true, result.get("primary"));
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(customerQueryCaptor.capture());
        String customerSqlSegment = customerQueryCaptor.getValue().getSqlSegment();
        assertTrue(customerSqlSegment.contains("tenant_id"));
        assertTrue(customerSqlSegment.contains("id"));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        ArgumentCaptor<UpdateWrapper> clearCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(contactMapper).update((Contact) isNull(), clearCaptor.capture());
        String clearSqlSegment = clearCaptor.getValue().getSqlSegment();
        assertTrue(clearSqlSegment.contains("tenant_id"));
        assertTrue(clearSqlSegment.contains("customer_id"));
        assertTrue(clearSqlSegment.contains("is_primary"));
        assertTrue(clearCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(clearCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        ArgumentCaptor<Contact> contactCaptor = ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).insert(contactCaptor.capture());
        assertEquals(88L, contactCaptor.getValue().getTenantId());
        assertEquals(501L, contactCaptor.getValue().getCustomerId());
        assertEquals("王经理", contactCaptor.getValue().getName());
        assertEquals("decision_maker", contactCaptor.getValue().getDecisionRole());
        assertEquals("直接决策", contactCaptor.getValue().getDecisionRelation());
        assertEquals("high", contactCaptor.getValue().getInfluenceLevel());
        assertEquals(true, contactCaptor.getValue().getKeyContact());
        assertEquals("采购部", contactCaptor.getValue().getDepartment());
        assertEquals("预算拍板人", contactCaptor.getValue().getRemark());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证编辑联系人最终更新条件绑定租户、客户和联系人编号，并把主联系人唯一冲突转换为稳定业务错误。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantCustomerContactWithinCurrentTenantAndMaskPrimaryConflict() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 20L)).thenReturn(true);
        Contact contact = new Contact(601L, 88L, 501L, "陈总", "采购负责人",
                "13800000001", "chen@example.com", false);
        when(contactMapper.selectOne(any(QueryWrapper.class))).thenReturn(contact);
        when(contactMapper.update(any(Contact.class), any(QueryWrapper.class)))
                .thenThrow(new DataIntegrityViolationException("idx_contact_primary"));
        TenantCustomerContactCommandService service = new TenantCustomerContactCommandService(
                provider(customerMapper), provider(contactMapper), missingProvider());
        service.setTenantDataScopeService(dataScopeService);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.updateTenantCustomerContact(88L, 10L, "member", 501L, 601L, map(
                        "name", "陈总",
                        "title", "采购总监",
                        "phone", "13800000002",
                        "email", "new@example.com",
                        "decisionRole", "influencer",
                        "decisionRelation", "技术影响",
                        "influenceLevel", "medium",
                        "keyContact", false,
                        "department", "技术部",
                        "remark", "技术评估人",
                        "primary", false
                )));

        assertEquals("当前客户已存在主要联系人，请刷新后重试", exception.getMessage());
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(contactMapper).update(any(Contact.class), wrapperCaptor.capture());
        String updateSqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(updateSqlSegment.contains("tenant_id"));
        assertTrue(updateSqlSegment.contains("customer_id"));
        assertTrue(updateSqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(601L));
        verify(contactMapper, never()).updateById(any(Contact.class));
    }

    /**
     * 验证删除联系人最终删除条件同时绑定当前租户、客户和联系人编号，避免只按全局编号误删。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteTenantCustomerContactWithinCurrentTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 20L)).thenReturn(true);
        when(contactMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Contact(601L, 88L, 501L, "王经理", "采购总监",
                        "13800000001", "wang@example.com", true));
        when(contactMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        TenantCustomerContactCommandService service = new TenantCustomerContactCommandService(
                provider(customerMapper), provider(contactMapper), provider(auditLogMapper));
        service.setTenantDataScopeService(dataScopeService);

        Map<String, Object> result = service.deleteTenantCustomerContact(88L, 10L, "member", 501L, 601L);

        assertEquals(601L, result.get("contactId"));
        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(contactMapper).delete(wrapperCaptor.capture());
        String deleteSqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(deleteSqlSegment.contains("tenant_id"));
        assertTrue(deleteSqlSegment.contains("customer_id"));
        assertTrue(deleteSqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(601L));
        verify(contactMapper, never()).deleteById(anyLong());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证普通成员不能通过伪造路径客户编号修改其他负责人客户下的联系人。
     */
    @Test
    void shouldRejectContactChangesOutsideCustomerWriteScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "其他客户", 30L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(false);
        TenantCustomerContactCommandService service = new TenantCustomerContactCommandService(
                provider(customerMapper), provider(contactMapper), missingProvider());
        service.setTenantDataScopeService(dataScopeService);

        assertThrows(IllegalArgumentException.class,
                () -> service.createTenantCustomerContact(88L, 10L, "member", 501L,
                        map("name", "越权联系人")));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateTenantCustomerContact(88L, 10L, "member", 501L, 601L,
                        map("name", "越权联系人")));
        assertThrows(IllegalArgumentException.class,
                () -> service.deleteTenantCustomerContact(88L, 10L, "member", 501L, 601L));
        verify(contactMapper, never()).insert(any(Contact.class));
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
