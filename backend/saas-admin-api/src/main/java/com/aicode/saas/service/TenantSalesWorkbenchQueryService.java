package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户销售工作台查询服务，承载销售驾驶舱读模型聚合，避免租户控制器继续依赖旧控制台巨型门面。
 */
@Service
public class TenantSalesWorkbenchQueryService {
    private static final int DEFAULT_STALE_CUSTOMER_DAYS = 30;
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;
    private static final int DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS = 7;
    private static final int DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT = 65;
    private static final int DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT = 20;
    private static final int DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT = 35;

    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider;
    private final ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;
    private final ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider;
    private final ConsoleDisplayNameResolver displayNameResolver;
    private ObjectProvider<TenantContractRenewalService> contractRenewalServiceProvider;
    private ObjectProvider<TenantTicketSlaService> tenantTicketSlaServiceProvider;
    private ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider;
    private TenantAutomationExecutionService automationExecutionService;
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入销售工作台所需读模型依赖，所有查询都在本服务内按租户和负责人范围收敛。
     */
    @Autowired
    public TenantSalesWorkbenchQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                            ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<LeadMapper> leadMapperProvider,
                                            ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                            ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider,
                                            ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider,
                                            ConsoleDisplayNameResolver displayNameResolver) {
        this(planMapperProvider, subscriptionMapperProvider, tenantMemberMapperProvider, customerMapperProvider,
                leadMapperProvider, followTaskMapperProvider, opportunityMapperProvider, memberSalesTargetMapperProvider,
                tenantCrmSettingMapperProvider, displayNameResolver, null, null);
    }

    /**
     * 注入销售工作台读模型和销售流程配置依赖，使漏斗阶段可按租户配置展示。
     */
    public TenantSalesWorkbenchQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                            ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<LeadMapper> leadMapperProvider,
                                            ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                            ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider,
                                            ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider,
                                            ConsoleDisplayNameResolver displayNameResolver,
                                            ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this(planMapperProvider, subscriptionMapperProvider, tenantMemberMapperProvider, customerMapperProvider,
                leadMapperProvider, followTaskMapperProvider, opportunityMapperProvider, memberSalesTargetMapperProvider,
                tenantCrmSettingMapperProvider, displayNameResolver, salesProcessServiceProvider, null);
    }

    /**
     * 注入销售工作台读模型、销售流程配置和阶段历史依赖，支持停滞商机风险识别。
     */
    public TenantSalesWorkbenchQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                            ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<LeadMapper> leadMapperProvider,
                                            ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                            ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider,
                                            ObjectProvider<TenantCrmSettingMapper> tenantCrmSettingMapperProvider,
                                            ConsoleDisplayNameResolver displayNameResolver,
                                            ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider,
                                            ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider) {
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.memberSalesTargetMapperProvider = memberSalesTargetMapperProvider;
        this.tenantCrmSettingMapperProvider = tenantCrmSettingMapperProvider;
        this.displayNameResolver = displayNameResolver;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
        this.opportunityStageHistoryMapperProvider = opportunityStageHistoryMapperProvider;
    }

    /**
     * 查询销售工作台，按套餐权益、租户边界和当前角色负责人范围聚合销售漏斗与行动指标。
     */
    public Map<String, Object> tenantSalesWorkbench(Long tenantId, Long currentUserId, String roleCode) {
        Plan plan = ensurePaidCrmFeatureEnabled(tenantId);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode);
        TenantCrmSetting crmSetting = loadTenantCrmSetting(tenantId);
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper()
                .selectList(tenantOpportunityQuery(tenantId, ownerScope)), tenantId, ownerScope);
        List<FollowTask> tasks = filterCurrentOwnerFollowTasks(requireFollowTaskMapper()
                .selectList(followTaskQuery(tenantId, ownerScope)), tenantId, ownerScope);
        List<Map<String, Object>> salesStages = salesStageRows(tenantId);
        List<Map<String, Object>> stagnantOpportunities = stagnantOpportunityRows(tenantId, ownerScope,
                opportunities, salesStages);
        Map<String, Object> expectedRevenue = expectedRevenueSummary(opportunities, tenantId, ownerScope);
        Map<String, Object> data = row(
                "planCode", plan.getCode(),
                "planName", plan.getName(),
                "professionalAnalytics", plan.isAnalyticsEnabled(),
                "stageStats", opportunityStageRows(opportunities, salesStages),
                "todayFollows", todayFollowRows(tasks),
                "staleCustomerThresholdDays", safeStaleCustomerDays(crmSetting),
                "dueSoonTaskHours", safeDueSoonTaskHours(crmSetting),
                "opportunityCloseReminderDays", safeOpportunityCloseReminderDays(crmSetting),
                "customerPriorityScoreWeight", safeCustomerPriorityScoreWeight(crmSetting),
                "customerUnfollowedScoreWeight", safeCustomerUnfollowedScoreWeight(crmSetting),
                "customerOpportunityScoreWeight", safeCustomerOpportunityScoreWeight(crmSetting),
                "salesGoal", salesGoalSummary(tenantId, opportunities, ownerScope, crmSetting),
                "priorityCustomerSummary", priorityCustomerSummary(tenantId, ownerScope),
                "expectedRevenue", expectedRevenue,
                "openAmountCent", sumOpenOpportunityAmount(opportunities),
                "openCount", countOpenOpportunities(opportunities),
                "expiringContracts", expiringContracts(tenantId, currentUserId, roleCode),
                "ticketRiskRows", ticketRiskRows(tenantId, currentUserId, roleCode),
                "stagnantOpportunityCount", stagnantOpportunities.size(),
                "stagnantOpportunities", stagnantOpportunities,
                "crmRiskSummary", crmRiskSummary(expectedRevenue, stagnantOpportunities)
        );
        if (plan.isAnalyticsEnabled()) {
            data.put("ownerStats", opportunityOwnerRows(opportunities));
            data.put("overdueCount", countOverdueOpportunities(opportunities, tenantId, ownerScope));
            data.put("wonAmountCent", sumWonOpportunityAmount(opportunities));
        }
        triggerSalesWorkbenchAutomation(tenantId, currentUserId, opportunities, tasks, ownerScope);
        return data;
    }

    /**
     * 注入合同续约服务，用于工作台展示即将到期合同和续约机会入口。
     */
    @Autowired(required = false)
    public void setContractRenewalServiceProvider(ObjectProvider<TenantContractRenewalService> contractRenewalServiceProvider) {
        this.contractRenewalServiceProvider = contractRenewalServiceProvider;
    }

    /**
     * 注入工单 SLA 服务，用于工作台展示逾期和即将逾期工单风险。
     */
    @Autowired(required = false)
    public void setTenantTicketSlaServiceProvider(ObjectProvider<TenantTicketSlaService> tenantTicketSlaServiceProvider) {
        this.tenantTicketSlaServiceProvider = tenantTicketSlaServiceProvider;
    }

    /**
     * 注入统一预测计算服务，工作台预计收入不再自行维护阶段预测公式。
     */
    @Autowired(required = false)
    public void setForecastCalculationServiceProvider(
            ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider) {
        this.forecastCalculationServiceProvider = forecastCalculationServiceProvider;
    }

    /**
     * 注入自动化执行器，工作台识别出的站内风险只触发站内动作，不做外部投递。
     */
    @Autowired(required = false)
    public void setAutomationExecutionService(TenantAutomationExecutionService automationExecutionService) {
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 对商机临期和任务逾期风险触发自动化，传入的 facts 只来自服务端可信读模型。
     */
    private void triggerSalesWorkbenchAutomation(Long tenantId, Long currentUserId, List<Opportunity> opportunities,
                                                 List<FollowTask> tasks, Long ownerScope) {
        if (automationExecutionService == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "open".equals(opportunity.getStatus())
                    && opportunity.getExpectedCloseDate() != null
                    && opportunity.getExpectedCloseDate().isBefore(today)) {
                automationExecutionService.executeObjectTriggeredRules(tenantId, currentUserId,
                        "opportunity_close_due", "opportunity", opportunity.getId(), row(
                                "ownerUserId", opportunity.getOwnerUserId(),
                                "amountCent", safeAmountCent(opportunity),
                                "stage", opportunity.getStage()
                        ));
            }
        }
        for (FollowTask task : tasks) {
            if (isCurrentOwnerFollowTask(task, tenantId, ownerScope)
                    && "pending".equals(task.getStatus())
                    && task.getDueAt() != null
                    && task.getDueAt().toLocalDate().isBefore(today)) {
                automationExecutionService.executeObjectTriggeredRules(tenantId, currentUserId,
                        "task_overdue", "task", task.getId(), row("ownerUserId", task.getOwnerUserId()));
            }
        }
    }

    /**
     * 查询即将到期合同，组件缺失时返回空列表以兼容旧测试构造器。
     */
    private List<Map<String, Object>> expiringContracts(Long tenantId, Long currentUserId, String roleCode) {
        TenantContractRenewalService service = contractRenewalServiceProvider == null
                ? null : contractRenewalServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.expiringContracts(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询工单 SLA 风险，组件缺失时返回空列表以兼容未启用工单模块的租户。
     */
    private List<Map<String, Object>> ticketRiskRows(Long tenantId, Long currentUserId, String roleCode) {
        TenantTicketSlaService service = tenantTicketSlaServiceProvider == null
                ? null : tenantTicketSlaServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.ticketRiskRows(tenantId, currentUserId, roleCode);
    }

    /**
     * 汇总工作台风险摘要，停滞商机与逾期预计成交同时进入销售风险等级判断。
     */
    private Map<String, Object> crmRiskSummary(Map<String, Object> expectedRevenue,
                                               List<Map<String, Object>> stagnantOpportunities) {
        int overdueExpectedCount = intValue(expectedRevenue.get("overdueExpectedCount"));
        int stagnantCount = stagnantOpportunities == null ? 0 : stagnantOpportunities.size();
        String riskLevel = overdueExpectedCount + stagnantCount >= 3 ? "high"
                : overdueExpectedCount + stagnantCount > 0 ? "medium" : "low";
        return row(
                "riskLevel", riskLevel,
                "noContactCustomerCount", 0,
                "overdueExpectedOpportunityCount", overdueExpectedCount,
                "overdueExpectedAmountCent", expectedRevenue.get("overdueExpectedAmountCent"),
                "stagnantOpportunityCount", stagnantCount
        );
    }

    /**
     * 校验销售工作台套餐权益，免费套餐不能读取付费 CRM 驾驶舱。
     */
    private Plan ensurePaidCrmFeatureEnabled(Long tenantId) {
        Subscription subscription = requireSubscriptionMapper().selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        Plan plan = subscription == null ? null : requirePlanMapper().selectById(subscription.getPlanCode());
        if (subscription == null || plan == null || "free".equals(plan.getCode())) {
            throw new IllegalStateException("当前套餐未开通销售工作台");
        }
        return plan;
    }

    /**
     * 计算当前角色可读取的最小负责人范围，owner/admin 看全租户，普通成员只看本人。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) ? null : currentUserId;
    }

    /**
     * 构造商机查询条件，始终绑定租户并按普通成员负责人范围收敛。
     */
    private QueryWrapper<Opportunity> tenantOpportunityQuery(Long tenantId, Long ownerScope) {
        QueryWrapper<Opportunity> query = new QueryWrapper<Opportunity>().eq("tenant_id", tenantId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        return query;
    }

    /**
     * 构造跟进任务查询条件，销售工作台只需要当前租户和当前可见负责人范围内的任务。
     */
    private QueryWrapper<FollowTask> followTaskQuery(Long tenantId, Long ownerScope) {
        QueryWrapper<FollowTask> query = new QueryWrapper<FollowTask>().eq("tenant_id", tenantId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        return query;
    }

    /**
     * 加载租户 CRM 设置，缺失时返回默认设置，避免新租户首次进入工作台失败。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        TenantCrmSettingMapper mapper = tenantCrmSettingMapper();
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(mapper, "销售工作台配置数据源不可用");
        }
        if (mapper == null) {
            return defaultCrmSetting(tenantId);
        }
        TenantCrmSetting setting = mapper.selectOne(new QueryWrapper<TenantCrmSetting>().eq("tenant_id", tenantId));
        return setting == null ? defaultCrmSetting(tenantId) : setting;
    }

    /**
     * 注入统一运行模式守卫，真实模式工作台不能用内存默认配置伪装正常响应。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 创建默认 CRM 设置对象，默认值与租户设置服务保持一致。
     */
    private TenantCrmSetting defaultCrmSetting(Long tenantId) {
        return new TenantCrmSetting(null, tenantId, DEFAULT_STALE_CUSTOMER_DAYS, 0L,
                DEFAULT_DUE_SOON_TASK_HOURS, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS,
                DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT, DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT, null);
    }

    /**
     * 二次过滤商机租户和负责人范围，防御异常 Mapper 或测试桩返回越界数据。
     */
    private List<Opportunity> filterCurrentOwnerOpportunities(List<Opportunity> opportunities, Long tenantId,
                                                              Long ownerScope) {
        List<Opportunity> rows = new ArrayList<>();
        if (opportunities == null) {
            return rows;
        }
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)) {
                rows.add(opportunity);
            }
        }
        return rows;
    }

    /**
     * 二次过滤任务租户和负责人范围，避免工作台今日待办混入其他租户任务。
     */
    private List<FollowTask> filterCurrentOwnerFollowTasks(List<FollowTask> tasks, Long tenantId, Long ownerScope) {
        List<FollowTask> rows = new ArrayList<>();
        if (tasks == null) {
            return rows;
        }
        for (FollowTask task : tasks) {
            if (isCurrentOwnerFollowTask(task, tenantId, ownerScope)) {
                rows.add(task);
            }
        }
        return rows;
    }

    /**
     * 按销售阶段聚合商机数量和金额，保持前端漏斗顺序稳定。
     */
    private List<Map<String, Object>> opportunityStageRows(List<Opportunity> opportunities, List<Map<String, Object>> stages) {
        List<Map<String, Object>> rows = new ArrayList<>();
        int firstStageCount = -1;
        for (Map<String, Object> stageRow : stages) {
            String stage = String.valueOf(stageRow.get("stageCode"));
            int count = 0;
            long amountCent = 0L;
            for (Opportunity opportunity : opportunities) {
                if (stage.equals(opportunity.getStage())) {
                    count++;
                    amountCent += safeAmountCent(opportunity);
                }
            }
            if (firstStageCount < 0) {
                firstStageCount = count;
            }
            rows.add(row("stage", stage, "stageName", stageRow.get("stageName"),
                    "winProbability", safeWinProbability(stageRow),
                    "conversionRate", percent(count, Math.max(firstStageCount, 1)),
                    "count", count, "amountCent", amountCent));
        }
        return rows;
    }

    /**
     * 返回今日待办任务，工作台只展示 pending 且截止日期不晚于今天的可行动项。
     */
    private List<Map<String, Object>> todayFollowRows(List<FollowTask> tasks) {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (FollowTask task : tasks) {
            if (!"pending".equals(task.getStatus()) || task.getDueAt() == null
                    || task.getDueAt().toLocalDate().isAfter(today)) {
                continue;
            }
            rows.add(row(
                    "id", task.getId(),
                    "ownerUserId", task.getOwnerUserId(),
                    "sourceType", task.getSourceType(),
                    "sourceId", task.getSourceId(),
                    "title", task.getTitle(),
                    "content", task.getContent(),
                    "dueAt", task.getDueAt(),
                    "status", task.getStatus(),
                    "overdue", task.getDueAt().toLocalDate().isBefore(today)
            ));
        }
        return rows;
    }

    /**
     * 汇总销售目标完成情况，优先用租户月目标，金额口径只统计本月赢单。
     */
    private Map<String, Object> salesGoalSummary(Long tenantId, List<Opportunity> opportunities, Long ownerScope,
                                                 TenantCrmSetting crmSetting) {
        Long monthlyGoalAmountCent = crmSetting.getMonthlySalesGoalCent();
        if (monthlyGoalAmountCent == null) {
            monthlyGoalAmountCent = 0L;
        }
        long monthWonAmountCent = sumMonthWonOpportunityAmount(opportunities, tenantId, ownerScope);
        int attainmentRate = monthlyGoalAmountCent <= 0 ? 0 : percent(monthWonAmountCent, monthlyGoalAmountCent);
        return row(
                "monthlyGoalAmountCent", monthlyGoalAmountCent,
                "monthWonAmountCent", monthWonAmountCent,
                "attainmentRate", attainmentRate,
                "goalStatus", salesGoalStatus(monthlyGoalAmountCent, attainmentRate)
        );
    }

    /**
     * 汇总当前可见范围的重点客户数量，支持工作台顶部风险概览。
     */
    private Map<String, Object> priorityCustomerSummary(Long tenantId, Long ownerScope) {
        List<Customer> customers = requireCustomerMapper().selectList(customerQuery(tenantId, ownerScope));
        int vipCount = 0;
        int highCount = 0;
        if (customers != null) {
            for (Customer customer : customers) {
                if (!isCurrentOwnerCustomer(customer, tenantId, ownerScope)) {
                    continue;
                }
                if ("vip".equals(customer.getPriority())) {
                    vipCount++;
                } else if ("high".equals(customer.getPriority())) {
                    highCount++;
                }
            }
        }
        return row("vipCount", vipCount, "highCount", highCount, "priorityCustomerCount", vipCount + highCount);
    }

    /**
     * 构造客户查询条件，始终绑定租户和当前可见负责人范围。
     */
    private QueryWrapper<Customer> customerQuery(Long tenantId, Long ownerScope) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        return query;
    }

    /**
     * 汇总预计成交金额，按开放商机、预计成交日期和漏斗阶段权重输出销售预测。
     */
    private Map<String, Object> expectedRevenueSummary(List<Opportunity> opportunities, Long tenantId,
                                                       Long ownerScope) {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        List<TenantOpportunityForecastCalculationService.OpportunityForecastSummary> summaries =
                forecastCalculationService().summarizeOpportunities(tenantId, opportunities,
                        ownerScopeIds(ownerScope), monthStart, nextMonthStart.minusDays(1));
        long monthExpectedAmountCent = 0L;
        long weightedExpectedAmountCent = 0L;
        long overdueExpectedAmountCent = 0L;
        int monthExpectedCount = 0;
        int overdueExpectedCount = 0;
        for (TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary : summaries) {
            if (!summary.isOpen() || summary.getExpectedCloseDate() == null) {
                continue;
            }
            // 加权预测只计算尚未逾期的开放商机，逾期预计成交额单独进入风险口径。
            if (!summary.isOverdue()) {
                weightedExpectedAmountCent += summary.getForecastAmountCent();
            }
            if (summary.isInPeriod()) {
                monthExpectedAmountCent += summary.getOpenAmountCent();
                monthExpectedCount++;
            }
            if (summary.isOverdue()) {
                overdueExpectedAmountCent += summary.getOpenAmountCent();
                overdueExpectedCount++;
            }
        }
        return row(
                "monthExpectedAmountCent", monthExpectedAmountCent,
                "monthExpectedCount", monthExpectedCount,
                "weightedExpectedAmountCent", weightedExpectedAmountCent,
                "overdueExpectedAmountCent", overdueExpectedAmountCent,
                "overdueExpectedCount", overdueExpectedCount
        );
    }

    /**
     * 识别阶段停留超过建议天数的开放商机，帮助销售优先处理长时间卡在当前阶段的机会。
     */
    private List<Map<String, Object>> stagnantOpportunityRows(Long tenantId, Long ownerScope,
                                                              List<Opportunity> opportunities,
                                                              List<Map<String, Object>> stages) {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<Long, OpportunityStageHistory> currentStageHistories = latestCurrentStageHistories(tenantId, opportunities);
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    || !"open".equals(opportunity.getStatus())) {
                continue;
            }
            int stayLimitDays = stageStayLimitDays(opportunity.getStage(), stages);
            if (stayLimitDays <= 0) {
                continue;
            }
            LocalDateTime stageEnteredAt = stageEnteredAt(opportunity, currentStageHistories.get(opportunity.getId()));
            long stayDays = stageEnteredAt == null ? 0 : ChronoUnit.DAYS.between(stageEnteredAt.toLocalDate(), today);
            if (stayDays > stayLimitDays) {
                rows.add(row(
                        "id", opportunity.getId(),
                        "name", opportunity.getName(),
                        "customerId", opportunity.getCustomerId(),
                        "ownerUserId", opportunity.getOwnerUserId(),
                        "stage", opportunity.getStage(),
                        "stageName", stageDisplayName(opportunity.getStage(), stages),
                        "stayDays", stayDays,
                        "stayLimitDays", stayLimitDays,
                        "amountCent", safeAmountCent(opportunity)
                ));
            }
        }
        return rows;
    }

    /**
     * 按商机当前阶段挑选最新进入记录，避免历史阶段反复进出时误用旧时间。
     */
    private Map<Long, OpportunityStageHistory> latestCurrentStageHistories(Long tenantId, List<Opportunity> opportunities) {
        Map<Long, OpportunityStageHistory> histories = new LinkedHashMap<>();
        OpportunityStageHistoryMapper mapper = opportunityStageHistoryMapper();
        if (mapper == null || opportunities == null || opportunities.isEmpty()) {
            return histories;
        }
        List<OpportunityStageHistory> rows = mapper.selectList(new QueryWrapper<OpportunityStageHistory>()
                .eq("tenant_id", tenantId));
        if (rows == null) {
            return histories;
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity == null || opportunity.getId() == null) {
                continue;
            }
            for (OpportunityStageHistory history : rows) {
                if (!isCurrentStageHistory(tenantId, opportunity, history)) {
                    continue;
                }
                OpportunityStageHistory previous = histories.get(opportunity.getId());
                if (previous == null || isAfter(history.getChangedAt(), previous.getChangedAt())) {
                    histories.put(opportunity.getId(), history);
                }
            }
        }
        return histories;
    }

    /**
     * 判断阶段历史是否对应商机当前阶段，租户和商机编号都必须匹配。
     */
    private boolean isCurrentStageHistory(Long tenantId, Opportunity opportunity, OpportunityStageHistory history) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && opportunity.getId().equals(history.getOpportunityId())
                && opportunity.getStage() != null
                && opportunity.getStage().equals(history.getToStage());
    }

    /**
     * 历史记录缺失时回落到商机更新时间，再回落到创建时间，兼容旧商机数据。
     */
    private LocalDateTime stageEnteredAt(Opportunity opportunity, OpportunityStageHistory history) {
        if (history != null && history.getChangedAt() != null) {
            return history.getChangedAt();
        }
        if (opportunity.getUpdatedAt() != null) {
            return opportunity.getUpdatedAt();
        }
        return opportunity.getCreatedAt();
    }

    /**
     * 返回阶段建议停留天数，0 或空值表示该阶段不启用停滞风险。
     */
    private int stageStayLimitDays(String stage, List<Map<String, Object>> stages) {
        for (Map<String, Object> stageRow : stages) {
            if (stage != null && stage.equals(stageRow.get("stageCode"))) {
                return intValue(stageRow.get("stayLimitDays"));
            }
        }
        return 0;
    }

    /**
     * 返回阶段展示名称，优先使用租户配置，缺失时回落到旧默认名称。
     */
    private String stageDisplayName(String stage, List<Map<String, Object>> stages) {
        for (Map<String, Object> stageRow : stages) {
            if (stage != null && stage.equals(stageRow.get("stageCode"))) {
                return String.valueOf(stageRow.get("stageName"));
            }
        }
        return opportunityStageName(stage);
    }

    /**
     * 按负责人聚合专业版销售指标，用于团队销售工作台横向比较。
     */
    private List<Map<String, Object>> opportunityOwnerRows(List<Opportunity> opportunities) {
        Map<Long, Map<String, Object>> ownerRows = new LinkedHashMap<>();
        for (Opportunity opportunity : opportunities) {
            Long ownerUserId = opportunity.getOwnerUserId();
            Map<String, Object> ownerRow = ownerRows.get(ownerUserId);
            if (ownerRow == null) {
                ownerRow = row("ownerUserId", ownerUserId, "ownerName", actorName(ownerUserId),
                        "openCount", 0, "openAmountCent", 0L, "wonAmountCent", 0L);
                ownerRows.put(ownerUserId, ownerRow);
            }
            if ("open".equals(opportunity.getStatus())) {
                ownerRow.put("openCount", (Integer) ownerRow.get("openCount") + 1);
                ownerRow.put("openAmountCent", (Long) ownerRow.get("openAmountCent") + safeAmountCent(opportunity));
            }
            if ("won".equals(opportunity.getStatus())) {
                ownerRow.put("wonAmountCent", (Long) ownerRow.get("wonAmountCent") + safeAmountCent(opportunity));
            }
        }
        return new ArrayList<>(ownerRows.values());
    }

    /**
     * 查询成员个人销售目标，普通成员目标优先于租户平均目标。
     */
    private Map<Long, MemberSalesTarget> memberSalesTargetsByOwner(Long tenantId, String targetMonth, Long ownerScope) {
        Map<Long, MemberSalesTarget> targets = new LinkedHashMap<>();
        MemberSalesTargetMapper mapper = memberSalesTargetMapper();
        if (mapper == null) {
            return targets;
        }
        QueryWrapper<MemberSalesTarget> query = new QueryWrapper<MemberSalesTarget>()
                .eq("tenant_id", tenantId)
                .eq("target_month", targetMonth);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        List<MemberSalesTarget> rows = mapper.selectList(query);
        if (rows == null) {
            return targets;
        }
        for (MemberSalesTarget target : rows) {
            if (target != null && tenantId.equals(target.getTenantId())
                    && targetMonth.equals(target.getTargetMonth())
                    && (ownerScope == null || ownerScope.equals(target.getOwnerUserId()))) {
                targets.put(target.getOwnerUserId(), target);
            }
        }
        return targets;
    }

    /**
     * 汇总本月赢单金额，当前模型用 updatedAt 表示最近阶段变更时间。
     */
    private long sumMonthWonOpportunityAmount(List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        long amountCent = 0L;
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "won".equals(opportunity.getStatus())
                    && isDateTimeInRange(opportunity.getUpdatedAt(), monthStart, nextMonthStart)) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 统计推进中商机金额，用于销售工作台核心摘要。
     */
    private long sumOpenOpportunityAmount(List<Opportunity> opportunities) {
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 统计推进中商机数量，用于销售工作台核心摘要。
     */
    private int countOpenOpportunities(List<Opportunity> opportunities) {
        int count = 0;
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计逾期预计成交商机数量，支持专业版销售风险提醒。
     */
    private int countOverdueOpportunities(List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "open".equals(opportunity.getStatus())
                    && opportunity.getExpectedCloseDate() != null
                    && opportunity.getExpectedCloseDate().isBefore(today)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计赢单金额，用于专业版团队指标。
     */
    private long sumWonOpportunityAmount(List<Opportunity> opportunities) {
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if ("won".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 判断商机是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerOpportunity(Opportunity opportunity, Long tenantId, Long ownerScope) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && (ownerScope == null || ownerScope.equals(opportunity.getOwnerUserId()));
    }

    /**
     * 判断任务是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerFollowTask(FollowTask task, Long tenantId, Long ownerScope) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && (ownerScope == null || ownerScope.equals(task.getOwnerUserId()));
    }

    /**
     * 判断客户是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerCustomer(Customer customer, Long tenantId, Long ownerScope) {
        return customer != null
                && tenantId.equals(customer.getTenantId())
                && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()));
    }

    /**
     * 判断日期时间是否落在左闭右开的日期区间内。
     */
    private boolean isDateTimeInRange(LocalDateTime value, LocalDate startInclusive, LocalDate endExclusive) {
        if (value == null) {
            return false;
        }
        LocalDate date = value.toLocalDate();
        return !date.isBefore(startInclusive) && date.isBefore(endExclusive);
    }

    /**
     * 将工作台旧单负责人范围转换为统一预测服务使用的负责人集合。
     */
    private List<Long> ownerScopeIds(Long ownerScope) {
        return ownerScope == null ? null : Collections.singletonList(ownerScope);
    }

    /**
     * 读取租户销售阶段配置，组件缺失或未配置时回落到工作台默认五阶段。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> salesStageRows(Long tenantId) {
        TenantSalesProcessService salesProcessService = salesProcessService();
        if (salesProcessService == null) {
            return defaultSalesStageRows();
        }
        Object stages = salesProcessService.tenantSalesProcess(tenantId).get("stages");
        if (!(stages instanceof List) || ((List<?>) stages).isEmpty()) {
            return defaultSalesStageRows();
        }
        return (List<Map<String, Object>>) stages;
    }

    /**
     * 构造默认漏斗阶段，兼容未启用销售流程配置服务的旧启动路径。
     */
    private List<Map<String, Object>> defaultSalesStageRows() {
        List<Map<String, Object>> stages = new ArrayList<>();
        stages.add(row("stageCode", "qualified", "stageName", "已确认需求", "winProbability", 30));
        stages.add(row("stageCode", "proposal", "stageName", "方案报价", "winProbability", 55));
        stages.add(row("stageCode", "negotiation", "stageName", "商务谈判", "winProbability", 75));
        stages.add(row("stageCode", "won", "stageName", "赢单", "winProbability", 100));
        stages.add(row("stageCode", "lost", "stageName", "输单", "winProbability", 0));
        return stages;
    }

    private int safeWinProbability(Map<String, Object> stageRow) {
        Object value = stageRow.get("winProbability");
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0;
        }
        return Integer.parseInt(String.valueOf(value));
    }

    /**
     * 将接口配置中的整数值安全转换，空值或非法值按 0 处理。
     */
    private int intValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0;
        }
        return Integer.parseInt(String.valueOf(value));
    }

    /**
     * 比较两个可为空时间，空时间视为更早，避免脏历史阻断最新记录选择。
     */
    private boolean isAfter(LocalDateTime candidate, LocalDateTime base) {
        if (candidate == null) {
            return false;
        }
        return base == null || candidate.isAfter(base);
    }

    private TenantSalesProcessService salesProcessService() {
        return salesProcessServiceProvider == null ? null : salesProcessServiceProvider.getIfAvailable();
    }

    /**
     * 获取统一预测计算服务，未注入时使用销售流程配置构造兼容实例。
     */
    private TenantOpportunityForecastCalculationService forecastCalculationService() {
        TenantOpportunityForecastCalculationService service = forecastCalculationServiceProvider == null
                ? null : forecastCalculationServiceProvider.getIfAvailable();
        return service == null
                ? new TenantOpportunityForecastCalculationService(salesProcessServiceProvider)
                : service;
    }

    private OpportunityStageHistoryMapper opportunityStageHistoryMapper() {
        return opportunityStageHistoryMapperProvider == null ? null : opportunityStageHistoryMapperProvider.getIfAvailable();
    }

    /**
     * 判断销售目标状态，0 目标视为未配置，达到 100% 后才标记完成。
     */
    private String salesGoalStatus(Long monthlyGoalAmountCent, int attainmentRate) {
        if (monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0) {
            return "notConfigured";
        }
        if (attainmentRate >= 100) {
            return "achieved";
        }
        if (attainmentRate >= 80) {
            return "near";
        }
        return "behind";
    }

    /**
     * 读取成员目标金额，历史空值按 0 处理。
     */
    private long safeTargetAmountCent(MemberSalesTarget target) {
        return target == null || target.getTargetAmountCent() == null ? 0L : target.getTargetAmountCent();
    }

    /**
     * 金额字段兜底为 0，避免历史脏数据导致聚合异常。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 读取长期未跟进阈值，历史空值使用默认 30 天。
     */
    private int safeStaleCustomerDays(TenantCrmSetting setting) {
        return setting.getStaleCustomerDays() == null ? DEFAULT_STALE_CUSTOMER_DAYS : setting.getStaleCustomerDays();
    }

    /**
     * 读取临近任务提醒小时，历史空值使用默认 24 小时。
     */
    private int safeDueSoonTaskHours(TenantCrmSetting setting) {
        return setting.getDueSoonTaskHours() == null ? DEFAULT_DUE_SOON_TASK_HOURS : setting.getDueSoonTaskHours();
    }

    /**
     * 读取预计成交提醒天数，历史空值使用默认 7 天。
     */
    private int safeOpportunityCloseReminderDays(TenantCrmSetting setting) {
        return setting.getOpportunityCloseReminderDays() == null
                ? DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS
                : setting.getOpportunityCloseReminderDays();
    }

    /**
     * 读取客户优先级评分权重，历史空值使用默认值。
     */
    private int safeCustomerPriorityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerPriorityScoreWeight() == null
                ? DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT
                : setting.getCustomerPriorityScoreWeight();
    }

    /**
     * 读取客户未跟进评分权重，历史空值使用默认值。
     */
    private int safeCustomerUnfollowedScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerUnfollowedScoreWeight() == null
                ? DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT
                : setting.getCustomerUnfollowedScoreWeight();
    }

    /**
     * 读取客户商机评分权重，历史空值使用默认值。
     */
    private int safeCustomerOpportunityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerOpportunityScoreWeight() == null
                ? DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT
                : setting.getCustomerOpportunityScoreWeight();
    }

    /**
     * 计算百分比，使用四舍五入整数，避免前端重复处理小数精度。
     */
    private int percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 100.0f / denominator);
    }

    /**
     * 返回商机阶段展示名，保持接口语义与销售漏斗一致。
     */
    private String opportunityStageName(String stage) {
        if ("qualified".equals(stage)) {
            return "已确认需求";
        }
        if ("proposal".equals(stage)) {
            return "方案报价";
        }
        if ("negotiation".equals(stage)) {
            return "商务谈判";
        }
        if ("won".equals(stage)) {
            return "赢单";
        }
        if ("lost".equals(stage)) {
            return "输单";
        }
        return stage;
    }

    /**
     * 查询成员展示名，展示名称组件不可用时保留用户编号占位便于排查。
     */
    private String actorName(Long userId) {
        if (displayNameResolver == null) {
            return "用户-" + userId;
        }
        String name = displayNameResolver.actorName(userId);
        return name == null ? "用户-" + userId : name;
    }

    /**
     * 构造有序 Map，保持接口响应字段顺序稳定。
     */
    private Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }

    /**
     * 获取套餐 Mapper，销售工作台权益校验不能在缺少依赖时静默放行。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper mapper = planMapperProvider == null ? null : planMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("套餐数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取订阅 Mapper，销售工作台必须基于当前租户订阅做服务端校验。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper，工作台漏斗和预测必须从当前租户商机表读取。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取跟进任务 Mapper，工作台今日行动必须从当前租户任务表读取。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取客户 Mapper，重点客户摘要必须基于当前租户客户表聚合。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取可选成员目标 Mapper，组件缺失时工作台个人目标回落到租户目标。
     */
    private MemberSalesTargetMapper memberSalesTargetMapper() {
        return memberSalesTargetMapperProvider == null ? null : memberSalesTargetMapperProvider.getIfAvailable();
    }

    /**
     * 获取可选 CRM 设置 Mapper，组件缺失时使用默认工作台阈值。
     */
    private TenantCrmSettingMapper tenantCrmSettingMapper() {
        return tenantCrmSettingMapperProvider == null ? null : tenantCrmSettingMapperProvider.getIfAvailable();
    }
}
