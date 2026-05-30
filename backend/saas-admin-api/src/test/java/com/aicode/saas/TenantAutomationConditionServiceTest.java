package com.aicode.saas;

import com.aicode.saas.service.TenantAutomationConditionService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动化条件服务测试，验证条件构建器只接受白名单字段并能匹配常见销售对象属性。
 */
class TenantAutomationConditionServiceTest {

    /**
     * 验证客户优先级、生命周期、来源、标签、负责人、金额、阶段和未跟进天数可被白名单条件匹配。
     */
    @Test
    void shouldMatchWhitelistedAutomationConditions() {
        TenantAutomationConditionService service = new TenantAutomationConditionService();
        Map<String, Object> facts = map("priority", "high", "lifecycle", "active", "source", "官网",
                "tags", java.util.Arrays.asList("重点", "续约"), "ownerUserId", 20L,
                "amountCent", 120000, "stage", "proposal", "unfollowedDays", 35);

        assertTrue(service.matches("{\"priority\":\"high\",\"lifecycle\":\"active\",\"source\":\"官网\","
                + "\"tags\":[\"重点\"],\"ownerUserId\":20,\"amountGte\":100000,\"stage\":\"proposal\","
                + "\"unfollowedDaysGte\":30}", facts));
        assertFalse(service.matches("{\"priority\":\"low\"}", facts));
    }

    /**
     * 验证未知字段和疑似 SQL 片段会被拒绝，避免条件构建器退化成任意查询入口。
     */
    @Test
    void shouldRejectUnknownFieldsAndSqlLikeConditions() {
        TenantAutomationConditionService service = new TenantAutomationConditionService();

        assertThrows(IllegalArgumentException.class, () -> service.matches("{\"tenantId\":88}", map()));
        assertThrows(IllegalArgumentException.class, () -> service.matches("{\"priority\":\"high; drop table x\"}", map()));
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
