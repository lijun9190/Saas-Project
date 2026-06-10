package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.TenantContractRenewalService;
import com.aicode.saas.service.TenantCustomerSuccessWorkbenchService;
import com.aicode.saas.service.TenantRenewalOpportunityService;
import com.aicode.saas.service.TenantRenewalRiskService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 客户成功工作台服务测试，验证续约风险、待办、工单和拜访聚合。
 */
class TenantCustomerSuccessWorkbenchServiceTest {

    /**
     * 验证客户成功工作台输出可直接用于卡片和列表的数据结构。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregateCustomerSuccessWorkbenchRows() {
        TenantRenewalRiskService renewalRiskService = mock(TenantRenewalRiskService.class);
        TenantContractRenewalService contractRenewalService = mock(TenantContractRenewalService.class);
        TenantRenewalOpportunityService renewalOpportunityService = mock(TenantRenewalOpportunityService.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        when(renewalRiskService.renewalRisks(eq(88L), eq(10L), eq("tenant_admin"), any())).thenReturn(Arrays.asList(
                row("customerId", 501L, "customerName", "高风险客户", "ownerUserId", 20L,
                        "riskLevel", "high", "riskAmountCent", 300000L)
        ));
        when(contractRenewalService.expiringContracts(88L, 10L, "tenant_admin")).thenReturn(Arrays.asList(
                row("id", 701L, "customerId", 501L, "contractName", "年度合同",
                        "expireDate", LocalDate.now().plusDays(10))
        ));
        when(renewalOpportunityService.renewalOpportunitySuggestions(eq(88L), eq(10L), eq("tenant_admin"), any()))
                .thenReturn(Arrays.asList(row("sourceContractId", 701L, "sourceCustomerId", 501L)));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new FollowTask(801L, 88L, 20L, "customer", 501L,
                        "续约跟进", "推进续约", LocalDateTime.now().minusDays(1))
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(901L, 88L, 501L, null, "严重问题", "bug", "high",
                        "open", 20L, LocalDateTime.now().minusHours(2), "manual", 10L)
        ));
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new VisitPlan(1001L, 88L, 501L, null, 20L, LocalDateTime.now().minusDays(2),
                        "续约拜访", "completed", 10L)
        ));
        TenantCustomerSuccessWorkbenchService service = new TenantCustomerSuccessWorkbenchService(
                provider(renewalRiskService), provider(contractRenewalService), provider(renewalOpportunityService),
                provider(followTaskMapper), provider(ticketMapper), provider(visitPlanMapper));

        Map<String, Object> workbench = service.workbench(88L, 10L, "tenant_admin", map("ownerUserId", 20L));

        assertEquals(1, ((List<?>) workbench.get("highRiskCustomers")).size());
        assertEquals(1, ((List<?>) workbench.get("expiringContracts")).size());
        assertEquals(1, ((List<?>) workbench.get("renewalOpportunitySuggestions")).size());
        assertEquals(1, ((List<?>) workbench.get("overdueFollowTasks")).size());
        assertEquals(1, ((List<?>) workbench.get("openTickets")).size());
        assertEquals(1, ((List<?>) workbench.get("recentVisits")).size());
        assertEquals(1, ((Map<?, ?>) workbench.get("summary")).get("highRiskCustomerCount"));
    }

    /**
     * 验证普通成员工作台会按当前用户负责人范围过滤本地任务、工单和拜访。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLimitMemberWorkbenchToCurrentOwner() {
        TenantRenewalRiskService renewalRiskService = mock(TenantRenewalRiskService.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        when(renewalRiskService.renewalRisks(eq(88L), eq(10L), eq("member"), any())).thenReturn(Arrays.asList(
                row("customerId", 501L, "ownerUserId", 10L, "riskLevel", "high"),
                row("customerId", 502L, "ownerUserId", 20L, "riskLevel", "high")
        ));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new FollowTask(801L, 88L, 10L, "customer", 501L, "本人任务", "",
                        LocalDateTime.now().minusDays(1)),
                new FollowTask(802L, 88L, 20L, "customer", 502L, "他人任务", "",
                        LocalDateTime.now().minusDays(1))
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(901L, 88L, 501L, null, "本人工单", "bug", "high", "open",
                        10L, null, "manual", 10L),
                new Ticket(902L, 88L, 502L, null, "他人工单", "bug", "high", "open",
                        20L, null, "manual", 20L)
        ));
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new VisitPlan(1001L, 88L, 501L, null, 10L, LocalDateTime.now().minusDays(2),
                        "本人拜访", "completed", 10L),
                new VisitPlan(1002L, 88L, 502L, null, 20L, LocalDateTime.now().minusDays(2),
                        "他人拜访", "completed", 20L)
        ));
        TenantCustomerSuccessWorkbenchService service = new TenantCustomerSuccessWorkbenchService(
                provider(renewalRiskService), missingProvider(), missingProvider(),
                provider(followTaskMapper), provider(ticketMapper), provider(visitPlanMapper));

        Map<String, Object> workbench = service.workbench(88L, 10L, "member", map("ownerUserId", 20L));

        assertEquals(1, ((List<?>) workbench.get("highRiskCustomers")).size());
        assertEquals(1, ((List<?>) workbench.get("overdueFollowTasks")).size());
        assertEquals(1, ((List<?>) workbench.get("openTickets")).size());
        assertEquals(1, ((List<?>) workbench.get("recentVisits")).size());
    }

    /**
     * 验证客户成功工作台按客成阶段、工单状态和队列继续收敛运营列表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterWorkbenchBySuccessStageTicketStatusAndQueue() {
        TenantRenewalRiskService renewalRiskService = mock(TenantRenewalRiskService.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        when(renewalRiskService.renewalRisks(eq(88L), eq(10L), eq("tenant_admin"), any())).thenReturn(Arrays.asList(
                row("customerId", 501L, "ownerUserId", 20L, "riskLevel", "high", "lifecycleStage", "renewal_review"),
                row("customerId", 502L, "ownerUserId", 20L, "riskLevel", "high", "lifecycleStage", "active")
        ));
        Ticket vip = new Ticket(901L, 88L, 501L, null, "VIP 工单", "bug", "high", "processing",
                20L, null, "manual", 10L);
        vip.configureOperations("vip_support", null, LocalDateTime.now().plusHours(2));
        Ticket normal = new Ticket(902L, 88L, 502L, null, "默认工单", "bug", "high", "open",
                20L, null, "manual", 10L);
        normal.configureOperations("default", null, LocalDateTime.now().plusHours(2));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(vip, normal));
        TenantCustomerSuccessWorkbenchService service = new TenantCustomerSuccessWorkbenchService(
                provider(renewalRiskService), missingProvider(), missingProvider(),
                missingProvider(), provider(ticketMapper), missingProvider());

        Map<String, Object> workbench = service.workbench(88L, 10L, "tenant_admin",
                map("successStage", "renewal_review", "ticketStatus", "processing", "queueCode", "vip_support"));

        List<Map<String, Object>> risks = (List<Map<String, Object>>) workbench.get("highRiskCustomers");
        List<Map<String, Object>> tickets = (List<Map<String, Object>>) workbench.get("openTickets");
        assertEquals(1, risks.size());
        assertEquals(501L, risks.get(0).get("customerId"));
        assertEquals(1, tickets.size());
        assertEquals("vip_support", tickets.get(0).get("queueCode"));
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

    private Map<String, Object> row(Object... values) {
        return map(values);
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
