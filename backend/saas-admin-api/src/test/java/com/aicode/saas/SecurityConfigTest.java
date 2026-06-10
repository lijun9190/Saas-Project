package com.aicode.saas;

import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.BrowserSecurityHeadersFilter;
import com.aicode.saas.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

        org.junit.jupiter.api.Assertions.assertTrue(source.contains("contentSecurityPolicy"));
        org.junit.jupiter.api.Assertions.assertTrue(source.contains("BrowserSecurityHeadersFilter.CONTENT_SECURITY_POLICY"));
        org.junit.jupiter.api.Assertions.assertTrue(BrowserSecurityHeadersFilter.CONTENT_SECURITY_POLICY.contains("default-src 'self'"));
        org.junit.jupiter.api.Assertions.assertTrue(BrowserSecurityHeadersFilter.CONTENT_SECURITY_POLICY.contains("frame-ancestors 'none'"));
    }
}
