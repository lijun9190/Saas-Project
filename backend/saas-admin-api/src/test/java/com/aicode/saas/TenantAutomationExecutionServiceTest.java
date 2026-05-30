package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantLeadAssignmentService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户自动化执行服务测试，验证商机阶段变化可按规则创建跟进任务并记录执行日志。
 */
class TenantAutomationExecutionServiceTest {

    /**
     * 验证商机进入规则配置阶段后自动创建跟进任务，并写入成功执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFollowTaskWhenOpportunityEntersConfiguredStage() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        FollowTaskMapper taskMapper = mock(FollowTaskMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(301L, 88L, "报价后回访",
                "opportunity_stage_changed", "{\"stageCode\":\"proposal\"}", null,
                "create_follow_task", "{\"title\":\"提交报价后回访\",\"content\":\"确认客户反馈\",\"dueDays\":2}",
                true, 10, "proposal_follow_task", 20L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(taskMapper), provider(logMapper));

        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(10), null);
        service.executeOpportunityStageChanged(88L, opportunity, "qualified", "proposal");

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(taskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("opportunity_automation", task.getSourceType());
        assertEquals(901L, task.getSourceId());
        assertEquals("提交报价后回访", task.getTitle());
        assertEquals("确认客户反馈", task.getContent());
        assertTrue(task.getDueAt().isAfter(LocalDateTime.now()));
        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("success", logCaptor.getValue().getStatus());
        assertEquals(1, logCaptor.getValue().getCreatedCount());
        assertEquals(0, logCaptor.getValue().getSkippedCount());
    }

    /**
     * 验证同一商机同一规则已存在自动化任务时不重复创建，并记录跳过原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipDuplicateOpportunityStageTaskForSameRule() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        FollowTaskMapper taskMapper = mock(FollowTaskMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(301L, 88L, "报价后回访",
                "opportunity_stage_changed", "{\"stageCode\":\"proposal\"}", null,
                "create_follow_task", "{\"title\":\"提交报价后回访\"}",
                true, 10, "proposal_follow_task", 20L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(new FollowTask(701L, 88L, 20L,
                "opportunity_automation", 901L, "提交报价后回访", "旧任务", LocalDateTime.now().plusDays(1)));
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(taskMapper), provider(logMapper));

        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(10), null);
        service.executeOpportunityStageChanged(88L, opportunity, "qualified", "proposal");

        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("skipped", logCaptor.getValue().getStatus());
        assertEquals(0, logCaptor.getValue().getCreatedCount());
        assertEquals(1, logCaptor.getValue().getSkippedCount());
    }

    /**
     * 验证新线索创建后可按指定成员自动分配，并记录自动化执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignNewLeadToConfiguredOwnerWhenLeadCreatedRuleMatches() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantLeadAssignmentService leadAssignmentService = mock(TenantLeadAssignmentService.class);
        AutomationRule rule = new AutomationRule(401L, 88L, "官网线索分给销售B",
                "lead_created", null, null, "assign_lead",
                "{\"strategy\":\"specified\",\"ownerUserId\":20}", true, 10,
                "lead_assign_specified", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(mock(FollowTaskMapper.class)), provider(logMapper));
        service.setTenantLeadAssignmentService(leadAssignmentService);

        Lead lead = new Lead(301L, 88L, "官网线索", "官网", null);
        service.executeLeadCreated(88L, 10L, lead);

        ArgumentCaptor<Map> bodyCaptor = ArgumentCaptor.forClass(Map.class);
        verify(leadAssignmentService).assignTenantLead(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq(10L), org.mockito.ArgumentMatchers.eq(301L), bodyCaptor.capture());
        assertEquals(20L, bodyCaptor.getValue().get("ownerUserId"));
        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("success", logCaptor.getValue().getStatus());
        assertEquals(1, logCaptor.getValue().getCreatedCount());
    }

    /**
     * 验证新线索创建后可按负载规则调用自动分配服务，分配历史由领域服务统一写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAutoAssignNewLeadByLoadStrategyWhenLeadCreatedRuleMatches() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantLeadAssignmentService leadAssignmentService = mock(TenantLeadAssignmentService.class);
        AutomationRule rule = new AutomationRule(402L, 88L, "官网线索按负载分配",
                "lead_created", null, null, "assign_lead",
                "{\"strategy\":\"load\"}", true, 10, "lead_assign_load", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(mock(FollowTaskMapper.class)), provider(logMapper));
        service.setTenantLeadAssignmentService(leadAssignmentService);

        Lead lead = new Lead(302L, 88L, "官网线索", "官网", null);
        service.executeLeadCreated(88L, 10L, lead);

        ArgumentCaptor<Map> bodyCaptor = ArgumentCaptor.forClass(Map.class);
        verify(leadAssignmentService).autoAssignTenantLeads(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq(10L), bodyCaptor.capture());
        assertEquals(Collections.singletonList(302L), bodyCaptor.getValue().get("leadIds"));
        verify(logMapper).insert(any(AutomationExecutionLog.class));
    }

    /**
     * 验证站内通知类动作会按规则、对象和接收人做重复保护，短时间重复触发时只写跳过日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipRepeatedNotificationWithinRepeatProtectWindow() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(501L, 88L, "客户评分变化通知",
                "customer_score_changed", null, "{\"priority\":\"high\"}", "create_notification",
                "{\"recipientUserId\":20,\"title\":\"客户评分变化\",\"repeatProtectMinutes\":60}",
                true, 10, "customer_score_notice", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(mock(FollowTaskMapper.class)), provider(logMapper));

        service.executeObjectTriggeredRules(88L, 10L, "customer_score_changed", "customer", 901L,
                map("priority", "high", "ownerUserId", 20L));

        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("skipped", logCaptor.getValue().getStatus());
        assertEquals(1, logCaptor.getValue().getSkippedCount());
        assertTrue(logCaptor.getValue().getDetail().contains("重复保护"));
    }

    /**
     * 验证扩展动作会记录动作结果，即使动作落地服务未接入也能给管理员可解释的执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLogExpandedAutomationActionResult() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(502L, 88L, "合同到期打标",
                "contract_expiring", null, "{\"amountGte\":10000}", "tag_object",
                "{\"tagIds\":[8]}", true, 10, "contract_tag", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(mock(FollowTaskMapper.class)), provider(logMapper));

        service.executeObjectTriggeredRules(88L, 10L, "contract_expiring", "contract", 701L,
                map("amountCent", 30000));

        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("success", logCaptor.getValue().getStatus());
        assertEquals(1, logCaptor.getValue().getCreatedCount());
        assertTrue(logCaptor.getValue().getDetail().contains("tag_object"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
