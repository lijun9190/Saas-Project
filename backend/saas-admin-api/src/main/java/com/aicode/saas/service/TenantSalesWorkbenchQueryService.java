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
    private final ConsoleDisplayNameResolver displayNameResolver;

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
        Map<String, Object> data = row(
                "planCode", plan.getCode(),
                "planName", plan.getName(),
                "professionalAnalytics", plan.isAnalyticsEnabled(),
                "stageStats", opportunityStageRows(opportunities),
                "todayFollows", todayFollowRows(tasks),
                "staleCustomerThresholdDays", safeStaleCustomerDays(crmSetting),
                "dueSoonTaskHours", safeDueSoonTaskHours(crmSetting),
                "opportunityCloseReminderDays", safeOpportunityCloseReminderDays(crmSetting),
                "customerPriorityScoreWeight", safeCustomerPriorityScoreWeight(crmSetting),
                "customerUnfollowedScoreWeight", safeCustomerUnfollowedScoreWeight(crmSetting),
                "customerOpportunityScoreWeight", safeCustomerOpportunityScoreWeight(crmSetting),
                "salesGoal", salesGoalSummary(tenantId, opportunities, ownerScope, crmSetting),
                "priorityCustomerSummary", priorityCustomerSummary(tenantId, ownerScope),
                "expectedRevenue", expectedRevenueSummary(opportunities, tenantId, ownerScope),
                "openAmountCent", sumOpenOpportunityAmount(opportunities),
                "openCount", countOpenOpportunities(opportunities)
        );
        if (plan.isAnalyticsEnabled()) {
            data.put("ownerStats", opportunityOwnerRows(opportunities));
            data.put("overdueCount", countOverdueOpportunities(opportunities, tenantId, ownerScope));
            data.put("wonAmountCent", sumWonOpportunityAmount(opportunities));
        }
        return data;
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
        if (mapper == null) {
            return defaultCrmSetting(tenantId);
        }
        TenantCrmSetting setting = mapper.selectOne(new QueryWrapper<TenantCrmSetting>().eq("tenant_id", tenantId));
        return setting == null ? defaultCrmSetting(tenantId) : setting;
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
    private List<Map<String, Object>> opportunityStageRows(List<Opportunity> opportunities) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String[] stages = new String[] {"qualified", "proposal", "negotiation", "won", "lost"};
        for (String stage : stages) {
            int count = 0;
            long amountCent = 0L;
            for (Opportunity opportunity : opportunities) {
                if (stage.equals(opportunity.getStage())) {
                    count++;
                    amountCent += safeAmountCent(opportunity);
                }
            }
            rows.add(row("stage", stage, "stageName", opportunityStageName(stage),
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
        long monthExpectedAmountCent = 0L;
        long weightedExpectedAmountCent = 0L;
        long overdueExpectedAmountCent = 0L;
        int monthExpectedCount = 0;
        int overdueExpectedCount = 0;
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    || !"open".equals(opportunity.getStatus())
                    || opportunity.getExpectedCloseDate() == null) {
                continue;
            }
            long amountCent = safeAmountCent(opportunity);
            // 加权预测只计算尚未逾期的开放商机，逾期预计成交额单独进入风险口径。
            if (!opportunity.getExpectedCloseDate().isBefore(today)) {
                weightedExpectedAmountCent += amountCent * stageWeightPercent(opportunity.getStage()) / 100;
            }
            if (!opportunity.getExpectedCloseDate().isBefore(monthStart)
                    && opportunity.getExpectedCloseDate().isBefore(nextMonthStart)) {
                monthExpectedAmountCent += amountCent;
                monthExpectedCount++;
            }
            if (opportunity.getExpectedCloseDate().isBefore(today)) {
                overdueExpectedAmountCent += amountCent;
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
     * 根据商机阶段返回销售预测权重。
     */
    private int stageWeightPercent(String stage) {
        if ("qualified".equals(stage)) {
            return 30;
        }
        if ("proposal".equals(stage)) {
            return 55;
        }
        if ("negotiation".equals(stage)) {
            return 75;
        }
        return 0;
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
