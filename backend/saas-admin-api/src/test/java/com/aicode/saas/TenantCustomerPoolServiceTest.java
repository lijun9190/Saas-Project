package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantBusinessRuleConfigService;
import com.aicode.saas.service.TenantCustomerPoolService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户公海服务测试，验证客户进入公海、领取和超期待回收标记的站内闭环。
 */
class TenantCustomerPoolServiceTest {

    /**
     * 验证进入公海会清空负责人，并同时写入负责人历史和高风险审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldEnterPublicPoolAndRecordOwnerHistoryAndAudit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 10L, "owner"));
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "待回收客户", 20L, null, "陈总"));
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);

        Map<String, Object> result = service.enterPublicPool(88L, 10L, 501L, "离职交接");

        assertEquals(1, result.get("changedCount"));
        assertEquals("public_pool", result.get("poolStatus"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        ArgumentCaptor<QueryWrapper> updateWrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).update(customerCaptor.capture(), updateWrapperCaptor.capture());
        assertNull(customerCaptor.getValue().getOwnerUserId());
        assertTrue(updateWrapperCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(updateWrapperCaptor.getValue().getSqlSegment().contains("id"));
        ArgumentCaptor<CustomerOwnerHistory> historyCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(historyCaptor.capture());
        assertEquals(20L, historyCaptor.getValue().getFromOwnerUserId());
        assertNull(historyCaptor.getValue().getToOwnerUserId());
        assertTrue(historyCaptor.getValue().getTransferReason().contains("离职交接"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("customer.public_pool_entered", auditCaptor.getValue().getAction());
        assertEquals("customer", auditCaptor.getValue().getObjectType());
    }

    /**
     * 验证公海领取只允许租户内启用成员领取未分配客户，并写入领取历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldClaimPublicCustomerWithMemberAndLimitChecks() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(502L, 88L, "公海客户", null, null, "王总"));
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);

        Map<String, Object> result = service.claimPublicCustomer(88L, 21L, 502L);

        assertEquals(1, result.get("changedCount"));
        assertEquals(21L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> loadCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(loadCaptor.capture());
        assertTrue(loadCaptor.getValue().getSqlSegment().contains("owner_user_id IS NULL"));
        ArgumentCaptor<CustomerOwnerHistory> historyCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(historyCaptor.capture());
        assertNull(historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, historyCaptor.getValue().getToOwnerUserId());
        assertEquals("客户公海领取", historyCaptor.getValue().getTransferReason());
    }

    /**
     * 验证领取上限会阻断继续领取，避免单个成员一次性占用公海客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectClaimWhenMemberReachClaimLimit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(50L);
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.claimPublicCustomer(88L, 21L, 502L));

        assertEquals("当前成员已达到客户领取上限", exception.getMessage());
        verify(customerMapper, never()).update(any(Customer.class), any(QueryWrapper.class));
        verify(ownerHistoryMapper, never()).insert(any(CustomerOwnerHistory.class));
    }

    /**
     * 验证超期客户会被标记为待回收，近期客户和已风险客户不会重复进入待回收。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkStaleOwnedCustomersPendingRecycle() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 10L, "owner"));
        Customer staleCustomer = new Customer(503L, 88L, "长期未跟进", 22L, null, "李总");
        ReflectionTestUtils.setField(staleCustomer, "createdAt", LocalDateTime.now().minusDays(45));
        Customer recentCustomer = new Customer(504L, 88L, "近期客户", 23L, null, "周总");
        ReflectionTestUtils.setField(recentCustomer, "createdAt", LocalDateTime.now().minusDays(5));
        Customer riskCustomer = new Customer(505L, 88L, "已风险客户", 24L, null, "赵总");
        riskCustomer.updateLifecycleStage("risk");
        ReflectionTestUtils.setField(riskCustomer, "createdAt", LocalDateTime.now().minusDays(60));
        when(customerMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(staleCustomer, recentCustomer, riskCustomer));
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);

        Map<String, Object> result = service.markStaleCustomersPendingRecycle(88L, 10L, 30);

        assertEquals(1, result.get("markedCount"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).update(customerCaptor.capture(), any(QueryWrapper.class));
        assertEquals(503L, customerCaptor.getValue().getId());
        assertEquals("risk", customerCaptor.getValue().getLifecycleStage());
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(ownerHistoryMapper, never()).insert(any(CustomerOwnerHistory.class));
    }

    /**
     * 验证客户池自动回收入口读取当前租户业务规则，不再依赖调用方手工传入固定天数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUseTenantBusinessRuleForPublicPoolRecycleDays() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantBusinessRuleConfigService ruleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(ruleConfigService.intValue(88L, "public_pool_recycle_days")).thenReturn(20);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 10L, "owner"));
        Customer staleCustomer = new Customer(503L, 88L, "规则回收客户", 22L, null, "李总");
        ReflectionTestUtils.setField(staleCustomer, "createdAt", LocalDateTime.now().minusDays(25));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);
        service.setTenantBusinessRuleConfigService(ruleConfigService);

        Map<String, Object> result = service.markStaleCustomersPendingRecycle(88L, 10L);

        assertEquals(1, result.get("markedCount"));
        assertEquals(20, result.get("staleDays"));
        verify(ruleConfigService).intValue(88L, "public_pool_recycle_days");
    }
}
