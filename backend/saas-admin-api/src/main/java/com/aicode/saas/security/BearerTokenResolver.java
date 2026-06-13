package com.aicode.saas.security;

import org.springframework.util.StringUtils;

/**
 * Bearer Token 解析器，统一认证、CSRF 和登出流程对 Authorization 请求头的识别规则。
 */
public final class BearerTokenResolver {
    private static final String BEARER_PREFIX = "Bearer ";

    private BearerTokenResolver() {
    }

    /**
     * 按大小写不敏感方式提取非空 Bearer Token，空白 Token 和其他认证方案均返回空。
     */
    public static String resolve(String authorizationHeader) {
        if (!StringUtils.hasText(authorizationHeader)
                || !authorizationHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        return StringUtils.hasText(token) ? token : null;
    }
}
