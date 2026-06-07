package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户自动编号规则服务，负责受控 CRM 对象编号规则保存和序列化生成。
 */
@Service
public class TenantNumberingRuleService {
    private static final int MIN_WIDTH = 2;
    private static final int MAX_WIDTH = 12;
    private static final List<String> DATE_PATTERNS = Arrays.asList("yyyyMMdd", "yyyyMM", "yyyy");

    private final ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final Map<String, DefaultRule> defaultRules = new LinkedHashMap<>();

    /**
     * 注入编号规则依赖，并注册第一版允许租户配置的 CRM 对象编号规则。
     */
    @Autowired
    public TenantNumberingRuleService(ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.numberingRuleMapperProvider = numberingRuleMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        registerDefaultRules();
    }

    /**
     * 生成当前租户指定对象的下一个编号，编号规则缺失时使用平台内置默认规则。
     */
    @Transactional
    public String nextNumber(Long tenantId, String objectType, LocalDate date) {
        String type = normalizeObjectType(objectType);
        LocalDate businessDate = date == null ? LocalDate.now() : date;
        TenantNumberingRule rule = loadTenantRule(tenantId, type);
        int sequence = rule.incrementSequence();
        persistSequence(rule);
        return rule.getPrefix()
                + businessDate.format(DateTimeFormatter.ofPattern(rule.getDatePattern()))
                + leftPad(sequence, rule.getMinWidth());
    }

    /**
     * 查询当前租户编号规则，租户未覆盖时展示平台默认规则，便于配置中心统一呈现。
     */
    public List<Map<String, Object>> rules(Long tenantId) {
        Map<String, TenantNumberingRule> merged = new LinkedHashMap<>();
        for (String objectType : defaultRules.keySet()) {
            merged.put(objectType, defaultRule(tenantId, objectType));
        }
        TenantNumberingRuleMapper mapper = numberingRuleMapperProvider == null
                ? null : numberingRuleMapperProvider.getIfAvailable();
        if (mapper != null) {
            List<TenantNumberingRule> rows = mapper.selectList(new QueryWrapper<TenantNumberingRule>()
                    .eq("tenant_id", tenantId));
            if (rows != null) {
                for (TenantNumberingRule rule : rows) {
                    if (rule != null && defaultRules.containsKey(rule.getObjectType())) {
                        merged.put(rule.getObjectType(), rule);
                    }
                }
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (TenantNumberingRule rule : merged.values()) {
            result.add(ruleRow(rule));
        }
        return result;
    }

    /**
     * 保存租户编号规则，服务端校验对象类型、前缀、日期格式和序列位数，避免前端写入任意规则。
     */
    @Transactional
    public Map<String, Object> saveRule(Long tenantId, Long actorUserId, Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("编号规则不能为空");
        }
        String objectType = normalizeObjectType(body.get("objectType"));
        String prefix = normalizePrefix(body.get("prefix"));
        String datePattern = normalizeDatePattern(body.get("datePattern"));
        Integer minWidth = normalizeMinWidth(body.get("minWidth"));
        Integer sequenceValue = optionalInt(body.get("sequenceValue"), null);
        Boolean enabled = booleanValue(body.get("enabled"), true);
        TenantNumberingRuleMapper mapper = requireNumberingRuleMapper();
        TenantNumberingRule existing = mapper.selectOne(new QueryWrapper<TenantNumberingRule>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType));
        TenantNumberingRule rule;
        if (existing == null) {
            rule = new TenantNumberingRule(null, tenantId, objectType, prefix, datePattern,
                    sequenceValue == null ? 0 : sequenceValue, minWidth, enabled);
            mapper.insert(rule);
        } else {
            existing.changeRule(prefix, datePattern, sequenceValue, minWidth, enabled);
            mapper.updateById(existing);
            rule = existing;
        }
        writeAudit(tenantId, actorUserId, "numbering_rule.saved",
                "保存 " + objectType + " 编号规则，prefix=" + prefix + "，datePattern=" + datePattern);
        return ruleRow(rule);
    }

    /**
     * 读取租户规则，数据库规则不存在时创建内存默认规则，Mapper 可用时会落库保证后续递增。
     */
    private TenantNumberingRule loadTenantRule(Long tenantId, String objectType) {
        TenantNumberingRuleMapper mapper = numberingRuleMapperProvider == null
                ? null : numberingRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            return defaultRule(tenantId, objectType);
        }
        TenantNumberingRule rule = mapper.selectOne(new QueryWrapper<TenantNumberingRule>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("enabled", true));
        if (rule != null) {
            return rule;
        }
        TenantNumberingRule created = defaultRule(tenantId, objectType);
        mapper.insert(created);
        return created;
    }

    /**
     * 持久化递增后的序列值，Mapper 缺失时说明当前是纯内存测试或降级场景。
     */
    private void persistSequence(TenantNumberingRule rule) {
        TenantNumberingRuleMapper mapper = numberingRuleMapperProvider == null
                ? null : numberingRuleMapperProvider.getIfAvailable();
        if (mapper != null && rule.getId() != null) {
            mapper.updateById(rule);
        } else if (mapper != null) {
            mapper.update(rule, new QueryWrapper<TenantNumberingRule>()
                    .eq("tenant_id", rule.getTenantId())
                    .eq("object_type", rule.getObjectType()));
        }
    }

    /**
     * 构造平台默认编号规则，默认规则只覆盖第一版明确支持的四类业务对象。
     */
    private TenantNumberingRule defaultRule(Long tenantId, String objectType) {
        DefaultRule rule = defaultRules.get(objectType);
        return new TenantNumberingRule(null, tenantId, objectType, rule.prefix,
                rule.datePattern, 0, rule.minWidth, true);
    }

    private void registerDefaultRules() {
        defaultRules.put("customer", new DefaultRule("CUST", "yyyyMMdd", 4));
        defaultRules.put("contract", new DefaultRule("HT", "yyyyMM", 4));
        defaultRules.put("ticket", new DefaultRule("TICKET", "yyyyMMdd", 4));
        defaultRules.put("visit_plan", new DefaultRule("VISIT", "yyyyMMdd", 4));
    }

    private String normalizeObjectType(Object value) {
        String type = requiredString(value, "编号对象类型不能为空");
        if (defaultRules.containsKey(type)) {
            return type;
        }
        throw new IllegalArgumentException("编号对象类型不支持");
    }

    private String normalizePrefix(Object value) {
        String prefix = requiredString(value, "编号前缀不能为空");
        if (!prefix.matches("[A-Z0-9_-]{1,16}")) {
            throw new IllegalArgumentException("编号前缀只能包含大写字母、数字、下划线或短横线");
        }
        return prefix;
    }

    private String normalizeDatePattern(Object value) {
        String pattern = requiredString(value, "日期片段格式不能为空");
        if (DATE_PATTERNS.contains(pattern)) {
            return pattern;
        }
        throw new IllegalArgumentException("日期片段格式不支持");
    }

    private Integer normalizeMinWidth(Object value) {
        int width = optionalInt(value, 4);
        if (width < MIN_WIDTH || width > MAX_WIDTH) {
            throw new IllegalArgumentException("序列最小位数必须在2到12之间");
        }
        return width;
    }

    private TenantNumberingRuleMapper requireNumberingRuleMapper() {
        TenantNumberingRuleMapper mapper = numberingRuleMapperProvider == null
                ? null : numberingRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("编号规则组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Map<String, Object> ruleRow(TenantNumberingRule rule) {
        return row("id", rule.getId(), "tenantId", rule.getTenantId(), "objectType", rule.getObjectType(),
                "prefix", rule.getPrefix(), "datePattern", rule.getDatePattern(),
                "sequenceValue", rule.getSequenceValue(), "minWidth", rule.getMinWidth(),
                "enabled", rule.getEnabled(), "source", rule.getId() == null ? "platform" : "tenant");
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Integer optionalInt(Object value, Integer defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return value instanceof Number ? ((Number) value).intValue() : Integer.valueOf(String.valueOf(value).trim());
    }

    private Boolean booleanValue(Object value, Boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        return value instanceof Boolean ? (Boolean) value : Boolean.valueOf(String.valueOf(value));
    }

    private String leftPad(int value, int minWidth) {
        String text = String.valueOf(value);
        StringBuilder builder = new StringBuilder(text);
        while (builder.length() < minWidth) {
            builder.insert(0, '0');
        }
        return builder.toString();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 平台内置默认规则值对象，避免缺省规则散落在生成逻辑中。
     */
    private static class DefaultRule {
        private final String prefix;
        private final String datePattern;
        private final int minWidth;

        /**
         * 创建默认规则，所有字段均来自受控代码常量。
         */
        private DefaultRule(String prefix, String datePattern, int minWidth) {
            this.prefix = prefix;
            this.datePattern = datePattern;
            this.minWidth = minWidth;
        }
    }
}
