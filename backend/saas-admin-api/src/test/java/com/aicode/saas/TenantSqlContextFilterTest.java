package com.aicode.saas;

import com.aicode.saas.security.LoginUser;
import com.aicode.saas.security.TenantSqlContext;
import com.aicode.saas.security.TenantSqlContextFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import javax.servlet.FilterChain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 租户 SQL 请求过滤器测试，验证可信登录身份传播到数据库线程上下文并在请求后清理。
 */
class TenantSqlContextFilterTest {

    /**
     * 每个测试后清理安全和租户上下文，避免同线程请求相互污染。
     */
    @AfterEach
    void clearContexts() {
        SecurityContextHolder.clearContext();
        TenantSqlContext.clear();
    }

    /**
     * 验证租户用户请求期间可读取租户编号，请求完成后上下文被清理。
     */
    @Test
    void shouldExposeTenantContextOnlyDuringTenantRequest() throws Exception {
        LoginUser user = new LoginUser(10L, 88L, "tenant@example.test", "tenant", "tenant_admin");
        authenticate(user);
        AtomicReference<Long> observedTenantId = new AtomicReference<>();
        FilterChain chain = (request, response) ->
                observedTenantId.set(TenantSqlContext.requireTenantId());

        new TenantSqlContextFilter().doFilter(
                new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertEquals(88L, observedTenantId.get());
        assertFalse(TenantSqlContext.isBypassed());
    }

    /**
     * 验证平台请求使用显式绕过原因，完成后不残留平台状态。
     */
    @Test
    void shouldExposeExplicitBypassOnlyDuringPlatformRequest() throws Exception {
        LoginUser user = new LoginUser(1L, null, "platform@example.test", "platform", "platform_admin");
        authenticate(user);
        AtomicReference<String> observedReason = new AtomicReference<>();
        FilterChain chain = (request, response) ->
                observedReason.set(TenantSqlContext.currentBypassReason());

        new TenantSqlContextFilter().doFilter(
                new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertEquals("platform-request", observedReason.get());
        assertNull(TenantSqlContext.currentBypassReason());
    }

    /**
     * 验证线程复用时匿名请求不会继承上一个任务遗留的租户上下文，并在结束后彻底清理。
     */
    @Test
    void shouldClearStaleTenantContextForAnonymousRequest() throws Exception {
        TenantSqlContext.openTenant(66L);
        AtomicReference<Boolean> observedContext = new AtomicReference<>();
        FilterChain chain = (request, response) ->
                observedContext.set(TenantSqlContext.hasTenant());

        new TenantSqlContextFilter().doFilter(
                new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertFalse(observedContext.get());
        assertFalse(TenantSqlContext.hasTenant());
    }

    /**
     * 将登录用户放入 Spring Security 上下文，模拟 JWT 过滤器已完成认证。
     */
    private void authenticate(LoginUser user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
    }
}
