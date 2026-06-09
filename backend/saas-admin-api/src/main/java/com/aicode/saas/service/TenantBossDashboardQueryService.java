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
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户老板看板查询服务，作为租户后台经营驾驶舱指标读取的独立业务入口。
 */
@Service
public class TenantBossDashboardQueryService {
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
    private final ConsoleDisplayNameResolver displayNameResolver;
    private TenantBossDashboardScopeService dashboardScopeService;
    private ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;
    private ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider;

    /**
     * 注入老板看板查询依赖，所有指标都在租户业务服务内按租户边界和负责人范围聚合。
     */
    @Autowired
    public TenantBossDashboardQueryService(ObjectProvider<PlanMapper> planMapperProvider,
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
                tenantCrmSettingMapperProvider, displayNameResolver, null);
    }

    /**
     * 注入老板看板查询依赖和销售流程配置依赖，报表漏斗可按租户自定义阶段展示。
     */
    public TenantBossDashboardQueryService(ObjectProvider<PlanMapper> planMapperProvider,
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
        this.dashboardScopeService = new TenantBossDashboardScopeService(null, tenantMemberMapperProvider, null);
    }

    /**
     * 注入 CRM 数据范围依赖，老板看板和团队报表必须按角色数据范围收敛负责人集合。
     */
    @Autowired(required = false)
    public void setDataScopeDependencies(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                         ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
        this.dashboardScopeService = new TenantBossDashboardScopeService(rbacPermissionServiceProvider,
                tenantMemberMapperProvider, tenantDepartmentMapperProvider);
    }

    /**
     * 注入统一预测计算服务，老板看板月度预测金额与工作台和报表中心使用同一阶段赢率。
     */
    @Autowired(required = false)
    public void setForecastCalculationServiceProvider(
            ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider) {
        this.forecastCalculationServiceProvider = forecastCalculationServiceProvider;
    }

    /**
     * 查询老板看板汇总指标，直接在租户老板看板服务内按套餐权益和负责人范围聚合核心经营指标。
     */
    public Map<String, Object> tenantBossDashboardSummary(Long tenantId, Long currentUserId, String roleCode) {
        Plan plan = ensureBossDashboardEnabled(tenantId);
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode);
        List<Lead> leads = filterCurrentOwnerLeads(requireLeadMapper().selectList(tenantLeadQuery(tenantId,
                ownerScope)), tenantId, ownerScope);
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(bossDashboardFollowTaskQuery(tenantId,
                ownerScope));
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper().selectList(
                tenantOpportunityQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        return row(
                "planCode", plan.getCode(),
                "planName", plan.getName(),
                "todayNewLeadCount", countTodayNewLeads(leads, tenantId, ownerScope),
                "todayFollowedCount", countTodayCompletedFollowTasks(tasks, tenantId, ownerScope),
                "overdueFollowCount", countOverdueFollowTasks(tasks, tenantId, ownerScope),
                "monthWonAmountCent", sumMonthWonOpportunityAmount(opportunities, tenantId, ownerScope),
                "monthExpectedAmountCent", sumMonthExpectedOpportunityAmount(opportunities, tenantId, ownerScope),
                "monthForecastAmountCent", sumMonthForecastOpportunityAmount(opportunities, tenantId, ownerScope),
                "highRiskOpportunityCount", countHighRiskOpportunities(opportunities, tenantId, ownerScope)
        );
    }

    /**
     * 查询成员销售排行，按当前租户 active 成员和最小负责人范围聚合团队经营指标。
     */
    public List<Map<String, Object>> tenantBossDashboardMemberRanking(Long tenantId, Long currentUserId,
                                                                      String roleCode) {
        ensureBossDashboardEnabled(tenantId);
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode);
        Map<Long, Map<String, Object>> ownerRows = bossDashboardOwnerRows(tenantId, ownerScope);
        List<Lead> leads = requireLeadMapper().selectList(tenantLeadQuery(tenantId, ownerScope));
        List<Customer> customers = requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, ownerScope));
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(bossDashboardFollowTaskQuery(tenantId,
                ownerScope));
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(tenantOpportunityQuery(tenantId,
                null, ownerScope));
        fillBossDashboardLeadCounts(ownerRows, leads, tenantId, ownerScope);
        fillBossDashboardCustomerCounts(ownerRows, customers, tenantId, ownerScope);
        fillBossDashboardFollowCounts(ownerRows, tasks, tenantId, ownerScope);
        fillBossDashboardOpportunityAmounts(ownerRows, opportunities, tenantId, ownerScope);
        fillBossDashboardTargetStats(ownerRows, opportunities, tenantId, ownerScope);
        return new ArrayList<>(ownerRows.values());
    }

    /**
     * 查询转化统计，直接按当前租户和角色负责人范围聚合线索、客户和商机漏斗。
     */
    public Map<String, Object> tenantBossDashboardConversionStats(Long tenantId, Long currentUserId,
                                                                  String roleCode) {
        ensureBossDashboardEnabled(tenantId);
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode);
        List<Lead> leads = filterCurrentOwnerLeads(requireLeadMapper().selectList(tenantLeadQuery(tenantId,
                ownerScope)), tenantId, ownerScope);
        List<Customer> customers = filterCurrentOwnerCustomers(requireCustomerMapper().selectList(
                tenantCustomerQuery(tenantId, ownerScope)), tenantId, ownerScope);
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper().selectList(
                tenantOpportunityQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        int convertedLeadCount = countConvertedLeads(leads);
        int opportunityCustomerCount = countOpportunityCustomers(opportunities);
        int wonOpportunityCount = countWonOpportunities(opportunities);
        return row(
                "leadCount", leads.size(),
                "convertedLeadCount", convertedLeadCount,
                "leadToCustomerRate", percent(convertedLeadCount, leads.size()),
                "customerCount", customers.size(),
                "opportunityCustomerCount", opportunityCustomerCount,
                "customerToOpportunityRate", percent(opportunityCustomerCount, customers.size()),
                "opportunityCount", opportunities.size(),
                "wonOpportunityCount", wonOpportunityCount,
                "winRate", percent(wonOpportunityCount, opportunities.size()),
                "stageStats", opportunityStageRows(tenantId, opportunities),
                "sourceStats", leadSourceConversionRows(leads)
        );
    }

    /**
     * 查询丢单原因统计，直接按套餐权益、租户和当前角色负责人范围聚合输单商机。
     */
    public List<Map<String, Object>> tenantBossDashboardLossReasonStats(Long tenantId, Long currentUserId,
                                                                        String roleCode) {
        ensureBossDashboardEnabled(tenantId);
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode);
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(tenantOpportunityQuery(tenantId, "lost",
                ownerScope));
        return lossReasonRows(filterCurrentOwnerOpportunities(opportunities, tenantId, ownerScope));
    }

    /**
     * 查询输单复盘统计，支持按成员、阶段和来源预留筛选，当前商机模型先覆盖成员与阶段维度。
     */
    public Map<String, Object> tenantBossDashboardLostReviewStats(Long tenantId, Long currentUserId,
                                                                  String roleCode, Long ownerUserId,
                                                                  String stage, String source) {
        ensureBossDashboardEnabled(tenantId);
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode);
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper()
                .selectList(tenantOpportunityQuery(tenantId, "lost", ownerScope)), tenantId, ownerScope);
        List<Opportunity> filtered = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            if (ownerUserId != null && !ownerUserId.equals(opportunity.getOwnerUserId())) {
                continue;
            }
            if (stage != null && !stage.trim().isEmpty() && !stage.equals(opportunity.getStage())) {
                continue;
            }
            filtered.add(opportunity);
        }
        return row("closeTypeStats", closeTypeRows(filtered),
                "competitorStats", competitorRows(filtered), "reviews", lostReviewRows(filtered));
    }

    /**
     * 校验老板看板套餐权益，避免未开通高级报表的租户读取敏感团队统计。
     */
    private Plan ensureBossDashboardEnabled(Long tenantId) {
        Subscription subscription = requireSubscriptionMapper().selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        Plan plan = subscription == null ? null : requirePlanMapper().selectById(subscription.getPlanCode());
        if (subscription == null || plan == null || "free".equals(plan.getCode())
                || !plan.isAnalyticsEnabled() || !"advanced".equals(plan.getReportLevel())) {
            throw new IllegalStateException("当前套餐未开通老板看板");
        }
        return plan;
    }

    /**
     * 计算当前角色可读取的最小负责人范围，owner/admin 可读全租户，普通成员只能读本人。
     */
    private List<Long> effectiveCrmOwnerScope(Long tenantId, Long currentUserId, String roleCode) {
        return dashboardScopeService.readableOwnerScope(tenantId, currentUserId, roleCode);
    }

    /**
     * 构造输单商机查询条件，始终绑定租户和输单状态，再叠加普通成员负责人范围。
     */
    private QueryWrapper<Opportunity> tenantOpportunityQuery(Long tenantId, String status, List<Long> ownerScope) {
        return dashboardScopeService.opportunityQuery(tenantId, status, ownerScope);
    }

    /**
     * 构造线索查询条件，转化统计必须始终绑定租户和最小负责人范围。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.leadQuery(tenantId, ownerScope);
    }

    /**
     * 构造老板看板跟进任务查询条件，保留已完成和待处理任务以同时支持今日完成与逾期风险统计。
     */
    private QueryWrapper<FollowTask> bossDashboardFollowTaskQuery(Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.followTaskQuery(tenantId, ownerScope);
    }

    /**
     * 构造客户查询条件，转化统计必须始终绑定租户和最小负责人范围。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.customerQuery(tenantId, ownerScope);
    }

    /**
     * 二次过滤当前租户和负责人范围内的线索，防御异常 Mapper 返回越界数据。
     */
    private List<Lead> filterCurrentOwnerLeads(List<Lead> leads, Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.filterLeads(leads, tenantId, ownerScope);
    }

    /**
     * 二次过滤当前租户和负责人范围内的客户，防御异常 Mapper 返回越界数据。
     */
    private List<Customer> filterCurrentOwnerCustomers(List<Customer> customers, Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.filterCustomers(customers, tenantId, ownerScope);
    }

    /**
     * 二次过滤当前租户和负责人范围，防御异常 Mapper 或测试桩返回越界数据。
     */
    private List<Opportunity> filterCurrentOwnerOpportunities(List<Opportunity> opportunities, Long tenantId,
                                                              List<Long> ownerScope) {
        return dashboardScopeService.filterOpportunities(opportunities, tenantId, ownerScope);
    }

    /**
     * 初始化老板看板成员排行行，普通成员只保留本人，避免通过排行接口扩大团队视图。
     */
    private Map<Long, Map<String, Object>> bossDashboardOwnerRows(Long tenantId, List<Long> ownerScope) {
        Map<Long, Map<String, Object>> rows = new LinkedHashMap<>();
        List<TenantMember> members = requireTenantMemberMapper().selectList(tenantMemberQuery(tenantId));
        if (members != null) {
            for (TenantMember member : members) {
                if (member == null || !tenantId.equals(member.getTenantId()) || !"active".equals(member.getStatus())) {
                    continue;
                }
                Long ownerUserId = member.getUserId();
                if (!ownerMatches(ownerScope, ownerUserId)) {
                    continue;
                }
                rows.put(ownerUserId, bossDashboardOwnerRow(ownerUserId, actorName(ownerUserId),
                        member.getRoleCode()));
            }
        }
        if (ownerScope != null) {
            for (Long ownerUserId : ownerScope) {
                if (!rows.containsKey(ownerUserId)) {
                    rows.put(ownerUserId, bossDashboardOwnerRow(ownerUserId, actorName(ownerUserId), "member"));
                }
            }
        }
        return rows;
    }

    /**
     * 创建成员排行基础行，确保无业务数据的成员也返回完整字段，前端无需判断字段缺失。
     */
    private Map<String, Object> bossDashboardOwnerRow(Long ownerUserId, String ownerName, String roleCode) {
        return row(
                "ownerUserId", ownerUserId,
                "ownerName", ownerName,
                "roleCode", roleCode,
                "leadCount", 0,
                "sevenDayLeadCount", 0,
                "followCount", 0,
                "sevenDayFollowCount", 0,
                "customerNewCount", 0,
                "sevenDayCustomerCount", 0,
                "opportunityAmountCent", 0L,
                "wonAmountCent", 0L,
                "monthlyGoalAmountCent", 0L,
                "personalTargetConfigured", false,
                "targetAttainmentRate", 0,
                "targetGapAmountCent", 0L,
                "targetStatus", "notConfigured",
                "overdueTaskCount", 0
        );
    }

    /**
     * 构造当前租户 active 成员查询条件，成员排行只展示可参与销售协作的成员。
     */
    private QueryWrapper<TenantMember> tenantMemberQuery(Long tenantId) {
        return new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("status", "active")
                .orderByAsc("user_id");
    }

    /**
     * 汇总成员负责线索数，异常 Mapper 返回的其他租户线索会被过滤。
     */
    private void fillBossDashboardLeadCounts(Map<Long, Map<String, Object>> ownerRows,
                                             List<Lead> leads, Long tenantId, List<Long> ownerScope) {
        LocalDate sevenDayStart = LocalDate.now().minusDays(6);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (Lead lead : leads) {
            if (!isCurrentOwnerLead(lead, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(lead.getOwnerUserId());
            if (row == null) {
                continue;
            }
            row.put("leadCount", (Integer) row.get("leadCount") + 1);
            if (isDateTimeInRange(lead.getCreatedAt(), sevenDayStart, tomorrow)) {
                row.put("sevenDayLeadCount", (Integer) row.get("sevenDayLeadCount") + 1);
            }
        }
    }

    /**
     * 汇总本月和近七天新增客户数，客户创建时间作为老板看板成员新增客户口径。
     */
    private void fillBossDashboardCustomerCounts(Map<Long, Map<String, Object>> ownerRows,
                                                 List<Customer> customers, Long tenantId, List<Long> ownerScope) {
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        LocalDate sevenDayStart = LocalDate.now().minusDays(6);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (Customer customer : customers) {
            if (!isCurrentOwnerCustomer(customer, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(customer.getOwnerUserId());
            if (row == null) {
                continue;
            }
            if (isDateTimeInRange(customer.getCreatedAt(), monthStart, nextMonthStart)) {
                row.put("customerNewCount", (Integer) row.get("customerNewCount") + 1);
            }
            if (isDateTimeInRange(customer.getCreatedAt(), sevenDayStart, tomorrow)) {
                row.put("sevenDayCustomerCount", (Integer) row.get("sevenDayCustomerCount") + 1);
            }
        }
    }

    /**
     * 汇总成员已完成跟进次数、近七天跟进次数和逾期未完成任务数。
     */
    private void fillBossDashboardFollowCounts(Map<Long, Map<String, Object>> ownerRows,
                                               List<FollowTask> tasks, Long tenantId, List<Long> ownerScope) {
        LocalDate today = LocalDate.now();
        LocalDate sevenDayStart = today.minusDays(6);
        LocalDate tomorrow = today.plusDays(1);
        for (FollowTask task : tasks) {
            if (!isCurrentOwnerFollowTask(task, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(task.getOwnerUserId());
            if (row == null) {
                continue;
            }
            if ("completed".equals(task.getStatus())) {
                row.put("followCount", (Integer) row.get("followCount") + 1);
                if (isDateTimeInRange(task.getCompletedAt(), sevenDayStart, tomorrow)) {
                    row.put("sevenDayFollowCount", (Integer) row.get("sevenDayFollowCount") + 1);
                }
            }
            if ("pending".equals(task.getStatus()) && task.getDueAt() != null
                    && task.getDueAt().toLocalDate().isBefore(today)) {
                row.put("overdueTaskCount", (Integer) row.get("overdueTaskCount") + 1);
            }
        }
    }

    /**
     * 汇总成员商机总金额和赢单金额，当前按商机负责人归属。
     */
    private void fillBossDashboardOpportunityAmounts(Map<Long, Map<String, Object>> ownerRows,
                                                     List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(opportunity.getOwnerUserId());
            if (row == null) {
                continue;
            }
            row.put("opportunityAmountCent", (Long) row.get("opportunityAmountCent") + safeAmountCent(opportunity));
            if ("won".equals(opportunity.getStatus())) {
                row.put("wonAmountCent", (Long) row.get("wonAmountCent") + safeAmountCent(opportunity));
            }
        }
    }

    /**
     * 为成员排行补充个人目标完成度，未配置个人目标时使用租户月目标平均拆解兜底。
     */
    private void fillBossDashboardTargetStats(Map<Long, Map<String, Object>> ownerRows,
                                              List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
        if (ownerRows.isEmpty()) {
            return;
        }
        Long monthlyGoalAmountCent = monthlySalesGoalCent(tenantId);
        long fallbackGoal = monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0
                ? 0L : monthlyGoalAmountCent / ownerRows.size();
        Map<Long, MemberSalesTarget> personalTargets = memberSalesTargetsByOwner(tenantId,
                YearMonth.now().toString(), ownerScope);
        for (Map.Entry<Long, Map<String, Object>> entry : ownerRows.entrySet()) {
            Long ownerUserId = entry.getKey();
            Map<String, Object> row = entry.getValue();
            MemberSalesTarget personalTarget = personalTargets.get(ownerUserId);
            boolean personalTargetConfigured = personalTarget != null;
            long ownerGoal = personalTargetConfigured ? safeTargetAmountCent(personalTarget) : fallbackGoal;
            long monthWonAmountCent = sumMonthWonOpportunityAmount(opportunities, tenantId,
                    java.util.Collections.singletonList(ownerUserId));
            int attainmentRate = ownerGoal <= 0 ? 0 : percent(monthWonAmountCent, ownerGoal);
            row.put("monthlyGoalAmountCent", ownerGoal);
            row.put("personalTargetConfigured", personalTargetConfigured);
            row.put("targetAttainmentRate", attainmentRate);
            row.put("targetGapAmountCent", ownerGoal <= 0 ? 0L : Math.max(ownerGoal - monthWonAmountCent, 0L));
            row.put("targetStatus", salesGoalStatus(ownerGoal, attainmentRate));
        }
    }

    /**
     * 读取当前租户月度销售目标，设置缺失时返回 0，表示暂未启用目标达成率。
     */
    private Long monthlySalesGoalCent(Long tenantId) {
        TenantCrmSettingMapper mapper = tenantCrmSettingMapper();
        if (mapper == null) {
            return 0L;
        }
        TenantCrmSetting setting = mapper.selectOne(new QueryWrapper<TenantCrmSetting>()
                .eq("tenant_id", tenantId));
        return setting == null || setting.getMonthlySalesGoalCent() == null
                ? 0L : setting.getMonthlySalesGoalCent();
    }

    /**
     * 查询指定月份成员个人目标，按负责人编号索引用于成员排行达成率计算。
     */
    private Map<Long, MemberSalesTarget> memberSalesTargetsByOwner(Long tenantId, String targetMonth, List<Long> ownerScope) {
        Map<Long, MemberSalesTarget> targets = new LinkedHashMap<>();
        MemberSalesTargetMapper mapper = memberSalesTargetMapper();
        if (mapper == null) {
            return targets;
        }
        QueryWrapper<MemberSalesTarget> query = memberSalesTargetQuery(tenantId, targetMonth);
        applyOwnerScope(query, ownerScope);
        List<MemberSalesTarget> rows = mapper.selectList(query);
        if (rows == null) {
            return targets;
        }
        for (MemberSalesTarget target : rows) {
            if (target != null && tenantId.equals(target.getTenantId())
                    && targetMonth.equals(target.getTargetMonth())
                    && ownerMatches(ownerScope, target.getOwnerUserId())) {
                targets.put(target.getOwnerUserId(), target);
            }
        }
        return targets;
    }

    /**
     * 构造成员目标查询条件，所有成员排行目标都必须绑定当前租户和当前月份。
     */
    private QueryWrapper<MemberSalesTarget> memberSalesTargetQuery(Long tenantId, String targetMonth) {
        return new QueryWrapper<MemberSalesTarget>()
                .eq("tenant_id", tenantId)
                .eq("target_month", targetMonth);
    }

    /**
     * 读取成员目标金额，历史空值按 0 处理，避免旧数据影响老板看板加载。
     */
    private long safeTargetAmountCent(MemberSalesTarget target) {
        return target == null || target.getTargetAmountCent() == null ? 0L : target.getTargetAmountCent();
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
     * 按输单原因聚合数量和金额，空原因统一归为未标注，便于暴露数据质量缺口。
     */
    private List<Map<String, Object>> lossReasonRows(List<Opportunity> opportunities) {
        Map<String, long[]> reasonStats = new LinkedHashMap<>();
        for (Opportunity opportunity : opportunities) {
            if (!"lost".equals(opportunity.getStatus())) {
                continue;
            }
            String reason = normalizeOpportunityLossReason(opportunity.getLossReason());
            String reasonName = reason == null ? "未标注" : reason;
            long[] counters = reasonStats.computeIfAbsent(reasonName, key -> new long[] {0L, 0L});
            counters[0]++;
            counters[1] += safeAmountCent(opportunity);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : reasonStats.entrySet()) {
            rows.add(row(
                    "reason", entry.getKey(),
                    "lostCount", (int) entry.getValue()[0],
                    "amountCent", entry.getValue()[1]
            ));
        }
        return rows;
    }

    /**
     * 按竞争对手聚合输单数量和金额，空竞品统一归为未标注以暴露复盘缺口。
     */
    private List<Map<String, Object>> competitorRows(List<Opportunity> opportunities) {
        Map<String, long[]> stats = new LinkedHashMap<>();
        for (Opportunity opportunity : opportunities) {
            String competitor = normalizeOpportunityLossReason(opportunityCloseCompetitor(opportunity));
            String key = competitor == null ? "未标注" : competitor;
            long[] counters = stats.computeIfAbsent(key, ignored -> new long[] {0L, 0L});
            counters[0]++;
            counters[1] += safeAmountCent(opportunity);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : stats.entrySet()) {
            rows.add(row("competitor", entry.getKey(),
                    "lostCount", (int) entry.getValue()[0],
                    "amountCent", entry.getValue()[1]));
        }
        return rows;
    }

    /**
     * 按关闭类型聚合数量和金额，区分普通输单与无效关闭的复盘口径。
     */
    private List<Map<String, Object>> closeTypeRows(List<Opportunity> opportunities) {
        Map<String, long[]> stats = new LinkedHashMap<>();
        for (Opportunity opportunity : opportunities) {
            String closeType = opportunityCloseType(opportunity);
            String key = closeType == null ? "unknown" : closeType;
            long[] counters = stats.computeIfAbsent(key, ignored -> new long[] {0L, 0L});
            counters[0]++;
            counters[1] += safeAmountCent(opportunity);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : stats.entrySet()) {
            rows.add(row("closeType", entry.getKey(),
                    "closeTypeName", closeTypeName(entry.getKey()),
                    "closeCount", (int) entry.getValue()[0],
                    "amountCent", entry.getValue()[1]));
        }
        return rows;
    }

    /**
     * 返回输单复盘明细，老板看板可直接展示原因、竞品、复盘说明和下一步建议。
     */
    private List<Map<String, Object>> lostReviewRows(List<Opportunity> opportunities) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            rows.add(row("opportunityId", opportunity.getId(),
                    "name", opportunity.getName(),
                    "ownerUserId", opportunity.getOwnerUserId(),
                    "stage", opportunity.getStage(),
                    "lossReason", opportunity.getLossReason(),
                    "lostCompetitor", opportunity.getLostCompetitor(),
                    "lostReview", opportunity.getLostReview(),
                    "lostNextStep", opportunity.getLostNextStep(),
                    "closeType", opportunityCloseType(opportunity),
                    "closeTypeName", closeTypeName(opportunityCloseType(opportunity)),
                    "closeReason", opportunityCloseReason(opportunity),
                    "closeCompetitor", opportunityCloseCompetitor(opportunity),
                    "closeReview", opportunityCloseReview(opportunity),
                    "closeNextStep", opportunityCloseNextStep(opportunity),
                    "amountCent", safeAmountCent(opportunity)));
        }
        return rows;
    }

    /**
     * 按销售阶段聚合商机数量和金额，保持老板看板漏斗阶段顺序稳定。
     */
    private List<Map<String, Object>> opportunityStageRows(Long tenantId, List<Opportunity> opportunities) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> stageRow : salesStageRows(tenantId)) {
            String stage = String.valueOf(stageRow.get("stageCode"));
            int count = 0;
            long amountCent = 0L;
            for (Opportunity opportunity : opportunities) {
                if (stage.equals(opportunity.getStage())) {
                    count++;
                    amountCent += safeAmountCent(opportunity);
                }
            }
            rows.add(row("stage", stage, "stageName", stageRow.get("stageName"),
                    "winProbability", safeWinProbability(stageRow),
                    "count", count, "amountCent", amountCent));
        }
        return rows;
    }

    /**
     * 读取租户销售阶段配置，未接入配置服务时保持老板看板默认五阶段兼容。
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
     * 构造默认报表漏斗阶段，兼容未配置销售流程的旧租户和旧测试路径。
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

    /**
     * 按线索来源聚合转化率，空来源统一归为未标注。
     */
    private List<Map<String, Object>> leadSourceConversionRows(List<Lead> leads) {
        Map<String, int[]> sourceStats = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String source = optionalString(lead.getSource());
            String sourceName = source == null ? "未标注" : source;
            int[] counters = sourceStats.computeIfAbsent(sourceName, key -> new int[] {0, 0});
            counters[0]++;
            if ("converted".equals(lead.getStatus()) && lead.getConvertedCustomerId() != null) {
                counters[1]++;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : sourceStats.entrySet()) {
            int leadCount = entry.getValue()[0];
            int convertedCount = entry.getValue()[1];
            rows.add(row(
                    "source", entry.getKey(),
                    "leadCount", leadCount,
                    "convertedLeadCount", convertedCount,
                    "conversionRate", percent(convertedCount, leadCount)
            ));
        }
        return rows;
    }

    /**
     * 统计已转化线索数量，必须同时有 converted 状态和客户编号，避免异常状态抬高转化率。
     */
    private int countConvertedLeads(List<Lead> leads) {
        int count = 0;
        for (Lead lead : leads) {
            if ("converted".equals(lead.getStatus()) && lead.getConvertedCustomerId() != null) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计已产生商机的客户数量，同一客户多个商机只计一次。
     */
    private int countOpportunityCustomers(List<Opportunity> opportunities) {
        Set<Long> customerIds = new LinkedHashSet<>();
        for (Opportunity opportunity : opportunities) {
            if (opportunity.getCustomerId() != null) {
                customerIds.add(opportunity.getCustomerId());
            }
        }
        return customerIds.size();
    }

    /**
     * 统计赢单商机数量，用于计算商机赢单率。
     */
    private int countWonOpportunities(List<Opportunity> opportunities) {
        int count = 0;
        for (Opportunity opportunity : opportunities) {
            if ("won".equals(opportunity.getStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 计算百分比，使用四舍五入整数，避免前端重复处理小数精度。
     */
    private int percent(int numerator, int denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 100.0f / denominator);
    }

    /**
     * 计算长整型金额百分比，使用四舍五入整数，避免目标达成率出现小数精度差异。
     */
    private int percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 100.0f / denominator);
    }

    /**
     * 规范化输单原因，空字符串按未标注处理，超长原因继续按业务约束拒绝。
     */
    private String normalizeOpportunityLossReason(String value) {
        if (value == null) {
            return null;
        }
        String reason = value.trim();
        if (reason.isEmpty()) {
            return null;
        }
        if (reason.length() > 255) {
            throw new IllegalArgumentException("输单原因不能超过 255 个字符");
        }
        return reason;
    }

    /**
     * 读取商机关闭类型，旧输单数据缺少 close_type 时回落为 lost。
     */
    private String opportunityCloseType(Opportunity opportunity) {
        String closeType = optionalString(opportunity.getCloseType());
        if (closeType != null) {
            return closeType;
        }
        if ("lost".equals(opportunity.getStatus())) {
            return "lost";
        }
        if ("won".equals(opportunity.getStatus())) {
            return "won";
        }
        return null;
    }

    /**
     * 读取关闭原因，旧输单数据优先复用 loss_reason。
     */
    private String opportunityCloseReason(Opportunity opportunity) {
        String closeReason = optionalString(opportunity.getCloseReason());
        return closeReason == null ? opportunity.getLossReason() : closeReason;
    }

    /**
     * 读取关闭相关竞品，旧输单数据优先复用 lost_competitor。
     */
    private String opportunityCloseCompetitor(Opportunity opportunity) {
        String closeCompetitor = optionalString(opportunity.getCloseCompetitor());
        return closeCompetitor == null ? opportunity.getLostCompetitor() : closeCompetitor;
    }

    /**
     * 读取关闭复盘说明，旧输单数据优先复用 lost_review。
     */
    private String opportunityCloseReview(Opportunity opportunity) {
        String closeReview = optionalString(opportunity.getCloseReview());
        return closeReview == null ? opportunity.getLostReview() : closeReview;
    }

    /**
     * 读取关闭下一步动作，旧输单数据优先复用 lost_next_step。
     */
    private String opportunityCloseNextStep(Opportunity opportunity) {
        String closeNextStep = optionalString(opportunity.getCloseNextStep());
        return closeNextStep == null ? opportunity.getLostNextStep() : closeNextStep;
    }

    /**
     * 返回关闭类型展示名，前端表格无需重复维护基础枚举。
     */
    private String closeTypeName(String closeType) {
        if ("won".equals(closeType)) {
            return "赢单";
        }
        if ("lost".equals(closeType)) {
            return "输单";
        }
        if ("invalid".equals(closeType)) {
            return "无效关闭";
        }
        return "未标注";
    }

    /**
     * 金额字段兜底为 0，避免历史脏数据导致聚合异常。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 统计今日新增线索，二次校验租户和负责人，避免异常 Mapper 返回越权数据。
     */
    private int countTodayNewLeads(List<Lead> leads, Long tenantId, List<Long> ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (Lead lead : leads) {
            if (isCurrentOwnerLead(lead, tenantId, ownerScope)
                    && lead.getCreatedAt() != null
                    && today.equals(lead.getCreatedAt().toLocalDate())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计今日已完成跟进任务，作为老板看板观察团队过程动作的基础口径。
     */
    private int countTodayCompletedFollowTasks(List<FollowTask> tasks, Long tenantId, List<Long> ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (FollowTask task : tasks) {
            if (isCurrentOwnerFollowTask(task, tenantId, ownerScope)
                    && "completed".equals(task.getStatus())
                    && task.getCompletedAt() != null
                    && today.equals(task.getCompletedAt().toLocalDate())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计逾期未跟进任务，只有 pending 且截止时间早于今天才计入风险。
     */
    private int countOverdueFollowTasks(List<FollowTask> tasks, Long tenantId, List<Long> ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (FollowTask task : tasks) {
            if (isCurrentOwnerFollowTask(task, tenantId, ownerScope)
                    && "pending".equals(task.getStatus())
                    && task.getDueAt() != null
                    && task.getDueAt().toLocalDate().isBefore(today)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 汇总本月赢单金额，当前没有独立赢单时间字段，沿用 updatedAt 作为进入赢单阶段的统计时间。
     */
    private long sumMonthWonOpportunityAmount(List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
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
     * 汇总本月预计成交金额，只统计仍在推进中且预计成交日落在本月的商机。
     */
    private long sumMonthExpectedOpportunityAmount(List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
        long amountCent = 0L;
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "open".equals(opportunity.getStatus())
                    && opportunity.getExpectedCloseDate() != null
                    && !opportunity.getExpectedCloseDate().isBefore(monthStart)
                    && opportunity.getExpectedCloseDate().isBefore(nextMonthStart)) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 汇总本月预测成交金额，使用统一阶段赢率服务计算开放商机加权金额。
     */
    private long sumMonthForecastOpportunityAmount(List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
        long amountCent = 0L;
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate monthEnd = monthStart.plusMonths(1).minusDays(1);
        List<TenantOpportunityForecastCalculationService.OpportunityForecastSummary> summaries =
                forecastCalculationService().summarizeOpportunities(tenantId, opportunities, ownerScope,
                        monthStart, monthEnd);
        for (TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary : summaries) {
            if (summary.isOpen() && summary.isInPeriod()) {
                amountCent += summary.getForecastAmountCent();
            }
        }
        return amountCent;
    }

    /**
     * 统计高风险商机，当前以推进中且下次跟进已逾期作为最小风险口径。
     */
    private int countHighRiskOpportunities(List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "open".equals(opportunity.getStatus())
                    && opportunity.getNextFollowAt() != null
                    && opportunity.getNextFollowAt().toLocalDate().isBefore(today)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断线索是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerLead(Lead lead, Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.isCurrentOwnerLead(lead, tenantId, ownerScope);
    }

    /**
     * 判断客户是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerCustomer(Customer customer, Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.isCurrentOwnerCustomer(customer, tenantId, ownerScope);
    }

    /**
     * 判断跟进任务是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerFollowTask(FollowTask task, Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.isCurrentOwnerFollowTask(task, tenantId, ownerScope);
    }

    /**
     * 判断商机是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerOpportunity(Opportunity opportunity, Long tenantId, List<Long> ownerScope) {
        return dashboardScopeService.isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope);
    }

    /**
     * 判断负责人是否落在当前数据范围内，null 表示全租户，空集合表示无可读数据。
     */
    private boolean ownerMatches(List<Long> ownerScope, Long ownerUserId) {
        return dashboardScopeService.ownerMatches(ownerScope, ownerUserId);
    }

    /**
     * 对查询追加服务端负责人集合条件，确保部门主管和普通成员不能通过参数扩大范围。
     */
    private <T> void applyOwnerScope(QueryWrapper<T> query, List<Long> ownerScope) {
        dashboardScopeService.applyOwnerScope(query, ownerScope);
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
     * 规范化可选字符串，空白字符串统一按空值处理。
     */
    private String optionalString(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
     * 获取套餐 Mapper，老板看板权益校验不能在缺少依赖时静默放行。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper mapper = planMapperProvider == null ? null : planMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("套餐数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取订阅 Mapper，老板看板必须基于当前租户生效订阅做服务端校验。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取租户成员 Mapper，成员排行必须基于当前租户 active 成员初始化排行行。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper，输单原因统计必须从当前租户商机表读取。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取线索 Mapper，转化统计必须基于当前租户线索数据计算。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取跟进任务 Mapper，老板看板汇总必须基于当前租户任务数据计算过程风险。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取可选成员目标 Mapper，组件缺失时成员排行个人目标回落到租户月目标平均拆分。
     */
    private MemberSalesTargetMapper memberSalesTargetMapper() {
        return memberSalesTargetMapperProvider == null ? null : memberSalesTargetMapperProvider.getIfAvailable();
    }

    /**
     * 获取可选 CRM 设置 Mapper，配置缺失时成员排行目标金额按未配置处理。
     */
    private TenantCrmSettingMapper tenantCrmSettingMapper() {
        return tenantCrmSettingMapperProvider == null ? null : tenantCrmSettingMapperProvider.getIfAvailable();
    }

    /**
     * 获取客户 Mapper，转化统计必须基于当前租户客户数据计算。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return mapper;
    }
}
