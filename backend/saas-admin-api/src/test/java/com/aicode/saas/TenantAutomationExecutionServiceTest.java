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
import com.aicode.saas.service.TenantContractRenewalService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantLeadAssignmentService;
import com.aicode.saas.service.TenantNotificationService;
import com.aicode.saas.service.TenantOpportunityBulkOperationService;
import com.aicode.saas.service.TenantTagService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户自动化执行服务测试，验证自动化规则会真实调用站内领域能力并记录可解释日志。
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
        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("success", log.getStatus());
        assertEquals(1, log.getCreatedCount());
        assertEquals(0, log.getSkippedCount());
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

        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("skipped", log.getStatus());
        assertEquals(0, log.getCreatedCount());
        assertEquals(1, log.getSkippedCount());
    }

    /**
     * 验证商机阶段未实际变化时不读取规则也不创建任务，避免重复保存触发自动化。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIgnoreOpportunityStageAutomationWhenStageDoesNotChange() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        FollowTaskMapper taskMapper = mock(FollowTaskMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(taskMapper), provider(logMapper));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(10), null);

        service.executeOpportunityStageChanged(88L, opportunity, "proposal", "proposal");

        verify(ruleMapper, never()).selectList(any(QueryWrapper.class));
        verify(taskMapper, never()).insert(any(FollowTask.class));
        verify(logMapper, never()).insert(any(AutomationExecutionLog.class));
    }

    /**
     * 验证阶段或管道配置不匹配时不执行动作，避免跨销售流程误建跟进任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIgnoreOpportunityStageRuleWhenStageOrPipelineDoesNotMatch() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        FollowTaskMapper taskMapper = mock(FollowTaskMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule stageMismatch = new AutomationRule(302L, 88L, "谈判后回访",
                "opportunity_stage_changed", "{\"stageCode\":\"negotiation\"}", null,
                "create_follow_task", "{\"title\":\"谈判后回访\"}",
                true, 10, "negotiation_follow_task", 20L);
        AutomationRule pipelineMismatch = new AutomationRule(303L, 88L, "续约报价回访",
                "opportunity_stage_changed", "{\"stageCode\":\"proposal\",\"pipelineCode\":\"renewal\"}", null,
                "create_follow_task", "{\"title\":\"续约报价回访\"}",
                true, 20, "renewal_proposal_follow_task", 20L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(stageMismatch, pipelineMismatch));
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(taskMapper), provider(logMapper));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(10), null);
        opportunity.usePipeline("default");

        service.executeOpportunityStageChanged(88L, opportunity, "qualified", "proposal");

        verify(taskMapper, never()).insert(any(FollowTask.class));
        verify(logMapper, never()).insert(any(AutomationExecutionLog.class));
    }

    /**
     * 验证对象触发规则会把 create_follow_task 真正落到跟进任务表，并使用触发对象作为来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFollowTaskForObjectTriggeredRule() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        FollowTaskMapper taskMapper = mock(FollowTaskMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        AutomationRule rule = new AutomationRule(601L, 88L, "客户沉睡跟进",
                "customer_stale", null, null, "create_follow_task",
                "{\"title\":\"联系沉睡客户\",\"content\":\"确认客户近期需求\",\"dueDays\":3,\"ownerUserId\":22}",
                true, 10, "customer_stale_follow", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(taskMapper), provider(logMapper));

        service.executeObjectTriggeredRules(88L, 10L, "customer_stale", "customer", 501L,
                map("ownerUserId", 20L));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(taskMapper).insert(taskCaptor.capture());
        assertEquals("customer", taskCaptor.getValue().getSourceType());
        assertEquals(501L, taskCaptor.getValue().getSourceId());
        assertEquals(22L, taskCaptor.getValue().getOwnerUserId());
        assertEquals("联系沉睡客户", taskCaptor.getValue().getTitle());
        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("success", log.getStatus());
        assertTrue(log.getDetail().contains("create_follow_task"));
        assertTrue(log.getDetail().contains("创建或更新=1"));
    }

    /**
     * 验证 create_notification 会调用站内通知服务，并保留触发对象来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateNotificationThroughDomainService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        AutomationRule rule = new AutomationRule(602L, 88L, "客户评分变化通知",
                "customer_score_changed", null, "{\"priority\":\"high\"}", "create_notification",
                "{\"recipientUserId\":20,\"title\":\"客户评分变化\",\"content\":\"请及时跟进\"}",
                true, 10, "customer_score_notice", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(notificationService.createTenantNotification(any(Long.class), any(Long.class), any(Map.class)))
                .thenReturn(map("id", 901L));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantNotificationService(notificationService);

        service.executeObjectTriggeredRules(88L, 10L, "customer_score_changed", "customer", 501L,
                map("priority", "high", "ownerUserId", 30L));

        ArgumentCaptor<Map> bodyCaptor = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createTenantNotification(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq(20L), bodyCaptor.capture());
        assertEquals("automation_action", bodyCaptor.getValue().get("notificationType"));
        assertEquals("客户评分变化", bodyCaptor.getValue().get("title"));
        assertEquals("customer", bodyCaptor.getValue().get("sourceType"));
        assertEquals(501L, bodyCaptor.getValue().get("sourceId"));
        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("success", log.getStatus());
        assertEquals("create_notification", log.getActionType());
        assertEquals("customer", log.getObjectType());
        assertEquals(501L, log.getObjectId());
        assertEquals(20L, log.getTargetUserId());
    }

    /**
     * 验证 notify_owner 会从对象事实中读取负责人并创建站内通知。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotifyOwnerThroughDomainService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        AutomationRule rule = new AutomationRule(603L, 88L, "合同临期提醒负责人",
                "contract_expiring", null, null, "notify_owner",
                "{\"title\":\"合同即将到期\"}", true, 10, "contract_owner_notice", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(notificationService.createTenantNotification(any(Long.class), any(Long.class), any(Map.class)))
                .thenReturn(map("id", 902L));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantNotificationService(notificationService);

        service.executeObjectTriggeredRules(88L, 10L, "contract_expiring", "contract", 701L,
                map("ownerUserId", 30L));

        verify(notificationService).createTenantNotification(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq(30L), any(Map.class));
        assertEquals("success", capturedLog(logMapper).getStatus());
    }

    /**
     * 验证 tag_object 会调用对象标签服务，并按实际新增关系数记录创建数量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBindObjectTagsThroughDomainService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantTagService tagService = mock(TenantTagService.class);
        AutomationRule rule = new AutomationRule(604L, 88L, "高价值客户打标",
                "customer_score_changed", null, null, "tag_object",
                "{\"tagIds\":[8,9]}", true, 10, "customer_high_value_tag", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(tagService.bindObjectTags(88L, 10L, "customer", 501L, Arrays.asList(8L, 9L)))
                .thenReturn(map("boundCount", 2));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantTagService(tagService);

        service.executeObjectTriggeredRules(88L, 10L, "customer_score_changed", "customer", 501L,
                Collections.<String, Object>emptyMap());

        verify(tagService).bindObjectTags(88L, 10L, "customer", 501L, Arrays.asList(8L, 9L));
        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("success", log.getStatus());
        assertEquals(2, log.getCreatedCount());
    }

    /**
     * 验证 change_customer_lifecycle 只通过客户命令服务调整客户生命周期。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldChangeCustomerLifecycleThroughCommandService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantCustomerCommandService customerCommandService = mock(TenantCustomerCommandService.class);
        AutomationRule rule = new AutomationRule(605L, 88L, "客户转入风险阶段",
                "customer_stale", null, null, "change_customer_lifecycle",
                "{\"lifecycleStage\":\"risk\"}", true, 10, "customer_risk_stage", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(customerCommandService.changeCustomerLifecycleByAutomation(88L, 10L, 501L, "risk"))
                .thenReturn(map("changedCount", 1));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantCustomerCommandService(customerCommandService);

        service.executeObjectTriggeredRules(88L, 10L, "customer_stale", "customer", 501L,
                Collections.<String, Object>emptyMap());

        verify(customerCommandService).changeCustomerLifecycleByAutomation(88L, 10L, 501L, "risk");
        assertEquals("success", capturedLog(logMapper).getStatus());
    }

    /**
     * 验证 assign_owner 对客户对象调用客户命令服务，负责人来源优先使用动作配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignCustomerOwnerThroughCommandService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantCustomerCommandService customerCommandService = mock(TenantCustomerCommandService.class);
        AutomationRule rule = new AutomationRule(606L, 88L, "客户自动分配负责人",
                "customer_score_changed", null, null, "assign_owner",
                "{\"ownerUserId\":31}", true, 10, "customer_assign_owner", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(customerCommandService.assignCustomerOwnerByAutomation(88L, 10L, 501L, 31L))
                .thenReturn(map("changedCount", 1));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantCustomerCommandService(customerCommandService);

        service.executeObjectTriggeredRules(88L, 10L, "customer_score_changed", "customer", 501L,
                map("ownerUserId", 20L));

        verify(customerCommandService).assignCustomerOwnerByAutomation(88L, 10L, 501L, 31L);
        assertEquals("success", capturedLog(logMapper).getStatus());
    }

    /**
     * 验证 assign_owner 对商机对象复用批量分配服务，并保持商机审计由领域服务写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignOpportunityOwnerThroughBulkOperationService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantOpportunityBulkOperationService opportunityBulkOperationService =
                mock(TenantOpportunityBulkOperationService.class);
        AutomationRule rule = new AutomationRule(607L, 88L, "商机自动分配负责人",
                "opportunity_amount_changed", null, null, "assign_owner",
                "{\"ownerUserId\":32}", true, 10, "opportunity_assign_owner", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityBulkOperationService.bulkAssign(88L, 10L, "owner",
                Collections.singletonList(901L), 32L)).thenReturn(map("successCount", 1));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantOpportunityBulkOperationService(opportunityBulkOperationService);

        service.executeObjectTriggeredRules(88L, 10L, "opportunity_amount_changed", "opportunity", 901L,
                map("ownerUserId", 20L));

        verify(opportunityBulkOperationService).bulkAssign(88L, 10L, "owner",
                Collections.singletonList(901L), 32L);
        assertEquals("success", capturedLog(logMapper).getStatus());
    }

    /**
     * 验证 assign_lead 在对象触发入口仍复用线索分配服务，负责人和历史由线索服务处理。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignLeadFromObjectTriggeredRuleThroughAssignmentService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantLeadAssignmentService leadAssignmentService = mock(TenantLeadAssignmentService.class);
        AutomationRule rule = new AutomationRule(608L, 88L, "线索按负载分配",
                "lead_scored", null, null, "assign_lead",
                "{\"strategy\":\"load\"}", true, 10, "lead_object_assign", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantLeadAssignmentService(leadAssignmentService);

        service.executeObjectTriggeredRules(88L, 10L, "lead_scored", "lead", 301L,
                Collections.<String, Object>emptyMap());

        ArgumentCaptor<Map> bodyCaptor = ArgumentCaptor.forClass(Map.class);
        verify(leadAssignmentService).autoAssignTenantLeads(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq(10L), bodyCaptor.capture());
        assertEquals(Collections.singletonList(301L), bodyCaptor.getValue().get("leadIds"));
        assertEquals("success", capturedLog(logMapper).getStatus());
    }

    /**
     * 验证 create_renewal_opportunity 只对合同对象调用续约服务生成商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalOpportunityThroughContractService() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantContractRenewalService contractRenewalService = mock(TenantContractRenewalService.class);
        AutomationRule rule = new AutomationRule(609L, 88L, "合同到期创建续约商机",
                "contract_expiring", null, null, "create_renewal_opportunity",
                "{}", true, 10, "contract_renewal_opportunity", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contractRenewalService.createRenewalOpportunity(88L, 10L, 701L))
                .thenReturn(map("opportunityId", 1001L));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantContractRenewalService(contractRenewalService);

        service.executeObjectTriggeredRules(88L, 10L, "contract_expiring", "contract", 701L,
                Collections.<String, Object>emptyMap());

        verify(contractRenewalService).createRenewalOpportunity(88L, 10L, 701L);
        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("success", log.getStatus());
        assertTrue(log.getDetail().contains("商机=1001"));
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
        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("success", log.getStatus());
        assertEquals(1, log.getCreatedCount());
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
     * 验证站内通知类动作通过唯一幂等键原子认领，冲突时不执行动作也不追加跳过日志。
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
        doThrow(new DuplicateKeyException("duplicate idempotency key"))
                .when(logMapper).insert(any(AutomationExecutionLog.class));
        TenantAutomationExecutionService service = new TenantAutomationExecutionService(provider(ruleMapper),
                provider(mock(FollowTaskMapper.class)), provider(logMapper));
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        service.setTenantNotificationService(notificationService);

        service.executeObjectTriggeredRules(88L, 10L, "customer_score_changed", "customer", 901L,
                map("priority", "high", "ownerUserId", 20L));

        ArgumentCaptor<AutomationExecutionLog> claimCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(claimCaptor.capture());
        assertEquals("running", claimCaptor.getValue().getStatus());
        assertTrue(claimCaptor.getValue().getIdempotencyKey().contains("customer_score_notice"));
        verify(notificationService, never()).createTenantNotification(any(Long.class), any(Long.class), any(Map.class));
        verify(logMapper, never()).update(any(), any());
    }

    /**
     * 验证动作失败日志会脱敏并限制长度，避免凭证或超长错误污染执行日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRedactSensitiveFailureDetail() {
        AutomationRuleMapper ruleMapper = mock(AutomationRuleMapper.class);
        AutomationExecutionLogMapper logMapper = mock(AutomationExecutionLogMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        AutomationRule rule = new AutomationRule(610L, 88L, "敏感错误通知",
                "customer_score_changed", null, null, "create_notification",
                "{\"recipientUserId\":20,\"title\":\"客户评分变化\"}",
                true, 10, "sensitive_failure_notice", 10L);
        when(ruleMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(rule));
        when(logMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(notificationService.createTenantNotification(any(Long.class), any(Long.class), any(Map.class)))
                .thenThrow(new IllegalStateException("token=sk-abcdef123456 password=secret123 apiKey=abcdef"));
        TenantAutomationExecutionService service = objectService(ruleMapper, logMapper);
        service.setTenantNotificationService(notificationService);

        service.executeObjectTriggeredRules(88L, 10L, "customer_score_changed", "customer", 501L,
                Collections.<String, Object>emptyMap());

        AutomationExecutionLog log = capturedLog(logMapper);
        assertEquals("failed", log.getStatus());
        assertFalse(log.getDetail().contains("sk-abcdef123456"));
        assertFalse(log.getDetail().contains("secret123"));
        assertFalse(log.getDetail().contains("abcdef"));
        assertTrue(log.getDetail().length() <= 500);
        assertTrue(log.getDetail().contains("[REDACTED]"));
    }

    private TenantAutomationExecutionService objectService(AutomationRuleMapper ruleMapper,
                                                          AutomationExecutionLogMapper logMapper) {
        return new TenantAutomationExecutionService(provider(ruleMapper), provider(mock(FollowTaskMapper.class)),
                provider(logMapper));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private AutomationExecutionLog capturedLog(AutomationExecutionLogMapper logMapper) {
        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(logMapper).insert(logCaptor.capture());
        return logCaptor.getValue();
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
