package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.SalesPipelineMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.SalesPipeline;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantOpportunityQueryService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户商机查询服务测试，验证商机列表筛选、套餐校验和数据权限从旧控制台门面迁入独立领域服务。
 */
class TenantOpportunityQueryServiceTest {

    /**
     * 验证普通成员查询商机时忽略前端负责人筛选，并在租户、状态、金额和预计成交日期范围内读取。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnTenantOpportunitiesWithinOwnerAndFilterScope() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity matching = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                180000, "proposal", LocalDate.of(2026, 6, 12), null);
        Opportunity foreignTenant = new Opportunity(902L, 99L, 501L, "其他租户商机", 20L,
                180000, "proposal", LocalDate.of(2026, 6, 12), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(matching, foreignTenant));
        when(userAccountMapper.selectById(20L))
                .thenReturn(new UserAccount(20L, "销售A", "sales-a@example.com", "[REDACTED]"));
        TenantOpportunityQueryService service = new TenantOpportunityQueryService(provider(planMapper),
                provider(subscriptionMapper), provider(opportunityMapper),
                new ConsoleDisplayNameResolver(missingProvider(), provider(userAccountMapper)));

        List<Map<String, Object>> rows = service.tenantOpportunities(88L, "proposal", "open",
                999L, 100000, 200000, "2026-06-01", "2026-06-30", 20L, "member");

        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals(20L, rows.get(0).get("ownerUserId"));
        assertEquals("销售A", rows.get(0).get("ownerName"));
        assertEquals("报价方案", rows.get(0).get("stageName"));
        ArgumentCaptor<QueryWrapper> opportunityQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectList(opportunityQueryCaptor.capture());
        QueryWrapper query = opportunityQueryCaptor.getValue();
        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("stage"));
        assertTrue(sqlSegment.contains("status"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("amount_cent"));
        assertTrue(sqlSegment.contains("expected_close_date"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue("proposal"));
        assertTrue(query.getParamNameValuePairs().containsValue("open"));
        assertTrue(query.getParamNameValuePairs().containsValue(20L));
        assertTrue(query.getParamNameValuePairs().containsValue(100000));
        assertTrue(query.getParamNameValuePairs().containsValue(200000));
        assertTrue(query.getParamNameValuePairs().containsValue(LocalDate.of(2026, 6, 1)));
        assertTrue(query.getParamNameValuePairs().containsValue(LocalDate.of(2026, 6, 30)));
    }

    /**
     * 验证商机列表使用租户销售流程阶段名称，避免自定义阶段创建后列表仍显示未知阶段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnCustomStageNameFromTenantSalesProcess() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "企业软件采购", 20L,
                180000, "contract", LocalDate.of(2026, 6, 12), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 20, "active"),
                new SalesStage(null, 88L, "default", "won", "赢单", "won", 100, 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityQueryService service = new TenantOpportunityQueryService(provider(planMapper),
                provider(subscriptionMapper), provider(opportunityMapper),
                new ConsoleDisplayNameResolver(missingProvider(), missingProvider()),
                provider(salesProcessService));

        List<Map<String, Object>> rows = service.tenantOpportunities(88L, "contract", "open",
                null, null, null, null, null, 20L, "owner");

        assertEquals(1, rows.size());
        assertEquals("合同确认", rows.get(0).get("stageName"));
    }

    /**
     * 验证商机列表可按销售管道筛选，并使用该管道下的阶段名称展示。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterTenantOpportunitiesBySalesPipeline() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity renewal = new Opportunity(901L, 88L, 501L, "续费商机", 20L,
                68000, "renewal_check", LocalDate.of(2026, 6, 12), null);
        renewal.usePipeline("renewal");
        Opportunity defaultPipeline = new Opportunity(902L, 88L, 501L, "新购商机", 20L,
                180000, "contract", LocalDate.of(2026, 6, 12), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(renewal, defaultPipeline));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "renewal", "renewal_check", "续费确认", "open", 60, 10, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityQueryService service = new TenantOpportunityQueryService(provider(planMapper),
                provider(subscriptionMapper), provider(opportunityMapper),
                new ConsoleDisplayNameResolver(missingProvider(), missingProvider()),
                provider(salesProcessService));

        List<Map<String, Object>> rows = service.tenantOpportunities(88L, "renewal", "renewal_check", "open",
                null, null, null, null, null, 20L, "owner");

        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        assertEquals("renewal", rows.get(0).get("pipelineCode"));
        assertEquals("续费确认", rows.get(0).get("stageName"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("pipeline_code"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue("renewal"));
    }

    /**
     * 验证免费版不能读取商机列表，商机和销售漏斗只作为付费 CRM 能力开放。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantOpportunityQueryForFreePlan() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "free", "register"));
        when(planMapper.selectById("free"))
                .thenReturn(new Plan("free", "免费版", 0, 3, 20, false, false));
        TenantOpportunityQueryService service = new TenantOpportunityQueryService(provider(planMapper),
                provider(subscriptionMapper), provider(opportunityMapper),
                new ConsoleDisplayNameResolver(missingProvider(), missingProvider()));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.tenantOpportunities(88L, null, null, null,
                        null, null, null, null, 20L, "owner"));

        assertEquals("当前套餐未开通销售工作台", thrown.getMessage());
    }

    /**
     * 验证商机看板按管道和阶段聚合卡片，并补齐停滞天数、最近活动和负责人展示字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldGroupTenantOpportunityKanbanByPipelineStageAndCardSignals() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesPipelineMapper salesPipelineMapper = mock(SalesPipelineMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        CrmActivityRelationMapper activityRelationMapper = mock(CrmActivityRelationMapper.class);
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity renewal = new Opportunity(901L, 88L, 501L, "续费商机", 20L,
                68000, "renewal_check", LocalDate.of(2026, 6, 12),
                LocalDateTime.of(2026, 6, 10, 10, 0));
        renewal.usePipeline("renewal");
        Opportunity foreignTenant = new Opportunity(902L, 99L, 501L, "其他租户商机", 20L,
                68000, "renewal_check", LocalDate.of(2026, 6, 12), null);
        foreignTenant.usePipeline("renewal");
        Opportunity otherStage = new Opportunity(903L, 88L, 501L, "其他阶段商机", 20L,
                88000, "won", LocalDate.of(2026, 6, 12), null);
        otherStage.usePipeline("renewal");
        when(opportunityMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(renewal, foreignTenant, otherStage));
        when(userAccountMapper.selectById(20L))
                .thenReturn(new UserAccount(20L, "销售A", "sales-a@example.com", "[REDACTED]"));
        when(salesPipelineMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesPipeline(701L, 88L, "renewal", "续费管道", "active")
        ));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "renewal", "renewal_check", "续费确认", "open", 60, 3, "", 10, "active")
        ));
        OpportunityStageHistory history = new OpportunityStageHistory(1L, 88L, 501L, 901L,
                "proposal", "renewal_check", 20L);
        ReflectionTestUtils.setField(history, "changedAt", LocalDate.now().minusDays(5).atStartOfDay());
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(history));
        LocalDateTime lastFollowAt = LocalDateTime.of(2026, 6, 8, 9, 30);
        when(activityRelationMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CrmActivityRelation(801L, 88L, 1001L, "opportunity", 901L, "primary")
        ));
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CrmActivity(1001L, 88L, "follow_task", "internal", "跟进续费商机",
                        "确认续费预算", null, "opportunity", 901L, 501L, null, 901L,
                        20L, 20L, lastFollowAt, null, "completed", "normal",
                        "follow_task", 1001L, "opportunity-follow:1001", 20L, 20L)
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(provider(salesPipelineMapper),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityQueryService service = new TenantOpportunityQueryService(provider(planMapper),
                provider(subscriptionMapper), provider(opportunityMapper),
                new ConsoleDisplayNameResolver(missingProvider(), provider(userAccountMapper)),
                provider(salesProcessService));
        service.setOpportunityKanbanDependencies(provider(stageHistoryMapper),
                provider(activityMapper), provider(activityRelationMapper));

        Map<String, Object> board = service.tenantOpportunityKanban(88L, "renewal", "renewal_check", "open",
                null, null, null, null, null, 20L, "owner");

        assertEquals(1, board.get("totalCount"));
        assertEquals(68000L, board.get("totalAmountCent"));
        List<Map<String, Object>> pipelines = (List<Map<String, Object>>) board.get("pipelines");
        assertEquals(1, pipelines.size());
        assertEquals("renewal", pipelines.get(0).get("pipelineCode"));
        assertEquals("续费管道", pipelines.get(0).get("pipelineName"));
        List<Map<String, Object>> stages = (List<Map<String, Object>>) pipelines.get(0).get("stages");
        assertEquals(1, stages.size());
        assertEquals("renewal_check", stages.get(0).get("stageCode"));
        assertEquals("续费确认", stages.get(0).get("stageName"));
        assertEquals(1, stages.get(0).get("count"));
        assertEquals(68000L, stages.get(0).get("amountCent"));
        List<Map<String, Object>> cards = (List<Map<String, Object>>) stages.get(0).get("cards");
        assertEquals(1, cards.size());
        Map<String, Object> card = cards.get(0);
        assertEquals(901L, card.get("id"));
        assertEquals("续费商机", card.get("name"));
        assertEquals("销售A", card.get("ownerName"));
        assertEquals(5L, card.get("stalledDays"));
        assertEquals(3, card.get("stayLimitDays"));
        assertEquals(lastFollowAt, card.get("lastFollowAt"));
        assertEquals(LocalDateTime.of(2026, 6, 10, 10, 0), card.get("nextFollowAt"));
    }

    /**
     * 验证部门主管商机看板只读取本人部门负责人范围，异常 Mapper 返回的部门外商机仍会被二次过滤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldConstrainDepartmentManagerOpportunityKanbanToDepartmentOwnerScope() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        TenantDepartmentMapper tenantDepartmentMapper = mock(TenantDepartmentMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity departmentOpportunity = new Opportunity(901L, 88L, 501L, "部门商机", 21L,
                180000, "proposal", LocalDate.of(2026, 6, 12), null);
        Opportunity outsiderOpportunity = new Opportunity(902L, 88L, 502L, "部门外商机", 31L,
                280000, "proposal", LocalDate.of(2026, 6, 12), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(departmentOpportunity, outsiderOpportunity));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(member(701L, 88L, 20L, "department_manager", 30L));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(701L, 88L, 20L, "department_manager", 30L),
                member(702L, 88L, 21L, "member", 30L)
        ));
        when(tenantDepartmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantOpportunityQueryService service = new TenantOpportunityQueryService(provider(planMapper),
                provider(subscriptionMapper), provider(opportunityMapper),
                new ConsoleDisplayNameResolver(missingProvider(), missingProvider()));
        service.setDataScopeDependencies(missingProvider(), provider(tenantMemberMapper), provider(tenantDepartmentMapper));

        Map<String, Object> board = service.tenantOpportunityKanban(88L, null, null, "open",
                null, null, null, null, null, 20L, "department_manager");

        assertEquals(1, board.get("totalCount"));
        Map<String, Object> card = firstKanbanCard(board);
        assertTrue(card != null);
        assertEquals(901L, card.get("id"));
        assertEquals(21L, card.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(21L));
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

    @SuppressWarnings("unchecked")
    private Map<String, Object> firstKanbanCard(Map<String, Object> board) {
        List<Map<String, Object>> pipelines = (List<Map<String, Object>>) board.get("pipelines");
        for (Map<String, Object> pipeline : pipelines) {
            List<Map<String, Object>> stages = (List<Map<String, Object>>) pipeline.get("stages");
            for (Map<String, Object> stage : stages) {
                List<Map<String, Object>> cards = (List<Map<String, Object>>) stage.get("cards");
                if (!cards.isEmpty()) {
                    return cards.get(0);
                }
            }
        }
        return null;
    }

    private TenantMember member(Long id, Long tenantId, Long userId, String roleCode, Long departmentId) {
        TenantMember member = new TenantMember(id, tenantId, userId, roleCode);
        member.assignDepartment(departmentId);
        return member;
    }
}
