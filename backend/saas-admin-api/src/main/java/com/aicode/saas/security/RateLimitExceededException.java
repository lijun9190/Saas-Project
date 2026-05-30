package com.aicode.saas.security;

/**
 * 公开认证动作触发限流时抛出的专用异常，便于全局异常处理映射为 HTTP 429。
 */
public class RateLimitExceededException extends RuntimeException {

    /**
     * 使用面向用户的限流提示创建异常，不携带账号、IP 或 Token 等敏感上下文。
     */
    public RateLimitExceededException(String message) {
        super(message);
    }
}
