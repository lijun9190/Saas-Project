package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.model.TenantDictionaryItem;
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
 * 租户业务字典配置服务，负责客户、合同、工单、拜访和标签等受控字典项维护。
 */
@Service
public class TenantDictionaryConfigService {
    private final ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入字典和审计依赖，字典维护只影响当前登录租户。
     */
    @Autowired
    public TenantDictionaryConfigService(ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.dictionaryMapperProvider = dictionaryMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询业务字典项，租户覆盖项优先，未覆盖时展示平台默认项。
     */
    public List<Map<String, Object>> dictionaryItems(Long tenantId, String dictionaryType) {
        String type = normalizeDictionaryType(dictionaryType);
        List<TenantDictionaryItem> rows = loadItems(tenantId, type);
        Map<String, TenantDictionaryItem> merged = new LinkedHashMap<>();
        for (TenantDictionaryItem item : defaultItems(type)) {
            merged.put(item.getItemCode(), item);
        }
        for (TenantDictionaryItem item : rows) {
            if (item == null || !type.equals(item.getDictionaryType())) {
                continue;
            }
            if (item.getTenantId() == null) {
                merged.put(item.getItemCode(), item);
            } else if (tenantId.equals(item.getTenantId())) {
                merged.put(item.getItemCode(), item);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (TenantDictionaryItem item : merged.values()) {
            result.add(itemRow(item));
        }
        result.sort(Comparator.comparing(row -> ((Integer) row.get("sortOrder"))));
        return result;
    }

    /**
     * 保存当前租户字典项，前端提交的租户编号会被忽略。
     */
    public Map<String, Object> saveDictionaryItem(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String type = normalizeDictionaryType(body == null ? null : body.get("dictionaryType"));
        TenantDictionaryItem item = new TenantDictionaryItem(null, tenantId, type,
                requiredString(body.get("itemCode"), "字典项编码不能为空"),
                requiredString(body.get("itemName"), "字典项名称不能为空"),
                intValue(body.get("sortOrder"), 0),
                booleanValue(body.get("enabled"), true),
                false);
        requireDictionaryMapper().insert(item);
        writeAudit(tenantId, actorUserId, "dictionary_config.saved",
                "保存字典 " + type + "." + item.getItemCode());
        return itemRow(item);
    }

    /**
     * 启用或停用当前租户字典项，不提供物理删除语义，避免破坏历史业务数据含义。
     */
    public Map<String, Object> changeItemStatus(Long tenantId, Long actorUserId, String dictionaryType,
                                                String itemCode, boolean enabled) {
        String type = normalizeDictionaryType(dictionaryType);
        TenantDictionaryItemMapper mapper = requireDictionaryMapper();
        TenantDictionaryItem item = mapper.selectOne(new QueryWrapper<TenantDictionaryItem>()
                .eq("tenant_id", tenantId)
                .eq("dictionary_type", type)
                .eq("item_code", requiredString(itemCode, "字典项编码不能为空")));
        if (item == null) {
            throw new IllegalArgumentException("字典项不存在");
        }
        item.changeEnabled(enabled);
        mapper.updateById(item);
        writeAudit(tenantId, actorUserId, "dictionary_config.status_changed",
                "字典 " + type + "." + itemCode + " 启用状态变更为 " + enabled);
        return itemRow(item);
    }

    /**
     * Mapper 缺失时返回内置默认字典，保障演示环境表未初始化时可用。
     */
    private List<TenantDictionaryItem> loadItems(Long tenantId, String dictionaryType) {
        TenantDictionaryItemMapper mapper = dictionaryMapperProvider == null ? null : dictionaryMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<TenantDictionaryItem> rows = mapper.selectList(new QueryWrapper<TenantDictionaryItem>()
                .eq("dictionary_type", dictionaryType)
                .and(wrapper -> wrapper.isNull("tenant_id").or().eq("tenant_id", tenantId)));
        return rows == null ? new ArrayList<>() : rows;
    }

    private List<TenantDictionaryItem> defaultItems(String dictionaryType) {
        List<TenantDictionaryItem> rows = new ArrayList<>();
        if ("customer_level".equals(dictionaryType)) {
            rows.add(new TenantDictionaryItem(1L, null, dictionaryType, "normal", "普通客户", 10, true, true));
            rows.add(new TenantDictionaryItem(2L, null, dictionaryType, "vip", "重点客户", 20, true, true));
        }
        if ("customer_source".equals(dictionaryType)) {
            rows.add(new TenantDictionaryItem(3L, null, dictionaryType, "manual", "手工录入", 10, true, true));
            rows.add(new TenantDictionaryItem(4L, null, dictionaryType, "web_form", "公开表单", 20, true, true));
        }
        if ("contract_type".equals(dictionaryType)) {
            rows.add(new TenantDictionaryItem(5L, null, dictionaryType, "new_sale", "新签合同", 10, true, true));
            rows.add(new TenantDictionaryItem(6L, null, dictionaryType, "renewal", "续费合同", 20, true, true));
        }
        if ("ticket_type".equals(dictionaryType)) {
            rows.add(new TenantDictionaryItem(7L, null, dictionaryType, "after_sale", "售后问题", 10, true, true));
            rows.add(new TenantDictionaryItem(8L, null, dictionaryType, "implementation", "实施支持", 20, true, true));
        }
        if ("visit_type".equals(dictionaryType)) {
            rows.add(new TenantDictionaryItem(9L, null, dictionaryType, "onsite", "上门拜访", 10, true, true));
            rows.add(new TenantDictionaryItem(10L, null, dictionaryType, "remote", "远程沟通", 20, true, true));
        }
        if ("tag_category".equals(dictionaryType)) {
            rows.add(new TenantDictionaryItem(11L, null, dictionaryType, "industry", "行业标签", 10, true, true));
            rows.add(new TenantDictionaryItem(12L, null, dictionaryType, "priority", "重点标签", 20, true, true));
        }
        return rows;
    }

    private Map<String, Object> itemRow(TenantDictionaryItem item) {
        return row("id", item.getId(), "tenantId", item.getTenantId(),
                "dictionaryType", item.getDictionaryType(), "itemCode", item.getItemCode(),
                "itemName", item.getItemName(), "sortOrder", item.getSortOrder(),
                "enabled", item.getEnabled(), "builtIn", item.getBuiltIn(),
                "readonly", item.getTenantId() == null, "updatedAt", item.getUpdatedAt());
    }

    private String normalizeDictionaryType(Object value) {
        String type = requiredString(value, "字典类型不能为空");
        if (Arrays.asList("customer_level", "customer_source", "contract_type",
                "ticket_type", "visit_type", "tag_category").contains(type)) {
            return type;
        }
        throw new IllegalArgumentException("字典类型不支持");
    }

    private TenantDictionaryItemMapper requireDictionaryMapper() {
        TenantDictionaryItemMapper mapper = dictionaryMapperProvider == null ? null : dictionaryMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("字典配置组件不可用");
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

    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.parseInt(String.valueOf(value).trim());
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
}
