package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.service.CommercialLimitExceededException;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantAutomationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户自动化服务测试，验证自定义规则创建和执行日志查询从旧控制台门面迁入独立领域服务。
 */
class TenantAutomationServiceTest {

    /**
     * 验证自动化规则创建会校验套餐容量、绑定当前租户并写入租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantAutomationRuleWithinPlanLimitAndWriteAuditLog() {
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        when(entitlementService.currentEntitlement(88L)).thenReturn(new PlanEntitlementService.PlanEntitlement(
                88L, "basic", "基础版", 500, 10L, 2000, 30L, 20, 5L,
                true, false, 20, 3, "basic"));
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        TenantAutomationService service = new TenantAutomationService(provider(automationRuleMapper),
                missingProvider(), provider(auditLogMapper), provider(entitlementService));

        Map<String, Object> row = service.createTenantAutomationRule(88L, 10L, map(
                "name", "逾期线索提醒",
                "triggerType", "lead_overdue",
                "actionType", "create_follow_task"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("逾期线索提醒", row.get("name"));
        assertEquals("lead_overdue", row.get("triggerType"));
        assertEquals("create_follow_task", row.get("actionType"));
        assertEquals("active", row.get("status"));
        ArgumentCaptor<QueryWrapper> countQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(automationRuleMapper).selectCount(countQueryCaptor.capture());
        assertTenantScoped(countQueryCaptor.getValue(), 88L);
        ArgumentCaptor<AutomationRule> ruleCaptor = ArgumentCaptor.forClass(AutomationRule.class);
        verify(automationRuleMapper).insert(ruleCaptor.capture());
        assertEquals(88L, ruleCaptor.getValue().getTenantId());
        assertEquals(10L, ruleCaptor.getValue().getCreatedBy());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("automation_rule.created", auditCaptor.getValue().getAction());
    }

    /**
     * 验证自动化规则保存结构化触发、条件、动作和重复保护配置，后续执行器可直接按配置驱动业务动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateStructuredTenantAutomationRuleWithDefaults() {
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantAutomationService service = new TenantAutomationService(provider(automationRuleMapper),
                missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> row = service.createTenantAutomationRule(88L, 10L, map(
                "name", "阶段进入后建任务",
                "triggerType", "opportunity_stage_changed",
                "triggerConfig", "{\"stageCode\":\"proposal\"}",
                "conditionConfig", "{\"amountGte\":100000}",
                "actionType", "create_follow_task",
                "actionConfig", "{\"title\":\"提交方案后回访\",\"dueDays\":2}",
                "priority", 30,
                "repeatProtectKey", "opportunity_stage_task"
        ));

        assertEquals("{\"stageCode\":\"proposal\"}", row.get("triggerConfig"));
        assertEquals("{\"amountGte\":100000}", row.get("conditionConfig"));
        assertEquals("{\"title\":\"提交方案后回访\",\"dueDays\":2}", row.get("actionConfig"));
        assertEquals(Boolean.TRUE, row.get("enabled"));
        assertEquals(30, row.get("priority"));
        assertEquals("opportunity_stage_task", row.get("repeatProtectKey"));
        ArgumentCaptor<AutomationRule> ruleCaptor = ArgumentCaptor.forClass(AutomationRule.class);
        verify(automationRuleMapper).insert(ruleCaptor.capture());
        assertEquals("{\"stageCode\":\"proposal\"}", ruleCaptor.getValue().getTriggerConfig());
        assertEquals("{\"amountGte\":100000}", ruleCaptor.getValue().getConditionConfig());
        assertEquals("{\"title\":\"提交方案后回访\",\"dueDays\":2}", ruleCaptor.getValue().getActionConfig());
        assertEquals(Boolean.TRUE, ruleCaptor.getValue().getEnabled());
        assertEquals(30, ruleCaptor.getValue().getPriority());
        assertEquals("opportunity_stage_task", ruleCaptor.getValue().getRepeatProtectKey());
    }

    /**
     * 验证自动化规则开放客户、合同、商机、任务和评分类触发器，以及站内通知、打标、改生命周期等动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowExpandedAutomationTriggersAndActions() {
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantAutomationService service = new TenantAutomationService(provider(automationRuleMapper),
                missingProvider(), missingProvider(), missingProvider());

        service.createTenantAutomationRule(88L, 10L, map("name", "客户生命周期通知",
                "triggerType", "customer_lifecycle_changed", "actionType", "create_notification"));
        service.createTenantAutomationRule(88L, 10L, map("name", "合同到期打标",
                "triggerType", "contract_expiring", "actionType", "tag_object"));
        service.createTenantAutomationRule(88L, 10L, map("name", "预计成交分配",
                "triggerType", "opportunity_close_due", "actionType", "assign_owner"));
        service.createTenantAutomationRule(88L, 10L, map("name", "任务逾期改生命周期",
                "triggerType", "task_overdue", "actionType", "change_customer_lifecycle"));
        service.createTenantAutomationRule(88L, 10L, map("name", "评分变化续约商机",
                "triggerType", "customer_score_changed", "actionType", "create_renewal_opportunity"));
        service.createTenantAutomationRule(88L, 10L, map("name", "长期未跟进",
                "triggerType", "customer_stale", "actionType", "create_follow_task"));
        service.createTenantAutomationRule(88L, 10L, map("name", "续约高风险提醒",
                "triggerType", "renewal_risk_high", "actionType", "create_notification"));

        verify(automationRuleMapper, org.mockito.Mockito.times(7)).insert(any(AutomationRule.class));
    }

    /**
     * 验证自动化规则试运行只返回影响预估和跳过原因，并写入脱敏试运行审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewAutomationRuleImpactWithoutWritingBusinessData() {
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        AutomationRule rule = new AutomationRule(301L, 88L, "重点客户通知",
                "customer_score_changed", null, "{\"priority\":\"high\"}", "create_notification",
                "{\"recipientUserId\":20,\"repeatProtectMinutes\":60}", true, 10,
                "customer_score_notice", 10L);
        when(automationRuleMapper.selectOne(any(QueryWrapper.class))).thenReturn(rule);
        TenantAutomationService service = new TenantAutomationService(provider(automationRuleMapper),
                missingProvider(), provider(auditLogMapper), missingProvider());

        Map<String, Object> preview = service.previewTenantAutomationRule(88L, 10L, 301L, map(
                "matchedObjectCount", 5,
                "skippedObjectCount", 2,
                "skipReasons", java.util.Arrays.asList("重复保护窗口内已执行")
        ));

        assertEquals(5, preview.get("matchedObjectCount"));
        assertEquals(5, preview.get("estimatedActionCount"));
        assertEquals(2, preview.get("skippedObjectCount"));
        assertEquals("dry_run", preview.get("mode"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("automation_rule.previewed", auditCaptor.getValue().getAction());
    }

    /**
     * 验证自动化规则达到套餐上限时拒绝继续创建，避免租户绕过商业权益限制。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectAutomationRuleCreationWhenPlanLimitReached() {
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        when(entitlementService.currentEntitlement(88L)).thenReturn(new PlanEntitlementService.PlanEntitlement(
                88L, "basic", "基础版", 500, 10L, 2000, 30L, 20, 5L,
                true, false, 20, 3, "basic"));
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        TenantAutomationService service = new TenantAutomationService(provider(automationRuleMapper),
                missingProvider(), missingProvider(), provider(entitlementService));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createTenantAutomationRule(88L, 10L, map(
                        "name", "逾期线索提醒",
                        "triggerType", "lead_overdue",
                        "actionType", "create_follow_task"
                )));

        assertEquals("自动化规则数量已达套餐上限", exception.getMessage());
        verify(automationRuleMapper, never()).insert(any(AutomationRule.class));
    }

    /**
     * 验证自动化规则创建入口先执行正式商用规则数量限制，超限时不写入规则。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockAutomationRuleCreateWhenCommercialRuleLimitExceeded() {
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        CommercialLimitGuardService limitGuardService = mock(CommercialLimitGuardService.class);
        doThrow(new CommercialLimitExceededException("automation.rule.create", "automation.rule.limit", "自动化规则数",
                3L, 3L, 1L, "请升级套餐或联系平台设置短期豁免后再创建自动化规则。"))
                .when(limitGuardService).assertQuotaAvailable(88L, "automation.rule.create", 1L);
        TenantAutomationService service = new TenantAutomationService(provider(automationRuleMapper),
                missingProvider(), missingProvider(), missingProvider());
        service.setCommercialLimitGuardServiceProvider(provider(limitGuardService));

        CommercialLimitExceededException exception = assertThrows(CommercialLimitExceededException.class,
                () -> service.createTenantAutomationRule(88L, 10L, map(
                        "name", "逾期线索提醒",
                        "triggerType", "lead_overdue",
                        "actionType", "create_follow_task"
                )));

        assertEquals("自动化规则数已达套餐限制（当前 3，限制 3），请升级套餐或联系平台临时扩容。", exception.getMessage());
        verify(limitGuardService).assertQuotaAvailable(88L, "automation.rule.create", 1L);
        verify(automationRuleMapper, never()).insert(any(AutomationRule.class));
    }

    /**
     * 验证自动化执行日志查询始终绑定租户并按规则编码二次过滤，避免工作台串读其他租户记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnTenantAutomationExecutionLogsWithinCurrentTenantAndRule() {
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        AutomationExecutionLog staleLog = new AutomationExecutionLog(701L, 88L, "stale_customer_follow_task",
                "长期未跟进客户跟进任务", "manual", "success", 2, 1, "长期未跟进阈值=30天",
                LocalDateTime.now().minusHours(1));
        AutomationExecutionLog priorityLog = new AutomationExecutionLog(702L, 88L, "priority_customer_follow_task",
                "重点客户跟进任务", "manual", "create_follow_task", "customer", 501L, 20L,
                "success", 1, 0, "重点客户=2",
                LocalDateTime.now());
        AutomationExecutionLog otherTenantLog = new AutomationExecutionLog(703L, 99L, "priority_customer_follow_task",
                "其他租户重点客户跟进任务", "manual", "success", 9, 0, "其他租户",
                LocalDateTime.now());
        when(executionLogMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(priorityLog, staleLog, otherTenantLog));
        TenantAutomationService service = new TenantAutomationService(missingProvider(),
                provider(executionLogMapper), missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.tenantAutomationExecutionLogs(88L, "priority_customer_follow_task");

        assertEquals(1, rows.size());
        assertEquals("priority_customer_follow_task", rows.get(0).get("ruleCode"));
        assertEquals("重点客户跟进任务", rows.get(0).get("ruleName"));
        assertEquals("create_follow_task", rows.get(0).get("actionType"));
        assertEquals("customer", rows.get(0).get("objectType"));
        assertEquals(501L, rows.get(0).get("objectId"));
        assertEquals(20L, rows.get(0).get("targetUserId"));
        assertEquals(1, rows.get(0).get("createdCount"));
        assertNotNull(rows.get(0).get("executedAt"));
        ArgumentCaptor<QueryWrapper> logQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(executionLogMapper).selectList(logQueryCaptor.capture());
        assertTenantScoped(logQueryCaptor.getValue(), 88L);
    }

    /**
     * 断言查询条件包含 tenant_id 及当前租户值，防止自动化能力读取跨租户数据。
     */
    private void assertTenantScoped(QueryWrapper<?> wrapper, Long tenantId) {
        org.junit.jupiter.api.Assertions.assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
        org.junit.jupiter.api.Assertions.assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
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
