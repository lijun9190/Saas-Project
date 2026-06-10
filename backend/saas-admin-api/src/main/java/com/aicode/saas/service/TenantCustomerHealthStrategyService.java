package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户健康策略服务，输出租户可理解的健康评分规则和产品使用信号占位。
 */
@Service
public class TenantCustomerHealthStrategyService {

    /**
     * 查询客户健康策略配置，第一版提供站内默认策略并明确外部产品使用信号未接入。
     */
    public Map<String, Object> strategy(Long tenantId, String roleCode) {
        return row("tenantId", tenantId,
                "enabled", true,
                "contractExpireWindowDays", 30,
                "ownerScopeMode", "owner_scope",
                "riskLevels", Arrays.asList(
                        row("level", "healthy", "minScore", 85),
                        row("level", "watch", "minScore", 70),
                        row("level", "risk", "minScore", 60),
                        row("level", "high_risk", "minScore", 0)),
                "scoreRules", scoreRules(),
                "productUsageSignals", Arrays.asList(row("code", "usage_activity_placeholder",
                        "label", "产品使用活跃度占位", "connected", false,
                        "description", "仅保留策略入口，未接外部产品埋点或 BI")));
    }

    /**
     * 按策略事实计算健康分，供服务测试和后续配置化替换时保持同一风险分级。
     */
    public Map<String, Object> evaluate(Map<String, Object> facts) {
        int penalty = 0;
        for (Map<String, Object> rule : scoreRules()) {
            if (Boolean.TRUE.equals(facts.get(rule.get("factKey")))) {
                penalty += intValue(rule.get("penalty"));
            }
        }
        int score = Math.max(0, 100 - penalty);
        return row("healthScore", score, "riskLevel", riskLevel(score));
    }

    private List<Map<String, Object>> scoreRules() {
        return Arrays.asList(
                row("code", "contract_expiring", "factKey", "contractExpiring", "penalty", 20),
                row("code", "high_priority_open_ticket", "factKey", "highPriorityOpenTicket", "penalty", 20),
                row("code", "long_time_no_follow", "factKey", "longTimeNoFollow", "penalty", 15),
                row("code", "missing_product_usage", "factKey", "missingProductUsage", "penalty", 10));
    }

    private String riskLevel(int score) {
        if (score >= 85) {
            return "healthy";
        }
        if (score >= 70) {
            return "watch";
        }
        if (score >= 60) {
            return "risk";
        }
        return "high_risk";
    }

    private int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
