package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantPivotReportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户交叉分析服务测试，验证矩阵统计和字段白名单边界。
 */
class TenantPivotReportServiceTest {

    /**
     * 验证客户来源和生命周期可生成矩阵、行列合计和总计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCustomerSourceLifecyclePivot() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                customer(1L, 88L, "官网", "active"),
                customer(2L, 88L, "官网", "won"),
                customer(3L, 88L, "转介绍", "active"),
                customer(4L, 99L, "外部", "active")
        ));
        TenantPivotReportService service = new TenantPivotReportService(provider(customerMapper), missingProvider());

        Map<String, Object> pivot = service.pivot(88L, map(
                "objectType", "customer", "rowDimension", "source", "columnDimension", "lifecycleStage"));

        assertEquals(3, pivot.get("grandTotal"));
        assertEquals(2, ((Map<?, ?>) pivot.get("rowTotals")).get("官网"));
        assertEquals(2, ((Map<?, ?>) pivot.get("columnTotals")).get("active"));
    }

    /**
     * 验证交叉分析拒绝未在白名单中的字段，避免任意 SQL 字段进入统计。
     */
    @Test
    void shouldRejectUnsafePivotDimension() {
        TenantPivotReportService service = new TenantPivotReportService(missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.pivot(88L, map(
                "objectType", "customer", "rowDimension", "name from user", "columnDimension", "source")));
    }

    private Customer customer(Long id, Long tenantId, String source, String lifecycleStage) {
        Customer customer = new Customer(id, tenantId, "客户" + id, 10L, null, "联系人");
        customer.updateProfile("软件", "华东", "100人", "enterprise", lifecycleStage, source,
                LocalDateTime.now(), "healthy");
        return customer;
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
