package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户报表中心统一查询服务，负责按报表类型组织指标卡、趋势、分布和明细的稳定返回结构。
 */
@Service
public class TenantReportCenterService {
    private final TenantReportMetricService metricService;
    private final TenantReportFilterService reportFilterService;
    private ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private ObjectProvider<CustomerMapper> customerMapperProvider;
    private ObjectProvider<ContractMapper> contractMapperProvider;
    private ObjectProvider<TicketMapper> ticketMapperProvider;
    private ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider;
    private ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider;
    private ObjectProvider<CrmActivityMapper> crmActivityMapperProvider;
    private ObjectProvider<LeadMapper> leadMapperProvider;
    private ObjectProvider<QuoteMapper> quoteMapperProvider;
    private ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider;
    private RbacPermissionService rbacPermissionService;

    /**
     * 注入指标口径和筛选服务，查询入口统一复用后端口径与数据范围收敛逻辑。
     */
    @Autowired
    public TenantReportCenterService(TenantReportMetricService metricService,
                                     TenantReportFilterService reportFilterService) {
        this.metricService = metricService;
        this.reportFilterService = reportFilterService;
    }

    /**
     * 注入商机数据源，测试可替换 Provider 以验证租户和负责人范围。
     */
    @Autowired(required = false)
    public void setOpportunityMapperProvider(ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 注入客户数据源，客户成功报表通过客户健康状态形成第一版分布。
     */
    @Autowired(required = false)
    public void setCustomerMapperProvider(ObjectProvider<CustomerMapper> customerMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
    }

    /**
     * 注入合同数据源，合同报表第一版只统计当前已有合同金额。
     */
    @Autowired(required = false)
    public void setContractMapperProvider(ObjectProvider<ContractMapper> contractMapperProvider) {
        this.contractMapperProvider = contractMapperProvider;
    }

    /**
     * 注入工单数据源，工单报表按状态和 SLA 截止时间计算达标率。
     */
    @Autowired(required = false)
    public void setTicketMapperProvider(ObjectProvider<TicketMapper> ticketMapperProvider) {
        this.ticketMapperProvider = ticketMapperProvider;
    }

    /**
     * 注入拜访计划数据源，拜访覆盖率以计划客户和已签到客户为基线。
     */
    @Autowired(required = false)
    public void setVisitPlanMapperProvider(ObjectProvider<VisitPlanMapper> visitPlanMapperProvider) {
        this.visitPlanMapperProvider = visitPlanMapperProvider;
    }

    /**
     * 注入拜访签到数据源，用于计算已实际覆盖客户。
     */
    @Autowired(required = false)
    public void setVisitCheckinMapperProvider(ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider) {
        this.visitCheckinMapperProvider = visitCheckinMapperProvider;
    }

    /**
     * 注入跟进任务数据源，跟进完成率按任务状态计算。
     */
    @Autowired(required = false)
    public void setFollowTaskMapperProvider(ObjectProvider<FollowTaskMapper> followTaskMapperProvider) {
        this.followTaskMapperProvider = followTaskMapperProvider;
    }

    /**
     * 注入商机阶段历史数据源，销售过程报表据此计算当前阶段停留时长。
     */
    @Autowired(required = false)
    public void setOpportunityStageHistoryMapperProvider(
            ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider) {
        this.opportunityStageHistoryMapperProvider = opportunityStageHistoryMapperProvider;
    }

    /**
     * 注入统一活动数据源，销售过程报表据此计算活动完成率。
     */
    @Autowired(required = false)
    public void setCrmActivityMapperProvider(ObjectProvider<CrmActivityMapper> crmActivityMapperProvider) {
        this.crmActivityMapperProvider = crmActivityMapperProvider;
    }

    /**
     * 注入线索数据源，销售过程报表据此计算线索首次响应时长。
     */
    @Autowired(required = false)
    public void setLeadMapperProvider(ObjectProvider<LeadMapper> leadMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
    }

    /**
     * 注入报价数据源，销售过程报表据此计算报价通过率。
     */
    @Autowired(required = false)
    public void setQuoteMapperProvider(ObjectProvider<QuoteMapper> quoteMapperProvider) {
        this.quoteMapperProvider = quoteMapperProvider;
    }

    /**
     * 注入统一预测计算服务，销售报表明细和汇总复用服务端阶段赢率。
     */
    @Autowired(required = false)
    public void setForecastCalculationServiceProvider(
            ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider) {
        this.forecastCalculationServiceProvider = forecastCalculationServiceProvider;
    }

    /**
     * 注入 RBAC 权限服务，统一钻取明细据此判断金额字段是否可见。
     */
    @Autowired(required = false)
    public void setRbacPermissionService(RbacPermissionService rbacPermissionService) {
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询指定报表类型的基础数据结构，报表类型和排序字段都先经过白名单校验。
     */
    public Map<String, Object> queryReport(Long tenantId, Long currentUserId, String roleCode,
                                           String reportType, Map<String, Object> params) {
        String normalizedReportType = normalizeReportType(reportType);
        Map<String, Object> filters = reportFilterService.normalizeFilters(tenantId, currentUserId, roleCode, params);
        String sortField = normalizeSortField(params == null ? null : params.get("sortField"));
        String sortDirection = normalizeSortDirection(params == null ? null : params.get("sortDirection"));
        return row("reportType", normalizedReportType,
                "filters", filters,
                "sortField", sortField,
                "sortDirection", sortDirection,
                "metricCards", metricCards(normalizedReportType, tenantId, filters),
                "trendRows", trendRows(normalizedReportType),
                "distributionRows", distributionRows(normalizedReportType, tenantId, filters),
                "detailRows", detailRows(normalizedReportType, tenantId, filters));
    }

    /**
     * 查询统一钻取明细，保留指标编码、维度上下文和筛选快照，并在返回前按权限处理金额字段。
     */
    public Map<String, Object> drillDetail(Long tenantId, Long currentUserId, String roleCode,
                                           String reportType, Map<String, Object> params) {
        String normalizedReportType = normalizeReportType(reportType);
        Map<String, Object> filters = reportFilterService.normalizeFilters(tenantId, currentUserId, roleCode, params);
        String metricCode = normalizeMetricCode(normalizedReportType, params == null ? null : params.get("metricCode"));
        Map<String, Object> dimensionContext = dimensionContext(params);
        List<Map<String, Object>> matchedRows = drillRows(detailRows(normalizedReportType, tenantId, filters),
                dimensionContext, params);
        int page = positiveInt(params == null ? null : params.get("page"), 1, 1, 10000);
        int pageSize = positiveInt(params == null ? null : params.get("pageSize"), 20, 1, 200);
        boolean amountVisible = canViewAmount(roleCode);
        return row("reportType", normalizedReportType,
                "metricCode", metricCode,
                "filterConfig", filters,
                "dimensionContext", dimensionContext,
                "amountPermissionCode", "crm.metrics.amount.view",
                "amountVisible", amountVisible,
                "page", page,
                "pageSize", pageSize,
                "total", matchedRows.size(),
                "rows", pageRows(matchedRows, page, pageSize, amountVisible));
    }

    private List<Map<String, Object>> metricCards(String reportType, Long tenantId, Map<String, Object> filters) {
        List<String> allowedCodes = metricCodesForReport(reportType);
        List<Map<String, Object>> cards = new ArrayList<>();
        for (Map<String, Object> definition : metricService.coreMetricDefinitions()) {
            if (allowedCodes.contains(String.valueOf(definition.get("metricCode")))) {
                Map<String, Object> card = new LinkedHashMap<>(definition);
                if ("sales".equals(reportType)) {
                    fillSalesSummary(card, tenantId, filters);
                } else if ("customer_success".equals(reportType)) {
                    fillCustomerSuccessSummary(card, tenantId, filters);
                } else if ("contract".equals(reportType)) {
                    fillContractSummary(card, tenantId, filters);
                } else if ("ticket".equals(reportType)) {
                    fillTicketSummary(card, tenantId, filters);
                } else if ("visit".equals(reportType)) {
                    fillVisitSummary(card, tenantId, filters);
                } else if ("sales_process".equals(reportType)) {
                    fillSalesProcessSummary(card, tenantId, filters);
                }
                cards.add(card);
            }
        }
        return cards;
    }

    private List<Map<String, Object>> trendRows(String reportType) {
        return new ArrayList<>();
    }

    private List<Map<String, Object>> distributionRows(String reportType, Long tenantId, Map<String, Object> filters) {
        if (!"sales".equals(reportType)) {
            if ("customer_success".equals(reportType)) {
                return customerHealthDistribution(tenantId, filters);
            }
            if ("contract".equals(reportType)) {
                return contractStatusDistribution(tenantId, filters);
            }
            if ("ticket".equals(reportType)) {
                return ticketStatusDistribution(tenantId, filters);
            }
            if ("sales_process".equals(reportType)) {
                return salesProcessStageDistribution(tenantId, filters);
            }
            return new ArrayList<>();
        }
        Map<String, Map<String, Object>> stages = new LinkedHashMap<>();
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary =
                    forecastCalculationService().summarizeOpportunity(tenantId, opportunity, ownerScope(filters),
                            null, null);
            String stage = opportunity.getStage() == null ? "unknown" : opportunity.getStage();
            Map<String, Object> row = stages.get(stage);
            if (row == null) {
                row = row("stage", stage, "count", 0, "amountCent", 0L,
                        "forecastAmountCent", 0L, "winProbability", summary.getWinProbability());
                stages.put(stage, row);
            }
            row.put("count", Integer.valueOf(String.valueOf(row.get("count"))) + 1);
            row.put("amountCent", Long.valueOf(String.valueOf(row.get("amountCent"))) + safeAmountCent(opportunity));
            row.put("forecastAmountCent", Long.valueOf(String.valueOf(row.get("forecastAmountCent")))
                    + summary.getForecastAmountCent());
        }
        return new ArrayList<>(stages.values());
    }

    private List<Map<String, Object>> detailRows(String reportType, Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (!"sales".equals(reportType)) {
            if ("customer_success".equals(reportType)) {
                return customerDetailRows(tenantId, filters);
            }
            if ("contract".equals(reportType)) {
                return contractDetailRows(tenantId, filters);
            }
            if ("ticket".equals(reportType)) {
                return ticketDetailRows(tenantId, filters);
            }
            if ("visit".equals(reportType)) {
                return visitDetailRows(tenantId, filters);
            }
            if ("sales_process".equals(reportType)) {
                return salesProcessDetailRows(tenantId, filters);
            }
            return rows;
        }
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary =
                    forecastCalculationService().summarizeOpportunity(tenantId, opportunity, ownerScope(filters),
                            null, null);
            rows.add(row("id", opportunity.getId(), "name", opportunity.getName(), "stage", opportunity.getStage(),
                    "status", opportunity.getStatus(), "pipelineCode", opportunity.getPipelineCode(),
                    "amountCent", safeAmountCent(opportunity), "ownerUserId", opportunity.getOwnerUserId(),
                    "winProbability", summary.getWinProbability(), "forecastAmountCent", summary.getForecastAmountCent(),
                    "detailType", "sales_funnel", "objectType", "opportunity", "objectId", opportunity.getId(),
                    "drillReason", "查看商机阶段和金额明细", "path", "/tenant/crm/opportunities",
                    "amountPermissionCode", "crm.metrics.amount.view"));
        }
        return rows;
    }

    private void fillSalesSummary(Map<String, Object> card, Long tenantId, Map<String, Object> filters) {
        int count = 0;
        long amountCent = 0L;
        long forecastAmountCent = 0L;
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            count++;
            amountCent += safeAmountCent(opportunity);
            forecastAmountCent += forecastCalculationService().summarizeOpportunity(tenantId, opportunity,
                    ownerScope(filters), null, null).getForecastAmountCent();
        }
        card.put("count", count);
        card.put("amountCent", amountCent);
        card.put("forecastAmountCent", forecastAmountCent);
    }

    private void fillCustomerSuccessSummary(Map<String, Object> card, Long tenantId, Map<String, Object> filters) {
        int count = 0;
        int riskCount = 0;
        for (Customer customer : scopedCustomers(tenantId, filters)) {
            count++;
            if (isRiskHealth(customer.getHealthStatus())) {
                riskCount++;
            }
        }
        card.put("count", count);
        card.put("riskCount", riskCount);
    }

    private void fillContractSummary(Map<String, Object> card, Long tenantId, Map<String, Object> filters) {
        int count = 0;
        long amountCent = 0L;
        for (Contract contract : scopedContracts(tenantId, filters)) {
            count++;
            amountCent += contract.getAmountCent() == null ? 0L : contract.getAmountCent();
        }
        card.put("count", count);
        card.put("amountCent", amountCent);
    }

    private void fillTicketSummary(Map<String, Object> card, Long tenantId, Map<String, Object> filters) {
        int count = 0;
        int slaMetCount = 0;
        for (Ticket ticket : scopedTickets(tenantId, filters)) {
            count++;
            if (isTicketSlaMet(ticket)) {
                slaMetCount++;
            }
        }
        card.put("count", count);
        card.put("slaMetCount", slaMetCount);
        card.put("ratePercent", percent(slaMetCount, count));
    }

    private void fillVisitSummary(Map<String, Object> card, Long tenantId, Map<String, Object> filters) {
        String code = String.valueOf(card.get("metricCode"));
        if ("visit_coverage_rate".equals(code)) {
            int plannedCount = scopedVisitPlans(tenantId, filters).size();
            int checkedInCustomerCount = checkedInCustomerIds(tenantId, filters).size();
            card.put("plannedCount", plannedCount);
            card.put("checkedInCustomerCount", checkedInCustomerCount);
            card.put("ratePercent", percent(checkedInCustomerCount, plannedCount));
        } else if ("follow_completion_rate".equals(code)) {
            int taskCount = 0;
            int completedCount = 0;
            for (FollowTask task : scopedFollowTasks(tenantId, filters)) {
                taskCount++;
                if ("completed".equals(task.getStatus())) {
                    completedCount++;
                }
            }
            card.put("taskCount", taskCount);
            card.put("completedCount", completedCount);
            card.put("ratePercent", percent(completedCount, taskCount));
        }
    }

    /**
     * 填充销售过程指标卡，五个指标都基于现有站内对象只读聚合并共享当前数据范围。
     */
    private void fillSalesProcessSummary(Map<String, Object> card, Long tenantId, Map<String, Object> filters) {
        String code = String.valueOf(card.get("metricCode"));
        if ("stage_stay_duration".equals(code)) {
            List<Map<String, Object>> rows = stageStayRows(tenantId, filters);
            long totalStayDays = 0L;
            for (Map<String, Object> row : rows) {
                totalStayDays += longValue(row.get("stayDays"));
            }
            card.put("count", rows.size());
            card.put("avgStayDays", averageLong(totalStayDays, rows.size()));
        } else if ("activity_completion_rate".equals(code)) {
            int total = 0;
            int completed = 0;
            for (CrmActivity activity : scopedActivities(tenantId, filters)) {
                total++;
                if ("completed".equals(activity.getActivityStatus())) {
                    completed++;
                }
            }
            card.put("taskCount", total);
            card.put("completedCount", completed);
            card.put("ratePercent", percent(completed, total));
        } else if ("lead_response_duration".equals(code)) {
            int total = 0;
            int responded = 0;
            long totalMinutes = 0L;
            for (Lead lead : scopedLeads(tenantId, filters)) {
                total++;
                Long minutes = responseMinutes(lead);
                if (minutes != null) {
                    responded++;
                    totalMinutes += minutes;
                }
            }
            card.put("leadCount", total);
            card.put("respondedCount", responded);
            card.put("avgResponseMinutes", averageLong(totalMinutes, responded));
        } else if ("quote_approval_rate".equals(code)) {
            int total = 0;
            int confirmed = 0;
            for (Quote quote : scopedQuotes(tenantId, filters)) {
                total++;
                if ("confirmed".equals(quote.getQuoteStatus())) {
                    confirmed++;
                }
            }
            card.put("quoteCount", total);
            card.put("confirmedCount", confirmed);
            card.put("ratePercent", percent(confirmed, total));
        } else if ("renewal_progress_rate".equals(code)) {
            int total = 0;
            int progressed = 0;
            for (Opportunity opportunity : renewalOpportunities(tenantId, filters)) {
                total++;
                if (isRenewalProgressed(opportunity)) {
                    progressed++;
                }
            }
            card.put("renewalCount", total);
            card.put("progressedCount", progressed);
            card.put("ratePercent", percent(progressed, total));
        }
    }

    private List<Opportunity> scopedOpportunities(Long tenantId, Map<String, Object> filters) {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Opportunity> scoped = new ArrayList<>();
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String opportunityStage = stringFilter(filters, "opportunityStage");
        for (Opportunity opportunity : mapper.selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId))) {
            if (opportunity == null || !tenantId.equals(opportunity.getTenantId())) {
                continue;
            }
            if ((ownerUserId == null || ownerUserId.equals(opportunity.getOwnerUserId()))
                    && (opportunityStage == null || opportunityStage.equals(opportunity.getStage()))) {
                scoped.add(opportunity);
            }
        }
        return scoped;
    }

    private List<Customer> scopedCustomers(Long tenantId, Map<String, Object> filters) {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        List<Customer> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String healthLevel = stringFilter(filters, "healthLevel");
        String customerLevel = stringFilter(filters, "customerLevel");
        for (Customer customer : mapper.selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId))) {
            if (customer != null && tenantId.equals(customer.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(customer.getOwnerUserId()))
                    && (healthLevel == null || healthLevel.equals(customer.getHealthStatus()))
                    && (customerLevel == null || customerLevel.equals(customer.getCustomerType()))) {
                scoped.add(customer);
            }
        }
        return scoped;
    }

    private List<Contract> scopedContracts(Long tenantId, Map<String, Object> filters) {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        List<Contract> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String contractStatus = stringFilter(filters, "contractStatus");
        for (Contract contract : mapper.selectList(new QueryWrapper<Contract>().eq("tenant_id", tenantId))) {
            if (contract != null && tenantId.equals(contract.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(contract.getCreatedByUserId()))
                    && (contractStatus == null || contractStatus.equals(contract.getContractStatus()))) {
                scoped.add(contract);
            }
        }
        return scoped;
    }

    private List<Ticket> scopedTickets(Long tenantId, Map<String, Object> filters) {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        List<Ticket> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String ticketStatus = stringFilter(filters, "ticketStatus");
        for (Ticket ticket : mapper.selectList(new QueryWrapper<Ticket>().eq("tenant_id", tenantId))) {
            if (ticket != null && tenantId.equals(ticket.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(ticket.getOwnerUserId()))
                    && (ticketStatus == null || ticketStatus.equals(ticket.getTicketStatus()))) {
                scoped.add(ticket);
            }
        }
        return scoped;
    }

    private List<VisitPlan> scopedVisitPlans(Long tenantId, Map<String, Object> filters) {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        List<VisitPlan> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String visitStatus = stringFilter(filters, "visitStatus");
        for (VisitPlan plan : mapper.selectList(new QueryWrapper<VisitPlan>().eq("tenant_id", tenantId))) {
            if (plan != null && tenantId.equals(plan.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(plan.getOwnerUserId()))
                    && (visitStatus == null || visitStatus.equals(plan.getVisitStatus()))) {
                scoped.add(plan);
            }
        }
        return scoped;
    }

    private List<FollowTask> scopedFollowTasks(Long tenantId, Map<String, Object> filters) {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        List<FollowTask> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String followStatus = stringFilter(filters, "followStatus");
        for (FollowTask task : mapper.selectList(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId))) {
            if (task != null && tenantId.equals(task.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(task.getOwnerUserId()))
                    && (followStatus == null || followStatus.equals(task.getStatus()))) {
                scoped.add(task);
            }
        }
        return scoped;
    }

    private List<CrmActivity> scopedActivities(Long tenantId, Map<String, Object> filters) {
        CrmActivityMapper mapper = crmActivityMapperProvider == null ? null : crmActivityMapperProvider.getIfAvailable();
        List<CrmActivity> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        for (CrmActivity activity : mapper.selectList(new QueryWrapper<CrmActivity>().eq("tenant_id", tenantId))) {
            if (activity != null && tenantId.equals(activity.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(activity.getOwnerUserId()))) {
                scoped.add(activity);
            }
        }
        return scoped;
    }

    private List<Lead> scopedLeads(Long tenantId, Map<String, Object> filters) {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        List<Lead> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Long ownerUserId = (Long) filters.get("ownerUserId");
        String source = stringFilter(filters, "source");
        for (Lead lead : mapper.selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId))) {
            if (lead != null && tenantId.equals(lead.getTenantId())
                    && (ownerUserId == null || ownerUserId.equals(lead.getOwnerUserId()))
                    && (source == null || source.equals(lead.getSource()))) {
                scoped.add(lead);
            }
        }
        return scoped;
    }

    private List<Quote> scopedQuotes(Long tenantId, Map<String, Object> filters) {
        QuoteMapper mapper = quoteMapperProvider == null ? null : quoteMapperProvider.getIfAvailable();
        List<Quote> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Set<Long> visibleOpportunityIds = new HashSet<>();
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            visibleOpportunityIds.add(opportunity.getId());
        }
        for (Quote quote : mapper.selectList(new QueryWrapper<Quote>().eq("tenant_id", tenantId))) {
            if (quote != null && tenantId.equals(quote.getTenantId())
                    && visibleOpportunityIds.contains(quote.getOpportunityId())) {
                scoped.add(quote);
            }
        }
        return scoped;
    }

    private List<Opportunity> renewalOpportunities(Long tenantId, Map<String, Object> filters) {
        List<Opportunity> renewals = new ArrayList<>();
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            if ("renewal".equals(opportunity.getPipelineCode()) || opportunity.getSourceContractId() != null) {
                renewals.add(opportunity);
            }
        }
        return renewals;
    }

    private List<OpportunityStageHistory> scopedStageHistories(Long tenantId, Map<String, Object> filters) {
        OpportunityStageHistoryMapper mapper = opportunityStageHistoryMapperProvider == null
                ? null : opportunityStageHistoryMapperProvider.getIfAvailable();
        List<OpportunityStageHistory> scoped = new ArrayList<>();
        if (mapper == null) {
            return scoped;
        }
        Set<Long> visibleOpportunityIds = new HashSet<>();
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            visibleOpportunityIds.add(opportunity.getId());
        }
        for (OpportunityStageHistory history : mapper.selectList(new QueryWrapper<OpportunityStageHistory>()
                .eq("tenant_id", tenantId))) {
            if (history != null && tenantId.equals(history.getTenantId())
                    && visibleOpportunityIds.contains(history.getOpportunityId())) {
                scoped.add(history);
            }
        }
        return scoped;
    }

    /**
     * 计算当前阶段停留时长，第一版以最新一次进入当前阶段的时间到当前时间作为统一口径。
     */
    private List<Map<String, Object>> stageStayRows(Long tenantId, Map<String, Object> filters) {
        Map<Long, OpportunityStageHistory> latestByOpportunity = new LinkedHashMap<>();
        for (OpportunityStageHistory history : scopedStageHistories(tenantId, filters)) {
            OpportunityStageHistory current = latestByOpportunity.get(history.getOpportunityId());
            if (current == null || isAfter(history.getChangedAt(), current.getChangedAt())) {
                latestByOpportunity.put(history.getOpportunityId(), history);
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            OpportunityStageHistory latest = latestByOpportunity.get(opportunity.getId());
            LocalDateTime start = latest == null ? opportunity.getCreatedAt() : latest.getChangedAt();
            long stayDays = daysBetween(start, LocalDateTime.now());
            rows.add(row("id", opportunity.getId(), "name", opportunity.getName(), "stage", opportunity.getStage(),
                    "status", opportunity.getStatus(), "pipelineCode", opportunity.getPipelineCode(),
                    "ownerUserId", opportunity.getOwnerUserId(), "stayDays", stayDays,
                    "detailType", "stage_stay", "objectType", "sales_process", "objectId", opportunity.getId(),
                    "drillReason", "查看商机当前阶段停留时长", "path", "/tenant/crm/opportunities"));
        }
        return rows;
    }

    private List<Map<String, Object>> salesProcessStageDistribution(Long tenantId, Map<String, Object> filters) {
        Map<String, ProcessBucket> buckets = new LinkedHashMap<>();
        for (Map<String, Object> row : stageStayRows(tenantId, filters)) {
            String stage = row.get("stage") == null ? "unknown" : String.valueOf(row.get("stage"));
            buckets.computeIfAbsent(stage, key -> new ProcessBucket()).add(longValue(row.get("stayDays")));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, ProcessBucket> entry : buckets.entrySet()) {
            rows.add(row("stage", entry.getKey(), "count", entry.getValue().count,
                    "avgStayDays", averageLong(entry.getValue().total, entry.getValue().count)));
        }
        return rows;
    }

    private List<Map<String, Object>> salesProcessDetailRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.addAll(stageStayRows(tenantId, filters));
        rows.addAll(activityCompletionRows(tenantId, filters));
        rows.addAll(leadResponseRows(tenantId, filters));
        rows.addAll(quoteApprovalRows(tenantId, filters));
        rows.addAll(renewalProgressRows(tenantId, filters));
        return rows;
    }

    private List<Map<String, Object>> activityCompletionRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CrmActivity activity : scopedActivities(tenantId, filters)) {
            rows.add(row("id", activity.getId(), "name", activity.getTitle(), "status", activity.getActivityStatus(),
                    "ownerUserId", activity.getOwnerUserId(),
                    "completed", "completed".equals(activity.getActivityStatus()),
                    "detailType", "activity_completion", "objectType", "sales_process", "objectId", activity.getId(),
                    "drillReason", "查看销售活动完成状态", "path", "/tenant/crm/activity-workbench"));
        }
        return rows;
    }

    private List<Map<String, Object>> leadResponseRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Lead lead : scopedLeads(tenantId, filters)) {
            Long minutes = responseMinutes(lead);
            // 响应时长明细只展示已产生首次响应的线索，避免未响应线索污染平均响应时长钻取口径。
            if (minutes == null) {
                continue;
            }
            rows.add(row("id", lead.getId(), "name", lead.getName(), "source", lead.getSource(),
                    "status", lead.getStatus(), "ownerUserId", lead.getOwnerUserId(),
                    "responseMinutes", minutes,
                    "detailType", "lead_response", "objectType", "sales_process", "objectId", lead.getId(),
                    "drillReason", "查看线索首次响应时长", "path", "/tenant/crm/leads"));
        }
        return rows;
    }

    private List<Map<String, Object>> quoteApprovalRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Quote quote : scopedQuotes(tenantId, filters)) {
            rows.add(row("id", quote.getId(), "name", quote.getQuoteName(), "status", quote.getQuoteStatus(),
                    "amountCent", quote.getTotalAmountCent(), "ownerUserId", quote.getCreatedByUserId(),
                    "confirmed", "confirmed".equals(quote.getQuoteStatus()),
                    "detailType", "quote_approval", "objectType", "sales_process", "objectId", quote.getId(),
                    "drillReason", "查看报价通过状态", "path", "/tenant/crm/opportunities",
                    "amountPermissionCode", "crm.metrics.amount.view"));
        }
        return rows;
    }

    private List<Map<String, Object>> renewalProgressRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Opportunity opportunity : renewalOpportunities(tenantId, filters)) {
            rows.add(row("id", opportunity.getId(), "name", opportunity.getName(), "stage", opportunity.getStage(),
                    "status", opportunity.getStatus(), "pipelineCode", opportunity.getPipelineCode(),
                    "ownerUserId", opportunity.getOwnerUserId(), "progressed", isRenewalProgressed(opportunity),
                    "detailType", "renewal_progress", "objectType", "sales_process", "objectId", opportunity.getId(),
                    "drillReason", "查看续约商机推进状态", "path", "/tenant/crm/opportunities"));
        }
        return rows;
    }

    private Set<Long> checkedInCustomerIds(Long tenantId, Map<String, Object> filters) {
        VisitCheckinMapper mapper = visitCheckinMapperProvider == null ? null : visitCheckinMapperProvider.getIfAvailable();
        Set<Long> planIds = new HashSet<>();
        for (VisitPlan plan : scopedVisitPlans(tenantId, filters)) {
            planIds.add(plan.getId());
        }
        Set<Long> customerIds = new HashSet<>();
        if (mapper == null) {
            return customerIds;
        }
        for (VisitCheckin checkin : mapper.selectList(new QueryWrapper<VisitCheckin>().eq("tenant_id", tenantId))) {
            if (checkin != null && tenantId.equals(checkin.getTenantId()) && planIds.contains(checkin.getVisitPlanId())) {
                customerIds.add(checkin.getCustomerId());
            }
        }
        return customerIds;
    }

    private List<Map<String, Object>> customerHealthDistribution(Long tenantId, Map<String, Object> filters) {
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Customer customer : scopedCustomers(tenantId, filters)) {
            incrementBucket(rows, customer.getHealthStatus() == null ? "unknown" : customer.getHealthStatus(), "healthStatus", 0L);
        }
        return new ArrayList<>(rows.values());
    }

    private List<Map<String, Object>> contractStatusDistribution(Long tenantId, Map<String, Object> filters) {
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Contract contract : scopedContracts(tenantId, filters)) {
            incrementBucket(rows, contract.getContractStatus() == null ? "unknown" : contract.getContractStatus(),
                    "contractStatus", contract.getAmountCent() == null ? 0L : contract.getAmountCent());
        }
        return new ArrayList<>(rows.values());
    }

    private List<Map<String, Object>> ticketStatusDistribution(Long tenantId, Map<String, Object> filters) {
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Ticket ticket : scopedTickets(tenantId, filters)) {
            incrementBucket(rows, ticket.getTicketStatus() == null ? "unknown" : ticket.getTicketStatus(), "ticketStatus", 0L);
        }
        return new ArrayList<>(rows.values());
    }

    private List<Map<String, Object>> contractDetailRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Contract contract : scopedContracts(tenantId, filters)) {
            rows.add(row("id", contract.getId(), "contractName", contract.getContractName(),
                    "contractStatus", contract.getContractStatus(), "amountCent", contract.getAmountCent(),
                    "ownerUserId", contract.getCreatedByUserId(),
                    "detailType", "contract_receivable", "objectType", "contract", "objectId", contract.getId(),
                    "drillReason", "查看合同应收规模明细", "path", "/tenant/crm/customers",
                    "amountPermissionCode", "crm.metrics.amount.view"));
        }
        return rows;
    }

    private List<Map<String, Object>> customerDetailRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : scopedCustomers(tenantId, filters)) {
            rows.add(row("id", customer.getId(), "name", customer.getName(),
                    "healthStatus", customer.getHealthStatus(), "customerType", customer.getCustomerType(),
                    "source", customer.getSource(), "lifecycleStage", customer.getLifecycleStage(),
                    "region", customer.getRegion(), "industry", customer.getIndustry(),
                    "ownerUserId", customer.getOwnerUserId(),
                    "detailType", "customer_health", "objectType", "customer", "objectId", customer.getId(),
                    "drillReason", "查看客户健康和续约风险明细", "path", "/tenant/crm/customers"));
        }
        return rows;
    }

    private List<Map<String, Object>> ticketDetailRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Ticket ticket : scopedTickets(tenantId, filters)) {
            rows.add(row("id", ticket.getId(), "title", ticket.getTitle(), "ticketStatus", ticket.getTicketStatus(),
                    "priority", ticket.getPriority(), "slaMet", isTicketSlaMet(ticket), "ownerUserId", ticket.getOwnerUserId(),
                    "detailType", "ticket_sla", "objectType", "ticket", "objectId", ticket.getId(),
                    "drillReason", "查看工单 SLA 处理明细", "path", "/tenant/crm/customers"));
        }
        return rows;
    }

    /**
     * 根据指标来源的维度上下文过滤明细行，过滤字段只能命中服务端已生成的安全字段。
     */
    private List<Map<String, Object>> drillRows(List<Map<String, Object>> rows, Map<String, Object> dimensionContext,
                                                Map<String, Object> params) {
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (matchesContext(row, dimensionContext) && matchesOptionalParam(row, params, "objectType")
                    && matchesOptionalParam(row, params, "detailType")) {
                filtered.add(row);
            }
        }
        return filtered;
    }

    /**
     * 构造钻取维度上下文，返回给前端用于说明当前明细来自哪个指标、分布或交叉分析单元格。
     */
    private Map<String, Object> dimensionContext(Map<String, Object> params) {
        Map<String, Object> context = new LinkedHashMap<>();
        putIfPresent(context, "sourceType", text(params, "sourceType"));
        putIfPresent(context, "dimensionKey", text(params, "dimensionKey"));
        putIfPresent(context, "dimensionValue", text(params, "dimensionValue"));
        putIfPresent(context, "rowDimension", text(params, "rowDimension"));
        putIfPresent(context, "rowValue", text(params, "rowValue"));
        putIfPresent(context, "columnDimension", text(params, "columnDimension"));
        putIfPresent(context, "columnValue", text(params, "columnValue"));
        putIfPresent(context, "objectType", text(params, "objectType"));
        return context;
    }

    private void putIfPresent(Map<String, Object> data, String key, String value) {
        if (value != null) {
            data.put(key, value);
        }
    }

    private boolean matchesContext(Map<String, Object> row, Map<String, Object> context) {
        return matchesDimension(row, text(context, "dimensionKey"), text(context, "dimensionValue"))
                && matchesDimension(row, text(context, "rowDimension"), text(context, "rowValue"))
                && matchesDimension(row, text(context, "columnDimension"), text(context, "columnValue"));
    }

    private boolean matchesDimension(Map<String, Object> row, String dimension, String expected) {
        if (dimension == null || expected == null) {
            return true;
        }
        if (!allowedDrillDimensions().contains(dimension)) {
            throw new IllegalArgumentException("钻取维度不在白名单内");
        }
        return sameDimensionValue(row.get(dimension), expected);
    }

    private boolean matchesOptionalParam(Map<String, Object> row, Map<String, Object> params, String key) {
        String expected = text(params, key);
        return expected == null || sameDimensionValue(row.get(key), expected);
    }

    private boolean sameDimensionValue(Object actual, String expected) {
        String actualText = actual == null || String.valueOf(actual).trim().isEmpty() ? "未填写" : String.valueOf(actual).trim();
        String expectedText = expected == null || expected.trim().isEmpty() ? "未填写" : expected.trim();
        return expectedText.equals(actualText);
    }

    private Set<String> allowedDrillDimensions() {
        return new HashSet<>(Arrays.asList("stage", "status", "pipelineCode", "ownerUserId",
                "healthStatus", "customerType", "source", "lifecycleStage", "region", "industry",
                "contractStatus", "ticketStatus", "visitStatus", "detailType"));
    }

    /**
     * 按页裁剪并脱敏明细行，金额不可见时不返回可直接展示的金额数值。
     */
    private List<Map<String, Object>> pageRows(List<Map<String, Object>> rows, int page, int pageSize,
                                               boolean amountVisible) {
        int fromIndex = Math.min(rows.size(), (page - 1) * pageSize);
        int toIndex = Math.min(rows.size(), fromIndex + pageSize);
        List<Map<String, Object>> paged = new ArrayList<>();
        for (int index = fromIndex; index < toIndex; index++) {
            paged.add(sanitizeAmountRow(rows.get(index), amountVisible));
        }
        return paged;
    }

    private Map<String, Object> sanitizeAmountRow(Map<String, Object> row, boolean amountVisible) {
        Map<String, Object> sanitized = new LinkedHashMap<>(row);
        if (sanitized.containsKey("amountCent")) {
            sanitized.put("amountPermissionCode", "crm.metrics.amount.view");
            sanitized.put("amountVisible", amountVisible);
            if (amountVisible) {
                sanitized.put("amountMasked", false);
            } else {
                sanitized.put("amountCent", null);
                sanitized.put("forecastAmountCent", null);
                sanitized.put("amountMasked", true);
                sanitized.put("amountText", "需金额权限");
            }
        }
        return sanitized;
    }

    private boolean canViewAmount(String roleCode) {
        if (rbacPermissionService == null) {
            return false;
        }
        List<String> permissions = rbacPermissionService.permissionCodes("tenant", roleCode);
        return permissions.contains("crm.metrics.amount.view") || permissions.contains("crm.manage");
    }

    private String normalizeMetricCode(String reportType, Object value) {
        String metricCode = value == null || String.valueOf(value).trim().isEmpty()
                ? metricCodesForReport(reportType).get(0) : String.valueOf(value).trim();
        if (metricCodesForReport(reportType).contains(metricCode)
                || Arrays.asList("count", "sumAmount", "avgAmount").contains(metricCode)) {
            return metricCode;
        }
        throw new IllegalArgumentException("钻取指标编码不支持");
    }

    private int positiveInt(Object value, int defaultValue, int min, int max) {
        int parsed = value == null || String.valueOf(value).trim().isEmpty()
                ? defaultValue : Integer.parseInt(String.valueOf(value).trim());
        if (parsed < min) {
            return min;
        }
        return Math.min(parsed, max);
    }

    private String text(Map<String, Object> data, String key) {
        if (data == null) {
            return null;
        }
        Object value = data.get(key);
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private List<Map<String, Object>> visitDetailRows(Long tenantId, Map<String, Object> filters) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VisitPlan plan : scopedVisitPlans(tenantId, filters)) {
            rows.add(row("id", plan.getId(), "customerId", plan.getCustomerId(),
                    "visitStatus", plan.getVisitStatus(), "ownerUserId", plan.getOwnerUserId(),
                    "detailType", "visit_coverage", "objectType", "visit", "objectId", plan.getId(),
                    "drillReason", "查看拜访计划和签到明细", "path", "/tenant/crm/customers"));
        }
        return rows;
    }

    private void incrementBucket(Map<String, Map<String, Object>> rows, String bucket, String bucketKey, long amountCent) {
        Map<String, Object> row = rows.get(bucket);
        if (row == null) {
            row = row(bucketKey, bucket, "count", 0, "amountCent", 0L);
            rows.put(bucket, row);
        }
        row.put("count", Integer.valueOf(String.valueOf(row.get("count"))) + 1);
        row.put("amountCent", Long.valueOf(String.valueOf(row.get("amountCent"))) + amountCent);
    }

    private boolean isRiskHealth(String healthStatus) {
        return "risk".equals(healthStatus) || "high_risk".equals(healthStatus) || "warning".equals(healthStatus);
    }

    private boolean isTicketSlaMet(Ticket ticket) {
        if ("closed".equals(ticket.getTicketStatus()) || "resolved".equals(ticket.getTicketStatus())) {
            return true;
        }
        LocalDateTime dueAt = ticket.getResolveDueAt();
        return dueAt == null || !dueAt.isBefore(LocalDateTime.now());
    }

    private int percent(int numerator, int denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return (int) Math.round(numerator * 100.0 / denominator);
    }

    private long averageLong(long numerator, int denominator) {
        if (denominator <= 0) {
            return 0L;
        }
        return Math.round(numerator * 1.0 / denominator);
    }

    private long daysBetween(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            return 0L;
        }
        return Math.max(0L, ChronoUnit.DAYS.between(start, end));
    }

    private Long responseMinutes(Lead lead) {
        if (lead == null || lead.getCreatedAt() == null || lead.getFirstResponseAt() == null) {
            return null;
        }
        return Math.max(0L, ChronoUnit.MINUTES.between(lead.getCreatedAt(), lead.getFirstResponseAt()));
    }

    private boolean isRenewalProgressed(Opportunity opportunity) {
        return opportunity != null && opportunity.getStage() != null
                && !"renewal_check".equals(opportunity.getStage()) && !"qualified".equals(opportunity.getStage());
    }

    private boolean isAfter(LocalDateTime left, LocalDateTime right) {
        if (left == null) {
            return false;
        }
        return right == null || left.isAfter(right);
    }

    private long longValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        return Long.parseLong(String.valueOf(value));
    }

    private String stringFilter(Map<String, Object> filters, String key) {
        Object value = filters.get(key);
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 读取当前报表筛选后的负责人范围，空值表示管理员或 owner 查看全租户。
     */
    private List<Long> ownerScope(Map<String, Object> filters) {
        Long ownerUserId = (Long) filters.get("ownerUserId");
        return ownerUserId == null ? null : java.util.Collections.singletonList(ownerUserId);
    }

    /**
     * 获取统一预测计算服务，组件缺失时使用默认阶段赢率保持旧测试路径可运行。
     */
    private TenantOpportunityForecastCalculationService forecastCalculationService() {
        TenantOpportunityForecastCalculationService service = forecastCalculationServiceProvider == null
                ? null : forecastCalculationServiceProvider.getIfAvailable();
        return service == null ? new TenantOpportunityForecastCalculationService(null) : service;
    }

    private List<String> metricCodesForReport(String reportType) {
        if ("sales".equals(reportType)) {
            return Arrays.asList("sales_funnel_conversion");
        }
        if ("customer_success".equals(reportType)) {
            return Arrays.asList("customer_health_score", "renewal_risk_customers");
        }
        if ("contract".equals(reportType)) {
            return Arrays.asList("contract_receivable_amount");
        }
        if ("ticket".equals(reportType)) {
            return Arrays.asList("ticket_sla_compliance");
        }
        if ("visit".equals(reportType)) {
            return Arrays.asList("visit_coverage_rate", "follow_completion_rate");
        }
        if ("sales_process".equals(reportType)) {
            return Arrays.asList("stage_stay_duration", "activity_completion_rate",
                    "lead_response_duration", "quote_approval_rate", "renewal_progress_rate");
        }
        throw new IllegalArgumentException("报表类型不支持");
    }

    private String normalizeReportType(String reportType) {
        String value = requiredString(reportType, "报表类型不能为空");
        metricCodesForReport(value);
        return value;
    }

    private String normalizeSortField(Object value) {
        String sortField = value == null || String.valueOf(value).trim().isEmpty()
                ? "createdAt" : String.valueOf(value).trim();
        if (Arrays.asList("createdAt", "amountCent", "count", "rate", "updatedAt").contains(sortField)) {
            return sortField;
        }
        throw new IllegalArgumentException("报表排序字段不支持");
    }

    private String normalizeSortDirection(Object value) {
        String direction = value == null ? "desc" : String.valueOf(value).trim().toLowerCase();
        if ("asc".equals(direction) || "desc".equals(direction)) {
            return direction;
        }
        throw new IllegalArgumentException("报表排序方向不支持");
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }

    /**
     * 销售过程分布聚合桶，只保留数量和停留时长合计，不保存明细原文。
     */
    private static class ProcessBucket {
        private int count;
        private long total;

        private void add(long value) {
            count++;
            total += value;
        }
    }
}
