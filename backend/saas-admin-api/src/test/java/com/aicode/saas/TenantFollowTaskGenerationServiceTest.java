package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantFollowTaskGenerationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户跟进任务生成服务测试，验证批量生成客户来源待办从旧控制台门面迁入独立领域服务。
 */
class TenantFollowTaskGenerationServiceTest {

    /**
     * 验证长期未跟进客户会生成客户来源待办，并记录租户审计和自动化执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFollowTasksForStaleCustomersAndWriteAutomationExecutionLog() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        Customer staleCustomer = new Customer(501L, 88L, "沉默客户", 10L, null, "陈总");
        FollowTask completedTask = new FollowTask(701L, 88L, 10L, "customer", 501L,
                "历史跟进", "已沟通", LocalDateTime.now().minusDays(45));
        completedTask.complete(LocalDateTime.now().minusDays(45));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(completedTask));
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantFollowTaskGenerationService service = new TenantFollowTaskGenerationService(provider(customerMapper),
                provider(followTaskMapper), missingProvider(), provider(auditLogMapper));
        service.setAutomationExecutionLogMapper(executionLogMapper);

        Map<String, Object> result = service.createStaleCustomerFollowTasks(88L, 10L, "admin");

        assertEquals(1, result.get("createdCount"));
        assertEquals(0, result.get("skippedCount"));
        assertEquals(30, result.get("staleCustomerThresholdDays"));
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectList(customerQueryCaptor.capture());
        assertTenantScoped(customerQueryCaptor.getValue(), 88L);
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(10L, task.getOwnerUserId());
        assertEquals("customer", task.getSourceType());
        assertEquals(501L, task.getSourceId());
        assertTrue(task.getTitle().contains("沉默客户"));
        verify(auditLogMapper).insert(any(AuditLog.class));
        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(executionLogMapper).insert(logCaptor.capture());
        assertEquals("stale_customer_follow_task", logCaptor.getValue().getRuleCode());
        assertEquals(1, logCaptor.getValue().getCreatedCount());
        assertNotNull(logCaptor.getValue().getExecutedAt());
    }

    /**
     * 验证重点客户任务按当前成员可见范围生成，并用客户评分解释任务来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePriorityCustomerFollowTasksWithinCurrentOwnerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        Customer vipCustomer = new Customer(501L, 88L, "重点客户", 20L, null, "陈总");
        vipCustomer.updatePriority("vip");
        Customer otherOwnerCustomer = new Customer(502L, 88L, "他人客户", 21L, null, "李总");
        otherOwnerCustomer.updatePriority("vip");
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "续费商机", 20L,
                300000, "proposal", LocalDate.now().plusDays(10), null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(vipCustomer, otherOwnerCustomer));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Collections.emptyList());
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        TenantFollowTaskGenerationService service = new TenantFollowTaskGenerationService(provider(customerMapper),
                provider(followTaskMapper), provider(opportunityMapper), provider(auditLogMapper));
        service.setAutomationExecutionLogMapper(executionLogMapper);

        Map<String, Object> result = service.createPriorityCustomerFollowTasks(88L, 20L, "member");

        assertEquals(1, result.get("createdCount"));
        assertEquals(0, result.get("skippedCount"));
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectList(customerQueryCaptor.capture());
        assertTenantScoped(customerQueryCaptor.getValue(), 88L);
        assertTrue(customerQueryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
        ArgumentCaptor<QueryWrapper> opportunityQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectList(opportunityQueryCaptor.capture());
        assertTenantScoped(opportunityQueryCaptor.getValue(), 88L);
        assertTrue(opportunityQueryCaptor.getValue().getSqlSegment().contains("customer_id"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals(501L, task.getSourceId());
        assertTrue(task.getTitle().contains("重点客户"));
        assertTrue(task.getContent().contains("客户评分="));
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(executionLogMapper).insert(any(AutomationExecutionLog.class));
    }

    /**
     * 验证长期未跟进自动化规则支持试运行，返回预计影响数量但不写入任务或执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewConfiguredStaleCustomerAutomationRuleWithoutWritingTasks() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(301L, 88L, "15天未跟进提醒",
                "customer_inactive", null, "{\"staleDays\":15}",
                "create_follow_task", "{\"title\":\"唤醒沉默客户\",\"dueDays\":3}",
                true, 20, "stale_customer_15d", 10L);
        Customer staleCustomer = new Customer(501L, 88L, "沉默客户", 10L, null, "陈总");
        FollowTask completedTask = new FollowTask(701L, 88L, 10L, "customer", 501L,
                "历史跟进", "已沟通", LocalDateTime.now().minusDays(20));
        completedTask.complete(LocalDateTime.now().minusDays(20));
        when(automationRuleMapper.selectOne(any(QueryWrapper.class))).thenReturn(rule);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(completedTask));
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantFollowTaskGenerationService service = new TenantFollowTaskGenerationService(provider(customerMapper),
                provider(followTaskMapper), missingProvider(), missingProvider());
        service.setAutomationRuleMapper(automationRuleMapper);
        service.setAutomationExecutionLogMapper(executionLogMapper);

        Map<String, Object> result = service.previewStaleCustomerAutomationRule(88L, 10L, "admin", 301L);

        assertEquals(1, result.get("affectedCustomerCount"));
        assertEquals(1, result.get("taskCount"));
        assertEquals(15, result.get("staleCustomerThresholdDays"));
        verify(followTaskMapper, never()).insert(any(FollowTask.class));
        verify(executionLogMapper, never()).insert(any(AutomationExecutionLog.class));
    }

    /**
     * 验证长期未跟进自动化规则正式执行时使用规则动作配置创建任务并记录执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExecuteConfiguredStaleCustomerAutomationRuleAndSkipDuplicates() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(301L, 88L, "15天未跟进提醒",
                "customer_inactive", null, "{\"staleDays\":15}",
                "create_follow_task", "{\"title\":\"唤醒沉默客户\",\"content\":\"确认客户近况\",\"dueDays\":3}",
                true, 20, "stale_customer_15d", 10L);
        Customer staleCustomer = new Customer(501L, 88L, "沉默客户", 10L, null, "陈总");
        Customer duplicateCustomer = new Customer(502L, 88L, "已有任务客户", 10L, null, "李总");
        FollowTask completedTask = new FollowTask(701L, 88L, 10L, "customer", 501L,
                "历史跟进", "已沟通", LocalDateTime.now().minusDays(20));
        completedTask.complete(LocalDateTime.now().minusDays(20));
        FollowTask duplicateCompletedTask = new FollowTask(702L, 88L, 10L, "customer", 502L,
                "历史跟进", "已沟通", LocalDateTime.now().minusDays(20));
        duplicateCompletedTask.complete(LocalDateTime.now().minusDays(20));
        when(automationRuleMapper.selectOne(any(QueryWrapper.class))).thenReturn(rule);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer, duplicateCustomer));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(completedTask, duplicateCompletedTask));
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 1L);
        TenantFollowTaskGenerationService service = new TenantFollowTaskGenerationService(provider(customerMapper),
                provider(followTaskMapper), missingProvider(), missingProvider());
        service.setAutomationRuleMapper(automationRuleMapper);
        service.setAutomationExecutionLogMapper(executionLogMapper);

        Map<String, Object> result = service.executeStaleCustomerAutomationRule(88L, 10L, "admin", 301L);

        assertEquals(1, result.get("createdCount"));
        assertEquals(1, result.get("skippedCount"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals("唤醒沉默客户：沉默客户", taskCaptor.getValue().getTitle());
        assertEquals("确认客户近况", taskCaptor.getValue().getContent());
        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(executionLogMapper).insert(logCaptor.capture());
        assertEquals("stale_customer_15d", logCaptor.getValue().getRuleCode());
        assertEquals(1, logCaptor.getValue().getCreatedCount());
        assertEquals(1, logCaptor.getValue().getSkippedCount());
    }

    /**
     * 断言查询条件包含 tenant_id 及当前租户值，防止批量任务生成读取跨租户数据。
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
}
