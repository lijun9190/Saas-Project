package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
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
            CustomerMapper mapper = requireCustomerMapper();
            Customer customer = mapper.selectOne(new QueryWrapper<Customer>()
                    .eq("tenant_id", tenantId).eq("id", customerId));
            if (customer == null) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户不存在或不属于当前租户"));
                continue;
            }
            int updated = mapper.update(null, new UpdateWrapper<Customer>()
                    .eq("tenant_id", tenantId)
                    .eq("id", customerId)
                    .set("owner_user_id", ownerUserId));
            if (updated != 1) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户更新失败"));
                continue;
            }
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
            LeadMapper mapper = requireLeadMapper();
            Lead lead = mapper.selectOne(new QueryWrapper<Lead>()
                    .eq("tenant_id", tenantId).eq("id", leadId));
            if (lead == null) {
                results.add(row("objectId", leadId, "success", false, "reason", "线索不存在或不属于当前租户"));
                continue;
            }
            int updated = mapper.update(null, new UpdateWrapper<Lead>()
                    .eq("tenant_id", tenantId)
                    .eq("id", leadId)
                    .set("status", status));
            if (updated != 1) {
                results.add(row("objectId", leadId, "success", false, "reason", "线索更新失败"));
                continue;
            }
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
            CustomerMapper mapper = requireCustomerMapper();
            Customer customer = mapper.selectOne(new QueryWrapper<Customer>()
                    .eq("tenant_id", tenantId).eq("id", customerId));
            if (customer == null) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户不存在或不属于当前租户"));
                continue;
            }
            int updated = mapper.update(null, new UpdateWrapper<Customer>()
                    .eq("tenant_id", tenantId)
                    .eq("id", customerId)
                    .set("name", cleanText(customer.getName()))
                    .set("contact_name", cleanText(customer.getContactName()))
                    .set("priority", normalizePriority(customer.getPriority())));
            if (updated != 1) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户清洗失败"));
                continue;
            }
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
