package com.aicode.saas.security;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败限流服务，按归一化账号记录短窗口失败次数，降低密码爆破和高频撞库风险。
 */
@Service
public class LoginRateLimitService {
    private static final int MAX_FAILURES = 5;
    private static final int WINDOW_MINUTES = 15;
    private static final int LOCK_MINUTES = 15;
    private final Map<String, LoginFailureCounter> counters = new ConcurrentHashMap<>();

    /**
     * 判断指定账号是否仍处于限流窗口内，过期计数会在读取时自动清理。
     */
    public boolean isLimited(String email) {
        String key = normalizeKey(email);
        LoginFailureCounter counter = counters.get(key);
        if (counter == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        if (counter.lockedUntil != null && counter.lockedUntil.isAfter(now)) {
            return true;
        }
        if (counter.lastFailedAt == null || counter.lastFailedAt.plusMinutes(WINDOW_MINUTES).isBefore(now)) {
            counters.remove(key);
            return false;
        }
        return false;
    }

    /**
     * 记录一次登录失败，达到阈值后设置短期限流窗口。
     */
    public void recordFailure(String email) {
        String key = normalizeKey(email);
        LocalDateTime now = LocalDateTime.now();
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

    /**
     * 登录成功后清空失败计数，避免用户输对密码后仍被旧失败次数阻断。
     */
    public void recordSuccess(String email) {
        counters.remove(normalizeKey(email));
    }

    /**
     * 返回当前失败次数，仅用于测试和后续平台安全观测，不包含账号原文。
     */
    public int failureCount(String email) {
        LoginFailureCounter counter = counters.get(normalizeKey(email));
        return counter == null ? 0 : counter.failureCount;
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
     * 单账号失败计数快照，只保留次数和时间窗口，不保存密码、Token 或请求明细。
     */
    private static class LoginFailureCounter {
        private int failureCount;
        private LocalDateTime lastFailedAt;
        private LocalDateTime lockedUntil;
    }
}
