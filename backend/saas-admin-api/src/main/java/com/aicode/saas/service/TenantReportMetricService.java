package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportMetricMapper;
import com.aicode.saas.module.crm.model.ReportMetric;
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
 * 租户自定义报表指标服务，负责指标白名单校验和配置保存。
 */
@Service
public class TenantReportMetricService {
    private final ObjectProvider<ReportMetricMapper> reportMetricMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入指标配置依赖，指标字段必须通过服务端白名单。
     */
    @Autowired
    public TenantReportMetricService(ObjectProvider<ReportMetricMapper> reportMetricMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.reportMetricMapperProvider = reportMetricMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 保存自定义指标，禁止任意 SQL 字段进入计算配置。
     */
    public Map<String, Object> saveMetric(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String objectType = normalizeObjectType(body.get("objectType"));
        String calcType = normalizeCalcType(body.get("calcType"));
        String fieldCode = normalizeFieldCode(objectType, body.get("fieldCode"));
        ReportMetric metric = new ReportMetric(null, tenantId,
                requiredString(body.get("metricName"), "指标名称不能为空"),
                objectType, calcType, fieldCode, optionalString(body.get("filterConfig"), "{}"));
        requireReportMetricMapper().insert(metric);
        writeAudit(tenantId, actorUserId, "report_metric.saved", "保存报表指标 " + metric.getMetricName());
        return metricRow(metric);
    }

    /**
     * 查询当前租户自定义指标，可按对象类型过滤。
     */
    public List<Map<String, Object>> metrics(Long tenantId, String objectType) {
        String normalizedObjectType = objectType == null || objectType.trim().isEmpty() ? null : normalizeObjectType(objectType);
        QueryWrapper<ReportMetric> query = new QueryWrapper<ReportMetric>().eq("tenant_id", tenantId);
        if (normalizedObjectType != null) {
            query.eq("object_type", normalizedObjectType);
        }
        List<ReportMetric> rows = requireReportMetricMapper().selectList(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (ReportMetric metric : rows) {
            if (metric != null && tenantId.equals(metric.getTenantId())
                    && (normalizedObjectType == null || normalizedObjectType.equals(metric.getObjectType()))) {
                result.add(metricRow(metric));
            }
        }
        return result;
    }

    private String normalizeObjectType(Object value) {
        String objectType = requiredString(value, "指标对象不能为空");
        if (Arrays.asList("lead", "customer", "opportunity", "contract", "ticket").contains(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("指标对象不支持");
    }

    private String normalizeCalcType(Object value) {
        String calcType = requiredString(value, "计算类型不能为空");
        if (Arrays.asList("count", "sum", "avg", "conversion_rate").contains(calcType)) {
            return calcType;
        }
        throw new IllegalArgumentException("计算类型不支持");
    }

    private String normalizeFieldCode(String objectType, Object value) {
        String fieldCode = requiredString(value, "指标字段不能为空");
        List<String> allowed = allowedFields(objectType);
        if (!allowed.contains(fieldCode)) {
            throw new IllegalArgumentException("指标字段不在白名单内");
        }
        return fieldCode;
    }

    private List<String> allowedFields(String objectType) {
        if ("contract".equals(objectType)) {
            return Arrays.asList("id", "amountCent", "contractStatus");
        }
        if ("opportunity".equals(objectType)) {
            return Arrays.asList("id", "amountCent", "stage", "status");
        }
        if ("ticket".equals(objectType)) {
            return Arrays.asList("id", "ticketStatus", "priority");
        }
        return Arrays.asList("id", "source", "priority", "lifecycleStage");
    }

    private Map<String, Object> metricRow(ReportMetric metric) {
        return row("id", metric.getId(), "tenantId", metric.getTenantId(), "metricName", metric.getMetricName(),
                "objectType", metric.getObjectType(), "calcType", metric.getCalcType(),
                "fieldCode", metric.getFieldCode(), "filterConfig", metric.getFilterConfig());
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

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private ReportMetricMapper requireReportMetricMapper() {
        ReportMetricMapper mapper = reportMetricMapperProvider == null ? null : reportMetricMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报表指标组件不可用");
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
