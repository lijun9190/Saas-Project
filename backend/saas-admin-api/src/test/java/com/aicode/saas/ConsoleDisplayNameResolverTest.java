package com.aicode.saas;

import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 控制台展示名称解析组件测试，验证平台读模型共享租户和用户名称解析规则。
 */
class ConsoleDisplayNameResolverTest {

    /**
     * 验证租户存在时返回真实名称，记录缺失时保留租户 ID 方便平台排查脏数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResolveTenantNameWithFallback() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        ConsoleDisplayNameResolver resolver = new ConsoleDisplayNameResolver(tenantMapperProvider,
                userAccountMapperProvider);

        assertEquals("真实企业", resolver.tenantName(88L));
        assertEquals("租户-99", resolver.tenantName(99L));
        assertEquals("未知租户", resolver.tenantName(null));
    }

    /**
     * 验证操作者存在时返回姓名，记录缺失时返回用户占位名称且不暴露账号敏感字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResolveActorNameWithFallback() {
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "真实用户",
                "real-user@example.com", "[REDACTED]"));
        ConsoleDisplayNameResolver resolver = new ConsoleDisplayNameResolver(tenantMapperProvider,
                userAccountMapperProvider);

        assertEquals("真实用户", resolver.actorName(10L));
        assertEquals("用户-11", resolver.actorName(11L));
        assertEquals("未知用户", resolver.actorName(null));
    }

    /**
     * 验证可空操作者名称用于订单和审计时间线，空值不生成“用户-null”占位文案。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnNullForNullableActorNameWhenUserIdMissing() {
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ConsoleDisplayNameResolver resolver = new ConsoleDisplayNameResolver(tenantMapperProvider,
                userAccountMapperProvider);

        assertNull(resolver.nullableActorName(null));
    }
}
