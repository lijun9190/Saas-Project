package com.aicode.saas.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * 数据库集中限流存储，通过唯一键和原子 upsert 在多副本间共享额度。
 */
@Component
@ConditionalOnProperty(name = "saas.security.rate-limit.mode", havingValue = "database")
public class DatabaseRateLimitStore implements RateLimitStore {
    private final JdbcTemplate jdbcTemplate;

    /**
     * 注入业务数据库访问组件，集中计数表不保存原始账号、IP 或业务内容。
     */
    public DatabaseRateLimitStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 使用条件更新刷新过期窗口或增加当前窗口计数，首次插入竞争时重试已有记录。
     */
    @Override
    @Transactional
    public int increment(String hashedKey, long windowSeconds) {
        Instant now = Instant.now();
        Timestamp current = Timestamp.from(now);
        Timestamp expiresAt = Timestamp.from(now.plusSeconds(windowSeconds));
        int updated = jdbcTemplate.update("UPDATE security_rate_limit_counter "
                        + "SET counter_value = counter_value + 1, updated_at = ? "
                        + "WHERE counter_key = ? AND expires_at > ?",
                current, hashedKey, current);
        if (updated == 0) {
            updated = jdbcTemplate.update("UPDATE security_rate_limit_counter "
                            + "SET counter_value = 1, window_started_at = ?, expires_at = ?, updated_at = ? "
                            + "WHERE counter_key = ? AND expires_at <= ?",
                    current, expiresAt, current, hashedKey, current);
        }
        if (updated == 0) {
            try {
                jdbcTemplate.update("INSERT INTO security_rate_limit_counter "
                                + "(counter_key, counter_value, window_started_at, expires_at, updated_at) "
                                + "VALUES (?, 1, ?, ?, ?)",
                        hashedKey, current, expiresAt, current);
            } catch (DuplicateKeyException exception) {
                return increment(hashedKey, windowSeconds);
            }
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT counter_value FROM security_rate_limit_counter WHERE counter_key = ?",
                Integer.class, hashedKey);
        return count == null ? 0 : count;
    }

    /**
     * 查询未过期窗口计数，过期记录按零处理并由后续写入原子刷新。
     */
    @Override
    public int count(String hashedKey) {
        List<Integer> counts = jdbcTemplate.queryForList(
                "SELECT CASE WHEN expires_at > CURRENT_TIMESTAMP THEN counter_value ELSE 0 END "
                        + "FROM security_rate_limit_counter WHERE counter_key = ?",
                Integer.class, hashedKey);
        return counts.isEmpty() || counts.get(0) == null ? 0 : counts.get(0);
    }

    /**
     * 清除指定哈希维度，登录成功后各实例立即观察到额度释放。
     */
    @Override
    public void clear(String hashedKey) {
        jdbcTemplate.update("DELETE FROM security_rate_limit_counter WHERE counter_key = ?", hashedKey);
    }

    /**
     * 数据库表在所有应用实例间共享。
     */
    @Override
    public boolean isShared() {
        return true;
    }

    /**
     * 返回未过期集中计数器数量。
     */
    @Override
    public int size() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM security_rate_limit_counter WHERE expires_at > CURRENT_TIMESTAMP",
                Integer.class);
        return count == null ? 0 : count;
    }
}
