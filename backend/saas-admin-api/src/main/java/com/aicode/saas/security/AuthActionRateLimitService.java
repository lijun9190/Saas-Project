package com.aicode.saas.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 认证高风险动作限流服务，通过统一存储控制注册、找回和重置请求。
 */
@Service
public class AuthActionRateLimitService {
    private static final int MAX_ATTEMPTS = 5;
    private static final long WINDOW_SECONDS = 15 * 60L;
    private final UnifiedRateLimitService rateLimitService;

    /**
     * 使用默认有界单机存储创建兼容实例。
     */
    public AuthActionRateLimitService() {
        this(100_000);
    }

    /**
     * 使用指定本地容量创建测试实例。
     */
    public AuthActionRateLimitService(int maxCounters) {
        this(new UnifiedRateLimitService(new LocalRateLimitStore(maxCounters)));
    }

    /**
     * 注入统一限流服务，生产数据库模式在所有实例间共享动作额度。
     */
    @Autowired
    public AuthActionRateLimitService(UnifiedRateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    /**
     * 尝试占用一次动作额度，超过阈值时抛出统一业务异常。
     */
    public void checkAllowed(String action, String identity, String ip) {
        String normalizedAction = normalize(action);
        String dimension = normalize(identity);
        if (!isIdentityOnlyAction(normalizedAction)) {
            dimension = dimension + ":" + normalize(ip);
        }
        incrementAndCheck(normalizedAction, dimension);
        if ("register".equals(normalizedAction)) {
            incrementAndCheck(normalizedAction, "[ip]:" + normalize(ip));
        }
    }

    /**
     * 返回当前活跃计数器数量，仅用于容量测试。
     */
    public int counterCount() {
        return rateLimitService.counterCount();
    }

    /**
     * 原子占用单个动作维度额度。
     */
    private void incrementAndCheck(String action, String dimension) {
        int count = rateLimitService.increment("auth-action-" + action, dimension, WINDOW_SECONDS);
        if (count > MAX_ATTEMPTS) {
            throw new RateLimitExceededException("操作过于频繁，请稍后再试");
        }
    }

    /**
     * 密码找回和确认重置按账号共享额度，轮换 IP 不能绕过。
     */
    private boolean isIdentityOnlyAction(String action) {
        return "password-forgot".equals(action) || "password-reset".equals(action);
    }

    /**
     * 归一化动作和身份维度。
     */
    private String normalize(String value) {
        return value == null || value.trim().isEmpty() ? "[empty]" : value.trim().toLowerCase();
    }
}
