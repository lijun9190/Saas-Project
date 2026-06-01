package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ObjectLayoutMapper;
import com.aicode.saas.module.crm.model.ObjectLayout;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户对象布局服务，负责 CRM 对象字段分组、排序、显示隐藏和只读配置。
 */
@Service
public class TenantObjectLayoutService {
    private final ObjectProvider<ObjectLayoutMapper> layoutMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入对象布局依赖，保存前会校验对象类型白名单。
     */
    @Autowired
    public TenantObjectLayoutService(ObjectProvider<ObjectLayoutMapper> layoutMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.layoutMapperProvider = layoutMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 保存对象布局配置，字段分组 JSON 只作为配置文本保存，不执行动态 SQL。
     */
    public Map<String, Object> saveLayout(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String objectType = normalizeObjectType(body.get("objectType"));
        ObjectLayout layout = new ObjectLayout(null, tenantId, objectType,
                stringValue(body.get("layoutName"), "布局名称不能为空"),
                stringValue(body.get("fieldGroups"), "字段分组不能为空"), "active");
        requireLayoutMapper().insert(layout);
        writeAudit(tenantId, actorUserId, "object_layout.saved", "保存 " + objectType + " 布局 " + layout.getLayoutName());
        return layoutRow(layout);
    }

    /**
     * 查询当前租户指定对象的布局配置，跨租户返回结果会被二次过滤。
     */
    public List<Map<String, Object>> layouts(Long tenantId, String objectType) {
        String normalizedObjectType = normalizeObjectType(objectType);
        List<ObjectLayout> layouts = requireLayoutMapper().selectList(new QueryWrapper<ObjectLayout>()
                .eq("tenant_id", tenantId)
                .eq("object_type", normalizedObjectType)
                .eq("status", "active")
                .orderByDesc("updated_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (layouts == null) {
            return rows;
        }
        for (ObjectLayout layout : layouts) {
            if (layout != null && tenantId.equals(layout.getTenantId())
                    && normalizedObjectType.equals(layout.getObjectType())) {
                rows.add(layoutRow(layout));
            }
        }
        return rows;
    }

    private Map<String, Object> layoutRow(ObjectLayout layout) {
        return row("id", layout.getId(), "tenantId", layout.getTenantId(), "objectType", layout.getObjectType(),
                "layoutName", layout.getLayoutName(), "fieldGroups", layout.getFieldGroups(),
                "status", layout.getStatus(), "updatedAt", layout.getUpdatedAt());
    }

    private String normalizeObjectType(Object value) {
        String objectType = stringValue(value, "对象类型不能为空");
        if ("customer".equals(objectType) || "lead".equals(objectType) || "opportunity".equals(objectType)
                || "contract".equals(objectType) || "ticket".equals(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("对象类型不支持");
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private ObjectLayoutMapper requireLayoutMapper() {
        ObjectLayoutMapper mapper = layoutMapperProvider == null ? null : layoutMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("对象布局组件不可用");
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
