package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 平台生产健康服务，负责生产健康快照、脱敏审计和健康告警处置。
 */
@Service
public class PlatformProductionHealthService {
    private static final int HEALTH_ERROR_SUMMARY_LIMIT = 160;
    private static final Pattern HEALTH_JDBC_URL_PATTERN = Pattern.compile("jdbc:[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEALTH_SQL_DETAIL_PATTERN = Pattern.compile(
            "\\b(select|insert|update|delete|drop|truncate)\\b\\s+[^\\r\\n;]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HEALTH_SENSITIVE_PAIR_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key)\\s*=\\s*[^\\s&;]+",
            Pattern.CASE_INSENSITIVE);

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final SubscriptionExpiryJobMonitor subscriptionExpiryJobMonitor;
    private final ProductionHealthAlertService productionHealthAlertService;

    /**
     * 注入健康检查所需依赖，健康服务只输出脱敏状态和聚合统计。
     */
    public PlatformProductionHealthService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                           SubscriptionExpiryJobMonitor subscriptionExpiryJobMonitor,
                                           ProductionHealthAlertService productionHealthAlertService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.subscriptionExpiryJobMonitor = subscriptionExpiryJobMonitor;
        this.productionHealthAlertService = productionHealthAlertService;
    }

    /**
     * 查询平台生产健康快照，只返回应用、数据库依赖和订阅到期任务的非敏感状态。
     */
    public Map<String, Object> platformProductionHealth() {
        Map<String, Object> application = row(
                "status", "UP",
                "checkedAt", LocalDateTime.now().toString()
        );
        Map<String, Object> database = databaseHealth();
        Map<String, Object> subscriptionExpiryJob = subscriptionExpiryJobHealth();
        String status = "DOWN".equals(database.get("status")) || "UNKNOWN".equals(database.get("status"))
                || "FAILED".equals(subscriptionExpiryJob.get("status")) ? "DEGRADED" : "UP";
        List<Map<String, Object>> healthAlerts = productionHealthAlertService == null
                ? new ArrayList<>() : productionHealthAlertService.recordSnapshot(database, subscriptionExpiryJob);
        return row(
                "status", status,
                "application", application,
                "database", database,
                "subscriptionExpiryJob", subscriptionExpiryJob,
                "healthAlerts", healthAlerts
        );
    }

    /**
     * 查询平台生产健康快照并记录查看审计，审计只保留聚合状态，避免把底层异常二次写入日志。
     */
    public Map<String, Object> platformProductionHealth(Long actorUserId) {
        Map<String, Object> health = platformProductionHealth();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.health_viewed",
                    "平台查看生产健康检查，" + platformHealthAuditSummary(health));
        }
        return health;
    }

    /**
     * 处理生产健康告警确认或关闭操作，并写入平台级脱敏操作审计。
     */
    public Map<String, Object> platformHandleProductionHealthAlert(Long alertId, String operation, Long actorUserId) {
        if (productionHealthAlertService == null) {
            throw new IllegalStateException("生产健康告警服务不可用");
        }
        String normalizedOperation = normalizeHealthAlertOperation(operation);
        Map<String, Object> alert = productionHealthAlertService.handleAlert(alertId, normalizedOperation);
        writePlatformAuditLog(actorUserId, healthAlertAuditAction(normalizedOperation),
                healthAlertAuditDetail(alert, normalizedOperation));
        return row(
                "alertId", alert.get("id"),
                "operation", normalizedOperation,
                "source", alert.get("source"),
                "status", alert.get("status"),
                "severity", alert.get("severity")
        );
    }

    /**
     * 执行数据库最小只读探针，只验证 Mapper 与数据库链路可用，不返回连接串、SQL 或业务数据。
     */
    private Map<String, Object> databaseHealth() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return row(
                    "status", "UNKNOWN",
                    "checkedAt", LocalDateTime.now().toString(),
                    "errorSummary", "TenantMapper unavailable"
            );
        }
        try {
            tenantMapper.selectCount(new QueryWrapper<Tenant>().last("LIMIT 1"));
            return row(
                    "status", "UP",
                    "checkedAt", LocalDateTime.now().toString(),
                    "errorSummary", null
            );
        } catch (RuntimeException ex) {
            return row(
                    "status", "DOWN",
                    "checkedAt", LocalDateTime.now().toString(),
                    "errorSummary", sanitizeHealthErrorSummary(ex)
            );
        }
    }

    /**
     * 转换订阅到期任务最近运行快照，只暴露批处理统计和脱敏错误摘要。
     */
    private Map<String, Object> subscriptionExpiryJobHealth() {
        if (subscriptionExpiryJobMonitor == null || subscriptionExpiryJobMonitor.getLastRun() == null) {
            return row(
                    "status", "UNKNOWN",
                    "startedAt", null,
                    "finishedAt", null,
                    "candidateCount", 0,
                    "processedCount", 0,
                    "downgradedCount", 0,
                    "repairedCount", 0,
                    "skippedCount", 0,
                    "errorType", null,
                    "errorSummary", null
            );
        }
        SubscriptionExpiryJobRun lastRun = subscriptionExpiryJobMonitor.getLastRun();
        return row(
                "status", lastRun.getStatus(),
                "startedAt", lastRun.getStartedAt() == null ? null : lastRun.getStartedAt().toString(),
                "finishedAt", lastRun.getFinishedAt() == null ? null : lastRun.getFinishedAt().toString(),
                "candidateCount", lastRun.getCandidateCount(),
                "processedCount", lastRun.getProcessedCount(),
                "downgradedCount", lastRun.getDowngradedCount(),
                "repairedCount", lastRun.getRepairedCount(),
                "skippedCount", lastRun.getSkippedCount(),
                "errorType", lastRun.getErrorType(),
                "errorSummary", lastRun.getErrorSummary()
        );
    }

    /**
     * 脱敏健康检查错误摘要，避免生产排障入口泄露数据库地址、密码、Token、密钥或 SQL 明细。
     */
    private String sanitizeHealthErrorSummary(Throwable error) {
        if (error == null) {
            return null;
        }
        String message = error.getMessage();
        String summary = error.getClass().getSimpleName() + ": " + (message == null ? "" : message);
        summary = summary.replaceAll("[\\r\\n\\t]+", " ");
        summary = HEALTH_JDBC_URL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = HEALTH_SQL_DETAIL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = HEALTH_SENSITIVE_PAIR_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = summary.trim();
        if (summary.length() <= HEALTH_ERROR_SUMMARY_LIMIT) {
            return summary;
        }
        return summary.substring(0, HEALTH_ERROR_SUMMARY_LIMIT - 3) + "...";
    }

    /**
     * 规范化健康告警操作类型，只允许确认和关闭。
     */
    private String normalizeHealthAlertOperation(String operation) {
        String normalized = operation == null ? "" : operation.trim().toLowerCase();
        if ("acknowledge".equals(normalized) || "close".equals(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("生产健康告警操作类型不支持");
    }

    /**
     * 将健康告警操作映射为稳定审计动作，便于平台操作历史检索。
     */
    private String healthAlertAuditAction(String operation) {
        return "close".equals(operation) ? "platform.health_alert_closed" : "platform.health_alert_acknowledged";
    }

    /**
     * 生成生产健康告警操作审计摘要，只记录编号、来源、级别、操作和已脱敏摘要。
     */
    private String healthAlertAuditDetail(Map<String, Object> alert, String operation) {
        String actionName = "close".equals(operation) ? "关闭" : "确认";
        return "平台" + actionName + "生产健康告警，alertId=" + alert.get("id")
                + "，source=" + alert.get("source")
                + "，severity=" + alert.get("severity")
                + "，operation=" + operation
                + "，summary=" + alert.get("errorSummary");
    }

    /**
     * 生成生产健康检查审计摘要，仅记录状态枚举和告警数量。
     */
    private String platformHealthAuditSummary(Map<String, Object> health) {
        Map<String, Object> database = mapValue(health.get("database"));
        Map<String, Object> subscriptionExpiryJob = mapValue(health.get("subscriptionExpiryJob"));
        return "status=" + health.get("status")
                + "，databaseStatus=" + database.get("status")
                + "，subscriptionExpiryJobStatus=" + subscriptionExpiryJob.get("status")
                + "，alertCount=" + listSize(health.get("healthAlerts"));
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 将健康快照中的嵌套对象安全转换为 Map，异常结构按空对象处理。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> mapValue(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<>();
    }

    /**
     * 统计健康告警列表数量，非列表结构按 0 处理。
     */
    private int listSize(Object value) {
        return value instanceof List ? ((List<?>) value).size() : 0;
    }

    /**
     * 构造接口返回行，保持旧控制台接口的 Map 响应结构。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
