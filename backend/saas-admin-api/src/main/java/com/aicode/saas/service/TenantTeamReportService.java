package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户团队报表服务，负责成员排行后的线索、客户、商机、跟进和目标钻取。
 */
@Service
public class TenantTeamReportService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider;
    private final TenantReportFilterService reportFilterService;

    /**
     * 注入团队报表读模型依赖，成员钻取继续复用统一报表筛选模型。
     */
    @Autowired
    public TenantTeamReportService(ObjectProvider<LeadMapper> leadMapperProvider,
                                   ObjectProvider<CustomerMapper> customerMapperProvider,
                                   ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                   ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                   ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider,
                                   TenantReportFilterService reportFilterService) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.memberSalesTargetMapperProvider = memberSalesTargetMapperProvider;
        this.reportFilterService = reportFilterService;
    }

    /**
     * 查询成员业绩钻取详情，普通成员只能钻取本人，管理员可指定团队成员。
     */
    public Map<String, Object> memberPerformanceDetail(Long tenantId, Long currentUserId, String roleCode,
                                                       Long ownerUserId, Map<String, Object> params) {
        Long effectiveOwner = reportFilterService.isManagerRole(roleCode) ? ownerUserId : currentUserId;
        Map<String, Object> filter = reportFilterService.normalizeFilters(tenantId, currentUserId, roleCode, params);
        filter.put("ownerUserId", effectiveOwner);
        List<Lead> leads = currentLeads(tenantId, effectiveOwner);
        List<Customer> customers = currentCustomers(tenantId, effectiveOwner);
        List<Opportunity> opportunities = currentOpportunities(tenantId, effectiveOwner);
        List<FollowTask> tasks = currentTasks(tenantId, effectiveOwner);
        long wonAmountCent = 0L;
        int wonCount = 0;
        for (Opportunity opportunity : opportunities) {
            if ("won".equals(opportunity.getStatus())) {
                wonCount++;
                wonAmountCent += safeAmountCent(opportunity);
            }
        }
        long targetAmountCent = targetAmountCent(tenantId, effectiveOwner);
        return row(
                "ownerUserId", effectiveOwner,
                "leadCount", leads.size(),
                "customerCount", customers.size(),
                "opportunityCount", opportunities.size(),
                "followCount", tasks.size(),
                "wonOpportunityCount", wonCount,
                "wonAmountCent", wonAmountCent,
                "targetAmountCent", targetAmountCent,
                "targetCompletionRate", percent(wonAmountCent, targetAmountCent),
                "detailTabs", java.util.Arrays.asList("线索", "客户", "商机", "跟进", "赢单"),
                "leads", leadRows(leads),
                "customers", customerRows(customers),
                "opportunities", opportunityRows(opportunities)
        );
    }

    private List<Lead> currentLeads(Long tenantId, Long ownerUserId) {
        List<Lead> rows = requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
        List<Lead> result = new ArrayList<>();
        for (Lead row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerUserId.equals(row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<Customer> currentCustomers(Long tenantId, Long ownerUserId) {
        List<Customer> rows = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        List<Customer> result = new ArrayList<>();
        for (Customer row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerUserId.equals(row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<Opportunity> currentOpportunities(Long tenantId, Long ownerUserId) {
        List<Opportunity> rows = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId));
        List<Opportunity> result = new ArrayList<>();
        for (Opportunity row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerUserId.equals(row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<FollowTask> currentTasks(Long tenantId, Long ownerUserId) {
        List<FollowTask> rows = requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId));
        List<FollowTask> result = new ArrayList<>();
        for (FollowTask row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerUserId.equals(row.getOwnerUserId())) {
                result.add(row);
            }
        }
        return result;
    }

    private long targetAmountCent(Long tenantId, Long ownerUserId) {
        MemberSalesTargetMapper mapper = memberSalesTargetMapper();
        if (mapper == null) {
            return 0L;
        }
        String targetMonth = YearMonth.now().toString();
        List<MemberSalesTarget> rows = mapper.selectList(new QueryWrapper<MemberSalesTarget>()
                .eq("tenant_id", tenantId).eq("owner_user_id", ownerUserId));
        for (MemberSalesTarget row : rows) {
            if (row != null && tenantId.equals(row.getTenantId()) && ownerUserId.equals(row.getOwnerUserId())
                    && targetMonth.equals(row.getTargetMonth())) {
                return row.getTargetAmountCent() == null ? 0L : row.getTargetAmountCent();
            }
        }
        return rows == null || rows.isEmpty() || rows.get(0).getTargetAmountCent() == null
                ? 0L : rows.get(0).getTargetAmountCent();
    }

    private List<Map<String, Object>> leadRows(List<Lead> rows) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Lead row : rows) {
            result.add(row("id", row.getId(), "name", row.getName(), "source", row.getSource()));
        }
        return result;
    }

    private List<Map<String, Object>> customerRows(List<Customer> rows) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Customer row : rows) {
            result.add(row("id", row.getId(), "name", row.getName(), "contactName", row.getContactName()));
        }
        return result;
    }

    private List<Map<String, Object>> opportunityRows(List<Opportunity> rows) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Opportunity row : rows) {
            result.add(row("id", row.getId(), "name", row.getName(), "status", row.getStatus(),
                    "amountCent", safeAmountCent(row)));
        }
        return result;
    }

    private int percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 100.0f / denominator);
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

    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务数据源不可用");
        }
        return mapper;
    }

    private MemberSalesTargetMapper memberSalesTargetMapper() {
        return memberSalesTargetMapperProvider == null ? null : memberSalesTargetMapperProvider.getIfAvailable();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
