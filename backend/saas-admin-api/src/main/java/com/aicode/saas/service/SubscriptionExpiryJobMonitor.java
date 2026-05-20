package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 订阅到期降级任务观测服务，记录最近一次调度运行状态和脱敏失败摘要。
 */
@Service
public class SubscriptionExpiryJobMonitor {
    private static final int ERROR_SUMMARY_LIMIT = 160;
    private static final Pattern JDBC_URL_PATTERN = Pattern.compile("jdbc:[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern SENSITIVE_PAIR_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key)\\s*=\\s*[^\\s&;]+",
            Pattern.CASE_INSENSITIVE);
    private volatile SubscriptionExpiryJobRun lastRun;

    /**
     * 包裹订阅到期降级执行过程，成功时记录处理统计，失败时记录脱敏错误摘要并继续抛出原异常。
     */
    public PlanEntitlementService.SubscriptionDowngradeSummary observeDowngradeRun(
            Supplier<PlanEntitlementService.SubscriptionDowngradeSummary> runner) {
        LocalDateTime startedAt = LocalDateTime.now();
        try {
            PlanEntitlementService.SubscriptionDowngradeSummary summary = runner.get();
            recordSuccess(startedAt, LocalDateTime.now(), summary);
            return summary;
        } catch (RuntimeException error) {
            recordFailure(startedAt, LocalDateTime.now(), error);
            throw error;
        } catch (Error error) {
            recordFailure(startedAt, LocalDateTime.now(), error);
            throw error;
        }
    }

    /**
     * 返回最近一次任务运行快照，调度入口和平台排障入口可读取该快照判断真实执行结果。
     */
    public SubscriptionExpiryJobRun getLastRun() {
        return lastRun;
    }

    /**
     * 记录成功运行结果，只保留批处理统计，不保存任何租户明细或订阅明细。
     */
    private void recordSuccess(LocalDateTime startedAt,
                               LocalDateTime finishedAt,
                               PlanEntitlementService.SubscriptionDowngradeSummary summary) {
        lastRun = new SubscriptionExpiryJobRun(
                "SUCCESS",
                startedAt,
                finishedAt,
                summary == null ? 0 : summary.getCandidateCount(),
                summary == null ? 0 : summary.getProcessedCount(),
                summary == null ? 0 : summary.getDowngradedCount(),
                summary == null ? 0 : summary.getRepairedCount(),
                summary == null ? 0 : summary.getSkippedCount(),
                null,
                null);
    }

    /**
     * 记录失败运行结果，错误摘要会脱敏和截断，避免暴露数据库连接、密码、Token、密钥或完整堆栈。
     */
    private void recordFailure(LocalDateTime startedAt, LocalDateTime finishedAt, Throwable error) {
        lastRun = new SubscriptionExpiryJobRun(
                "FAILED",
                startedAt,
                finishedAt,
                0,
                0,
                0,
                0,
                0,
                error == null ? null : error.getClass().getSimpleName(),
                sanitizeErrorSummary(error));
    }

    /**
     * 生成失败摘要时只取异常类型和消息，并对常见敏感片段做统一脱敏与长度限制。
     */
    private String sanitizeErrorSummary(Throwable error) {
        if (error == null) {
            return null;
        }
        String message = error.getMessage();
        String summary = error.getClass().getSimpleName() + ": " + (message == null ? "" : message);
        summary = summary.replaceAll("[\\r\\n\\t]+", " ");
        summary = JDBC_URL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = SENSITIVE_PAIR_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = summary.trim();
        if (summary.length() <= ERROR_SUMMARY_LIMIT) {
            return summary;
        }
        return summary.substring(0, ERROR_SUMMARY_LIMIT - 3) + "...";
    }
}
