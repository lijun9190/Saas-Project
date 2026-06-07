package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantConfigHistoryMapper;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.module.crm.model.TenantConfigHistory;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户配置历史服务，负责结构化记录配置变更并执行单项恢复默认值。
 */
@Service
public class TenantConfigHistoryService {
    private final ObjectProvider<TenantConfigHistoryMapper> historyMapperProvider;
    private final ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider;
    private final ObjectProvider<TenantConfigAuditService> configAuditServiceProvider;

    /**
     * 注入历史、配置和审计依赖，恢复默认值时同时写历史表和审计日志。
     */
    @Autowired
    public TenantConfigHistoryService(ObjectProvider<TenantConfigHistoryMapper> historyMapperProvider,
                                      ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider,
                                      ObjectProvider<TenantConfigAuditService> configAuditServiceProvider) {
        this.historyMapperProvider = historyMapperProvider;
        this.businessConfigMapperProvider = businessConfigMapperProvider;
        this.configAuditServiceProvider = configAuditServiceProvider;
    }

    /**
     * 写入配置历史记录，调用方传入的值会做敏感信息脱敏后再落库。
     */
    public Map<String, Object> recordHistory(Long tenantId, Long actorUserId, String category, String key,
                                             String changeType, Object beforeValue, Object afterValue,
                                             String reason, String impactScope) {
        TenantConfigHistory history = new TenantConfigHistory(null, tenantId, requiredString(category, "配置分类不能为空"),
                requiredString(key, "配置键不能为空"), requiredString(changeType, "变更类型不能为空"),
                safeText(key, beforeValue), safeText(key, afterValue),
                optionalString(reason, "配置变更"), optionalString(impactScope, impactScope(category, key)), actorUserId);
        TenantConfigHistoryMapper mapper = historyMapper();
        if (mapper != null) {
            mapper.insert(history);
        }
        return historyRow(history);
    }

    /**
     * 查询指定配置项历史，租户、分类和键都必须匹配，避免跨租户历史泄露。
     */
    public List<Map<String, Object>> histories(Long tenantId, String category, String key) {
        TenantConfigHistoryMapper mapper = requireHistoryMapper();
        List<TenantConfigHistory> rows = mapper.selectList(new QueryWrapper<TenantConfigHistory>()
                .eq("tenant_id", tenantId)
                .eq("config_category", requiredString(category, "配置分类不能为空"))
                .eq("config_key", requiredString(key, "配置键不能为空"))
                .orderByDesc("created_at"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (TenantConfigHistory history : rows) {
            if (history != null && tenantId.equals(history.getTenantId())) {
                result.add(historyRow(history));
            }
        }
        return result;
    }

    /**
     * 恢复业务配置默认值，只删除当前租户覆盖，不修改平台默认模板。
     */
    @Transactional
    public Map<String, Object> restoreBusinessConfigDefault(Long tenantId, Long actorUserId,
                                                            String category, String key, String reason) {
        String normalizedCategory = requiredString(category, "配置分类不能为空");
        String normalizedKey = requiredString(key, "配置键不能为空");
        TenantBusinessConfigMapper mapper = requireBusinessConfigMapper();
        TenantBusinessConfig platformDefault = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .isNull("tenant_id")
                .eq("config_category", normalizedCategory)
                .eq("config_key", normalizedKey));
        if (platformDefault == null) {
            throw new IllegalArgumentException("平台默认配置不存在");
        }
        TenantBusinessConfig tenantOverride = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", normalizedCategory)
                .eq("config_key", normalizedKey));
        mapper.delete(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", normalizedCategory)
                .eq("config_key", normalizedKey));
        String impactScope = impactScope(normalizedCategory, normalizedKey);
        recordHistory(tenantId, actorUserId, normalizedCategory, normalizedKey, "restored",
                tenantOverride == null ? null : tenantOverride.getConfigValue(), platformDefault.getConfigValue(),
                optionalString(reason, "恢复平台默认值"), impactScope);
        writeAudit(tenantId, actorUserId, "tenant_config.restored", normalizedCategory, normalizedKey,
                tenantOverride == null ? null : tenantOverride.getConfigValue(), platformDefault.getConfigValue(),
                "平台默认", impactScope);
        return configRow(platformDefault);
    }

    /**
     * 返回恢复默认值影响范围，前端在二次确认前展示给操作者。
     */
    public Map<String, Object> impactPreview(String category, String key) {
        String normalizedCategory = requiredString(category, "配置分类不能为空");
        String normalizedKey = requiredString(key, "配置键不能为空");
        return row("configCategory", normalizedCategory, "configKey", normalizedKey,
                "impactScope", impactScope(normalizedCategory, normalizedKey));
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String category, String key,
                            Object beforeValue, Object afterValue, String source, String impactScope) {
        TenantConfigAuditService auditService = configAuditServiceProvider == null
                ? null : configAuditServiceProvider.getIfAvailable();
        if (auditService != null) {
            auditService.writeConfigAudit(tenantId, actorUserId, action, category, key, beforeValue, afterValue,
                    source, impactScope);
        }
    }

    private String impactScope(String category, String key) {
        if ("business_rule".equals(category) && "renewal_reminder_days".equals(key)) {
            return "影响续约风险筛选、续约提醒窗口和后续客户成功工作台提示";
        }
        if ("business_rule".equals(category) && "public_pool_recycle_days".equals(key)) {
            return "影响公海待回收客户识别和自动化回收判断";
        }
        if ("business_rule".equals(category) && "single_file_limit_mb".equals(key)) {
            return "影响后续附件上传的单文件大小校验";
        }
        if ("numbering".equals(category)) {
            return "影响后续新建业务对象编号，不改写历史编号";
        }
        if ("field".equals(category)) {
            return "影响当前租户表单提示、列表字段和后端字段白名单校验";
        }
        if ("report_view".equals(category)) {
            return "影响报表筛选、字段展示和共享视图入口";
        }
        return "影响当前租户后续配置读取，不改写历史业务记录";
    }

    private Map<String, Object> configRow(TenantBusinessConfig config) {
        return row("id", config.getId(), "tenantId", config.getTenantId(),
                "configCategory", config.getConfigCategory(), "configKey", config.getConfigKey(),
                "configValue", config.getConfigValue(), "enabled", config.getEnabled(),
                "version", config.getVersion(), "source", "platform",
                "readonly", true, "updatedAt", config.getUpdatedAt());
    }

    private Map<String, Object> historyRow(TenantConfigHistory history) {
        return row("id", history.getId(), "tenantId", history.getTenantId(),
                "configCategory", history.getConfigCategory(), "configKey", history.getConfigKey(),
                "changeType", history.getChangeType(), "beforeValue", history.getBeforeValue(),
                "afterValue", history.getAfterValue(), "reason", history.getReason(),
                "impactScope", history.getImpactScope(), "actorUserId", history.getActorUserId(),
                "createdAt", history.getCreatedAt());
    }

    private TenantConfigHistoryMapper requireHistoryMapper() {
        TenantConfigHistoryMapper mapper = historyMapper();
        if (mapper == null) {
            throw new IllegalStateException("配置历史组件不可用");
        }
        return mapper;
    }

    private TenantConfigHistoryMapper historyMapper() {
        return historyMapperProvider == null ? null : historyMapperProvider.getIfAvailable();
    }

    private TenantBusinessConfigMapper requireBusinessConfigMapper() {
        TenantBusinessConfigMapper mapper = businessConfigMapperProvider == null
                ? null : businessConfigMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("业务配置组件不可用");
        }
        return mapper;
    }

    private String safeText(String key, Object value) {
        if (value == null) {
            return null;
        }
        if (isSensitive(key) || isSensitive(value)) {
            return "[REDACTED]";
        }
        String text = String.valueOf(value).trim();
        return text.length() > 1000 ? text.substring(0, 1000) : text;
    }

    private boolean isSensitive(Object value) {
        if (value == null) {
            return false;
        }
        String text = String.valueOf(value).toLowerCase();
        return text.contains("password") || text.contains("secret") || text.contains("token")
                || text.contains("credential") || text.contains("密钥") || text.contains("密码");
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

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
