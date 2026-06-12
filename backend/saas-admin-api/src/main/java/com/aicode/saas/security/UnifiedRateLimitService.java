package com.aicode.saas.security;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 统一限流服务，负责维度哈希、窗口计数和集中存储故障的失败关闭语义。
 */
@Service
public class UnifiedRateLimitService {
    private final RateLimitStore store;

    /**
     * 注入当前环境选择的限流存储实现。
     */
    public UnifiedRateLimitService(RateLimitStore store) {
        this.store = store;
    }

    /**
     * 原子占用一次额度并返回当前窗口计数，存储故障时明确拒绝请求。
     */
    public int increment(String namespace, String dimension, long windowSeconds) {
        try {
            return store.increment(hashedKey(namespace, dimension), windowSeconds);
        } catch (RuntimeException exception) {
            throw new IllegalStateException("集中限流服务不可用");
        }
    }

    /**
     * 读取当前计数，存储故障时失败关闭。
     */
    public int count(String namespace, String dimension) {
        try {
            return store.count(hashedKey(namespace, dimension));
        } catch (RuntimeException exception) {
            throw new IllegalStateException("集中限流服务不可用");
        }
    }

    /**
     * 清除指定额度维度。
     */
    public void clear(String namespace, String dimension) {
        try {
            store.clear(hashedKey(namespace, dimension));
        } catch (RuntimeException exception) {
            throw new IllegalStateException("集中限流服务不可用");
        }
    }

    /**
     * 返回当前存储是否支持多副本共享。
     */
    public boolean isShared() {
        return store.isShared();
    }

    /**
     * 返回活跃计数器数量，仅供测试和平台安全观测。
     */
    public int counterCount() {
        return store.size();
    }

    /**
     * 对命名空间和原始维度做 SHA-256，集中表和内存键均不保留账号或 IP 原文。
     */
    private String hashedKey(String namespace, String dimension) {
        String value = normalize(namespace) + ":" + normalize(dimension);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte item : digest) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("限流键摘要算法不可用");
        }
    }

    /**
     * 归一化限流维度，空值统一进入匿名桶。
     */
    private String normalize(String value) {
        return value == null || value.trim().isEmpty() ? "[empty]" : value.trim().toLowerCase();
    }
}
