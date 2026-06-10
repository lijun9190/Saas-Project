package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmDataQualityTaskMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户数据质量扫描服务，按受控规则生成统一治理任务且避免重复生成。
 */
@Service
public class TenantDataQualityScanService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<CrmActivityMapper> activityMapperProvider;
    private final ObjectProvider<CrmDataQualityTaskMapper> taskMapperProvider;

    /**
     * 注入扫描依赖，所有候选数据都在服务内按租户过滤。
     */
    @Autowired
    public TenantDataQualityScanService(ObjectProvider<LeadMapper> leadMapperProvider,
                                        ObjectProvider<CustomerMapper> customerMapperProvider,
                                        ObjectProvider<ContactMapper> contactMapperProvider,
                                        ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                        ObjectProvider<CrmActivityMapper> activityMapperProvider,
                                        ObjectProvider<CrmDataQualityTaskMapper> taskMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.activityMapperProvider = activityMapperProvider;
        this.taskMapperProvider = taskMapperProvider;
    }

    /**
     * 扫描重复、缺失字段、金额异常、未关联联系人和长期无活动客户，生成待处理任务。
     */
    public Map<String, Object> scan(Long tenantId, Long actorUserId, String roleCode) {
        List<CrmDataQualityTask> candidates = new ArrayList<>();
        List<Lead> leads = currentLeads(tenantId);
        List<Customer> customers = currentCustomers(tenantId);
        List<Contact> contacts = currentContacts(tenantId);
        List<Opportunity> opportunities = currentOpportunities(tenantId);
        List<CrmActivity> activities = currentActivities(tenantId);
        collectDuplicateLeadTasks(tenantId, actorUserId, leads, candidates);
        collectNoContactCustomerTasks(tenantId, actorUserId, customers, contacts, candidates);
        collectAbnormalAmountTasks(tenantId, actorUserId, opportunities, candidates);
        collectMissingRelationTasks(tenantId, actorUserId, customers, opportunities, candidates);
        collectStaleCustomerTasks(tenantId, actorUserId, customers, activities, candidates);
        Set<String> existingKeys = existingTaskKeys(tenantId);
        int created = 0;
        for (CrmDataQualityTask task : candidates) {
            if (existingKeys.add(task.getTaskKey())) {
                requireTaskMapper().insert(task);
                created++;
            }
        }
        return row("candidateCount", candidates.size(), "createdCount", created);
    }

    private void collectDuplicateLeadTasks(Long tenantId, Long actorUserId, List<Lead> leads,
                                           List<CrmDataQualityTask> tasks) {
        Map<String, List<Lead>> byEmail = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String email = normalize(lead.getEmail());
            if (email != null) {
                byEmail.computeIfAbsent(email, key -> new ArrayList<Lead>()).add(lead);
            }
        }
        for (Map.Entry<String, List<Lead>> entry : byEmail.entrySet()) {
            if (entry.getValue().size() > 1) {
                Lead lead = entry.getValue().get(0);
                tasks.add(task(tenantId, "duplicate:lead:email:" + entry.getKey(), "duplicate", "重复数据",
                        "lead", lead.getId(), lead.getOwnerUserId(), "email", "线索邮箱重复",
                        "人工确认后合并线索或标记为非重复", actorUserId));
            }
        }
    }

    private void collectNoContactCustomerTasks(Long tenantId, Long actorUserId, List<Customer> customers,
                                               List<Contact> contacts, List<CrmDataQualityTask> tasks) {
        Set<Long> customerIdsWithContact = new HashSet<>();
        for (Contact contact : contacts) {
            customerIdsWithContact.add(contact.getCustomerId());
        }
        for (Customer customer : customers) {
            if (!customerIdsWithContact.contains(customer.getId()) && normalize(customer.getContactName()) == null) {
                tasks.add(task(tenantId, "missing_relation:customer:contact:" + customer.getId(),
                        "missing_relation", "未关联联系人", "customer", customer.getId(), customer.getOwnerUserId(),
                        "contact", "客户未关联联系人", "补充联系人或确认无需联系人", actorUserId));
            }
        }
    }

    private void collectAbnormalAmountTasks(Long tenantId, Long actorUserId, List<Opportunity> opportunities,
                                            List<CrmDataQualityTask> tasks) {
        for (Opportunity opportunity : opportunities) {
            if (opportunity.getAmountCent() != null && opportunity.getAmountCent() < 0) {
                tasks.add(task(tenantId, "abnormal_amount:opportunity:" + opportunity.getId(),
                        "abnormal_amount", "金额异常", "opportunity", opportunity.getId(), opportunity.getOwnerUserId(),
                        "amountCent", "商机金额小于 0", "跳转商机修正金额", actorUserId));
            }
        }
    }

    private void collectMissingRelationTasks(Long tenantId, Long actorUserId, List<Customer> customers,
                                             List<Opportunity> opportunities, List<CrmDataQualityTask> tasks) {
        Set<Long> customerIds = new HashSet<>();
        for (Customer customer : customers) {
            customerIds.add(customer.getId());
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity.getCustomerId() != null && !customerIds.contains(opportunity.getCustomerId())) {
                tasks.add(task(tenantId, "missing_relation:opportunity:customer:" + opportunity.getId(),
                        "missing_relation", "缺少关联客户", "opportunity", opportunity.getId(),
                        opportunity.getOwnerUserId(), "customerId", "商机关联客户不存在",
                        "跳转商机重新选择客户", actorUserId));
            }
        }
    }

    private void collectStaleCustomerTasks(Long tenantId, Long actorUserId, List<Customer> customers,
                                           List<CrmActivity> activities, List<CrmDataQualityTask> tasks) {
        Set<Long> activeCustomers = new HashSet<>();
        LocalDateTime threshold = LocalDateTime.now().minusDays(60);
        for (CrmActivity activity : activities) {
            if (activity.getCustomerId() != null && activity.getOccurredAt() != null
                    && activity.getOccurredAt().isAfter(threshold)) {
                activeCustomers.add(activity.getCustomerId());
            }
        }
        for (Customer customer : customers) {
            if (!activeCustomers.contains(customer.getId())) {
                tasks.add(task(tenantId, "stale_activity:customer:" + customer.getId(),
                        "stale_activity", "长期无活动", "customer", customer.getId(), customer.getOwnerUserId(),
                        "lastActivityAt", "客户超过 60 天无站内活动", "分配负责人补充跟进", actorUserId));
            }
        }
    }

    private CrmDataQualityTask task(Long tenantId, String taskKey, String issueType, String issueLabel,
                                    String objectType, Long objectId, Long ownerUserId, String fieldCode,
                                    String summary, String action, Long actorUserId) {
        return new CrmDataQualityTask(null, tenantId, taskKey, issueType, issueLabel, objectType, objectId,
                ownerUserId, fieldCode, summary, action, "pending", "manual_scan", null, null, actorUserId);
    }

    private Set<String> existingTaskKeys(Long tenantId) {
        Set<String> keys = new HashSet<>();
        List<CrmDataQualityTask> rows = requireTaskMapper().selectList(new QueryWrapper<CrmDataQualityTask>()
                .eq("tenant_id", tenantId));
        if (rows != null) {
            for (CrmDataQualityTask row : rows) {
                if (row != null && row.getTaskKey() != null) {
                    keys.add(row.getTaskKey());
                }
            }
        }
        return keys;
    }

    private List<Lead> currentLeads(Long tenantId) {
        return filterTenant(requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId)), tenantId);
    }

    private List<Customer> currentCustomers(Long tenantId) {
        return filterTenant(requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId)), tenantId);
    }

    private List<Contact> currentContacts(Long tenantId) {
        return filterTenant(requireContactMapper().selectList(new QueryWrapper<Contact>().eq("tenant_id", tenantId)), tenantId);
    }

    private List<Opportunity> currentOpportunities(Long tenantId) {
        return filterTenant(requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId)), tenantId);
    }

    private List<CrmActivity> currentActivities(Long tenantId) {
        return filterTenant(requireActivityMapper().selectList(new QueryWrapper<CrmActivity>().eq("tenant_id", tenantId)), tenantId);
    }

    private <T> List<T> filterTenant(List<T> rows, Long tenantId) {
        List<T> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (T row : rows) {
            Long rowTenantId = tenantIdOf(row);
            if (tenantId.equals(rowTenantId)) {
                result.add(row);
            }
        }
        return result;
    }

    private Long tenantIdOf(Object row) {
        if (row instanceof Lead) return ((Lead) row).getTenantId();
        if (row instanceof Customer) return ((Customer) row).getTenantId();
        if (row instanceof Contact) return ((Contact) row).getTenantId();
        if (row instanceof Opportunity) return ((Opportunity) row).getTenantId();
        if (row instanceof CrmActivity) return ((CrmActivity) row).getTenantId();
        return null;
    }

    private String normalize(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private LeadMapper requireLeadMapper() { return require(leadMapperProvider, "线索组件不可用"); }
    private CustomerMapper requireCustomerMapper() { return require(customerMapperProvider, "客户组件不可用"); }
    private ContactMapper requireContactMapper() { return require(contactMapperProvider, "联系人组件不可用"); }
    private OpportunityMapper requireOpportunityMapper() { return require(opportunityMapperProvider, "商机组件不可用"); }
    private CrmActivityMapper requireActivityMapper() { return require(activityMapperProvider, "活动组件不可用"); }
    private CrmDataQualityTaskMapper requireTaskMapper() { return require(taskMapperProvider, "数据质量任务组件不可用"); }

    private <T> T require(ObjectProvider<T> provider, String message) {
        T value = provider == null ? null : provider.getIfAvailable();
        if (value == null) {
            throw new IllegalStateException(message);
        }
        return value;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
