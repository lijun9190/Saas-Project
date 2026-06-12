package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.EntitlementUsageMapper;
import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.EntitlementUsage;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * 套餐权益校验服务，统一根据租户当前订阅判断容量额度和功能开关。
 */
@Service
public class PlanEntitlementService {
    private static final long DEMO_SUBSCRIPTION_DAYS = 30L;
    private static final String FREE_PLAN_CODE = "free";
    private static final String EXPORT_FEATURE_CODE = "export";

    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<EntitlementUsageMapper> entitlementUsageMapperProvider;
    private final ObjectProvider<PlanEntitlementMapper> planEntitlementMapperProvider;
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入订阅、套餐和用量 Mapper，业务接口只需要传入服务端可信租户编号。
     */
    @Autowired
    public PlanEntitlementService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                  ObjectProvider<PlanMapper> planMapperProvider,
                                  ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<LeadMapper> leadMapperProvider,
                                  ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                  ObjectProvider<EntitlementUsageMapper> entitlementUsageMapperProvider,
                                  ObjectProvider<PlanEntitlementMapper> planEntitlementMapperProvider) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.entitlementUsageMapperProvider = entitlementUsageMapperProvider;
        this.planEntitlementMapperProvider = planEntitlementMapperProvider;
    }

    /**
     * 兼容未接入正式权益表前的构造路径，旧测试仍可只校验套餐主表布尔字段。
     */
    public PlanEntitlementService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                  ObjectProvider<PlanMapper> planMapperProvider,
                                  ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<LeadMapper> leadMapperProvider,
                                  ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                  ObjectProvider<EntitlementUsageMapper> entitlementUsageMapperProvider) {
        this(subscriptionMapperProvider, planMapperProvider, customerMapperProvider, leadMapperProvider,
                tenantMemberMapperProvider, auditLogMapperProvider, entitlementUsageMapperProvider, null);
    }

    /**
     * 注入订阅、套餐和用量 Mapper，业务接口只需要传入服务端可信租户编号。
     */
    public PlanEntitlementService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                  ObjectProvider<PlanMapper> planMapperProvider,
                                  ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<LeadMapper> leadMapperProvider,
                                  ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(subscriptionMapperProvider, planMapperProvider, customerMapperProvider, leadMapperProvider,
                tenantMemberMapperProvider, auditLogMapperProvider, null);
    }

    /**
     * 兼容现有单元测试构造入口，未注入审计 Mapper 时只执行服务能力，不写审计。
     */
    public PlanEntitlementService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                  ObjectProvider<PlanMapper> planMapperProvider,
                                  ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider) {
        this(subscriptionMapperProvider, planMapperProvider, customerMapperProvider, null, tenantMemberMapperProvider, null, null);
    }

    /**
     * 兼容旧测试构造入口，未注入线索 Mapper 时只校验历史成员、客户和功能开关。
     */
    public PlanEntitlementService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                  ObjectProvider<PlanMapper> planMapperProvider,
                                  ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(subscriptionMapperProvider, planMapperProvider, customerMapperProvider, null,
                tenantMemberMapperProvider, auditLogMapperProvider, null);
    }

    /**
     * 查询当前租户权益快照，后续成员、CRM、导出和看板接口统一基于该快照做校验。
     */
    public PlanEntitlement currentEntitlement(Long tenantId) {
        Subscription subscription = activeSubscription(tenantId);
        Plan plan = currentPlan(subscription);
        return new PlanEntitlement(
                tenantId,
                plan.getCode(),
                plan.getName(),
                plan.getCustomerLimit(),
                countCustomers(tenantId),
                plan.getLeadLimit(),
                countLeads(tenantId),
                plan.getMemberLimit(),
                countMembers(tenantId),
                plan.isExportEnabled(),
                plan.isAnalyticsEnabled(),
                plan.getMonthlyExportLimit(),
                plan.getAutomationRuleLimit(),
                plan.getReportLevel()
        );
    }

    /**
     * 校验当前租户是否还能新增客户，避免 CRM 写入绕过套餐客户容量限制。
     */
    public void ensureCustomerCapacity(Long tenantId) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        if (entitlement.getCustomerUsage() >= entitlement.getCustomerLimit()) {
            throw new IllegalStateException("客户容量已达套餐上限");
        }
    }

    /**
     * 校验当前租户是否还能新增成员，成员邀请和注册加入企业时应复用该规则。
     */
    public void ensureMemberCapacity(Long tenantId) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        if (entitlement.getMemberUsage() >= entitlement.getMemberLimit()) {
            throw new IllegalStateException("成员数量已达套餐上限");
        }
    }

    /**
     * 校验当前租户是否还能新增指定数量的线索，导入场景会一次性传入本批新增数量。
     */
    public void ensureLeadCapacity(Long tenantId, int requestedCount) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        int safeRequestedCount = Math.max(requestedCount, 1);
        if (entitlement.getLeadUsage() + safeRequestedCount > entitlement.getLeadLimit()) {
            throw new IllegalStateException("线索容量已达套餐上限");
        }
    }

    /**
     * 消费一次月度导出额度，线索、客户和联系人导出共用同一自然月额度。
     */
    public void consumeMonthlyExportQuota(Long tenantId) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        if (!entitlement.isExportEnabled() || entitlement.getMonthlyExportLimit() <= 0) {
            throw new IllegalStateException("当前套餐未开通该功能");
        }
        EntitlementUsageMapper usageMapper = requireMapper(entitlementUsageMapperProvider, "权益使用记录组件不可用");
        String periodMonth = YearMonth.now().toString();
        EntitlementUsage usage = usageMapper.selectOne(new QueryWrapper<EntitlementUsage>()
                .eq("tenant_id", tenantId)
                .eq("feature_code", EXPORT_FEATURE_CODE)
                .eq("period_month", periodMonth));
        if (usage != null && usage.getUsedCount() >= entitlement.getMonthlyExportLimit()) {
            throw new IllegalStateException("本月导出次数已用完");
        }
        if (usage == null) {
            usageMapper.insert(new EntitlementUsage(null, tenantId, EXPORT_FEATURE_CODE, periodMonth, 1));
            return;
        }
        usage.increase(1);
        usageMapper.updateById(usage);
    }

    /**
     * 校验报表访问等级，高级报表包含老板看板、成员排行和团队转化分析等敏感团队统计。
     */
    public void ensureReportAccess(Long tenantId, String requiredLevel) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        int currentLevel = reportLevelRank(entitlement.getReportLevel());
        int requiredRank = reportLevelRank(requiredLevel);
        if (currentLevel < requiredRank) {
            if ("advanced".equals(requiredLevel)) {
                throw new IllegalStateException("当前套餐未开通高级报表");
            }
            throw new IllegalStateException("当前套餐未开通基础报表");
        }
    }

    /**
     * 校验指定功能是否已由当前套餐开通，当前支持导出和经营看板两类功能开关。
     */
    public void ensureFeatureEnabled(Long tenantId, String featureCode) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        String normalizedFeatureCode = CommercialFeatureEntitlements.normalizeFeatureCode(featureCode);
        Boolean commercialEnabled = commercialFeatureEnabled(entitlement.getPlanCode(), normalizedFeatureCode);
        if (commercialEnabled != null) {
            if (!commercialEnabled) {
                throw new CommercialEntitlementDeniedException(
                        CommercialFeatureEntitlements.definition(normalizedFeatureCode));
            }
            return;
        }
        boolean enabled = legacyFeatureEnabled(entitlement, featureCode, normalizedFeatureCode);
        if (!enabled && isCommercialFeatureCode(normalizedFeatureCode)) {
            throw new CommercialEntitlementDeniedException(
                    CommercialFeatureEntitlements.definition(normalizedFeatureCode));
        }
        if (!enabled) {
            throw new IllegalStateException("当前套餐未开通该功能");
        }
    }

    /**
     * 从正式权益定义表读取功能开关；未配置该功能时返回 null 交由历史字段兜底。
     */
    private Boolean commercialFeatureEnabled(String planCode, String featureCode) {
        PlanEntitlementMapper mapper = planEntitlementMapperProvider == null ? null : planEntitlementMapperProvider.getIfAvailable();
        if (mapper == null || featureCode == null || featureCode.trim().isEmpty()) {
            return null;
        }
        PlanEntitlementDefinition entitlement = mapper.selectOne(new QueryWrapper<PlanEntitlementDefinition>()
                .eq("plan_code", planCode)
                .eq("entitlement_code", featureCode)
                .eq("entitlement_type", "feature"));
        return entitlement == null ? null : entitlement.isEnabled();
    }

    /**
     * 保留历史套餐主表布尔字段语义，确保旧导出和经营看板测试不受正式权益表改造影响。
     */
    private boolean legacyFeatureEnabled(PlanEntitlement entitlement, String originalFeatureCode,
                                         String normalizedFeatureCode) {
        if ("export".equals(originalFeatureCode) || CommercialFeatureEntitlements.REPORT_EXPORT.equals(normalizedFeatureCode)) {
            return entitlement.isExportEnabled();
        }
        if ("analytics".equals(originalFeatureCode)) {
            return entitlement.isAnalyticsEnabled();
        }
        return false;
    }

    /**
     * 判断编码是否属于正式商用功能权益目录，目录内未配置时按未开通处理。
     */
    private boolean isCommercialFeatureCode(String featureCode) {
        for (CommercialFeatureEntitlements.FeatureDefinition definition : CommercialFeatureEntitlements.catalog()) {
            if (definition.getFeatureCode().equals(featureCode)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 降级已过期的 active 付费订阅，供后续定时任务或平台批处理入口调用。
     */
    public int downgradeExpiredSubscriptions() {
        return downgradeExpiredSubscriptionsWithSummary().getDowngradedCount();
    }

    /**
     * 批量处理已过期订阅并返回运营统计，平台入口和后续定时任务可用该结果做告警与审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public SubscriptionDowngradeSummary downgradeExpiredSubscriptionsWithSummary() {
        SubscriptionMapper subscriptionMapper = requireMapper(subscriptionMapperProvider, "订阅查询组件不可用");
        LocalDateTime now = LocalDateTime.now();
        List<Subscription> subscriptions = subscriptionMapper.selectList(new QueryWrapper<Subscription>()
                .eq("status", "active")
                .le("expires_at", now));
        int candidateCount = subscriptions == null ? 0 : subscriptions.size();
        int processedCount = 0;
        int downgradedCount = 0;
        int repairedCount = 0;
        if (subscriptions == null) {
            return new SubscriptionDowngradeSummary(0, 0, 0, 0, 0);
        }
        for (Subscription subscription : subscriptions) {
            if (!isOverdueActiveSubscription(subscription, now)) {
                // Mapper 或测试桩返回非过期数据时再次兜底，避免误降级未到期订阅。
                continue;
            }
            processedCount++;
            String previousPlanCode = subscription.getPlanCode();
            if (FREE_PLAN_CODE.equals(previousPlanCode)) {
                subscription.repairFreeEntitlementAfterExpiry();
                subscriptionMapper.updateById(subscription);
                repairedCount++;
                continue;
            }
            subscription.downgradeToFreeAfterExpiry();
            subscriptionMapper.updateById(subscription);
            writeSubscriptionDowngradeAudit(subscription.getTenantId(), previousPlanCode);
            downgradedCount++;
        }
        return new SubscriptionDowngradeSummary(candidateCount, processedCount, downgradedCount, repairedCount,
                candidateCount - processedCount);
    }

    /**
     * 查询租户当前生效订阅，订阅不存在说明该租户尚未完成套餐初始化。
     */
    private Subscription activeSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = requireMapper(subscriptionMapperProvider, "订阅查询组件不可用");
        Subscription subscription = subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        if (subscription == null) {
            throw new IllegalStateException("当前租户未开通有效订阅");
        }
        validateSubscriptionUsable(subscription);
        return subscription;
    }

    /**
     * 校验订阅状态和有效期：新数据优先使用 expires_at，历史空字段继续用 started_at + 30 天过渡兜底。
     */
    private void validateSubscriptionUsable(Subscription subscription) {
        if (!"active".equals(subscription.getStatus())) {
            throw new IllegalStateException("当前租户订阅已失效");
        }
        if (FREE_PLAN_CODE.equals(subscription.getPlanCode())) {
            return;
        }
        if (subscription.getExpiresAt() != null) {
            // 正式到期字段一旦存在，就作为权益判断事实来源，避免 started_at 被重置后误放行过期订阅。
            if (subscription.getExpiresAt().isBefore(LocalDateTime.now())) {
                throw new IllegalStateException("当前租户订阅已过期，请续费后继续使用");
            }
            return;
        }
        if (subscription.getStartedAt() == null) {
            throw new IllegalStateException("当前租户订阅开始时间缺失");
        }
        // 兼容旧库中 expires_at 为空的历史数据，迁移窗口内仍按 started_at + 30 天判断。
        LocalDateTime earliestUsableStartedAt = LocalDateTime.now().minusDays(DEMO_SUBSCRIPTION_DAYS);
        if (subscription.getStartedAt().isBefore(earliestUsableStartedAt)) {
            throw new IllegalStateException("当前租户订阅已过期，请续费后继续使用");
        }
    }

    /**
     * 根据订阅中的套餐编码读取套餐定义，套餐缺失时停止业务写入以避免超额使用。
     */
    private Plan currentPlan(Subscription subscription) {
        PlanMapper planMapper = requireMapper(planMapperProvider, "套餐查询组件不可用");
        Plan plan = planMapper.selectById(subscription.getPlanCode());
        if (plan == null) {
            throw new IllegalStateException("当前订阅套餐不存在");
        }
        return plan;
    }

    /**
     * 按服务端租户编号统计客户数，前端传入的 tenantId 不参与该服务入口设计。
     */
    private Long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = requireMapper(customerMapperProvider, "客户查询组件不可用");
        return customerMapper.selectCount(tenantScope(tenantId).customerQuery());
    }

    /**
     * 按服务端租户编号统计成员数，用于统一限制企业成员容量。
     */
    private Long countMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = requireMapper(tenantMemberMapperProvider, "成员查询组件不可用");
        return tenantMemberMapper.selectCount(tenantScope(tenantId).tenantMemberQuery());
    }

    /**
     * 按服务端租户编号统计线索数，线索容量不接受前端传入租户范围。
     */
    private Long countLeads(Long tenantId) {
        if (leadMapperProvider == null) {
            if (runtimeModeGuard != null) {
                runtimeModeGuard.requireDependency(null, "线索用量数据源不可用");
            }
            return 0L;
        }
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(leadMapper, "线索用量数据源不可用");
        }
        if (leadMapper == null) {
            return 0L;
        }
        return leadMapper.selectCount(tenantScope(tenantId).leadQuery());
    }

    /**
     * 注入统一运行模式守卫，真实模式权益用量不能因 Mapper 缺失按零放行。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 创建套餐容量统计使用的租户查询工厂，租户编号必须来自服务端可信上下文。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 获取必需 Mapper，核心权益校验不能在缺少真实数据来源时静默放行。
     */
    private <T> T requireMapper(ObjectProvider<T> provider, String message) {
        T mapper = provider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException(message);
        }
        return mapper;
    }

    /**
     * 判断订阅是否仍为 active 且已过期，防止批处理入口误处理未过期或非 active 订阅。
     */
    private boolean isOverdueActiveSubscription(Subscription subscription, LocalDateTime now) {
        return subscription != null
                && "active".equals(subscription.getStatus())
                && subscription.getExpiresAt() != null
                && !subscription.getExpiresAt().isAfter(now);
    }

    /**
     * 写入脱敏到期降级审计，详情只包含租户、套餐编码和处理结果，不包含密码、Token、密钥等敏感信息。
     */
    private void writeSubscriptionDowngradeAudit(Long tenantId, String previousPlanCode) {
        if (auditLogMapperProvider == null) {
            return;
        }
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, null, "subscription.expired_downgraded",
                "订阅到期自动降级为免费版，原套餐=" + previousPlanCode));
    }

    /**
     * 套餐权益快照，封装当前租户的套餐定义、容量使用量和功能开关状态。
     */
    public static class PlanEntitlement {
        private final Long tenantId;
        private final String planCode;
        private final String planName;
        private final int customerLimit;
        private final Long customerUsage;
        private final int leadLimit;
        private final Long leadUsage;
        private final int memberLimit;
        private final Long memberUsage;
        private final boolean exportEnabled;
        private final boolean analyticsEnabled;
        private final int monthlyExportLimit;
        private final int automationRuleLimit;
        private final String reportLevel;

        /**
         * 创建不可变权益快照，调用方只读取结果，不直接修改套餐状态。
         */
        public PlanEntitlement(Long tenantId, String planCode, String planName, int customerLimit, Long customerUsage,
                               int leadLimit, Long leadUsage, int memberLimit, Long memberUsage,
                               boolean exportEnabled, boolean analyticsEnabled, int monthlyExportLimit,
                               int automationRuleLimit, String reportLevel) {
            this.tenantId = tenantId;
            this.planCode = planCode;
            this.planName = planName;
            this.customerLimit = customerLimit;
            this.customerUsage = customerUsage;
            this.leadLimit = leadLimit;
            this.leadUsage = leadUsage;
            this.memberLimit = memberLimit;
            this.memberUsage = memberUsage;
            this.exportEnabled = exportEnabled;
            this.analyticsEnabled = analyticsEnabled;
            this.monthlyExportLimit = monthlyExportLimit;
            this.automationRuleLimit = automationRuleLimit;
            this.reportLevel = reportLevel;
        }

        public Long getTenantId() { return tenantId; }
        public String getPlanCode() { return planCode; }
        public String getPlanName() { return planName; }
        public int getCustomerLimit() { return customerLimit; }
        public Long getCustomerUsage() { return customerUsage; }
        public int getLeadLimit() { return leadLimit; }
        public Long getLeadUsage() { return leadUsage; }
        public int getMemberLimit() { return memberLimit; }
        public Long getMemberUsage() { return memberUsage; }
        public boolean isExportEnabled() { return exportEnabled; }
        public boolean isAnalyticsEnabled() { return analyticsEnabled; }
        public int getMonthlyExportLimit() { return monthlyExportLimit; }
        public int getAutomationRuleLimit() { return automationRuleLimit; }
        public String getReportLevel() { return reportLevel; }
    }

    /**
     * 将报表等级转换为可比较的顺序，未知等级按无报表处理。
     */
    private int reportLevelRank(String reportLevel) {
        if ("advanced".equals(reportLevel)) {
            return 2;
        }
        if ("basic".equals(reportLevel)) {
            return 1;
        }
        return 0;
    }

    /**
     * 订阅到期降级批处理结果，供平台运营和调度任务观察处理规模、实际降级和幂等修复数量。
     */
    public static class SubscriptionDowngradeSummary {
        private final int candidateCount;
        private final int processedCount;
        private final int downgradedCount;
        private final int repairedCount;
        private final int skippedCount;

        /**
         * 创建不可变批处理统计，避免控制器直接暴露订阅明细或任何敏感信息。
         */
        public SubscriptionDowngradeSummary(int candidateCount, int processedCount, int downgradedCount,
                                            int repairedCount, int skippedCount) {
            this.candidateCount = candidateCount;
            this.processedCount = processedCount;
            this.downgradedCount = downgradedCount;
            this.repairedCount = repairedCount;
            this.skippedCount = skippedCount;
        }

        public int getCandidateCount() { return candidateCount; }
        public int getProcessedCount() { return processedCount; }
        public int getDowngradedCount() { return downgradedCount; }
        public int getRepairedCount() { return repairedCount; }
        public int getSkippedCount() { return skippedCount; }
    }
}
