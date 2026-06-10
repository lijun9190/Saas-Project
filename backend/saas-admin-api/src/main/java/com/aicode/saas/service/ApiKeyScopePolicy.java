package com.aicode.saas.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * API Key 权限策略，统一负责受控 scope 的校验、去重、排序和 JSON 规范化。
 */
public final class ApiKeyScopePolicy {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final List<String> ALLOWED_SCOPES = Collections.unmodifiableList(Arrays.asList(
            "customer:read", "customer:write", "lead:read", "lead:write"
    ));

    /**
     * 工具类不允许实例化，避免创建端和鉴权端持有不同策略状态。
     */
    private ApiKeyScopePolicy() {
    }

    /**
     * 解析接口输入或历史存储值，返回精确权限集合及稳定排序的 JSON 配置。
     */
    public static ResolvedScopes resolve(Object rawScopeConfig) {
        List<?> rawScopes = rawScopes(rawScopeConfig);
        Set<String> requested = new LinkedHashSet<>();
        for (Object rawScope : rawScopes) {
            if (!(rawScope instanceof String) || ((String) rawScope).trim().isEmpty()) {
                throw new IllegalArgumentException("权限范围包含空白项");
            }
            String scope = ((String) rawScope).trim();
            if (scope.contains("*")) {
                throw new IllegalArgumentException("权限范围不允许通配符");
            }
            if (!ALLOWED_SCOPES.contains(scope)) {
                throw new IllegalArgumentException("未知权限范围：" + scope);
            }
            requested.add(scope);
        }
        if (requested.isEmpty()) {
            throw new IllegalArgumentException("权限范围不能为空");
        }

        LinkedHashSet<String> normalizedScopes = new LinkedHashSet<>();
        for (String allowedScope : ALLOWED_SCOPES) {
            if (requested.contains(allowedScope)) {
                normalizedScopes.add(allowedScope);
            }
        }
        try {
            return new ResolvedScopes(normalizedScopes,
                    OBJECT_MAPPER.writeValueAsString(new ArrayList<>(normalizedScopes)));
        } catch (Exception exception) {
            throw new IllegalStateException("权限范围规范化失败");
        }
    }

    /**
     * 将 JSON 数组、接口集合或历史逗号字符串统一转换为待校验列表。
     */
    private static List<?> rawScopes(Object rawScopeConfig) {
        if (rawScopeConfig instanceof Collection) {
            return new ArrayList<>((Collection<?>) rawScopeConfig);
        }
        if (!(rawScopeConfig instanceof String)) {
            throw new IllegalArgumentException("权限范围不能为空");
        }
        String text = ((String) rawScopeConfig).trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("权限范围不能为空");
        }
        if (text.startsWith("[")) {
            try {
                return OBJECT_MAPPER.readValue(text, new TypeReference<List<Object>>() {
                });
            } catch (Exception exception) {
                throw new IllegalArgumentException("权限范围 JSON 格式无效");
            }
        }
        return Arrays.asList(text.split(",", -1));
    }

    /**
     * 规范化后的 scope 结果，集合用于精确鉴权，JSON 用于持久化。
     */
    public static final class ResolvedScopes {
        private final Set<String> scopes;
        private final String normalizedConfig;

        /**
         * 保存不可变权限集合和对应的规范 JSON。
         */
        private ResolvedScopes(Set<String> scopes, String normalizedConfig) {
            this.scopes = Collections.unmodifiableSet(new LinkedHashSet<>(scopes));
            this.normalizedConfig = normalizedConfig;
        }

        /**
         * 返回只读权限集合，调用方必须使用集合精确匹配。
         */
        public Set<String> getScopes() {
            return scopes;
        }

        /**
         * 返回稳定排序且去重后的 JSON 配置。
         */
        public String getNormalizedConfig() {
            return normalizedConfig;
        }
    }
}
