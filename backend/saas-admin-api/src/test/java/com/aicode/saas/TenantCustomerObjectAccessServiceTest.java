package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
import com.aicode.saas.service.TenantDataScopeService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户对象统一访问服务测试，验证客户及其子资源共享同一后端数据范围边界。
 */
class TenantCustomerObjectAccessServiceTest {

    /**
     * 可读共享权限命中时返回真实客户，避免业务服务自行拼接角色条件。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadReadableCustomerThroughDataScopeService() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        Customer customer = new Customer(501L, 88L, "共享客户", 20L, null, "陈总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(dataScopeService.canReadObject(88L, 30L, "member", "customer", 501L, 20L))
                .thenReturn(true);
        TenantCustomerObjectAccessService service = new TenantCustomerObjectAccessService(
                provider(customerMapper), provider(dataScopeService));

        Customer loaded = service.requireReadableCustomer(88L, 30L, "member", 501L);

        assertEquals(customer, loaded);
        verify(dataScopeService).canReadObject(88L, 30L, "member", "customer", 501L, 20L);
    }

    /**
     * 只读共享不能通过写入口修改客户子资源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerWriteWhenOnlyReadScopeIsAvailable() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "只读客户", 20L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 30L, "member", "customer", 501L, 20L))
                .thenReturn(false);
        TenantCustomerObjectAccessService service = new TenantCustomerObjectAccessService(
                provider(customerMapper), provider(dataScopeService));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.requireWritableCustomer(88L, 30L, "member", 501L));

        assertEquals("客户不存在或无权操作", error.getMessage());
    }

    /**
     * 构造可返回指定依赖的 Provider。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
