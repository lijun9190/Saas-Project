package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionStatusHistoryMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.billing.model.SubscriptionStatusHistory;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantAcceptanceStateMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceState;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/**
 * 正式商用订阅服务，负责平台维护租户订阅状态、周期和状态历史。
 */
@Service
public class CommercialSubscriptionService {
    private static final String TENANT_MANAGE_PERMISSION = "platform.tenant.manage";
    private static final List<String> SUPPORTED_STATUSES = Arrays.asList(
            "trialing",
            "pending_formal",
            "formal",
            "suspended",
            "expired",
            "canceled",
            "archived"
    );
    private static final List<String> EXTERNAL_COMMERCIAL_FIELDS = Arrays.asList(
            "paymentChannel",
            "paymentNo",
            "invoiceNo",
            "taxNo",
            "externalFinanceId",
            "notifyTenant",
            "sendEmail",
            "sendSms"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<SubscriptionStatusHistoryMapper> historyMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PilotTenantAcceptanceStateMapper> acceptanceStateMapperProvider;
    private final ObjectProvider<PilotIssueMapper> pilotIssueMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入订阅服务依赖，订阅维护必须同时写当前订阅、状态历史和平台审计。
     */
    public CommercialSubscriptionService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                         ObjectProvider<PlanMapper> planMapperProvider,
                                         ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                         ObjectProvider<SubscriptionStatusHistoryMapper> historyMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         RbacPermissionService rbacPermissionService) {
        this(tenantMapperProvider, planMapperProvider, subscriptionMapperProvider, historyMapperProvider,
                auditLogMapperProvider, null, null, rbacPermissionService);
    }

    /**
     * 注入正式商用订阅完整依赖，试用转正式需要读取试点验收状态和阻塞问题门禁。
     */
    @Autowired
    public CommercialSubscriptionService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                         ObjectProvider<PlanMapper> planMapperProvider,
                                         ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                         ObjectProvider<SubscriptionStatusHistoryMapper> historyMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         ObjectProvider<PilotTenantAcceptanceStateMapper> acceptanceStateMapperProvider,
                                         ObjectProvider<PilotIssueMapper> pilotIssueMapperProvider,
                                         RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.acceptanceStateMapperProvider = acceptanceStateMapperProvider;
        this.pilotIssueMapperProvider = pilotIssueMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 平台创建或覆盖租户正式商用订阅，记录套餐、状态、周期、试用标记、提醒时间和备注。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createSubscription(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                  Map<String, Object> body) {
        requirePlatformSubscriptionPermission(actorRoleScope, actorRoleCode);
        rejectExternalCommercialFields(body);
        Map<String, Object> input = requiredBody(body);
        Long tenantId = requiredLong(input.get("tenantId"), "租户ID不能为空");
        Tenant tenant = requireTenant(tenantId);
        String planCode = requiredText(input.get("planCode"), "套餐编码不能为空", 32);
        Plan plan = requirePlan(planCode);
        String status = normalizedStatus(input.get("status"));
        LocalDateTime startedAt = requiredDateTime(input.get("startedAt"), "订阅开始时间不能为空");
        LocalDateTime endedAt = requiredDateTime(firstPresent(input, "endedAt", "expiresAt"),
                "订阅结束时间不能为空");
        boolean trial = booleanValue(input.getOrDefault("trial", false), "试用标记必须是布尔值");
        LocalDateTime renewalReminderAt = optionalDateTime(input.get("renewalReminderAt"));
        String remark = optionalText(input.get("remark"), 500);
        String reason = requiredText(input.get("reason"), "订阅状态变更原因不能为空", 500);
        String source = optionalText(input.getOrDefault("source", "platform_manual"), 32);
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenant.getId()).last("limit 1"));
        String previousStatus = subscription == null ? null : subscription.getStatus();
        if (subscription == null) {
            subscription = new Subscription(null, tenant.getId(), plan.getCode(), status, startedAt, endedAt,
                    trial, renewalReminderAt, remark, source);
            subscriptionMapper.insert(subscription);
        } else {
            subscription.updateCommercialDefinition(plan.getCode(), status, startedAt, endedAt, trial,
                    renewalReminderAt, remark, source);
            subscriptionMapper.updateById(subscription);
        }
        writeStatusHistory(subscription, previousStatus, status, actorUserId, reason);
        writeSubscriptionAudit(actorUserId, tenant.getId(), "commercial_subscription.created",
                previousStatus, status, reason, subscription);
        return subscriptionRow(subscription, previousStatus, reason);
    }

    /**
     * 将已验收通过的试点租户转为正式订阅，先校验试点门禁和租户启用状态，再写订阅和生命周期历史。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> convertPilotToFormal(Long actorUserId, String actorRoleScope,
                                                    String actorRoleCode, Long tenantId,
                                                    Map<String, Object> body) {
        requirePlatformSubscriptionPermission(actorRoleScope, actorRoleCode);
        rejectExternalCommercialFields(body);
        Tenant tenant = requireTenant(tenantId);
        requireActiveTenantForFormalConversion(tenant);
        requireAcceptedPilotGate(tenant.getId());
        requireNoBlockingPilotIssues(tenant.getId());
        Map<String, Object> input = requiredBody(body);
        String planCode = requiredText(input.get("planCode"), "套餐编码不能为空", 32);
        Plan plan = requirePlan(planCode);
        LocalDateTime startedAt = requiredDateTime(input.get("startedAt"), "订阅开始时间不能为空");
        LocalDateTime endedAt = requiredDateTime(firstPresent(input, "endedAt", "expiresAt"),
                "订阅结束时间不能为空");
        requireValidPeriod(startedAt, endedAt);
        LocalDateTime renewalReminderAt = optionalDateTime(input.get("renewalReminderAt"));
        String remark = requiredText(input.get("remark"), "商务备注不能为空", 500);
        String reason = requiredText(input.get("reason"), "转正式原因不能为空", 500);
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenant.getId()).last("limit 1"));
        String previousStatus = subscription == null ? null : subscription.getStatus();
        if (subscription == null) {
            subscription = new Subscription(null, tenant.getId(), plan.getCode(), "formal", startedAt, endedAt,
                    false, renewalReminderAt, remark, "pilot_conversion");
            subscriptionMapper.insert(subscription);
        } else {
            subscription.updateCommercialDefinition(plan.getCode(), "formal", startedAt, endedAt, false,
                    renewalReminderAt, remark, "pilot_conversion");
            subscriptionMapper.updateById(subscription);
        }
        writeStatusHistory(subscription, previousStatus, "formal", actorUserId, reason);
        writeSubscriptionAudit(actorUserId, tenant.getId(), "commercial_subscription.converted_formal",
                previousStatus, "formal", reason, subscription);
        writeFormalLifecycleHistory(actorUserId, tenant.getId(), reason);
        return subscriptionRow(subscription, previousStatus, reason);
    }

    /**
     * 平台变更租户订阅状态，只更新状态字段并写入状态历史，不触发真实扣费或外部通知。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> changeSubscriptionStatus(Long actorUserId, String actorRoleScope,
                                                        String actorRoleCode, Long tenantId,
                                                        Map<String, Object> body) {
        requirePlatformSubscriptionPermission(actorRoleScope, actorRoleCode);
        rejectExternalCommercialFields(body);
        Tenant tenant = requireTenant(tenantId);
        Map<String, Object> input = requiredBody(body);
        String status = normalizedStatus(firstPresent(input, "status", "subscriptionStatus"));
        String reason = requiredText(input.get("reason"), "订阅状态变更原因不能为空", 500);
        Subscription subscription = requireCurrentSubscription(tenant.getId());
        String previousStatus = subscription.getStatus();
        subscription.changeStatus(status);
        requireSubscriptionMapper().updateById(subscription);
        writeStatusHistory(subscription, previousStatus, status, actorUserId, reason);
        writeSubscriptionAudit(actorUserId, tenant.getId(), "commercial_subscription.status_changed",
                previousStatus, status, reason, subscription);
        return subscriptionRow(subscription, previousStatus, reason);
    }

    /**
     * 查询租户订阅状态历史，只返回内部运营字段，不返回支付、发票或外部财务信息。
     */
    public List<Map<String, Object>> subscriptionStatusHistory(String actorRoleScope, String actorRoleCode,
                                                               Long tenantId) {
        requirePlatformSubscriptionPermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<SubscriptionStatusHistory> histories = requireHistoryMapper().selectList(
                new QueryWrapper<SubscriptionStatusHistory>()
                        .eq("tenant_id", tenant.getId())
                        .orderByAsc("changed_at")
                        .orderByAsc("id"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (histories == null) {
            return rows;
        }
        for (SubscriptionStatusHistory history : histories) {
            rows.add(historyRow(history));
        }
        return rows;
    }

    /**
     * 查询平台订阅到期待处理列表，只返回即将到期、已到期、暂停或状态未知的内部运营字段。
     */
    public List<Map<String, Object>> subscriptionExpiryWorklist(String actorRoleScope, String actorRoleCode) {
        requirePlatformSubscriptionPermission(actorRoleScope, actorRoleCode);
        List<Subscription> subscriptions = requireSubscriptionMapper().selectList(new QueryWrapper<Subscription>()
                .notIn("status", "canceled", "archived")
                .orderByAsc("ended_at")
                .orderByAsc("id"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (subscriptions == null) {
            return rows;
        }
        for (Subscription subscription : subscriptions) {
            if (subscriptionNeedsExpiryAttention(subscription)) {
                rows.add(subscriptionExpiryRow(subscription));
            }
        }
        return rows;
    }

    /**
     * 写入订阅状态历史，创建订阅时 fromStatus 为空，后续变更必须保留原状态。
     */
    private void writeStatusHistory(Subscription subscription, String fromStatus, String toStatus,
                                    Long actorUserId, String reason) {
        requireHistoryMapper().insert(new SubscriptionStatusHistory(null, subscription.getId(),
                subscription.getTenantId(), fromStatus, toStatus, actorUserId, reason, LocalDateTime.now()));
    }

    /**
     * 写入平台订阅审计，详情只包含内部订阅字段并明确不触发外部商业动作。
     */
    private void writeSubscriptionAudit(Long actorUserId, Long tenantId, String action, String previousStatus,
                                        String status, String reason, Subscription subscription) {
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, action,
                "tenantId=" + tenantId
                        + "，subscriptionId=" + subscription.getId()
                        + "，planCode=" + subscription.getPlanCode()
                        + "，fromStatus=" + previousStatus
                        + "，toStatus=" + status
                        + "，reason=" + reason
                        + "，internalOnly=true"
                        + "，noExternalCharge=true"
                        + "，noExternalNotification=true");
        audit.markObject("commercial_subscription", tenantId, highRiskStatus(status) ? "high" : "normal");
        requireAuditLogMapper().insert(audit);
    }

    /**
     * 写入租户运营生命周期历史，试用转正式只记录内部生命周期状态，不触发外部商业动作。
     */
    private void writeFormalLifecycleHistory(Long actorUserId, Long tenantId, String reason) {
        AuditLogMapper auditLogMapper = requireAuditLogMapper();
        String previousStatus = latestLifecycleStatus(auditLogMapper, tenantId);
        String fromStatus = previousStatus == null ? "unassigned" : previousStatus;
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, "tenant.lifecycle_status_changed",
                "statusDomain=tenant_lifecycle"
                        + "，tenantId=" + tenantId
                        + "，fromStatus=" + fromStatus
                        + "，toStatus=formal"
                        + "，reason=" + reason
                        + "，internalOnly=true"
                        + "，noExternalCommercialAction=true");
        audit.markObject("tenant_lifecycle", tenantId, "normal");
        auditLogMapper.insert(audit);
    }

    /**
     * 构造订阅响应行，平台和租户侧都只读取内部商用订阅口径。
     */
    private Map<String, Object> subscriptionRow(Subscription subscription, String previousStatus, String reason) {
        return row(
                "id", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "status", subscription.getStatus(),
                "previousStatus", previousStatus,
                "startedAt", subscription.getStartedAt(),
                "endedAt", subscription.getEndedAt(),
                "trial", subscription.isTrial(),
                "renewalReminderAt", subscription.getRenewalReminderAt(),
                "remark", subscription.getRemark(),
                "source", subscription.getSource(),
                "reason", reason,
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "accessPolicy", subscriptionAccessPolicy(subscription)
        );
    }

    /**
     * 构造订阅到期待处理行，平台只需要内部状态、剩余天数和访问策略。
     */
    private Map<String, Object> subscriptionExpiryRow(Subscription subscription) {
        return row(
                "id", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "subscriptionStatus", subscription.getStatus(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", remainingDays(subscription),
                "endedAt", subscription.getEndedAt(),
                "renewalReminderAt", subscription.getRenewalReminderAt(),
                "accessPolicy", subscriptionAccessPolicy(subscription)
        );
    }

    /**
     * 构造订阅状态历史响应行，避免把外部支付或财务字段混入页面展示。
     */
    private Map<String, Object> historyRow(SubscriptionStatusHistory history) {
        return row(
                "id", history.getId(),
                "subscriptionId", history.getSubscriptionId(),
                "tenantId", history.getTenantId(),
                "fromStatus", history.getFromStatus(),
                "toStatus", history.getToStatus(),
                "changedByUserId", history.getActorUserId(),
                "reason", history.getReason(),
                "changedAt", history.getChangedAt()
        );
    }

    /**
     * 校验平台订阅维护权限，租户侧请求必须在触碰订阅数据前被拒绝。
     */
    private void requirePlatformSubscriptionPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("订阅只能由平台维护，租户只读");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), TENANT_MANAGE_PERMISSION);
    }

    /**
     * 拒绝外部收费、发票、财务同步和通知字段，确保本轮只维护内部订阅状态。
     */
    private void rejectExternalCommercialFields(Map<String, Object> body) {
        if (body == null) {
            return;
        }
        for (String field : EXTERNAL_COMMERCIAL_FIELDS) {
            if (body.containsKey(field)) {
                throw new IllegalArgumentException("订阅状态不触发真实扣费或外部通知");
            }
        }
    }

    /**
     * 查询并校验租户存在，订阅必须绑定真实租户。
     */
    private Tenant requireTenant(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("租户ID不能为空");
        }
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("租户不存在");
        }
        return tenant;
    }

    /**
     * 校验租户账号处于启用状态，停用或异常租户不得直接转为正式订阅。
     */
    private void requireActiveTenantForFormalConversion(Tenant tenant) {
        if (!"active".equals(optionalString(tenant.getStatus()))) {
            throw new IllegalArgumentException("租户状态不是启用，不能转正式");
        }
    }

    /**
     * 校验试点验收门禁，只有验收状态 accepted 的租户允许进入正式订阅。
     */
    private void requireAcceptedPilotGate(Long tenantId) {
        PilotTenantAcceptanceState state = requireAcceptanceStateMapper().selectOne(
                new QueryWrapper<PilotTenantAcceptanceState>().eq("tenant_id", tenantId).last("limit 1"));
        if (state == null || !"accepted".equals(state.getAcceptanceStatus())) {
            throw new IllegalArgumentException("试点未验收通过，不能转正式");
        }
        if (optionalString(state.getConclusion()) == null) {
            throw new IllegalArgumentException("试点验收结论不能为空，不能转正式");
        }
    }

    /**
     * 校验没有未关闭阻塞试点的问题，避免试点风险未解除时误转正式。
     */
    private void requireNoBlockingPilotIssues(Long tenantId) {
        Long count = requirePilotIssueMapper().selectCount(new QueryWrapper<PilotIssue>()
                .eq("tenant_id", tenantId)
                .eq("blocking_pilot", true)
                .notIn("status", "resolved", "closed"));
        if (count != null && count > 0) {
            throw new IllegalArgumentException("存在未关闭阻塞问题，不能转正式");
        }
    }

    /**
     * 查询并校验套餐存在，订阅不能绑定无效套餐编码。
     */
    private Plan requirePlan(String planCode) {
        Plan plan = requirePlanMapper().selectById(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        if (!"active".equals(plan.getStatus())) {
            throw new IllegalArgumentException("套餐未启用，不能转正式");
        }
        return plan;
    }

    /**
     * 查询当前租户订阅，状态变更必须基于已有订阅执行。
     */
    private Subscription requireCurrentSubscription(Long tenantId) {
        Subscription subscription = requireSubscriptionMapper().selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .last("limit 1"));
        if (subscription == null) {
            throw new IllegalArgumentException("租户订阅不存在");
        }
        return subscription;
    }

    /**
     * 标准化订阅状态，状态枚举必须覆盖试用、待转正式、正式、暂停、到期、取消和归档。
     */
    private String normalizedStatus(Object value) {
        String status = requiredText(value, "订阅状态不能为空", 32);
        if (SUPPORTED_STATUSES.contains(status)) {
            return status;
        }
        throw new IllegalArgumentException("订阅状态不支持");
    }

    /**
     * 判断暂停、到期、取消和归档是否属于高风险订阅状态。
     */
    private boolean highRiskStatus(String status) {
        return "suspended".equals(status) || "expired".equals(status)
                || "canceled".equals(status) || "archived".equals(status);
    }

    /**
     * 判断订阅是否需要进入平台到期待处理列表，正常未到提醒窗口的订阅不返回。
     */
    private boolean subscriptionNeedsExpiryAttention(Subscription subscription) {
        String expiryStatus = subscriptionExpiryStatus(subscription);
        return !"active".equals(expiryStatus) || "suspended".equals(subscription.getStatus());
    }

    /**
     * 计算订阅到期状态，ended_at 是本轮正式商用订阅到期判断的事实字段。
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
            return "expiring_soon";
        }
        return "active";
    }

    /**
     * 计算剩余自然天数，已过期订阅归零展示，避免前端出现负数。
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
     * 解释订阅访问策略，暂停和到期保留登录与只读访问，取消和归档不再允许登录。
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
     * 校验请求体存在，避免空请求在读取字段时触发空指针。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 按字段顺序读取第一个存在的请求值，用于兼容 endedAt 和 expiresAt。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        if (body == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 读取必填长整型参数，兼容 JSON 数字和字符串数字。
     */
    private Long requiredLong(Object value, String message) {
        String text = requiredText(value, message, 32);
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填时间参数，前端使用 ISO LocalDateTime 字符串传递。
     */
    private LocalDateTime requiredDateTime(Object value, String message) {
        LocalDateTime parsed = optionalDateTime(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 校验正式订阅周期必须结束晚于开始，避免生成无效账期口径。
     */
    private void requireValidPeriod(LocalDateTime startedAt, LocalDateTime endedAt) {
        if (!endedAt.isAfter(startedAt)) {
            throw new IllegalArgumentException("订阅结束时间必须晚于开始时间");
        }
    }

    /**
     * 读取可选时间参数，支持 LocalDateTime 对象和 ISO LocalDateTime 字符串。
     */
    private LocalDateTime optionalDateTime(Object value) {
        if (value == null || optionalString(value) == null) {
            return null;
        }
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        try {
            return LocalDateTime.parse(String.valueOf(value).trim());
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("时间格式不合法");
        }
    }

    /**
     * 读取布尔字段，试用标记必须是明确的 true 或 false。
     */
    private boolean booleanValue(Object value, String message) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException(message);
    }

    /**
     * 读取必填文本并限制长度，避免订阅原因和备注超出数据库定义。
     */
    private String requiredText(Object value, String message, int maxLength) {
        String text = optionalText(value, maxLength);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本并限制最大长度，空白文本统一按空值处理。
     */
    private String optionalText(Object value, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException("文本长度不能超过" + maxLength + "个字符");
        }
        return text;
    }

    /**
     * 将对象规范化为去空白字符串，空值或空白内容返回 null。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private PlanMapper requirePlanMapper() {
        PlanMapper mapper = planMapperProvider == null ? null : planMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("套餐组件不可用");
        }
        return mapper;
    }

    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null
                ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅组件不可用");
        }
        return mapper;
    }

    private SubscriptionStatusHistoryMapper requireHistoryMapper() {
        SubscriptionStatusHistoryMapper mapper = historyMapperProvider == null
                ? null : historyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅状态历史组件不可用");
        }
        return mapper;
    }

    private AuditLogMapper requireAuditLogMapper() {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台审计组件不可用");
        }
        return mapper;
    }

    private PilotTenantAcceptanceStateMapper requireAcceptanceStateMapper() {
        PilotTenantAcceptanceStateMapper mapper = acceptanceStateMapperProvider == null
                ? null : acceptanceStateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点验收状态组件不可用");
        }
        return mapper;
    }

    private PilotIssueMapper requirePilotIssueMapper() {
        PilotIssueMapper mapper = pilotIssueMapperProvider == null ? null : pilotIssueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点问题组件不可用");
        }
        return mapper;
    }

    /**
     * 查询最近一次生命周期状态，转正式历史需要保留前序内部运营状态。
     */
    private String latestLifecycleStatus(AuditLogMapper auditLogMapper, Long tenantId) {
        AuditLog latest = auditLogMapper.selectOne(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .eq("action", "tenant.lifecycle_status_changed")
                .orderByDesc("created_at")
                .last("limit 1"));
        return latest == null ? null : detailValue(latest.getDetail(), "toStatus");
    }

    /**
     * 从生命周期审计详情中读取状态字段，详情格式由平台生命周期服务统一写入。
     */
    private String detailValue(String detail, String key) {
        if (detail == null || key == null) {
            return null;
        }
        String marker = key + "=";
        int start = detail.indexOf(marker);
        if (start < 0) {
            return null;
        }
        int valueStart = start + marker.length();
        int valueEnd = detail.indexOf('，', valueStart);
        if (valueEnd < 0) {
            valueEnd = detail.length();
        }
        return detail.substring(valueStart, valueEnd).trim();
    }

    /**
     * 构造保持插入顺序的响应行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
