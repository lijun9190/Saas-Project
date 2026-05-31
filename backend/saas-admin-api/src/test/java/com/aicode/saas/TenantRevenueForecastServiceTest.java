package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.service.TenantRevenueForecastService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户收入预测服务测试，验证开放商机预测和赢单金额分开统计。
 */
class TenantRevenueForecastServiceTest {

    /**
     * 验证本月预测收入按开放商机金额乘阶段赢率汇总，赢单金额单独展示且不重复计入预测。
     */
    @Test
    void shouldForecastOpenOpportunityRevenueByStageProbability() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity proposal = new Opportunity(901L, 88L, 501L, "方案商机", 20L,
                1000000, "proposal", LocalDate.now(), null);
        Opportunity contract = new Opportunity(902L, 88L, 502L, "合同商机", 20L,
                2000000, "contract", LocalDate.now(), null);
        Opportunity won = new Opportunity(903L, 88L, 503L, "已赢单", 20L,
                3000000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        Opportunity nextQuarter = new Opportunity(904L, 88L, 504L, "下季商机", 20L,
                4000000, "contract", LocalDate.now().plusMonths(2), null);
        Opportunity otherOwner = new Opportunity(905L, 88L, 505L, "他人商机", 21L,
                5000000, "contract", LocalDate.now().plusDays(1), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                proposal, contract, won, nextQuarter, otherOwner
        ));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "方案报价", "open", 50, 10, "", 10, "active"),
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 10, "", 20, "active"),
                new SalesStage(null, 88L, "default", "won", "赢单", "won", 100, 0, "", 30, "active")
        ));
        TenantSalesProcessService processService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantRevenueForecastService service = new TenantRevenueForecastService(provider(opportunityMapper),
                provider(processService));

        Map<String, Object> result = service.tenantRevenueForecast(88L, 20L, "member",
                "month", null, null);

        assertEquals(3000000L, result.get("openAmountCent"));
        assertEquals(2100000L, result.get("forecastAmountCent"));
        assertEquals(3000000L, result.get("wonAmountCent"));
        assertEquals(2, result.get("openOpportunityCount"));
        assertEquals(1, result.get("wonOpportunityCount"));
    }

    /**
     * 验证预测金额只使用服务端销售阶段赢率，忽略前端或历史数据可能伪造的预测字段。
     */
    @Test
    void shouldUseServerSalesStageProbabilityAsSingleForecastSource() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity negotiation = new Opportunity(906L, 88L, 506L, "谈判商机", 20L,
                1000000, "negotiation", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(negotiation));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "negotiation", "商务谈判", "open", 65, 10, "", 10, "active")
        ));
        TenantSalesProcessService processService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantRevenueForecastService service = new TenantRevenueForecastService(provider(opportunityMapper),
                provider(processService));

        Map<String, Object> result = service.tenantRevenueForecast(88L, 20L, "member",
                "month", null, null);

        assertEquals(650000L, result.get("forecastAmountCent"));
        assertEquals(65, result.get("averageForecastProbability"));
    }

    /**
     * 验证收入预测支持季度和年度周期，销售目标页可复用同一周期口径。
     */
    @Test
    void shouldReturnQuarterAndYearForecastRanges() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(907L, 88L, 507L, "年度商机", 20L, 1000000,
                        "proposal", LocalDate.now().plusMonths(5), null)
        ));
        TenantRevenueForecastService service = new TenantRevenueForecastService(provider(opportunityMapper),
                missingProvider());

        Map<String, Object> result = service.tenantRevenueForecast(88L, 20L, "member",
                "year", null, null);

        assertEquals("year", result.get("rangeType"));
        assertEquals(LocalDate.now().withDayOfYear(1), result.get("startDate"));
        assertEquals(LocalDate.now().withDayOfYear(1).plusYears(1).minusDays(1), result.get("endDate"));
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
