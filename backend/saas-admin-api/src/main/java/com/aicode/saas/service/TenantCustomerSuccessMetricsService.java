package com.aicode.saas.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 客户成功经营指标服务，复用工作台和健康度读模型统一续约经营口径。
 */
@Service
public class TenantCustomerSuccessMetricsService {
    private final ObjectProvider<TenantCustomerSuccessWorkbenchService> workbenchServiceProvider;
    private final ObjectProvider<TenantCustomerHealthService> healthServiceProvider;

    /**
     * 注入客户成功指标依赖，避免经营指标重新发明续约风险和健康度口径。
     */
    @Autowired
    public TenantCustomerSuccessMetricsService(ObjectProvider<TenantCustomerSuccessWorkbenchService> workbenchServiceProvider,
                                               ObjectProvider<TenantCustomerHealthService> healthServiceProvider) {
        this.workbenchServiceProvider = workbenchServiceProvider;
        this.healthServiceProvider = healthServiceProvider;
    }

    /**
     * 计算客户成功经营指标，筛选条件只传递给底层服务缩小当前用户可见范围。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> metrics(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> filters) {
        Map<String, Object> workbench = requireWorkbenchService().workbench(tenantId, currentUserId, roleCode, filters);
        Map<String, Object> healthPage = requireHealthService().customerHealthPage(tenantId, currentUserId,
                roleCode, filters, 1L, 200L);
        List<Map<String, Object>> highRiskCustomers = list(workbench.get("highRiskCustomers"));
        List<Map<String, Object>> recentVisits = list(workbench.get("recentVisits"));
        List<Map<String, Object>> overdueFollowTasks = list(workbench.get("overdueFollowTasks"));
        List<Map<String, Object>> healthRecords = list(healthPage.get("records"));
        Map<String, Object> summary = map(workbench.get("summary"));
        int customerCount = healthRecords.isEmpty() ? highRiskCustomers.size() : healthRecords.size();
        return row("renewalRiskAmountCent", renewalRiskAmount(highRiskCustomers),
                "expiringContractCount", intValue(summary.get("expiringContractCount")),
                "highRiskCustomerCount", intValue(summary.get("highRiskCustomerCount")),
                "healthLevelDistribution", healthLevelDistribution(healthRecords),
                "unresolvedTicketCount", intValue(summary.get("openTicketCount")),
                "visitCoverageRate", percentage(uniqueCustomerCount(recentVisits), customerCount),
                "followCompletionRate", percentage(Math.max(customerCount - overdueFollowTasks.size(), 0), customerCount),
                "metricDescriptions", row("renewalRiskAmountCent", "高风险续约客户风险金额合计",
                        "visitCoverageRate", "最近拜访覆盖客户数 / 当前健康度客户数",
                        "followCompletionRate", "未逾期客户数 / 当前健康度客户数"));
    }

    private long renewalRiskAmount(List<Map<String, Object>> risks) {
        long amount = 0L;
        for (Map<String, Object> risk : risks) {
            amount += longValue(risk.get("riskAmountCent"));
        }
        return amount;
    }

    private Map<String, Object> healthLevelDistribution(List<Map<String, Object>> rows) {
        Map<String, Object> distribution = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String level = String.valueOf(row.getOrDefault("healthLevel", "unknown"));
            distribution.put(level, intValue(distribution.get(level)) + 1);
        }
        return distribution;
    }

    private int uniqueCustomerCount(List<Map<String, Object>> rows) {
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> row : rows) {
            if (row.get("customerId") != null) {
                ids.add(String.valueOf(row.get("customerId")));
            }
        }
        return ids.size();
    }

    private int percentage(int numerator, int denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return (int) Math.round(numerator * 100.0D / denominator);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> list(Object value) {
        return value instanceof List<?> ? (List<Map<String, Object>>) value : java.util.Collections.<Map<String, Object>>emptyList();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : new LinkedHashMap<String, Object>();
    }

    private int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : value == null ? 0 : Integer.parseInt(String.valueOf(value));
    }

    private long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : value == null ? 0L : Long.parseLong(String.valueOf(value));
    }

    private TenantCustomerSuccessWorkbenchService requireWorkbenchService() {
        TenantCustomerSuccessWorkbenchService service = workbenchServiceProvider == null ? null : workbenchServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("客户成功工作台组件不可用");
        }
        return service;
    }

    private TenantCustomerHealthService requireHealthService() {
        TenantCustomerHealthService service = healthServiceProvider == null ? null : healthServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("客户健康度组件不可用");
        }
        return service;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
