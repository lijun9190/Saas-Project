package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.TenantStageConfig;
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
 * 租户阶段配置服务，负责 CRM 阶段、状态和展示口径的受控维护。
 */
@Service
public class TenantStageConfigService {
    private final ObjectProvider<TenantStageConfigMapper> stageMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入阶段配置依赖，停用默认阶段前由服务层执行依赖保护。
     */
    @Autowired
    public TenantStageConfigService(ObjectProvider<TenantStageConfigMapper> stageMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.stageMapperProvider = stageMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询当前租户阶段配置，平台默认阶段只读，租户阶段可覆盖展示口径。
     */
    public List<Map<String, Object>> stages(Long tenantId, String stageGroup) {
        String group = normalizeStageGroup(stageGroup);
        List<TenantStageConfig> rows = loadStages(tenantId, group);
        Map<String, TenantStageConfig> merged = new LinkedHashMap<>();
        for (TenantStageConfig stage : defaultStages(group)) {
            merged.put(stage.getStageCode(), stage);
        }
        for (TenantStageConfig stage : rows) {
            if (stage == null || !group.equals(stage.getStageGroup())) {
                continue;
            }
            if (stage.getTenantId() == null) {
                merged.put(stage.getStageCode(), stage);
            } else if (tenantId.equals(stage.getTenantId())) {
                merged.put(stage.getStageCode(), stage);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (TenantStageConfig stage : merged.values()) {
            result.add(stageRow(stage));
        }
        result.sort(Comparator.comparing(row -> ((Integer) row.get("sortOrder"))));
        return result;
    }

    /**
     * 保存当前租户阶段配置，阶段组和阶段类型必须来自服务端白名单。
     */
    public Map<String, Object> saveStage(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String group = normalizeStageGroup(body == null ? null : body.get("stageGroup"));
        TenantStageConfig stage = new TenantStageConfig(null, tenantId, group,
                requiredString(body.get("stageCode"), "阶段编码不能为空"),
                requiredString(body.get("stageName"), "阶段名称不能为空"),
                normalizeStageType(body.get("stageType")),
                intValue(body.get("sortOrder"), 0),
                booleanValue(body.get("defaultStage"), false),
                booleanValue(body.get("enabled"), true),
                false);
        requireStageMapper().insert(stage);
        writeAudit(tenantId, actorUserId, "stage_config.saved",
                "保存阶段 " + group + "." + stage.getStageCode());
        return stageRow(stage);
    }

    /**
     * 启用或停用阶段，默认阶段仍有有效依赖时拒绝停用。
     */
    public Map<String, Object> changeStageStatus(Long tenantId, Long actorUserId, String stageGroup,
                                                 String stageCode, boolean enabled, int activeDependencyCount) {
        String group = normalizeStageGroup(stageGroup);
        TenantStageConfigMapper mapper = requireStageMapper();
        TenantStageConfig stage = mapper.selectOne(new QueryWrapper<TenantStageConfig>()
                .eq("tenant_id", tenantId)
                .eq("stage_group", group)
                .eq("stage_code", requiredString(stageCode, "阶段编码不能为空")));
        if (stage == null) {
            throw new IllegalArgumentException("阶段不存在");
        }
        if (!enabled && stage.getDefaultStage() && activeDependencyCount > 0) {
            throw new IllegalArgumentException("默认阶段仍被有效业务流程依赖，不能停用");
        }
        stage.changeEnabled(enabled);
        mapper.updateById(stage);
        writeAudit(tenantId, actorUserId, "stage_config.status_changed",
                "阶段 " + group + "." + stageCode + " 启用状态变更为 " + enabled);
        return stageRow(stage);
    }

    private List<TenantStageConfig> loadStages(Long tenantId, String stageGroup) {
        TenantStageConfigMapper mapper = stageMapperProvider == null ? null : stageMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<TenantStageConfig> rows = mapper.selectList(new QueryWrapper<TenantStageConfig>()
                .eq("stage_group", stageGroup)
                .and(wrapper -> wrapper.isNull("tenant_id").or().eq("tenant_id", tenantId)));
        return rows == null ? new ArrayList<>() : rows;
    }

    private List<TenantStageConfig> defaultStages(String stageGroup) {
        List<TenantStageConfig> rows = new ArrayList<>();
        if ("opportunity_stage".equals(stageGroup)) {
            rows.add(new TenantStageConfig(1L, null, stageGroup, "qualified", "需求确认", "open", 10, true, true, true));
            rows.add(new TenantStageConfig(2L, null, stageGroup, "won", "赢单", "won", 40, false, true, true));
            rows.add(new TenantStageConfig(3L, null, stageGroup, "lost", "输单", "lost", 50, false, true, true));
        }
        if ("ticket_status".equals(stageGroup)) {
            rows.add(new TenantStageConfig(4L, null, stageGroup, "open", "待处理", "open", 10, true, true, true));
            rows.add(new TenantStageConfig(5L, null, stageGroup, "closed", "已关闭", "closed", 40, false, true, true));
        }
        if ("customer_lifecycle".equals(stageGroup)) {
            rows.add(new TenantStageConfig(6L, null, stageGroup, "new", "新客户", "open", 10, true, true, true));
            rows.add(new TenantStageConfig(7L, null, stageGroup, "active", "活跃客户", "open", 20, false, true, true));
            rows.add(new TenantStageConfig(8L, null, stageGroup, "sleeping", "沉睡客户", "closed", 30, false, true, true));
        }
        if ("contract_status".equals(stageGroup)) {
            rows.add(new TenantStageConfig(9L, null, stageGroup, "draft", "草稿", "open", 10, true, true, true));
            rows.add(new TenantStageConfig(10L, null, stageGroup, "active", "执行中", "open", 20, false, true, true));
            rows.add(new TenantStageConfig(11L, null, stageGroup, "closed", "已结束", "closed", 30, false, true, true));
        }
        return rows;
    }

    private Map<String, Object> stageRow(TenantStageConfig stage) {
        return row("id", stage.getId(), "tenantId", stage.getTenantId(), "stageGroup", stage.getStageGroup(),
                "stageCode", stage.getStageCode(), "stageName", stage.getStageName(),
                "stageType", stage.getStageType(), "sortOrder", stage.getSortOrder(),
                "defaultStage", stage.getDefaultStage(), "enabled", stage.getEnabled(),
                "builtIn", stage.getBuiltIn(), "readonly", stage.getTenantId() == null,
                "updatedAt", stage.getUpdatedAt());
    }

    private String normalizeStageGroup(Object value) {
        String group = requiredString(value, "阶段分组不能为空");
        if (Arrays.asList("opportunity_stage", "customer_lifecycle", "ticket_status", "contract_status").contains(group)) {
            return group;
        }
        throw new IllegalArgumentException("阶段分组不支持");
    }

    private String normalizeStageType(Object value) {
        String type = value == null || String.valueOf(value).trim().isEmpty() ? "open" : String.valueOf(value).trim();
        if (Arrays.asList("open", "won", "lost", "closed").contains(type)) {
            return type;
        }
        throw new IllegalArgumentException("阶段类型不支持");
    }

    private TenantStageConfigMapper requireStageMapper() {
        TenantStageConfigMapper mapper = stageMapperProvider == null ? null : stageMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("阶段配置组件不可用");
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
}
