package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.TenantVisitRouteService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 拜访路线服务测试，验证附近客户和今日路线按当前租户范围生成。
 */
class TenantVisitRouteServiceTest {

    /**
     * 验证路线清单会合并客户地址、经纬度和当天拜访计划。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTodayRouteCardsFromCustomersAndVisitPlans() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        Customer customer = new Customer(501L, 88L, "路线客户", 10L, null, "陈总");
        ReflectionTestUtils.setField(customer, "address", "上海市浦东新区");
        ReflectionTestUtils.setField(customer, "longitude", "121.50");
        ReflectionTestUtils.setField(customer, "latitude", "31.22");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(customer,
                new Customer(502L, 99L, "外部客户", 10L, null, "外部")));
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new VisitPlan(801L, 88L, 501L, null, 10L,
                        LocalDateTime.of(2026, 6, 1, 10, 0), "现场拜访", "planned", 10L)
        ));
        TenantVisitRouteService service = new TenantVisitRouteService(provider(customerMapper), provider(visitPlanMapper));

        List<Map<String, Object>> rows = service.todayRoutes(88L, 10L, "member",
                "上海", LocalDateTime.of(2026, 6, 1, 8, 0));

        assertEquals(1, rows.size());
        assertEquals("路线客户", rows.get(0).get("customerName"));
        assertEquals("上海市浦东新区", rows.get(0).get("address"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
