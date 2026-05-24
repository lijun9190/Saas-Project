package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * 生产健康告警记录服务，将健康快照中的异常状态转换为平台可追踪的脱敏告警记录。
 */
@Service
public class ProductionHealthAlertService {
    private static final int ERROR_SUMMARY_LIMIT = 160;
    private static final Pattern JDBC_URL_PATTERN = Pattern.compile("jdbc:[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern SQL_DETAIL_PATTERN = Pattern.compile(
            "\\b(select|insert|update|delete|drop|truncate)\\b\\s+[^\\r\\n;]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SENSITIVE_PAIR_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key)\\s*=\\s*[^\\s&;]+",
            Pattern.CASE_INSENSITIVE);

    private final AtomicLong idGenerator = new AtomicLong(1L);
    private final Map<String, ProductionHealthAlertRecord> activeAlerts = new ConcurrentHashMap<>();

    /**
     * 根据生产健康快照记录当前异常告警，健康项恢复后移除活跃告警，返回平台可展示的活跃告警列表。
     */
    public List<Map<String, Object>> recordSnapshot(Map<String, Object> database,
                                                    Map<String, Object> subscriptionExpiryJob) {
        recordOrResolve("database", stringValue(database, "status"), stringValue(database, "errorSummary"));
        recordOrResolve("subscriptionExpiryJob", stringValue(subscriptionExpiryJob, "status"),
                stringValue(subscriptionExpiryJob, "errorSummary"));
        return activeAlertRows();
    }

    /**
     * 返回当前活跃告警数量，供后续测试和监控指标使用。
     */
    public int activeAlertCount() {
        return activeAlerts.size();
    }

    /**
     * 只对需要平台介入的异常状态留痕，避免健康正常或未初始化状态反复生成无意义告警。
     */
    private void recordOrResolve(String source, String status, String errorSummary) {
        if (!isAlertStatus(source, status)) {
            activeAlerts.remove(source);
            return;
        }
        String sanitizedSummary = sanitizeSummary(errorSummary);
        ProductionHealthAlertRecord current = activeAlerts.get(source);
        if (current != null && status.equals(current.getStatus())
                && sanitizedSummary.equals(current.getErrorSummary())) {
            return;
        }
        activeAlerts.put(source, new ProductionHealthAlertRecord(
                idGenerator.getAndIncrement(),
                source,
                status,
                severityFor(status),
                sanitizedSummary,
                LocalDateTime.now()));
    }

    /**
     * 判定当前健康项是否需要告警，数据库只对 DOWN 告警，订阅到期任务只对 FAILED 告警。
     */
    private boolean isAlertStatus(String source, String status) {
        if ("database".equals(source)) {
            return "DOWN".equals(status);
        }
        if ("subscriptionExpiryJob".equals(source)) {
            return "FAILED".equals(status);
        }
        return false;
    }

    /**
     * 将活跃告警转换为稳定顺序的 Map，避免向前端暴露内部对象。
     */
    private List<Map<String, Object>> activeAlertRows() {
        List<ProductionHealthAlertRecord> records = new ArrayList<>(activeAlerts.values());
        records.sort(Comparator.comparing(ProductionHealthAlertRecord::getSource));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ProductionHealthAlertRecord record : records) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", record.getId());
            row.put("source", record.getSource());
            row.put("status", record.getStatus());
            row.put("severity", record.getSeverity());
            row.put("errorSummary", record.getErrorSummary());
            row.put("occurredAt", record.getOccurredAt() == null ? null : record.getOccurredAt().toString());
            rows.add(row);
        }
        return rows;
    }

    /**
     * 统一告警级别，后续可按来源和持续时间扩展为更细粒度规则。
     */
    private String severityFor(String status) {
        return "DOWN".equals(status) || "FAILED".equals(status) ? "critical" : "warning";
    }

    /**
     * 从健康快照 Map 中读取字符串字段，缺失字段按空字符串处理，避免告警链路抛出空指针。
     */
    private String stringValue(Map<String, Object> source, String key) {
        if (source == null || source.get(key) == null) {
            return "";
        }
        return String.valueOf(source.get(key));
    }

    /**
     * 告警摘要再次脱敏和截断，确保即使上游摘要处理变化，也不会记录敏感连接或凭证片段。
     */
    private String sanitizeSummary(String summary) {
        String sanitized = summary == null ? "" : summary;
        sanitized = sanitized.replaceAll("[\\r\\n\\t]+", " ");
        sanitized = JDBC_URL_PATTERN.matcher(sanitized).replaceAll("[REDACTED]");
        sanitized = SQL_DETAIL_PATTERN.matcher(sanitized).replaceAll("[REDACTED]");
        sanitized = SENSITIVE_PAIR_PATTERN.matcher(sanitized).replaceAll("[REDACTED]");
        sanitized = sanitized.trim();
        if (sanitized.length() <= ERROR_SUMMARY_LIMIT) {
            return sanitized;
        }
        return sanitized.substring(0, ERROR_SUMMARY_LIMIT - 3) + "...";
    }
}
