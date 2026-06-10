package com.aicode.saas;

import com.aicode.saas.security.TenantSqlContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户 SQL 上下文测试，验证租户边界、显式绕过和嵌套作用域都能可靠恢复。
 */
class TenantSqlContextTest {

    /**
     * 每个测试后清空线程状态，避免测试线程复用导致租户上下文串联。
     */
    @AfterEach
    void clearContext() {
        TenantSqlContext.clear();
    }

    /**
     * 验证无上下文时拒绝访问租户表，租户作用域关闭后也必须恢复为空。
     */
    @Test
    void shouldRequireTenantInsideScopedContext() {
        assertThrows(IllegalStateException.class, TenantSqlContext::requireTenantId);

        try (TenantSqlContext.Scope ignored = TenantSqlContext.openTenant(88L)) {
            assertEquals(88L, TenantSqlContext.requireTenantId());
            assertFalse(TenantSqlContext.isBypassed());
        }

        assertThrows(IllegalStateException.class, TenantSqlContext::requireTenantId);
    }

    /**
     * 验证嵌套租户作用域关闭后恢复外层租户，避免内部任务污染调用方。
     */
    @Test
    void shouldRestoreOuterTenantAfterNestedScope() {
        try (TenantSqlContext.Scope outer = TenantSqlContext.openTenant(88L)) {
            try (TenantSqlContext.Scope inner = TenantSqlContext.openTenant(99L)) {
                assertEquals(99L, TenantSqlContext.requireTenantId());
            }
            assertEquals(88L, TenantSqlContext.requireTenantId());
        }
    }

    /**
     * 验证平台绕过必须携带原因，并在作用域关闭后清理。
     */
    @Test
    void shouldRequireReasonForExplicitBypass() {
        assertThrows(IllegalArgumentException.class, () -> TenantSqlContext.openBypass(" "));

        try (TenantSqlContext.Scope ignored = TenantSqlContext.openBypass("platform-request")) {
            assertTrue(TenantSqlContext.isBypassed());
            assertEquals("platform-request", TenantSqlContext.currentBypassReason());
        }

        assertFalse(TenantSqlContext.isBypassed());
    }
}
