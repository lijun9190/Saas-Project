package com.aicode.saas;

import com.aicode.saas.security.LoginRateLimitService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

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
}
