package com.aicode.saas.security;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 认证高风险动作限流服务，用于公开接口短窗口控制；多副本部署需迁移到集中限流设施。
 */
@Service
public class AuthActionRateLimitService {
    private static final int MAX_ATTEMPTS = 5;
    private static final int WINDOW_MINUTES = 15;
    private static final int DEFAULT_MAX_COUNTERS = 100_000;
    private static final int CLEANUP_INTERVAL_CALLS = 256;
    private final Map<String, ActionCounter> counters = new ConcurrentHashMap<>();
    private final AtomicInteger cleanupTicker = new AtomicInteger();
    private final int maxCounters;
    private final Object counterLock = new Object();

    /**
     * 使用生产默认容量限制，避免公开认证动作被大量伪造维度撑爆内存。
     */
    public AuthActionRateLimitService() {
        this(DEFAULT_MAX_COUNTERS);
    }

    /**
     * 注入计数器容量上限，测试可使用较小容量验证淘汰行为。
     */
    public AuthActionRateLimitService(int maxCounters) {
        this.maxCounters = Math.max(1, maxCounters);
    }

    /**
     * 尝试占用一次动作额度，超过短窗口阈值时直接抛出业务异常。
     */
    public void checkAllowed(String action, String identity, String ip) {
        cleanupExpiredCountersIfDue();
        String normalizedAction = normalize(action);
        String key = normalizedAction + ":" + normalize(identity);
        if (!isIdentityOnlyAction(normalizedAction)) {
            key = key + ":" + normalize(ip);
        }
        incrementAndCheck(key);
        if ("register".equals(normalizedAction)) {
            // 注册额外按 IP 总量限流，避免攻击者轮换邮箱绕过 email+IP 组合维度。
            incrementAndCheck(normalizedAction + ":[ip]:" + normalize(ip));
        }
    }

    /**
     * 返回当前计数器数量，仅用于测试容量淘汰行为，不包含账号、IP 或请求明细。
     */
    public int counterCount() {
        synchronized (counterLock) {
            cleanupExpiredCounters();
            return counters.size();
        }
    }

    /**
     * 对单个动作维度占用一次额度，超出短窗口阈值时抛出统一业务错误。
     */
    private void incrementAndCheck(String key) {
        LocalDateTime now = LocalDateTime.now();
        synchronized (counterLock) {
            ensureCapacityFor(key, now);
            ActionCounter counter = counters.compute(key, (ignored, existing) -> {
                ActionCounter current = existing;
                if (current == null || current.firstAttemptAt.plusMinutes(WINDOW_MINUTES).isBefore(now)) {
                    current = new ActionCounter(now);
                }
                current.attemptCount += 1;
                return current;
            });
            if (counter.attemptCount > MAX_ATTEMPTS) {
                throw new RateLimitExceededException("操作过于频繁，请稍后再试");
            }
        }
    }

    /**
     * 密码找回和确认重置必须按账号维度限流，避免攻击者轮换 IP 获得新配额。
     */
    private boolean isIdentityOnlyAction(String action) {
        return "password-forgot".equals(action) || "password-reset".equals(action);
    }

    /**
     * 惰性清理过期窗口，防止攻击者构造大量 identity/IP 组合造成计数器无界增长。
     */
    private void cleanupExpiredCountersIfDue() {
        if (cleanupTicker.incrementAndGet() % CLEANUP_INTERVAL_CALLS != 0) {
            return;
        }
        synchronized (counterLock) {
            cleanupExpiredCounters();
        }
    }

    /**
     * 执行一次过期窗口清理，测试统计和容量兜底场景可直接复用。
     */
    private void cleanupExpiredCounters() {
        LocalDateTime now = LocalDateTime.now();
        counters.entrySet().removeIf(entry ->
                entry.getValue().firstAttemptAt.plusMinutes(WINDOW_MINUTES).isBefore(now));
    }

    /**
     * 写入新动作维度前先清理过期记录，容量仍满时淘汰最早窗口记录。
     */
    private void ensureCapacityFor(String key, LocalDateTime now) {
        if (counters.containsKey(key) || counters.size() < maxCounters) {
            return;
        }
        counters.entrySet().removeIf(entry ->
                entry.getValue().firstAttemptAt.plusMinutes(WINDOW_MINUTES).isBefore(now));
        if (counters.size() < maxCounters) {
            return;
        }
        String oldestKey = null;
        LocalDateTime oldestAt = null;
        for (Map.Entry<String, ActionCounter> entry : counters.entrySet()) {
            LocalDateTime firstAttemptAt = entry.getValue().firstAttemptAt;
            if (oldestAt == null || firstAttemptAt.isBefore(oldestAt)) {
                oldestAt = firstAttemptAt;
                oldestKey = entry.getKey();
            }
        }
        if (oldestKey != null) {
            counters.remove(oldestKey);
        }
    }

    /**
     * 归一化限流维度，空值统一进入匿名桶，避免缺失字段绕过限流。
     */
    private String normalize(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "[empty]";
        }
        return value.trim().toLowerCase();
    }

    /**
     * 单个公开动作在短窗口内的调用计数，只保存次数和起始时间，不保存密码或 Token。
     */
    private static class ActionCounter {
        private final LocalDateTime firstAttemptAt;
        private int attemptCount;

        private ActionCounter(LocalDateTime firstAttemptAt) {
            this.firstAttemptAt = firstAttemptAt;
        }
    }
}
