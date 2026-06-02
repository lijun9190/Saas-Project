package com.aicode.saas;

import com.aicode.saas.service.TenantCustomerHealthService;
import com.aicode.saas.service.TenantCustomerSuccessMetricsService;
import com.aicode.saas.service.TenantCustomerSuccessWorkbenchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 客户成功经营指标测试，验证指标口径复用工作台和健康度读模型。
 */
class TenantCustomerSuccessMetricsServiceTest {

    /**
     * 验证续约风险金额、临期合同、高风险客户、健康分分布、工单、拜访覆盖率和跟进完成率统一输出。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregateCustomerSuccessMetrics() {
        TenantCustomerSuccessWorkbenchService workbenchService = mock(TenantCustomerSuccessWorkbenchService.class);
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        when(workbenchService.workbench(eq(88L), eq(10L), eq("tenant_admin"), any())).thenReturn(map(
                "summary", map("highRiskCustomerCount", 2, "expiringContractCount", 3,
                        "openTicketCount", 4, "overdueFollowTaskCount", 1),
                "highRiskCustomers", Arrays.asList(
                        map("customerId", 501L, "riskAmountCent", 120000L),
                        map("customerId", 502L, "riskAmountCent", 80000L)
                ),
                "recentVisits", Arrays.asList(map("customerId", 501L), map("customerId", 502L)),
                "overdueFollowTasks", Arrays.asList(map("taskId", 1L))
        ));
        when(healthService.customerHealthPage(eq(88L), eq(10L), eq("tenant_admin"), any(), eq(1L), eq(200L)))
                .thenReturn(map("records", Arrays.asList(
                        map("healthLevel", "healthy"),
                        map("healthLevel", "risk"),
                        map("healthLevel", "high_risk"),
                        map("healthLevel", "risk")
                )));
        TenantCustomerSuccessMetricsService service = new TenantCustomerSuccessMetricsService(
                provider(workbenchService), provider(healthService));

        Map<String, Object> metrics = service.metrics(88L, 10L, "tenant_admin", map("ownerUserId", 20L));

        assertEquals(200000L, metrics.get("renewalRiskAmountCent"));
        assertEquals(3, metrics.get("expiringContractCount"));
        assertEquals(2, metrics.get("highRiskCustomerCount"));
        assertEquals(4, metrics.get("unresolvedTicketCount"));
        assertEquals(50, metrics.get("visitCoverageRate"));
        assertEquals(75, metrics.get("followCompletionRate"));
        assertEquals(2, ((Map<?, ?>) metrics.get("healthLevelDistribution")).get("risk"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
