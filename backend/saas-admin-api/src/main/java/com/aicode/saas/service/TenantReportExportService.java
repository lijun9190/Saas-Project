package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.support.ConsoleCsvExporter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户报表导出服务，统一生成带口径说明的 CSV 内容并记录租户侧导出审计。
 */
@Service
public class TenantReportExportService {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入审计 Mapper，报表导出属于敏感读操作，成功导出必须留痕。
     */
    @Autowired
    public TenantReportExportService(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 导出指定报表的 CSV 包，返回文件名、内容、筛选范围和指标口径供前端下载与展示。
     */
    public Map<String, Object> exportReport(Long tenantId, Long actorUserId, String reportName,
                                            String scopeDescription, String operatorName,
                                            List<String> metricDefinitions, List<String> headers,
                                            List<? extends List<?>> rows) {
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
