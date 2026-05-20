package com.aicode.saas;

import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.SubscriptionExpiryJobMonitor;
import com.aicode.saas.service.SubscriptionExpiryJobRun;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 订阅到期调度观测测试，验证内测排查所需的最近一次运行快照不会泄露敏感信息。
 */
class SubscriptionExpiryJobMonitorTest {

    /**
     * 验证成功执行时记录开始结束时间、处理统计和最近一次运行快照。
     */
    @Test
    void shouldRecordSuccessfulDowngradeRunSummary() {
        SubscriptionExpiryJobMonitor monitor = new SubscriptionExpiryJobMonitor();
        PlanEntitlementService.SubscriptionDowngradeSummary summary =
                new PlanEntitlementService.SubscriptionDowngradeSummary(4, 3, 2, 1, 1);

        PlanEntitlementService.SubscriptionDowngradeSummary result = monitor.observeDowngradeRun(() -> summary);

        SubscriptionExpiryJobRun lastRun = monitor.getLastRun();
        assertSame(summary, result);
        assertNotNull(lastRun);
        assertEquals("SUCCESS", lastRun.getStatus());
        assertNotNull(lastRun.getStartedAt());
        assertNotNull(lastRun.getFinishedAt());
        assertFalse(lastRun.getFinishedAt().isBefore(lastRun.getStartedAt()));
        assertEquals(4, lastRun.getCandidateCount());
        assertEquals(3, lastRun.getProcessedCount());
        assertEquals(2, lastRun.getDowngradedCount());
        assertEquals(1, lastRun.getRepairedCount());
        assertEquals(1, lastRun.getSkippedCount());
        assertEquals(null, lastRun.getErrorType());
        assertEquals(null, lastRun.getErrorSummary());
    }

    /**
     * 验证失败执行会保留失败状态并重新抛出原异常，便于调度器告警和调用方感知失败。
     */
    @Test
    void shouldRecordFailureRunAndRethrowOriginalError() {
        SubscriptionExpiryJobMonitor monitor = new SubscriptionExpiryJobMonitor();
        IllegalStateException error = new IllegalStateException("数据库连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> monitor.observeDowngradeRun(() -> {
                    throw error;
                }));

        SubscriptionExpiryJobRun lastRun = monitor.getLastRun();
        assertSame(error, thrown);
        assertNotNull(lastRun);
        assertEquals("FAILED", lastRun.getStatus());
        assertEquals("IllegalStateException", lastRun.getErrorType());
        assertNotNull(lastRun.getStartedAt());
        assertNotNull(lastRun.getFinishedAt());
        assertFalse(lastRun.getFinishedAt().isBefore(lastRun.getStartedAt()));
        assertEquals(0, lastRun.getCandidateCount());
        assertEquals(0, lastRun.getProcessedCount());
        assertEquals(0, lastRun.getDowngradedCount());
        assertEquals(0, lastRun.getRepairedCount());
        assertEquals(0, lastRun.getSkippedCount());
        assertFalse(lastRun.getErrorSummary().contains("jdbc:mysql"));
        assertFalse(lastRun.getErrorSummary().toLowerCase().contains("password"));
        assertFalse(lastRun.getErrorSummary().toLowerCase().contains("token"));
        assertFalse(lastRun.getErrorSummary().contains("secret"));
        assertTrue(lastRun.getErrorSummary().contains("[REDACTED]"));
    }

    /**
     * 验证错误摘要会截断并移除堆栈类换行，避免审计或前端展示排障信息时泄露过多细节。
     */
    @Test
    void shouldTruncateAndFlattenFailureSummary() {
        SubscriptionExpiryJobMonitor monitor = new SubscriptionExpiryJobMonitor();
        String longMessage = "private_key=VerySensitiveValue987\n"
                + "这是一个很长的调度失败信息，用于模拟数据库驱动或第三方组件抛出的详细错误。"
                + "abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz"
                + "abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz";

        assertThrows(RuntimeException.class, () -> monitor.observeDowngradeRun(() -> {
            throw new RuntimeException(longMessage);
        }));

        SubscriptionExpiryJobRun lastRun = monitor.getLastRun();
        assertNotNull(lastRun.getErrorSummary());
        assertFalse(lastRun.getErrorSummary().contains("private_key"));
        assertFalse(lastRun.getErrorSummary().contains("VerySensitiveValue987"));
        assertFalse(lastRun.getErrorSummary().contains("\n"));
        assertTrue(lastRun.getErrorSummary().length() <= 160);
        assertTrue(lastRun.getErrorSummary().endsWith("..."));
    }
}
