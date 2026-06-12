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
    private BackgroundTaskService backgroundTaskService;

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
     * 注入统一后台任务服务，批量结果只上报计数摘要，不保存对象明细。
     */
    @Autowired(required = false)
    public void setBackgroundTaskService(BackgroundTaskService backgroundTaskService) {
        this.backgroundTaskService = backgroundTaskService;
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
                    .eq("concurrency_version", customer.getConcurrencyVersion())
                    .setSql("concurrency_version = concurrency_version + 1")
                    .set("owner_user_id", ownerUserId));
            if (updated != 1) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户已被其他操作更新，请刷新后重试"));
                continue;
            }
            results.add(row("objectId", customerId, "success", true));
            successCount++;
        }
        Map<String, Object> summary = row("successCount", successCount,
                "failureCount", results.size() - successCount, "results", results);
        recordBulkTask(tenantId, "customer_assign", successCount, results.size() - successCount);
        return summary;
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
                    .eq("concurrency_version", lead.getConcurrencyVersion())
                    .setSql("concurrency_version = concurrency_version + 1")
                    .set("status", status));
            if (updated != 1) {
                results.add(row("objectId", leadId, "success", false, "reason", "线索已被其他操作更新，请刷新后重试"));
                continue;
            }
            results.add(row("objectId", leadId, "success", true));
            successCount++;
        }
        Map<String, Object> summary = row("successCount", successCount,
                "failureCount", results.size() - successCount, "results", results);
        recordBulkTask(tenantId, "lead_status", successCount, results.size() - successCount);
        return summary;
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
                    .eq("concurrency_version", customer.getConcurrencyVersion())
                    .setSql("concurrency_version = concurrency_version + 1")
                    .set("name", cleanText(customer.getName()))
                    .set("contact_name", cleanText(customer.getContactName()))
                    .set("priority", normalizePriority(customer.getPriority())));
            if (updated != 1) {
                results.add(row("objectId", customerId, "success", false, "reason", "客户已被其他操作更新，请刷新后重试"));
                continue;
            }
            results.add(row("objectId", customerId, "success", true));
            successCount++;
        }
        Map<String, Object> summary = row("successCount", successCount,
                "failureCount", results.size() - successCount, "results", results);
        recordBulkTask(tenantId, "customer_clean", successCount, results.size() - successCount);
        return summary;
    }

    /**
     * 将批量操作计数写入统一任务中心，操作人未知的内部调用使用零值占位。
     */
    private void recordBulkTask(Long tenantId, String operation, int successCount, int failureCount) {
        if (backgroundTaskService != null) {
            String summary = "operation=" + operation + ",successCount=" + successCount
                    + ",failureCount=" + failureCount;
            backgroundTaskService.recordSuccess(tenantId, 0L, "bulk_operation", null,
                    summary, null, null, null);
        }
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
