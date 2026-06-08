package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户自动化服务，负责自定义自动化规则创建、套餐容量校验和自动化执行日志查询。
 */
@Service
public class TenantAutomationService {
    private static final Set<String> SUPPORTED_TRIGGER_TYPES = new HashSet<>(Arrays.asList(
            "lead_overdue", "customer_inactive", "opportunity_stage_changed", "lead_created",
            "customer_lifecycle_changed", "customer_stale", "contract_expiring",
            "opportunity_close_due", "task_overdue", "customer_score_changed", "renewal_risk_high"
    ));
    private static final Set<String> SUPPORTED_ACTION_TYPES = new HashSet<>(Arrays.asList(
            "create_follow_task", "notify_owner", "assign_lead", "create_notification",
            "tag_object", "change_customer_lifecycle", "assign_owner", "create_renewal_opportunity"
    ));
    private final ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider;
    private final ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider;
    private AutomationRuleMapper automationRuleMapper;
    private AutomationExecutionLogMapper automationExecutionLogMapper;

    /**
     * 注入自动化所需 Mapper 和套餐权益服务，所有规则与日志能力都绑定当前租户边界。
     */
    @Autowired
    public TenantAutomationService(ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider,
                                   ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.automationRuleMapperProvider = automationRuleMapperProvider;
        this.automationExecutionLogMapperProvider = automationExecutionLogMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 提供旧控制台门面手动构造入口，兼容门面中按字段注入的自动化 Mapper。
     */
    public TenantAutomationService(AutomationRuleMapper automationRuleMapper,
                                   AutomationExecutionLogMapper automationExecutionLogMapper,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this((ObjectProvider<AutomationRuleMapper>) null,
                (ObjectProvider<AutomationExecutionLogMapper>) null,
                auditLogMapperProvider, planEntitlementServiceProvider);
        this.automationRuleMapper = automationRuleMapper;
        this.automationExecutionLogMapper = automationExecutionLogMapper;
    }

    /**
     * 注入正式商用限额守卫，自动化规则创建需要按套餐规则数量执行结构化拦截。
     */
    @Autowired(required = false)
    public void setCommercialLimitGuardServiceProvider(ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider) {
        this.commercialLimitGuardServiceProvider = commercialLimitGuardServiceProvider;
    }

    /**
     * 创建租户自定义自动化规则，写入前按套餐限制可配置规则数量。
     */
    public Map<String, Object> createTenantAutomationRule(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "自动化规则名称不能为空");
        String triggerType = normalizeAutomationTriggerType(body.get("triggerType"));
        String triggerConfig = optionalString(body.get("triggerConfig"));
        String conditionConfig = optionalString(body.get("conditionConfig"));
        String actionType = normalizeAutomationActionType(body.get("actionType"));
        String actionConfig = optionalString(body.get("actionConfig"));
        Boolean enabled = booleanValue(body.get("enabled"), true);
        Integer priority = priorityValue(body.get("priority"));
        String repeatProtectKey = optionalString(body.get("repeatProtectKey"));
        AutomationRuleMapper mapper = requireAutomationRuleMapper();
        ensureAutomationRuleCapacity(tenantId, mapper);
        AutomationRule rule = new AutomationRule(null, tenantId, name, triggerType, triggerConfig,
                conditionConfig, actionType, actionConfig, enabled, priority, repeatProtectKey, actorUserId);
        mapper.insert(rule);
        writeTenantAuditLog(tenantId, actorUserId, "automation_rule.created",
                "创建自动化规则 " + name + "，触发=" + triggerType + "，动作=" + actionType);
        return automationRuleRow(rule);
    }

    /**
     * 查询当前租户自动化规则列表，触发器筛选只能在当前租户规则内收敛。
     */
    public List<Map<String, Object>> tenantAutomationRules(Long tenantId, String triggerType) {
        AutomationRuleMapper mapper = requireAutomationRuleMapper();
        QueryWrapper<AutomationRule> query = tenantScope(tenantId).automationRuleQuery()
                .eq("status", "active")
                .orderByAsc("priority");
        String normalizedTriggerType = optionalString(triggerType);
        if (normalizedTriggerType != null) {
            query.eq("trigger_type", normalizedTriggerType);
        }
        List<AutomationRule> rules = mapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (rules != null) {
            for (AutomationRule rule : rules) {
                if (rule != null && tenantId.equals(rule.getTenantId())) {
                    rows.add(automationRuleRow(rule));
                }
            }
        }
        return rows;
    }

    /**
     * 启用或停用当前租户自动化规则，规则归属由租户和规则编号共同限定。
     */
    public Map<String, Object> updateTenantAutomationRuleStatus(Long tenantId, Long actorUserId,
                                                                Long ruleId, Map<String, Object> body) {
        AutomationRuleMapper mapper = requireAutomationRuleMapper();
        AutomationRule rule = mapper.selectOne(tenantScope(tenantId).automationRuleQuery().eq("id", ruleId));
        if (rule == null) {
            throw new IllegalArgumentException("自动化规则不存在或不属于当前企业");
        }
        Boolean enabled = booleanValue(body == null ? null : body.get("enabled"), true);
        rule.changeEnabled(enabled);
        mapper.updateById(rule);
        writeTenantAuditLog(tenantId, actorUserId, "automation_rule.status_changed",
                "自动化规则 " + rule.getName() + " 启用状态=" + enabled);
        return automationRuleRow(rule);
    }

    /**
     * 查询当前租户自动化执行记录，供销售工作台展示任务生成结果和跳过数量。
     */
    public List<Map<String, Object>> tenantAutomationExecutionLogs(Long tenantId, String ruleCode) {
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            return new ArrayList<>();
        }
        QueryWrapper<AutomationExecutionLog> query = tenantScope(tenantId).automationExecutionLogQuery()
                .orderByDesc("executed_at");
        String normalizedRuleCode = optionalString(ruleCode);
        if (normalizedRuleCode != null) {
            query.eq("rule_code", normalizedRuleCode);
        }
        List<AutomationExecutionLog> logs = mapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (AutomationExecutionLog log : logs) {
            if (log != null && tenantId.equals(log.getTenantId())
                    && (normalizedRuleCode == null || normalizedRuleCode.equals(log.getRuleCode()))) {
                rows.add(automationExecutionLogRow(log));
            }
        }
        return rows;
    }

    /**
     * 试运行已保存的自动化规则，只返回影响预估和跳过原因，不创建任务、通知或修改业务对象。
     */
    public Map<String, Object> previewTenantAutomationRule(Long tenantId, Long actorUserId, Long ruleId,
                                                           Map<String, Object> body) {
        AutomationRule rule = requireAutomationRuleMapper().selectOne(tenantScope(tenantId).automationRuleQuery()
                .eq("id", ruleId));
        if (rule == null) {
            throw new IllegalArgumentException("自动化规则不存在或不属于当前企业");
        }
        return previewRule(tenantId, actorUserId, rule, body);
    }

    /**
     * 试运行未保存的自动化规则草稿，保存前即可预估命中对象、动作数量和跳过原因。
     */
    public Map<String, Object> previewTenantAutomationDraftRule(Long tenantId, Long actorUserId,
                                                                Map<String, Object> body) {
        AutomationRule rule = new AutomationRule(null, tenantId,
                stringValue(body.get("name"), "自动化规则名称不能为空"),
                normalizeAutomationTriggerType(body.get("triggerType")),
                optionalString(body.get("triggerConfig")),
                optionalString(body.get("conditionConfig")),
                normalizeAutomationActionType(body.get("actionType")),
                optionalString(body.get("actionConfig")),
                true, priorityValue(body.get("priority")),
                optionalString(body.get("repeatProtectKey")), actorUserId);
        return previewRule(tenantId, actorUserId, rule, body);
    }

    /**
     * 组装自动化试运行结果，命中数量由调用方或后续真实扫描传入，当前不写任何业务数据。
     */
    private Map<String, Object> previewRule(Long tenantId, Long actorUserId, AutomationRule rule,
                                            Map<String, Object> body) {
        int matchedObjectCount = intValue(body == null ? null : body.get("matchedObjectCount"), 0);
        int skippedObjectCount = intValue(body == null ? null : body.get("skippedObjectCount"), 0);
        Object skipReasons = body == null ? null : body.get("skipReasons");
        writeTenantAuditLog(tenantId, actorUserId, "automation_rule.previewed",
                "试运行自动化规则 " + rule.getName() + "，触发=" + rule.getTriggerType()
                        + "，动作=" + rule.getActionType() + "，预计命中=" + matchedObjectCount);
        return row(
                "ruleId", rule.getId(),
                "ruleName", rule.getName(),
                "mode", "dry_run",
                "matchedObjectCount", matchedObjectCount,
                "estimatedActionCount", matchedObjectCount,
                "skippedObjectCount", skippedObjectCount,
                "skipReasons", skipReasons == null ? java.util.Collections.emptyList() : skipReasons
        );
    }

    /**
     * 校验自定义自动化规则数量，系统内置跟进任务不通过该入口，因此不占用规则额度。
     */
    private void ensureAutomationRuleCapacity(Long tenantId, AutomationRuleMapper mapper) {
        CommercialLimitGuardService limitGuardService = commercialLimitGuardServiceProvider == null
                ? null : commercialLimitGuardServiceProvider.getIfAvailable();
        if (limitGuardService != null) {
            limitGuardService.assertQuotaAvailable(tenantId, "automation.rule.create", 1L);
        }
        PlanEntitlementService entitlementService = planEntitlementServiceProvider == null
                ? null : planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService == null) {
            return;
        }
        // 自动化属于正式商用功能权益，数量额度校验前先确认当前套餐已开通模块。
        entitlementService.ensureFeatureEnabled(tenantId, CommercialFeatureEntitlements.AUTOMATION_ENABLED);
        PlanEntitlementService.PlanEntitlement entitlement = entitlementService.currentEntitlement(tenantId);
        Long currentCount = mapper.selectCount(tenantScope(tenantId).automationRuleQuery()
                .eq("status", "active"));
        if ((currentCount == null ? 0L : currentCount) >= entitlement.getAutomationRuleLimit()) {
            throw new IllegalStateException("自动化规则数量已达套餐上限");
        }
    }

    /**
     * 获取自动化规则 Mapper，自定义规则必须真实落库并接受套餐数量限制。
     */
    private AutomationRuleMapper requireAutomationRuleMapper() {
        AutomationRuleMapper mapper = automationRuleMapper();
        if (mapper == null) {
            throw new IllegalStateException("自动化规则组件不可用");
        }
        return mapper;
    }

    /**
     * 获取可选自动化规则 Mapper，兼容旧门面测试中的字段注入模式。
     */
    private AutomationRuleMapper automationRuleMapper() {
        if (automationRuleMapper != null) {
            return automationRuleMapper;
        }
        return automationRuleMapperProvider == null ? null : automationRuleMapperProvider.getIfAvailable();
    }

    /**
     * 获取可选自动化执行日志 Mapper，组件缺失时执行日志列表返回空数组。
     */
    private AutomationExecutionLogMapper automationExecutionLogMapper() {
        if (automationExecutionLogMapper != null) {
            return automationExecutionLogMapper;
        }
        return automationExecutionLogMapperProvider == null ? null
                : automationExecutionLogMapperProvider.getIfAvailable();
    }

    /**
     * 将自定义自动化规则转换为接口字段，只返回规则配置和状态，不暴露内部执行细节。
     */
    private Map<String, Object> automationRuleRow(AutomationRule rule) {
        return row(
                "id", rule.getId(),
                "tenantId", rule.getTenantId(),
                "name", rule.getName(),
                "triggerType", rule.getTriggerType(),
                "triggerConfig", rule.getTriggerConfig(),
                "conditionConfig", rule.getConditionConfig(),
                "actionType", rule.getActionType(),
                "actionConfig", rule.getActionConfig(),
                "enabled", rule.getEnabled(),
                "priority", rule.getPriority(),
                "repeatProtectKey", rule.getRepeatProtectKey(),
                "status", rule.getStatus(),
                "createdBy", rule.getCreatedBy(),
                "createdAt", rule.getCreatedAt()
        );
    }

    /**
     * 将自动化执行日志转换为工作台展示字段，只返回规则、数量和脱敏说明。
     */
    private Map<String, Object> automationExecutionLogRow(AutomationExecutionLog log) {
        return row(
                "id", log.getId(),
                "tenantId", log.getTenantId(),
                "ruleCode", log.getRuleCode(),
                "ruleName", log.getRuleName(),
                "triggerType", log.getTriggerType(),
                "actionType", log.getActionType(),
                "objectType", log.getObjectType(),
                "objectId", log.getObjectId(),
                "targetUserId", log.getTargetUserId(),
                "status", log.getStatus(),
                "createdCount", log.getCreatedCount(),
                "skippedCount", log.getSkippedCount(),
                "detail", log.getDetail(),
                "executedAt", log.getExecutedAt()
        );
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 规范化自定义自动化触发类型，当前只开放可明确映射到销售流程的规则。
     */
    private String normalizeAutomationTriggerType(Object value) {
        String triggerType = stringValue(value, "自动化触发类型不能为空");
        if (SUPPORTED_TRIGGER_TYPES.contains(triggerType)) {
            return triggerType;
        }
        throw new IllegalArgumentException("自动化触发类型无效");
    }

    /**
     * 规范化自定义自动化动作类型，避免前端传入未实现动作导致后台执行不可控。
     */
    private String normalizeAutomationActionType(Object value) {
        String actionType = stringValue(value, "自动化动作类型不能为空");
        if (SUPPORTED_ACTION_TYPES.contains(actionType)) {
            return actionType;
        }
        throw new IllegalArgumentException("自动化动作类型无效");
    }

    /**
     * 读取必填文本参数，统一处理空白值并返回稳定业务错误。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本，空白字符串按未配置处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取启停配置，未传时默认启用，兼容旧控制台只提交基本字段的创建请求。
     */
    private Boolean booleanValue(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String text = String.valueOf(value).trim();
        if ("true".equalsIgnoreCase(text) || "1".equals(text)) {
            return true;
        }
        if ("false".equalsIgnoreCase(text) || "0".equals(text)) {
            return false;
        }
        throw new IllegalArgumentException("自动化规则启停配置无效");
    }

    /**
     * 读取执行优先级，优先级越小越先执行，未传时使用稳定默认值。
     */
    private Integer priorityValue(Object value) {
        if (value == null) {
            return 100;
        }
        try {
            int priority = Integer.parseInt(String.valueOf(value).trim());
            if (priority < 0) {
                throw new IllegalArgumentException("自动化规则优先级不能为负数");
            }
            return priority;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("自动化规则优先级无效");
        }
    }

    /**
     * 读取试运行预估数量，前端未传时按 0 处理，后续可替换为真实扫描结果。
     */
    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(String.valueOf(value).trim());
            return Math.max(parsed, 0);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("自动化试运行数量无效");
        }
    }

    /**
     * 组装接口返回行，保持旧门面的 Map 响应结构不变。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
