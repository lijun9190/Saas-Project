package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * 客户对象统一访问服务，集中加载客户并执行读写数据范围校验。
 */
@Service
public class TenantCustomerObjectAccessService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<TenantDataScopeService> dataScopeServiceProvider;

    /**
     * 注入客户 Mapper 和数据范围服务，业务服务不再自行拼接角色条件。
     */
    public TenantCustomerObjectAccessService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                             ObjectProvider<TenantDataScopeService> dataScopeServiceProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.dataScopeServiceProvider = dataScopeServiceProvider;
    }

    /**
     * 加载当前用户可读客户，负责人范围或显式共享权限任一命中即可读取。
     */
    public Customer requireReadableCustomer(Long tenantId, Long currentUserId, String roleCode, Long customerId) {
        Customer customer = loadTenantCustomer(tenantId, customerId);
        if (!requireDataScopeService().canReadObject(tenantId, currentUserId, roleCode,
                "customer", customerId, customer.getOwnerUserId())) {
            throw new IllegalArgumentException("客户不存在或无权访问");
        }
        return customer;
    }

    /**
     * 加载当前用户可写客户，只允许负责人范围或具备跟进、编辑权限的共享关系。
     */
    public Customer requireWritableCustomer(Long tenantId, Long currentUserId, String roleCode, Long customerId) {
        Customer customer = loadTenantCustomer(tenantId, customerId);
        if (!requireDataScopeService().canWriteObject(tenantId, currentUserId, roleCode,
                "customer", customerId, customer.getOwnerUserId())) {
            throw new IllegalArgumentException("客户不存在或无权操作");
        }
        return customer;
    }

    /**
     * 按租户和客户编号加载真实归属，防止调用方信任请求中的客户关系。
     */
    private Customer loadTenantCustomer(Long tenantId, Long customerId) {
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customerId));
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 获取客户 Mapper。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取数据范围服务，缺失时失败关闭避免绕过对象授权。
     */
    private TenantDataScopeService requireDataScopeService() {
        TenantDataScopeService service = dataScopeServiceProvider == null
                ? null : dataScopeServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("客户数据范围组件不可用");
        }
        return service;
    }
}
