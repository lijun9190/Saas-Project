package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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
     * 保存报表视图，筛选、分组和排序配置仅作为 JSON 配置保存。
     */
    public Map<String, Object> saveView(Long tenantId, Long userId, Map<String, Object> body) {
        ReportView view = new ReportView(null, tenantId, userId,
                requiredString(body.get("viewName"), "视图名称不能为空"),
                optionalString(body.get("reportType"), "sales"),
                optionalString(body.get("chartType"), "bar"),
                optionalString(body.get("filterConfig"), "{}"),
                optionalString(body.get("groupConfig"), "{}"),
                optionalString(body.get("sortConfig"), "{}"),
                booleanValue(body.get("shared")));
        requireReportViewMapper().insert(view);
        writeAudit(tenantId, userId, "report_view.saved", "保存报表视图 " + view.getViewName());
        return viewRow(view);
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
                "shared", Boolean.TRUE.equals(view.getShared()));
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
