package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantReportFilterService;
import com.aicode.saas.service.TenantTeamReportService;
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
 * 成员业绩钻取服务测试，验证成员排行可继续查看过程和成交明细。
 */
class TenantTeamReportServiceTest {

    /**
     * 验证成员钻取返回线索、客户、商机、跟进、赢单和目标完成率。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDrillDownMemberPerformanceDetails() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Lead(101L, 88L, "线索", "官网", 20L)));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Customer(201L, 88L, "客户", 20L, 101L, "张三")));
        Opportunity won = new Opportunity(301L, 88L, 201L, "赢单", 20L, 500000,
                "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(targetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(null, 88L, 20L, "2026-05", 1000000L, 10L)
        ));
        TenantTeamReportService service = new TenantTeamReportService(provider(leadMapper), provider(customerMapper),
                provider(opportunityMapper), provider(followTaskMapper), provider(targetMapper),
                new TenantReportFilterService());

        Map<String, Object> result = service.memberPerformanceDetail(88L, 10L, "admin", 20L, map());

        assertEquals(20L, result.get("ownerUserId"));
        assertEquals(1, result.get("leadCount"));
        assertEquals(1, result.get("customerCount"));
        assertEquals(1, result.get("wonOpportunityCount"));
        assertEquals(50, result.get("targetCompletionRate"));
        assertTrue(String.valueOf(result.get("detailTabs")).contains("商机"));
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
