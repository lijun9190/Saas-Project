package com.aicode.saas.security;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
    public static final String DEFAULT_CONNECT_SRC =
            "'self' http://localhost:* http://127.0.0.1:* ws://localhost:* ws://127.0.0.1:*";
    public static final String CONTENT_SECURITY_POLICY = contentSecurityPolicy(DEFAULT_CONNECT_SRC);
    private final String contentSecurityPolicy;

    /**
     * 使用本地开发 connect-src 默认值构造过滤器，保留直接实例化测试兼容。
     */
    public BrowserSecurityHeadersFilter() {
        this(DEFAULT_CONNECT_SRC);
    }

    /**
     * 注入按 profile 配置的 connect-src，生产环境可移除全部本地开发来源。
     */
    @Autowired
    public BrowserSecurityHeadersFilter(
            @Value("${saas.security.csp.connect-src:'self' http://localhost:* http://127.0.0.1:* ws://localhost:* ws://127.0.0.1:*}")
            String connectSrc) {
        this.contentSecurityPolicy = contentSecurityPolicy(connectSrc);
    }

    /**
     * 根据受控 connect-src 生成完整 CSP，其他安全指令保持统一。
     */
    public static String contentSecurityPolicy(String connectSrc) {
        String normalizedConnectSrc = connectSrc == null || connectSrc.trim().isEmpty()
                ? "'self'" : connectSrc.trim();
        return "default-src 'self'; "
            + "script-src 'self'; "
            + "style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; "
            + "font-src 'self' data:; "
            + "connect-src " + normalizedConnectSrc + "; "
            + "frame-ancestors 'none'; "
            + "base-uri 'self'; "
            + "form-action 'self'";
    }
    public static final String FRAME_OPTIONS = "DENY";
    public static final String CONTENT_TYPE_OPTIONS = "nosniff";
    public static final String REFERRER_POLICY = "strict-origin-when-cross-origin";

    /**
     * 在响应进入浏览器前写入安全头，避免静态资源绕过 Spring Security 默认 header 链。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        applyBrowserSecurityHeaders(response, contentSecurityPolicy);
        filterChain.doFilter(request, response);
    }

    /**
     * 统一写入浏览器安全头，供测试和安全配置复用同一策略常量。
     */
    public static void applyBrowserSecurityHeaders(HttpServletResponse response) {
        applyBrowserSecurityHeaders(response, CONTENT_SECURITY_POLICY);
    }

    /**
     * 使用指定 CSP 写入浏览器安全头，生产 profile 可应用收紧后的 connect-src。
     */
    private static void applyBrowserSecurityHeaders(HttpServletResponse response, String policy) {
        response.setHeader("Content-Security-Policy", policy);
        response.setHeader("X-Frame-Options", FRAME_OPTIONS);
        response.setHeader("X-Content-Type-Options", CONTENT_TYPE_OPTIONS);
        response.setHeader("Referrer-Policy", REFERRER_POLICY);
    }
}
