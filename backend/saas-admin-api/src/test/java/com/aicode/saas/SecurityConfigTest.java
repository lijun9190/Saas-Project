package com.aicode.saas;

import com.aicode.saas.security.JwtTokenService;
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
        SecurityConfig securityConfig = new SecurityConfig(mock(JwtTokenService.class));
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.addHeader("Origin", "http://localhost:8083");

        CorsConfiguration configuration = source.getCorsConfiguration(request);

        assertEquals("http://localhost:8083", configuration.checkOrigin("http://localhost:8083"));
    }
}
