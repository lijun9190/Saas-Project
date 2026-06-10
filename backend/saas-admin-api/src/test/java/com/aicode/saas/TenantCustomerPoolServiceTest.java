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
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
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
        Customer customer = new Customer(501L, 88L, "待回收客户", 20L, null, "陈总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);

        Map<String, Object> result = service.enterPublicPool(88L, 10L, 501L, "离职交接");

        assertEquals(1, result.get("changedCount"));
        assertEquals("public_pool", result.get("poolStatus"));
        assertEquals("离职交接", result.get("poolReason"));
        assertTrue(result.get("retainUntil") instanceof LocalDateTime);
        ArgumentCaptor<Wrapper> updateWrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(customerMapper).update((Customer) isNull(), updateWrapperCaptor.capture());
        assertNull(customer.getOwnerUserId());
        assertEquals("public_pool", customer.getPublicPoolStatus());
        assertEquals("离职交接", customer.getPublicPoolReason());
        assertEquals("none", customer.getPublicPoolReviewStatus());
        assertTrue(customer.getPublicPoolRetainUntil().isAfter(LocalDateTime.now()));
        assertEquals(customer.getPublicPoolRetainUntil(), customer.getPublicPoolDueAt());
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
        Customer customer = new Customer(502L, 88L, "公海客户", null, null, "王总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);

        Map<String, Object> result = service.claimPublicCustomer(88L, 21L, 502L);

        assertEquals(1, result.get("changedCount"));
        assertEquals(21L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> loadCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(loadCaptor.capture());
        assertTrue(loadCaptor.getValue().getSqlSegment().contains("owner_user_id IS NULL"));
        verify(customerMapper).update((Customer) isNull(), any(Wrapper.class));
        assertEquals("owned", customer.getPublicPoolStatus());
        assertNull(customer.getPublicPoolReason());
        assertNull(customer.getPublicPoolRetainUntil());
        assertNull(customer.getPublicPoolDueAt());
        assertEquals("none", customer.getPublicPoolReviewStatus());
        ArgumentCaptor<CustomerOwnerHistory> historyCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(historyCaptor.capture());
        assertNull(historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, historyCaptor.getValue().getToOwnerUserId());
        assertEquals("客户公海领取", historyCaptor.getValue().getTransferReason());
    }

    /**
     * 验证租户动态领取上限会阻断继续领取，避免单个成员一次性占用公海客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectClaimWhenMemberReachTenantClaimLimit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantBusinessRuleConfigService ruleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(ruleConfigService.intValue(88L, "public_pool_claim_limit")).thenReturn(3);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);
        service.setTenantBusinessRuleConfigService(ruleConfigService);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.claimPublicCustomer(88L, 21L, 502L));

        assertEquals("当前成员已达到客户领取上限", exception.getMessage());
        verify(ruleConfigService).intValue(88L, "public_pool_claim_limit");
        verify(customerMapper, never()).update(any(Customer.class), any(Wrapper.class));
        verify(ownerHistoryMapper, never()).insert(any(CustomerOwnerHistory.class));
    }

    /**
     * 验证近期历史负责人不能直接重新领取客户，需要先进入经理复核占位状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRouteRecentHistoricalOwnerClaimToManagerReview() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantBusinessRuleConfigService ruleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(ruleConfigService.intValue(88L, "public_pool_claim_limit")).thenReturn(50);
        when(ruleConfigService.intValue(88L, "public_pool_owner_protect_days")).thenReturn(30);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        Customer customer = new Customer(502L, 88L, "公海客户", null, null, "王总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        CustomerOwnerHistory recentOwner = new CustomerOwnerHistory(null, 88L, 502L,
                21L, null, 10L, "客户进入公海：超期回收");
        when(ownerHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(recentOwner));
        TenantCustomerPoolService service = new TenantCustomerPoolService(customerMapper, tenantMemberMapper,
                ownerHistoryMapper, auditLogMapper);
        service.setTenantBusinessRuleConfigService(ruleConfigService);

        Map<String, Object> result = service.claimPublicCustomer(88L, 21L, 502L);

        assertEquals(0, result.get("changedCount"));
        assertEquals(Boolean.TRUE, result.get("reviewRequired"));
        assertEquals("review_pending", result.get("poolStatus"));
        assertEquals("pending", result.get("reviewStatus"));
        verify(customerMapper).update((Customer) isNull(), any(Wrapper.class));
        assertNull(customer.getOwnerUserId());
        assertEquals("review_pending", customer.getPublicPoolStatus());
        assertEquals("pending", customer.getPublicPoolReviewStatus());
        assertTrue(customer.getPublicPoolReviewRemark().contains("历史负责人保护期"));
        verify(ownerHistoryMapper, never()).insert(any(CustomerOwnerHistory.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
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
        verify(customerMapper).update((Customer) isNull(), any(Wrapper.class));
        assertEquals("risk", staleCustomer.getLifecycleStage());
        assertEquals("pending_recycle", staleCustomer.getPublicPoolStatus());
        assertEquals("长期未跟进 30 天", staleCustomer.getPublicPoolReason());
        assertEquals("none", staleCustomer.getPublicPoolReviewStatus());
        assertTrue(staleCustomer.getPublicPoolDueAt().isAfter(LocalDateTime.now()));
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
