package com.aicode.saas.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 登录失败限流服务，通过统一存储按归一化账号共享短窗口失败次数。
 */
@Service
public class LoginRateLimitService {
    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_SECONDS = 15 * 60L;
    private final UnifiedRateLimitService rateLimitService;

    /**
     * 使用默认有界单机存储创建兼容实例，Spring 运行时使用统一存储构造器。
     */
    public LoginRateLimitService() {
        this(100_000);
    }

    /**
     * 使用指定本地容量创建测试实例。
     */
    public LoginRateLimitService(int maxCounters) {
        this(new UnifiedRateLimitService(new LocalRateLimitStore(maxCounters)));
    }

    /**
     * 注入统一限流服务，生产数据库模式可在多副本间共享登录失败额度。
     */
    @Autowired
    public LoginRateLimitService(UnifiedRateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    /**
     * 判断指定账号是否达到登录失败阈值。
     */
    public boolean isLimited(String email) {
        return rateLimitService.count("login-failure", normalizeKey(email)) >= MAX_FAILURES;
    }

    /**
     * 记录一次登录失败。
     */
    public void recordFailure(String email) {
        rateLimitService.increment("login-failure", normalizeKey(email), WINDOW_SECONDS);
    }

    /**
     * 登录成功后清空所有实例共享的失败计数。
     */
    public void recordSuccess(String email) {
        rateLimitService.clear("login-failure", normalizeKey(email));
    }

    /**
     * 返回当前失败次数，仅用于测试和安全观测。
     */
    public int failureCount(String email) {
        return rateLimitService.count("login-failure", normalizeKey(email));
    }

    /**
     * 归一化账号维度，空账号统一进入匿名桶。
     */
    private String normalizeKey(String email) {
        return email == null || email.trim().isEmpty() ? "[empty]" : email.trim().toLowerCase();
    }
}
