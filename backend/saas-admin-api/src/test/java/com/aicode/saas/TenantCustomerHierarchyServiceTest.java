package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantCustomerHierarchyService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 客户层级关系服务测试，验证母子公司和同集团客户汇总。
 */
class TenantCustomerHierarchyServiceTest {

    /**
     * 验证客户详情层级摘要只返回当前租户内的上级、下级和同集团客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCustomerHierarchyWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        Customer parent = customer(100L, 88L, "集团客户", null);
        Customer current = customer(101L, 88L, "子公司A", 100L);
        Customer sibling = customer(102L, 88L, "子公司B", 100L);
        Customer child = customer(103L, 88L, "孙公司", 101L);
        Customer foreign = customer(104L, 99L, "外部客户", 100L);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(current);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(parent, current, sibling, child, foreign));
        TenantCustomerHierarchyService service = new TenantCustomerHierarchyService(provider(customerMapper));

        Map<String, Object> hierarchy = service.hierarchy(88L, 101L, 10L, "tenant_admin");

        assertEquals("集团客户", ((Map<?, ?>) hierarchy.get("parentCustomer")).get("name"));
        assertEquals(1, ((java.util.List<?>) hierarchy.get("childCustomers")).size());
        assertEquals(3, ((java.util.List<?>) hierarchy.get("groupCustomers")).size());
    }

    /**
     * 验证更新上级客户时数据库更新条件同时包含当前租户和客户编号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateParentWithTenantCondition() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        Customer current = customer(101L, 88L, "子公司A", null);
        Customer parent = customer(100L, 88L, "集团客户", null);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(current, parent);
        when(customerMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        TenantCustomerHierarchyService service = new TenantCustomerHierarchyService(provider(customerMapper));

        service.updateParent(88L, 10L, 101L, map("parentCustomerId", 100L));

        ArgumentCaptor<UpdateWrapper<Customer>> captor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(customerMapper).update(any(), captor.capture());
        assertEquals(true, captor.getValue().getSqlSegment().contains("tenant_id"));
        assertEquals(true, captor.getValue().getSqlSegment().contains("id"));
        assertEquals(true, captor.getValue().getSqlSet().contains("parent_customer_id"));
    }

    private Customer customer(Long id, Long tenantId, String name, Long parentCustomerId) {
        Customer customer = new Customer(id, tenantId, name, 10L, null, "联系人");
        ReflectionTestUtils.setField(customer, "parentCustomerId", parentCustomerId);
        return customer;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
