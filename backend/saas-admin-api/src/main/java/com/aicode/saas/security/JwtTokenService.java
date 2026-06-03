package com.aicode.saas.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 服务，负责签发和解析前后端分离登录令牌。
 */
@Service
public class JwtTokenService {
    private static final long EXPIRE_MILLIS = 4L * 60L * 60L * 1000L;
    private final SecretKey secretKey;

    /**
     * 从配置注入 JWT 签名密钥，避免源码和构建产物中固定生产密钥。
     */
    public JwtTokenService(@Value("${saas.security.jwt-secret}") String jwtSecret) {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT 签名密钥长度不能少于 32 字节");
        }
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 根据登录用户生成 JWT，令牌中只放非敏感身份与权限信息。
     */
    public String createToken(LoginUser user) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject(String.valueOf(user.getUserId()))
                .claim("tenantId", user.getTenantId())
                .claim("email", user.getEmail())
                .claim("userType", user.getUserType())
                .claim("roleCode", user.getRoleCode())
                .claim("sessionVersion", user.getSessionVersion())
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + EXPIRE_MILLIS))
                .signWith(secretKey, SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * 解析 JWT 并还原登录用户上下文，解析失败会抛出异常交给过滤器处理。
     */
    public LoginUser parseToken(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
        Number tenantId = claims.get("tenantId", Number.class);
        Number sessionVersion = claims.get("sessionVersion", Number.class);
        return new LoginUser(
                Long.valueOf(claims.getSubject()),
                tenantId == null ? null : tenantId.longValue(),
                claims.get("email", String.class),
                claims.get("userType", String.class),
                claims.get("roleCode", String.class),
                sessionVersion == null ? 0L : sessionVersion.longValue()
        );
    }

    /**
     * 读取 JWT 过期时间，用于登出时登记失效窗口，不返回或记录 Token 原文。
     */
    public Date expiration(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .build()
                .parseClaimsJws(token)
                .getBody()
                .getExpiration();
    }
}
