package com.aicode.saas;

import com.aicode.saas.security.DatabaseRateLimitStore;
import com.aicode.saas.security.LocalRateLimitStore;
import com.aicode.saas.security.RateLimitStore;
import com.aicode.saas.security.UnifiedRateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统一限流服务测试，覆盖窗口过期、集中共享、重启语义和依赖故障策略。
 */
class UnifiedRateLimitServiceTest {

    /**
     * 验证本地窗口过期后同一维度重新从一次计数。
     */
    @Test
    void shouldResetLocalCounterAfterWindowExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-06-13T00:00:00Z"));
        UnifiedRateLimitService service = new UnifiedRateLimitService(new LocalRateLimitStore(10, clock));

        assertEquals(1, service.increment("login", "user@example.com", 60));
        assertEquals(2, service.increment("login", "user@example.com", 60));
        clock.advanceSeconds(61);

        assertEquals(0, service.count("login", "user@example.com"));
        assertEquals(1, service.increment("login", "user@example.com", 60));
    }

    /**
     * 验证两个数据库存储实例共享额度，重新创建服务不会清空有效窗口。
     */
    @Test
    void shouldShareDatabaseCounterAcrossInstancesAndRestarts() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:rate_limit_shared;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE security_rate_limit_counter (counter_key VARCHAR(64) PRIMARY KEY, "
                + "counter_value INT NOT NULL, window_started_at TIMESTAMP NOT NULL, expires_at TIMESTAMP NOT NULL, "
                + "updated_at TIMESTAMP NOT NULL)");
        UnifiedRateLimitService first = new UnifiedRateLimitService(new DatabaseRateLimitStore(jdbc));
        UnifiedRateLimitService second = new UnifiedRateLimitService(new DatabaseRateLimitStore(jdbc));

        assertEquals(1, first.increment("register", "shared-dimension", 300));
        assertEquals(2, second.increment("register", "shared-dimension", 300));
        UnifiedRateLimitService restarted = new UnifiedRateLimitService(new DatabaseRateLimitStore(jdbc));
        assertEquals(2, restarted.count("register", "shared-dimension"));
        assertTrue(restarted.isShared());
    }

    /**
     * 验证两个实例并发增加同一数据库维度时不会丢失计数。
     */
    @Test
    void shouldKeepDatabaseCounterAtomicAcrossConcurrentInstances() throws Exception {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:rate_limit_concurrent;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE security_rate_limit_counter (counter_key VARCHAR(64) PRIMARY KEY, "
                + "counter_value INT NOT NULL, window_started_at TIMESTAMP NOT NULL, expires_at TIMESTAMP NOT NULL, "
                + "updated_at TIMESTAMP NOT NULL)");
        UnifiedRateLimitService first = new UnifiedRateLimitService(new DatabaseRateLimitStore(jdbc));
        UnifiedRateLimitService second = new UnifiedRateLimitService(new DatabaseRateLimitStore(jdbc));
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int index = 0; index < 40; index++) {
                final UnifiedRateLimitService selected = index % 2 == 0 ? first : second;
                futures.add(executor.submit(() -> selected.increment("public-lead", "same-key", 300)));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(40, first.count("public-lead", "same-key"));
    }

    /**
     * 验证集中存储异常时统一失败关闭，不会无限放行高风险入口。
     */
    @Test
    void shouldFailClosedWhenCentralStoreIsUnavailable() {
        RateLimitStore failedStore = new RateLimitStore() {
            public int increment(String key, long windowSeconds) { throw new IllegalStateException("offline"); }
            public int count(String key) { throw new IllegalStateException("offline"); }
            public void clear(String key) { throw new IllegalStateException("offline"); }
            public boolean isShared() { return true; }
            public int size() { return 0; }
        };
        UnifiedRateLimitService service = new UnifiedRateLimitService(failedStore);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.increment("login", "dimension", 60));
        assertEquals("集中限流服务不可用", error.getMessage());
    }

    /**
     * 可推进的测试时钟，用于稳定验证窗口过期。
     */
    private static class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        /**
         * 使用指定时间创建测试时钟。
         */
        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        /**
         * 推进指定秒数。
         */
        private void advanceSeconds(long seconds) {
            current.updateAndGet(value -> value.plusSeconds(seconds));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
