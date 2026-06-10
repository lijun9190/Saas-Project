package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户业务规则配置服务，负责受控业务参数的默认值、范围校验和租户覆盖读取。
 */
@Service
public class TenantBusinessRuleConfigService {
    private static final String CATEGORY = "business_rule";

    private final ObjectProvider<TenantBusinessConfigMapper> configMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final Map<String, RuleDefinition> definitions = new LinkedHashMap<>();

    /**
     * 注入业务配置 Mapper，并注册第一版允许租户自助维护的业务规则白名单。
     */
    @Autowired
    public TenantBusinessRuleConfigService(ObjectProvider<TenantBusinessConfigMapper> configMapperProvider,
                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.configMapperProvider = configMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        registerDefaults();
    }

    /**
     * 查询当前租户业务规则，租户覆盖值优先，缺失时展示平台默认值和规则说明。
     */
    public List<Map<String, Object>> rules(Long tenantId) {
        Map<String, TenantBusinessConfig> overrides = tenantOverrides(tenantId);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RuleDefinition definition : definitions.values()) {
            TenantBusinessConfig override = overrides.get(definition.ruleKey);
            rows.add(ruleRow(definition, override));
        }
        return rows;
    }

    /**
     * 保存当前租户业务规则覆盖值，规则键和值范围都由服务端白名单校验。
     */
    @Transactional
    public Map<String, Object> saveRule(Long tenantId, Long actorUserId, Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("业务规则不能为空");
        }
        RuleDefinition definition = definition(body.get("ruleKey"));
        String ruleValue = normalizeRuleValue(definition, body.get("ruleValue"));
        TenantBusinessConfigMapper mapper = requireConfigMapper();
        TenantBusinessConfig existing = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", CATEGORY)
                .eq("config_key", definition.ruleKey));
        TenantBusinessConfig saved;
        if (existing == null) {
            saved = new TenantBusinessConfig(null, tenantId, CATEGORY, definition.ruleKey,
                    ruleValue, true, 1, "tenant");
            mapper.insert(saved);
        } else {
            existing.changeTenantValue(ruleValue, true);
            mapper.updateById(existing);
            saved = existing;
        }
        writeAudit(tenantId, actorUserId, "business_rule.saved",
                "保存业务规则 " + definition.ruleKey + "=" + ruleValue);
        return ruleRow(definition, saved);
    }

    /**
     * 读取数值型业务规则，消费方统一通过该入口获得租户覆盖或默认值。
     */
    public int intValue(Long tenantId, String ruleKey) {
        RuleDefinition definition = definition(ruleKey);
        if (!definition.numeric) {
            throw new IllegalArgumentException("业务规则不是数值类型");
        }
        return Integer.parseInt(value(tenantId, definition));
    }

    /**
     * 读取文本型业务规则，主要用于经营目标默认周期等枚举规则。
     */
    public String stringValue(Long tenantId, String ruleKey) {
        RuleDefinition definition = definition(ruleKey);
        return value(tenantId, definition);
    }

    /**
     * 从配置表读取当前租户规则值，配置缺失或停用时回退平台默认值。
     */
    private String value(Long tenantId, RuleDefinition definition) {
        TenantBusinessConfigMapper mapper = configMapperProvider == null ? null : configMapperProvider.getIfAvailable();
        if (mapper == null) {
            return definition.defaultValue;
        }
        TenantBusinessConfig config = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", CATEGORY)
                .eq("config_key", definition.ruleKey));
        if (config == null || !Boolean.TRUE.equals(config.getEnabled())) {
            return definition.defaultValue;
        }
        return normalizeRuleValue(definition, config.getConfigValue());
    }

    private Map<String, TenantBusinessConfig> tenantOverrides(Long tenantId) {
        Map<String, TenantBusinessConfig> overrides = new LinkedHashMap<>();
        TenantBusinessConfigMapper mapper = configMapperProvider == null ? null : configMapperProvider.getIfAvailable();
        if (mapper == null) {
            return overrides;
        }
        List<TenantBusinessConfig> rows = mapper.selectList(new QueryWrapper<TenantBusinessConfig>()
                .eq("tenant_id", tenantId)
                .eq("config_category", CATEGORY));
        if (rows == null) {
            return overrides;
        }
        for (TenantBusinessConfig config : rows) {
            if (config != null && definitions.containsKey(config.getConfigKey()) && Boolean.TRUE.equals(config.getEnabled())) {
                overrides.put(config.getConfigKey(), config);
            }
        }
        return overrides;
    }

    private RuleDefinition definition(Object value) {
        String key = requiredString(value, "业务规则键不能为空");
        RuleDefinition definition = definitions.get(key);
        if (definition == null) {
            throw new IllegalArgumentException("业务规则不支持");
        }
        return definition;
    }

    private String normalizeRuleValue(RuleDefinition definition, Object value) {
        String text = requiredString(value, "业务规则值不能为空");
        if (definition.numeric) {
            int number;
            try {
                number = Integer.parseInt(text);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("业务规则值必须是数字");
            }
            int min = Integer.parseInt(definition.minValue);
            int max = Integer.parseInt(definition.maxValue);
            if (number < min || number > max) {
                throw new IllegalArgumentException("业务规则值超出允许范围");
            }
            return String.valueOf(number);
        }
        if (!definition.allowedValues.contains(text)) {
            throw new IllegalArgumentException("业务规则值超出允许范围");
        }
        return text;
    }

    private void registerDefaults() {
        register(new RuleDefinition("public_pool_recycle_days", "15", "1", "365",
                "公海回收天数，影响后续自动标记待回收客户", true));
        register(new RuleDefinition("public_pool_retain_days", "7", "1", "90",
                "公海保留天数，影响客户进入公海后的到期提醒时间", true));
        register(new RuleDefinition("public_pool_claim_limit", "50", "1", "500",
                "公海领取上限，限制单个成员可持有的客户数量", true));
        register(new RuleDefinition("public_pool_owner_protect_days", "30", "0", "365",
                "公海历史负责人保护天数，保护期内原负责人重新领取需复核", true));
        register(new RuleDefinition("renewal_reminder_days", "30", "1", "180",
                "续约提醒提前天数，影响后续续约风险窗口", true));
        register(new RuleDefinition("customer_sleep_days", "60", "7", "365",
                "客户沉睡天数，影响后续沉睡客户识别", true));
        register(new RuleDefinition("single_file_limit_mb", "10", "1", "100",
                "单文件上传大小限制，影响后续附件上传", true));
        register(new RuleDefinition("default_goal_period", "month", "month", "quarter",
                "经营目标默认周期类型，影响后续新建目标", false, Arrays.asList("month", "quarter")));
    }

    private void register(RuleDefinition definition) {
        definitions.put(definition.ruleKey, definition);
    }

    private TenantBusinessConfigMapper requireConfigMapper() {
        TenantBusinessConfigMapper mapper = configMapperProvider == null ? null : configMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("业务规则组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Map<String, Object> ruleRow(RuleDefinition definition, TenantBusinessConfig override) {
        String ruleValue = override == null ? definition.defaultValue : normalizeRuleValue(definition, override.getConfigValue());
        return row("ruleKey", definition.ruleKey,
                "ruleValue", ruleValue,
                "defaultValue", definition.defaultValue,
                "minValue", definition.minValue,
                "maxValue", definition.maxValue,
                "description", definition.description,
                "source", override == null ? "platform" : "tenant",
                "updatedAt", override == null ? null : override.getUpdatedAt());
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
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

    /**
     * 业务规则白名单定义，保存默认值、边界和值类型说明。
     */
    private static class RuleDefinition {
        private final String ruleKey;
        private final String defaultValue;
        private final String minValue;
        private final String maxValue;
        private final String description;
        private final boolean numeric;
        private final List<String> allowedValues;

        /**
         * 创建数值型规则定义，最小值和最大值用于保存前范围校验。
         */
        private RuleDefinition(String ruleKey, String defaultValue, String minValue, String maxValue,
                               String description, boolean numeric) {
            this(ruleKey, defaultValue, minValue, maxValue, description, numeric, new ArrayList<String>());
        }

        /**
         * 创建规则定义，枚举规则通过 allowedValues 控制可保存值。
         */
        private RuleDefinition(String ruleKey, String defaultValue, String minValue, String maxValue,
                               String description, boolean numeric, List<String> allowedValues) {
            this.ruleKey = ruleKey;
            this.defaultValue = defaultValue;
            this.minValue = minValue;
            this.maxValue = maxValue;
            this.description = description;
            this.numeric = numeric;
            this.allowedValues = allowedValues;
        }
    }
}
