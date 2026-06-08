package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正式商用套餐权益服务，负责平台维护权益定义并向租户提供只读摘要。
 */
@Service
public class CommercialEntitlementService {
    private static final String PLAN_MANAGE_PERMISSION = "platform.plan.manage";

    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入套餐、权益、审计和权限依赖，权益维护必须由平台权限控制并写入审计。
     */
    @Autowired
    public CommercialEntitlementService(ObjectProvider<PlanMapper> planMapperProvider,
                                        ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        RbacPermissionService rbacPermissionService,
                                        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider) {
        this.planMapperProvider = planMapperProvider;
        this.entitlementMapperProvider = entitlementMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 兼容旧测试构造器，未注入订阅 Mapper 时仍可维护和读取套餐权益定义。
     */
    public CommercialEntitlementService(ObjectProvider<PlanMapper> planMapperProvider,
                                        ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        RbacPermissionService rbacPermissionService) {
        this(planMapperProvider, entitlementMapperProvider, auditLogMapperProvider, rbacPermissionService, null);
    }

    /**
     * 平台新增或更新套餐权益定义，套餐存在性、权限和字段口径都在服务端统一校验。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> savePlanEntitlement(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                   String planCode, Map<String, Object> body) {
        requirePlatformPlanPermission(actorRoleScope, actorRoleCode);
        Plan plan = requirePlan(planCode);
        Map<String, Object> input = requiredBody(body);
        String entitlementCode = requiredCode(input.get("entitlementCode"), "权益编码不能为空", 64);
        String entitlementName = requiredText(input.get("entitlementName"), "权益名称不能为空", 128);
        String entitlementType = enumValue(input.get("entitlementType"), null, "权益类型不合法",
                "feature", "quantity", "usage");
        boolean enabled = booleanValue(input.getOrDefault("enabled", true), "权益启用状态必须是布尔值");
        Integer limitValue = normalizedLimitValue(entitlementType, input.get("limitValue"));
        String unit = optionalText(input.get("unit"), 32);
        boolean allowOverage = booleanValue(input.getOrDefault("allowOverage", false), "是否可超限必须是布尔值");
        int displayOrder = nonNegativeInt(input.getOrDefault("displayOrder", 0), "权益排序不能为空", "权益排序不能小于 0");
        PlanEntitlementMapper entitlementMapper = requireEntitlementMapper();
        PlanEntitlementDefinition entitlement = entitlementMapper.selectOne(new QueryWrapper<PlanEntitlementDefinition>()
                .eq("plan_code", plan.getCode())
                .eq("entitlement_code", entitlementCode));
        if (entitlement == null) {
            entitlement = new PlanEntitlementDefinition(null, plan.getCode(), entitlementCode, entitlementName,
                    entitlementType, enabled, limitValue, unit, allowOverage, displayOrder);
            entitlementMapper.insert(entitlement);
        } else {
            entitlement.updateDefinition(entitlementName, entitlementType, enabled, limitValue, unit,
                    allowOverage, displayOrder);
            entitlementMapper.updateById(entitlement);
        }
        platformAuditWriter.write(actorUserId, "commercial_entitlement.saved",
                "维护正式商用套餐权益 planCode=" + plan.getCode()
                        + ", entitlementCode=" + entitlement.getEntitlementCode()
                        + ", entitlementType=" + entitlement.getEntitlementType()
                        + ", allowOverage=" + entitlement.isAllowOverage());
        return entitlementRow(entitlement);
    }

    /**
     * 查询租户侧套餐权益摘要，租户只能读取平台定义，不允许通过该入口写入或修改权益。
     */
    public List<Map<String, Object>> tenantEntitlements(Long tenantId, String planCode) {
        String normalizedPlanCode = requiredCode(planCode, "套餐编码不能为空", 32);
        List<PlanEntitlementDefinition> entitlements = requireEntitlementMapper()
                .selectList(new QueryWrapper<PlanEntitlementDefinition>()
                        .eq("plan_code", normalizedPlanCode)
                        .orderByAsc("display_order")
                        .orderByAsc("id"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (entitlements == null) {
            return rows;
        }
        for (PlanEntitlementDefinition entitlement : entitlements) {
            if (entitlement != null && normalizedPlanCode.equals(entitlement.getPlanCode())) {
                rows.add(entitlementRow(entitlement));
            }
        }
        return rows;
    }

    /**
     * 返回正式商用 CRM 功能权益目录，编码作为后端拦截和前端展示过滤的稳定契约。
     */
    public List<Map<String, Object>> crmFeatureCatalog() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CommercialFeatureEntitlements.FeatureDefinition definition : CommercialFeatureEntitlements.catalog()) {
            rows.add(definition.toRow());
        }
        return rows;
    }

    /**
     * 查询当前租户订阅套餐下的功能权益摘要，缺失的功能权益按未开通处理。
     */
    public Map<String, Object> tenantFeatureEntitlements(Long tenantId) {
        Subscription subscription = activeSubscription(tenantId);
        String planCode = requiredCode(subscription.getPlanCode(), "套餐编码不能为空", 32);
        List<PlanEntitlementDefinition> entitlements = requireEntitlementMapper()
                .selectList(new QueryWrapper<PlanEntitlementDefinition>()
                        .eq("plan_code", planCode)
                        .eq("entitlement_type", "feature")
                        .orderByAsc("display_order")
                        .orderByAsc("id"));
        Map<String, PlanEntitlementDefinition> definitions = featureDefinitionMap(planCode, entitlements);
        Map<String, Object> features = new LinkedHashMap<>();
        List<String> enabledFeatureCodes = new ArrayList<>();
        for (CommercialFeatureEntitlements.FeatureDefinition catalogItem : CommercialFeatureEntitlements.catalog()) {
            PlanEntitlementDefinition entitlement = definitions.get(catalogItem.getFeatureCode());
            boolean enabled = entitlement != null && entitlement.isEnabled();
            if (enabled) {
                enabledFeatureCodes.add(catalogItem.getFeatureCode());
            }
            features.put(catalogItem.getFeatureCode(), featureRow(catalogItem, entitlement, enabled));
        }
        return row(
                "tenantId", tenantId,
                "planCode", planCode,
                "enabledFeatureCodes", enabledFeatureCodes,
                "features", features,
                "catalog", crmFeatureCatalog()
        );
    }

    /**
     * 后端关键入口调用该方法判断当前租户是否开通指定功能权益，拒绝时返回稳定业务错误。
     */
    public void ensureTenantFeatureEnabled(Long tenantId, String featureCode) {
        String normalizedFeatureCode = CommercialFeatureEntitlements.normalizeFeatureCode(featureCode);
        if (!isTenantFeatureEnabled(tenantId, normalizedFeatureCode)) {
            throw new CommercialEntitlementDeniedException(
                    CommercialFeatureEntitlements.definition(normalizedFeatureCode));
        }
    }

    /**
     * 判断当前租户订阅套餐是否启用指定功能权益，未知功能按未开通处理。
     */
    @SuppressWarnings("unchecked")
    public boolean isTenantFeatureEnabled(Long tenantId, String featureCode) {
        String normalizedFeatureCode = CommercialFeatureEntitlements.normalizeFeatureCode(featureCode);
        Object features = tenantFeatureEntitlements(tenantId).get("features");
        if (!(features instanceof Map)) {
            return false;
        }
        Object feature = ((Map<String, Object>) features).get(normalizedFeatureCode);
        if (!(feature instanceof Map)) {
            return false;
        }
        return Boolean.TRUE.equals(((Map<?, ?>) feature).get("enabled"));
    }

    /**
     * 将权益模型转换为平台和租户都可读取的展示字段，不返回内部审计信息。
     */
    public Map<String, Object> entitlementRow(PlanEntitlementDefinition entitlement) {
        return row(
                "id", entitlement.getId(),
                "planCode", entitlement.getPlanCode(),
                "entitlementCode", entitlement.getEntitlementCode(),
                "entitlementName", entitlement.getEntitlementName(),
                "entitlementType", entitlement.getEntitlementType(),
                "enabled", entitlement.isEnabled(),
                "limitValue", entitlement.getLimitValue(),
                "unit", entitlement.getUnit(),
                "allowOverage", entitlement.isAllowOverage(),
                "displayOrder", entitlement.getDisplayOrder()
        );
    }

    /**
     * 查询当前租户 active 订阅，功能权益必须以服务端当前订阅为事实来源。
     */
    private Subscription activeSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        if (subscription == null || !"active".equals(subscription.getStatus())) {
            throw new IllegalStateException("当前租户未开通有效订阅");
        }
        return subscription;
    }

    /**
     * 按权益编码索引套餐功能权益，忽略 Mapper 异常返回中的跨套餐或非功能记录。
     */
    private Map<String, PlanEntitlementDefinition> featureDefinitionMap(String planCode,
                                                                        List<PlanEntitlementDefinition> entitlements) {
        if (entitlements == null || entitlements.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, PlanEntitlementDefinition> definitions = new HashMap<>();
        for (PlanEntitlementDefinition entitlement : entitlements) {
            if (entitlement != null
                    && planCode.equals(entitlement.getPlanCode())
                    && "feature".equals(entitlement.getEntitlementType())) {
                definitions.put(entitlement.getEntitlementCode(), entitlement);
            }
        }
        return definitions;
    }

    /**
     * 构造单个功能权益展示行，缺失的套餐定义按未启用返回但保留升级建议。
     */
    private Map<String, Object> featureRow(CommercialFeatureEntitlements.FeatureDefinition catalogItem,
                                           PlanEntitlementDefinition entitlement, boolean enabled) {
        return row(
                "featureCode", catalogItem.getFeatureCode(),
                "moduleName", catalogItem.getModuleName(),
                "enabled", enabled,
                "entitlementName", entitlement == null ? catalogItem.getModuleName() : entitlement.getEntitlementName(),
                "upgradeSuggestion", catalogItem.getUpgradeSuggestion()
        );
    }

    /**
     * 校验平台套餐维护权限，租户侧提交权益变更必须在查表前被拒绝。
     */
    private void requirePlatformPlanPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("套餐权益只能由平台维护，租户只读");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), PLAN_MANAGE_PERMISSION);
    }

    /**
     * 查询并校验套餐存在，权益不能绑定到不存在的套餐编码。
     */
    private Plan requirePlan(String planCode) {
        String normalizedPlanCode = requiredCode(planCode, "套餐编码不能为空", 32);
        Plan plan = requirePlanMapper().selectById(normalizedPlanCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        return plan;
    }

    /**
     * 获取套餐 Mapper，权益绑定必须先确认套餐定义存在。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
    }

    /**
     * 获取权益 Mapper，正式商用权益必须真实写入 billing_plan_entitlement。
     */
    private PlanEntitlementMapper requireEntitlementMapper() {
        PlanEntitlementMapper mapper = entitlementMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("套餐权益组件不可用");
        }
        return mapper;
    }

    /**
     * 获取订阅 Mapper，租户功能权益必须绑定当前 active 订阅而不是前端传入套餐。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return mapper;
    }

    /**
     * 校验请求体存在，避免空请求在字段读取时触发空指针。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 读取编码字段，套餐和权益编码都是后续订阅、限额和前端展示的稳定契约。
     */
    private String requiredCode(Object value, String message, int maxLength) {
        String code = requiredText(value, message, maxLength);
        if (!code.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*")) {
            throw new IllegalArgumentException("编码格式不合法");
        }
        return code;
    }

    /**
     * 读取必填文本并限制长度，避免权益名称等展示字段超出数据库定义。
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
     * 读取枚举字段，权益类型只能是功能、数量或用量三类。
     */
    private String enumValue(Object value, String defaultValue, String message, String... allowedValues) {
        String text = optionalString(value);
        String normalized = text == null ? defaultValue : text;
        if (normalized == null || !Arrays.asList(allowedValues).contains(normalized)) {
            throw new IllegalArgumentException(message);
        }
        return normalized;
    }

    /**
     * 根据权益类型归一化限制值，功能权益允许为空，数量和用量权益必须明确额度。
     */
    private Integer normalizedLimitValue(String entitlementType, Object value) {
        if ("feature".equals(entitlementType)) {
            return null;
        }
        return nonNegativeInt(value, "权益限制值不能为空", "权益限制值不能小于 0");
    }

    /**
     * 读取非负整数，权益额度和排序字段不能写入负数。
     */
    private int nonNegativeInt(Object value, String missingMessage, String negativeMessage) {
        if (value == null || optionalString(value) == null) {
            throw new IllegalArgumentException(missingMessage);
        }
        int parsed;
        try {
            parsed = Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(missingMessage);
        }
        if (parsed < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return parsed;
    }

    /**
     * 读取布尔字段，避免前端传入任意字符串污染启用和超限开关。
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
     * 将对象规范化为去空白字符串，空值或空白内容返回 null。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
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
