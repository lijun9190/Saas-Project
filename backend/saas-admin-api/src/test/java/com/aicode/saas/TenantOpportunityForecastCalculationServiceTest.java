package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.service.TenantOpportunityForecastCalculationService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 商机预测口径服务测试，验证阶段赢率、预测金额、周期归属和可见范围由同一后端服务计算。
 */
class TenantOpportunityForecastCalculationServiceTest {

    /**
     * 验证开放商机摘要使用服务端销售阶段赢率，并同时输出周期和逾期归属。
     */
    @Test
    void shouldSummarizeOpenOpportunityByServerStageProbability() {
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 10, "", 10, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityForecastCalculationService service = new TenantOpportunityForecastCalculationService(
                provider(salesProcessService));
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "合同商机", 20L,
                1000000, "contract", LocalDate.now(), null);

        TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary =
                service.summarizeOpportunity(88L, opportunity, Arrays.asList(20L),
                        monthStart, monthStart.plusMonths(1).minusDays(1));

        assertTrue(summary.isVisible());
        assertTrue(summary.isOpen());
        assertTrue(summary.isInPeriod());
        assertFalse(summary.isOverdue());
        assertEquals(1000000L, summary.getOpenAmountCent());
        assertEquals(80, summary.getWinProbability());
        assertEquals(800000L, summary.getForecastAmountCent());
    }

    /**
     * 验证负责人范围不匹配时预测摘要不会输出任何金额，防止跨成员预测被聚合。
     */
    @Test
    void shouldSuppressAmountsOutsideVisibleOwnerScope() {
        TenantOpportunityForecastCalculationService service = new TenantOpportunityForecastCalculationService(
                missingProvider());
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        Opportunity opportunity = new Opportunity(902L, 88L, 501L, "他人商机", 21L,
                1000000, "proposal", monthStart.plusDays(2), null);

        TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary =
                service.summarizeOpportunity(88L, opportunity, Arrays.asList(20L),
                        monthStart, monthStart.plusMonths(1).minusDays(1));

        assertFalse(summary.isVisible());
        assertFalse(summary.isOpen());
        assertFalse(summary.isInPeriod());
        assertEquals(0L, summary.getOpenAmountCent());
        assertEquals(0, summary.getWinProbability());
        assertEquals(0L, summary.getForecastAmountCent());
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
}
