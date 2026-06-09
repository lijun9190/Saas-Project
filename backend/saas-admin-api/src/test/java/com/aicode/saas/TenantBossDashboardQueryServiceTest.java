package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBossDashboardQueryService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户老板看板查询服务测试，验证经营驾驶舱读模型逐步从旧控制台巨型门面下沉。
 */
class TenantBossDashboardQueryServiceTest {

    /**
     * 验证老板看板查询服务完成迁移后，生产依赖中不再保留旧控制台巨型门面。
     */
    @Test
    void shouldNotDependOnLegacyFacadeAfterBossDashboardQueriesMigrated() {
        assertFalse(Arrays.stream(TenantBossDashboardQueryService.class.getDeclaredFields())
                .anyMatch(field -> "com.aicode.saas.service.SaasConsoleQueryService".equals(field.getType().getName())));
        assertFalse(Arrays.stream(TenantBossDashboardQueryService.class.getConstructors())
                .flatMap(constructor -> Arrays.stream(constructor.getParameterTypes()))
                .anyMatch(parameterType -> "com.aicode.saas.service.SaasConsoleQueryService"
                        .equals(parameterType.getName())));
    }

    /**
     * 验证老板看板汇总直接在查询服务聚合线索、跟进任务和商机，不再委托旧控制台巨型门面。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSummaryWithoutLegacyFacade() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<FollowTaskMapper> followTaskMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OpportunityMapper> opportunityMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(followTaskMapperProvider.getIfAvailable()).thenReturn(followTaskMapper);
        when(opportunityMapperProvider.getIfAvailable()).thenReturn(opportunityMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Lead todayLead = new Lead(301L, 88L, "今日线索", "官网", 20L);
        Lead otherOwnerLead = new Lead(302L, 88L, "他人线索", "展会", 21L);
        Lead foreignTenantLead = new Lead(303L, 99L, "其他租户线索", "官网", 20L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                todayLead, otherOwnerLead, foreignTenantLead
        ));
        FollowTask todayCompleted = new FollowTask(701L, 88L, 20L, "lead", 301L,
                "今日完成", "已跟进", LocalDateTime.now().plusHours(1));
        todayCompleted.complete(LocalDateTime.now());
        FollowTask overduePending = new FollowTask(702L, 88L, 20L, "customer", 501L,
                "逾期任务", "需要跟进", LocalDate.now().minusDays(1).atTime(9, 0));
        FollowTask otherOwnerTask = new FollowTask(703L, 88L, 21L, "lead", 302L,
                "他人任务", "不可见", LocalDate.now().minusDays(1).atTime(9, 0));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                todayCompleted, overduePending, otherOwnerTask
        ));
        Opportunity wonThisMonth = new Opportunity(901L, 88L, 501L, "本月赢单", 20L,
                100000, "won", LocalDate.now(), null);
        wonThisMonth.changeStage("won", "won");
        Opportunity expectedThisMonth = new Opportunity(902L, 88L, 501L, "本月预计", 20L,
                200000, "proposal", LocalDate.now(), LocalDate.now().minusDays(1).atTime(9, 0));
        Opportunity otherOwnerOpportunity = new Opportunity(903L, 88L, 502L, "他人商机", 21L,
                400000, "proposal", LocalDate.now(), LocalDate.now().minusDays(1).atTime(9, 0));
        Opportunity foreignTenantOpportunity = new Opportunity(904L, 99L, 501L, "其他租户商机", 20L,
                500000, "proposal", LocalDate.now(), LocalDate.now().minusDays(1).atTime(9, 0));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                wonThisMonth, expectedThisMonth, otherOwnerOpportunity, foreignTenantOpportunity
        ));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                planMapperProvider, subscriptionMapperProvider, null, null, leadMapperProvider,
                followTaskMapperProvider, opportunityMapperProvider, null, null, null);

        Map<String, Object> summary = service.tenantBossDashboardSummary(88L, 20L, "member");

        assertEquals("professional", summary.get("planCode"));
        assertEquals("专业版", summary.get("planName"));
        assertEquals(1, summary.get("todayNewLeadCount"));
        assertEquals(1, summary.get("todayFollowedCount"));
        assertEquals(1, summary.get("overdueFollowCount"));
        assertEquals(100000L, summary.get("monthWonAmountCent"));
        assertEquals(200000L, summary.get("monthExpectedAmountCent"));
        assertEquals(110000L, summary.get("monthForecastAmountCent"));
        assertEquals(1, summary.get("highRiskOpportunityCount"));
    }

    /**
     * 验证部门主管看板按本部门及下级成员范围查询，不能退化为只看本人或全租户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSummaryWithinDepartmentManagerDataScope() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        TenantDepartmentMapper tenantDepartmentMapper = mock(TenantDepartmentMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(member(1L, 88L, 20L, "department_manager", 100L));
        when(tenantDepartmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantDepartment(100L, 88L, null, "销售部"),
                new TenantDepartment(101L, 88L, 100L, "华东组")
        ));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(1L, 88L, 20L, "department_manager", 100L),
                member(2L, 88L, 21L, "member", 101L)
        ));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "主管线索", "官网", 20L),
                new Lead(302L, 88L, "下级线索", "展会", 21L),
                new Lead(303L, 88L, "部门外线索", "官网", 22L)
        ));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new FollowTask(701L, 88L, 20L, "lead", 301L, "主管任务", "", LocalDateTime.now()),
                new FollowTask(702L, 88L, 21L, "lead", 302L, "下级任务", "", LocalDateTime.now()),
                new FollowTask(703L, 88L, 22L, "lead", 303L, "部门外任务", "", LocalDateTime.now())
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(901L, 88L, 501L, "主管商机", 20L, 100000, "proposal", LocalDate.now(), null),
                new Opportunity(902L, 88L, 502L, "下级商机", 21L, 200000, "proposal", LocalDate.now(), null),
                new Opportunity(903L, 88L, 503L, "部门外商机", 22L, 300000, "proposal", LocalDate.now(), null)
        ));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                provider(planMapper), provider(subscriptionMapper), provider(tenantMemberMapper),
                missingProvider(), provider(leadMapper), provider(followTaskMapper), provider(opportunityMapper),
                missingProvider(), missingProvider(), null);
        service.setDataScopeDependencies(provider(new RbacPermissionService(missingProvider(), missingProvider(),
                        missingProvider(), missingProvider())),
                provider(tenantDepartmentMapper));

        Map<String, Object> summary = service.tenantBossDashboardSummary(88L, 20L, "department_manager");

        assertEquals(2, summary.get("todayNewLeadCount"));
        assertEquals(300000L, summary.get("monthExpectedAmountCent"));
        assertEquals(165000L, summary.get("monthForecastAmountCent"));
    }

    /**
     * 验证成员排行直接在老板看板查询服务聚合团队经营指标，并按普通成员负责人范围隔离数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildMemberRankingWithoutLegacyFacade() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        MemberSalesTargetMapper memberSalesTargetMapper = mock(MemberSalesTargetMapper.class);
        TenantCrmSettingMapper tenantCrmSettingMapper = mock(TenantCrmSettingMapper.class);
        ConsoleDisplayNameResolver displayNameResolver = mock(ConsoleDisplayNameResolver.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<FollowTaskMapper> followTaskMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OpportunityMapper> opportunityMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(followTaskMapperProvider.getIfAvailable()).thenReturn(followTaskMapper);
        when(opportunityMapperProvider.getIfAvailable()).thenReturn(opportunityMapper);
        when(memberSalesTargetMapperProvider.getIfAvailable()).thenReturn(memberSalesTargetMapper);
        when(tenantCrmSettingMapperProvider.getIfAvailable()).thenReturn(tenantCrmSettingMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(701L, 88L, 20L, "member"),
                new TenantMember(702L, 88L, 21L, "admin"),
                new TenantMember(703L, 99L, 20L, "member")
        ));
        when(displayNameResolver.actorName(20L)).thenReturn("销售A");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "本人线索", "官网", 20L),
                new Lead(302L, 88L, "他人线索", "展会", 21L),
                new Lead(303L, 99L, "其他租户线索", "官网", 20L)
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "本人客户", 20L, 301L, "陈总"),
                new Customer(502L, 88L, "他人客户", 21L, 302L, "王总"),
                new Customer(503L, 99L, "其他租户客户", 20L, 303L, "李总")
        ));
        FollowTask completed = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "已完成", "完成跟进", LocalDateTime.now().plusHours(1));
        completed.complete(LocalDateTime.now());
        FollowTask overdue = new FollowTask(802L, 88L, 20L, "customer", 501L,
                "逾期", "待跟进", LocalDate.now().minusDays(1).atTime(9, 0));
        FollowTask otherOwnerTask = new FollowTask(803L, 88L, 21L, "lead", 302L,
                "他人任务", "不可见", LocalDate.now().minusDays(1).atTime(9, 0));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                completed, overdue, otherOwnerTask
        ));
        Opportunity won = new Opportunity(901L, 88L, 501L, "本人赢单", 20L,
                100000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        Opportunity proposal = new Opportunity(902L, 88L, 501L, "本人推进中", 20L,
                50000, "proposal", LocalDate.now(), null);
        Opportunity otherOwnerOpportunity = new Opportunity(903L, 88L, 502L, "他人商机", 21L,
                300000, "won", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                won, proposal, otherOwnerOpportunity
        ));
        when(tenantCrmSettingMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantCrmSetting(401L, 88L, 30, 240000L, 10L));
        when(memberSalesTargetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(501L, 88L, 20L, YearMonth.now().toString(), 120000L, 10L),
                new MemberSalesTarget(502L, 88L, 21L, YearMonth.now().toString(), 300000L, 10L)
        ));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                planMapperProvider, subscriptionMapperProvider, tenantMemberMapperProvider, customerMapperProvider,
                leadMapperProvider, followTaskMapperProvider, opportunityMapperProvider,
                memberSalesTargetMapperProvider, tenantCrmSettingMapperProvider, displayNameResolver);

        List<Map<String, Object>> ranking = service.tenantBossDashboardMemberRanking(88L, 20L, "member");

        assertEquals(1, ranking.size());
        Map<String, Object> row = ranking.get(0);
        assertEquals(20L, row.get("ownerUserId"));
        assertEquals("销售A", row.get("ownerName"));
        assertEquals("member", row.get("roleCode"));
        assertEquals(1, row.get("leadCount"));
        assertEquals(1, row.get("sevenDayLeadCount"));
        assertEquals(1, row.get("followCount"));
        assertEquals(1, row.get("sevenDayFollowCount"));
        assertEquals(1, row.get("customerNewCount"));
        assertEquals(1, row.get("sevenDayCustomerCount"));
        assertEquals(150000L, row.get("opportunityAmountCent"));
        assertEquals(100000L, row.get("wonAmountCent"));
        assertEquals(120000L, row.get("monthlyGoalAmountCent"));
        assertEquals(true, row.get("personalTargetConfigured"));
        assertEquals(83, row.get("targetAttainmentRate"));
        assertEquals(20000L, row.get("targetGapAmountCent"));
        assertEquals("near", row.get("targetStatus"));
        assertEquals(1, row.get("overdueTaskCount"));
    }

    /**
     * 验证转化统计直接在老板看板查询服务聚合线索、客户和商机，不再委托旧控制台巨型门面。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildConversionStatsWithoutLegacyFacade() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OpportunityMapper> opportunityMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(opportunityMapperProvider.getIfAvailable()).thenReturn(opportunityMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Lead webConverted = new Lead(301L, 88L, "官网成交线索", "官网", 20L);
        webConverted.markConverted(501L);
        Lead webOpen = new Lead(302L, 88L, "官网未转化", "官网", 20L);
        Lead expoConverted = new Lead(303L, 88L, "展会成交线索", "展会", 21L);
        expoConverted.markConverted(502L);
        Lead foreignTenantLead = new Lead(304L, 99L, "其他租户线索", "官网", 20L);
        foreignTenantLead.markConverted(503L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                webConverted, webOpen, expoConverted, foreignTenantLead
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "官网客户", 20L, 301L, "陈总"),
                new Customer(502L, 88L, "展会客户", 21L, 303L, "王总"),
                new Customer(503L, 99L, "其他租户客户", 20L, 304L, "李总")
        ));
        Opportunity won = new Opportunity(901L, 88L, 501L, "官网赢单", 20L,
                100000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        Opportunity proposal = new Opportunity(902L, 88L, 502L, "展会报价", 21L,
                200000, "proposal", LocalDate.now().plusDays(5), null);
        Opportunity foreignTenantOpportunity = new Opportunity(903L, 99L, 503L, "其他租户商机", 20L,
                300000, "won", LocalDate.now(), null);
        foreignTenantOpportunity.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                won, proposal, foreignTenantOpportunity
        ));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                planMapperProvider, subscriptionMapperProvider, null, customerMapperProvider, leadMapperProvider,
                null, opportunityMapperProvider, null, null, null);

        Map<String, Object> stats = service.tenantBossDashboardConversionStats(88L, 10L, "owner");

        assertEquals(3, stats.get("leadCount"));
        assertEquals(2, stats.get("convertedLeadCount"));
        assertEquals(67, stats.get("leadToCustomerRate"));
        assertEquals(2, stats.get("customerCount"));
        assertEquals(2, stats.get("opportunityCustomerCount"));
        assertEquals(100, stats.get("customerToOpportunityRate"));
        assertEquals(2, stats.get("opportunityCount"));
        assertEquals(1, stats.get("wonOpportunityCount"));
        assertEquals(50, stats.get("winRate"));
        List<Map<String, Object>> stageStats = (List<Map<String, Object>>) stats.get("stageStats");
        assertTrue(stageStats.stream().anyMatch(row -> "won".equals(row.get("stage"))
                && Integer.valueOf(1).equals(row.get("count"))));
        assertTrue(stageStats.stream().anyMatch(row -> "proposal".equals(row.get("stage"))
                && Integer.valueOf(1).equals(row.get("count"))));
        List<Map<String, Object>> sourceStats = (List<Map<String, Object>>) stats.get("sourceStats");
        assertTrue(sourceStats.stream().anyMatch(row -> "官网".equals(row.get("source"))
                && Integer.valueOf(2).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("convertedLeadCount"))
                && Integer.valueOf(50).equals(row.get("conversionRate"))));
        assertTrue(sourceStats.stream().anyMatch(row -> "展会".equals(row.get("source"))
                && Integer.valueOf(1).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("convertedLeadCount"))
                && Integer.valueOf(100).equals(row.get("conversionRate"))));
    }

    /**
     * 验证团队报表转化漏斗使用租户销售流程配置展示自定义阶段名称。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildConversionStageStatsFromTenantSalesProcessConfiguration() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "官网线索", "官网", 20L)
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "官网客户", 20L, 301L, "陈总")
        ));
        Opportunity contract = new Opportunity(901L, 88L, 501L, "合同确认商机", 20L,
                1000000, "contract", LocalDate.now().plusDays(5), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(contract));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "discovery", "需求调研", "open", 20, 14, "", 10, "active"),
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 21, "expectedCloseDate", 20, "active"),
                new SalesStage(null, 88L, "default", "won", "赢单", "won", 100, 0, "", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                provider(planMapper), provider(subscriptionMapper), missingProvider(), provider(customerMapper),
                provider(leadMapper), missingProvider(), provider(opportunityMapper), missingProvider(),
                missingProvider(), null, provider(salesProcessService));

        Map<String, Object> stats = service.tenantBossDashboardConversionStats(88L, 10L, "owner");

        List<Map<String, Object>> stageStats = (List<Map<String, Object>>) stats.get("stageStats");
        assertEquals("discovery", stageStats.get(0).get("stage"));
        assertEquals("需求调研", stageStats.get(0).get("stageName"));
        assertEquals("contract", stageStats.get(1).get("stage"));
        assertEquals("合同确认", stageStats.get(1).get("stageName"));
        assertEquals(80, stageStats.get(1).get("winProbability"));
        assertEquals(1, stageStats.get(1).get("count"));
        assertEquals(1000000L, stageStats.get(1).get("amountCent"));
    }

    /**
     * 验证输单原因统计直接使用老板看板查询服务聚合商机，不再委托旧控制台巨型门面。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildLossReasonStatsWithoutLegacyFacade() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OpportunityMapper> opportunityMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(opportunityMapperProvider.getIfAvailable()).thenReturn(opportunityMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Opportunity priceLost = new Opportunity(901L, 88L, 501L, "价格输单", 20L,
                100000, "lost", LocalDate.now(), null);
        priceLost.changeStage("lost", "lost", "价格过高");
        Opportunity competitorLost = new Opportunity(902L, 88L, 502L, "竞品输单", 21L,
                200000, "lost", LocalDate.now(), null);
        competitorLost.changeStage("lost", "lost", "选择竞品");
        Opportunity openOpportunity = new Opportunity(903L, 88L, 503L, "推进中商机", 20L,
                300000, "proposal", LocalDate.now(), null);
        Opportunity foreignTenantLost = new Opportunity(904L, 99L, 504L, "其他租户输单", 20L,
                400000, "lost", LocalDate.now(), null);
        foreignTenantLost.changeStage("lost", "lost", "价格过高");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                priceLost, competitorLost, openOpportunity, foreignTenantLost
        ));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                planMapperProvider, subscriptionMapperProvider, null, null, null, null, opportunityMapperProvider,
                null, null, null);

        List<Map<String, Object>> stats = service.tenantBossDashboardLossReasonStats(88L, 10L, "owner");

        assertEquals(2, stats.size());
        assertEquals("价格过高", stats.get(0).get("reason"));
        assertEquals(1, stats.get(0).get("lostCount"));
        assertEquals(100000L, stats.get(0).get("amountCent"));
        assertEquals("选择竞品", stats.get(1).get("reason"));
        assertEquals(1, stats.get(1).get("lostCount"));
        assertEquals(200000L, stats.get(1).get("amountCent"));
    }

    /**
     * 验证输单统计同时返回竞争对手和复盘字段，支撑按成员、阶段、来源筛选后的复盘分析。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildLostReviewStatsWithCompetitorDistribution() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Opportunity competitorLost = new Opportunity(901L, 88L, 501L, "竞品输单", 20L,
                100000, "lost", LocalDate.now(), null);
        competitorLost.changeStage("lost", "lost", "选择竞品", "竞品A",
                "价格和交付周期落后", "下季度重新触达");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(competitorLost));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                provider(planMapper), provider(subscriptionMapper), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), provider(opportunityMapper), missingProvider(),
                missingProvider(), null);

        Map<String, Object> stats = service.tenantBossDashboardLostReviewStats(88L, 10L, "owner",
                null, null, null);

        List<Map<String, Object>> competitorStats = (List<Map<String, Object>>) stats.get("competitorStats");
        assertEquals("竞品A", competitorStats.get(0).get("competitor"));
        assertEquals(1, competitorStats.get(0).get("lostCount"));
        assertEquals(100000L, competitorStats.get(0).get("amountCent"));
        List<Map<String, Object>> reviews = (List<Map<String, Object>>) stats.get("reviews");
        assertEquals("价格和交付周期落后", reviews.get(0).get("lostReview"));
        assertEquals("下季度重新触达", reviews.get(0).get("lostNextStep"));
    }

    /**
     * 验证输单复盘统计能区分普通输单和无效关闭，避免老板看板把数据质量关闭混入竞争输单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCloseReviewStatsByCloseType() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Opportunity lost = new Opportunity(901L, 88L, 501L, "普通输单", 20L,
                100000, "lost", LocalDate.now(), null);
        lost.changeStage("lost", "lost", "选择竞品", "竞品A",
                "价格和交付周期落后", "下季度重新触达");
        ReflectionTestUtils.setField(lost, "closeType", "lost");
        ReflectionTestUtils.setField(lost, "closeReason", "选择竞品");
        ReflectionTestUtils.setField(lost, "closeCompetitor", "竞品A");
        ReflectionTestUtils.setField(lost, "closeReview", "价格和交付周期落后");
        ReflectionTestUtils.setField(lost, "closeNextStep", "下季度重新触达");
        Opportunity invalid = new Opportunity(902L, 88L, 502L, "无效关闭", 20L,
                200000, "lost", LocalDate.now(), null);
        invalid.changeStage("lost", "lost", "无效商机", "无明确竞品",
                "售前确认不匹配", "归档并保留唤醒");
        ReflectionTestUtils.setField(invalid, "closeType", "invalid");
        ReflectionTestUtils.setField(invalid, "closeReason", "客户需求与产品能力不匹配");
        ReflectionTestUtils.setField(invalid, "closeCompetitor", "无明确竞品");
        ReflectionTestUtils.setField(invalid, "closeReview", "售前确认不匹配");
        ReflectionTestUtils.setField(invalid, "closeNextStep", "归档并保留唤醒");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(lost, invalid));
        TenantBossDashboardQueryService service = new TenantBossDashboardQueryService(
                provider(planMapper), provider(subscriptionMapper), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), provider(opportunityMapper), missingProvider(),
                missingProvider(), null);

        Map<String, Object> stats = service.tenantBossDashboardLostReviewStats(88L, 10L, "owner",
                null, null, null);

        List<Map<String, Object>> closeTypeStats = (List<Map<String, Object>>) stats.get("closeTypeStats");
        assertTrue(closeTypeStats.stream().anyMatch(row -> "lost".equals(row.get("closeType"))
                && Integer.valueOf(1).equals(row.get("closeCount"))));
        assertTrue(closeTypeStats.stream().anyMatch(row -> "invalid".equals(row.get("closeType"))
                && Integer.valueOf(1).equals(row.get("closeCount"))));
        List<Map<String, Object>> reviews = (List<Map<String, Object>>) stats.get("reviews");
        assertTrue(reviews.stream().anyMatch(row -> "invalid".equals(row.get("closeType"))
                && "客户需求与产品能力不匹配".equals(row.get("closeReason"))
                && "归档并保留唤醒".equals(row.get("closeNextStep"))));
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

    private TenantMember member(Long id, Long tenantId, Long userId, String roleCode, Long departmentId) {
        TenantMember member = new TenantMember(id, tenantId, userId, roleCode);
        member.assignDepartment(departmentId);
        return member;
    }
}
