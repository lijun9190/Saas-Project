package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.service.TenantOpportunityStageAnalyticsService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 商机阶段分析服务测试，验证阶段停留天数、销售周期和超期阶段口径。
 */
class TenantOpportunityStageAnalyticsServiceTest {

    /**
     * 验证服务按阶段历史计算停留天数，并使用销售流程配置识别超期阶段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCalculateStageStayDaysSalesCycleAndOverdueStages() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "合同确认", 20L,
                1000000, "contract", LocalDate.now().plusDays(10), null);
        ReflectionTestUtils.setField(opportunity, "createdAt", LocalDateTime.now().minusDays(9));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        OpportunityStageHistory proposal = history(1L, 88L, 501L, 901L, "qualified", "proposal",
                LocalDateTime.now().minusDays(8));
        OpportunityStageHistory contract = history(2L, 88L, 501L, 901L, "proposal", "contract",
                LocalDateTime.now().minusDays(5));
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(proposal, contract));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 4, "", 10, "active"),
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 2, "", 20, "active")
        ));
        TenantSalesProcessService processService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityStageAnalyticsService service = new TenantOpportunityStageAnalyticsService(
                provider(opportunityMapper), provider(historyMapper), provider(processService));

        Map<String, Object> analytics = service.stageAnalytics(88L, 901L);

        assertEquals(9L, analytics.get("salesCycleDays"));
        assertEquals(1, analytics.get("overdueStageCount"));
        List<Map<String, Object>> stages = (List<Map<String, Object>>) analytics.get("stages");
        assertEquals("proposal", stages.get(0).get("stage"));
        assertEquals(3L, stages.get(0).get("stayDays"));
        assertEquals(false, stages.get(0).get("overdue"));
        assertEquals("contract", stages.get(1).get("stage"));
        assertEquals(5L, stages.get(1).get("stayDays"));
        assertEquals(true, stages.get(1).get("overdue"));
    }

    private OpportunityStageHistory history(Long id, Long tenantId, Long customerId, Long opportunityId,
                                            String fromStage, String toStage, LocalDateTime changedAt) {
        OpportunityStageHistory history = new OpportunityStageHistory(id, tenantId, customerId, opportunityId,
                fromStage, toStage, 20L);
        ReflectionTestUtils.setField(history, "changedAt", changedAt);
        return history;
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
