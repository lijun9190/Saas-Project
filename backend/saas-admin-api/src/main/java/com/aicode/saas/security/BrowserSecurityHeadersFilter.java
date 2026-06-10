package com.aicode.saas.security;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 浏览器安全头过滤器，为 Vue 页面、静态资源和后端响应统一补齐浏览器侧防护头。
 */
@Component
public class BrowserSecurityHeadersFilter extends OncePerRequestFilter {
    public static final String CONTENT_SECURITY_POLICY = "default-src 'self'; "
            + "script-src 'self'; "
            + "style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; "
            + "font-src 'self' data:; "
            + "connect-src 'self' http://localhost:* http://127.0.0.1:* ws://localhost:* ws://127.0.0.1:*; "
            + "frame-ancestors 'none'; "
            + "base-uri 'self'; "
            + "form-action 'self'";
    public static final String FRAME_OPTIONS = "DENY";
    public static final String CONTENT_TYPE_OPTIONS = "nosniff";
    public static final String REFERRER_POLICY = "strict-origin-when-cross-origin";

    /**
     * 在响应进入浏览器前写入安全头，避免静态资源绕过 Spring Security 默认 header 链。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        applyBrowserSecurityHeaders(response);
        filterChain.doFilter(request, response);
    }

    /**
     * 统一写入浏览器安全头，供测试和安全配置复用同一策略常量。
     */
    public static void applyBrowserSecurityHeaders(HttpServletResponse response) {
        response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        response.setHeader("X-Frame-Options", FRAME_OPTIONS);
        response.setHeader("X-Content-Type-Options", CONTENT_TYPE_OPTIONS);
        response.setHeader("Referrer-Policy", REFERRER_POLICY);
    }
}
