package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 套餐权益校验服务，统一根据租户当前订阅判断容量额度和功能开关。
 */
@Service
public class PlanEntitlementService {
    private static final long DEMO_SUBSCRIPTION_DAYS = 30L;

    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;

    /**
     * 注入订阅、套餐和用量 Mapper，业务接口只需要传入服务端可信租户编号。
     */
    public PlanEntitlementService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                  ObjectProvider<PlanMapper> planMapperProvider,
                                  ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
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
                plan.getMemberLimit(),
                countMembers(tenantId),
                plan.isExportEnabled(),
                plan.isAnalyticsEnabled()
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
     * 校验指定功能是否已由当前套餐开通，当前支持导出和经营看板两类功能开关。
     */
    public void ensureFeatureEnabled(Long tenantId, String featureCode) {
        PlanEntitlement entitlement = currentEntitlement(tenantId);
        boolean enabled;
        if ("export".equals(featureCode)) {
            enabled = entitlement.isExportEnabled();
        } else if ("analytics".equals(featureCode)) {
            enabled = entitlement.isAnalyticsEnabled();
        } else {
            enabled = false;
        }
        if (!enabled) {
            throw new IllegalStateException("当前套餐未开通该功能");
        }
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
        return customerMapper.selectCount(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
    }

    /**
     * 按服务端租户编号统计成员数，用于统一限制企业成员容量。
     */
    private Long countMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = requireMapper(tenantMemberMapperProvider, "成员查询组件不可用");
        return tenantMemberMapper.selectCount(new QueryWrapper<TenantMember>().eq("tenant_id", tenantId));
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
     * 套餐权益快照，封装当前租户的套餐定义、容量使用量和功能开关状态。
     */
    public static class PlanEntitlement {
        private final Long tenantId;
        private final String planCode;
        private final String planName;
        private final int customerLimit;
        private final Long customerUsage;
        private final int memberLimit;
        private final Long memberUsage;
        private final boolean exportEnabled;
        private final boolean analyticsEnabled;

        /**
         * 创建不可变权益快照，调用方只读取结果，不直接修改套餐状态。
         */
        public PlanEntitlement(Long tenantId, String planCode, String planName, int customerLimit, Long customerUsage,
                               int memberLimit, Long memberUsage, boolean exportEnabled, boolean analyticsEnabled) {
            this.tenantId = tenantId;
            this.planCode = planCode;
            this.planName = planName;
            this.customerLimit = customerLimit;
            this.customerUsage = customerUsage;
            this.memberLimit = memberLimit;
            this.memberUsage = memberUsage;
            this.exportEnabled = exportEnabled;
            this.analyticsEnabled = analyticsEnabled;
        }

        public Long getTenantId() { return tenantId; }
        public String getPlanCode() { return planCode; }
        public String getPlanName() { return planName; }
        public int getCustomerLimit() { return customerLimit; }
        public Long getCustomerUsage() { return customerUsage; }
        public int getMemberLimit() { return memberLimit; }
        public Long getMemberUsage() { return memberUsage; }
        public boolean isExportEnabled() { return exportEnabled; }
        public boolean isAnalyticsEnabled() { return analyticsEnabled; }
    }
}
