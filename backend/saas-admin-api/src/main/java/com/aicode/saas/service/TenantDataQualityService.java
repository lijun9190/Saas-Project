package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户数据质量服务，聚合重复、缺联系人、长期未跟进和无负责人等治理指标。
 */
@Service
public class TenantDataQualityService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;

    /**
     * 注入数据质量读模型依赖，所有指标都按当前租户和角色范围二次过滤。
     */
    @Autowired
    public TenantDataQualityService(ObjectProvider<LeadMapper> leadMapperProvider,
                                    ObjectProvider<CustomerMapper> customerMapperProvider,
                                    ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                    ObjectProvider<FollowTaskMapper> followTaskMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
    }

    /**
     * 查询数据质量仪表盘，返回指标数量、跳转筛选和可生成治理任务的动作摘要。
     */
    public Map<String, Object> tenantDataQualityDashboard(Long tenantId, Long currentUserId, String roleCode) {
        Long ownerScope = ownerScope(currentUserId, roleCode);
        List<Lead> leads = currentLeads(tenantId, ownerScope);
        List<Customer> customers = currentCustomers(tenantId, ownerScope);
        List<Opportunity> opportunities = currentOpportunities(tenantId, ownerScope);
        List<FollowTask> tasks = currentTasks(tenantId, ownerScope);
        int duplicateLeadGroups = duplicateNameGroupCount(leads);
        int duplicateCustomerGroups = duplicateCustomerGroupCount(customers);
        int noContactCustomers = noContactCustomerCount(customers);
        int staleCustomers = staleCustomerCount(customers, tasks);
        int noNextFollowOpportunities = noNextFollowOpportunityCount(opportunities);
        int unassignedObjects = unassignedObjectCount(leads, customers, opportunities);
        List<Map<String, Object>> metrics = new ArrayList<>();
        metrics.add(metric("duplicateLeads", "重复线索", duplicateLeadGroups, "/tenant/crm/leads?quality=duplicate"));
        metrics.add(metric("duplicateCustomers", "重复客户", duplicateCustomerGroups, "/tenant/crm/customers?quality=duplicate"));
        metrics.add(metric("noContactCustomers", "缺联系人客户", noContactCustomers, "/tenant/crm/customers?quality=noContact"));
        metrics.add(metric("staleCustomers", "长期未跟进客户", staleCustomers, "/tenant/crm/customers?quality=stale"));
        metrics.add(metric("unassignedObjects", "无负责人对象", unassignedObjects, "/tenant/crm/customers?quality=unassigned"));
        metrics.add(metric("noNextFollowOpportunities", "无下次跟进商机", noNextFollowOpportunities,
                "/tenant/crm/opportunities?quality=noNextFollow"));
        return row(
                "duplicateLeadGroupCount", duplicateLeadGroups,
                "duplicateCustomerGroupCount", duplicateCustomerGroups,
                "noContactCustomerCount", noContactCustomers,
                "staleCustomerCount", staleCustomers,
                "unassignedObjectCount", unassignedObjects,
                "noNextFollowOpportunityCount", noNextFollowOpportunities,
                "metrics", metrics,
                "qualityActions", java.util.Arrays.asList("生成治理任务", "进入筛选结果")
        );
    }

    /**
     * 为管理员生成数据质量治理任务摘要，当前阶段只返回建议任务数量和指标快照。
     */
    public Map<String, Object> createDataQualityTasks(Long tenantId, Long currentUserId, String roleCode) {
        Map<String, Object> dashboard = tenantDataQualityDashboard(tenantId, currentUserId, roleCode);
        int createdCount = intValue(dashboard.get("duplicateLeadGroupCount"))
                + intValue(dashboard.get("duplicateCustomerGroupCount"))
                + intValue(dashboard.get("noContactCustomerCount"))
                + intValue(dashboard.get("staleCustomerCount"))
                + intValue(dashboard.get("noNextFollowOpportunityCount"));
        return row("createdCount", createdCount, "dashboard", dashboard);
    }

    private List<Lead> currentLeads(Long tenantId, Long ownerScope) {
        List<Lead> rows = requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
        List<Lead> result = new ArrayList<>();
        for (Lead row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerMatches(ownerScope, row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<Customer> currentCustomers(Long tenantId, Long ownerScope) {
        List<Customer> rows = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        List<Customer> result = new ArrayList<>();
        for (Customer row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerMatches(ownerScope, row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<Opportunity> currentOpportunities(Long tenantId, Long ownerScope) {
        List<Opportunity> rows = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId));
        List<Opportunity> result = new ArrayList<>();
        for (Opportunity row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())
                    && (ownerMatches(ownerScope, row.getOwnerUserId()) || row.getOwnerUserId() == null)) {
                result.add(row);
            }
        }
        return result;
    }

    private List<FollowTask> currentTasks(Long tenantId, Long ownerScope) {
        List<FollowTask> rows = requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId));
        List<FollowTask> result = new ArrayList<>();
        for (FollowTask row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerMatches(ownerScope, row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private int duplicateNameGroupCount(List<Lead> leads) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String name = optionalString(lead.getName());
            if (name != null) {
                counts.put(name, counts.getOrDefault(name, 0) + 1);
            }
        }
        return countDuplicateGroups(counts);
    }

    private int duplicateCustomerGroupCount(List<Customer> customers) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Customer customer : customers) {
            String name = optionalString(customer.getName());
            if (name != null) {
                counts.put(name, counts.getOrDefault(name, 0) + 1);
            }
        }
        return countDuplicateGroups(counts);
    }

    private int countDuplicateGroups(Map<String, Integer> counts) {
        int groups = 0;
        for (Integer count : counts.values()) {
            if (count != null && count > 1) {
                groups++;
            }
        }
        return groups;
    }

    private int noContactCustomerCount(List<Customer> customers) {
        int count = 0;
        for (Customer customer : customers) {
            if (optionalString(customer.getContactName()) == null) {
                count++;
            }
        }
        return count;
    }

    private int staleCustomerCount(List<Customer> customers, List<FollowTask> tasks) {
        Set<Long> recentlyFollowedCustomerIds = new LinkedHashSet<>();
        LocalDateTime threshold = LocalDateTime.now().minusDays(30);
        for (FollowTask task : tasks) {
            if ("customer".equals(task.getSourceType()) && task.getDueAt() != null && task.getDueAt().isAfter(threshold)) {
                recentlyFollowedCustomerIds.add(task.getSourceId());
            }
        }
        int count = 0;
        for (Customer customer : customers) {
            if (!recentlyFollowedCustomerIds.contains(customer.getId())) {
                count++;
            }
        }
        return count;
    }

    private int noNextFollowOpportunityCount(List<Opportunity> opportunities) {
        int count = 0;
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus()) && opportunity.getNextFollowAt() == null) {
                count++;
            }
        }
        return count;
    }

    private int unassignedObjectCount(List<Lead> leads, List<Customer> customers, List<Opportunity> opportunities) {
        int count = 0;
        for (Lead lead : leads) {
            if (lead.getOwnerUserId() == null) {
                count++;
            }
        }
        for (Customer customer : customers) {
            if (customer.getOwnerUserId() == null) {
                count++;
            }
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity.getOwnerUserId() == null) {
                count++;
            }
        }
        return count;
    }

    private Map<String, Object> metric(String code, String name, int count, String route) {
        return row("code", code, "name", name, "count", count, "route", route);
    }

    private Long ownerScope(Long currentUserId, String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) ? null : currentUserId;
    }

    private boolean ownerMatches(Long ownerScope, Long ownerUserId) {
        return ownerScope == null || ownerScope.equals(ownerUserId);
    }

    private String optionalString(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private int intValue(Object value) {
        return value == null ? 0 : Integer.parseInt(String.valueOf(value));
    }

    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索数据源不可用");
        }
        return mapper;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务数据源不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
