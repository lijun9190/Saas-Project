package com.aicode.saas.security;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JWT 失效登记服务，只保存令牌不可逆摘要和过期时间，用于登出后服务端拒绝旧 Token。
 */
@Service
public class JwtTokenInvalidationService {
    private final Map<String, Instant> invalidatedTokenHashes = new ConcurrentHashMap<>();

    /**
     * 登记已退出登录的令牌摘要，过期时间之后自动清理，避免长期保留无效会话记录。
     */
    public void invalidate(String token, Date expiresAt) {
        if (token == null || token.trim().isEmpty() || expiresAt == null) {
            return;
        }
        invalidatedTokenHashes.put(hashToken(token), expiresAt.toInstant());
        cleanupExpiredEntries();
    }

    /**
     * 判断令牌是否已被登出失效，读取时顺带清理过期摘要。
     */
    public boolean isInvalidated(String token) {
        if (token == null || token.trim().isEmpty()) {
            return false;
        }
        cleanupExpiredEntries();
        Instant expiresAt = invalidatedTokenHashes.get(hashToken(token));
        return expiresAt != null && expiresAt.isAfter(Instant.now());
    }

    /**
     * 返回当前失效令牌摘要数量，仅用于测试和后续安全观测，不包含 Token 原文。
     */
    public int invalidatedTokenCount() {
        cleanupExpiredEntries();
        return invalidatedTokenHashes.size();
    }

    /**
     * 清理已过期摘要，避免内存中的失效列表无限增长。
     */
    private void cleanupExpiredEntries() {
        Instant now = Instant.now();
        invalidatedTokenHashes.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
    }

    /**
     * 生成不可逆 Token 摘要，失效列表不保存 Token 原文，避免内存或调试信息泄露凭证。
     */
    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte item : hash) {
                builder.append(String.format("%02x", item & 0xff));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            // JDK 必须提供 SHA-256；若运行环境异常，直接暴露配置问题而不是保存 Token 原文。
            throw new IllegalStateException("Token 摘要算法不可用", ex);
        }
    }
}
