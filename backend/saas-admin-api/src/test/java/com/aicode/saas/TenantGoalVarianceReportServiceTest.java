package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.service.TenantGoalVarianceReportService;
import com.aicode.saas.service.TenantOpportunityForecastCalculationService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 目标偏差分析服务测试，验证目标、实际、预测和缺口汇总。
 */
class TenantGoalVarianceReportServiceTest {

    /**
     * 验证成员维度目标偏差会按租户隔离并输出偏差原因摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCompareTargetActualForecastAndGap() {
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(targetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(1L, 88L, 10L, "2026-06", 100000L, 1L),
                new MemberSalesTarget(2L, 99L, 10L, "2026-06", 999999L, 1L)
        ));
        Opportunity won = new Opportunity(101L, 88L, 501L, "已赢单", 10L, 60000, "won", null, null);
        won.changeStage("won", "won");
        Opportunity open = new Opportunity(102L, 88L, 501L, "推进中", 10L, 20000,
                "proposal", LocalDate.of(2026, 6, 20), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won, open));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "方案报价", "open", 80, 10, "", 10, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantGoalVarianceReportService service = new TenantGoalVarianceReportService(provider(targetMapper), provider(opportunityMapper));
        service.setForecastCalculationServiceProvider(provider(new TenantOpportunityForecastCalculationService(
                provider(salesProcessService))));

        Map<String, Object> report = service.variance(88L, map("dimension", "member", "periodKey", "2026-06"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) report.get("rows");

        assertEquals(1, rows.size());
        assertEquals(100000L, rows.get(0).get("targetAmountCent"));
        assertEquals(60000L, rows.get(0).get("actualAmountCent"));
        assertEquals(76000L, rows.get(0).get("forecastAmountCent"));
        assertEquals(-40000L, rows.get(0).get("gapAmountCent"));
        assertEquals("预测不足，需补充高质量商机", rows.get(0).get("reasonSummary"));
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
}
