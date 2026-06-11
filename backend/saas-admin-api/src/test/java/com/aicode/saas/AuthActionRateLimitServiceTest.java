package com.aicode.saas;

import com.aicode.saas.security.AuthActionRateLimitService;
import com.aicode.saas.security.RateLimitExceededException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 认证动作限速测试，验证公开高风险接口按账号维度限制滥用。
 */
class AuthActionRateLimitServiceTest {

    /**
     * 验证密码找回限速不依赖 IP，攻击者轮换来源地址仍共享同一账号额度。
     */
    @Test
    void shouldRateLimitPasswordRecoveryByIdentityAcrossIps() {
        AuthActionRateLimitService service = new AuthActionRateLimitService();

        for (int index = 0; index < 5; index++) {
            service.checkAllowed("password-forgot", "recover-user@example.com", "203.0.113." + index);
        }

        RateLimitExceededException exception = Assertions.assertThrows(RateLimitExceededException.class,
                () -> service.checkAllowed("password-forgot", "recover-user@example.com", "198.51.100.9"));
        Assertions.assertEquals("操作过于频繁，请稍后再试", exception.getMessage());
    }

    /**
     * 验证不同注册来源仍按 IP 独立限速，避免共享出口误伤大量正常注册用户。
     */
    @Test
    void shouldKeepRegisterRateLimitSeparatedByIp() {
        AuthActionRateLimitService service = new AuthActionRateLimitService();

        for (int index = 0; index < 5; index++) {
            service.checkAllowed("register", "register-user@example.com", "203.0.113.8");
        }

        Assertions.assertDoesNotThrow(
                () -> service.checkAllowed("register", "register-user@example.com", "198.51.100.9"));
    }

    /**
     * 验证公开动作计数器达到容量上限后会淘汰旧记录，避免批量伪造 identity/IP 占满堆内存。
     */
    @Test
    void shouldEvictOldActionCountersWhenCapacityExceeded() {
        AuthActionRateLimitService service = new AuthActionRateLimitService(2);

        service.checkAllowed("register", "first@example.com", "203.0.113.1");
        service.checkAllowed("register", "second@example.com", "203.0.113.2");
        service.checkAllowed("register", "third@example.com", "203.0.113.3");

        Assertions.assertEquals(2, service.counterCount());
    }

    /**
     * 验证注册同时受单 IP 总量限制，攻击者换邮箱也不能无限批量注册。
     */
    @Test
    void shouldRateLimitRegisterByIpAcrossDifferentEmails() {
        AuthActionRateLimitService service = new AuthActionRateLimitService();

        for (int index = 0; index < 5; index++) {
            service.checkAllowed("register", "register-" + index + "@example.com", "203.0.113.8");
        }

        RateLimitExceededException exception = Assertions.assertThrows(RateLimitExceededException.class,
                () -> service.checkAllowed("register", "register-next@example.com", "203.0.113.8"));
        Assertions.assertEquals("操作过于频繁，请稍后再试", exception.getMessage());
    }

    /**
     * 验证同一动作维度并发调用仍严格保留五次额度。
     */
    @Test
    void shouldKeepConcurrentThresholdStableForSameActionKey() throws Exception {
        AuthActionRateLimitService service = new AuthActionRateLimitService(100);
        ExecutorService executor = Executors.newFixedThreadPool(12);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int index = 0; index < 40; index++) {
                futures.add(executor.submit(() -> {
                    try {
                        service.checkAllowed("password-forgot", "parallel@example.com", "203.0.113.1");
                        allowed.incrementAndGet();
                    } catch (RateLimitExceededException ex) {
                        rejected.incrementAndGet();
                    }
                }));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        Assertions.assertEquals(5, allowed.get());
        Assertions.assertEquals(35, rejected.get());
    }

    /**
     * 验证并发新维度压力下公开动作计数器容量保持有界。
     */
    @Test
    void shouldKeepActionCounterCapacityBoundedConcurrently() throws Exception {
        AuthActionRateLimitService service = new AuthActionRateLimitService(16);
        ExecutorService executor = Executors.newFixedThreadPool(16);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int index = 0; index < 200; index++) {
                final int actionIndex = index;
                futures.add(executor.submit(() -> service.checkAllowed(
                        "password-forgot", "user-" + actionIndex + "@example.com", "203.0.113.1")));
            }
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        Assertions.assertTrue(service.counterCount() <= 16);
    }
}
