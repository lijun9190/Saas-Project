package com.aicode.saas;

import com.aicode.saas.common.RuntimeDependencyUnavailableException;
import com.aicode.saas.service.RuntimeModeGuard;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantCrmSettingsService;
import com.aicode.saas.service.TenantProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 运行模式隔离测试，验证真实模式安全失败且演示、测试模式保持受控兼容。
 */
class RuntimeModeIsolationTest {

    /**
     * 验证未知运行模式无法启动，避免拼写错误意外进入宽松路径。
     */
    @Test
    void shouldRejectUnknownRuntimeMode() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> new RuntimeModeGuard("production"));

        assertEquals("saas.runtime.mode 只能是 demo、test 或 real", exception.getMessage());
    }

    /**
     * 验证真实模式在关键依赖缺失时返回稳定脱敏异常。
     */
    @Test
    void shouldRejectMissingDependencyInRealMode() {
        RuntimeModeGuard guard = new RuntimeModeGuard("real");

        RuntimeDependencyUnavailableException exception = assertThrows(
                RuntimeDependencyUnavailableException.class,
                () -> guard.requireDependency(null, "CRM设置数据源不可用"));

        assertEquals("CRM设置数据源不可用", exception.getMessage());
    }

    /**
     * 验证只有演示模式允许演示回落，测试模式不能开放用户可见演示能力。
     */
    @Test
    void shouldAllowDemoFallbackOnlyInDemoMode() {
        assertDoesNotThrow(() -> new RuntimeModeGuard("demo")
                .requireDemoFallbackAllowed("禁止演示回落"));
        assertThrows(RuntimeDependencyUnavailableException.class,
                () -> new RuntimeModeGuard("test").requireDemoFallbackAllowed("禁止演示回落"));
        assertThrows(RuntimeDependencyUnavailableException.class,
                () -> new RuntimeModeGuard("real").requireDemoFallbackAllowed("禁止演示回落"));
    }

    /**
     * 验证 CRM 设置在真实模式不会因 Mapper 缺失返回默认正常数据。
     */
    @Test
    void shouldRejectCrmSettingsFallbackInRealMode() {
        TenantCrmSettingsService service = new TenantCrmSettingsService(missingProvider(), missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        RuntimeDependencyUnavailableException exception = assertThrows(
                RuntimeDependencyUnavailableException.class,
                () -> service.tenantCrmSettings(88L));

        assertEquals("CRM设置数据源不可用", exception.getMessage());
    }

    /**
     * 验证真实模式不会在权限表缺失时授予内置角色权限。
     */
    @Test
    void shouldRejectRbacFallbackInRealMode() {
        RbacPermissionService service = new RbacPermissionService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        RuntimeDependencyUnavailableException exception = assertThrows(
                RuntimeDependencyUnavailableException.class,
                () -> service.permissionCodes("tenant", "owner"));

        assertEquals("角色权限关系数据源不可用", exception.getMessage());
    }

    /**
     * 验证真实模式不会在租户摘要依赖缺失时返回内置企业和用量。
     */
    @Test
    void shouldRejectTenantSummaryFallbackInRealMode() {
        TenantProfileService service = new TenantProfileService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        RuntimeDependencyUnavailableException exception = assertThrows(
                RuntimeDependencyUnavailableException.class,
                () -> service.currentTenant(88L));

        assertEquals("真实运行模式禁止返回演示企业摘要", exception.getMessage());
    }

    /**
     * 创建不提供组件的测试 Provider，用于模拟 Mapper 未装配。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
