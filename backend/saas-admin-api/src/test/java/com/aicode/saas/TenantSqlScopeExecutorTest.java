package com.aicode.saas;

import com.aicode.saas.security.TenantSqlContext;
import com.aicode.saas.service.TenantSqlScopeExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 租户 SQL 作用域执行器测试，验证非 HTTP 路径能安全建立并恢复租户或平台绕过状态。
 */
class TenantSqlScopeExecutorTest {

    /**
     * 测试后清理线程状态，避免执行器异常场景污染其他测试。
     */
    @AfterEach
    void clearContext() {
        TenantSqlContext.clear();
    }

    /**
     * 验证租户任务执行期间持有指定租户，结束后不残留上下文。
     */
    @Test
    void shouldExecuteInsideTenantScopeAndRestoreAfterward() {
        TenantSqlScopeExecutor executor = new TenantSqlScopeExecutor();

        Long tenantId = executor.withTenant(88L, TenantSqlContext::requireTenantId);

        assertEquals(88L, tenantId);
        assertThrows(IllegalStateException.class, TenantSqlContext::requireTenantId);
    }

    /**
     * 验证平台批处理必须提供绕过原因，结束后恢复为非绕过状态。
     */
    @Test
    void shouldExecuteInsideAuditableBypassScope() {
        TenantSqlScopeExecutor executor = new TenantSqlScopeExecutor();

        String reason = executor.withBypass("subscription-expiry-scheduler",
                TenantSqlContext::currentBypassReason);

        assertEquals("subscription-expiry-scheduler", reason);
        assertFalse(TenantSqlContext.isBypassed());
    }
}
