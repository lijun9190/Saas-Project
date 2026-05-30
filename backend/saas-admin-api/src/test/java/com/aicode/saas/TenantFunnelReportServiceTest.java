package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantFunnelReportService;
import com.aicode.saas.service.TenantReportFilterService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 销售漏斗钻取服务测试，验证阶段明细和导出内容按统一筛选模型收敛。
 */
class TenantFunnelReportServiceTest {

    /**
     * 验证点击漏斗阶段后返回该阶段商机明细、阶段汇总和 CSV 导出内容。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDrillDownStageOpportunitiesAndExportRows() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Opportunity proposal = new Opportunity(901L, 88L, 501L, "方案商机", 20L,
                100000, "proposal", LocalDate.now(), null);
        Opportunity qualified = new Opportunity(902L, 88L, 502L, "需求商机", 20L,
                200000, "qualified", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(proposal, qualified));
        TenantFunnelReportService service = new TenantFunnelReportService(provider(opportunityMapper),
                new TenantReportFilterService());

        Map<String, Object> result = service.stageDrillDown(88L, 20L, "member", "proposal", map());

        assertEquals("proposal", result.get("stage"));
        assertEquals(1, result.get("count"));
        assertEquals(100000L, result.get("amountCent"));
        assertTrue(String.valueOf(result.get("opportunities")).contains("方案商机"));
        assertTrue(String.valueOf(result.get("exportCsv")).contains("方案商机"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
