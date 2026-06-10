package com.aicode.saas;

import com.aicode.saas.config.MybatisPlusConfig;
import com.aicode.saas.security.TenantSqlContext;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MyBatis-Plus 配置测试，验证真实数据库分页查询具备分页拦截器。
 */
class MybatisPlusConfigTest {

    /**
     * 测试后清理租户上下文，避免 MyBatis Handler 测试污染后续用例。
     */
    @AfterEach
    void clearTenantContext() {
        TenantSqlContext.clear();
    }

    /**
     * 验证分页插件已注册，避免 selectPage 在真实 MySQL 下退化为无分页查询。
     */
    @Test
    void shouldRegisterPaginationInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusConfig().mybatisPlusInterceptor();

        assertTrue(interceptor.getInterceptors().stream()
                .anyMatch(item -> item instanceof PaginationInnerInterceptor));
    }

    /**
     * 验证租户拦截器先于分页插件注册，并只灰度保护首批高风险 CRM 表。
     */
    @Test
    void shouldRegisterTenantInterceptorBeforePaginationForPilotTables() {
        MybatisPlusInterceptor interceptor = new MybatisPlusConfig().mybatisPlusInterceptor();

        assertTrue(interceptor.getInterceptors().get(0) instanceof TenantLineInnerInterceptor);
        assertTrue(interceptor.getInterceptors().get(1) instanceof PaginationInnerInterceptor);
        TenantLineInnerInterceptor tenantInterceptor =
                (TenantLineInnerInterceptor) interceptor.getInterceptors().get(0);
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_customer"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_lead"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_ticket"));
        assertTrue(tenantInterceptor.getTenantLineHandler().ignoreTable("billing_order"));
    }

    /**
     * 验证租户表达式来自可信线程上下文，平台显式绕过时灰度表不追加租户条件。
     */
    @Test
    void shouldResolveTenantIdAndRespectExplicitBypass() {
        MybatisPlusInterceptor interceptor = new MybatisPlusConfig().mybatisPlusInterceptor();
        TenantLineInnerInterceptor tenantInterceptor =
                (TenantLineInnerInterceptor) interceptor.getInterceptors().get(0);

        try (TenantSqlContext.Scope ignored = TenantSqlContext.openTenant(88L)) {
            assertEquals("88", tenantInterceptor.getTenantLineHandler().getTenantId().toString());
        }
        try (TenantSqlContext.Scope ignored = TenantSqlContext.openBypass("platform-test")) {
            assertTrue(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_customer"));
        }
    }
}
