package com.aicode.saas;

import com.aicode.saas.config.MybatisPlusConfig;
import com.aicode.saas.config.TenantTableRegistry;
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
     * 验证租户拦截器先于分页插件注册，并默认保护各核心租户业务模块。
     */
    @Test
    void shouldRegisterTenantInterceptorBeforePaginationForTenantTables() {
        MybatisPlusInterceptor interceptor = new MybatisPlusConfig().mybatisPlusInterceptor();

        assertTrue(interceptor.getInterceptors().get(0) instanceof TenantLineInnerInterceptor);
        assertTrue(interceptor.getInterceptors().get(1) instanceof PaginationInnerInterceptor);
        TenantLineInnerInterceptor tenantInterceptor =
                (TenantLineInnerInterceptor) interceptor.getInterceptors().get(0);
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_customer"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_lead"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_ticket"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_quote"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("integration_api_key"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("billing_order"));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("tenant_department"));
        assertTrue(tenantInterceptor.getTenantLineHandler().ignoreTable("sys_user"));
        assertTrue(tenantInterceptor.getTenantLineHandler().ignoreTable("tenant_member"));
        assertTrue(tenantInterceptor.getTenantLineHandler().ignoreTable("crm_tenant_business_config"));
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

    /**
     * 验证新 CRM 业务表默认进入保护，而平台默认配置和认证引导表保持显式豁免。
     */
    @Test
    void shouldDefaultProtectNewTenantTablesAndKeepExplicitExemptions() {
        assertTrue(TenantTableRegistry.isTenantScoped("crm_future_business_object"));
        assertTrue(TenantTableRegistry.isTenantScoped("integration_webhook_subscription"));
        assertTrue(TenantTableRegistry.isTenantScoped("billing_subscription"));
        assertFalse(TenantTableRegistry.isTenantScoped("crm_industry_template"));
        assertFalse(TenantTableRegistry.isTenantScoped("auth_password_reset_token"));
        assertFalse(TenantTableRegistry.isTenantScoped("audit_log"));
        assertThrowsUnsupportedMutation();
    }

    /**
     * 验证豁免集合不可在运行时被修改，避免隔离边界被业务代码动态放宽。
     */
    private void assertThrowsUnsupportedMutation() {
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> TenantTableRegistry.globalOrBootstrapTables().add("crm_customer"));
    }
}
