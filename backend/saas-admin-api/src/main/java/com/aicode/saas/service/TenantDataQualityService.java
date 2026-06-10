package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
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
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private TenantDataQualityScanService tenantDataQualityScanService;

    /**
     * 注入数据质量读模型依赖，所有指标都按当前租户和角色范围二次过滤。
     */
    @Autowired
    public TenantDataQualityService(ObjectProvider<LeadMapper> leadMapperProvider,
                                    ObjectProvider<CustomerMapper> customerMapperProvider,
                                    ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                    ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                    ObjectProvider<ContactMapper> contactMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
    }

    /**
     * 注入数据质量扫描服务，生成治理任务时由扫描服务落库统一任务。
     */
    @Autowired(required = false)
    public void setTenantDataQualityScanService(TenantDataQualityScanService tenantDataQualityScanService) {
        this.tenantDataQualityScanService = tenantDataQualityScanService;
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
        if (tenantDataQualityScanService != null) {
            return tenantDataQualityScanService.scan(tenantId, currentUserId, roleCode);
        }
        Map<String, Object> dashboard = tenantDataQualityDashboard(tenantId, currentUserId, roleCode);
        int createdCount = intValue(dashboard.get("duplicateLeadGroupCount"))
                + intValue(dashboard.get("duplicateCustomerGroupCount"))
                + intValue(dashboard.get("noContactCustomerCount"))
                + intValue(dashboard.get("staleCustomerCount"))
                + intValue(dashboard.get("noNextFollowOpportunityCount"));
        return row("createdCount", createdCount, "dashboard", dashboard);
    }

    /**
     * 检测客户、联系人和线索重复候选，只输出治理建议和影响范围，不执行自动合并。
     */
    public Map<String, Object> detectDuplicateRecords(Long tenantId) {
        requirePositive(tenantId, "租户ID不能为空");
        List<Customer> customers = currentTenantCustomers(tenantId);
        List<Contact> contacts = currentTenantContacts(tenantId);
        List<Lead> leads = currentTenantLeads(tenantId);
        Map<Long, Contact> primaryContacts = primaryContactsByCustomerId(contacts);
        List<Map<String, Object>> groups = new ArrayList<>();
        groups.addAll(customerDuplicateGroups(customers, primaryContacts));
        groups.addAll(contactDuplicateGroups(contacts));
        groups.addAll(leadDuplicateGroups(leads));
        return row("tenantId", tenantId,
                "detectionOnly", true,
                "autoMerged", false,
                "duplicateGroupCount", groups.size(),
                "duplicateCandidateCount", duplicateCandidateCount(groups),
                "groups", groups);
    }

    /**
     * 构造客户重复候选组，客户手机号和邮箱来自主联系人，避免非主联系人弱匹配造成误判。
     */
    private List<Map<String, Object>> customerDuplicateGroups(List<Customer> customers,
                                                              Map<Long, Contact> primaryContacts) {
        List<Map<String, Object>> groups = new ArrayList<>();
        groups.addAll(customerDuplicateGroupsByValue(customers, primaryContacts, "name"));
        groups.addAll(customerDuplicateGroupsByValue(customers, primaryContacts, "phone"));
        groups.addAll(customerDuplicateGroupsByValue(customers, primaryContacts, "email"));
        return groups;
    }

    /**
     * 按指定客户重复维度分组，输出候选客户和人工治理建议。
     */
    private List<Map<String, Object>> customerDuplicateGroupsByValue(List<Customer> customers,
                                                                     Map<Long, Contact> primaryContacts,
                                                                     String duplicateType) {
        Map<String, List<Customer>> grouped = new LinkedHashMap<>();
        for (Customer customer : customers) {
            String value = customerDuplicateValue(customer, primaryContacts.get(customer.getId()), duplicateType);
            if (value == null) {
                continue;
            }
            grouped.computeIfAbsent(value, key -> new ArrayList<Customer>()).add(customer);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (Map.Entry<String, List<Customer>> entry : grouped.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            groups.add(duplicateGroup("customer", duplicateType, entry.getKey(),
                    customerDuplicateReason(duplicateType), "人工确认后合并客户或标记为非重复",
                    customerCandidateRows(entry.getValue(), primaryContacts)));
        }
        return groups;
    }

    /**
     * 构造同一客户内联系人重复候选组，跨客户相同手机号或邮箱不视作联系人重复。
     */
    private List<Map<String, Object>> contactDuplicateGroups(List<Contact> contacts) {
        List<Map<String, Object>> groups = new ArrayList<>();
        groups.addAll(contactDuplicateGroupsByValue(contacts, "name"));
        groups.addAll(contactDuplicateGroupsByValue(contacts, "phone"));
        groups.addAll(contactDuplicateGroupsByValue(contacts, "email"));
        return groups;
    }

    /**
     * 按联系人字段分组，分组键包含 customerId 以保证只在同一客户内比较。
     */
    private List<Map<String, Object>> contactDuplicateGroupsByValue(List<Contact> contacts, String duplicateType) {
        Map<String, List<Contact>> grouped = new LinkedHashMap<>();
        for (Contact contact : contacts) {
            if (contact.getCustomerId() == null) {
                continue;
            }
            String value = contactDuplicateValue(contact, duplicateType);
            if (value == null) {
                continue;
            }
            grouped.computeIfAbsent(contact.getCustomerId() + ":" + value, key -> new ArrayList<Contact>()).add(contact);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (Map.Entry<String, List<Contact>> entry : grouped.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            groups.add(duplicateGroup("contact", duplicateType, entry.getKey(),
                    contactDuplicateReason(duplicateType), "人工确认后合并联系人或标记为非重复",
                    contactCandidateRows(entry.getValue())));
        }
        return groups;
    }

    /**
     * 构造线索重复候选组，覆盖线索名称、手机号和邮箱。
     */
    private List<Map<String, Object>> leadDuplicateGroups(List<Lead> leads) {
        List<Map<String, Object>> groups = new ArrayList<>();
        groups.addAll(leadDuplicateGroupsByValue(leads, "name"));
        groups.addAll(leadDuplicateGroupsByValue(leads, "phone"));
        groups.addAll(leadDuplicateGroupsByValue(leads, "email"));
        return groups;
    }

    /**
     * 按线索字段分组，输出候选线索和人工治理建议。
     */
    private List<Map<String, Object>> leadDuplicateGroupsByValue(List<Lead> leads, String duplicateType) {
        Map<String, List<Lead>> grouped = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String value = leadDuplicateValue(lead, duplicateType);
            if (value == null) {
                continue;
            }
            grouped.computeIfAbsent(value, key -> new ArrayList<Lead>()).add(lead);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (Map.Entry<String, List<Lead>> entry : grouped.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            groups.add(duplicateGroup("lead", duplicateType, entry.getKey(),
                    leadDuplicateReason(duplicateType), "人工确认后合并线索或标记为非重复",
                    leadCandidateRows(entry.getValue())));
        }
        return groups;
    }

    /**
     * 构造统一重复候选组，保留检测-only标记，避免调用方误以为已自动处理。
     */
    private Map<String, Object> duplicateGroup(String objectType, String duplicateType, String duplicateKey,
                                               String reason, String suggestion,
                                               List<Map<String, Object>> candidates) {
        return row("objectType", objectType,
                "duplicateType", duplicateType,
                "duplicateKey", duplicateKey,
                "reason", reason,
                "suggestion", suggestion,
                "impactScope", objectType + ":" + candidates.size(),
                "detectionOnly", true,
                "autoMerged", false,
                "candidates", candidates);
    }

    /**
     * 统计所有重复候选条数，用于导入后治理工作量估算。
     */
    @SuppressWarnings("unchecked")
    private int duplicateCandidateCount(List<Map<String, Object>> groups) {
        int count = 0;
        for (Map<String, Object> group : groups) {
            Object candidates = group.get("candidates");
            if (candidates instanceof List) {
                count += ((List<Map<String, Object>>) candidates).size();
            }
        }
        return count;
    }

    /**
     * 当前租户客户列表，Mapper 返回异常租户数据时再次过滤，避免跨租户比较。
     */
    private List<Customer> currentTenantCustomers(Long tenantId) {
        List<Customer> rows = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        List<Customer> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (Customer row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())) {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 当前租户联系人列表，重复治理不得跨租户比较联系人。
     */
    private List<Contact> currentTenantContacts(Long tenantId) {
        List<Contact> rows = requireContactMapper().selectList(new QueryWrapper<Contact>().eq("tenant_id", tenantId));
        List<Contact> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (Contact row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())) {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 当前租户线索列表，线索重复检测不跨租户读取候选。
     */
    private List<Lead> currentTenantLeads(Long tenantId) {
        List<Lead> rows = requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
        List<Lead> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (Lead row : rows) {
            if (row != null && tenantId.equals(row.getTenantId())) {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 建立客户主联系人索引，用于客户手机号和邮箱重复判断。
     */
    private Map<Long, Contact> primaryContactsByCustomerId(List<Contact> contacts) {
        Map<Long, Contact> result = new LinkedHashMap<>();
        for (Contact contact : contacts) {
            if (contact.getCustomerId() != null && Boolean.TRUE.equals(contact.getPrimaryContact())) {
                result.put(contact.getCustomerId(), contact);
            }
        }
        return result;
    }

    /**
     * 读取客户重复维度值。
     */
    private String customerDuplicateValue(Customer customer, Contact primaryContact, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return primaryContact == null ? null : normalizePhone(primaryContact.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return primaryContact == null ? null : normalizeEmail(primaryContact.getEmail());
        }
        return normalizeText(customer.getName());
    }

    /**
     * 读取联系人重复维度值。
     */
    private String contactDuplicateValue(Contact contact, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return normalizePhone(contact.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return normalizeEmail(contact.getEmail());
        }
        return normalizeText(contact.getName());
    }

    /**
     * 读取线索重复维度值。
     */
    private String leadDuplicateValue(Lead lead, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return normalizePhone(lead.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return normalizeEmail(lead.getEmail());
        }
        return normalizeText(lead.getName());
    }

    /**
     * 构造客户候选行，只返回治理需要的低敏字段。
     */
    private List<Map<String, Object>> customerCandidateRows(List<Customer> customers,
                                                            Map<Long, Contact> primaryContacts) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            Contact contact = primaryContacts.get(customer.getId());
            rows.add(row("id", customer.getId(),
                    "customerNo", customer.getCustomerNo(),
                    "name", customer.getName(),
                    "ownerUserId", customer.getOwnerUserId(),
                    "phone", contact == null ? null : contact.getPhone(),
                    "email", contact == null ? null : contact.getEmail()));
        }
        return rows;
    }

    /**
     * 构造联系人候选行。
     */
    private List<Map<String, Object>> contactCandidateRows(List<Contact> contacts) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Contact contact : contacts) {
            rows.add(row("id", contact.getId(),
                    "customerId", contact.getCustomerId(),
                    "name", contact.getName(),
                    "phone", contact.getPhone(),
                    "email", contact.getEmail(),
                    "primaryContact", contact.getPrimaryContact()));
        }
        return rows;
    }

    /**
     * 构造线索候选行。
     */
    private List<Map<String, Object>> leadCandidateRows(List<Lead> leads) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Lead lead : leads) {
            rows.add(row("id", lead.getId(),
                    "name", lead.getName(),
                    "company", lead.getCompany(),
                    "phone", lead.getPhone(),
                    "email", lead.getEmail(),
                    "ownerUserId", lead.getOwnerUserId(),
                    "status", lead.getStatus()));
        }
        return rows;
    }

    /**
     * 返回客户重复原因文案。
     */
    private String customerDuplicateReason(String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return "客户主联系人手机号重复";
        }
        if ("email".equals(duplicateType)) {
            return "客户主联系人邮箱重复";
        }
        return "客户名称重复";
    }

    /**
     * 返回联系人重复原因文案。
     */
    private String contactDuplicateReason(String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return "同一客户下联系人手机号重复";
        }
        if ("email".equals(duplicateType)) {
            return "同一客户下联系人邮箱重复";
        }
        return "同一客户下联系人姓名重复";
    }

    /**
     * 返回线索重复原因文案。
     */
    private String leadDuplicateReason(String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return "线索手机号重复";
        }
        if ("email".equals(duplicateType)) {
            return "线索邮箱重复";
        }
        return "线索名称重复";
    }

    /**
     * 标准化普通文本重复键，去首尾空白后统一小写。
     */
    private String normalizeText(String value) {
        String text = optionalString(value);
        return text == null ? null : text.toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * 标准化手机号重复键，去除常见分隔符。
     */
    private String normalizePhone(String value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        String phone = text.replaceAll("[\\s\\-()（）]", "");
        return phone.isEmpty() ? null : phone;
    }

    /**
     * 标准化邮箱重复键，邮箱比较不区分大小写。
     */
    private String normalizeEmail(String value) {
        String text = optionalString(value);
        return text == null ? null : text.toLowerCase(java.util.Locale.ROOT);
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

    /**
     * 获取联系人 Mapper，重复检测必须读取当前租户联系人候选。
     */
    private ContactMapper requireContactMapper() {
        ContactMapper mapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("联系人数据源不可用");
        }
        return mapper;
    }

    /**
     * 校验正整数参数，租户编号缺失时不能执行重复治理。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
