package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantReportFilterService;
import com.aicode.saas.service.TenantSalesTrendReportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 销售趋势报表服务测试，验证新增和赢单趋势按粒度返回并提供明细入口。
 */
class TenantSalesTrendReportServiceTest {

    /**
     * 验证日粒度趋势聚合新增线索、客户、商机、赢单金额和已完成跟进。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildDailySalesTrendWithDrillLinks() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Lead(101L, 88L, "线索", "官网", 20L)));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Customer(201L, 88L, "客户", 20L, 101L, "张三")));
        Opportunity won = new Opportunity(301L, 88L, 201L, "赢单", 20L, 300000,
                "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won));
        FollowTask task = new FollowTask(401L, 88L, 20L, "customer", 201L, "完成跟进", "",
                LocalDateTime.now());
        task.complete(LocalDateTime.now());
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(task));
        TenantSalesTrendReportService service = new TenantSalesTrendReportService(provider(leadMapper),
                provider(customerMapper), provider(opportunityMapper), provider(followTaskMapper),
                new TenantReportFilterService());

        Map<String, Object> result = service.salesTrend(88L, 20L, "member", map("granularity", "day"));

        assertEquals("day", result.get("granularity"));
        assertTrue(String.valueOf(result.get("trendRows")).contains("newLeadCount=1"));
        assertTrue(String.valueOf(result.get("trendRows")).contains("wonAmountCent=300000"));
        assertTrue(String.valueOf(result.get("drillLinks")).contains("leads"));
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
