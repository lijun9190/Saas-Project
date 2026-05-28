package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantSalesWorkbenchQueryService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户销售工作台查询服务测试，验证销售驾驶舱读模型从旧控制台巨型门面迁出。
 */
class TenantSalesWorkbenchQueryServiceTest {

    /**
     * 验证销售工作台查询服务完成迁移后，生产依赖中不再保留旧控制台巨型门面。
     */
    @Test
    void shouldNotDependOnLegacyFacadeAfterSalesWorkbenchMigrated() {
        assertFalse(Arrays.stream(TenantSalesWorkbenchQueryService.class.getDeclaredFields())
                .anyMatch(field -> "com.aicode.saas.service.SaasConsoleQueryService".equals(field.getType().getName())));
        assertFalse(Arrays.stream(TenantSalesWorkbenchQueryService.class.getConstructors())
                .flatMap(constructor -> Arrays.stream(constructor.getParameterTypes()))
                .anyMatch(parameterType -> "com.aicode.saas.service.SaasConsoleQueryService"
                        .equals(parameterType.getName())));
    }

    /**
     * 验证销售工作台直接在查询服务内聚合套餐、商机、待办、趋势和目标数据，不再委托旧控制台巨型门面。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSalesWorkbenchWithoutLegacyFacade() {
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        MemberSalesTargetMapper memberSalesTargetMapper = mock(MemberSalesTargetMapper.class);
        TenantCrmSettingMapper tenantCrmSettingMapper = mock(TenantCrmSettingMapper.class);
        ConsoleDisplayNameResolver displayNameResolver = mock(ConsoleDisplayNameResolver.class);
        ObjectProvider<PlanMapper> planMapperProvider = provider(planMapper);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = provider(subscriptionMapper);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = provider(tenantMemberMapper);
        ObjectProvider<CustomerMapper> customerMapperProvider = provider(customerMapper);
        ObjectProvider<LeadMapper> leadMapperProvider = provider(leadMapper);
        ObjectProvider<FollowTaskMapper> followTaskMapperProvider = provider(followTaskMapper);
        ObjectProvider<OpportunityMapper> opportunityMapperProvider = provider(opportunityMapper);
        ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider = provider(memberSalesTargetMapper);
        ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider = provider(tenantCrmSettingMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(tenantCrmSettingMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantCrmSetting(701L, 88L, 30, 1000000L, 12,
                        5, 65, 20, 35, 10L));
        Opportunity proposal = new Opportunity(901L, 88L, 501L, "年度采购", 10L,
                1200000, "proposal", LocalDate.now(), LocalDateTime.now().plusHours(2));
        Opportunity overdue = new Opportunity(902L, 88L, 502L, "逾期预计", 10L,
                300000, "qualified", LocalDate.now().minusDays(1), LocalDateTime.now().minusDays(1));
        Opportunity won = new Opportunity(903L, 88L, 503L, "续费扩容", 10L,
                800000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        Opportunity otherOwner = new Opportunity(904L, 88L, 504L, "他人商机", 11L,
                500000, "proposal", LocalDate.now(), null);
        Opportunity foreignTenant = new Opportunity(905L, 99L, 505L, "其他租户商机", 10L,
                700000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                proposal, overdue, won, otherOwner, foreignTenant
        ));
        Lead mineLead = new Lead(301L, 88L, "本人线索", "官网", 10L);
        Lead otherLead = new Lead(302L, 88L, "他人线索", "官网", 11L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mineLead, otherLead));
        Customer vipCustomer = new Customer(401L, 88L, "重点客户", 10L, 301L, "陈总");
        vipCustomer.updatePriority("vip");
        Customer highCustomer = new Customer(402L, 88L, "高优客户", 10L, null, "李总");
        highCustomer.updatePriority("high");
        Customer otherCustomer = new Customer(403L, 88L, "他人客户", 11L, null, "王总");
        otherCustomer.updatePriority("vip");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                vipCustomer, highCustomer, otherCustomer
        ));
        FollowTask todayTask = new FollowTask(801L, 88L, 10L, "opportunity", 901L,
                "今日推进", "处理重点客户报价", LocalDateTime.now().plusHours(1));
        FollowTask completedTask = new FollowTask(802L, 88L, 10L, "customer", 401L,
                "已完成跟进", "完成客户回访", LocalDateTime.now().minusHours(2));
        completedTask.complete(LocalDateTime.now());
        FollowTask otherTask = new FollowTask(803L, 88L, 11L, "customer", 403L,
                "他人待办", "不可见", LocalDateTime.now().plusHours(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                todayTask, completedTask, otherTask
        ));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "member"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(memberSalesTargetMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new MemberSalesTarget(501L, 88L, 10L, YearMonth.now().toString(), 900000L, 10L)
        ));
        when(displayNameResolver.actorName(10L)).thenReturn("销售A");
        TenantSalesWorkbenchQueryService service = new TenantSalesWorkbenchQueryService(
                planMapperProvider, subscriptionMapperProvider, tenantMemberMapperProvider, customerMapperProvider,
                leadMapperProvider, followTaskMapperProvider, opportunityMapperProvider,
                memberSalesTargetMapperProvider, tenantCrmSettingMapperProvider, displayNameResolver);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");

        assertEquals("professional", result.get("planCode"));
        assertEquals("专业版", result.get("planName"));
        assertEquals(true, result.get("professionalAnalytics"));
        assertEquals(2, result.get("openCount"));
        assertEquals(1500000L, result.get("openAmountCent"));
        assertEquals(800000L, result.get("wonAmountCent"));
        assertEquals(1, result.get("overdueCount"));
        List<Map<String, Object>> stageStats = (List<Map<String, Object>>) result.get("stageStats");
        assertTrue(stageStats.stream().anyMatch(row -> "proposal".equals(row.get("stage"))
                && Integer.valueOf(1).equals(row.get("count"))
                && Long.valueOf(1200000L).equals(row.get("amountCent"))));
        List<Map<String, Object>> todayFollows = (List<Map<String, Object>>) result.get("todayFollows");
        assertEquals(1, todayFollows.size());
        assertEquals(801L, todayFollows.get(0).get("id"));
        Map<String, Object> expectedRevenue = (Map<String, Object>) result.get("expectedRevenue");
        assertEquals(1500000L, expectedRevenue.get("monthExpectedAmountCent"));
        assertEquals(300000L, expectedRevenue.get("overdueExpectedAmountCent"));
        assertEquals(660000L, expectedRevenue.get("weightedExpectedAmountCent"));
        Map<String, Object> salesGoal = (Map<String, Object>) result.get("salesGoal");
        assertEquals(1000000L, salesGoal.get("monthlyGoalAmountCent"));
        assertEquals(800000L, salesGoal.get("monthWonAmountCent"));
        assertEquals(80, salesGoal.get("attainmentRate"));
        assertEquals("near", salesGoal.get("goalStatus"));
        List<Map<String, Object>> ownerStats = (List<Map<String, Object>>) result.get("ownerStats");
        assertEquals("销售A", ownerStats.get(0).get("ownerName"));
        Map<String, Object> priorityCustomerSummary = (Map<String, Object>) result.get("priorityCustomerSummary");
        assertEquals(1, priorityCustomerSummary.get("vipCount"));
        assertEquals(1, priorityCustomerSummary.get("highCount"));
    }

    /**
     * 创建可返回固定 Mapper 的 ObjectProvider，测试只覆盖 getIfAvailable 读取路径。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
