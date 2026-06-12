package com.aicode.saas.security;

/**
 * 统一限流存储接口，为单机内存和多副本集中计数提供一致原子语义。
 */
public interface RateLimitStore {

    /**
     * 在固定窗口内原子增加计数并返回最新值。
     */
    int increment(String hashedKey, long windowSeconds);

    /**
     * 返回当前窗口计数，窗口不存在或过期时返回零。
     */
    int count(String hashedKey);

    /**
     * 清除指定维度计数，登录成功等场景可立即释放旧失败额度。
     */
    void clear(String hashedKey);

    /**
     * 返回当前存储是否跨实例共享，用于生产多副本启动门禁。
     */
    boolean isShared();

    /**
     * 返回活跃计数器数量，仅用于容量测试和安全观测。
     */
    int size();
}
