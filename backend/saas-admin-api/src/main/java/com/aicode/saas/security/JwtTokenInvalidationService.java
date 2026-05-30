package com.aicode.saas.security;

import com.aicode.saas.module.security.mapper.JwtInvalidatedTokenMapper;
import com.aicode.saas.module.security.model.JwtInvalidatedToken;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JWT 失效登记服务，只保存令牌不可逆摘要和过期时间，用于登出后服务端拒绝旧 Token。
 */
@Service
public class JwtTokenInvalidationService {
    private static final Logger log = LoggerFactory.getLogger(JwtTokenInvalidationService.class);
    private static final int DEFAULT_MAX_INVALIDATED_TOKENS = 100_000;
    private final Map<String, Instant> invalidatedTokenHashes = new ConcurrentHashMap<>();
    private final ObjectProvider<JwtInvalidatedTokenMapper> tokenMapperProvider;
    private final int maxInvalidatedTokens;

    /**
     * 提供旧测试和手动构造场景的入口，未传入 Mapper 时仅使用进程内存兜底。
     */
    public JwtTokenInvalidationService() {
        this(null, DEFAULT_MAX_INVALIDATED_TOKENS);
    }

    /**
     * 注入可选持久化 Mapper，真实数据库可用时失效状态跨服务重启保留，纯单测场景回退内存表。
     */
    @Autowired
    public JwtTokenInvalidationService(ObjectProvider<JwtInvalidatedTokenMapper> tokenMapperProvider) {
        this(tokenMapperProvider, DEFAULT_MAX_INVALIDATED_TOKENS);
    }

    /**
     * 注入 Mapper 和内存兜底容量，避免无数据库场景下失效摘要无界增长。
     */
    public JwtTokenInvalidationService(ObjectProvider<JwtInvalidatedTokenMapper> tokenMapperProvider,
                                       int maxInvalidatedTokens) {
        this.tokenMapperProvider = tokenMapperProvider;
        this.maxInvalidatedTokens = Math.max(1, maxInvalidatedTokens);
    }

    /**
     * 登记已退出登录的令牌摘要，过期时间之后自动清理，避免长期保留无效会话记录。
     */
    public void invalidate(String token, Date expiresAt) {
        if (token == null || token.trim().isEmpty() || expiresAt == null) {
            return;
        }
        String tokenHash = hashToken(token);
        LocalDateTime expiresAtTime = LocalDateTime.ofInstant(expiresAt.toInstant(), ZoneId.systemDefault());
        JwtInvalidatedTokenMapper mapper = tokenMapper();
        if (mapper != null) {
            try {
                cleanupExpiredEntries(mapper);
                // 同一 Token 重复登出时覆盖原摘要记录，数据库仍只保存不可逆摘要。
                mapper.deleteById(tokenHash);
                mapper.insert(new JwtInvalidatedToken(tokenHash, expiresAtTime));
                return;
            } catch (DataAccessException ex) {
                log.warn("JWT 失效状态持久化不可用，已回退到内存黑名单: errorType={}",
                        ex.getClass().getSimpleName());
            }
        }
        invalidateInMemory(tokenHash, expiresAt.toInstant());
    }

    /**
     * 判断令牌是否已被登出失效，请求热路径只做点查，避免同步执行数据库清理写操作。
     */
    public boolean isInvalidated(String token) {
        if (token == null || token.trim().isEmpty()) {
            return false;
        }
        String tokenHash = hashToken(token);
        JwtInvalidatedTokenMapper mapper = tokenMapper();
        if (mapper != null) {
            try {
                JwtInvalidatedToken record = mapper.selectById(tokenHash);
                return record != null && record.getExpiresAt().isAfter(LocalDateTime.now());
            } catch (DataAccessException ex) {
                log.warn("JWT 失效状态查询不可用，已回退到内存黑名单: errorType={}",
                        ex.getClass().getSimpleName());
            }
        }
        return isInvalidatedInMemory(tokenHash);
    }

    /**
     * 返回当前失效令牌摘要数量，仅用于测试和后续安全观测，不包含 Token 原文。
     */
    public int invalidatedTokenCount() {
        JwtInvalidatedTokenMapper mapper = tokenMapper();
        if (mapper != null) {
            cleanupExpiredEntries(mapper);
            return Math.toIntExact(mapper.selectCount(new QueryWrapper<JwtInvalidatedToken>()));
        }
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
     * 写入新失效摘要前确保内存兜底表不超过容量，容量仍满时淘汰最早过期的摘要。
     */
    private void ensureMemoryCapacity(String tokenHash) {
        if (invalidatedTokenHashes.containsKey(tokenHash)
                || invalidatedTokenHashes.size() < maxInvalidatedTokens) {
            return;
        }
        String earliestKey = null;
        Instant earliestExpiresAt = null;
        for (Map.Entry<String, Instant> entry : invalidatedTokenHashes.entrySet()) {
            if (earliestExpiresAt == null || entry.getValue().isBefore(earliestExpiresAt)) {
                earliestExpiresAt = entry.getValue();
                earliestKey = entry.getKey();
            }
        }
        if (earliestKey != null) {
            invalidatedTokenHashes.remove(earliestKey);
        }
    }

    /**
     * 在持久化表缺失或数据库临时不可用时写入内存黑名单，保证登出语义在当前进程内仍然生效。
     */
    private void invalidateInMemory(String tokenHash, Instant expiresAt) {
        cleanupExpiredEntries();
        ensureMemoryCapacity(tokenHash);
        invalidatedTokenHashes.put(tokenHash, expiresAt);
    }

    /**
     * 查询内存黑名单并顺手清理过期摘要，数据库不可用时认证热路径仍可继续工作。
     */
    private boolean isInvalidatedInMemory(String tokenHash) {
        Instant expiresAt = invalidatedTokenHashes.get(tokenHash);
        if (expiresAt == null) {
            return false;
        }
        if (!expiresAt.isAfter(Instant.now())) {
            invalidatedTokenHashes.remove(tokenHash);
            return false;
        }
        return true;
    }

    /**
     * 清理数据库中过期的失效摘要，避免黑名单表随登出次数长期膨胀。
     */
    private void cleanupExpiredEntries(JwtInvalidatedTokenMapper mapper) {
        mapper.delete(new QueryWrapper<JwtInvalidatedToken>().le("expires_at", LocalDateTime.now()));
    }

    /**
     * 获取持久化 Mapper，未启用 MyBatis 的单元测试环境允许继续使用内存实现。
     */
    private JwtInvalidatedTokenMapper tokenMapper() {
        return tokenMapperProvider == null ? null : tokenMapperProvider.getIfAvailable();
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
