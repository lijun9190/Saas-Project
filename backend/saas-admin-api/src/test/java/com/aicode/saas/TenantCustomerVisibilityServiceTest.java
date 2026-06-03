package com.aicode.saas;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantCustomerVisibilityService;
import com.aicode.saas.service.TenantDataScopeService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户客户可见性服务测试，验证客户查询负责人范围和显式协作范围可以被独立复用。
 */
class TenantCustomerVisibilityServiceTest {

    /**
     * 验证普通成员查询客户时同时包含本人负责客户和显式共享客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyOwnerAndSharedCustomerScope() {
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(dataScopeService.sharedObjectIds(88L, 10L, "customer")).thenReturn(Arrays.asList(501L, 502L));
        TenantCustomerVisibilityService service = new TenantCustomerVisibilityService(
                emptyProvider(), emptyProvider(), emptyProvider(), provider(dataScopeService));
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", 88L);

        service.applyReadableScope(query, 88L, 10L, "member", "customer");

        String sql = query.getSqlSegment();
        assertTrue(sql.contains("owner_user_id"));
        assertTrue(sql.contains("id"));
        assertTrue(query.getParamNameValuePairs().containsValue(10L));
        assertTrue(query.getParamNameValuePairs().containsValue(501L));
        assertTrue(query.getParamNameValuePairs().containsValue(502L));
    }

    /**
     * 验证共享服务存在时对象读取优先使用协作数据范围判定。
     */
    @Test
    void shouldReadSharedCustomerObjectWhenDataScopeAllows() {
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 99L)).thenReturn(true);
        TenantCustomerVisibilityService service = new TenantCustomerVisibilityService(
                emptyProvider(), emptyProvider(), emptyProvider(), provider(dataScopeService));

        assertTrue(service.canReadCustomerObject(88L, 10L, "member", 501L, 99L));
    }

    /**
     * 验证没有负责人且没有共享对象时追加空结果条件，避免查询意外扩大。
     */
    @Test
    void shouldApplyEmptyScopeWhenNoOwnerOrSharedCustomers() {
        TenantCustomerVisibilityService service = new TenantCustomerVisibilityService(
                emptyProvider(), emptyProvider(), emptyProvider(), missingProvider());
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", 88L);

        service.applyOwnerOrSharedScope(query, Collections.<Long>emptyList(), Collections.<Long>emptyList());

        assertTrue(query.getSqlSegment().contains("1 = 0"));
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

    private <T> ObjectProvider<T> emptyProvider() {
        return missingProvider();
    }
}
