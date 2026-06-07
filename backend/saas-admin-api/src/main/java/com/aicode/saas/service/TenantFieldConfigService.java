package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantFieldConfigMapper;
import com.aicode.saas.module.crm.model.TenantFieldConfig;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户字段显示配置服务，负责列表字段显隐和排序的白名单校验与保存。
 */
@Service
public class TenantFieldConfigService {
    private final ObjectProvider<TenantFieldConfigMapper> fieldConfigMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final Map<String, List<FieldDefinition>> whitelist = new LinkedHashMap<>();

    /**
     * 注入字段配置依赖，并注册受控 CRM 对象字段白名单。
     */
    @Autowired
    public TenantFieldConfigService(ObjectProvider<TenantFieldConfigMapper> fieldConfigMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.fieldConfigMapperProvider = fieldConfigMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        registerDefaults();
    }

    /**
     * 查询列表字段显示配置，租户和用户配置优先于平台默认白名单。
     */
    public List<Map<String, Object>> listFields(Long tenantId, Long userId, String objectType) {
        String type = normalizeObjectType(objectType);
        List<TenantFieldConfig> rows = loadFields(tenantId, userId, type);
        Map<String, TenantFieldConfig> merged = new LinkedHashMap<>();
        for (FieldDefinition definition : whitelist.get(type)) {
            merged.put(definition.fieldCode, new TenantFieldConfig(null, null, null, type, definition.fieldCode,
                    definition.displayName, !definition.defaultHidden, definition.sortOrder,
                    definition.defaultHidden, definition.sensitive, "tenant"));
        }
        for (TenantFieldConfig field : rows) {
            if (field == null || !type.equals(field.getObjectType()) || !whitelistContains(type, field.getFieldCode())) {
                continue;
            }
            if (field.getTenantId() == null) {
                merged.put(field.getFieldCode(), field);
            } else if (tenantId.equals(field.getTenantId())
                    && (field.getUserId() == null || field.getUserId().equals(userId))) {
                merged.put(field.getFieldCode(), field);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (TenantFieldConfig field : merged.values()) {
            result.add(fieldRow(field));
        }
        result.sort(Comparator.comparing(row -> ((Integer) row.get("sortOrder"))));
        return result;
    }

    /**
     * 保存列表字段配置，字段编码必须来自后端白名单，不允许动态数据库字段。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> saveListFields(Long tenantId, Long actorUserId, Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("字段配置不能为空");
        }
        String objectType = normalizeObjectType(body.get("objectType"));
        String scope = normalizeScope(body.get("scope"));
        Object fieldsValue = body.get("fields");
        if (!(fieldsValue instanceof List)) {
            throw new IllegalArgumentException("字段配置不能为空");
        }
        List<Map<String, Object>> fields = (List<Map<String, Object>>) fieldsValue;
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("字段配置不能为空");
        }
        for (Map<String, Object> field : fields) {
            ensureWhitelistedField(objectType, requiredString(field.get("fieldCode"), "字段编码不能为空"));
        }
        TenantFieldConfigMapper mapper = requireFieldConfigMapper();
        Long userId = "user".equals(scope) ? actorUserId : null;
        mapper.delete(new QueryWrapper<TenantFieldConfig>()
                .eq("tenant_id", tenantId)
                .eq(userId != null, "user_id", userId)
                .isNull(userId == null, "user_id")
                .eq("object_type", objectType)
                .eq("scope", scope));
        for (Map<String, Object> field : fields) {
            FieldDefinition definition = fieldDefinition(objectType, requiredString(field.get("fieldCode"), "字段编码不能为空"));
            mapper.insert(new TenantFieldConfig(null, tenantId, userId, objectType, definition.fieldCode,
                    optionalString(field.get("displayName"), definition.displayName),
                    booleanValue(field.get("visible"), true),
                    intValue(field.get("sortOrder"), definition.sortOrder),
                    definition.defaultHidden,
                    definition.sensitive,
                    scope));
        }
        writeAudit(tenantId, actorUserId, "field_config.saved",
                "保存 " + objectType + " 列表字段配置，scope=" + scope);
        return row("tenantId", tenantId, "userId", userId, "objectType", objectType,
                "scope", scope, "fieldCount", fields.size());
    }

    private List<TenantFieldConfig> loadFields(Long tenantId, Long userId, String objectType) {
        TenantFieldConfigMapper mapper = fieldConfigMapperProvider == null ? null : fieldConfigMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<TenantFieldConfig> rows = mapper.selectList(new QueryWrapper<TenantFieldConfig>()
                .eq("object_type", objectType)
                .and(wrapper -> wrapper.isNull("tenant_id").or().eq("tenant_id", tenantId)));
        return rows == null ? new ArrayList<>() : rows;
    }

    private void registerDefaults() {
        whitelist.put("customer", Arrays.asList(
                new FieldDefinition("name", "客户名称", 10, false, false),
                new FieldDefinition("customerLevel", "客户等级", 20, false, false),
                new FieldDefinition("source", "客户来源", 30, false, false),
                new FieldDefinition("industry", "行业", 40, false, false),
                new FieldDefinition("phone", "联系电话", 50, true, true),
                new FieldDefinition("ownerUserId", "负责人", 60, false, false)
        ));
        whitelist.put("lead", Arrays.asList(
                new FieldDefinition("name", "线索名称", 10, false, false),
                new FieldDefinition("source", "来源", 20, false, false),
                new FieldDefinition("phone", "联系电话", 30, true, true),
                new FieldDefinition("status", "状态", 40, false, false),
                new FieldDefinition("ownerUserId", "负责人", 50, false, false)
        ));
        whitelist.put("opportunity", Arrays.asList(
                new FieldDefinition("name", "商机名称", 10, false, false),
                new FieldDefinition("stage", "阶段", 20, false, false),
                new FieldDefinition("amountCent", "金额", 30, true, true),
                new FieldDefinition("expectedCloseDate", "预计成交日期", 40, false, false),
                new FieldDefinition("ownerUserId", "负责人", 50, false, false)
        ));
        whitelist.put("contract", Arrays.asList(
                new FieldDefinition("contractNo", "合同编号", 10, false, false),
                new FieldDefinition("customerName", "客户名称", 20, false, false),
                new FieldDefinition("amountCent", "合同金额", 30, true, true),
                new FieldDefinition("status", "状态", 40, false, false)
        ));
        whitelist.put("ticket", Arrays.asList(
                new FieldDefinition("ticketNo", "工单编号", 10, false, false),
                new FieldDefinition("ticketType", "工单类型", 20, false, false),
                new FieldDefinition("ticketStatus", "状态", 30, false, false),
                new FieldDefinition("priority", "优先级", 40, false, false)
        ));
    }

    private Map<String, Object> fieldRow(TenantFieldConfig field) {
        return row("id", field.getId(), "tenantId", field.getTenantId(), "userId", field.getUserId(),
                "objectType", field.getObjectType(), "fieldCode", field.getFieldCode(),
                "displayName", field.getDisplayName(), "visible", field.getVisible(),
                "sortOrder", field.getSortOrder(), "defaultHidden", field.getDefaultHidden(),
                "sensitive", field.getSensitive(), "scope", field.getScope(),
                "updatedAt", field.getUpdatedAt());
    }

    private String normalizeObjectType(Object value) {
        String type = requiredString(value, "对象类型不能为空");
        if (whitelist.containsKey(type)) {
            return type;
        }
        throw new IllegalArgumentException("对象类型不支持");
    }

    private String normalizeScope(Object value) {
        String scope = value == null || String.valueOf(value).trim().isEmpty() ? "tenant" : String.valueOf(value).trim();
        if ("tenant".equals(scope) || "user".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("字段配置范围不支持");
    }

    private void ensureWhitelistedField(String objectType, String fieldCode) {
        if (!whitelistContains(objectType, fieldCode)) {
            throw new IllegalArgumentException("字段不在当前对象白名单内");
        }
    }

    private boolean whitelistContains(String objectType, String fieldCode) {
        for (FieldDefinition definition : whitelist.get(objectType)) {
            if (definition.fieldCode.equals(fieldCode)) {
                return true;
            }
        }
        return false;
    }

    private FieldDefinition fieldDefinition(String objectType, String fieldCode) {
        for (FieldDefinition definition : whitelist.get(objectType)) {
            if (definition.fieldCode.equals(fieldCode)) {
                return definition;
            }
        }
        throw new IllegalArgumentException("字段不在当前对象白名单内");
    }

    private TenantFieldConfigMapper requireFieldConfigMapper() {
        TenantFieldConfigMapper mapper = fieldConfigMapperProvider == null ? null : fieldConfigMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("字段配置组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value, String defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return String.valueOf(value).trim();
    }

    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value).trim());
    }

    private boolean booleanValue(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        return value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 字段白名单定义，服务端以不可变定义约束前端可保存的字段编码。
     */
    private static class FieldDefinition {
        private final String fieldCode;
        private final String displayName;
        private final int sortOrder;
        private final boolean defaultHidden;
        private final boolean sensitive;

        /**
         * 创建字段白名单项，敏感字段仍需由动作权限控制最终读写。
         */
        private FieldDefinition(String fieldCode, String displayName, int sortOrder,
                                boolean defaultHidden, boolean sensitive) {
            this.fieldCode = fieldCode;
            this.displayName = displayName;
            this.sortOrder = sortOrder;
            this.defaultHidden = defaultHidden;
            this.sensitive = sensitive;
        }
    }
}
