package com.aicode.saas;

import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantBossDashboardScopeService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 老板看板数据范围支撑服务测试，验证查询入口可复用统一负责人范围和越界防御。
 */
class TenantBossDashboardScopeServiceTest {

    /**
     * 验证线索查询条件始终绑定租户和负责人集合，避免 Dashboard 查询入口重复拼装范围。
     */
    @Test
    void shouldBuildTenantLeadQueryWithOwnerScope() {
        TenantBossDashboardScopeService service = new TenantBossDashboardScopeService(null, null, null);

        QueryWrapper<Lead> query = service.leadQuery(88L, Arrays.asList(20L, 21L));

        String sql = query.getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        assertFalse(sql.contains("1 = 0"));
    }

    /**
     * 验证商机二次过滤同时校验租户和负责人范围，防御异常 Mapper 返回越权数据。
     */
    @Test
    void shouldFilterOpportunitiesByTenantAndOwnerScope() {
        TenantBossDashboardScopeService service = new TenantBossDashboardScopeService(null, null, null);
        Opportunity current = new Opportunity(901L, 88L, 501L, "当前商机", 20L,
                1000, "proposal", java.time.LocalDate.now(), null);
        Opportunity otherOwner = new Opportunity(902L, 88L, 502L, "他人商机", 21L,
                1000, "proposal", java.time.LocalDate.now(), null);
        Opportunity otherTenant = new Opportunity(903L, 99L, 501L, "其他租户商机", 20L,
                1000, "proposal", java.time.LocalDate.now(), null);

        List<Opportunity> rows = service.filterOpportunities(Arrays.asList(current, otherOwner, otherTenant),
                88L, Arrays.asList(20L));

        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).getId());
    }
}
