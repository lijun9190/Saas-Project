package com.aicode.saas.security;

import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * CSRF Cookie 过滤器，对自动携带 Cookie 的状态变更请求执行双提交校验。
 */
public class CsrfCookieFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE_METHODS = new HashSet<>(Arrays.asList("GET", "HEAD", "OPTIONS", "TRACE"));

    /**
     * Cookie 会话下 POST/PUT/PATCH/DELETE 必须携带与 Cookie 一致的 X-CSRF-Token。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (requiresCsrf(request) && !validCsrfToken(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "CSRF token invalid");
            return;
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 仅对实际使用 Cookie 会话凭据的请求执行 CSRF；合法 Bearer 和公开登录注册接口保持兼容。
     */
    private boolean requiresCsrf(HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return false;
        }
        if (StringUtils.hasText(BearerTokenResolver.resolve(request.getHeader("Authorization")))) {
            return false;
        }
        String path = request.getRequestURI();
        if (path.startsWith("/api/auth/login") || path.startsWith("/api/auth/register")
                || path.startsWith("/api/auth/password/forgot") || path.startsWith("/api/auth/password/reset")) {
            return false;
        }
        return StringUtils.hasText(CookieSessionService.accessToken(request))
                || StringUtils.hasText(CookieSessionService.refreshToken(request));
    }

    /**
     * 校验双提交 Token，Cookie 和请求头缺一不可且必须完全一致。
     */
    private boolean validCsrfToken(HttpServletRequest request) {
        String cookieToken = CookieSessionService.csrfToken(request);
        String headerToken = request.getHeader(CookieSessionService.CSRF_HEADER);
        return StringUtils.hasText(cookieToken) && cookieToken.equals(headerToken);
    }
}
