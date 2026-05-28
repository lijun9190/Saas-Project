package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantOpportunityCommandService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户商机命令服务测试，验证商机创建、阶段推进和资料编辑从旧控制台门面迁入独立领域服务。
 */
class TenantOpportunityCommandServiceTest {

    /**
     * 验证创建商机只使用服务端租户、路径客户和当前销售负责人，并按下次跟进时间创建自动待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantOpportunityWithinCurrentTenantAndCreateFollowTask() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L))
                .thenReturn(new UserAccount(20L, "销售A", "sales-a@example.com", "[REDACTED]"));
        doAnswer(invocation -> {
            Opportunity inserted = invocation.getArgument(0);
            ReflectionTestUtils.setField(inserted, "id", 901L);
            return 1;
        }).when(opportunityMapper).insert(any(Opportunity.class));
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), provider(customerMapper), provider(opportunityMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), provider(auditLogMapper));
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.createTenantOpportunity(88L, 20L, "member", map(
                "tenantId", 999L,
                "customerId", 501L,
                "ownerUserId", 999L,
                "name", "专业版续费",
                "amountCent", 128000,
                "stage", "proposal",
                "nextFollowAt", "2026-06-01T09:30:00"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(501L, result.get("customerId"));
        assertEquals(20L, result.get("ownerUserId"));
        assertEquals(901L, result.get("id"));
        ArgumentCaptor<QueryWrapper> subscriptionQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(subscriptionMapper).selectOne(subscriptionQueryCaptor.capture());
        assertTenantScoped(subscriptionQueryCaptor.getValue(), 88L);
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(customerQueryCaptor.capture());
        assertTenantScoped(customerQueryCaptor.getValue(), 88L);
        assertTrue(customerQueryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).insert(opportunityCaptor.capture());
        Opportunity opportunity = opportunityCaptor.getValue();
        assertEquals(88L, opportunity.getTenantId());
        assertEquals(501L, opportunity.getCustomerId());
        assertEquals(20L, opportunity.getOwnerUserId());
        assertEquals("proposal", opportunity.getStage());
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("opportunity", task.getSourceType());
        assertEquals(901L, task.getSourceId());
        assertEquals(LocalDateTime.of(2026, 6, 1, 9, 30), task.getDueAt());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证阶段推进带当前租户条件更新商机、写入阶段历史，并在赢单时关闭当前待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantOpportunityStageWithinCurrentTenantAndRecordHistory() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(3), LocalDateTime.now().plusDays(1));
        FollowTask pendingTask = new FollowTask(701L, 88L, 20L, "opportunity", 901L,
                "跟进商机：专业版续费", "旧计划", LocalDateTime.now().plusDays(1));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(pendingTask);
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), provider(auditLogMapper));
        service.setFollowTaskMapper(followTaskMapper);
        service.setOpportunityStageHistoryMapper(historyMapper);

        Map<String, Object> result = service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map(
                "stage", "won",
                "lossReason", "无需保留"
        ));

        assertEquals("won", result.get("stage"));
        assertEquals("won", result.get("status"));
        assertNull(result.get("lossReason"));
        ArgumentCaptor<QueryWrapper> opportunityReadCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectOne(opportunityReadCaptor.capture());
        assertTenantScoped(opportunityReadCaptor.getValue(), 88L);
        assertTrue(opportunityReadCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        ArgumentCaptor<QueryWrapper> opportunityUpdateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).update(any(Opportunity.class), opportunityUpdateCaptor.capture());
        assertTenantScoped(opportunityUpdateCaptor.getValue(), 88L);
        assertTrue(opportunityUpdateCaptor.getValue().getParamNameValuePairs().containsValue(901L));
        ArgumentCaptor<OpportunityStageHistory> historyCaptor = ArgumentCaptor.forClass(OpportunityStageHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals(88L, historyCaptor.getValue().getTenantId());
        assertEquals(501L, historyCaptor.getValue().getCustomerId());
        assertEquals(901L, historyCaptor.getValue().getOpportunityId());
        assertEquals("proposal", historyCaptor.getValue().getFromStage());
        assertEquals("won", historyCaptor.getValue().getToStage());
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> taskUpdateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), taskUpdateCaptor.capture());
        assertEquals("closed", taskCaptor.getValue().getStatus());
        assertTenantScoped(taskUpdateCaptor.getValue(), 88L);
        assertTrue(taskUpdateCaptor.getValue().getParamNameValuePairs().containsValue(701L));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证编辑商机资料时带租户条件更新，并把已有待办同步到新的下次跟进时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantOpportunityAndSyncFollowTaskWithinCurrentTenant() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "qualified", LocalDate.now().plusDays(10), LocalDateTime.of(2026, 6, 1, 9, 30));
        FollowTask pendingTask = new FollowTask(701L, 88L, 20L, "opportunity", 901L,
                "跟进商机：专业版续费", "旧计划", LocalDateTime.of(2026, 6, 1, 9, 30));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(pendingTask);
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), provider(auditLogMapper));
        service.setFollowTaskMapper(followTaskMapper);
        service.setOpportunityStageHistoryMapper(historyMapper);

        service.updateTenantOpportunity(88L, 20L, "member", 901L, map(
                "tenantId", 999L,
                "customerId", 999L,
                "ownerUserId", 999L,
                "name", "升级专业版",
                "amountCent", 168000,
                "stage", "negotiation",
                "expectedCloseDate", "2026-06-20",
                "nextFollowAt", "2026-06-03T10:15:00"
        ));

        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        ArgumentCaptor<QueryWrapper> opportunityUpdateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).update(opportunityCaptor.capture(), opportunityUpdateCaptor.capture());
        Opportunity updated = opportunityCaptor.getValue();
        assertEquals(88L, updated.getTenantId());
        assertEquals(501L, updated.getCustomerId());
        assertEquals(20L, updated.getOwnerUserId());
        assertEquals("升级专业版", updated.getName());
        assertEquals("negotiation", updated.getStage());
        assertTenantScoped(opportunityUpdateCaptor.getValue(), 88L);
        assertTrue(opportunityUpdateCaptor.getValue().getParamNameValuePairs().containsValue(901L));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> taskUpdateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), taskUpdateCaptor.capture());
        assertEquals(LocalDateTime.of(2026, 6, 3, 10, 15), taskCaptor.getValue().getDueAt());
        assertEquals("pending", taskCaptor.getValue().getStatus());
        assertTenantScoped(taskUpdateCaptor.getValue(), 88L);
        assertTrue(taskUpdateCaptor.getValue().getParamNameValuePairs().containsValue(701L));
        verify(followTaskMapper, never()).insert(any(FollowTask.class));
        verify(opportunityMapper, never()).updateById(any(Opportunity.class));
    }

    /**
     * 验证异常 Mapper 返回外租户待办时不会更新该记录，而是为当前租户商机创建新的待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateNewOpportunityFollowTaskWhenMapperReturnsForeignPendingTask() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(5), null);
        FollowTask foreignTask = new FollowTask(701L, 99L, 20L, "opportunity", 901L,
                "外租户任务", "不应更新", LocalDateTime.now().plusDays(1));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(foreignTask);
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);

        service.updateTenantOpportunity(88L, 20L, "member", 901L, map(
                "name", "专业版续费",
                "amountCent", 128000,
                "stage", "proposal",
                "expectedCloseDate", LocalDate.now().plusDays(5).toString()
        ));

        verify(followTaskMapper, never()).update(any(FollowTask.class), any(QueryWrapper.class));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals(88L, taskCaptor.getValue().getTenantId());
        assertEquals(20L, taskCaptor.getValue().getOwnerUserId());
        assertEquals("opportunity", taskCaptor.getValue().getSourceType());
        assertEquals(901L, taskCaptor.getValue().getSourceId());
    }

    /**
     * 断言查询或更新条件包含 tenant_id 及当前租户值，防止写操作退化为跨租户主键操作。
     */
    private void assertTenantScoped(QueryWrapper<?> wrapper, Long tenantId) {
        assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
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
