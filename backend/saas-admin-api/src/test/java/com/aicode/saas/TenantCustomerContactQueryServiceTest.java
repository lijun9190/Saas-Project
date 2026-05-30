package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantCustomerContactQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户联系人查询服务测试，验证联系人列表、导出和导入从旧控制台门面迁入独立服务。
 */
class TenantCustomerContactQueryServiceTest {

    /**
     * 验证联系人列表先校验客户读取范围，再按当前租户和路径客户编号查询联系人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantCustomerContactsWithinReadableCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(601L, 88L, 501L, "王经理", "采购总监", "13800000001",
                        "wang@example.com", true)));
        Contact decisionContact = new Contact(602L, 88L, 501L, "李总", "CFO", "13800000002",
                "li@example.com", false);
        decisionContact.updateDecisionInfo("decision_maker", "财务决策", "high", true,
                "财务部", "预算负责人");
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(decisionContact));
        TenantCustomerContactQueryService service = new TenantCustomerContactQueryService(
                provider(customerMapper), provider(contactMapper), missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.tenantCustomerContacts(88L, 501L, 20L, "member");

        assertEquals(1, rows.size());
        assertEquals(602L, rows.get(0).get("id"));
        assertEquals(true, rows.get(0).get("keyContact"));
        assertEquals("decision_maker", rows.get(0).get("decisionRole"));
        assertEquals("财务决策", rows.get(0).get("decisionRelation"));
        assertEquals("high", rows.get(0).get("influenceLevel"));
        assertEquals("财务部", rows.get(0).get("department"));
        assertEquals("预算负责人", rows.get(0).get("remark"));
        ArgumentCaptor<QueryWrapper> customerCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(customerCaptor.capture());
        String customerSqlSegment = customerCaptor.getValue().getSqlSegment();
        assertTrue(customerSqlSegment.contains("tenant_id"));
        assertTrue(customerSqlSegment.contains("id"));
        assertTrue(customerSqlSegment.contains("owner_user_id"));
        assertTrue(customerCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(customerCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        ArgumentCaptor<QueryWrapper> contactCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(contactMapper).selectList(contactCaptor.capture());
        String contactSqlSegment = contactCaptor.getValue().getSqlSegment();
        assertTrue(contactSqlSegment.contains("tenant_id"));
        assertTrue(contactSqlSegment.contains("customer_id"));
    }

    /**
     * 验证导出联系人先通过客户读取权限校验，再消费导出权益并记录租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportTenantCustomerContactsWithEntitlementAndAudit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(601L, 88L, 501L, "王经理", "采购总监", "13800000001",
                        "wang@example.com", true)));
        TenantCustomerContactQueryService service = new TenantCustomerContactQueryService(
                provider(customerMapper), provider(contactMapper), provider(auditLogMapper),
                provider(entitlementService));

        Map<String, Object> result = service.exportTenantCustomerContacts(88L, 10L, 501L, "tenant_admin");

        assertEquals("customer-501-contacts.csv", result.get("filename"));
        assertEquals(1, result.get("count"));
        assertTrue(String.valueOf(result.get("content")).contains("王经理"));
        assertTrue(String.valueOf(result.get("content")).contains("决策角色,决策关系,影响力,关键联系人,部门,备注"));
        verify(entitlementService).ensureFeatureEnabled(88L, "export");
        verify(entitlementService).consumeMonthlyExportQuota(88L);
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证导入联系人只使用服务端租户和路径客户编号，并在成功后写入导入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportTenantCustomerContactsWithServerTenantAndCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        TenantCustomerContactQueryService service = new TenantCustomerContactQueryService(
                provider(customerMapper), provider(contactMapper), provider(auditLogMapper), missingProvider());
        Map<String, Object> body = map("content",
                "name,title,phone,email,primary,decisionRole,decisionRelation,influenceLevel,keyContact,department,remark\n"
                        + "王经理,采购总监,13800000001,wang@example.com,true,decision_maker,直接决策,high,true,采购部,预算拍板人");

        Map<String, Object> result = service.importTenantCustomerContacts(88L, 10L, 501L, body);

        assertEquals(88L, result.get("tenantId"));
        assertEquals(501L, result.get("customerId"));
        assertEquals(1, result.get("count"));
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
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
