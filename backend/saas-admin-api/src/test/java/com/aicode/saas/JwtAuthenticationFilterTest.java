package com.aicode.saas;

import com.aicode.saas.module.system.model.UserAccount;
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

/**
 * JWT 过滤器测试，验证请求认证必须同时满足签名、黑名单和用户级会话版本。
 */
class JwtAuthenticationFilterTest {
    private static final String TEST_SECRET = "test-jwt-secret-for-filter-tests-2026-strong-enough";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /**
     * 验证 Token 中的会话版本落后于用户当前版本时，过滤器不会建立登录态。
     */
    @Test
    void shouldRejectTokenWhenSessionVersionIsStale() throws Exception {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        String token = tokenService.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 1L));
        UserAccount account = new UserAccount(10L, "租户用户", "tenant-user@example.com", "hash");
        account.bumpSessionVersion();
        account.bumpSessionVersion();

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenService,
                neverInvalidatedTokenService(), id -> account);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Assertions.assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * 验证 Token 会话版本等于用户当前版本时，过滤器仍能建立租户登录态。
     */
    @Test
    void shouldAcceptTokenWhenSessionVersionMatchesCurrentUser() throws Exception {
        JwtTokenService tokenService = new JwtTokenService(TEST_SECRET);
        String token = tokenService.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 2L));
        UserAccount account = new UserAccount(10L, "租户用户", "tenant-user@example.com", "hash");
        account.bumpSessionVersion();
        account.bumpSessionVersion();

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenService,
                neverInvalidatedTokenService(), id -> account);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Assertions.assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    private JwtTokenInvalidationService neverInvalidatedTokenService() {
        return new JwtTokenInvalidationService(null) {
            @Override
            public boolean isInvalidated(String token) {
                return false;
            }
        };
    }
}
