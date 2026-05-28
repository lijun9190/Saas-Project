package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerScoreHistoryMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户命令服务测试，验证客户创建、编辑和删除从旧控制台门面迁入独立领域服务。
 */
class TenantCustomerCommandServiceTest {

    /**
     * 验证直接新增客户忽略前端伪造租户，写入前执行客户容量和负责人归属校验，并记录租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantCustomerWithinCurrentTenantAndWriteAuditLog() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 10L, "owner"));
        when(userAccountMapper.selectById(10L))
                .thenReturn(new UserAccount(10L, "销售主管", "leader@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), provider(auditLogMapper),
                provider(entitlementService));

        Map<String, Object> result = service.createTenantCustomer(88L, 10L, map(
                "tenantId", 999L,
                "name", "重点客户",
                "contactName", "陈总",
                "priority", "high"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("high", result.get("priority"));
        assertEquals("高优先级", result.get("priorityName"));
        verify(entitlementService).ensureCustomerCapacity(88L);
        ArgumentCaptor<QueryWrapper> memberQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(tenantMemberMapper).selectOne(memberQueryCaptor.capture());
        String memberSqlSegment = memberQueryCaptor.getValue().getSqlSegment();
        assertTrue(memberSqlSegment.contains("tenant_id"));
        assertTrue(memberSqlSegment.contains("user_id"));
        assertTrue(memberQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(memberQueryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        assertEquals(88L, customerCaptor.getValue().getTenantId());
        assertEquals(10L, customerCaptor.getValue().getOwnerUserId());
        assertEquals("high", customerCaptor.getValue().getPriority());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证编辑客户最终写入条件绑定当前租户和客户编号，并在负责人和评分变化时写入结构化历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantCustomerWithinCurrentTenantAndRecordOwnerAndScoreHistory() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerScoreHistoryMapper scoreHistoryMapper = mock(CustomerScoreHistoryMapper.class);
        Customer customer = new Customer(501L, 88L, "评分客户", 20L, null, "王经理");
        customer.updatePriority("normal");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(userAccountMapper.selectById(21L))
                .thenReturn(new UserAccount(21L, "销售B", "sales-b@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCustomerOwnerHistoryMapper(ownerHistoryMapper);
        service.setCustomerScoreHistoryMapper(scoreHistoryMapper);

        service.updateTenantCustomer(88L, 10L, 501L, map(
                "tenantId", 999L,
                "name", "评分客户",
                "contactName", "王经理",
                "priority", "vip",
                "ownerUserId", 21L
        ));

        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).update(any(Customer.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        verify(customerMapper, never()).updateById(any(Customer.class));
        ArgumentCaptor<CustomerOwnerHistory> ownerHistoryCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(ownerHistoryCaptor.capture());
        assertEquals(88L, ownerHistoryCaptor.getValue().getTenantId());
        assertEquals(501L, ownerHistoryCaptor.getValue().getCustomerId());
        assertEquals(20L, ownerHistoryCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, ownerHistoryCaptor.getValue().getToOwnerUserId());
        ArgumentCaptor<CustomerScoreHistory> scoreHistoryCaptor = ArgumentCaptor.forClass(CustomerScoreHistory.class);
        verify(scoreHistoryMapper).insert(scoreHistoryCaptor.capture());
        assertEquals(20, scoreHistoryCaptor.getValue().getOldScore());
        assertEquals(65, scoreHistoryCaptor.getValue().getNewScore());
        assertEquals("客户优先级调整", scoreHistoryCaptor.getValue().getChangeReason());
    }

    /**
     * 验证删除客户只允许删除当前租户直接新增客户，来源线索客户必须保留转化追溯链路。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteTenantCustomerWithinCurrentTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                missingProvider(), missingProvider(), provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.deleteTenantCustomer(88L, 10L, 501L);

        assertEquals(501L, result.get("customerId"));
        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).delete(wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        verify(customerMapper, never()).deleteById(anyLong());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证来源线索客户不能被直接删除，避免客户池动作破坏线索转化审计链路。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectDeletingCustomerConvertedFromLead() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "线索客户", 20L, 301L, "陈总"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.deleteTenantCustomer(88L, 10L, 501L));

        assertEquals("来源线索客户不允许直接删除", exception.getMessage());
        verify(customerMapper, never()).delete(any(QueryWrapper.class));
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
