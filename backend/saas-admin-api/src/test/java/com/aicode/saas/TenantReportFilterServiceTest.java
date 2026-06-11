package com.aicode.saas;

import com.aicode.saas.service.TenantReportFilterService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 报表统一筛选模型测试，验证时间、负责人、部门、来源、阶段和客户类型统一规范化。
 */
class TenantReportFilterServiceTest {

    /**
     * 验证普通成员不能通过筛选参数扩大负责人范围，空筛选会生成稳定默认时间范围。
     */
    @Test
    void shouldNormalizeReportFiltersAndClampMemberOwnerScope() {
        TenantReportFilterService service = new TenantReportFilterService();

        Map<String, Object> filter = service.normalizeFilters(88L, 20L, "member", map(
                "rangeType", "custom",
                "startDate", "2026-05-01",
                "endDate", "2026-05-31",
                "ownerUserId", 99L,
                "departmentId", 3L,
                "source", " 官网 ",
                "stage", "proposal",
                "customerType", "enterprise"
        ));

        assertEquals(88L, filter.get("tenantId"));
        assertEquals("custom", filter.get("rangeType"));
        assertEquals("2026-05-01", filter.get("startDate"));
        assertEquals("2026-05-31", filter.get("endDate"));
        assertEquals(20L, filter.get("ownerUserId"));
        assertEquals(3L, filter.get("departmentId"));
        assertEquals("官网", filter.get("source"));
        assertEquals("proposal", filter.get("stage"));
        assertEquals("enterprise", filter.get("customerType"));
        assertFalse(Boolean.TRUE.equals(filter.get("allOwners")));
    }

    /**
     * 验证管理员可以保留全员范围，便于报表中心统一筛选团队数据。
     */
    @Test
    void shouldAllowAdminAllOwnerScope() {
        TenantReportFilterService service = new TenantReportFilterService();

        Map<String, Object> filter = service.normalizeFilters(88L, 10L, "admin", map());

        assertTrue(Boolean.TRUE.equals(filter.get("allOwners")));
    }

    /**
     * 验证历史租户管理员角色按管理范围处理，避免报表钻取被错误收敛到本人。
     */
    @Test
    void shouldTreatTenantAdminAsManagerRole() {
        TenantReportFilterService service = new TenantReportFilterService();

        Map<String, Object> filter = service.normalizeFilters(88L, 10L, "tenant_admin", map());

        assertTrue(Boolean.TRUE.equals(filter.get("allOwners")));
        assertEquals(null, filter.get("ownerUserId"));
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
