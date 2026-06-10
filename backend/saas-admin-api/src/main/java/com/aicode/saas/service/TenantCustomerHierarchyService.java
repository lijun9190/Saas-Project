package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户层级服务，负责母子公司、下级客户和同集团客户摘要。
 */
@Service
public class TenantCustomerHierarchyService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;

    /**
     * 注入客户 Mapper，层级读取必须先通过当前租户客户边界。
     */
    @Autowired
    public TenantCustomerHierarchyService(ObjectProvider<CustomerMapper> customerMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
    }

    /**
     * 查询指定客户的集团层级摘要，普通成员只能读取本人负责客户。
     */
    public Map<String, Object> hierarchy(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        Customer current = loadCustomer(tenantId, customerId, currentUserId, roleCode);
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        Map<String, Object> parent = null;
        List<Map<String, Object>> children = new ArrayList<>();
        List<Map<String, Object>> group = new ArrayList<>();
        Long groupRootId = current.getParentCustomerId() == null ? current.getId() : current.getParentCustomerId();
        for (Customer customer : customers) {
            if (customer == null || !tenantId.equals(customer.getTenantId())) {
                continue;
            }
            if (current.getParentCustomerId() != null && current.getParentCustomerId().equals(customer.getId())) {
                parent = customerRow(customer);
            }
            if (current.getId().equals(customer.getParentCustomerId())) {
                children.add(customerRow(customer));
            }
            if (groupRootId.equals(customer.getId()) || groupRootId.equals(customer.getParentCustomerId())
                    || current.getId().equals(customer.getId())) {
                group.add(customerRow(customer));
            }
        }
        return row("customerId", current.getId(), "parentCustomer", parent,
                "childCustomers", children, "groupCustomers", group);
    }

    /**
     * 更新客户上级客户，禁止把自己设置为自己的上级。
     */
    public Map<String, Object> updateParent(Long tenantId, Long actorUserId, Long customerId, Map<String, Object> body) {
        Long parentCustomerId = longValue(body.get("parentCustomerId"));
        if (customerId.equals(parentCustomerId)) {
            throw new IllegalArgumentException("上级客户不能是当前客户");
        }
        Customer customer = loadCustomer(tenantId, customerId, actorUserId, "tenant_admin");
        if (parentCustomerId != null) {
            loadCustomer(tenantId, parentCustomerId, actorUserId, "tenant_admin");
        }
        int updated = requireCustomerMapper().update(null, new UpdateWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customerId)
                .set("parent_customer_id", parentCustomerId));
        if (updated != 1) {
            throw new IllegalStateException("客户层级更新失败");
        }
        customer.assignParentCustomer(parentCustomerId);
        return customerRow(customer);
    }

    private Customer loadCustomer(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", customerId);
        if ("member".equals(roleCode)) {
            query.eq("owner_user_id", currentUserId);
        }
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private Map<String, Object> customerRow(Customer customer) {
        return row("id", customer.getId(), "name", customer.getName(), "parentCustomerId", customer.getParentCustomerId(),
                "ownerUserId", customer.getOwnerUserId(), "lifecycleStage", customer.getLifecycleStage());
    }

    private Long longValue(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value));
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
