package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantGlobalSearchService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户全局搜索服务测试，验证跨对象搜索按租户和负责人范围收敛。
 */
class TenantGlobalSearchServiceTest {

    /**
     * 验证普通成员只能搜索到本人可见的线索、客户和商机结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSearchVisibleCrmObjectsByKeyword() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "星河线索", "官网", 20L),
                new Lead(302L, 88L, "星河他人", "官网", 21L)
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "星河客户", 20L, 301L, "陈总")
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(901L, 88L, 501L, "星河商机", 20L, 100000,
                        "proposal", LocalDate.now(), null)
        ));
        TenantGlobalSearchService service = new TenantGlobalSearchService(provider(leadMapper),
                provider(customerMapper), provider(opportunityMapper), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.search(88L, 20L, "member", "星河");

        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("results");
        assertEquals(3, rows.size());
        assertTrue(rows.stream().allMatch(row -> row.get("title").toString().contains("星河")));
        assertEquals(1, result.get("leadCount"));
        assertEquals(1, result.get("customerCount"));
        assertEquals(1, result.get("opportunityCount"));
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
