package com.aicode.saas;

import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.LoginUser;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * JWT 服务测试，验证签名密钥必须来自外部配置且满足安全长度要求。
 */
class JwtTokenServiceTest {
    private static final String TEST_SECRET = "test-jwt-secret-for-unit-tests-2026-strong-enough";

    /**
     * 验证过短 JWT 密钥会在服务初始化阶段失败，避免弱密钥进入运行态。
     */
    @Test
    void shouldRejectShortJwtSecret() {
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> new JwtTokenService("short-secret"));

        Assertions.assertEquals("JWT 签名密钥长度不能少于 32 字节", exception.getMessage());
    }

    /**
     * 验证签发后的 JWT 可被同一密钥解析回登录用户上下文。
     */
    @Test
    void shouldCreateAndParseSignedToken() {
        JwtTokenService service = new JwtTokenService(TEST_SECRET);
        LoginUser user = new LoginUser(10L, 20L, "tenant-user@example.com", "tenant", "owner", 3L);

        LoginUser parsed = service.parseToken(service.createToken(user));

        Assertions.assertEquals(10L, parsed.getUserId());
        Assertions.assertEquals(20L, parsed.getTenantId());
        Assertions.assertEquals("tenant-user@example.com", parsed.getEmail());
        Assertions.assertEquals("tenant", parsed.getUserType());
        Assertions.assertEquals("owner", parsed.getRoleCode());
        Assertions.assertEquals(3L, parsed.getSessionVersion());
    }

    /**
     * 验证 JWT 使用 sessionVersion 作为用户级会话版本 claim，过滤器后续可据此拒绝旧 Token。
     */
    @Test
    void shouldWriteSessionVersionClaimIntoToken() {
        JwtTokenService service = new JwtTokenService(TEST_SECRET);
        String token = service.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner", 7L));

        Assertions.assertEquals(7L, service.parseToken(token).getSessionVersion());
    }

    /**
     * 验证管理后台 access token 生命周期不超过 4 小时，降低令牌泄露后的可用窗口。
     */
    @Test
    void shouldLimitAccessTokenLifetimeToFourHours() {
        JwtTokenService service = new JwtTokenService(TEST_SECRET);
        String token = service.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner"));

        long lifetimeMillis = service.expiration(token).getTime() - System.currentTimeMillis();

        Assertions.assertTrue(lifetimeMillis <= 4L * 60L * 60L * 1000L,
                "JWT access token 有效期不能超过 4 小时");
    }

    /**
     * 验证篡改后的 JWT 会被签名校验拒绝，不能还原为登录态。
     */
    @Test
    void shouldRejectTamperedToken() {
        JwtTokenService service = new JwtTokenService(TEST_SECRET);
        String token = service.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner"));
        String tampered = token.substring(0, token.length() - 2) + "xx";

        Assertions.assertThrows(JwtException.class, () -> service.parseToken(tampered));
    }

    /**
     * 验证不同签名密钥无法解析同一个 JWT，避免跨环境或弱密钥误用。
     */
    @Test
    void shouldRejectTokenSignedByDifferentSecret() {
        JwtTokenService issuer = new JwtTokenService(TEST_SECRET);
        JwtTokenService verifier = new JwtTokenService("another-jwt-secret-for-unit-tests-2026-strong-enough");
        String token = issuer.createToken(new LoginUser(10L, 20L,
                "tenant-user@example.com", "tenant", "owner"));

        Assertions.assertThrows(JwtException.class, () -> verifier.parseToken(token));
    }
}
