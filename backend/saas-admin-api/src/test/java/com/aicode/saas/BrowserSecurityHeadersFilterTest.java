package com.aicode.saas;

import com.aicode.saas.security.BrowserSecurityHeadersFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 浏览器安全头过滤器测试，验证 Vue 页面和静态资源响应都带有可被浏览器执行的安全头。
 */
class BrowserSecurityHeadersFilterTest {

    /**
     * 验证 HTML 页面响应带 CSP、点击劫持、MIME 嗅探和 Referrer 防护头。
     */
    @Test
    void shouldAttachSecurityHeadersToVueHtmlPage() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/index.html");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new BrowserSecurityHeadersFilter().doFilter(request, response, new MockFilterChain());

        assertEquals("DENY", response.getHeader("X-Frame-Options"));
        assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
        assertEquals("strict-origin-when-cross-origin", response.getHeader("Referrer-Policy"));
        assertTrue(response.getHeader("Content-Security-Policy").contains("default-src 'self'"));
        assertTrue(response.getHeader("Content-Security-Policy").contains("frame-ancestors 'none'"));
    }

    /**
     * 验证静态脚本资源响应同样带安全头，避免只保护 API 或 HTML 入口。
     */
    @Test
    void shouldAttachSecurityHeadersToStaticAsset() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/app.js");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new BrowserSecurityHeadersFilter().doFilter(request, response, new MockFilterChain());

        assertEquals("DENY", response.getHeader("X-Frame-Options"));
        assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
        assertEquals("strict-origin-when-cross-origin", response.getHeader("Referrer-Policy"));
        assertTrue(response.getHeader("Content-Security-Policy").contains("script-src 'self'"));
    }

    /**
     * 验证生产过滤器使用外部注入的连接来源，不会继续下发本地开发地址。
     */
    @Test
    void shouldAttachProductionContentSecurityPolicy() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new BrowserSecurityHeadersFilter("'self' https://api.example.test").doFilter(
                new MockHttpServletRequest("GET", "/index.html"), response, new MockFilterChain());

        String policy = response.getHeader("Content-Security-Policy");
        assertTrue(policy.contains("connect-src 'self' https://api.example.test"));
        assertFalse(policy.contains("localhost"));
    }
}
