package com.aicode.saas;

import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.BrowserSecurityHeadersFilter;
import com.aicode.saas.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 安全配置测试，验证本地前端开发端口能够跨域访问后端认证接口。
 */
class SecurityConfigTest {

    /**
     * 验证非默认 Vue 开发端口也能访问登录接口，避免端口切换后浏览器因 CORS 拦截登录响应。
     */
    @Test
    void shouldAllowLocalhostDevPortForCorsLogin() {
        SecurityConfig securityConfig = new SecurityConfig(mock(JwtTokenService.class),
                mock(JwtTokenInvalidationService.class));
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.addHeader("Origin", "http://localhost:8083");

        CorsConfiguration configuration = source.getCorsConfiguration(request);

        assertEquals("http://localhost:8083", configuration.checkOrigin("http://localhost:8083"));
        assertTrue(configuration.getAllowedHeaders().contains("X-CSRF-Token"));
        assertFalse(configuration.getAllowedHeaders().contains("*"));
    }

    /**
     * 验证公开线索提交路径在安全配置中放行，公开表单 key 校验由业务服务负责。
     */
    @Test
    void shouldPermitPublicLeadCaptureEndpoint() throws Exception {
        String source = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/main/java/com/aicode/saas/security/SecurityConfig.java")), java.nio.charset.StandardCharsets.UTF_8);

        org.junit.jupiter.api.Assertions.assertTrue(source.contains("/api/public/leads"));
        org.junit.jupiter.api.Assertions.assertTrue(source.indexOf("/api/public/leads")
                < source.indexOf(".antMatchers(\"/api/tenant/**\")"));
    }

    /**
     * 验证安全配置复用统一 CSP 策略，降低前端仍使用 localStorage token 阶段的 XSS 放大风险。
     */
    @Test
    void shouldConfigureContentSecurityPolicyHeader() throws Exception {
        String source = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "src/main/java/com/aicode/saas/security/SecurityConfig.java")), java.nio.charset.StandardCharsets.UTF_8);

        assertTrue(source.contains("contentSecurityPolicy"));
        assertTrue(source.contains("BrowserSecurityHeadersFilter.contentSecurityPolicy"));
        assertTrue(BrowserSecurityHeadersFilter.CONTENT_SECURITY_POLICY.contains("default-src 'self'"));
        assertTrue(BrowserSecurityHeadersFilter.CONTENT_SECURITY_POLICY.contains("frame-ancestors 'none'"));
    }

    /**
     * 验证生产等价 CORS 配置只接受明确 HTTPS 来源，并使用实际请求头白名单。
     */
    @Test
    void shouldApplyExplicitProductionCorsWhitelist() {
        SecurityConfig securityConfig = new SecurityConfig(mock(JwtTokenService.class),
                mock(JwtTokenInvalidationService.class));
        ReflectionTestUtils.setField(securityConfig, "allowedOriginPatterns",
                "https://admin.example.test,https://console.example.test");
        ReflectionTestUtils.setField(securityConfig, "allowedHeaders",
                "Content-Type,Authorization,X-CSRF-Token,X-API-Key");
        CorsConfiguration configuration = securityConfig.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/auth/login"));

        assertEquals("https://admin.example.test",
                configuration.checkOrigin("https://admin.example.test"));
        assertEquals(null, configuration.checkOrigin("http://admin.example.test"));
        assertEquals(Arrays.asList("Content-Type", "Authorization", "X-CSRF-Token", "X-API-Key"),
                configuration.getAllowedHeaders());
    }

    /**
     * 验证生产 CSP 的连接来源不包含本地开发地址，同时保留 Vue 2 所需样式兼容策略。
     */
    @Test
    void shouldBuildProductionContentSecurityPolicyWithoutLocalSources() {
        String policy = BrowserSecurityHeadersFilter.contentSecurityPolicy("'self' https://api.example.test");

        assertTrue(policy.contains("connect-src 'self' https://api.example.test"));
        assertFalse(policy.contains("localhost"));
        assertTrue(policy.contains("style-src 'self' 'unsafe-inline'"));
    }
}
