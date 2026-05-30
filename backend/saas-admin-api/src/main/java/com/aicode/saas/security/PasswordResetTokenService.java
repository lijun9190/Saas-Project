package com.aicode.saas.security;

import com.aicode.saas.module.security.mapper.PasswordResetTokenMapper;
import com.aicode.saas.module.security.model.PasswordResetToken;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 密码重置令牌服务，生成一次性短期令牌并仅保存不可逆摘要。
 */
@Service
public class PasswordResetTokenService {
    private static final int TOKEN_BYTES = 32;
    private static final int EXPIRE_MINUTES = 15;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, PasswordResetTokenRecord> records = new ConcurrentHashMap<>();
    private final ObjectProvider<PasswordResetTokenMapper> tokenMapperProvider;

    /**
     * 提供旧测试和手动构造场景的入口，未传入 Mapper 时仅使用进程内存兜底。
     */
    public PasswordResetTokenService() {
        this(null);
    }

    /**
     * 注入可选持久化 Mapper，真实数据库可用时重置令牌跨服务重启保留，纯单测场景回退内存表。
     */
    @Autowired
    public PasswordResetTokenService(ObjectProvider<PasswordResetTokenMapper> tokenMapperProvider) {
        this.tokenMapperProvider = tokenMapperProvider;
    }

    /**
     * 为指定租户账号生成一次性重置令牌，调用方负责通过安全渠道交付原文令牌。
     */
    public String createToken(String email, Long userId, Long tenantId) {
        cleanupExpired();
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String tokenHash = sha256(token);
        String normalizedEmail = normalizeEmail(email);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(EXPIRE_MINUTES);
        PasswordResetTokenMapper mapper = tokenMapper();
        if (mapper != null) {
            // 同一摘要理论上极难碰撞；覆盖旧记录可避免重复插入错误暴露内部细节。
            mapper.deleteById(tokenHash);
            mapper.insert(new PasswordResetToken(tokenHash, normalizedEmail, userId, tenantId, expiresAt));
            return token;
        }
        records.put(tokenHash, new PasswordResetTokenRecord(normalizedEmail, userId, tenantId, expiresAt));
        return token;
    }

    /**
     * 校验并消费一次性令牌，令牌错误、邮箱不匹配或过期都会返回统一业务错误。
     */
    public PasswordResetTokenRecord consume(String email, Object tokenValue) {
        cleanupExpired();
        String token = tokenValue == null ? "" : String.valueOf(tokenValue).trim();
        if (token.isEmpty()) {
            throw new IllegalArgumentException("密码重置令牌无效或已过期");
        }
        String tokenHash = sha256(token);
        PasswordResetTokenMapper mapper = tokenMapper();
        if (mapper != null) {
            PasswordResetToken stored = mapper.selectById(tokenHash);
            if (stored == null || stored.getExpiresAt().isBefore(LocalDateTime.now())
                    || !stored.getEmail().equals(normalizeEmail(email))) {
                throw new IllegalArgumentException("密码重置令牌无效或已过期");
            }
            // 先校验再删除，删除失败说明令牌已被并发消费，必须按无效令牌处理。
            if (mapper.deleteById(tokenHash) != 1) {
                throw new IllegalArgumentException("密码重置令牌无效或已过期");
            }
            return new PasswordResetTokenRecord(stored.getEmail(), stored.getUserId(),
                    stored.getTenantId(), stored.getExpiresAt());
        }
        PasswordResetTokenRecord record = records.remove(tokenHash);
        if (record == null || record.expiresAt.isBefore(LocalDateTime.now())
                || !record.email.equals(normalizeEmail(email))) {
            throw new IllegalArgumentException("密码重置令牌无效或已过期");
        }
        return record;
    }

    /**
     * 清理过期令牌，避免长期运行实例中积累无效摘要。
     */
    private void cleanupExpired() {
        LocalDateTime now = LocalDateTime.now();
        records.entrySet().removeIf(entry -> entry.getValue().expiresAt.isBefore(now));
    }

    /**
     * 定时清理数据库中过期重置令牌，避免在创建和消费请求热路径上反复执行全表删除。
     */
    @Scheduled(fixedDelay = 300_000L, initialDelay = 300_000L)
    public void cleanupPersistentExpiredTokens() {
        PasswordResetTokenMapper mapper = tokenMapper();
        if (mapper != null) {
            cleanupExpired(mapper);
        }
    }

    /**
     * 清理数据库中过期的一次性令牌，避免安全状态表随请求次数长期膨胀。
     */
    private void cleanupExpired(PasswordResetTokenMapper mapper) {
        mapper.delete(new QueryWrapper<PasswordResetToken>().le("expires_at", LocalDateTime.now()));
    }

    /**
     * 获取持久化 Mapper，未启用 MyBatis 的单元测试环境允许继续使用内存实现。
     */
    private PasswordResetTokenMapper tokenMapper() {
        return tokenMapperProvider == null ? null : tokenMapperProvider.getIfAvailable();
    }

    /**
     * 归一化邮箱用于令牌绑定，确保大小写差异不能绕过校验。
     */
    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    /**
     * 计算令牌摘要，服务端不持久化或记录令牌原文。
     */
    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte item : hash) {
                builder.append(String.format("%02x", item & 0xff));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前运行环境不支持 SHA-256", ex);
        }
    }

    /**
     * 已校验的密码重置令牌记录，只暴露后续改密需要的账号和租户上下文。
     */
    public static class PasswordResetTokenRecord {
        private final String email;
        private final Long userId;
        private final Long tenantId;
        private final LocalDateTime expiresAt;

        private PasswordResetTokenRecord(String email, Long userId, Long tenantId, LocalDateTime expiresAt) {
            this.email = email;
            this.userId = userId;
            this.tenantId = tenantId;
            this.expiresAt = expiresAt;
        }

        public Long getUserId() {
            return userId;
        }

        public Long getTenantId() {
            return tenantId;
        }
    }
}
