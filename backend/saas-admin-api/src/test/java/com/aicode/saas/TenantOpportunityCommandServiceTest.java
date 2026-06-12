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
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantNotificationService;
import com.aicode.saas.service.TenantOpportunityCommandService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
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
        service.setTenantActivitySyncService(activitySyncService);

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
        verify(activitySyncService).syncFollowTask(any(FollowTask.class), org.mockito.Mockito.eq(20L));
    }

    /**
     * 验证创建商机时允许使用当前租户自定义阶段，并返回租户配置的阶段名称。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateOpportunityWithTenantCustomStageConfiguration() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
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
        when(salesStageMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(java.util.Arrays.asList(
                        new SalesStage(null, 88L, "default", "discovery", "需求调研", "open", 20, 10, "active"),
                        new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 20, "active"),
                        new SalesStage(null, 88L, "default", "won", "赢单", "won", 100, 30, "active"),
                        new SalesStage(null, 88L, "default", "lost", "输单", "lost", 0, 40, "active")
                ));
        doAnswer(invocation -> {
            Opportunity inserted = invocation.getArgument(0);
            ReflectionTestUtils.setField(inserted, "id", 902L);
            return 1;
        }).when(opportunityMapper).insert(any(Opportunity.class));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), provider(customerMapper), provider(opportunityMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(),
                provider(salesProcessService));
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.createTenantOpportunity(88L, 20L, "member", map(
                "customerId", 501L,
                "name", "企业软件采购",
                "amountCent", 128000,
                "stage", "contract"
        ));

        assertEquals("contract", result.get("stage"));
        assertEquals("合同确认", result.get("stageName"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).insert(opportunityCaptor.capture());
        assertEquals("default", opportunityCaptor.getValue().getPipelineCode());
        assertEquals("contract", opportunityCaptor.getValue().getStage());
    }

    /**
     * 验证创建商机时可选择租户内非默认销售管道，并只允许使用该管道下的阶段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateOpportunityWithSelectedSalesPipeline() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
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
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(
                new SalesStage(null, 88L, "renewal", "renewal_check", "续费确认", "open", 60, 10, "active"),
                new SalesStage(null, 88L, "renewal", "renewal_won", "续费成功", "won", 100, 20, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), provider(customerMapper), provider(opportunityMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(),
                provider(salesProcessService));

        Map<String, Object> result = service.createTenantOpportunity(88L, 20L, "member", map(
                "customerId", 501L,
                "name", "续费商机",
                "amountCent", 68000,
                "pipelineCode", "renewal",
                "stage", "renewal_check"
        ));

        assertEquals("renewal", result.get("pipelineCode"));
        assertEquals("renewal_check", result.get("stage"));
        assertEquals("续费确认", result.get("stageName"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).insert(opportunityCaptor.capture());
        assertEquals("renewal", opportunityCaptor.getValue().getPipelineCode());
        assertEquals("renewal_check", opportunityCaptor.getValue().getStage());
    }

    /**
     * 验证租户配置了销售阶段后，商机阶段不能使用未启用或不存在的阶段编码。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectOpportunityStageOutsideTenantSalesProcess() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(salesStageMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(java.util.Arrays.asList(
                        new SalesStage(null, 88L, "default", "discovery", "需求调研", "open", 20, 10, "active"),
                        new SalesStage(null, 88L, "default", "won", "赢单", "won", 100, 30, "active"),
                        new SalesStage(null, 88L, "default", "lost", "输单", "lost", 0, 40, "active")
                ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), provider(customerMapper), provider(opportunityMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(),
                provider(salesProcessService));

        IllegalArgumentException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.createTenantOpportunity(88L, 20L, "member", map(
                        "customerId", 501L,
                        "name", "企业软件采购",
                        "amountCent", 128000,
                        "stage", "proposal"
                )));

        assertEquals("商机阶段不属于当前销售流程", error.getMessage());
        verify(opportunityMapper, never()).insert(any(Opportunity.class));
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
        when(opportunityMapper.update(any(), any())).thenReturn(1);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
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
        service.setTenantActivitySyncService(activitySyncService);
        service.setAutomationExecutionService(automationExecutionService);
        service.setTenantNotificationService(notificationService);

        Map<String, Object> result = service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map(
                "stage", "won",
                "closeReason", "预算和合同条款确认",
                "closeCompetitor", "竞品A",
                "closeReview", "赢在交付周期和权限模型",
                "closeNextStep", "生成合同并安排启动会"
        ));

        assertEquals("won", result.get("stage"));
        assertEquals("won", result.get("status"));
        assertNull(result.get("lossReason"));
        ArgumentCaptor<QueryWrapper> opportunityReadCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectOne(opportunityReadCaptor.capture());
        assertTenantScoped(opportunityReadCaptor.getValue(), 88L);
        assertTrue(opportunityReadCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        ArgumentCaptor<UpdateWrapper> opportunityUpdateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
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
        verify(automationExecutionService).executeOpportunityStageChanged(88L, opportunity, "proposal", "won");
        verify(notificationService, never())
                .createTenantNotification(any(Long.class), any(Long.class), any(Map.class));
        verify(activitySyncService).syncOpportunityStageHistory(any(Opportunity.class), any(OpportunityStageHistory.class));
        verify(activitySyncService).syncFollowTask(any(FollowTask.class), org.mockito.Mockito.eq(20L));
    }

    /**
     * 验证赢单推进必须保留结构化关闭复盘，并把关闭复盘快照写入阶段历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldStoreWonCloseReviewAndStageHistorySnapshot() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.update(any(), any())).thenReturn(1);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(3), null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);
        service.setOpportunityStageHistoryMapper(historyMapper);

        Map<String, Object> result = service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map(
                "stage", "won",
                "closeReason", "决策委员会确认采购",
                "closeCompetitor", "竞品A",
                "closeReview", "赢在权限模型和交付周期",
                "closeNextStep", "生成合同并安排启动会"
        ));

        assertEquals("won", result.get("status"));
        assertEquals("won", result.get("closeType"));
        assertEquals("决策委员会确认采购", result.get("closeReason"));
        assertEquals("竞品A", result.get("closeCompetitor"));
        assertEquals("赢在权限模型和交付周期", result.get("closeReview"));
        assertEquals("生成合同并安排启动会", result.get("closeNextStep"));
        ArgumentCaptor<OpportunityStageHistory> historyCaptor = ArgumentCaptor.forClass(OpportunityStageHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("won", ReflectionTestUtils.getField(historyCaptor.getValue(), "closeType"));
        assertEquals("决策委员会确认采购", ReflectionTestUtils.getField(historyCaptor.getValue(), "closeReason"));
    }

    /**
     * 验证赢单推进缺少复盘字段时拒绝写入，避免成交后无法支撑复盘分析。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectWonStageWhenCloseReviewMissing() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(3), null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "won", "赢单", "won", 100, 0, "", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider(), provider(salesProcessService));

        IllegalArgumentException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map(
                        "stage", "won",
                        "closeReason", "预算确认",
                        "closeCompetitor", "竞品A"
                )));

        assertEquals("关闭复盘说明和下一步动作不能为空", error.getMessage());
        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
    }

    /**
     * 验证管理员推进他人商机阶段后会通知商机负责人，通知来源指向当前商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotifyOpportunityOwnerWhenOtherActorChangesStage() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.update(any(), any())).thenReturn(1);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(3), null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);
        service.setOpportunityStageHistoryMapper(historyMapper);
        service.setTenantNotificationService(notificationService);

        service.updateTenantOpportunityStage(88L, 10L, "admin", 901L, map("stage", "negotiation"));

        ArgumentCaptor<Map> notificationCaptor = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createTenantNotification(org.mockito.Mockito.eq(88L),
                org.mockito.Mockito.eq(20L), notificationCaptor.capture());
        assertEquals("opportunity_stage_changed", notificationCaptor.getValue().get("notificationType"));
        assertEquals("opportunity", notificationCaptor.getValue().get("sourceType"));
        assertEquals(901L, notificationCaptor.getValue().get("sourceId"));
    }

    /**
     * 验证租户管理员按服务端全租户范围推进他人商机，不能被误收敛为本人商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowTenantAdminToChangeOtherOwnerOpportunityStage() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.update(any(), any())).thenReturn(1);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "团队商机", 21L,
                128000, "proposal", LocalDate.now().plusDays(10), null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);
        service.setOpportunityStageHistoryMapper(historyMapper);

        Map<String, Object> result = service.updateTenantOpportunityStage(88L, 10L, "tenant_admin",
                901L, map("stage", "negotiation"));

        assertEquals("negotiation", result.get("stage"));
        assertEquals(21L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> readCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectOne(readCaptor.capture());
        assertTenantScoped(readCaptor.getValue(), 88L);
        assertFalse(readCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        verify(opportunityMapper).update(any(Opportunity.class), any(UpdateWrapper.class));
        verify(historyMapper).insert(any(OpportunityStageHistory.class));
    }

    /**
     * 验证部门主管可推进部门成员商机，但服务端查询仍必须带负责人范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowDepartmentManagerToChangeDepartmentOpportunityStage() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.update(any(), any())).thenReturn(1);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "部门成员商机", 21L,
                128000, "proposal", LocalDate.now().plusDays(10), null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(member(701L, 88L, 20L, "department_manager", 30L));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(
                member(701L, 88L, 20L, "department_manager", 30L),
                member(702L, 88L, 21L, "member", 30L)
        ));
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                provider(tenantMemberMapper), missingProvider(), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);
        service.setOpportunityStageHistoryMapper(historyMapper);

        Map<String, Object> result = service.updateTenantOpportunityStage(88L, 20L, "department_manager",
                901L, map("stage", "negotiation"));

        assertEquals("negotiation", result.get("stage"));
        assertEquals(21L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> readCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectOne(readCaptor.capture());
        assertTenantScoped(readCaptor.getValue(), 88L);
        assertTrue(readCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        assertTrue(readCaptor.getValue().getParamNameValuePairs().containsValue(21L));
        verify(opportunityMapper).update(any(Opportunity.class), any(UpdateWrapper.class));
        verify(historyMapper).insert(any(OpportunityStageHistory.class));
    }

    /**
     * 验证阶段配置要求输单原因时，商机推进到输单阶段必须提交原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectStageChangeWhenRequiredLossReasonMissing() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(3), LocalDateTime.now().plusDays(1));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "lost", "输单", "lost", 0, 0, "lossReason", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider(), provider(salesProcessService));

        IllegalArgumentException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map(
                        "stage", "lost"
                )));

        assertEquals("推进到该阶段必须填写输单原因", error.getMessage());
        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
    }

    /**
     * 验证进入输单阶段时必须完整提交复盘字段，避免老板看板只能看到单一原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLostStageWhenReviewFieldsMissing() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.now().plusDays(3), LocalDateTime.now().plusDays(1));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "lost", "输单", "lost", 0, 0, "lossReason", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider(), provider(salesProcessService));

        IllegalArgumentException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map(
                        "stage", "lost",
                        "lossReason", "价格过高",
                        "lostCompetitor", "竞品A"
                )));

        assertEquals("输单复盘说明和下一步建议不能为空", error.getMessage());
        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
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
        when(opportunityMapper.update(any(), any())).thenReturn(1);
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
        ArgumentCaptor<UpdateWrapper> opportunityUpdateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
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
     * 验证阶段配置要求预计成交日时，普通编辑进入该阶段也必须提交预计成交日。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectOpportunityUpdateWhenRequiredExpectedCloseDateMissing() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", null, null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 21, "expectedCloseDate", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityCommandService service = new TenantOpportunityCommandService(provider(planMapper),
                provider(subscriptionMapper), missingProvider(), provider(opportunityMapper),
                missingProvider(), missingProvider(), missingProvider(), provider(salesProcessService));

        IllegalArgumentException error = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.updateTenantOpportunity(88L, 20L, "member", 901L, map(
                        "name", "专业版续费",
                        "amountCent", 128000,
                        "stage", "contract"
                )));

        assertEquals("推进到该阶段必须填写预计成交日", error.getMessage());
        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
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
        when(opportunityMapper.update(any(), any())).thenReturn(1);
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
    private void assertTenantScoped(AbstractWrapper<?, ?, ?> wrapper, Long tenantId) {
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

    private TenantMember member(Long id, Long tenantId, Long userId, String roleCode, Long departmentId) {
        TenantMember member = new TenantMember(id, tenantId, userId, roleCode);
        member.assignDepartment(departmentId);
        return member;
    }
}
