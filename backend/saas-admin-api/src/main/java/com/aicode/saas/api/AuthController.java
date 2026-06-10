package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.AuthActionRateLimitService;
import com.aicode.saas.security.CookieSessionService;
import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.security.SecurityUserRecord;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.AuthRegistrationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 认证接口，提供注册、登录和当前用户信息能力。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final SecurityUsers securityUsers;
    private final JwtTokenService jwtTokenService;
    private final JwtTokenInvalidationService jwtTokenInvalidationService;
    private final AuthRegistrationService authRegistrationService;
    private final AuthActionRateLimitService authActionRateLimitService;
    private final CookieSessionService cookieSessionService;
    private final boolean exposePasswordResetToken;

    /**
     * 注入安全用户和 JWT 服务，用于完成登录闭环。
     */
    public AuthController(SecurityUsers securityUsers,
                          JwtTokenService jwtTokenService,
                          JwtTokenInvalidationService jwtTokenInvalidationService,
                          AuthRegistrationService authRegistrationService,
                          AuthActionRateLimitService authActionRateLimitService,
                          CookieSessionService cookieSessionService,
                          @Value("${saas.security.expose-password-reset-token:false}")
                          boolean exposePasswordResetToken) {
        this.securityUsers = securityUsers;
        this.jwtTokenService = jwtTokenService;
        this.jwtTokenInvalidationService = jwtTokenInvalidationService;
        this.authRegistrationService = authRegistrationService;
        this.authActionRateLimitService = authActionRateLimitService;
        this.cookieSessionService = cookieSessionService;
        this.exposePasswordResetToken = exposePasswordResetToken;
    }

    /**
     * 租户用户注册接口，注册成功后直接创建企业 owner 身份并返回 JWT。
     */
    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@Valid @RequestBody RegisterRequest body,
                                                     HttpServletRequest request,
                                                     HttpServletResponse response) {
        authActionRateLimitService.checkAllowed("register", body.email, request.getRemoteAddr());
        SecurityUserRecord record = authRegistrationService.registerTenantOwner(
                defaultText(body.name, "新用户"),
                body.email,
                body.password,
                defaultText(body.tenantName, defaultText(body.name, "新用户") + "的企业"));
        LoginUser loginUser = new LoginUser(record.getUserId(), record.getTenantId(),
                record.getEmail(), record.getUserType(), record.getRoleCode(), record.getSessionVersion());
        Map<String, Object> data = toUserMap(record);
        cookieSessionService.issueSessionCookies(response, loginUser);
        return ApiResponse.success(data);
    }

    /**
     * 登录接口，校验密码后返回 JWT 和用户身份信息。
     */
    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@Valid @RequestBody LoginRequest body,
                                                   HttpServletRequest request,
                                                   HttpServletResponse response) {
        SecurityUserRecord record = securityUsers.login(body.email, body.password,
                request.getRemoteAddr(), request.getHeader("User-Agent"));
        LoginUser loginUser = new LoginUser(record.getUserId(), record.getTenantId(),
                record.getEmail(), record.getUserType(), record.getRoleCode(), record.getSessionVersion());
        Map<String, Object> data = toUserMap(record);
        cookieSessionService.issueSessionCookies(response, loginUser);
        return ApiResponse.success(data);
    }

    /**
     * 刷新 Cookie 会话，使用受限路径 refresh Cookie 轮换 access、refresh 和 CSRF Cookie。
     */
    @PostMapping("/refresh")
    public ApiResponse<LoginUser> refresh(HttpServletRequest request, HttpServletResponse response) {
        return ApiResponse.success(cookieSessionService.refreshSessionCookies(request, response));
    }

    /**
     * 租户用户找回密码发起接口，只生成一次性重置令牌，不直接修改密码。
     */
    @PostMapping("/password/forgot")
    public ApiResponse<Map<String, Object>> forgotPassword(@RequestBody Map<String, Object> body,
                                                           HttpServletRequest request) {
        authActionRateLimitService.checkAllowed("password-forgot", rateLimitIdentity(body.get("email")),
                request.getRemoteAddr());
        Map<String, Object> data = startPasswordRecoveryWithoutEnumeration(body, request);
        if (!shouldExposePasswordResetToken(request)) {
            data.remove("resetToken");
        }
        return ApiResponse.success(data);
    }

    /**
     * 租户用户找回密码确认接口，必须校验一次性令牌后才写入新的 BCrypt 摘要。
     */
    @PostMapping("/password/reset")
    public ApiResponse<Map<String, Object>> resetPassword(@RequestBody Map<String, Object> body,
                                                          HttpServletRequest request) {
        authActionRateLimitService.checkAllowed("password-reset", rateLimitIdentity(body.get("email")),
                request.getRemoteAddr());
        return ApiResponse.success(securityUsers.resetTenantPassword(
                body.get("email"), body.get("resetToken"), body.get("newPassword"),
                request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    /**
     * 退出登录接口，记录服务端审计后由前端清理本地会话；当前 JWT 不做服务端黑名单。
     */
    @PostMapping("/logout")
    public ApiResponse<Map<String, Object>> logout(Authentication authentication,
                                                   HttpServletRequest request,
                                                   HttpServletResponse response) {
        LoginUser loginUser = requireLoginUser(authentication);
        securityUsers.logout(loginUser, request.getRemoteAddr(), request.getHeader("User-Agent"));
        invalidateCurrentToken(request);
        invalidateCookieTokens(request);
        cookieSessionService.clearSessionCookies(response);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("loggedOut", true);
        return ApiResponse.success(data);
    }

    /**
     * 当前用户接口，前端刷新页面时可恢复用户身份和后台空间。
     */
    @GetMapping("/me")
    public ApiResponse<LoginUser> me(Authentication authentication) {
        return ApiResponse.success(requireLoginUser(authentication));
    }

    /**
     * 提取当前登录用户并做类型防御，避免异常安全上下文导致接口返回 500。
     */
    private LoginUser requireLoginUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
            throw new IllegalStateException("当前登录状态无效，请重新登录");
        }
        return (LoginUser) authentication.getPrincipal();
    }

    /**
     * 仅在显式测试配置和测试请求头同时存在时暴露重置令牌，生产响应始终不返回令牌原文。
     */
    private boolean shouldExposePasswordResetToken(HttpServletRequest request) {
        return exposePasswordResetToken && "true".equalsIgnoreCase(request.getHeader("X-Test-Expose-Reset-Token"));
    }

    /**
     * 规范化公开接口限流身份，空邮箱统一进入匿名桶，避免 String.valueOf(null) 变成普通账号文本。
     */
    private String rateLimitIdentity(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /**
     * 规范化可选注册文本，空白值统一使用业务默认值。
     */
    private String defaultText(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value.trim();
    }

    private Map<String, Object> toUserMap(SecurityUserRecord record) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", record.getUserId());
        data.put("tenantId", record.getTenantId());
        data.put("email", record.getEmail());
        data.put("name", record.getName());
        data.put("userType", record.getUserType());
        data.put("roleCode", record.getRoleCode());
        return data;
    }

    /**
     * 登出时只登记当前 Token 的不可逆摘要，避免旧 Token 继续访问且不把 Token 原文写入响应或审计。
     */
    private void invalidateCurrentToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        String token = extractBearerToken(header);
        if (token == null) {
            token = CookieSessionService.accessToken(request);
        }
        if (token == null) {
            return;
        }
        jwtTokenInvalidationService.invalidate(token, jwtTokenService.expiration(token));
    }

    /**
     * 登出时同时失效 refresh Cookie，避免退出后仍可用刷新凭据换取新 access。
     */
    private void invalidateCookieTokens(HttpServletRequest request) {
        String refreshToken = CookieSessionService.refreshToken(request);
        if (refreshToken != null) {
            jwtTokenInvalidationService.invalidate(refreshToken, jwtTokenService.expiration(refreshToken));
        }
    }

    /**
     * 发起密码找回时对外统一成功响应，避免不同账号状态形成邮箱枚举信号。
     */
    private Map<String, Object> startPasswordRecoveryWithoutEnumeration(Map<String, Object> body,
                                                                        HttpServletRequest request) {
        try {
            return securityUsers.startTenantPasswordRecovery(
                    body.get("email"), request.getRemoteAddr(), request.getHeader("User-Agent"));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("requested", true);
            return data;
        }
    }

    /**
     * 按大小写不敏感方式提取 Bearer Token，确保登出时能失效标准客户端传入的 token。
     */
    private String extractBearerToken(String header) {
        if (header == null || header.length() <= 7
                || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        return header.substring(7);
    }

    /**
     * 注册请求参数，使用结构化校验避免裸 Map 缺字段或格式错误进入注册服务。
     */
    public static class RegisterRequest {
        @Size(max = 64, message = "用户姓名不能超过 64 位")
        public String name;

        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 128, message = "邮箱不能超过 128 位")
        public String email;

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 128, message = "密码长度必须在 6 到 128 位之间")
        public String password;

        @Size(max = 128, message = "企业名称不能超过 128 位")
        public String tenantName;
    }

    /**
     * 登录请求参数，使用结构化校验在入口处拒绝缺失邮箱或密码的请求。
     */
    public static class LoginRequest {
        @NotBlank(message = "邮箱不能为空")
        @Email(message = "邮箱格式不正确")
        @Size(max = 128, message = "邮箱不能超过 128 位")
        public String email;

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 128, message = "密码长度必须在 6 到 128 位之间")
        public String password;
    }
}
