package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户全局搜索服务，按关键词搜索 CRM 高频对象并按当前角色数据范围收敛。
 */
@Service
public class TenantGlobalSearchService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;

    /**
     * 注入全局搜索依赖，合同和报价 Mapper 缺失时不影响基础 CRM 搜索。
     */
    @Autowired
    public TenantGlobalSearchService(ObjectProvider<LeadMapper> leadMapperProvider,
                                     ObjectProvider<CustomerMapper> customerMapperProvider,
                                     ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                     ObjectProvider<ContractMapper> contractMapperProvider,
                                     ObjectProvider<QuoteMapper> quoteMapperProvider,
                                     ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 执行租户全局搜索，普通成员仅返回本人负责的线索、客户和商机。
     */
    public Map<String, Object> search(Long tenantId, Long currentUserId, String roleCode, String keyword) {
        String normalizedKeyword = normalizeKeyword(keyword);
        Long ownerScope = canReadAllCrm(roleCode) ? null : currentUserId;
        List<Map<String, Object>> results = new ArrayList<>();
        int leadCount = appendLeads(results, tenantId, ownerScope, normalizedKeyword);
        int customerCount = appendCustomers(results, tenantId, ownerScope, normalizedKeyword);
        int opportunityCount = appendOpportunities(results, tenantId, ownerScope, normalizedKeyword);
        return row("keyword", normalizedKeyword, "results", results,
                "leadCount", leadCount, "customerCount", customerCount,
                "opportunityCount", opportunityCount, "contractCount", 0, "quoteCount", 0);
    }

    private int appendLeads(List<Map<String, Object>> results, Long tenantId, Long ownerScope, String keyword) {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0;
        }
        int count = 0;
        for (Lead lead : mapper.selectList(tenantScope(tenantId).leadQuery().like("name", keyword).last("limit 10"))) {
            if (lead != null && tenantId.equals(lead.getTenantId()) && ownerMatches(ownerScope, lead.getOwnerUserId())
                    && contains(lead.getName(), keyword)) {
                results.add(row("type", "lead", "id", lead.getId(), "title", lead.getName(),
                        "path", "/tenant/crm/leads", "ownerUserId", lead.getOwnerUserId()));
                count++;
            }
        }
        return count;
    }

    private int appendCustomers(List<Map<String, Object>> results, Long tenantId, Long ownerScope, String keyword) {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0;
        }
        int count = 0;
        for (Customer customer : mapper.selectList(tenantScope(tenantId).customerQuery().like("name", keyword).last("limit 10"))) {
            if (customer != null && tenantId.equals(customer.getTenantId())
                    && ownerMatches(ownerScope, customer.getOwnerUserId()) && contains(customer.getName(), keyword)) {
                results.add(row("type", "customer", "id", customer.getId(), "title", customer.getName(),
                        "path", "/tenant/crm/customers", "ownerUserId", customer.getOwnerUserId()));
                count++;
            }
        }
        return count;
    }

    private int appendOpportunities(List<Map<String, Object>> results, Long tenantId, Long ownerScope, String keyword) {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0;
        }
        int count = 0;
        for (Opportunity opportunity : mapper.selectList(tenantScope(tenantId).opportunityQuery().like("name", keyword).last("limit 10"))) {
            if (opportunity != null && tenantId.equals(opportunity.getTenantId())
                    && ownerMatches(ownerScope, opportunity.getOwnerUserId()) && contains(opportunity.getName(), keyword)) {
                results.add(row("type", "opportunity", "id", opportunity.getId(), "title", opportunity.getName(),
                        "path", "/tenant/crm/opportunities", "ownerUserId", opportunity.getOwnerUserId()));
                count++;
            }
        }
        return count;
    }

    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    private boolean ownerMatches(Long ownerScope, Long ownerUserId) {
        return ownerScope == null || ownerScope.equals(ownerUserId);
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            throw new IllegalArgumentException("搜索关键词不能为空");
        }
        return keyword.trim();
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
