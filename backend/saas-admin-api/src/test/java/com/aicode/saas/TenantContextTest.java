package com.aicode.saas;

import com.aicode.saas.security.LoginUser;
import com.aicode.saas.security.TenantContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * 租户上下文测试，验证租户后台只能从服务端登录态解析可信租户边界。
 */
class TenantContextTest {

    /**
     * 验证租户登录态会被解析成统一上下文，供 Controller 一次性传递租户和操作者身份。
     */
    @Test
    void shouldResolveTenantContextFromLoginUser() {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                new LoginUser(10L, 99L, "owner@example.com", "tenant", "owner"),
                null
        );

        TenantContext context = TenantContext.from(authentication);

        Assertions.assertEquals(99L, context.getTenantId());
        Assertions.assertEquals(10L, context.getUserId());
        Assertions.assertEquals("owner", context.getRoleCode());
    }

    /**
     * 验证无租户绑定的账号不能构造租户上下文，避免平台账号误入租户数据边界。
     */
    @Test
    void shouldRejectUserWithoutTenant() {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                new LoginUser(20L, null, "platform@example.com", "platform", "platform_admin"),
                null
        );

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> TenantContext.from(authentication));

        Assertions.assertEquals("当前用户未绑定租户", exception.getMessage());
    }

    /**
     * 验证异常认证主体会被拒绝，避免 Controller 分散强转导致不一致的运行时错误。
     */
    @Test
    void shouldRejectUnsupportedPrincipal() {
        Authentication authentication = new UsernamePasswordAuthenticationToken("anonymous", null);

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> TenantContext.from(authentication));

        Assertions.assertEquals("当前用户身份无效", exception.getMessage());
    }
}
