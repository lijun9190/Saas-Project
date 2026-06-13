package com.aicode.saas;

import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.security.CookieSessionService;
import com.aicode.saas.security.CsrfCookieFilter;
import com.aicode.saas.security.JwtAuthenticationFilter;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.servlet.http.Cookie;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Cookie 会话安全测试，验证 HttpOnly Cookie 认证和 CSRF 双提交策略。
 */
class CookieSessionSecurityTest {
    private static final String TEST_SECRET = "test-cookie-session-secret-for-unit-tests-2026";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 验证没有 Authorization 头时，认证过滤器能从 HttpOnly access Cookie 建立登录态。
     */
    @Test
    void shouldAuthenticateFromAccessTokenCookie() throws Exception {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        String token = tokenService.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 1L));
        UserAccount account = new UserAccount(10L, "租户用户", "tenant-user@example.com", "hash");
        account.bumpSessionVersion();
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenService,
                neverInvalidatedTokenService(), id -> account);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.setCookies(new Cookie("SAAS_ACCESS_TOKEN", token));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Assertions.assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * 验证密码、成员或角色变更递增会话版本后，旧 access Cookie 不能继续建立登录态。
     */
    @Test
    void shouldRejectAccessCookieWhenSessionVersionChanged() throws Exception {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        String token = tokenService.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 1L));
        UserAccount account = new UserAccount(10L, "租户用户", "tenant-user@example.com", "hash");
        account.bumpSessionVersion();
        account.bumpSessionVersion();
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenService,
                neverInvalidatedTokenService(), id -> account);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.setCookies(new Cookie("SAAS_ACCESS_TOKEN", token));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Assertions.assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * 验证状态变更请求缺少 CSRF 请求头时被拒绝，避免 Cookie 自动携带后产生跨站请求风险。
     */
    @Test
    void shouldRejectUnsafeRequestWithoutCsrfHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tenant/customers");
        request.setCookies(new Cookie("SAAS_ACCESS_TOKEN", "access-token"),
                new Cookie("SAAS_CSRF_TOKEN", "csrf-token"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        new CsrfCookieFilter().doFilter(request, response, new MockFilterChain());

        Assertions.assertEquals(403, response.getStatus());
    }

    /**
     * 验证非 Bearer Authorization 不能帮助 Cookie 会话绕过 CSRF。
     */
    @Test
    void shouldRejectCookieRequestWithNonBearerAuthorization() throws Exception {
        MockHttpServletRequest request = unsafeCookieRequest();
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new CsrfCookieFilter().doFilter(request, response, new MockFilterChain());

        Assertions.assertEquals(403, response.getStatus());
    }

    /**
     * 验证空 Bearer Token 不能帮助 Cookie 会话绕过 CSRF。
     */
    @Test
    void shouldRejectCookieRequestWithEmptyBearerAuthorization() throws Exception {
        MockHttpServletRequest request = unsafeCookieRequest();
        request.addHeader("Authorization", "Bearer   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new CsrfCookieFilter().doFilter(request, response, new MockFilterChain());

        Assertions.assertEquals(403, response.getStatus());
    }

    /**
     * 验证合法 Bearer 请求不依赖 Cookie CSRF Token，可继续进入 JWT 认证链路。
     */
    @Test
    void shouldAllowUnsafeRequestWithBearerToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tenant/customers");
        request.addHeader("Authorization", "Bearer bearer-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new CsrfCookieFilter().doFilter(request, response, new MockFilterChain());

        Assertions.assertNotEquals(403, response.getStatus());
    }

    /**
     * 验证无任何认证凭据的请求由后续认证链处理，CSRF 过滤器不抢先返回 403。
     */
    @Test
    void shouldAllowRequestWithoutCredentialsToReachAuthenticationChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tenant/customers");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new CsrfCookieFilter().doFilter(request, response, new MockFilterChain());

        Assertions.assertNotEquals(403, response.getStatus());
    }

    /**
     * 验证 CSRF Cookie 与请求头一致时允许状态变更请求继续进入业务链路。
     */
    @Test
    void shouldAllowUnsafeRequestWhenCsrfHeaderMatchesCookie() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tenant/customers");
        request.setCookies(new Cookie("SAAS_ACCESS_TOKEN", "access-token"),
                new Cookie("SAAS_CSRF_TOKEN", "csrf-token"));
        request.addHeader("X-CSRF-Token", "csrf-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new CsrfCookieFilter().doFilter(request, response, new MockFilterChain());

        Assertions.assertNotEquals(403, response.getStatus());
    }

    /**
     * 验证刷新 Cookie 会复核数据库会话版本，账号权限或密码变化后旧 refresh Cookie 失效。
     */
    @Test
    void shouldRejectRefreshCookieWhenSessionVersionChanged() {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CookieSessionService sessionService = new CookieSessionService(tokenService,
                neverInvalidatedTokenService(), userAccountMapper, false, "Lax");
        String refreshToken = tokenService.createRefreshToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 1L));
        UserAccount account = new UserAccount(10L, "租户用户", "tenant-user@example.com", "hash");
        account.bumpSessionVersion();
        account.bumpSessionVersion();
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/refresh");
        request.setCookies(new Cookie("SAAS_REFRESH_TOKEN", refreshToken));

        IllegalStateException error = Assertions.assertThrows(IllegalStateException.class,
                () -> sessionService.refreshSessionCookies(request, new MockHttpServletResponse()));

        Assertions.assertEquals("当前会话已失效，请重新登录", error.getMessage());
    }

    /**
     * 验证账号被停用后 refresh Cookie 不能再换取新会话，覆盖成员停用和平台停用路径。
     */
    @Test
    void shouldRejectRefreshCookieWhenAccountInactive() {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CookieSessionService sessionService = new CookieSessionService(tokenService,
                neverInvalidatedTokenService(), userAccountMapper, false, "Lax");
        String refreshToken = tokenService.createRefreshToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 1L));
        UserAccount account = new UserAccount(10L, "租户用户", "tenant-user@example.com", "hash");
        account.bumpSessionVersion();
        account.changeStatus("inactive");
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/refresh");
        request.setCookies(new Cookie("SAAS_REFRESH_TOKEN", refreshToken));

        IllegalStateException error = Assertions.assertThrows(IllegalStateException.class,
                () -> sessionService.refreshSessionCookies(request, new MockHttpServletResponse()));

        Assertions.assertEquals("当前账号状态无效，请重新登录", error.getMessage());
    }

    /**
     * 验证生产配置下 access、refresh 和 CSRF Cookie 均携带 Secure 属性。
     */
    @Test
    void shouldIssueSecureProductionCookies() {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        CookieSessionService sessionService = new CookieSessionService(tokenService,
                neverInvalidatedTokenService(), mock(UserAccountMapper.class), true, "Lax");
        MockHttpServletResponse response = new MockHttpServletResponse();

        sessionService.issueSessionCookies(response, new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 1L));

        List<String> cookieHeaders = response.getHeaders("Set-Cookie");
        Assertions.assertEquals(3, cookieHeaders.size());
        Assertions.assertTrue(cookieHeaders.stream().allMatch(header -> header.contains("Secure")));
        Assertions.assertTrue(cookieHeaders.stream()
                .filter(header -> header.startsWith("SAAS_ACCESS_TOKEN=")
                        || header.startsWith("SAAS_REFRESH_TOKEN="))
                .allMatch(header -> header.contains("HttpOnly")));
        Assertions.assertTrue(cookieHeaders.stream()
                .filter(header -> header.startsWith("SAAS_CSRF_TOKEN="))
                .noneMatch(header -> header.contains("HttpOnly")));
    }

    private JwtTokenInvalidationService neverInvalidatedTokenService() {
        return new JwtTokenInvalidationService(null) {
            @Override
            public boolean isInvalidated(String token) {
                return false;
            }
        };
    }

    /**
     * 构造携带 Cookie 会话但未携带 CSRF 请求头的状态变更请求。
     */
    private MockHttpServletRequest unsafeCookieRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tenant/customers");
        request.setCookies(new Cookie("SAAS_ACCESS_TOKEN", "access-token"),
                new Cookie("SAAS_CSRF_TOKEN", "csrf-token"));
        return request;
    }
}
