package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportSnapshotMapper;
import com.aicode.saas.module.crm.model.ReportSnapshot;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户报表快照服务，负责固化经营复盘所需的筛选条件和指标结果。
 */
@Service
public class TenantReportSnapshotService {
    private final ObjectProvider<ReportSnapshotMapper> reportSnapshotMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private BackgroundTaskService backgroundTaskService;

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
     * 注入统一后台任务服务，计划快照和手工快照共享任务状态口径。
     */
    @Autowired(required = false)
    public void setBackgroundTaskService(BackgroundTaskService backgroundTaskService) {
        this.backgroundTaskService = backgroundTaskService;
    }

    /**
     * 创建报表快照，指标结果按调用时内容固定保存。
     */
    public Map<String, Object> createSnapshot(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String periodType = periodType(body.get("periodType"));
        String periodKey = optional(body.get("periodKey"), "");
        String metricCode = optional(body.get("metricCode"), optional(body.get("reportType"), "manual"));
        String calcVersion = optional(body.get("calcVersion"), "p2-v1");
        String snapshotStatus = snapshotStatus(body.get("snapshotStatus"));
        String generationType = generationType(body.get("generationType"));
        ReportSnapshot snapshot = new ReportSnapshot(null, tenantId, actorUserId,
                required(body.get("snapshotName"), "快照名称不能为空"),
                optional(body.get("reportType"), "sales"),
                safeConfig(body.get("filterConfig")),
                safeMetricResult(body.get("metricResultJson")),
                periodType,
                periodKey,
                metricCode,
                calcVersion,
                snapshotStatus,
                generationType,
                sanitizeText(optional(body.get("safeSummary"), null)));
        requireSnapshotMapper().insert(snapshot);
        if (backgroundTaskService != null) {
            backgroundTaskService.recordSuccess(tenantId, actorUserId, "report_snapshot",
                    "snapshot-" + snapshot.getId(), "快照已生成：" + sanitizeText(snapshot.getSnapshotName()),
                    null, null, null);
        }
        writeAudit(tenantId, actorUserId, "report_snapshot.created", "生成报表快照 " + snapshot.getSnapshotName());
        return snapshotRow(snapshot, true);
    }

    /**
     * 查询当前租户快照摘要列表，列表不返回指标结果原文。
     */
    public List<Map<String, Object>> snapshots(Long tenantId, Map<String, Object> params) {
        Map<String, Object> input = params == null ? new LinkedHashMap<String, Object>() : params;
        List<ReportSnapshot> rows = requireSnapshotMapper().selectList(new QueryWrapper<ReportSnapshot>()
                .eq("tenant_id", tenantId)
                .orderByDesc("generated_at"));
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (ReportSnapshot snapshot : rows) {
            if (snapshot != null && tenantId.equals(snapshot.getTenantId()) && matchesSnapshotFilter(snapshot, input)) {
                result.add(snapshotRow(snapshot, false));
            }
        }
        return result;
    }

    private Map<String, Object> snapshotRow(ReportSnapshot snapshot, boolean includeResult) {
        Map<String, Object> row = row("id", snapshot.getId(), "tenantId", snapshot.getTenantId(), "snapshotName", snapshot.getSnapshotName(),
                "reportType", snapshot.getReportType(), "filterConfig", snapshot.getFilterConfig(),
                "periodType", snapshot.getPeriodType(), "periodKey", snapshot.getPeriodKey(),
                "metricCode", snapshot.getMetricCode(), "calcVersion", snapshot.getCalcVersion(),
                "snapshotStatus", snapshot.getSnapshotStatus(), "generationType", snapshot.getGenerationType(),
                "safeSummary", snapshot.getSafeSummary(), "generatedAt", snapshot.getGeneratedAt());
        if (includeResult) {
            row.put("metricResultJson", snapshot.getMetricResultJson());
        }
        return row;
    }

    /**
     * 判断快照摘要是否命中当前列表筛选，筛选字段均来自服务端白名单。
     */
    private boolean matchesSnapshotFilter(ReportSnapshot snapshot, Map<String, Object> params) {
        return matches(snapshot.getPeriodType(), params.get("periodType"))
                && matches(snapshot.getPeriodKey(), params.get("periodKey"))
                && matches(snapshot.getMetricCode(), params.get("metricCode"))
                && matches(snapshot.getReportType(), params.get("reportType"))
                && matches(snapshot.getSnapshotStatus(), params.get("snapshotStatus"));
    }

    private boolean matches(String actual, Object expected) {
        String text = optional(expected, null);
        return text == null || text.equals(actual);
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

    /**
     * 过滤筛选配置中的报表结果字段，快照筛选只保存查询口径。
     */
    @SuppressWarnings("unchecked")
    private String safeConfig(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return "{}";
        }
        if (!(value instanceof Map)) {
            return sanitizeText(String.valueOf(value).trim());
        }
        Map<String, Object> sanitized = new LinkedHashMap<>((Map<String, Object>) value);
        for (String key : resultSnapshotKeys()) {
            sanitized.remove(key);
        }
        return sanitized.isEmpty() ? "{}" : sanitizeText(sanitized.toString());
    }

    /**
     * 指标结果只允许保存 JSON 文本摘要，移除明显的明细行字段，避免快照变成明细仓库。
     */
    private String safeMetricResult(Object value) {
        String text = optional(value, "{}");
        for (String key : resultSnapshotKeys()) {
            text = text.replaceAll("(?i),?\\s*\\\"" + key + "\\\"\\s*:\\s*\\[[^\\]]*\\]", "");
            text = text.replaceAll("(?i),?\\s*\\\"" + key + "\\\"\\s*:\\s*\\\"[^\\\"]*\\\"", "");
        }
        return sanitizeText(text);
    }

    private List<String> resultSnapshotKeys() {
        return Arrays.asList("detailRows", "rows", "records", "content", "storageKey", "token");
    }

    /**
     * 对快照自由文本做统一脱敏，避免摘要、筛选或指标 JSON 携带凭证、路径或联系方式。
     */
    private String sanitizeText(String value) {
        if (value == null) {
            return null;
        }
        String text = value;
        text = text.replaceAll("[A-Za-z]:\\\\[^，,\\s\\}\"]+", "[本地路径已脱敏]");
        text = text.replaceAll("(?i)storageKey\\s*=\\s*[^，,\\s\\}\"]+", "storageKey=[已脱敏]");
        text = text.replaceAll("(?i)\\\"storageKey\\\"\\s*:\\s*\\\"[^\\\"]*\\\"", "\"storageKey\":\"[已脱敏]\"");
        text = text.replaceAll("(?i)(token|apiKey|secret|privateKey|password)\\s*=\\s*[^，,\\s\\}\"]+", "$1=[已脱敏]");
        text = text.replaceAll("(?i)\\\"(token|apiKey|secret|privateKey|password)\\\"\\s*:\\s*\\\"[^\\\"]*\\\"", "\"$1\":\"[已脱敏]\"");
        text = text.replaceAll("1[3-9]\\d{9}", "[手机号已脱敏]");
        text = text.replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[邮箱已脱敏]");
        return text;
    }

    private String periodType(Object value) {
        String periodType = optional(value, "month");
        if (Arrays.asList("day", "week", "month").contains(periodType)) {
            return periodType;
        }
        throw new IllegalArgumentException("快照周期类型不支持");
    }

    private String snapshotStatus(Object value) {
        String status = optional(value, "generated");
        if ("generated".equals(status) || "failed".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("快照状态不支持");
    }

    private String generationType(Object value) {
        String generationType = optional(value, "manual");
        if ("manual".equals(generationType) || "scheduled".equals(generationType)) {
            return generationType;
        }
        throw new IllegalArgumentException("快照生成方式不支持");
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
