package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户批量操作服务，负责客户和线索的批量负责人、状态等安全更新。
 */
@Service
public class TenantBulkOperationService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;

    /**
     * 注入批量操作所需 Mapper，业务对象更新前必须校验租户归属。
     */
    @Autowired
    public TenantBulkOperationService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
    }

    /**
     * 批量更新客户负责人，逐条返回成功或失败原因，避免一个错误中断整个批次。
     */
    public Map<String, Object> batchAssignCustomers(Long tenantId, List<Long> customerIds, Long ownerUserId) {
        List<Map<String, Object>> results = new ArrayList<>();
        int successCount = 0;
        for (Long customerId : safeIds(customerIds)) {
            Customer customer = requireCustomerMapper().selectById(customerId);
            if (customer == null || !tenantId.equals(customer.getTenantId())) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户不存在或不属于当前租户"));
                continue;
            }
            customer.assignOwner(ownerUserId);
            requireCustomerMapper().updateById(customer);
            results.add(row("objectId", customerId, "success", true));
            successCount++;
        }
        return row("successCount", successCount, "failureCount", results.size() - successCount, "results", results);
    }

    /**
     * 批量更新线索状态，逐条校验租户归属并保留每条结果。
     */
    public Map<String, Object> batchUpdateLeadStatus(Long tenantId, List<Long> leadIds, String status) {
        List<Map<String, Object>> results = new ArrayList<>();
        int successCount = 0;
        for (Long leadId : safeIds(leadIds)) {
            Lead lead = requireLeadMapper().selectById(leadId);
            if (lead == null || !tenantId.equals(lead.getTenantId())) {
                results.add(row("objectId", leadId, "success", false, "reason", "线索不存在或不属于当前租户"));
                continue;
            }
            lead.changeStatus(status);
            requireLeadMapper().updateById(lead);
            results.add(row("objectId", leadId, "success", true));
            successCount++;
        }
        return row("successCount", successCount, "failureCount", results.size() - successCount, "results", results);
    }

    /**
     * 批量清洗客户基础字段，统一空白和非法优先级，逐条保持租户边界。
     */
    public Map<String, Object> batchCleanCustomers(Long tenantId, List<Long> customerIds) {
        List<Map<String, Object>> results = new ArrayList<>();
        int successCount = 0;
        for (Long customerId : safeIds(customerIds)) {
            Customer customer = requireCustomerMapper().selectById(customerId);
            if (customer == null || !tenantId.equals(customer.getTenantId())) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户不存在或不属于当前租户"));
                continue;
            }
            customer.updateBasicInfo(cleanText(customer.getName()), cleanText(customer.getContactName()));
            customer.updatePriority(normalizePriority(customer.getPriority()));
            requireCustomerMapper().updateById(customer);
            results.add(row("objectId", customerId, "success", true));
            successCount++;
        }
        return row("successCount", successCount, "failureCount", results.size() - successCount, "results", results);
    }

    private String cleanText(String value) {
        return value == null ? null : value.trim().replaceAll("\\s+", " ");
    }

    private String normalizePriority(String priority) {
        if ("vip".equals(priority) || "high".equals(priority) || "normal".equals(priority)) {
            return priority;
        }
        return "normal";
    }

    private List<Long> safeIds(List<Long> ids) {
        return ids == null ? new ArrayList<Long>() : ids;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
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
