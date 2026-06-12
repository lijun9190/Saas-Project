package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.aicode.saas.common.ConcurrentModificationException;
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
 * 租户业务配置中心服务，负责基础配置的读取、租户覆盖保存和恢复平台默认值。
 */
@Service
public class TenantBusinessConfigService {
    private final ObjectProvider<TenantBusinessConfigMapper> configMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider;
    private final ObjectProvider<TenantConfigAuditService> configAuditServiceProvider;
    private final ObjectProvider<TenantConfigHistoryService> configHistoryServiceProvider;

    /**
     * 注入配置中心依赖，权限和审计均作为服务端安全边界执行。
     */
    public TenantBusinessConfigService(ObjectProvider<TenantBusinessConfigMapper> configMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider,
                                       ObjectProvider<TenantConfigAuditService> configAuditServiceProvider) {
        this(configMapperProvider, auditLogMapperProvider, actionPermissionServiceProvider, configAuditServiceProvider,
                null);
    }

    /**
     * 注入配置中心依赖和可选历史服务，保存配置后写入结构化变更历史。
     */
    @Autowired
    public TenantBusinessConfigService(ObjectProvider<TenantBusinessConfigMapper> configMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider,
                                       ObjectProvider<TenantConfigAuditService> configAuditServiceProvider,
                                       ObjectProvider<TenantConfigHistoryService> configHistoryServiceProvider) {
        this.configMapperProvider = configMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.actionPermissionServiceProvider = actionPermissionServiceProvider;
        this.configAuditServiceProvider = configAuditServiceProvider;
        this.configHistoryServiceProvider = configHistoryServiceProvider;
    }

    /**
     * 查询当前租户配置，平台默认配置只读，租户覆盖配置优先展示。
     */
    public List<Map<String, Object>> configs(Long tenantId, Long actorUserId, String roleCode, String category) {
        String normalizedCategory = normalizeCategory(category);
        requireAction(tenantId, actorUserId, roleCode, "config.view", null);
        List<TenantBusinessConfig> configs = loadConfigs(tenantId, normalizedCategory);
        Map<String, TenantBusinessConfig> merged = new LinkedHashMap<>();
        for (TenantBusinessConfig config : defaultConfigs(normalizedCategory)) {
            merged.put(config.getConfigKey(), config);
        }
        for (TenantBusinessConfig config : configs) {
            if (config == null || !normalizedCategory.equals(config.getConfigCategory())) {
                continue;
            }
            if (config.getTenantId() == null) {
                merged.put(config.getConfigKey(), config);
            } else if (tenantId.equals(config.getTenantId())) {
                merged.put(config.getConfigKey(), config);
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TenantBusinessConfig config : merged.values()) {
            rows.add(configRow(config));
        }
        rows.sort(Comparator.comparing(row -> String.valueOf(row.get("configKey"))));
        return rows;
    }

    /**
     * 保存当前租户覆盖配置，前端传入的租户编号和版本都会被忽略。
     */
    public Map<String, Object> saveConfig(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        String category = normalizeCategory(body == null ? null : body.get("configCategory"));
        String key = requiredString(body.get("configKey"), "配置键不能为空");
        String value = requiredString(body.get("configValue"), "配置值不能为空");
        Boolean enabled = booleanValue(body.get("enabled"), true);
        TenantBusinessConfigMapper mapper = requireConfigMapper();
        TenantBusinessConfig existing = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", category)
                .eq("config_key", key));
        if (existing != null && (existing.getTenantId() == null || "platform".equals(existing.getSource()))) {
            throw new IllegalArgumentException("平台默认配置只读");
        }
        requireAction(tenantId, actorUserId, roleCode, "config.update", existing == null ? null : existing.getId());
        String beforeValue = existing == null ? null : existing.getConfigValue();
        TenantBusinessConfig saved;
        if (existing == null) {
            saved = new TenantBusinessConfig(null, tenantId, category, key, value, enabled, 1, "tenant");
            mapper.insert(saved);
        } else {
            Integer expectedVersion = existing.getVersion();
            existing.changeTenantValue(value, enabled);
            int updated = mapper.update(null, new UpdateWrapper<TenantBusinessConfig>()
                    .set("config_value", value)
                    .set("enabled", enabled)
                    .set("version", expectedVersion + 1)
                    .eq("tenant_id", tenantId)
                    .eq("id", existing.getId())
                    .eq("version", expectedVersion));
            if (updated != 1) {
                throw new ConcurrentModificationException("tenant_config", existing.getId());
            }
            saved = existing;
        }
        writeAudit(tenantId, actorUserId, "tenant_config.updated", category, key, beforeValue, value,
                "租户覆盖", "影响当前租户后续配置读取");
        writeHistory(tenantId, actorUserId, category, key, "updated", beforeValue, value,
                "租户覆盖配置变更", "影响当前租户后续配置读取");
        return configRow(saved);
    }

    /**
     * 恢复单项配置为平台默认值，只删除当前租户覆盖，不改写默认模板。
     */
    public Map<String, Object> restoreDefault(Long tenantId, Long actorUserId, String roleCode,
                                              String category, String key) {
        String normalizedCategory = normalizeCategory(category);
        String normalizedKey = requiredString(key, "配置键不能为空");
        TenantBusinessConfigMapper mapper = requireConfigMapper();
        TenantBusinessConfig platformDefault = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .isNull("tenant_id")
                .eq("config_category", normalizedCategory)
                .eq("config_key", normalizedKey));
        if (platformDefault == null) {
            throw new IllegalArgumentException("平台默认配置不存在");
        }
        requireAction(tenantId, actorUserId, roleCode, "config.restore", null);
        TenantBusinessConfig override = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", normalizedCategory)
                .eq("config_key", normalizedKey));
        if (override != null) {
            int deleted = mapper.delete(new QueryWrapper<TenantBusinessConfig>()
                    .eq("tenant_id", tenantId)
                    .eq("id", override.getId())
                    .eq("version", override.getVersion()));
            if (deleted != 1) {
                throw new ConcurrentModificationException("tenant_config", override.getId());
            }
        }
        writeAudit(tenantId, actorUserId, "tenant_config.restored", normalizedCategory, normalizedKey,
                "租户覆盖", platformDefault.getConfigValue(), "平台默认", "恢复后影响当前租户后续配置读取");
        writeHistory(tenantId, actorUserId, normalizedCategory, normalizedKey, "restored",
                "租户覆盖", platformDefault.getConfigValue(), "恢复平台默认值", "恢复后影响当前租户后续配置读取");
        return configRow(platformDefault);
    }

    /**
     * 读取配置列表，Mapper 缺失时返回内置默认配置保障演示环境可用。
     */
    private List<TenantBusinessConfig> loadConfigs(Long tenantId, String category) {
        TenantBusinessConfigMapper mapper = configMapperProvider == null ? null : configMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<TenantBusinessConfig> rows = mapper.selectList(new QueryWrapper<TenantBusinessConfig>()
                .eq("config_category", category)
                .and(wrapper -> wrapper.isNull("tenant_id").or().eq("tenant_id", tenantId)));
        return rows == null ? new ArrayList<>() : rows;
    }

    /**
     * 内置默认配置仅用于数据库组件不可用的演示环境。
     */
    private List<TenantBusinessConfig> defaultConfigs(String category) {
        List<TenantBusinessConfig> rows = new ArrayList<>();
        if ("business_rule".equals(category)) {
            rows.add(new TenantBusinessConfig(1L, null, "business_rule", "renewal_reminder_days", "30", true, 1, "platform"));
            rows.add(new TenantBusinessConfig(2L, null, "business_rule", "public_pool_recycle_days", "15", true, 1, "platform"));
            rows.add(new TenantBusinessConfig(4L, null, "business_rule", "public_pool_retain_days", "7", true, 1, "platform"));
            rows.add(new TenantBusinessConfig(5L, null, "business_rule", "public_pool_claim_limit", "50", true, 1, "platform"));
            rows.add(new TenantBusinessConfig(6L, null, "business_rule", "public_pool_owner_protect_days", "30", true, 1, "platform"));
        }
        if ("integration".equals(category)) {
            rows.add(new TenantBusinessConfig(3L, null, "integration", "api_enabled", "false", true, 1, "platform"));
        }
        return rows;
    }

    private Map<String, Object> configRow(TenantBusinessConfig config) {
        boolean readonly = config.getTenantId() == null || "platform".equals(config.getSource());
        return row("id", config.getId(), "tenantId", config.getTenantId(),
                "configCategory", config.getConfigCategory(), "configKey", config.getConfigKey(),
                "configValue", config.getConfigValue(), "enabled", config.getEnabled(),
                "version", config.getVersion(), "source", readonly ? "platform" : "tenant",
                "readonly", readonly, "updatedAt", config.getUpdatedAt());
    }

    private void requireAction(Long tenantId, Long actorUserId, String roleCode, String actionCode, Long objectId) {
        TenantActionPermissionService service = actionPermissionServiceProvider == null
                ? null : actionPermissionServiceProvider.getIfAvailable();
        if (service != null) {
            service.requireAction(tenantId, actorUserId, roleCode, actionCode, "tenant_config", objectId);
        }
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String category, String key,
                            Object beforeValue, Object afterValue, String source, String impactScope) {
        TenantConfigAuditService auditService = configAuditServiceProvider == null
                ? null : configAuditServiceProvider.getIfAvailable();
        if (auditService != null) {
            auditService.writeConfigAudit(tenantId, actorUserId, action, category, key, beforeValue, afterValue,
                    source, impactScope);
            return;
        }
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            new TenantConfigAuditService(auditLogMapperProvider).writeConfigAudit(tenantId, actorUserId, action,
                    category, key, beforeValue, afterValue, source, impactScope);
        }
    }

    private void writeHistory(Long tenantId, Long actorUserId, String category, String key, String changeType,
                              Object beforeValue, Object afterValue, String reason, String impactScope) {
        TenantConfigHistoryService historyService = configHistoryServiceProvider == null
                ? null : configHistoryServiceProvider.getIfAvailable();
        if (historyService != null) {
            historyService.recordHistory(tenantId, actorUserId, category, key, changeType, beforeValue, afterValue,
                    reason, impactScope);
        }
    }

    private TenantBusinessConfigMapper requireConfigMapper() {
        TenantBusinessConfigMapper mapper = configMapperProvider == null ? null : configMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("配置中心组件不可用");
        }
        return mapper;
    }

    private String normalizeCategory(Object value) {
        String category = requiredString(value, "配置分类不能为空");
        List<String> allowed = Arrays.asList("business_rule", "integration", "dictionary", "stage",
                "field", "numbering", "report_view");
        if (!allowed.contains(category)) {
            throw new IllegalArgumentException("配置分类不支持");
        }
        return category;
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Boolean booleanValue(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
