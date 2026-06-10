package com.aicode.saas.security;

import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.security.SecureRandom;
import java.util.Date;

/**
 * Cookie 会话服务，集中写入、清理和校验 HttpOnly 登录 Cookie 与 CSRF Cookie。
 */
@Service
public class CookieSessionService {
    public static final String ACCESS_COOKIE = "SAAS_ACCESS_TOKEN";
    public static final String REFRESH_COOKIE = "SAAS_REFRESH_TOKEN";
    public static final String CSRF_COOKIE = "SAAS_CSRF_TOKEN";
    public static final String CSRF_HEADER = "X-CSRF-Token";
    public static final int ACCESS_MAX_AGE_SECONDS = 4 * 60 * 60;
    public static final int REFRESH_MAX_AGE_SECONDS = 7 * 24 * 60 * 60;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtTokenService jwtTokenService;
    private final JwtTokenInvalidationService jwtTokenInvalidationService;
    private final UserAccountMapper userAccountMapper;
    private final boolean secureCookie;
    private final String sameSite;

    /**
     * 注入 JWT、失效登记和用户 Mapper，用于签发 Cookie 并在刷新时复核会话版本。
     */
    @Autowired
    public CookieSessionService(JwtTokenService jwtTokenService,
                                JwtTokenInvalidationService jwtTokenInvalidationService,
                                UserAccountMapper userAccountMapper,
                                @Value("${saas.security.cookie.secure:false}") boolean secureCookie,
                                @Value("${saas.security.cookie.same-site:Lax}") String sameSite) {
        this.jwtTokenService = jwtTokenService;
        this.jwtTokenInvalidationService = jwtTokenInvalidationService;
        this.userAccountMapper = userAccountMapper;
        this.secureCookie = secureCookie;
        this.sameSite = sameSite == null || sameSite.trim().isEmpty() ? "Lax" : sameSite.trim();
    }

    /**
     * 为登录或注册成功的用户写入 access、refresh 和 CSRF Cookie，响应体不再暴露 JWT 原文。
     */
    public void issueSessionCookies(HttpServletResponse response, LoginUser user) {
        String accessToken = jwtTokenService.createToken(user);
        String refreshToken = jwtTokenService.createRefreshToken(user);
        addCookie(response, ACCESS_COOKIE, accessToken, "/", ACCESS_MAX_AGE_SECONDS, true);
        addCookie(response, REFRESH_COOKIE, refreshToken, "/api/auth/refresh", REFRESH_MAX_AGE_SECONDS, true);
        addCookie(response, CSRF_COOKIE, csrfToken(), "/", REFRESH_MAX_AGE_SECONDS, false);
    }

    /**
     * 刷新 access Cookie，同时轮换 refresh Cookie 和 CSRF Cookie，降低长期 Cookie 被复用的风险。
     */
    public LoginUser refreshSessionCookies(HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = cookieValue(request, REFRESH_COOKIE);
        LoginUser user = validateRefreshToken(refreshToken);
        if (refreshToken != null) {
            jwtTokenInvalidationService.invalidate(refreshToken, jwtTokenService.expiration(refreshToken));
        }
        issueSessionCookies(response, user);
        return user;
    }

    /**
     * 清理浏览器会话 Cookie，退出、会话过期或账号状态变化后前端会回到登录页。
     */
    public void clearSessionCookies(HttpServletResponse response) {
        addCookie(response, ACCESS_COOKIE, "", "/", 0, true);
        addCookie(response, REFRESH_COOKIE, "", "/api/auth/refresh", 0, true);
        addCookie(response, CSRF_COOKIE, "", "/", 0, false);
    }

    /**
     * 读取请求中的 access Cookie，供认证过滤器在无 Authorization 头时使用。
     */
    public static String accessToken(HttpServletRequest request) {
        return cookieValue(request, ACCESS_COOKIE);
    }

    /**
     * 读取请求中的 refresh Cookie，供 CSRF 过滤器判断是否存在自动携带的会话凭据。
     */
    public static String refreshToken(HttpServletRequest request) {
        return cookieValue(request, REFRESH_COOKIE);
    }

    /**
     * 读取请求中的 CSRF Cookie，和请求头做双提交校验。
     */
    public static String csrfToken(HttpServletRequest request) {
        return cookieValue(request, CSRF_COOKIE);
    }

    /**
     * 读取指定 Cookie 值，未携带时返回 null。
     */
    public static String cookieValue(HttpServletRequest request, String name) {
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /**
     * 校验 refresh token 未登出、未过期且会话版本仍匹配数据库当前用户状态。
     */
    private LoginUser validateRefreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.trim().isEmpty()
                || jwtTokenInvalidationService.isInvalidated(refreshToken)) {
            throw new IllegalStateException("刷新会话已失效，请重新登录");
        }
        LoginUser user = jwtTokenService.parseRefreshToken(refreshToken);
        UserAccount account = userAccountMapper == null ? null : userAccountMapper.selectById(user.getUserId());
        if (account == null || !"active".equals(account.getStatus())) {
            throw new IllegalStateException("当前账号状态无效，请重新登录");
        }
        Long currentVersion = account.getSessionVersion() == null ? 0L : account.getSessionVersion();
        if (!currentVersion.equals(user.getSessionVersion())) {
            throw new IllegalStateException("当前会话已失效，请重新登录");
        }
        return user;
    }

    /**
     * 写入 Set-Cookie 头，手动附加 SameSite 以兼容 Spring Boot 2.7 使用的 Servlet API。
     */
    private void addCookie(HttpServletResponse response, String name, String value, String path,
                           int maxAge, boolean httpOnly) {
        StringBuilder cookie = new StringBuilder();
        cookie.append(name).append("=").append(value == null ? "" : value)
                .append("; Path=").append(path)
                .append("; Max-Age=").append(maxAge)
                .append("; SameSite=").append(sameSite);
        if (httpOnly) {
            cookie.append("; HttpOnly");
        }
        if (secureCookie) {
            cookie.append("; Secure");
        }
        response.addHeader("Set-Cookie", cookie.toString());
    }

    /**
     * 生成不可预测 CSRF Token，供前端从非 HttpOnly Cookie 读取后放入请求头。
     */
    private String csrfToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StringBuilder builder = new StringBuilder();
        for (byte item : bytes) {
            builder.append(String.format("%02x", item & 0xff));
        }
        return builder.toString();
    }
}
