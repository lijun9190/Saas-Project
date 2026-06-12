package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产安全资源测试，锁定生产 profile、Cookie、CORS 和 CSP 的部署配置约束。
 */
class ProductionSecurityResourceTest {

    /**
     * 验证生产配置强制 Secure Cookie、外部注入 CORS 来源并移除 CSP 本地连接来源。
     */
    @Test
    void shouldKeepProductionSecurityConfigurationStrict() throws Exception {
        String source = read("src/main/resources/application-prod.yml");

        assertTrue(source.contains("secure: true"));
        assertTrue(source.contains("${SAAS_CORS_ALLOWED_ORIGINS}"));
        assertTrue(source.contains("allowed-headers: Content-Type,Authorization,X-Requested-With,Accept,X-CSRF-Token,X-API-Key"));
        assertTrue(source.contains("connect-src: \"'self'\""));
        assertTrue(source.contains("mode: ${SAAS_RATE_LIMIT_MODE:database}"));
        assertTrue(source.contains("replica-count: ${SAAS_REPLICA_COUNT:1}"));
        assertFalse(source.contains("localhost"));
        assertFalse(source.contains("127.0.0.1"));
    }

    /**
     * 验证生产启动入口显式激活 prod，避免沿用 application.yml 的本地 dev 默认值。
     */
    @Test
    void shouldExplicitlyActivateProdProfileFromDeploymentEntry() throws Exception {
        String source = read("../../deploy/start-backend-prod.ps1");

        assertTrue(source.contains("-Dspring.profiles.active=prod"));
        assertFalse(source.contains("spring.profiles.active=dev"));
    }

    /**
     * 按 UTF-8 读取受版本控制的安全配置资源。
     */
    private String read(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }
}
