package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FieldRuleMapper;
import com.aicode.saas.module.crm.model.FieldRule;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户字段规则服务，负责后端执行字段必填校验并向前端提供显隐规则。
 */
@Service
public class TenantFieldRuleService {
    private final ObjectProvider<FieldRuleMapper> fieldRuleMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final Map<String, List<String>> fieldWhitelist = new LinkedHashMap<>();
    private final Map<String, List<String>> criticalFields = new LinkedHashMap<>();

    /**
     * 注入字段规则依赖，规则保存和读取都限定在当前租户。
     */
    @Autowired
    public TenantFieldRuleService(ObjectProvider<FieldRuleMapper> fieldRuleMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.fieldRuleMapperProvider = fieldRuleMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        registerFieldRules();
    }

    /**
     * 保存字段规则，规则类型限定为必填或显隐，避免配置任意行为。
     */
    public Map<String, Object> saveRule(Long tenantId, Long actorUserId, Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("字段规则不能为空");
        }
        String objectType = normalizeObjectType(body.get("objectType"));
        String ruleType = normalizeRuleType(body.get("ruleType"));
        String fieldCode = stringValue(body.get("fieldCode"), "字段编码不能为空");
        ensureWhitelistedField(objectType, fieldCode);
        ensureCriticalFieldProtection(objectType, ruleType, fieldCode, optionalString(body.get("ruleConfig")));
        FieldRule rule = new FieldRule(null, tenantId, objectType,
                ruleType, fieldCode,
                optionalString(body.get("conditionStatus")), optionalString(body.get("conditionStage")),
                optionalString(body.get("conditionRole")), optionalString(body.get("ruleConfig")), "active");
        requireFieldRuleMapper().insert(rule);
        writeAudit(tenantId, actorUserId, "field_rule.saved", "保存字段规则 " + rule.getObjectType() + "." + rule.getFieldCode());
        return ruleRow(rule);
    }

    /**
     * 查询当前租户指定对象的字段规则，前端据此渲染显隐和必填提示。
     */
    public List<Map<String, Object>> rules(Long tenantId, String objectType) {
        String normalizedObjectType = normalizeObjectType(objectType);
        List<FieldRule> rules = loadRules(tenantId, normalizedObjectType);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FieldRule rule : rules) {
            rows.add(ruleRow(rule));
        }
        return rows;
    }

    /**
     * 执行后端必填字段校验，状态、阶段和角色条件全部匹配时规则生效。
     */
    public void validateRequiredFields(Long tenantId, String objectType, String status, String stage,
                                       String roleCode, Map<String, Object> body) {
        String normalizedObjectType = normalizeObjectType(objectType);
        for (FieldRule rule : loadRules(tenantId, normalizedObjectType)) {
            if (!"required".equals(rule.getRuleType()) || !matchesRule(rule, status, stage, roleCode)) {
                continue;
            }
            Object value = body.get(rule.getFieldCode());
            if (value == null || String.valueOf(value).trim().isEmpty()) {
                throw new IllegalArgumentException(ruleMessage(rule));
            }
        }
    }

    private List<FieldRule> loadRules(Long tenantId, String objectType) {
        List<FieldRule> rows = requireFieldRuleMapper().selectList(new QueryWrapper<FieldRule>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("status", "active"));
        List<FieldRule> rules = new ArrayList<>();
        if (rows == null) {
            return rules;
        }
        for (FieldRule rule : rows) {
            if (rule != null && tenantId.equals(rule.getTenantId()) && objectType.equals(rule.getObjectType())
                    && "active".equals(rule.getStatus())) {
                rules.add(rule);
            }
        }
        return rules;
    }

    private boolean matchesRule(FieldRule rule, String status, String stage, String roleCode) {
        return matches(rule.getConditionStatus(), status)
                && matches(rule.getConditionStage(), stage)
                && matches(rule.getConditionRole(), roleCode);
    }

    private boolean matches(String expected, String actual) {
        return expected == null || expected.trim().isEmpty() || expected.equals(actual);
    }

    /**
     * 注册受控对象字段白名单和关键字段集合，字段规则只能作用于已知业务字段。
     */
    private void registerFieldRules() {
        fieldWhitelist.put("customer", Arrays.asList("name", "contactName", "customerLevel", "source",
                "industry", "region", "companySize", "customerType", "lifecycleStage", "ownerUserId", "phone"));
        fieldWhitelist.put("lead", Arrays.asList("name", "source", "phone", "email", "status",
                "channel", "campaign", "ownerUserId"));
        fieldWhitelist.put("opportunity", Arrays.asList("name", "stage", "status", "amountCent",
                "expectedCloseDate", "ownerUserId", "lostReview"));
        fieldWhitelist.put("contract", Arrays.asList("contractNo", "contractName", "customerId",
                "amountCent", "signedDate", "effectiveDate", "expireDate", "status"));
        criticalFields.put("customer", Arrays.asList("name"));
        criticalFields.put("lead", Arrays.asList("name", "source"));
        criticalFields.put("opportunity", Arrays.asList("name", "stage"));
        criticalFields.put("contract", Arrays.asList("contractNo", "customerId"));
    }

    private void ensureWhitelistedField(String objectType, String fieldCode) {
        List<String> fields = fieldWhitelist.get(objectType);
        if (fields == null || !fields.contains(fieldCode)) {
            throw new IllegalArgumentException("字段不在当前对象白名单内");
        }
    }

    private void ensureCriticalFieldProtection(String objectType, String ruleType, String fieldCode, String ruleConfig) {
        List<String> fields = criticalFields.get(objectType);
        if (fields == null || !fields.contains(fieldCode)) {
            return;
        }
        String config = ruleConfig == null ? "" : ruleConfig.replace(" ", "").toLowerCase();
        if ("visibility".equals(ruleType) && config.contains("\"visible\":false")) {
            throw new IllegalArgumentException("系统关键字段不能隐藏或降级必填");
        }
        if ("required".equals(ruleType) && config.contains("\"required\":false")) {
            throw new IllegalArgumentException("系统关键字段不能隐藏或降级必填");
        }
    }

    private String ruleMessage(FieldRule rule) {
        String config = optionalString(rule.getRuleConfig());
        if (config != null && config.contains("\"message\"")) {
            int index = config.indexOf("\"message\"");
            int colon = config.indexOf(':', index);
            int firstQuote = config.indexOf('"', colon + 1);
            int secondQuote = config.indexOf('"', firstQuote + 1);
            if (colon > 0 && firstQuote > 0 && secondQuote > firstQuote) {
                return config.substring(firstQuote + 1, secondQuote);
            }
        }
        return rule.getFieldCode() + "不能为空";
    }

    private Map<String, Object> ruleRow(FieldRule rule) {
        return row("id", rule.getId(), "tenantId", rule.getTenantId(), "objectType", rule.getObjectType(),
                "ruleType", rule.getRuleType(), "fieldCode", rule.getFieldCode(),
                "conditionStatus", rule.getConditionStatus(), "conditionStage", rule.getConditionStage(),
                "conditionRole", rule.getConditionRole(), "ruleConfig", rule.getRuleConfig(),
                "status", rule.getStatus());
    }

    private String normalizeObjectType(Object value) {
        String objectType = stringValue(value, "对象类型不能为空");
        if ("customer".equals(objectType) || "lead".equals(objectType) || "opportunity".equals(objectType)
                || "contract".equals(objectType) || "ticket".equals(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("对象类型不支持");
    }

    private String normalizeRuleType(Object value) {
        String ruleType = stringValue(value, "规则类型不能为空");
        if ("required".equals(ruleType) || "visibility".equals(ruleType) || "readonly".equals(ruleType)) {
            return ruleType;
        }
        throw new IllegalArgumentException("规则类型不支持");
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private FieldRuleMapper requireFieldRuleMapper() {
        FieldRuleMapper mapper = fieldRuleMapperProvider == null ? null : fieldRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("字段规则组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
