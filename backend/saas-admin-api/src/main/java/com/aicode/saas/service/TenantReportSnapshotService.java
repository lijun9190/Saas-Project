package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportSnapshotMapper;
import com.aicode.saas.module.crm.model.ReportSnapshot;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户报表快照服务，负责固化经营复盘所需的筛选条件和指标结果。
 */
@Service
public class TenantReportSnapshotService {
    private final ObjectProvider<ReportSnapshotMapper> reportSnapshotMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入快照和审计依赖，快照生成动作必须可追溯。
     */
    @Autowired
    public TenantReportSnapshotService(ObjectProvider<ReportSnapshotMapper> reportSnapshotMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.reportSnapshotMapperProvider = reportSnapshotMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 创建报表快照，指标结果按调用时内容固定保存。
     */
    public Map<String, Object> createSnapshot(Long tenantId, Long actorUserId, Map<String, Object> body) {
        ReportSnapshot snapshot = new ReportSnapshot(null, tenantId, actorUserId,
                required(body.get("snapshotName"), "快照名称不能为空"),
                optional(body.get("reportType"), "sales"),
                optional(body.get("filterConfig"), "{}"),
                optional(body.get("metricResultJson"), "{}"));
        requireSnapshotMapper().insert(snapshot);
        writeAudit(tenantId, actorUserId, "report_snapshot.created", "生成报表快照 " + snapshot.getSnapshotName());
        return row("id", snapshot.getId(), "tenantId", snapshot.getTenantId(), "snapshotName", snapshot.getSnapshotName(),
                "reportType", snapshot.getReportType(), "filterConfig", snapshot.getFilterConfig(),
                "metricResultJson", snapshot.getMetricResultJson(), "generatedAt", snapshot.getGeneratedAt());
    }

    private ReportSnapshotMapper requireSnapshotMapper() {
        ReportSnapshotMapper mapper = reportSnapshotMapperProvider == null ? null : reportSnapshotMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报表快照组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private String required(Object value, String message) {
        String text = optional(value, null);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optional(Object value, String fallback) {
        return value == null || String.valueOf(value).trim().isEmpty() ? fallback : String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
