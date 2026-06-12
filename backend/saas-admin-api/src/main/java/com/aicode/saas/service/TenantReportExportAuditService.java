package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.BackgroundTaskMapper;
import com.aicode.saas.module.crm.model.BackgroundTask;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 租户报表导出审计服务，负责持久化导出结果并写入不含明细敏感数据的审计日志。
 */
@Service
public class TenantReportExportAuditService {
    private static final String TASK_TYPE = "report_export";
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<BackgroundTaskMapper> taskMapperProvider;
    private final BackgroundTaskService backgroundTaskService;

    /**
     * 注入审计和统一任务组件，导出结果不再依赖 JVM 内存保存。
     */
    @Autowired
    public TenantReportExportAuditService(ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                          ObjectProvider<BackgroundTaskMapper> taskMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.taskMapperProvider = taskMapperProvider;
        this.backgroundTaskService = new BackgroundTaskService(taskMapperProvider);
    }

    /**
     * 记录导出成功任务，只保存报表类型、范围、文件名、行数和脱敏字段摘要。
     */
    public Map<String, Object> recordSuccess(Long tenantId, Long actorUserId, String reportType,
                                             String scopeDescription, String filename, int rowCount,
                                             List<String> maskedFields) {
        return recordSuccess(tenantId, actorUserId, reportType, scopeDescription, filename, rowCount,
                maskedFields, null);
    }

    /**
     * 持久化可下载导出任务，未过期内容在服务重启后仍可查询和下载。
     */
    public Map<String, Object> recordSuccess(Long tenantId, Long actorUserId, String reportType,
                                             String scopeDescription, String filename, int rowCount,
                                             List<String> maskedFields, String content) {
        String summary = summaryJson(reportType, scopeDescription, rowCount, maskedFields, null);
        BackgroundTask task = backgroundTaskService.recordSuccess(tenantId, actorUserId, TASK_TYPE,
                "export-" + UUID.randomUUID(), summary, content, filename, LocalDateTime.now().plusDays(7));
        writeAudit(tenantId, actorUserId, "tenant_report.exported",
                "报表类型=" + safe(reportType) + "，范围=" + safe(scopeDescription)
                        + "，文件名=" + safe(filename) + "，行数=" + rowCount
                        + "，脱敏字段=" + joinMaskedFields(maskedFields), "normal");
        return publicTask(task);
    }

    /**
     * 记录导出失败任务，失败原因脱敏后同时写入任务表和审计日志。
     */
    public Map<String, Object> recordFailure(Long tenantId, Long actorUserId, String reportType,
                                             String scopeDescription, String reason) {
        String sanitizedReason = sanitizeText(reason);
        BackgroundTask task = backgroundTaskService.recordFailure(tenantId, actorUserId, TASK_TYPE,
                "export-" + UUID.randomUUID(),
                summaryJson(reportType, scopeDescription, 0, null, sanitizedReason),
                LocalDateTime.now().plusDays(7));
        writeAudit(tenantId, actorUserId, "tenant_report.export_failed",
                "报表类型=" + safe(reportType) + "，范围=" + safe(scopeDescription)
                        + "，失败原因=" + sanitizedReason, "high");
        return publicTask(task);
    }

    /**
     * 查询导出任务摘要，管理员查看租户内记录，普通成员只能查看自己的导出记录。
     */
    public List<Map<String, Object>> exportTasks(Long tenantId, Long actorUserId, String roleCode) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (BackgroundTask task : backgroundTaskService.list(tenantId, actorUserId, roleCode, TASK_TYPE)) {
            result.add(publicTask(task));
        }
        return result;
    }

    /**
     * 下载导出任务内容，校验任务归属、操作者范围、状态和过期时间后写入审计。
     */
    public Map<String, Object> downloadTask(Long tenantId, Long actorUserId, String roleCode, String taskId) {
        BackgroundTask task = backgroundTaskService.requireTask(tenantId, taskId);
        if (!canViewTenantTasks(roleCode) && !actorUserId.equals(task.getActorUserId())) {
            throw new AccessDeniedException("无权下载该导出任务");
        }
        if (!"success".equals(task.getStatus()) || task.getResultContent() == null) {
            throw new IllegalStateException("导出任务暂不可下载");
        }
        if (isExpired(task)) {
            throw new IllegalStateException("导出任务已过期，请重新导出");
        }
        writeAudit(tenantId, actorUserId, "tenant_report.export_downloaded",
                "下载导出任务 taskId=" + safe(taskId) + "，文件名=" + safe(task.getFilename()),
                "normal", "report_export");
        return row("taskId", task.getTaskId(), "filename", task.getFilename(),
                "content", task.getResultContent(), "downloadStatus", "downloaded",
                "downloadedAt", LocalDateTime.now().toString(), "expiresAt", task.getExpiresAt());
    }

    /**
     * 测试辅助方法，将指定任务过期时间调整到当前时间之前。
     */
    public void expireTaskForTest(String taskId) {
        requireTaskMapper().update(null, new UpdateWrapper<BackgroundTask>()
                .eq("task_id", taskId).set("expires_at", LocalDateTime.now().minusSeconds(1)));
    }

    /**
     * 查询平台健康检查可用的最近导出失败摘要，不返回租户和失败原文。
     */
    public Map<String, Object> recentFailedTaskForPlatform() {
        BackgroundTaskMapper mapper = taskMapperProvider == null ? null : taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            return null;
        }
        BackgroundTask task = mapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<BackgroundTask>()
                        .eq("task_type", TASK_TYPE).eq("status", "failed")
                        .orderByDesc("created_at").last("LIMIT 1"));
        return task == null ? null : row("status", task.getStatus(), "createdAt", task.getCreatedAt());
    }

    private Map<String, Object> publicTask(BackgroundTask task) {
        Map<String, String> summary = parseSummary(task.getResultSummary() == null
                ? task.getFailureSummary() : task.getResultSummary());
        boolean expired = isExpired(task);
        return row("tenantId", task.getTenantId(), "actorUserId", task.getActorUserId(),
                "taskId", task.getTaskId(), "reportType", summary.get("reportType"),
                "scopeDescription", summary.get("scopeDescription"), "status", task.getStatus(),
                "filename", task.getFilename(), "rowCount", number(summary.get("rowCount")),
                "maskedFields", summary.get("maskedFields"), "errorMessage", summary.get("errorMessage"),
                "createdAt", task.getCreatedAt(), "expiresAt", task.getExpiresAt(),
                "downloadStatus", expired ? "expired" : "success".equals(task.getStatus()) ? "ready" : "unavailable",
                "downloadedAt", null, "expired", expired);
    }

    private String summaryJson(String reportType, String scopeDescription, int rowCount,
                               List<String> maskedFields, String errorMessage) {
        return "reportType=" + safe(reportType) + "\nscopeDescription=" + safe(scopeDescription)
                + "\nrowCount=" + rowCount + "\nmaskedFields=" + joinMaskedFields(maskedFields)
                + "\nerrorMessage=" + safe(errorMessage);
    }

    private Map<String, String> parseSummary(String summary) {
        Map<String, String> result = new LinkedHashMap<>();
        if (summary == null) {
            return result;
        }
        for (String line : summary.split("\\n")) {
            int separator = line.indexOf('=');
            if (separator > 0) {
                result.put(line.substring(0, separator), line.substring(separator + 1));
            }
        }
        return result;
    }

    private int number(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private boolean isExpired(BackgroundTask task) {
        return task.getExpiresAt() != null && task.getExpiresAt().isBefore(LocalDateTime.now());
    }

    private boolean canViewTenantTasks(String roleCode) {
        return "tenant_admin".equals(roleCode) || "tenant_manager".equals(roleCode)
                || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail, String riskLevel) {
        writeAudit(tenantId, actorUserId, action, detail, riskLevel, "report");
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail,
                            String riskLevel, String objectType) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            AuditLog log = new AuditLog(null, tenantId, actorUserId, action, sanitizeText(detail));
            log.markObject(objectType, null, riskLevel);
            mapper.insert(log);
        }
    }

    private BackgroundTaskMapper requireTaskMapper() {
        BackgroundTaskMapper mapper = taskMapperProvider == null ? null : taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("后台任务持久化组件不可用");
        }
        return mapper;
    }

    private String sanitizeText(String value) {
        if (value == null) {
            return "";
        }
        String text = value;
        text = text.replaceAll("[A-Za-z]:\\\\[^，,\\s]+", "[本地路径已脱敏]");
        text = text.replaceAll("(?i)storageKey\\s*=\\s*[^，,\\s]+", "storageKey=[已脱敏]");
        text = text.replaceAll("(?i)(token|apiKey|secret|privateKey|password)\\s*=\\s*[^，,\\s]+", "$1=[已脱敏]");
        text = text.replaceAll("1[3-9]\\d{9}", "[手机号已脱敏]");
        text = text.replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[邮箱已脱敏]");
        return text;
    }

    private String joinMaskedFields(List<String> maskedFields) {
        return maskedFields == null || maskedFields.isEmpty() ? "none" : String.join("|", maskedFields);
    }

    private String safe(String value) {
        return sanitizeText(value);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
