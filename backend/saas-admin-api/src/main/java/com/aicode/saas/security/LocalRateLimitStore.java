package com.aicode.saas.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单 JVM 有界限流存储，供本地开发、单机部署和单元测试使用。
 */
@Component
@ConditionalOnProperty(name = "saas.security.rate-limit.mode", havingValue = "local", matchIfMissing = true)
public class LocalRateLimitStore implements RateLimitStore {
    private static final int DEFAULT_MAX_COUNTERS = 100_000;
    private final Map<String, Counter> counters = new LinkedHashMap<>();
    private final int maxCounters;
    private final Clock clock;

    /**
     * 使用默认容量创建单机限流存储。
     */
    public LocalRateLimitStore() {
        this(DEFAULT_MAX_COUNTERS, Clock.systemUTC());
    }

    /**
     * 使用指定容量创建单机限流存储，测试可验证淘汰和并发边界。
     */
    public LocalRateLimitStore(int maxCounters) {
        this(maxCounters, Clock.systemUTC());
    }

    /**
     * 注入时钟创建可验证窗口过期的本地存储。
     */
    public LocalRateLimitStore(int maxCounters, Clock clock) {
        this.maxCounters = Math.max(1, maxCounters);
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    /**
     * 在同步边界内完成窗口刷新、容量控制和计数，避免同 key 并发丢失额度。
     */
    @Override
    public synchronized int increment(String hashedKey, long windowSeconds) {
        Instant now = clock.instant();
        cleanupExpired(now);
        Counter counter = counters.get(hashedKey);
        if (counter == null) {
            ensureCapacity();
            counter = new Counter(now.plusSeconds(windowSeconds));
            counters.put(hashedKey, counter);
        }
        counter.count += 1;
        return counter.count;
    }

    /**
     * 读取当前窗口计数并清理过期记录。
     */
    @Override
    public synchronized int count(String hashedKey) {
        cleanupExpired(clock.instant());
        Counter counter = counters.get(hashedKey);
        return counter == null ? 0 : counter.count;
    }

    /**
     * 清除指定计数维度。
     */
    @Override
    public synchronized void clear(String hashedKey) {
        counters.remove(hashedKey);
    }

    /**
     * 本地存储不跨 JVM 共享。
     */
    @Override
    public boolean isShared() {
        return false;
    }

    /**
     * 返回清理过期窗口后的活跃计数器数量。
     */
    @Override
    public synchronized int size() {
        cleanupExpired(clock.instant());
        return counters.size();
    }

    /**
     * 清理过期窗口，避免攻击者构造大量一次性维度长期占用内存。
     */
    private void cleanupExpired(Instant now) {
        counters.entrySet().removeIf(entry -> !entry.getValue().expiresAt.isAfter(now));
    }

    /**
     * 容量满时淘汰最早过期记录，使单机兜底始终保持有界。
     */
    private void ensureCapacity() {
        if (counters.size() < maxCounters) {
            return;
        }
        String oldestKey = null;
        Instant oldestExpiry = null;
        for (Map.Entry<String, Counter> entry : counters.entrySet()) {
            if (oldestExpiry == null || entry.getValue().expiresAt.isBefore(oldestExpiry)) {
                oldestKey = entry.getKey();
                oldestExpiry = entry.getValue().expiresAt;
            }
        }
        if (oldestKey != null) {
            counters.remove(oldestKey);
        }
    }

    /**
     * 单个固定窗口计数，只保存哈希键对应的次数和过期时间。
     */
    private static class Counter {
        private int count;
        private final Instant expiresAt;

        /**
         * 创建新窗口并记录过期时间。
         */
        private Counter(Instant expiresAt) {
            this.expiresAt = expiresAt;
        }
    }
}
