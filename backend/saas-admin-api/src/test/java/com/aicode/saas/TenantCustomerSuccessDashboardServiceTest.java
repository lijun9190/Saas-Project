package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantCustomerSuccessDashboardService;
import com.aicode.saas.service.TenantTicketSlaService;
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
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户成功看板服务测试，验证续约、工单、满意度和待回访客户聚合。
 */
class TenantCustomerSuccessDashboardServiceTest {

    /**
     * 验证客户成功看板按当前租户和筛选条件输出高风险客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildDashboardWithCustomerSuccessRisks() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        TenantTicketSlaService ticketSlaService = mock(TenantTicketSlaService.class);
        Customer riskCustomer = new Customer(501L, 88L, "续约风险客户", 20L, null, "陈总");
        riskCustomer.updateProfile("SaaS", "华东", "100-500", "direct",
                "active", "manual", LocalDateTime.now().minusMonths(2), "risk");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                riskCustomer,
                new Customer(502L, 99L, "外部客户", 30L, null, "王总")
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contract(701L, 88L, 501L, 601L, null, "HT-1", "续约合同", 50000L,
                        LocalDate.now().minusMonths(10), LocalDate.now().minusMonths(10),
                        LocalDate.now().plusDays(20), "active", 10L)
        ));
        when(visitMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerSuccessVisit(1L, 88L, 501L, "customer", 501L, 2,
                        "反馈响应慢", "安排主管回访", 10L, LocalDateTime.now().minusDays(3))
        ));
        when(ticketSlaService.ticketRiskRows(88L, 10L, "tenant_admin")).thenReturn(Arrays.asList(
                row("ticketId", 901L, "customerId", 501L, "riskType", "overdue")
        ));
        TenantCustomerSuccessDashboardService service = new TenantCustomerSuccessDashboardService(
                provider(customerMapper), provider(contractMapper), provider(visitMapper), provider(ticketSlaService));

        Map<String, Object> dashboard = service.dashboard(88L, 10L, "tenant_admin", map(
                "ownerUserId", 20L, "lifecycleStage", "active", "healthStatus", "risk"));

        assertEquals(1, ((List<?>) dashboard.get("renewalRiskCustomers")).size());
        assertEquals(1, ((List<?>) dashboard.get("overdueTickets")).size());
        assertEquals(1, ((List<?>) dashboard.get("lowSatisfactionCustomers")).size());
        assertEquals(1, ((List<?>) dashboard.get("expiringContracts")).size());
    }

    /**
     * 验证普通成员筛选只返回本人负责客户，不能通过筛选扩大数据范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLimitMemberDashboardToCurrentOwner() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        Customer ownCustomer = new Customer(501L, 88L, "本人客户", 10L, null, "陈总");
        Customer otherCustomer = new Customer(502L, 88L, "他人客户", 20L, null, "王总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownCustomer, otherCustomer));
        TenantCustomerSuccessDashboardService service = new TenantCustomerSuccessDashboardService(
                provider(customerMapper), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> dashboard = service.dashboard(88L, 10L, "member", map("ownerUserId", 20L));

        List<?> pendingVisitCustomers = (List<?>) dashboard.get("pendingVisitCustomers");
        assertEquals(1, pendingVisitCustomers.size());
        assertEquals(501L, ((Map<?, ?>) pendingVisitCustomers.get(0)).get("customerId"));
    }

    /**
     * 验证客户成功看板识别待回访客户时，会用客户编号和负责人事实触发客户沉睡自动化。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldTriggerCustomerStaleAutomationForPendingVisitCustomers() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        Customer staleCustomer = new Customer(501L, 88L, "待回访客户", 10L, null, "陈总");
        staleCustomer.updateProfile(null, null, null, null, "active", "manual",
                LocalDateTime.now().minusMonths(2), "risk");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        when(visitMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerSuccessVisit(1L, 88L, 501L, "customer", 501L, 4,
                        "稳定", "继续跟进", 10L, LocalDateTime.now().minusDays(40))
        ));
        TenantCustomerSuccessDashboardService service = new TenantCustomerSuccessDashboardService(
                provider(customerMapper), missingProvider(), provider(visitMapper), missingProvider());
        service.setAutomationExecutionService(automationExecutionService);

        service.dashboard(88L, 10L, "tenant_admin", map());

        verify(automationExecutionService).executeObjectTriggeredRules(eq(88L), eq(10L),
                eq("customer_stale"), eq("customer"), eq(501L), anyMap());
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

    private Map<String, Object> row(Object... values) {
        return map(values);
    }
}
