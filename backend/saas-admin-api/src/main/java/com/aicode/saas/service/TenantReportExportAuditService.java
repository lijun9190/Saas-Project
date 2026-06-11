package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 租户报表导出审计服务，负责生成导出任务摘要并写入不含明细敏感数据的审计日志。
 */
@Service
public class TenantReportExportAuditService {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final List<Map<String, Object>> taskRecords = Collections.synchronizedList(new ArrayList<>());
    private final AtomicLong sequence = new AtomicLong(1L);

    /**
     * 注入审计 Mapper，导出成功和失败都要形成可追踪但脱敏的审计记录。
     */
    @Autowired
    public TenantReportExportAuditService(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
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
     * 记录可下载导出任务，任务内容只保存在服务端任务缓存中，不出现在任务列表摘要里。
     */
    public Map<String, Object> recordSuccess(Long tenantId, Long actorUserId, String reportType,
                                             String scopeDescription, String filename, int rowCount,
                                             List<String> maskedFields, String content) {
        Map<String, Object> task = task("success", reportType, scopeDescription, filename, rowCount,
                tenantId, actorUserId, maskedFields, null, content);
        taskRecords.add(0, task);
        writeAudit(tenantId, actorUserId, "tenant_report.exported",
                "报表类型=" + safe(reportType) + "，范围=" + safe(scopeDescription)
                        + "，文件名=" + safe(filename) + "，行数=" + rowCount
                        + "，脱敏字段=" + joinMaskedFields(maskedFields), "normal");
        return publicTask(task);
    }

    /**
     * 记录导出失败任务，失败原因必须脱敏后再进入返回结构和审计日志。
     */
    public Map<String, Object> recordFailure(Long tenantId, Long actorUserId, String reportType,
                                             String scopeDescription, String reason) {
        String sanitizedReason = sanitizeText(reason);
        Map<String, Object> task = task("failed", reportType, scopeDescription, null, 0,
                tenantId, actorUserId, null, sanitizedReason, null);
        taskRecords.add(0, task);
        writeAudit(tenantId, actorUserId, "tenant_report.export_failed",
                "报表类型=" + safe(reportType) + "，范围=" + safe(scopeDescription)
                        + "，失败原因=" + sanitizedReason, "high");
        return task;
    }

    /**
     * 查询导出任务摘要，管理员查看租户内记录，普通成员只能查看自己的导出记录。
     */
    public List<Map<String, Object>> exportTasks(Long tenantId, Long actorUserId, String roleCode) {
        List<Map<String, Object>> result = new ArrayList<>();
        synchronized (taskRecords) {
            for (Map<String, Object> task : taskRecords) {
                if (!tenantId.equals(task.get("tenantId"))) {
                    continue;
                }
                if (!canViewTenantTasks(roleCode) && !actorUserId.equals(task.get("actorUserId"))) {
                    continue;
                }
                result.add(publicTask(task));
            }
        }
        return result;
    }

    /**
     * 下载导出任务内容，校验任务归属、过期状态和可下载状态后写入下载审计。
     */
    public Map<String, Object> downloadTask(Long tenantId, Long actorUserId, String roleCode, String taskId) {
        synchronized (taskRecords) {
            for (Map<String, Object> task : taskRecords) {
                if (!String.valueOf(task.get("taskId")).equals(taskId)) {
                    continue;
                }
                if (!tenantId.equals(task.get("tenantId"))) {
                    throw new AccessDeniedException("无权下载该导出任务");
                }
                if (!canViewTenantTasks(roleCode) && !actorUserId.equals(task.get("actorUserId"))) {
                    throw new AccessDeniedException("无权下载该导出任务");
                }
                if (!"success".equals(task.get("status")) || task.get("content") == null) {
                    throw new IllegalStateException("导出任务暂不可下载");
                }
                if (isExpired(task)) {
                    task.put("downloadStatus", "expired");
                    task.put("expired", true);
                    throw new IllegalStateException("导出任务已过期，请重新导出");
                }
                String downloadedAt = LocalDateTime.now().toString();
                task.put("downloadedAt", downloadedAt);
                task.put("downloadStatus", "downloaded");
                writeAudit(tenantId, actorUserId, "tenant_report.export_downloaded",
                        "下载导出任务 taskId=" + safe(taskId) + "，文件名=" + safe(String.valueOf(task.get("filename"))),
                        "normal", "report_export");
                return row("taskId", task.get("taskId"),
                        "filename", task.get("filename"),
                        "content", task.get("content"),
                        "downloadStatus", task.get("downloadStatus"),
                        "downloadedAt", downloadedAt,
                        "expiresAt", task.get("expiresAt"));
            }
        }
        throw new IllegalArgumentException("导出任务不存在");
    }

    /**
     * 测试辅助方法，用于验证过期任务不能继续下载，生产代码不会主动调用。
     */
    public void expireTaskForTest(String taskId) {
        synchronized (taskRecords) {
            for (Map<String, Object> task : taskRecords) {
                if (String.valueOf(task.get("taskId")).equals(taskId)) {
                    task.put("expiresAt", LocalDateTime.now().minusSeconds(1).toString());
                    task.put("expired", true);
                    return;
                }
            }
        }
    }

    /**
     * 查询平台健康检查可用的最近导出失败摘要，只返回状态和时间，不暴露租户、操作者、文件名或失败原文。
     */
    public Map<String, Object> recentFailedTaskForPlatform() {
        synchronized (taskRecords) {
            for (Map<String, Object> task : taskRecords) {
                if (!"failed".equals(task.get("status"))) {
                    continue;
                }
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("status", task.get("status"));
                summary.put("createdAt", task.get("createdAt"));
                return summary;
            }
        }
        return null;
    }

    /**
     * 写入审计日志，缺少 Mapper 的单测或降级场景只返回任务记录不抛出额外异常。
     */
    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail, String riskLevel) {
        writeAudit(tenantId, actorUserId, action, detail, riskLevel, "report");
    }

    /**
     * 写入指定对象类型的审计日志，下载动作需要和报表浏览对象区分，便于安全检索。
     */
    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail,
                            String riskLevel, String objectType) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            AuditLog log = new AuditLog(null, tenantId, actorUserId, action, sanitizeText(detail));
            log.markObject(objectType, null, riskLevel);
            mapper.insert(log);
        }
    }

    /**
     * 构造导出任务摘要，摘要不包含导出明细原文。
     */
    private Map<String, Object> task(String status, String reportType, String scopeDescription, String filename,
                                     int rowCount, Long tenantId, Long actorUserId, List<String> maskedFields,
                                     String errorMessage, String content) {
        Map<String, Object> task = new LinkedHashMap<>();
        String createdAt = LocalDateTime.now().toString();
        String taskId = "report-export-" + tenantId + "-" + sequence.getAndIncrement();
        task.put("tenantId", tenantId);
        task.put("actorUserId", actorUserId);
        task.put("taskId", taskId);
        task.put("reportType", reportType);
        task.put("scopeDescription", sanitizeText(scopeDescription));
        task.put("status", status);
        task.put("filename", filename);
        task.put("rowCount", rowCount);
        task.put("maskedFields", maskedFields);
        task.put("errorMessage", errorMessage);
        task.put("createdAt", createdAt);
        task.put("expiresAt", LocalDateTime.parse(createdAt).plusDays(7).toString());
        task.put("downloadStatus", "success".equals(status) ? "ready" : "unavailable");
        task.put("downloadedAt", null);
        task.put("expired", false);
        task.put("content", content);
        return task;
    }

    /**
     * 判断是否可查看租户内所有导出任务，第一版仅开放给租户管理员和租户经理。
     */
    private boolean canViewTenantTasks(String roleCode) {
        return "tenant_admin".equals(roleCode) || "tenant_manager".equals(roleCode)
                || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    private boolean isExpired(Map<String, Object> task) {
        Object expiresAt = task.get("expiresAt");
        return expiresAt != null && LocalDateTime.parse(String.valueOf(expiresAt)).isBefore(LocalDateTime.now());
    }

    private Map<String, Object> publicTask(Map<String, Object> task) {
        Map<String, Object> data = new LinkedHashMap<>(task);
        data.remove("content");
        if (isExpired(task)) {
            data.put("expired", true);
            data.put("downloadStatus", "expired");
        }
        return data;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 脱敏自由文本，避免失败原因或范围摘要意外带入联系方式、密钥、storageKey 或本地路径。
     */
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

    /**
     * 拼接脱敏字段摘要，空列表使用 none 便于审计检索。
     */
    private String joinMaskedFields(List<String> maskedFields) {
        return maskedFields == null || maskedFields.isEmpty() ? "none" : String.join("|", maskedFields);
    }

    /**
     * 对摘要字段做通用脱敏和空值兜底。
     */
    private String safe(String value) {
        return sanitizeText(value);
    }
}
