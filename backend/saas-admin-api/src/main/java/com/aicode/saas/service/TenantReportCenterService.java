package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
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
    private ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider;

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
     * 注入统一预测计算服务，销售报表明细和汇总复用服务端阶段赢率。
     */
    @Autowired(required = false)
    public void setForecastCalculationServiceProvider(
            ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider) {
        this.forecastCalculationServiceProvider = forecastCalculationServiceProvider;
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
            if ("contract".equals(reportType)) {
                return contractDetailRows(tenantId, filters);
            }
            if ("ticket".equals(reportType)) {
                return ticketDetailRows(tenantId, filters);
            }
            if ("visit".equals(reportType)) {
                return visitDetailRows(tenantId, filters);
            }
            return rows;
        }
        for (Opportunity opportunity : scopedOpportunities(tenantId, filters)) {
            TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary =
                    forecastCalculationService().summarizeOpportunity(tenantId, opportunity, ownerScope(filters),
                            null, null);
            rows.add(row("id", opportunity.getId(), "name", opportunity.getName(), "stage", opportunity.getStage(),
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
}
