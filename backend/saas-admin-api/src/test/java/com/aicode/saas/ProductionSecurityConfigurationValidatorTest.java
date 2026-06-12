package com.aicode.saas;

import com.aicode.saas.security.ProductionSecurityConfigurationValidator;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 生产安全配置校验测试，验证危险 profile、Cookie、CORS、CSP 和演示配置无法启动。
 */
class ProductionSecurityConfigurationValidatorTest {

    /**
     * 验证非生产环境不应用生产门禁，保留本地开发默认配置。
     */
    @Test
    void shouldSkipValidationOutsideProd() {
        assertDoesNotThrow(() -> validator(new String[]{"dev"}, false, true,
                "http://localhost:*", "'self' http://localhost:*").validate());
    }

    /**
     * 验证安全生产配置可以通过门禁。
     */
    @Test
    void shouldAllowSafeProductionConfiguration() {
        assertDoesNotThrow(() -> validator(new String[]{"prod"}, true, false,
                "https://admin.example.test", "'self' https://api.example.test").validate());
        assertDoesNotThrow(() -> validator(new String[]{"prod"}, true, false,
                "https://admin.example.test", "'self' https://api.example.test",
                "real", "database", 3).validate());
    }

    /**
     * 验证生产不能同时激活 dev，也不能关闭 Secure Cookie 或启用演示种子。
     */
    @Test
    void shouldRejectUnsafeProfileCookieAndDemoSeed() {
        assertMessage("生产环境不能同时激活 dev profile",
                validator(new String[]{"prod", "dev"}, true, false,
                        "https://admin.example.test", "'self'"));
        assertMessage("生产环境必须启用 saas.security.cookie.secure",
                validator(new String[]{"prod"}, false, false,
                        "https://admin.example.test", "'self'"));
        assertMessage("生产环境禁止启用 saas.demo.seed.enabled",
                validator(new String[]{"prod"}, true, true,
                        "https://admin.example.test", "'self'"));
        assertThrows(IllegalStateException.class,
                () -> validator(new String[]{"prod"}, true, false,
                        "https://admin.example.test", "'self'", "demo").validate());
    }

    /**
     * 验证生产 CORS 只能使用明确 HTTPS 域名。
     */
    @Test
    void shouldRejectUnsafeProductionCorsOrigins() {
        assertMessage("生产环境必须配置 CORS 来源白名单",
                validator(new String[]{"prod"}, true, false, "", "'self'"));
        assertMessage("生产 CORS 来源必须是明确 HTTPS 域名",
                validator(new String[]{"prod"}, true, false, "https://*.example.test", "'self'"));
        assertMessage("生产 CORS 来源必须是明确 HTTPS 域名",
                validator(new String[]{"prod"}, true, false, "http://admin.example.test", "'self'"));
        assertMessage("生产 CORS 来源必须是明确 HTTPS 域名",
                validator(new String[]{"prod"}, true, false, "https://admin.example.test/path", "'self'"));
        assertMessage("生产 CORS 来源必须是明确 HTTPS 域名",
                validator(new String[]{"prod"}, true, false, "https://user@admin.example.test", "'self'"));
    }

    /**
     * 验证生产 CSP 不允许本地地址、明文连接或通配来源。
     */
    @Test
    void shouldRejectUnsafeProductionCsp() {
        assertMessage("生产 CSP connect-src 配置不安全",
                validator(new String[]{"prod"}, true, false,
                        "https://admin.example.test", "'self' http://localhost:*"));
        assertMessage("生产 CSP connect-src 配置不安全",
                validator(new String[]{"prod"}, true, false,
                        "https://admin.example.test", "'self' https://*.example.test"));
    }

    /**
     * 验证生产声明多副本时不能继续使用单 JVM 限流存储。
     */
    @Test
    void shouldRejectLocalRateLimitForMultipleProductionReplicas() {
        assertMessage("生产多副本必须使用集中限流存储",
                validator(new String[]{"prod"}, true, false,
                        "https://admin.example.test", "'self'", "real", "local", 2));
    }

    /**
     * 创建指定配置的校验器。
     */
    private ProductionSecurityConfigurationValidator validator(String[] profiles, boolean secureCookie,
                                                               boolean demoSeedEnabled, String origins,
                                                               String connectSrc) {
        return validator(profiles, secureCookie, demoSeedEnabled, origins, connectSrc, "real");
    }

    /**
     * 创建指定运行模式的生产校验器。
     */
    private ProductionSecurityConfigurationValidator validator(String[] profiles, boolean secureCookie,
                                                               boolean demoSeedEnabled, String origins,
                                                               String connectSrc, String runtimeMode) {
        Environment environment = mock(Environment.class);
        when(environment.getActiveProfiles()).thenReturn(profiles);
        return new ProductionSecurityConfigurationValidator(environment, secureCookie, demoSeedEnabled,
                origins, connectSrc, runtimeMode);
    }

    /**
     * 创建带部署副本和限流模式的生产校验器。
     */
    private ProductionSecurityConfigurationValidator validator(String[] profiles, boolean secureCookie,
                                                               boolean demoSeedEnabled, String origins,
                                                               String connectSrc, String runtimeMode,
                                                               String rateLimitMode, int replicaCount) {
        Environment environment = mock(Environment.class);
        when(environment.getActiveProfiles()).thenReturn(profiles);
        return new ProductionSecurityConfigurationValidator(environment, secureCookie, demoSeedEnabled,
                origins, connectSrc, runtimeMode, rateLimitMode, replicaCount);
    }

    /**
     * 断言生产门禁返回稳定且不包含配置值的错误信息。
     */
    private void assertMessage(String message, ProductionSecurityConfigurationValidator validator) {
        IllegalStateException error = assertThrows(IllegalStateException.class, validator::validate);
        assertEquals(message, error.getMessage());
    }
}
