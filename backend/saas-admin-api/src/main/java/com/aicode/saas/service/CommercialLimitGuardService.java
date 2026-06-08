package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.CommercialLimitExemptionMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.CommercialLimitExemption;
import com.aicode.saas.module.billing.model.Subscription;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正式商用限额守卫服务，按订阅状态和套餐用量控制新增高消耗资源，不影响租户只读访问。
 */
@Service
public class CommercialLimitGuardService {
    private static final int MAX_EXEMPTION_DAYS = 30;
    private static final Map<String, LimitAction> LIMIT_ACTIONS = limitActions();
    private static final List<String> HIGH_CONSUMPTION_ACTIONS =
            Collections.unmodifiableList(new ArrayList<>(LIMIT_ACTIONS.keySet()));

    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CommercialUsageMeterService> usageMeterServiceProvider;
    private final ObjectProvider<CommercialLimitExemptionMapper> exemptionMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 兼容旧单元测试构造路径，只校验订阅状态，不启用用量和豁免判断。
     */
    public CommercialLimitGuardService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider) {
        this(subscriptionMapperProvider, null, null, null, null);
    }

    /**
     * 注入订阅、用量、豁免和审计依赖，新增动作必须统一经过该守卫。
     */
    @Autowired
    public CommercialLimitGuardService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                       ObjectProvider<CommercialUsageMeterService> usageMeterServiceProvider,
                                       ObjectProvider<CommercialLimitExemptionMapper> exemptionMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       RbacPermissionService rbacPermissionService) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.usageMeterServiceProvider = usageMeterServiceProvider;
        this.exemptionMapperProvider = exemptionMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 校验高消耗新增动作是否允许执行，到期和暂停只拦截新增，不拦截只读访问动作。
     */
    public void assertHighConsumptionActionAllowed(Long tenantId, String actionCode) {
        if (!isHighConsumptionAction(actionCode)) {
            return;
        }
        Subscription subscription = currentSubscription(tenantId);
        if ("suspended".equals(subscription.getStatus())) {
            throw new IllegalStateException("订阅已暂停，仅允许登录和只读访问");
        }
        if (isExpired(subscription)) {
            throw new IllegalStateException("订阅已到期，暂不能新增高消耗资源");
        }
        if ("canceled".equals(subscription.getStatus()) || "archived".equals(subscription.getStatus())) {
            throw new IllegalStateException("订阅已取消或归档，不能新增资源");
        }
    }

    /**
     * 校验指定新增动作的套餐用量额度，超限时返回结构化异常，短期豁免仅放行对应动作。
     */
    public void assertQuotaAvailable(Long tenantId, String actionCode, long requestedDelta) {
        assertHighConsumptionActionAllowed(tenantId, actionCode);
        LimitAction action = LIMIT_ACTIONS.get(actionCode);
        if (action == null) {
            return;
        }
        long safeRequestedDelta = Math.max(requestedDelta, 1L);
        Map<String, Object> usageRow = usageRow(tenantId, action.entitlementCode);
        long currentUsage = longValue(usageRow.get("usedValue"));
        long limitValue = longValue(usageRow.get("limitValue"));
        if (booleanValue(usageRow.get("allowOverage")) || currentUsage + safeRequestedDelta <= limitValue) {
            return;
        }
        if (hasActiveExemption(tenantId, actionCode, action.entitlementCode)) {
            return;
        }
        throw new CommercialLimitExceededException(actionCode, action.entitlementCode, action.moduleName,
                currentUsage, limitValue, safeRequestedDelta, action.upgradeSuggestion);
    }

    /**
     * 平台管理员创建短期限额豁免，必须保存原因和未来有效期并写入高风险审计。
     */
    public Map<String, Object> createLimitExemption(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                    Map<String, Object> body) {
        requirePlatformPermission(actorRoleScope, actorRoleCode);
        Long tenantId = requiredLong(body == null ? null : body.get("tenantId"), "租户ID不能为空");
        String actionCode = requiredText(body == null ? null : body.get("actionCode"), "豁免动作不能为空");
        LimitAction action = LIMIT_ACTIONS.get(actionCode);
        if (action == null) {
            throw new IllegalArgumentException("豁免动作不支持");
        }
        String reason = requiredText(body == null ? null : body.get("reason"), "豁免原因不能为空");
        LocalDateTime validUntil = futureTime(body == null ? null : body.get("validUntil"), "豁免有效期不能为空");
        if (validUntil.isAfter(LocalDateTime.now().plusDays(MAX_EXEMPTION_DAYS))) {
            throw new IllegalArgumentException("豁免有效期不能超过 30 天");
        }
        CommercialLimitExemption exemption = new CommercialLimitExemption(null, tenantId, actionCode,
                action.entitlementCode, action.moduleName, reason, validUntil, actorUserId);
        requireExemptionMapper().insert(exemption);
        writeExemptionAudit(actorUserId, tenantId, exemption);
        return exemptionRow(exemption);
    }

    /**
     * 查询订阅访问策略，前端和业务入口可据此展示登录、只读和高消耗动作限制。
     */
    public Map<String, Object> subscriptionAccessPolicy(Long tenantId) {
        Subscription subscription = currentSubscription(tenantId);
        boolean suspended = "suspended".equals(subscription.getStatus());
        boolean expired = isExpired(subscription);
        boolean closed = "canceled".equals(subscription.getStatus()) || "archived".equals(subscription.getStatus());
        return row(
                "tenantId", tenantId,
                "subscriptionStatus", subscription.getStatus(),
                "accessPolicy", accessPolicy(subscription),
                "loginAllowed", !closed,
                "readOnly", suspended || expired,
                "highConsumptionBlocked", suspended || expired || closed
        );
    }

    /**
     * 读取当前租户订阅，守卫缺少订阅时必须停止新增高消耗动作。
     */
    private Subscription currentSubscription(Long tenantId) {
        Subscription subscription = requireSubscriptionMapper().selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .last("limit 1"));
        if (subscription == null) {
            throw new IllegalStateException("当前租户订阅不存在，不能新增高消耗资源");
        }
        return subscription;
    }

    /**
     * 读取统一用量摘要中的指定权益行，避免业务入口各自实现计数口径。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> usageRow(Long tenantId, String entitlementCode) {
        CommercialUsageMeterService service = usageMeterServiceProvider == null
                ? null : usageMeterServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("商业用量组件不可用");
        }
        Object rowsValue = service.tenantUsageSummary(tenantId).get("rows");
        List<Map<String, Object>> rows = rowsValue instanceof List ? (List<Map<String, Object>>) rowsValue
                : Collections.emptyList();
        for (Map<String, Object> row : rows) {
            if (row != null && entitlementCode.equals(row.get("entitlementCode"))) {
                return row;
            }
        }
        throw new IllegalStateException("套餐权益用量口径不存在");
    }

    /**
     * 判断当前租户是否存在仍在有效期内的对应动作豁免。
     */
    private boolean hasActiveExemption(Long tenantId, String actionCode, String entitlementCode) {
        CommercialLimitExemptionMapper mapper = exemptionMapperProvider == null
                ? null : exemptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        List<CommercialLimitExemption> exemptions = mapper.selectList(new QueryWrapper<CommercialLimitExemption>()
                .eq("tenant_id", tenantId)
                .eq("action_code", actionCode)
                .eq("active", true)
                .gt("valid_until", now));
        if (exemptions == null) {
            return false;
        }
        for (CommercialLimitExemption exemption : exemptions) {
            if (exemption != null && tenantId.equals(exemption.getTenantId())
                    && exemption.isUsableFor(actionCode, entitlementCode, now)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 平台豁免属于运营高风险动作，必须具备平台租户管理权限。
     */
    private void requirePlatformPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(actorRoleScope)) {
            throw new org.springframework.security.access.AccessDeniedException("限额豁免只能由平台维护");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("平台权限组件不可用");
        }
        rbacPermissionService.requirePermission(actorRoleScope, actorRoleCode, "platform.tenant.manage");
    }

    /**
     * 写入短期豁免审计，原因和有效期都进入审计详情，便于后续复核。
     */
    private void writeExemptionAudit(Long actorUserId, Long tenantId, CommercialLimitExemption exemption) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            return;
        }
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "commercial_limit_exemption.created",
                "tenantId=" + tenantId
                        + "，actionCode=" + exemption.getActionCode()
                        + "，entitlementCode=" + exemption.getEntitlementCode()
                        + "，reason=" + exemption.getReason()
                        + "，validUntil=" + exemption.getValidUntil());
        log.markObject("commercial_limit_exemption", exemption.getId(), "high");
        mapper.insert(log);
    }

    /**
     * 将豁免记录转换为接口行，不返回任何支付、发票或外部财务字段。
     */
    private Map<String, Object> exemptionRow(CommercialLimitExemption exemption) {
        return row(
                "id", exemption.getId(),
                "tenantId", exemption.getTenantId(),
                "actionCode", exemption.getActionCode(),
                "entitlementCode", exemption.getEntitlementCode(),
                "moduleName", exemption.getModuleName(),
                "reason", exemption.getReason(),
                "validUntil", exemption.getValidUntil(),
                "active", exemption.getActive(),
                "createdByUserId", exemption.getCreatedByUserId(),
                "createdAt", exemption.getCreatedAt()
        );
    }

    /**
     * 判断动作是否属于本轮定义的高消耗新增资源。
     */
    private boolean isHighConsumptionAction(String actionCode) {
        return HIGH_CONSUMPTION_ACTIONS.contains(actionCode);
    }

    /**
     * 判断订阅是否已经到期，状态 expired 或 ended_at 早于当前时间都视为到期。
     */
    private boolean isExpired(Subscription subscription) {
        return "expired".equals(subscription.getStatus())
                || (subscription.getEndedAt() != null && subscription.getEndedAt().isBefore(LocalDateTime.now()));
    }

    /**
     * 解释访问策略，暂停和到期保留登录只读，取消归档禁止继续登录。
     */
    private String accessPolicy(Subscription subscription) {
        if ("suspended".equals(subscription.getStatus())) {
            return "login_allowed_readonly";
        }
        if (isExpired(subscription)) {
            return "login_allowed_readonly_high_consumption_blocked";
        }
        if ("canceled".equals(subscription.getStatus()) || "archived".equals(subscription.getStatus())) {
            return "login_denied";
        }
        return "normal";
    }

    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return mapper;
    }

    private CommercialLimitExemptionMapper requireExemptionMapper() {
        CommercialLimitExemptionMapper mapper = exemptionMapperProvider == null ? null : exemptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("限额豁免组件不可用");
        }
        return mapper;
    }

    /**
     * 读取必填 Long 参数，平台设置豁免必须明确指定租户。
     */
    private Long requiredLong(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        Long number = value instanceof Number ? ((Number) value).longValue() : Long.parseLong(String.valueOf(value));
        if (number <= 0L) {
            throw new IllegalArgumentException(message);
        }
        return number;
    }

    /**
     * 读取必填文本并限制长度，避免空原因或超长原因进入审计。
     */
    private String requiredText(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        String text = String.valueOf(value).trim();
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    /**
     * 读取未来时间，过期豁免不能作为新增动作放行依据。
     */
    private LocalDateTime futureTime(Object value, String message) {
        String text = requiredText(value, message);
        try {
            LocalDateTime time = value instanceof LocalDateTime ? (LocalDateTime) value : LocalDateTime.parse(text);
            if (!time.isAfter(LocalDateTime.now())) {
                throw new IllegalArgumentException("豁免有效期必须晚于当前时间");
            }
            return time;
        } catch (java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("豁免有效期格式不正确");
        }
    }

    /**
     * 读取布尔值，兼容 MyBatis 返回的 Boolean、Number 和字符串。
     */
    private boolean booleanValue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        return value != null && Boolean.parseBoolean(String.valueOf(value));
    }

    /**
     * 读取长整型用量值，摘要缺失时按 0 处理以便配置缺口也能被限额规则拦截。
     */
    private long longValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        return Long.parseLong(String.valueOf(value));
    }

    /**
     * 构造保持插入顺序的策略行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 定义动作到权益口径的映射，新增入口只引用动作编码避免重复硬编码模块文案。
     */
    private static Map<String, LimitAction> limitActions() {
        Map<String, LimitAction> actions = new LinkedHashMap<>();
        actions.put("member.create", new LimitAction("member.limit", "成员数",
                "请升级套餐或联系平台设置短期豁免后再邀请成员。"));
        actions.put("customer.create", new LimitAction("customer.limit", "客户数",
                "请升级套餐或联系平台设置短期豁免后再新增客户。"));
        actions.put("lead.create", new LimitAction("lead.limit", "线索数",
                "请升级套餐或联系平台设置短期豁免后再新增线索。"));
        actions.put("opportunity.create", new LimitAction("opportunity.limit", "商机数",
                "请升级套餐或联系平台设置短期豁免后再新增商机。"));
        actions.put("contract.create", new LimitAction("contract.limit", "合同数",
                "请升级套餐或联系平台设置短期豁免后再新增合同。"));
        actions.put("attachment.upload", new LimitAction("attachment.storage.mb", "附件容量",
                "请升级套餐或联系平台设置短期豁免后再上传附件。"));
        actions.put("automation.rule.create", new LimitAction("automation.rule.limit", "自动化规则数",
                "请升级套餐或联系平台设置短期豁免后再创建自动化规则。"));
        actions.put("export.run", new LimitAction("export.monthly", "月导出次数",
                "请升级套餐或联系平台设置短期豁免后再导出。"));
        actions.put("import.batch.create", new LimitAction("import.batch.monthly", "月导入批次数",
                "请升级套餐或联系平台设置短期豁免后再创建导入批次。"));
        return Collections.unmodifiableMap(actions);
    }

    /**
     * 限额动作定义，封装动作编码对应的权益编码、模块名称和升级建议。
     */
    private static class LimitAction {
        private final String entitlementCode;
        private final String moduleName;
        private final String upgradeSuggestion;

        /**
         * 创建限额动作定义，用于统一生成超限响应。
         */
        private LimitAction(String entitlementCode, String moduleName, String upgradeSuggestion) {
            this.entitlementCode = entitlementCode;
            this.moduleName = moduleName;
            this.upgradeSuggestion = upgradeSuggestion;
        }
    }
}
