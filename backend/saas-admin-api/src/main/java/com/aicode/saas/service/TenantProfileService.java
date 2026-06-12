package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户资料服务，负责当前租户摘要、资料维护、租户状态守卫和租户工作台基础摘要。
 */
@Service
public class TenantProfileService {
    private static final Logger log = LoggerFactory.getLogger(TenantProfileService.class);

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private final List<Map<String, Object>> demoTenants = new ArrayList<>();
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入租户资料服务所需 Mapper 和套餐权益服务，Mapper 不可用时保留演示租户兜底。
     */
    public TenantProfileService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                ObjectProvider<PlanMapper> planMapperProvider,
                                ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                ObjectProvider<CustomerMapper> customerMapperProvider,
                                ObjectProvider<LeadMapper> leadMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
        demoTenants.add(row("tenantId", 1L, "name", "星河科技", "planCode", "free",
                "planName", "免费版", "status", "active", "usage", "18/20"));
        demoTenants.add(row("tenantId", 2L, "name", "北辰咨询", "planCode", "professional",
                "planName", "专业版", "status", "active", "usage", "316/5000"));
    }

    /**
     * 查询当前租户摘要，优先聚合真实租户、套餐和业务用量，异常时回落演示首屏数据。
     */
    public Map<String, Object> currentTenant(Long tenantId) {
        Map<String, Object> persistedTenant = null;
        try {
            persistedTenant = currentTenantFromMappers(tenantId);
        } catch (RuntimeException ex) {
            // 真实模式不能用演示摘要掩盖租户、订阅或用量查询故障。
            log.warn("当前租户摘要真实查询失败: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
            if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
                throw new com.aicode.saas.common.RuntimeDependencyUnavailableException("企业摘要读取失败，请稍后重试");
            }
            log.debug("演示模式回落企业摘要: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
        }
        if (persistedTenant != null) {
            return persistedTenant;
        }
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDemoFallbackAllowed("真实运行模式禁止返回演示企业摘要");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("name", "星河科技");
        data.put("planName", "免费版");
        data.put("memberCount", 3);
        data.put("customerUsage", 18);
        data.put("customerLimit", 20);
        data.put("leadCount", 12);
        data.put("leadLimit", 50);
        data.put("industry", null);
        data.put("companySize", null);
        data.put("contactName", null);
        data.put("contactPhone", null);
        data.put("contactEmail", null);
        data.put("address", null);
        return data;
    }

    /**
     * 校验租户是否仍处于启用状态，数据库不可用时允许演示路径继续工作。
     */
    public void ensureTenantActive(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(tenantMapper, "企业状态数据源不可用");
        }
        if (tenantMapper == null) {
            return;
        }
        Tenant tenant;
        try {
            tenant = tenantMapper.selectById(tenantId);
        } catch (RuntimeException ex) {
            log.warn("租户状态校验失败: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
            if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
                throw new com.aicode.saas.common.RuntimeDependencyUnavailableException("企业状态校验失败，请稍后重试");
            }
            return;
        }
        if (tenant != null && !"active".equals(tenant.getStatus())) {
            throw new IllegalStateException("企业已停用，请联系平台运营");
        }
    }

    /**
     * 查询当前租户看板摘要，读取摘要前必须先校验套餐看板权益。
     */
    public Map<String, Object> tenantDashboard(Long tenantId) {
        try {
            ensureAnalyticsFeatureEnabled(tenantId);
        } catch (IllegalStateException ex) {
            boolean demoFallbackAllowed = runtimeModeGuard == null || runtimeModeGuard.isDemoMode();
            if (!demoFallbackAllowed || !isDemoTenant(tenantId)
                    || !"当前租户未开通有效订阅".equals(ex.getMessage())) {
                throw ex;
            }
            // 演示账号依赖内存兜底租户，真实订阅表尚未初始化时允许进入首屏演示数据。
            log.warn("演示租户缺少有效订阅，已回落演示工作台: tenantId={}", tenantId);
        }
        return currentTenant(tenantId);
    }

    /**
     * 维护当前企业基础资料，租户编号只来自服务端登录态，避免前端通过 tenantId 修改其他企业。
     */
    public Map<String, Object> updateCurrentTenantProfile(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "企业名称不能为空");
        String industry = optionalString(body.get("industry"));
        String companySize = optionalString(body.get("companySize"));
        String contactName = optionalString(body.get("contactName"));
        String contactPhone = optionalString(body.get("contactPhone"));
        String contactEmail = normalizeTenantContactEmail(body.get("contactEmail"));
        String address = optionalString(body.get("address"));
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        tenant.updateProfile(name, industry, companySize, contactName, contactPhone, contactEmail, address);
        tenantMapper.updateById(tenant);
        writeTenantAuditLog(tenantId, actorUserId, "tenant.profile_updated",
                tenantProfileAuditDetail(name, industry, contactName));
        return tenantProfileRow(tenant);
    }

    /**
     * 从真实租户、订阅、套餐和业务数据表聚合当前租户工作台摘要。
     */
    private Map<String, Object> currentTenantFromMappers(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return null;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            return null;
        }
        Subscription subscription = loadCurrentSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenant.getId());
        data.put("name", tenant.getName());
        data.put("planName", plan == null ? "免费版" : plan.getName());
        data.put("memberCount", countTenantMembers(tenantId));
        data.put("customerUsage", countCustomers(tenantId));
        data.put("customerLimit", plan == null ? 20 : plan.getCustomerLimit());
        data.put("leadCount", countLeads(tenantId));
        data.put("leadLimit", plan == null ? 50 : plan.getLeadLimit());
        data.put("industry", tenant.getIndustry());
        data.put("companySize", tenant.getCompanySize());
        data.put("contactName", tenant.getContactName());
        data.put("contactPhone", tenant.getContactPhone());
        data.put("contactEmail", tenant.getContactEmail());
        data.put("address", tenant.getAddress());
        return data;
    }

    /**
     * 查询当前租户正式商用订阅摘要，供租户设置页展示套餐、权益、用量和到期提醒。
     */
    public Map<String, Object> commercialSubscriptionSummary(Long tenantId) {
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        Subscription subscription = loadCurrentSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        int memberLimit = plan == null ? 20 : plan.getMemberLimit();
        int customerLimit = plan == null ? 20 : plan.getCustomerLimit();
        int leadLimit = plan == null ? 50 : plan.getLeadLimit();
        Long memberUsage = countTenantMembers(tenantId);
        Long customerUsage = countCustomers(tenantId);
        Long leadUsage = countLeads(tenantId);
        String planCode = subscription == null ? "free" : subscription.getPlanCode();
        String planName = plan == null ? "免费版" : plan.getName();
        return row(
                "tenantId", tenant.getId(),
                "tenantName", tenant.getName(),
                "planCode", planCode,
                "planName", planName,
                "subscription", subscriptionSummaryRow(subscription),
                "usageRows", usageRows(memberUsage, memberLimit, customerUsage, customerLimit, leadUsage, leadLimit),
                "entitlementSummary", entitlementSummary(plan),
                "onlinePaymentSupported", false
        );
    }

    /**
     * 查询当前租户的商用订阅，套餐摘要以最新未归档订阅为准，兼容 formal、trialing 和 suspended 等状态。
     */
    private Subscription loadCurrentSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery()
                .notIn("status", "canceled", "archived")
                .orderByDesc("started_at")
                .orderByDesc("id")
                .last("limit 1"));
    }

    /**
     * 根据订阅套餐编码查询套餐权益，用于展示客户容量等额度。
     */
    private Plan loadPlan(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return null;
        }
        return planMapper.selectById(subscription.getPlanCode());
    }

    /**
     * 按租户统计成员数量，Mapper 缺失时返回 0 以兼容演示和单元测试场景。
     */
    private Long countTenantMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        requireRuntimeDependency(tenantMemberMapper, "成员用量数据源不可用");
        if (tenantMemberMapper == null) {
            return 0L;
        }
        return tenantMemberMapper.selectCount(tenantScope(tenantId).tenantMemberQuery());
    }

    /**
     * 统计当前租户客户数量，用于展示套餐客户容量使用情况。
     */
    private Long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        requireRuntimeDependency(customerMapper, "客户用量数据源不可用");
        if (customerMapper == null) {
            return 0L;
        }
        return customerMapper.selectCount(tenantScope(tenantId).customerQuery());
    }

    /**
     * 统计当前租户线索数量，用于租户工作台展示销售漏斗入口数据。
     */
    private Long countLeads(Long tenantId) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        requireRuntimeDependency(leadMapper, "线索用量数据源不可用");
        if (leadMapper == null) {
            return 0L;
        }
        return leadMapper.selectCount(tenantScope(tenantId).leadQuery());
    }

    /**
     * 真实模式要求租户摘要的核心用量依赖可用，演示和测试构造器保留兼容行为。
     */
    private void requireRuntimeDependency(Object dependency, String message) {
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(dependency, message);
        }
    }

    /**
     * 注入统一运行模式守卫，真实模式关闭企业摘要和租户状态演示回落。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 构造订阅摘要行，订阅缺失时返回免费版占位信息，页面仍能展示明确边界。
     */
    private Map<String, Object> subscriptionSummaryRow(Subscription subscription) {
        if (subscription == null) {
            return row("subscriptionId", null, "status", "inactive", "startedAt", null,
                    "endedAt", null, "expiresAt", null, "trial", false, "renewalReminderAt", null,
                    "expiryStatus", "unknown", "remainingDays", null, "accessPolicy", "normal");
        }
        return row(
                "subscriptionId", subscription.getId(),
                "status", subscription.getStatus(),
                "source", subscription.getSource(),
                "startedAt", subscription.getStartedAt(),
                "endedAt", subscription.getEndedAt(),
                "expiresAt", subscription.getExpiresAt(),
                "trial", subscription.isTrial(),
                "renewalReminderAt", subscription.getRenewalReminderAt(),
                "remark", subscription.getRemark(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", remainingDays(subscription),
                "accessPolicy", subscriptionAccessPolicy(subscription)
        );
    }

    /**
     * 构造套餐核心用量摘要，设置页只展示聚合数量，不暴露跨租户明细。
     */
    private List<Map<String, Object>> usageRows(Long memberUsage, int memberLimit,
                                                Long customerUsage, int customerLimit,
                                                Long leadUsage, int leadLimit) {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("label", "成员数", "used", memberUsage, "limit", memberLimit, "unit", "人"));
        rows.add(row("label", "客户数", "used", customerUsage, "limit", customerLimit, "unit", "个"));
        rows.add(row("label", "线索数", "used", leadUsage, "limit", leadLimit, "unit", "条"));
        return rows;
    }

    /**
     * 构造套餐权益摘要，页面只呈现内部套餐功能开关和限额，不包含任何支付或外部财务字段。
     */
    private List<Map<String, Object>> entitlementSummary(Plan plan) {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("label", "允许导出", "enabled", plan != null && plan.isExportEnabled(),
                "value", plan == null ? 0 : plan.getMonthlyExportLimit(), "unit", "次/月"));
        rows.add(row("label", "数据看板", "enabled", plan != null && plan.isAnalyticsEnabled(),
                "value", plan != null && plan.isAnalyticsEnabled() ? "已开通" : "未开通", "unit", ""));
        rows.add(row("label", "自动化规则", "enabled", plan != null && plan.getAutomationRuleLimit() > 0,
                "value", plan == null ? 0 : plan.getAutomationRuleLimit(), "unit", "条"));
        rows.add(row("label", "报表等级", "enabled", plan != null && !"none".equals(plan.getReportLevel()),
                "value", plan == null ? "none" : plan.getReportLevel(), "unit", ""));
        return rows;
    }

    /**
     * 计算订阅到期状态，租户设置页据此展示续期提醒优先级。
     */
    private String subscriptionExpiryStatus(Subscription subscription) {
        if (subscription == null || subscription.getEndedAt() == null) {
            return "unknown";
        }
        if ("expired".equals(subscription.getStatus()) || subscription.getEndedAt().isBefore(LocalDateTime.now())) {
            return "expired";
        }
        Long days = remainingDays(subscription);
        if (days != null && days <= 7L) {
            return "expiringSoon";
        }
        return "active";
    }

    /**
     * 计算剩余自然天数，过期订阅统一展示为 0 天，避免前端出现负数。
     */
    private Long remainingDays(Subscription subscription) {
        if (subscription == null || subscription.getEndedAt() == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(LocalDateTime.now().toLocalDate(),
                subscription.getEndedAt().toLocalDate());
        return Math.max(0L, days);
    }

    /**
     * 解释订阅访问策略，暂停和到期保留只读访问提示，取消类订阅不再允许正常访问。
     */
    private String subscriptionAccessPolicy(Subscription subscription) {
        String status = subscription == null ? null : subscription.getStatus();
        if ("suspended".equals(status)) {
            return "login_allowed_readonly";
        }
        if ("expired".equals(subscriptionExpiryStatus(subscription))) {
            return "login_allowed_readonly_high_consumption_blocked";
        }
        if ("canceled".equals(status) || "archived".equals(status)) {
            return "login_denied";
        }
        return "normal";
    }

    /**
     * 将租户资料维护结果转换为接口字段，只返回非敏感的企业基础信息。
     */
    private Map<String, Object> tenantProfileRow(Tenant tenant) {
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "status", tenant.getStatus(),
                "industry", tenant.getIndustry(),
                "companySize", tenant.getCompanySize(),
                "contactName", tenant.getContactName(),
                "contactPhone", tenant.getContactPhone(),
                "contactEmail", tenant.getContactEmail(),
                "address", tenant.getAddress()
        );
    }

    /**
     * 判断是否为内置演示租户，用于数据库未完整初始化时保护演示账号登录首屏。
     */
    private boolean isDemoTenant(Long tenantId) {
        for (Map<String, Object> demoTenant : demoTenants) {
            if (tenantId != null && tenantId.equals(demoTenant.get("tenantId"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 在租户看板读取前执行套餐看板功能校验。
     */
    private void ensureAnalyticsFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, "analytics");
        }
    }

    /**
     * 获取租户 Mapper，资料维护必须真实落库。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 写入租户审计日志，审计 Mapper 不可用时跳过以兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 规范化企业联系邮箱，未填写时允许为空，填写时至少满足基础邮箱格式要求。
     */
    private String normalizeTenantContactEmail(Object value) {
        String email = optionalString(value);
        if (email == null) {
            return null;
        }
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("联系邮箱格式不正确");
        }
        return email;
    }

    /**
     * 生成企业资料更新审计摘要，只记录非敏感基础资料，避免把联系方式之外的敏感内容写入审计。
     */
    private String tenantProfileAuditDetail(String name, String industry, String contactName) {
        StringBuilder detail = new StringBuilder("企业资料更新为名称=").append(name);
        if (industry != null) {
            detail.append("，行业=").append(industry);
        }
        if (contactName != null) {
            detail.append("，联系人=").append(contactName);
        }
        return detail.toString();
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空名称写入租户主表。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 创建当前租户的查询工厂，统一追加 tenant_id 边界条件。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 构造接口返回行，保持旧控制台接口的 Map 响应结构。
     */
    private Map<String, Object> row(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
