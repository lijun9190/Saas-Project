package com.aicode.saas;

import com.aicode.saas.security.LoginRateLimitService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 登录限速服务测试，验证失败计数窗口的边界和清理行为。
 */
class LoginRateLimitServiceTest {

    /**
     * 验证读取过期限流状态时会清理旧计数器，后续失败重新从 1 开始累计。
     */
    @Test
    void shouldClearExpiredCounterAtomicallyWhenCheckingLimit() {
        LoginRateLimitService service = new LoginRateLimitService();
        for (int index = 0; index < 5; index++) {
            service.recordFailure("real-user@example.com");
        }
        Object counter = ReflectionTestUtils.getField(service, "counters");
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> counters = (java.util.Map<String, Object>) counter;
        Object snapshot = counters.get("real-user@example.com");
        ReflectionTestUtils.setField(snapshot, "lastFailedAt", LocalDateTime.now().minusMinutes(20));
        ReflectionTestUtils.setField(snapshot, "lockedUntil", LocalDateTime.now().minusMinutes(1));

        Assertions.assertFalse(service.isLimited("real-user@example.com"));
        service.recordFailure("real-user@example.com");

        Assertions.assertEquals(1, service.failureCount("real-user@example.com"));
    }

    /**
     * 验证登录失败计数器达到容量上限后会淘汰旧记录，避免攻击者构造大量账号撑爆内存。
     */
    @Test
    void shouldEvictOldLoginCountersWhenCapacityExceeded() {
        LoginRateLimitService service = new LoginRateLimitService(2);

        service.recordFailure("first@example.com");
        service.recordFailure("second@example.com");
        service.recordFailure("third@example.com");

        Assertions.assertEquals(0, service.failureCount("first@example.com"));
        Assertions.assertEquals(1, service.failureCount("second@example.com"));
        Assertions.assertEquals(1, service.failureCount("third@example.com"));
    }

    /**
     * 验证同一账号并发失败不会丢计数。
     */
    @Test
    void shouldKeepConcurrentFailureCountStableForSameAccount() throws Exception {
        LoginRateLimitService service = new LoginRateLimitService(100);
        ExecutorService executor = Executors.newFixedThreadPool(12);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int index = 0; index < 64; index++) {
                futures.add(executor.submit(() -> service.recordFailure("parallel@example.com")));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        Assertions.assertEquals(64, service.failureCount("parallel@example.com"));
        Assertions.assertTrue(service.isLimited("parallel@example.com"));
    }

    /**
     * 验证并发新账号压力下计数器容量始终有界。
     */
    @Test
    void shouldKeepLoginCounterCapacityBoundedConcurrently() throws Exception {
        LoginRateLimitService service = new LoginRateLimitService(16);
        ExecutorService executor = Executors.newFixedThreadPool(16);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int index = 0; index < 200; index++) {
                final int accountIndex = index;
                futures.add(executor.submit(() -> service.recordFailure("user-" + accountIndex + "@example.com")));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        int retained = 0;
        for (int index = 0; index < 200; index++) {
            if (service.failureCount("user-" + index + "@example.com") > 0) {
                retained++;
            }
        }
        Assertions.assertTrue(retained <= 16);
    }
}
