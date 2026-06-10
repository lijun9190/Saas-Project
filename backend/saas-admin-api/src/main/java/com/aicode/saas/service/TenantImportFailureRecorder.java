package com.aicode.saas.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 导入失败记录器，使用独立事务保存脱敏失败状态和审计链路。
 */
@Service
public class TenantImportFailureRecorder {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final Pattern SENSITIVE_VALUE = Pattern.compile(
            "(?i)(password|passwd|token|secret|authorization|api[_-]?key)\\s*[=:]\\s*[^\\s,;]+");
    private final ObjectProvider<TenantImportJobService> importJobServiceProvider;

    /**
     * 注入导入任务服务，失败状态仍复用受控状态机和审计逻辑。
     */
    public TenantImportFailureRecorder(ObjectProvider<TenantImportJobService> importJobServiceProvider) {
        this.importJobServiceProvider = importJobServiceProvider;
    }

    /**
     * 在独立事务中记录导入失败，业务数据事务回滚不会覆盖该状态。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordFailure(Long tenantId, Long actorUserId, String roleCode, Long jobId, Throwable error) {
        Map<String, Object> summary = row("successCount", 0,
                "skipCount", 0,
                "failCount", 1,
                "rowErrors", Collections.singletonList(row("reason", sanitizeError(error))),
                "createdRecords", Collections.emptyList());
        requireImportJobService().markImportResult(tenantId, actorUserId, roleCode, jobId,
                TenantImportJobService.STATUS_IMPORT_FAILED,
                toJson(row("jobId", jobId,
                        "status", TenantImportJobService.STATUS_IMPORT_FAILED,
                        "summary", summary,
                        "createdRecords", Collections.emptyList())));
    }

    /**
     * 脱敏并截断异常摘要，禁止密码、Token 或超长内部细节进入任务结果和审计。
     */
    private String sanitizeError(Throwable error) {
        String message = error == null ? null : error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "导入执行失败";
        }
        String sanitized = SENSITIVE_VALUE.matcher(message.trim()).replaceAll("$1=[REDACTED]");
        return sanitized.length() > 200 ? sanitized.substring(0, 200) : sanitized;
    }

    /**
     * 序列化失败摘要，异常阶段仍需保证落库内容结构完整。
     */
    private String toJson(Map<String, Object> data) {
        try {
            return JSON_MAPPER.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("导入失败摘要序列化失败");
        }
    }

    /**
     * 获取导入任务服务。
     */
    private TenantImportJobService requireImportJobService() {
        TenantImportJobService service = importJobServiceProvider == null
                ? null : importJobServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入任务服务不可用");
        }
        return service;
    }

    /**
     * 构造有序摘要 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
