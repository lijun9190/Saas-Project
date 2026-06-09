package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.HandoverBatchMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.HandoverBatch;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.crm.model.Ticket;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 租户 CRM 对象选择器服务，统一按登录态租户和角色数据范围输出可选择业务对象。
 */
@Service
public class TenantCrmSelectorService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<TenantImportJobMapper> importJobMapperProvider;
    private final ObjectProvider<HandoverBatchMapper> handoverBatchMapperProvider;
    private final ObjectProvider<CrmDataScopeResolver> dataScopeResolverProvider;

    /**
     * 注入 CRM 对象 Mapper 和数据范围解析器，选择器查询不接受前端传入的租户编号。
     */
    @Autowired
    public TenantCrmSelectorService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                    ObjectProvider<LeadMapper> leadMapperProvider,
                                    ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                    ObjectProvider<ContractMapper> contractMapperProvider,
                                    ObjectProvider<TicketMapper> ticketMapperProvider,
                                    ObjectProvider<QuoteMapper> quoteMapperProvider,
                                    ObjectProvider<TenantImportJobMapper> importJobMapperProvider,
                                    ObjectProvider<HandoverBatchMapper> handoverBatchMapperProvider,
                                    ObjectProvider<CrmDataScopeResolver> dataScopeResolverProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.importJobMapperProvider = importJobMapperProvider;
        this.handoverBatchMapperProvider = handoverBatchMapperProvider;
        this.dataScopeResolverProvider = dataScopeResolverProvider;
    }

    /**
     * 查询指定 CRM 对象类型的选择器选项，所有筛选都会先收敛到当前用户可读负责人范围内。
     */
    public List<Map<String, Object>> selectableOptions(Long tenantId, Long currentUserId, String roleCode,
                                                       String objectType, Map<String, Object> params) {
        String normalizedType = normalizeObjectType(objectType);
        Long requestedOwnerUserId = optionalLong(param(params, "ownerUserId"));
        List<Long> ownerUserIds = readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        if ("customer".equals(normalizedType)) {
            return customerOptions(tenantId, ownerUserIds, params);
        }
        if ("lead".equals(normalizedType)) {
            return leadOptions(tenantId, ownerUserIds, params);
        }
        if ("opportunity".equals(normalizedType)) {
            return opportunityOptions(tenantId, ownerUserIds, params);
        }
        if ("contract".equals(normalizedType)) {
            return contractOptions(tenantId, ownerUserIds, params);
        }
        if ("ticket".equals(normalizedType)) {
            return ticketOptions(tenantId, ownerUserIds, params);
        }
        if ("quote".equals(normalizedType)) {
            return quoteOptions(tenantId, ownerUserIds, params);
        }
        if ("import_job".equals(normalizedType)) {
            return importJobOptions(tenantId, ownerUserIds, params);
        }
        if ("handoff".equals(normalizedType)) {
            return handoffOptions(tenantId, ownerUserIds, params);
        }
        throw new IllegalArgumentException("不支持的 CRM 选择对象类型");
    }

    /**
     * 查询客户选项，客户负责人必须落在当前角色可读范围内。
     */
    private List<Map<String, Object>> customerOptions(Long tenantId, List<Long> ownerUserIds,
                                                      Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (Customer customer : safeList(customerMapper().selectList(ownerScopedQuery(
                new QueryWrapper<Customer>().eq("tenant_id", tenantId).orderByDesc("created_at"), ownerUserIds)))) {
            if (customer == null || !tenantId.equals(customer.getTenantId()) || !canReadOwner(ownerUserIds, customer.getOwnerUserId())) {
                continue;
            }
            if (!matchesKeyword(keyword, customer.getName(), customer.getCustomerNo(), customer.getContactName())) {
                continue;
            }
            if (!matchesStatus(status, firstText(customer.getLifecycleStage(), customer.getHealthStatus(), "active"))) {
                continue;
            }
            options.add(option(customer.getId(), customer.getName(),
                    firstText(customer.getCustomerNo(), customer.getContactName(), "负责人：" + customer.getOwnerUserId()),
                    "customer", firstText(customer.getLifecycleStage(), customer.getHealthStatus(), "active")));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询线索选项，未转化和已转化线索都按负责人数据范围过滤。
     */
    private List<Map<String, Object>> leadOptions(Long tenantId, List<Long> ownerUserIds,
                                                  Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (Lead lead : safeList(leadMapper().selectList(ownerScopedQuery(
                new QueryWrapper<Lead>().eq("tenant_id", tenantId).orderByDesc("created_at"), ownerUserIds)))) {
            if (lead == null || !tenantId.equals(lead.getTenantId()) || !canReadOwner(ownerUserIds, lead.getOwnerUserId())) {
                continue;
            }
            if (!matchesKeyword(keyword, lead.getName(), lead.getCompany(), lead.getSource())) {
                continue;
            }
            if (!matchesStatus(status, lead.getStatus())) {
                continue;
            }
            options.add(option(lead.getId(), lead.getName(),
                    firstText(lead.getCompany(), lead.getSource(), "负责人：" + lead.getOwnerUserId()),
                    "lead", lead.getStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询商机选项，支持按客户、状态和关键词在可见负责人集合内继续收窄。
     */
    private List<Map<String, Object>> opportunityOptions(Long tenantId, List<Long> ownerUserIds,
                                                         Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        Long customerId = optionalLong(param(params, "customerId"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (Opportunity opportunity : visibleOpportunities(tenantId, ownerUserIds)) {
            if (opportunity == null || !tenantId.equals(opportunity.getTenantId())
                    || !canReadOwner(ownerUserIds, opportunity.getOwnerUserId())) {
                continue;
            }
            if (customerId != null && !customerId.equals(opportunity.getCustomerId())) {
                continue;
            }
            if (!matchesKeyword(keyword, opportunity.getName(), opportunity.getStage(), opportunity.getSource())) {
                continue;
            }
            if (!matchesStatus(status, opportunity.getStatus())) {
                continue;
            }
            options.add(option(opportunity.getId(), opportunity.getName(),
                    "客户：" + opportunity.getCustomerId() + " | 阶段：" + firstText(opportunity.getStage(), "-"),
                    "opportunity", opportunity.getStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询合同选项，合同负责人继承数据范围，客户和状态筛选继续由服务端执行。
     */
    private List<Map<String, Object>> contractOptions(Long tenantId, List<Long> ownerUserIds,
                                                      Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        Long customerId = optionalLong(param(params, "customerId"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (Contract contract : safeList(contractMapper().selectList(ownerScopedQuery(
                new QueryWrapper<Contract>().eq("tenant_id", tenantId).orderByDesc("created_at"), ownerUserIds)))) {
            if (contract == null || !tenantId.equals(contract.getTenantId())
                    || !canReadOwner(ownerUserIds, contract.getOwnerUserId())) {
                continue;
            }
            if (customerId != null && !customerId.equals(contract.getCustomerId())) {
                continue;
            }
            if (!matchesKeyword(keyword, contract.getContractName(), contract.getContractNo(), contract.getContractType())) {
                continue;
            }
            if (!matchesStatus(status, contract.getContractStatus())) {
                continue;
            }
            options.add(option(contract.getId(), contract.getContractName(),
                    firstText(contract.getContractNo(), "客户：" + contract.getCustomerId()),
                    "contract", contract.getContractStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询工单选项，客服工单按负责人和客户筛选避免跨团队读取。
     */
    private List<Map<String, Object>> ticketOptions(Long tenantId, List<Long> ownerUserIds,
                                                    Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        Long customerId = optionalLong(param(params, "customerId"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (Ticket ticket : safeList(ticketMapper().selectList(ownerScopedQuery(
                new QueryWrapper<Ticket>().eq("tenant_id", tenantId).orderByDesc("created_at"), ownerUserIds)))) {
            if (ticket == null || !tenantId.equals(ticket.getTenantId()) || !canReadOwner(ownerUserIds, ticket.getOwnerUserId())) {
                continue;
            }
            if (customerId != null && !customerId.equals(ticket.getCustomerId())) {
                continue;
            }
            if (!matchesKeyword(keyword, ticket.getTitle(), ticket.getTicketNo(), ticket.getIssueType())) {
                continue;
            }
            if (!matchesStatus(status, ticket.getTicketStatus())) {
                continue;
            }
            options.add(option(ticket.getId(), ticket.getTitle(),
                    firstText(ticket.getTicketNo(), "客户：" + ticket.getCustomerId()),
                    "ticket", ticket.getTicketStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询报价选项，优先按关联商机负责人判断可见性，缺少商机时按创建人兜底。
     */
    private List<Map<String, Object>> quoteOptions(Long tenantId, List<Long> ownerUserIds,
                                                   Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        Long customerId = optionalLong(param(params, "customerId"));
        int limit = limitValue(param(params, "limit"));
        Map<Long, Opportunity> tenantOpportunities = tenantOpportunityMap(tenantId);
        List<Map<String, Object>> options = new ArrayList<>();
        for (Quote quote : safeList(quoteMapper().selectList(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .orderByDesc("created_at")))) {
            if (quote == null || !tenantId.equals(quote.getTenantId())) {
                continue;
            }
            Opportunity opportunity = tenantOpportunities.get(quote.getOpportunityId());
            if (!canReadQuote(ownerUserIds, quote, opportunity)) {
                continue;
            }
            if (customerId != null && (opportunity == null || !customerId.equals(opportunity.getCustomerId()))) {
                continue;
            }
            if (!matchesKeyword(keyword, quote.getQuoteName(), quote.getQuoteNo())) {
                continue;
            }
            if (!matchesStatus(status, quote.getQuoteStatus())) {
                continue;
            }
            options.add(option(quote.getId(), quote.getQuoteName(),
                    firstText(quote.getQuoteNo(), "商机：" + quote.getOpportunityId()),
                    "quote", quote.getQuoteStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询导入任务选项，导入批次按创建人范围过滤并只展示文件名摘要。
     */
    private List<Map<String, Object>> importJobOptions(Long tenantId, List<Long> ownerUserIds,
                                                       Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (TenantImportJob job : safeList(importJobMapper().selectList(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId)
                .orderByDesc("created_at")))) {
            if (job == null || !tenantId.equals(job.getTenantId()) || !canReadOwner(ownerUserIds, job.getCreatedByUserId())) {
                continue;
            }
            if (!matchesKeyword(keyword, job.getFileName(), job.getObjectType(), job.getStatus())) {
                continue;
            }
            if (!matchesStatus(status, job.getStatus())) {
                continue;
            }
            options.add(option(job.getId(), firstText(job.getFileName(), job.getObjectType() + "导入任务"),
                    "对象：" + firstText(job.getObjectType(), "-") + " | 创建人：" + job.getCreatedByUserId(),
                    "import_job", job.getStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 查询交接批次选项，当前用户只能选择自己数据范围内相关负责人或操作者的批次。
     */
    private List<Map<String, Object>> handoffOptions(Long tenantId, List<Long> ownerUserIds,
                                                     Map<String, Object> params) {
        String keyword = optionalString(param(params, "keyword"));
        String status = optionalString(param(params, "status"));
        int limit = limitValue(param(params, "limit"));
        List<Map<String, Object>> options = new ArrayList<>();
        for (HandoverBatch handoff : safeList(handoverBatchMapper().selectList(new QueryWrapper<HandoverBatch>()
                .eq("tenant_id", tenantId)
                .orderByDesc("created_at")))) {
            if (handoff == null || !tenantId.equals(handoff.getTenantId()) || !canReadHandoff(ownerUserIds, handoff)) {
                continue;
            }
            if (!matchesKeyword(keyword, String.valueOf(handoff.getId()), handoff.getReason(),
                    String.valueOf(handoff.getFromOwnerUserId()), String.valueOf(handoff.getToOwnerUserId()))) {
                continue;
            }
            if (!matchesStatus(status, handoff.getStatus())) {
                continue;
            }
            options.add(option(handoff.getId(), "交接批次 #" + handoff.getId(),
                    handoff.getFromOwnerUserId() + " -> " + handoff.getToOwnerUserId()
                            + " | 客户：" + nullToZero(handoff.getCustomerCount()),
                    "handoff", handoff.getStatus()));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
    }

    /**
     * 读取服务端可信的负责人可读范围，缺少数据范围组件时普通角色只允许本人。
     */
    private List<Long> readableOwnerUserIds(Long tenantId, Long currentUserId, String roleCode,
                                            Long requestedOwnerUserId) {
        CrmDataScopeResolver resolver = dataScopeResolverProvider == null ? null : dataScopeResolverProvider.getIfAvailable();
        if (resolver != null) {
            return resolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        }
        if (roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)) {
            return requestedOwnerUserId == null ? null : singleton(requestedOwnerUserId);
        }
        if (requestedOwnerUserId == null || requestedOwnerUserId.equals(currentUserId)) {
            return singleton(currentUserId);
        }
        return new ArrayList<>();
    }

    /**
     * 查询可见商机列表，报价选择器会复用该集合判断报价是否在当前数据范围内。
     */
    private List<Opportunity> visibleOpportunities(Long tenantId, List<Long> ownerUserIds) {
        return safeList(opportunityMapper().selectList(ownerScopedQuery(
                new QueryWrapper<Opportunity>().eq("tenant_id", tenantId).orderByDesc("created_at"), ownerUserIds)));
    }

    /**
     * 构建当前租户商机索引，报价权限必须先找到关联商机再按商机负责人判断。
     */
    private Map<Long, Opportunity> tenantOpportunityMap(Long tenantId) {
        Map<Long, Opportunity> map = new HashMap<>();
        for (Opportunity opportunity : safeList(opportunityMapper().selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)))) {
            if (opportunity != null && tenantId.equals(opportunity.getTenantId())) {
                map.put(opportunity.getId(), opportunity);
            }
        }
        return map;
    }

    /**
     * 给含 owner_user_id 的查询追加负责人范围，空集合用 1=0 表示不可读任何对象。
     */
    private <T> QueryWrapper<T> ownerScopedQuery(QueryWrapper<T> query, List<Long> ownerUserIds) {
        if (ownerUserIds == null) {
            return query;
        }
        if (ownerUserIds.isEmpty()) {
            return query.apply("1 = 0");
        }
        if (ownerUserIds.size() == 1) {
            return query.eq("owner_user_id", ownerUserIds.get(0));
        }
        return query.in("owner_user_id", ownerUserIds);
    }

    private boolean canReadOwner(List<Long> ownerUserIds, Long ownerUserId) {
        if (ownerUserIds == null) {
            return true;
        }
        return ownerUserId != null && ownerUserIds.contains(ownerUserId);
    }

    private boolean canReadQuote(List<Long> ownerUserIds, Quote quote, Opportunity opportunity) {
        if (ownerUserIds == null) {
            return true;
        }
        if (opportunity != null) {
            return canReadOwner(ownerUserIds, opportunity.getOwnerUserId());
        }
        if (quote.getOpportunityId() != null) {
            return false;
        }
        return canReadOwner(ownerUserIds, quote.getCreatedByUserId());
    }

    private boolean canReadHandoff(List<Long> ownerUserIds, HandoverBatch handoff) {
        if (ownerUserIds == null) {
            return true;
        }
        return canReadOwner(ownerUserIds, handoff.getFromOwnerUserId())
                || canReadOwner(ownerUserIds, handoff.getToOwnerUserId())
                || canReadOwner(ownerUserIds, handoff.getActorUserId());
    }

    private String normalizeObjectType(String objectType) {
        String normalized = optionalString(objectType);
        if (normalized == null) {
            throw new IllegalArgumentException("CRM 选择对象类型不能为空");
        }
        normalized = normalized.toLowerCase(Locale.ROOT);
        if ("import-job".equals(normalized)) {
            return "import_job";
        }
        if ("handover".equals(normalized)) {
            return "handoff";
        }
        if ("customer".equals(normalized) || "lead".equals(normalized) || "opportunity".equals(normalized)
                || "contract".equals(normalized) || "ticket".equals(normalized) || "quote".equals(normalized)
                || "import_job".equals(normalized) || "handoff".equals(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("不支持的 CRM 选择对象类型");
    }

    private boolean matchesKeyword(String keyword, String... values) {
        if (keyword == null) {
            return true;
        }
        String normalizedKeyword = keyword.toLowerCase(Locale.ROOT);
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesStatus(String expectedStatus, String actualStatus) {
        return expectedStatus == null || expectedStatus.equals(actualStatus);
    }

    private Map<String, Object> option(Long id, String label, String subtitle, String objectType, String status) {
        return row("id", id,
                "label", firstText(label, "对象-" + id),
                "subtitle", firstText(subtitle, ""),
                "objectType", objectType,
                "status", firstText(status, ""));
    }

    private <T> List<T> safeList(List<T> rows) {
        return rows == null ? new ArrayList<T>() : rows;
    }

    private Object param(Map<String, Object> params, String key) {
        return params == null ? null : params.get(key);
    }

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private int limitValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 20;
        }
        int limit = value instanceof Number ? ((Number) value).intValue()
                : Integer.parseInt(String.valueOf(value).trim());
        if (limit < 1) {
            return 20;
        }
        return Math.min(limit, 50);
    }

    private String firstText(Object... values) {
        for (Object value : values) {
            String text = optionalString(value);
            if (text != null) {
                return text;
            }
        }
        return "";
    }

    private int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private List<Long> singleton(Long value) {
        List<Long> values = new ArrayList<>();
        if (value != null) {
            values.add(value);
        }
        return values;
    }

    private CustomerMapper customerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户选择组件不可用");
        }
        return mapper;
    }

    private LeadMapper leadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索选择组件不可用");
        }
        return mapper;
    }

    private OpportunityMapper opportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机选择组件不可用");
        }
        return mapper;
    }

    private ContractMapper contractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同选择组件不可用");
        }
        return mapper;
    }

    private TicketMapper ticketMapper() {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("工单选择组件不可用");
        }
        return mapper;
    }

    private QuoteMapper quoteMapper() {
        QuoteMapper mapper = quoteMapperProvider == null ? null : quoteMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报价选择组件不可用");
        }
        return mapper;
    }

    private TenantImportJobMapper importJobMapper() {
        TenantImportJobMapper mapper = importJobMapperProvider == null ? null : importJobMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入任务选择组件不可用");
        }
        return mapper;
    }

    private HandoverBatchMapper handoverBatchMapper() {
        HandoverBatchMapper mapper = handoverBatchMapperProvider == null
                ? null : handoverBatchMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("交接批次选择组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
