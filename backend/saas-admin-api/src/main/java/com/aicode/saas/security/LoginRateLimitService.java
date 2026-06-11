package com.aicode.saas.security;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败限流服务，按归一化账号记录短窗口失败次数；当前内存状态仅保证单 JVM 实例内一致。
 */
@Service
public class LoginRateLimitService {
    private static final int MAX_FAILURES = 5;
    private static final int WINDOW_MINUTES = 15;
    private static final int LOCK_MINUTES = 15;
    private static final int DEFAULT_MAX_COUNTERS = 100_000;
    private final Map<String, LoginFailureCounter> counters = new ConcurrentHashMap<>();
    private final int maxCounters;
    private final Object counterLock = new Object();

    /**
     * 使用生产默认容量限制，避免登录失败计数器在攻击流量下无界增长。
     */
    public LoginRateLimitService() {
        this(DEFAULT_MAX_COUNTERS);
    }

    /**
     * 注入计数器容量上限，测试可使用较小容量验证淘汰行为。
     */
    public LoginRateLimitService(int maxCounters) {
        this.maxCounters = Math.max(1, maxCounters);
    }

    /**
     * 判断指定账号是否仍处于限流窗口内，过期计数会在读取时自动清理。
     */
    public boolean isLimited(String email) {
        String key = normalizeKey(email);
        LocalDateTime now = LocalDateTime.now();
        synchronized (counterLock) {
            LoginFailureCounter counter = counters.computeIfPresent(key, (ignored, existing) ->
                    existing.lastFailedAt == null || existing.lastFailedAt.plusMinutes(WINDOW_MINUTES).isBefore(now)
                            ? null : existing);
            return counter != null && counter.lockedUntil != null && counter.lockedUntil.isAfter(now);
        }
    }

    /**
     * 记录一次登录失败，达到阈值后设置短期限流窗口。
     */
    public void recordFailure(String email) {
        String key = normalizeKey(email);
        LocalDateTime now = LocalDateTime.now();
        synchronized (counterLock) {
            ensureCapacityFor(key, now);
            counters.compute(key, (ignored, existing) -> {
                LoginFailureCounter counter = existing;
                if (counter == null || counter.lastFailedAt == null
                        || counter.lastFailedAt.plusMinutes(WINDOW_MINUTES).isBefore(now)) {
                    counter = new LoginFailureCounter();
                }
                counter.failureCount += 1;
                counter.lastFailedAt = now;
                if (counter.failureCount >= MAX_FAILURES) {
                    counter.lockedUntil = now.plusMinutes(LOCK_MINUTES);
                }
                return counter;
            });
        }
    }

    /**
     * 登录成功后清空失败计数，避免用户输对密码后仍被旧失败次数阻断。
     */
    public void recordSuccess(String email) {
        synchronized (counterLock) {
            counters.remove(normalizeKey(email));
        }
    }

    /**
     * 返回当前失败次数，仅用于测试和后续平台安全观测，不包含账号原文。
     */
    public int failureCount(String email) {
        synchronized (counterLock) {
            LoginFailureCounter counter = counters.get(normalizeKey(email));
            return counter == null ? 0 : counter.failureCount;
        }
    }

    /**
     * 归一化限流键，空账号统一进入匿名桶，避免空值绕过服务端限流。
     */
    private String normalizeKey(String email) {
        if (email == null || email.trim().isEmpty()) {
            return "[empty]";
        }
        return email.trim().toLowerCase();
    }

    /**
     * 写入新账号计数前先清理过期记录，容量仍满时淘汰最早失败的记录。
     */
    private void ensureCapacityFor(String key, LocalDateTime now) {
        if (counters.containsKey(key) || counters.size() < maxCounters) {
            return;
        }
        counters.entrySet().removeIf(entry ->
                entry.getValue().lastFailedAt == null
                        || entry.getValue().lastFailedAt.plusMinutes(WINDOW_MINUTES).isBefore(now));
        if (counters.size() < maxCounters) {
            return;
        }
        String oldestKey = null;
        LocalDateTime oldestAt = null;
        for (Map.Entry<String, LoginFailureCounter> entry : counters.entrySet()) {
            LocalDateTime failedAt = entry.getValue().lastFailedAt;
            if (oldestAt == null || (failedAt != null && failedAt.isBefore(oldestAt))) {
                oldestAt = failedAt;
                oldestKey = entry.getKey();
            }
        }
        if (oldestKey != null) {
            counters.remove(oldestKey);
        }
    }

    /**
     * 单账号失败计数快照，只保留次数和时间窗口，不保存密码、Token 或请求明细。
     */
    private static class LoginFailureCounter {
        private int failureCount;
        private LocalDateTime lastFailedAt;
        private LocalDateTime lockedUntil;
    }
}
