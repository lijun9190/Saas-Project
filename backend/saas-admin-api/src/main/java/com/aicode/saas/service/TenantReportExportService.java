package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.support.ConsoleCsvExporter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户报表导出服务，统一生成带口径说明的 CSV 内容并记录租户侧导出审计。
 */
@Service
public class TenantReportExportService {
    private static final int MAX_DETAIL_EXPORT_ROWS = 5000;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final TenantReportExportPermissionService reportExportPermissionService;
    private final TenantReportExportAuditService reportExportAuditService;
    private ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider;

    /**
     * 注入审计 Mapper，报表导出属于敏感读操作，成功导出必须留痕。
     */
    public TenantReportExportService(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(auditLogMapperProvider, null, null);
    }

    /**
     * 注入审计 Mapper 和字段权限服务，明细导出必须先完成后端权限脱敏。
     */
    public TenantReportExportService(ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                     TenantReportExportPermissionService reportExportPermissionService) {
        this(auditLogMapperProvider, reportExportPermissionService, null);
    }

    /**
     * 注入审计 Mapper、字段权限服务和导出审计服务，完整导出链路同时生成文件和任务摘要。
     */
    @Autowired
    public TenantReportExportService(ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                     TenantReportExportPermissionService reportExportPermissionService,
                                     TenantReportExportAuditService reportExportAuditService) {
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.reportExportPermissionService = reportExportPermissionService;
        this.reportExportAuditService = reportExportAuditService;
    }

    /**
     * 注入套餐权益服务，报表导出入口必须由后端校验报表导出功能权益。
     */
    @Autowired(required = false)
    public void setPlanEntitlementServiceProvider(ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 注入正式商用限额守卫，导出入口需要按月导出次数执行结构化拦截。
     */
    @Autowired(required = false)
    public void setCommercialLimitGuardServiceProvider(ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider) {
        this.commercialLimitGuardServiceProvider = commercialLimitGuardServiceProvider;
    }

    /**
     * 导出指定报表的 CSV 包，返回文件名、内容、筛选范围和指标口径供前端下载与展示。
     */
    public Map<String, Object> exportReport(Long tenantId, Long actorUserId, String reportName,
                                            String scopeDescription, String operatorName,
                                            List<String> metricDefinitions, List<String> headers,
                                            List<? extends List<?>> rows) {
        ensureReportExportFeatureEnabled(tenantId);
        assertCommercialExportQuotaAvailable(tenantId);
        String csv = ConsoleCsvExporter.reportCsv(reportName, scopeDescription, operatorName,
                metricDefinitions, headers, rows);
        writeAudit(tenantId, actorUserId, reportName, scopeDescription);
        return row(
                "filename", "tenant-report-" + LocalDate.now() + ".csv",
                "content", csv,
                "scopeDescription", scopeDescription,
                "metricDefinitions", metricDefinitions
        );
    }

    /**
     * 导出报表明细 CSV，先按动作权限清洗字段，再写入包含元数据和明细行的受控文件内容。
     */
    public Map<String, Object> exportDetailReport(Long tenantId, Long actorUserId, String roleCode,
                                                  String reportName, String scopeDescription, String operatorName,
                                                  List<String> metricDefinitions, List<String> requestedFields,
                                                  List<Map<String, Object>> rawRows) {
        ensureReportExportFeatureEnabled(tenantId);
        assertCommercialExportQuotaAvailable(tenantId);
        List<Map<String, Object>> sourceRows = rawRows == null ? new ArrayList<>() : rawRows;
        if (sourceRows.size() > MAX_DETAIL_EXPORT_ROWS) {
            String message = "报表导出明细超过 5000 行，请缩小筛选范围后重试";
            recordFailure(tenantId, actorUserId, reportName, scopeDescription, message);
            throw new IllegalArgumentException(message);
        }
        Map<String, Object> sanitized = reportExportPermissionService.sanitizeRowsForExport(tenantId, actorUserId,
                roleCode, requestedFields, sourceRows);
        List<String> headers = castStringList(sanitized.get("headers"));
        List<Map<String, Object>> sanitizedRows = castRowList(sanitized.get("rows"));
        List<List<Object>> csvRows = new ArrayList<>();
        for (Map<String, Object> row : sanitizedRows) {
            csvRows.add(csvRow(headers, row));
        }
        String csv = ConsoleCsvExporter.reportCsv(reportName, scopeDescription, operatorName,
                metricDefinitions, headers, csvRows);
        Map<String, Object> task = recordSuccess(tenantId, actorUserId, reportName, scopeDescription,
                "tenant-report-" + LocalDate.now() + ".csv", sanitizedRows.size(),
                castStringList(sanitized.get("maskedFields")), csv);
        return row(
                "filename", task.get("filename"),
                "content", csv,
                "scopeDescription", scopeDescription,
                "metricDefinitions", metricDefinitions,
                "count", sanitizedRows.size(),
                "maskedFields", sanitized.get("maskedFields"),
                "taskId", task.get("taskId"),
                "expiresAt", task.get("expiresAt"),
                "downloadStatus", task.get("downloadStatus"),
                "task", task
        );
    }

    /**
     * 校验报表导出功能权益，导出读取明细前先阻断未开通套餐。
     */
    private void ensureReportExportFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider == null
                ? null : planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, CommercialFeatureEntitlements.REPORT_EXPORT);
        }
    }

    /**
     * 校验月度导出次数，导出属于读操作但会产生可下载文件，因此需要受套餐用量保护。
     */
    private void assertCommercialExportQuotaAvailable(Long tenantId) {
        CommercialLimitGuardService limitGuardService = commercialLimitGuardServiceProvider == null
                ? null : commercialLimitGuardServiceProvider.getIfAvailable();
        if (limitGuardService != null) {
            limitGuardService.assertQuotaAvailable(tenantId, "export.run", 1L);
        }
    }

    /**
     * 写入租户报表导出审计，只记录报表名称和筛选范围，不记录导出明细里的敏感字段。
     */
    private void writeAudit(Long tenantId, Long actorUserId, String reportName, String scopeDescription) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, "tenant_report.exported",
                    "导出租户报表：" + reportName + "，范围：" + scopeDescription));
        }
    }

    /**
     * 记录成功导出任务；旧构造路径没有审计服务时沿用原有审计写法保持兼容。
     */
    private Map<String, Object> recordSuccess(Long tenantId, Long actorUserId, String reportName,
                                              String scopeDescription, String filename, int rowCount,
                                              List<String> maskedFields, String content) {
        if (reportExportAuditService != null) {
            return reportExportAuditService.recordSuccess(tenantId, actorUserId, reportName,
                    scopeDescription, filename, rowCount, maskedFields, content);
        }
        writeAudit(tenantId, actorUserId, reportName, scopeDescription);
        return row("status", "success", "reportType", reportName, "scopeDescription", scopeDescription,
                "filename", filename, "rowCount", rowCount, "maskedFields", maskedFields);
    }

    /**
     * 记录失败导出任务；没有审计服务时不影响原始业务异常向外抛出。
     */
    private void recordFailure(Long tenantId, Long actorUserId, String reportName,
                               String scopeDescription, String reason) {
        if (reportExportAuditService != null) {
            reportExportAuditService.recordFailure(tenantId, actorUserId, reportName, scopeDescription, reason);
        }
    }

    /**
     * 按清洗后的表头顺序组装 CSV 行，避免 Map 遍历顺序变化影响导出字段顺序。
     */
    private List<Object> csvRow(List<String> headers, Map<String, Object> row) {
        List<Object> values = new ArrayList<>();
        for (String header : headers) {
            values.add(row == null ? null : row.get(header));
        }
        return values;
    }

    /**
     * 转换权限服务返回的表头列表，调用方异常结构会被视为空表头导出。
     */
    @SuppressWarnings("unchecked")
    private List<String> castStringList(Object value) {
        return value instanceof List ? (List<String>) value : new ArrayList<>();
    }

    /**
     * 转换权限服务返回的明细行列表，调用方异常结构会被视为空明细导出。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> castRowList(Object value) {
        return value instanceof List ? (List<Map<String, Object>>) value : new ArrayList<>();
    }

    /**
     * 构造接口返回 Map，保持轻量服务不引入额外 DTO。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
