package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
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
        String reportType = optionalString(body.get("reportType"), "sales");
        String shareScope = shareScopeValue(body.get("shareScope"), body.get("shared"));
        Boolean defaultView = booleanValue(body.get("defaultView"));
        ReportView view = new ReportView(null, tenantId, userId,
                requiredString(body.get("viewName"), "视图名称不能为空"),
                reportType,
                optionalString(body.get("chartType"), "bar"),
                safeConfig(body.get("filterConfig")),
                safeConfig(body.get("groupConfig")),
                safeConfig(body.get("sortConfig")),
                safeConfig(body.get("fieldConfig")),
                safeConfig(body.get("dimensionConfig")),
                safeConfig(body.get("metricConfig")),
                safeConfig(body.get("columnConfig")),
                shareScope,
                defaultView,
                optionalLong(body.get("copiedFromViewId")),
                sharedValue(shareScope));
        ReportViewMapper mapper = requireReportViewMapper();
        clearPreviousDefaultView(mapper, tenantId, userId, reportType, null, defaultView);
        mapper.insert(view);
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
        String reportType = optionalString(body.get("reportType"), existing.getReportType());
        String shareScope = body.containsKey("shareScope") || body.containsKey("shared")
                ? shareScopeValue(body.get("shareScope"), body.get("shared"))
                : optionalString(existing.getShareScope(), Boolean.TRUE.equals(existing.getShared()) ? "team" : "private");
        Boolean defaultView = body.containsKey("defaultView")
                ? booleanValue(body.get("defaultView"))
                : Boolean.TRUE.equals(existing.getDefaultView());
        ReportView updated = new ReportView(existing.getId(), existing.getTenantId(), existing.getUserId(),
                optionalString(body.get("viewName"), existing.getViewName()),
                reportType,
                optionalString(body.get("chartType"), existing.getChartType()),
                body.containsKey("filterConfig") ? safeConfig(body.get("filterConfig")) : existing.getFilterConfig(),
                body.containsKey("groupConfig") ? safeConfig(body.get("groupConfig")) : existing.getGroupConfig(),
                body.containsKey("sortConfig") ? safeConfig(body.get("sortConfig")) : existing.getSortConfig(),
                body.containsKey("fieldConfig") ? safeConfig(body.get("fieldConfig")) : existing.getFieldConfig(),
                body.containsKey("dimensionConfig") ? safeConfig(body.get("dimensionConfig")) : existing.getDimensionConfig(),
                body.containsKey("metricConfig") ? safeConfig(body.get("metricConfig")) : existing.getMetricConfig(),
                body.containsKey("columnConfig") ? safeConfig(body.get("columnConfig")) : existing.getColumnConfig(),
                shareScope,
                defaultView,
                body.containsKey("copiedFromViewId") ? optionalLong(body.get("copiedFromViewId")) : existing.getCopiedFromViewId(),
                sharedValue(shareScope));
        ReportViewMapper mapper = requireReportViewMapper();
        clearPreviousDefaultView(mapper, tenantId, existing.getUserId(), reportType, existing.getId(), defaultView);
        mapper.updateById(updated);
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
     * 加载报表视图详情，只允许读取本人视图、共享视图或管理角色可维护的视图。
     */
    public Map<String, Object> viewDetail(Long tenantId, Long actorUserId, String roleCode, Long viewId) {
        ReportView existing = requireView(tenantId, viewId);
        requireViewVisible(existing, actorUserId, roleCode);
        return viewRow(existing);
    }

    /**
     * 将指定视图设为默认视图，并清理同一用户同一报表类型下的旧默认。
     */
    public Map<String, Object> setDefaultView(Long tenantId, Long actorUserId, String roleCode, Long viewId) {
        ReportView existing = requireView(tenantId, viewId);
        requireViewOwnerOrManager(existing, actorUserId, roleCode);
        ReportView updated = copyOf(existing, existing.getId(), existing.getViewName(), existing.getUserId(),
                normalizedShareScope(existing), true, existing.getCopiedFromViewId());
        ReportViewMapper mapper = requireReportViewMapper();
        clearPreviousDefaultView(mapper, tenantId, existing.getUserId(), existing.getReportType(), existing.getId(), true);
        mapper.updateById(updated);
        writeAudit(tenantId, actorUserId, "report_view.defaulted", "设为默认报表视图 " + updated.getViewName());
        return viewRow(updated);
    }

    /**
     * 复制可见报表视图给当前用户，复制配置但不复制默认状态和报表结果。
     */
    public Map<String, Object> copyView(Long tenantId, Long actorUserId, String roleCode,
                                        Long viewId, Map<String, Object> body) {
        ReportView source = requireView(tenantId, viewId);
        requireViewVisible(source, actorUserId, roleCode);
        String copyName = optionalString(body == null ? null : body.get("viewName"), source.getViewName() + " 副本");
        String shareScope = shareScopeValue(body == null ? null : body.get("shareScope"), body == null ? null : body.get("shared"));
        ReportView copied = copyOf(source, null, copyName, actorUserId, shareScope, false, source.getId());
        ReportViewMapper mapper = requireReportViewMapper();
        mapper.insert(copied);
        writeAudit(tenantId, actorUserId, "report_view.copied", "复制报表视图 " + source.getViewName());
        return viewRow(copied);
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
                "fieldConfig", view.getFieldConfig(), "dimensionConfig", view.getDimensionConfig(),
                "metricConfig", view.getMetricConfig(), "columnConfig", view.getColumnConfig(),
                "shareScope", view.getShareScope(), "defaultView", Boolean.TRUE.equals(view.getDefaultView()),
                "copiedFromViewId", view.getCopiedFromViewId(), "shared", Boolean.TRUE.equals(view.getShared()));
    }

    /**
     * 复制视图主体字段，确保新增视图归属和共享范围由当前动作重新决定。
     */
    private ReportView copyOf(ReportView source, Long id, String viewName, Long userId, String shareScope,
                              Boolean defaultView, Long copiedFromViewId) {
        return new ReportView(id, source.getTenantId(), userId,
                viewName,
                source.getReportType(),
                source.getChartType(),
                source.getFilterConfig(),
                source.getGroupConfig(),
                source.getSortConfig(),
                source.getFieldConfig(),
                source.getDimensionConfig(),
                source.getMetricConfig(),
                source.getColumnConfig(),
                shareScope,
                defaultView,
                copiedFromViewId,
                sharedValue(shareScope));
    }

    /**
     * 同一租户、用户和报表类型只允许一个默认视图，设新默认前先清理旧默认。
     */
    private void clearPreviousDefaultView(ReportViewMapper mapper, Long tenantId, Long userId, String reportType,
                                          Long currentViewId, Boolean defaultView) {
        if (!Boolean.TRUE.equals(defaultView)) {
            return;
        }
        ReportView cleared = new ReportView();
        cleared.setDefaultView(false);
        UpdateWrapper<ReportView> wrapper = new UpdateWrapper<ReportView>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId)
                .eq("report_type", reportType)
                .eq("default_view", true);
        if (currentViewId != null) {
            wrapper.ne("id", currentViewId);
        }
        mapper.update(cleared, wrapper);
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
     * 校验视图读取范围，私有视图只对创建人和管理角色可见，共享视图对同租户成员可见。
     */
    private void requireViewVisible(ReportView view, Long actorUserId, String roleCode) {
        if (actorUserId != null && actorUserId.equals(view.getUserId())) {
            return;
        }
        if (Boolean.TRUE.equals(view.getShared()) || !"private".equals(normalizedShareScope(view))) {
            return;
        }
        if ("tenant_admin".equals(roleCode) || "tenant_manager".equals(roleCode)) {
            return;
        }
        throw new AccessDeniedException("无权读取该报表视图");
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

    /**
     * 解析共享范围，新字段优先，旧 shared 布尔值仅作为兼容入口。
     */
    private String shareScopeValue(Object shareScope, Object shared) {
        String scope = optionalString(shareScope, null);
        if ("team".equals(scope) || "tenant".equals(scope)) {
            return scope;
        }
        if ("private".equals(scope)) {
            return "private";
        }
        return booleanValue(shared) ? "team" : "private";
    }

    /**
     * 根据共享范围同步旧 shared 字段，兼容仍依赖布尔共享标记的查询逻辑。
     */
    private Boolean sharedValue(String shareScope) {
        return !"private".equals(shareScope);
    }

    /**
     * 兼容旧数据，缺失共享范围时按 shared 布尔值推断。
     */
    private String normalizedShareScope(ReportView view) {
        return optionalString(view.getShareScope(), Boolean.TRUE.equals(view.getShared()) ? "team" : "private");
    }

    /**
     * 读取可选长整型字段，用于记录复制来源视图 ID。
     */
    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value).trim());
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
