package com.aicode.saas.security;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;

/**
 * 生产安全配置校验器，在 prod 启动完成装配前拒绝危险 Cookie、CORS、CSP 和演示配置。
 */
@Component
public class ProductionSecurityConfigurationValidator implements SmartInitializingSingleton {
    private final Environment environment;
    private final boolean secureCookie;
    private final boolean demoSeedEnabled;
    private final String allowedOriginPatterns;
    private final String cspConnectSrc;
    private final String runtimeMode;
    private final String rateLimitMode;
    private final int replicaCount;

    /**
     * 注入 profile 与安全配置，非 prod 环境保持现有本地开发体验。
     */
    public ProductionSecurityConfigurationValidator(
            Environment environment,
            boolean secureCookie,
            boolean demoSeedEnabled,
            String allowedOriginPatterns,
            String cspConnectSrc) {
        this(environment, secureCookie, demoSeedEnabled, allowedOriginPatterns, cspConnectSrc, "real",
                "local", 1);
    }

    /**
     * 注入 profile、安全配置和运行模式，生产环境必须固定使用 real 模式。
     */
    public ProductionSecurityConfigurationValidator(
            Environment environment,
            @Value("${saas.security.cookie.secure:false}") boolean secureCookie,
            @Value("${saas.demo.seed.enabled:false}") boolean demoSeedEnabled,
            @Value("${saas.security.cors.allowed-origin-patterns:}") String allowedOriginPatterns,
            @Value("${saas.security.csp.connect-src:}") String cspConnectSrc,
            @Value("${saas.runtime.mode:real}") String runtimeMode) {
        this(environment, secureCookie, demoSeedEnabled, allowedOriginPatterns, cspConnectSrc, runtimeMode,
                "local", 1);
    }

    /**
     * 注入生产副本数和限流模式，多副本必须使用集中存储。
     */
    @Autowired
    public ProductionSecurityConfigurationValidator(
            Environment environment,
            @Value("${saas.security.cookie.secure:false}") boolean secureCookie,
            @Value("${saas.demo.seed.enabled:false}") boolean demoSeedEnabled,
            @Value("${saas.security.cors.allowed-origin-patterns:}") String allowedOriginPatterns,
            @Value("${saas.security.csp.connect-src:}") String cspConnectSrc,
            @Value("${saas.runtime.mode:real}") String runtimeMode,
            @Value("${saas.security.rate-limit.mode:local}") String rateLimitMode,
            @Value("${saas.deployment.replica-count:1}") int replicaCount) {
        this.environment = environment;
        this.secureCookie = secureCookie;
        this.demoSeedEnabled = demoSeedEnabled;
        this.allowedOriginPatterns = allowedOriginPatterns == null ? "" : allowedOriginPatterns;
        this.cspConnectSrc = cspConnectSrc == null ? "" : cspConnectSrc;
        this.runtimeMode = runtimeMode == null ? "" : runtimeMode.trim().toLowerCase();
        this.rateLimitMode = rateLimitMode == null ? "" : rateLimitMode.trim().toLowerCase();
        this.replicaCount = Math.max(1, replicaCount);
    }

    /**
     * Spring 单例装配完成后执行生产门禁，任何危险配置都会阻止应用启动。
     */
    @Override
    public void afterSingletonsInstantiated() {
        validate();
    }

    /**
     * 执行可单元测试的生产安全校验，错误只指出配置项而不回显敏感值。
     */
    public void validate() {
        if (!isProfileActive("prod")) {
            return;
        }
        if (isProfileActive("dev")) {
            throw new IllegalStateException("生产环境不能同时激活 dev profile");
        }
        if (!secureCookie) {
            throw new IllegalStateException("生产环境必须启用 saas.security.cookie.secure");
        }
        if (demoSeedEnabled) {
            throw new IllegalStateException("生产环境禁止启用 saas.demo.seed.enabled");
        }
        if (!"real".equals(runtimeMode)) {
            throw new IllegalStateException("生产环境必须使用 saas.runtime.mode=real");
        }
        if (replicaCount > 1 && !"database".equals(rateLimitMode)) {
            throw new IllegalStateException("生产多副本必须使用集中限流存储");
        }
        validateProductionOrigins();
        validateProductionCsp();
    }

    /**
     * 校验生产 CORS 来源必须是明确 HTTPS 地址，不允许通配符、本地地址或空配置。
     */
    private void validateProductionOrigins() {
        String[] origins = allowedOriginPatterns.split(",");
        boolean found = false;
        for (String originValue : origins) {
            String origin = originValue.trim().toLowerCase();
            if (origin.isEmpty()) {
                continue;
            }
            found = true;
            if (!isExplicitHttpsOrigin(origin)) {
                throw new IllegalStateException("生产 CORS 来源必须是明确 HTTPS 域名");
            }
        }
        if (!found) {
            throw new IllegalStateException("生产环境必须配置 CORS 来源白名单");
        }
    }

    /**
     * 使用 URI 结构校验来源，禁止通配符、用户信息、路径及本地开发地址伪装成业务域名。
     */
    private boolean isExplicitHttpsOrigin(String origin) {
        if (origin.contains("*")) {
            return false;
        }
        try {
            URI uri = new URI(origin);
            String host = uri.getHost();
            return "https".equalsIgnoreCase(uri.getScheme())
                    && host != null
                    && !host.isEmpty()
                    && uri.getUserInfo() == null
                    && (uri.getPath() == null || uri.getPath().isEmpty())
                    && uri.getQuery() == null
                    && uri.getFragment() == null
                    && !"localhost".equalsIgnoreCase(host)
                    && !"127.0.0.1".equals(host)
                    && !"::1".equals(host);
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    /**
     * 校验生产 CSP 不包含本地开发或非加密连接来源。
     */
    private void validateProductionCsp() {
        String normalized = cspConnectSrc.trim().toLowerCase();
        if (normalized.isEmpty()
                || normalized.contains("localhost")
                || normalized.contains("127.0.0.1")
                || normalized.contains("http://")
                || normalized.contains("ws://")
                || normalized.contains("*")) {
            throw new IllegalStateException("生产 CSP connect-src 配置不安全");
        }
    }

    /**
     * 判断指定 profile 是否处于激活集合中。
     */
    private boolean isProfileActive(String profile) {
        return Arrays.asList(environment.getActiveProfiles()).contains(profile);
    }
}
