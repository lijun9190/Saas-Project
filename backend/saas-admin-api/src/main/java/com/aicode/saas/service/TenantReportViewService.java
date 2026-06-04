package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户报表视图服务，负责保存个人和团队共享报表视图。
 */
@Service
public class TenantReportViewService {
    private final ObjectProvider<ReportViewMapper> reportViewMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入报表视图依赖，保存时固定使用当前租户和当前用户。
     */
    @Autowired
    public TenantReportViewService(ObjectProvider<ReportViewMapper> reportViewMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.reportViewMapperProvider = reportViewMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 保存报表视图，筛选、字段偏好、分组和排序配置仅保存用户偏好，不保存报表结果快照。
     */
    public Map<String, Object> saveView(Long tenantId, Long userId, Map<String, Object> body) {
        ReportView view = new ReportView(null, tenantId, userId,
                requiredString(body.get("viewName"), "视图名称不能为空"),
                optionalString(body.get("reportType"), "sales"),
                optionalString(body.get("chartType"), "bar"),
                safeConfig(body.get("filterConfig")),
                safeConfig(body.get("groupConfig")),
                safeConfig(body.get("sortConfig")),
                safeConfig(body.get("fieldConfig")),
                booleanValue(body.get("shared")));
        requireReportViewMapper().insert(view);
        writeAudit(tenantId, userId, "report_view.saved", "保存报表视图 " + view.getViewName());
        return viewRow(view);
    }

    /**
     * 更新报表视图，创建人和租户管理员/经理可修改，共享视图不允许普通成员越权改写。
     */
    public Map<String, Object> updateView(Long tenantId, Long actorUserId, String roleCode,
                                          Long viewId, Map<String, Object> body) {
        ReportView existing = requireView(tenantId, viewId);
        requireViewOwnerOrManager(existing, actorUserId, roleCode);
        ReportView updated = new ReportView(existing.getId(), existing.getTenantId(), existing.getUserId(),
                optionalString(body.get("viewName"), existing.getViewName()),
                optionalString(body.get("reportType"), existing.getReportType()),
                optionalString(body.get("chartType"), existing.getChartType()),
                body.containsKey("filterConfig") ? safeConfig(body.get("filterConfig")) : existing.getFilterConfig(),
                body.containsKey("groupConfig") ? safeConfig(body.get("groupConfig")) : existing.getGroupConfig(),
                body.containsKey("sortConfig") ? safeConfig(body.get("sortConfig")) : existing.getSortConfig(),
                body.containsKey("fieldConfig") ? safeConfig(body.get("fieldConfig")) : existing.getFieldConfig(),
                body.containsKey("shared") ? booleanValue(body.get("shared")) : existing.getShared());
        requireReportViewMapper().updateById(updated);
        writeAudit(tenantId, actorUserId, "report_view.updated", "更新报表视图 " + updated.getViewName());
        return viewRow(updated);
    }

    /**
     * 删除报表视图，创建人和租户管理员/经理可删除，共享视图不允许普通成员越权删除。
     */
    public void deleteView(Long tenantId, Long actorUserId, String roleCode, Long viewId) {
        ReportView existing = requireView(tenantId, viewId);
        requireViewOwnerOrManager(existing, actorUserId, roleCode);
        requireReportViewMapper().deleteById(viewId);
        writeAudit(tenantId, actorUserId, "report_view.deleted", "删除报表视图 " + existing.getViewName());
    }

    /**
     * 查询本人报表视图和同租户团队共享视图。
     */
    public List<Map<String, Object>> views(Long tenantId, Long userId) {
        List<ReportView> rows = requireReportViewMapper().selectList(new QueryWrapper<ReportView>()
                .eq("tenant_id", tenantId)
                .orderByDesc("updated_at"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (ReportView view : rows) {
            if (view != null && tenantId.equals(view.getTenantId())
                    && (userId.equals(view.getUserId()) || Boolean.TRUE.equals(view.getShared()))) {
                result.add(viewRow(view));
            }
        }
        return result;
    }

    private Map<String, Object> viewRow(ReportView view) {
        return row("id", view.getId(), "tenantId", view.getTenantId(), "userId", view.getUserId(),
                "viewName", view.getViewName(), "reportType", view.getReportType(),
                "chartType", view.getChartType(), "filterConfig", view.getFilterConfig(),
                "groupConfig", view.getGroupConfig(), "sortConfig", view.getSortConfig(),
                "fieldConfig", view.getFieldConfig(), "shared", Boolean.TRUE.equals(view.getShared()));
    }

    /**
     * 读取并校验报表视图属于当前租户，避免跨租户视图被更新或删除。
     */
    private ReportView requireView(Long tenantId, Long viewId) {
        ReportView view = requireReportViewMapper().selectById(viewId);
        if (view == null || !tenantId.equals(view.getTenantId())) {
            throw new IllegalArgumentException("报表视图不存在");
        }
        return view;
    }

    /**
     * 校验视图修改权限，创建人可维护本人视图，租户管理员和经理可维护团队共享视图。
     */
    private void requireViewOwnerOrManager(ReportView view, Long actorUserId, String roleCode) {
        if (actorUserId != null && actorUserId.equals(view.getUserId())) {
            return;
        }
        if ("tenant_admin".equals(roleCode) || "tenant_manager".equals(roleCode)) {
            return;
        }
        throw new AccessDeniedException("无权修改该报表视图");
    }

    /**
     * 过滤报表结果快照字段，只保留筛选、字段偏好、分组和排序这类可复用配置。
     */
    @SuppressWarnings("unchecked")
    private String safeConfig(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return "{}";
        }
        if (!(value instanceof Map)) {
            return String.valueOf(value).trim();
        }
        Map<String, Object> sanitized = new LinkedHashMap<>((Map<String, Object>) value);
        for (String key : resultSnapshotKeys()) {
            sanitized.remove(key);
        }
        return sanitized.isEmpty() ? "{}" : sanitized.toString();
    }

    /**
     * 报表查询结果字段不得进入保存视图，视图打开时必须按当前登录态实时查询。
     */
    private List<String> resultSnapshotKeys() {
        return Arrays.asList("metricCards", "trendRows", "distributionRows", "detailRows",
                "rows", "records", "content", "storageKey", "token");
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value, null);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value, String fallback) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return fallback;
        }
        return String.valueOf(value).trim();
    }

    private Boolean booleanValue(Object value) {
        return value instanceof Boolean ? (Boolean) value : value != null && "true".equalsIgnoreCase(String.valueOf(value));
    }

    private void writeAudit(Long tenantId, Long userId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, userId, action, detail));
        }
    }

    private ReportViewMapper requireReportViewMapper() {
        ReportViewMapper mapper = reportViewMapperProvider == null ? null : reportViewMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报表视图组件不可用");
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
