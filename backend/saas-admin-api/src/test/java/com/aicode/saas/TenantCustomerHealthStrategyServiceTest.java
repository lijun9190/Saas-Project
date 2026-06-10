package com.aicode.saas;

import com.aicode.saas.service.TenantCustomerHealthStrategyService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 客户健康策略服务测试，验证健康评分策略的业务化输出和风险分级。
 */
class TenantCustomerHealthStrategyServiceTest {

    /**
     * 验证默认策略包含评分规则、到期窗口、产品使用信号占位、负责人范围和启停状态。
     */
    @Test
    void shouldExposeBusinessHealthStrategyConfiguration() {
        TenantCustomerHealthStrategyService service = new TenantCustomerHealthStrategyService();

        Map<String, Object> strategy = service.strategy(88L, "tenant_admin");

        assertEquals(true, strategy.get("enabled"));
        assertEquals(30, strategy.get("contractExpireWindowDays"));
        assertEquals("owner_scope", strategy.get("ownerScopeMode"));
        assertTrue(((List<?>) strategy.get("scoreRules")).size() >= 4);
        assertTrue(((List<Map<String, Object>>) strategy.get("productUsageSignals")).stream()
                .anyMatch(signal -> "usage_activity_placeholder".equals(signal.get("code"))
                        && Boolean.FALSE.equals(signal.get("connected"))));
    }

    /**
     * 验证策略评估会按扣分结果返回健康分和风险等级。
     */
    @Test
    void shouldEvaluateRiskLevelFromStrategyRules() {
        TenantCustomerHealthStrategyService service = new TenantCustomerHealthStrategyService();

        Map<String, Object> result = service.evaluate(map("contractExpiring", true,
                "highPriorityOpenTicket", true, "longTimeNoFollow", true,
                "missingProductUsage", true));

        assertEquals(35, result.get("healthScore"));
        assertEquals("high_risk", result.get("riskLevel"));
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
