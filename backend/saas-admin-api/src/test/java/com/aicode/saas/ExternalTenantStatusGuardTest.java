package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.ExternalTenantStatusGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 外部租户状态守卫测试，验证匿名入口在状态不可信时始终失败关闭。
 */
class ExternalTenantStatusGuardTest {

    /**
     * 验证 active 租户可以继续访问公开表单和开放 API。
     */
    @Test
    void shouldAllowActiveTenant() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "启用企业"));

        assertDoesNotThrow(() -> guard(tenantMapper).requireActive(88L));
    }

    /**
     * 验证停用租户统一拒绝，避免资源自身 active 状态绕过平台停用。
     */
    @Test
    void shouldRejectInactiveTenant() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        Tenant tenant = new Tenant(88L, "停用企业");
        tenant.changeStatus("inactive");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> guard(tenantMapper).requireActive(88L));

        assertEquals("企业已停用，请联系平台运营", error.getMessage());
    }

    /**
     * 验证未知租户和组件不可用时均拒绝，匿名入口不能采用演示兼容的失败开放策略。
     */
    @Test
    void shouldRejectMissingTenantOrMapper() {
        TenantMapper tenantMapper = mock(TenantMapper.class);

        assertEquals("企业不存在或已停用", assertThrows(IllegalStateException.class,
                () -> guard(tenantMapper).requireActive(88L)).getMessage());
        assertEquals("企业状态组件不可用", assertThrows(IllegalStateException.class,
                () -> new ExternalTenantStatusGuard(missingProvider()).requireActive(88L)).getMessage());
    }

    /**
     * 验证租户查询异常不会放行，也不会把底层数据库错误直接返回外部调用方。
     */
    @Test
    void shouldRejectWhenTenantLookupFails() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        when(tenantMapper.selectById(88L)).thenThrow(new IllegalStateException("internal"));

        assertEquals("企业状态校验失败", assertThrows(IllegalStateException.class,
                () -> guard(tenantMapper).requireActive(88L)).getMessage());
    }

    /**
     * 创建真实失败关闭守卫。
     */
    private ExternalTenantStatusGuard guard(TenantMapper tenantMapper) {
        return new ExternalTenantStatusGuard(provider(tenantMapper));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
