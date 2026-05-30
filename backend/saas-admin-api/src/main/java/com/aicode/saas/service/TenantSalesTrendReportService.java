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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户销售趋势报表服务，按日、周、月聚合新增、赢单和跟进趋势。
 */
@Service
public class TenantSalesTrendReportService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final TenantReportFilterService reportFilterService;

    /**
     * 注入销售趋势依赖，趋势范围复用统一报表筛选服务。
     */
    @Autowired
    public TenantSalesTrendReportService(ObjectProvider<LeadMapper> leadMapperProvider,
                                         ObjectProvider<CustomerMapper> customerMapperProvider,
                                         ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                         ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                         TenantReportFilterService reportFilterService) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.reportFilterService = reportFilterService;
    }

    /**
     * 查询销售趋势图表数据，返回图表行和对应明细钻取入口。
     */
    public Map<String, Object> salesTrend(Long tenantId, Long currentUserId, String roleCode,
                                          Map<String, Object> params) {
        Map<String, Object> filter = reportFilterService.normalizeFilters(tenantId, currentUserId, roleCode, params);
        String granularity = normalizeGranularity(params == null ? null : params.get("granularity"));
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Lead lead : requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId))) {
            if (matchesOwner(lead.getTenantId(), lead.getOwnerUserId(), tenantId, filter) && lead.getCreatedAt() != null) {
                increment(rowFor(rows, bucket(lead.getCreatedAt().toLocalDate(), granularity)), "newLeadCount", 1);
            }
        }
        for (Customer customer : requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId))) {
            if (matchesOwner(customer.getTenantId(), customer.getOwnerUserId(), tenantId, filter) && customer.getCreatedAt() != null) {
                increment(rowFor(rows, bucket(customer.getCreatedAt().toLocalDate(), granularity)), "newCustomerCount", 1);
            }
        }
        for (Opportunity opportunity : requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId))) {
            if (!matchesOwner(opportunity.getTenantId(), opportunity.getOwnerUserId(), tenantId, filter)) {
                continue;
            }
            if (opportunity.getCreatedAt() != null) {
                increment(rowFor(rows, bucket(opportunity.getCreatedAt().toLocalDate(), granularity)), "newOpportunityCount", 1);
            }
            if ("won".equals(opportunity.getStatus()) && opportunity.getUpdatedAt() != null) {
                increment(rowFor(rows, bucket(opportunity.getUpdatedAt().toLocalDate(), granularity)),
                        "wonAmountCent", safeAmountCent(opportunity));
            }
        }
        for (FollowTask task : requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId))) {
            if (matchesOwner(task.getTenantId(), task.getOwnerUserId(), tenantId, filter)
                    && "completed".equals(task.getStatus()) && task.getCompletedAt() != null) {
                increment(rowFor(rows, bucket(task.getCompletedAt().toLocalDate(), granularity)), "completedFollowCount", 1);
            }
        }
        return row("granularity", granularity, "trendRows", new ArrayList<>(rows.values()),
                "drillLinks", java.util.Arrays.asList("leads", "customers", "opportunities", "followTasks"));
    }

    private Map<String, Object> rowFor(Map<String, Map<String, Object>> rows, String bucket) {
        Map<String, Object> row = rows.get(bucket);
        if (row == null) {
            row = row("bucket", bucket, "newLeadCount", 0, "newCustomerCount", 0,
                    "newOpportunityCount", 0, "wonAmountCent", 0L, "completedFollowCount", 0);
            rows.put(bucket, row);
        }
        return row;
    }

    private void increment(Map<String, Object> row, String key, long amount) {
        Object current = row.get(key);
        if (current instanceof Long || "wonAmountCent".equals(key)) {
            row.put(key, Long.valueOf(String.valueOf(current)) + amount);
        } else {
            row.put(key, Integer.valueOf(String.valueOf(current)) + (int) amount);
        }
    }

    private String normalizeGranularity(Object value) {
        String text = value == null ? null : String.valueOf(value);
        return "week".equals(text) || "month".equals(text) ? text : "day";
    }

    private String bucket(LocalDate date, String granularity) {
        if ("month".equals(granularity)) {
            return date.toString().substring(0, 7);
        }
        if ("week".equals(granularity)) {
            return date.getYear() + "-W" + date.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear());
        }
        return date.toString();
    }

    private boolean matchesOwner(Long rowTenantId, Long rowOwnerUserId, Long tenantId, Map<String, Object> filter) {
        Long ownerUserId = (Long) filter.get("ownerUserId");
        return tenantId.equals(rowTenantId) && (ownerUserId == null || ownerUserId.equals(rowOwnerUserId));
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

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
