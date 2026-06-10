package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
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
 * 租户来源转化报表服务，按线索来源串联客户、商机和赢单结果。
 */
@Service
public class TenantSourceConversionReportService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;

    /**
     * 注入来源转化报表依赖，所有统计都按租户和当前用户可见范围二次过滤。
     */
    @Autowired
    public TenantSourceConversionReportService(ObjectProvider<LeadMapper> leadMapperProvider,
                                               ObjectProvider<CustomerMapper> customerMapperProvider,
                                               ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 查询来源转化报表，普通成员限定本人，owner/admin 查看全租户来源表现。
     */
    public List<Map<String, Object>> tenantSourceConversionReport(Long tenantId, Long currentUserId, String roleCode) {
        Long ownerScope = effectiveOwnerScope(currentUserId, roleCode);
        List<Lead> leads = requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId));
        Map<Long, String> customerSources = customerSources(leads, customers, tenantId, ownerScope);
        Map<String, long[]> rows = new LinkedHashMap<>();
        for (Lead lead : leads) {
            if (!isCurrentLead(lead, tenantId, ownerScope)) {
                continue;
            }
            counters(rows, sourceName(lead.getSource()))[0]++;
        }
        for (Customer customer : customers) {
            if (customerSources.containsKey(customer.getId())) {
                counters(rows, customerSources.get(customer.getId()))[1]++;
            }
        }
        for (Opportunity opportunity : opportunities) {
            String source = customerSources.get(opportunity.getCustomerId());
            if (source == null || !isCurrentOpportunity(opportunity, tenantId, ownerScope)) {
                continue;
            }
            long[] counters = counters(rows, source);
            counters[2]++;
            if ("won".equals(opportunity.getStatus())) {
                counters[3]++;
                counters[4] += safeAmountCent(opportunity);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : rows.entrySet()) {
            long[] values = entry.getValue();
            result.add(row("source", entry.getKey(), "leadCount", (int) values[0],
                    "customerCount", (int) values[1],
                    "leadToCustomerConversionRatePercent", values[0] == 0 ? 0 : Math.round((values[1] * 100.0f) / values[0]),
                    "opportunityCount", (int) values[2],
                    "wonOpportunityCount", (int) values[3], "wonAmountCent", values[4]));
        }
        return result;
    }

    /**
     * 建立客户到来源的映射，只有当前租户当前可见负责人范围内的客户进入后续商机归因。
     */
    private Map<Long, String> customerSources(List<Lead> leads, List<Customer> customers, Long tenantId, Long ownerScope) {
        Map<Long, String> leadSources = new LinkedHashMap<>();
        for (Lead lead : leads) {
            if (isCurrentLead(lead, tenantId, ownerScope)) {
                leadSources.put(lead.getId(), sourceName(lead.getSource()));
            }
        }
        Map<Long, String> customerSources = new LinkedHashMap<>();
        for (Customer customer : customers) {
            if (customer != null && tenantId.equals(customer.getTenantId())
                    && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()))) {
                customerSources.put(customer.getId(), leadSources.getOrDefault(customer.getSourceLeadId(), "未标注"));
            }
        }
        return customerSources;
    }

    private long[] counters(Map<String, long[]> rows, String source) {
        return rows.computeIfAbsent(source, key -> new long[] {0, 0, 0, 0, 0});
    }

    private String sourceName(String source) {
        return source == null || source.trim().isEmpty() ? "未标注" : source.trim();
    }

    private Long effectiveOwnerScope(Long currentUserId, String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) ? null : currentUserId;
    }

    private boolean isCurrentLead(Lead lead, Long tenantId, Long ownerScope) {
        return lead != null && tenantId.equals(lead.getTenantId())
                && (ownerScope == null || ownerScope.equals(lead.getOwnerUserId()));
    }

    private boolean isCurrentOpportunity(Opportunity opportunity, Long tenantId, Long ownerScope) {
        return opportunity != null && tenantId.equals(opportunity.getTenantId())
                && (ownerScope == null || ownerScope.equals(opportunity.getOwnerUserId()));
    }

    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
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

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
