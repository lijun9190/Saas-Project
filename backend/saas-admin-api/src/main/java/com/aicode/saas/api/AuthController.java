package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.JwtTokenInvalidationService;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.security.SecurityUserRecord;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.AuthRegistrationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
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

    /**
     * 注入安全用户和 JWT 服务，用于完成登录闭环。
     */
    public AuthController(SecurityUsers securityUsers,
                          JwtTokenService jwtTokenService,
                          JwtTokenInvalidationService jwtTokenInvalidationService,
                          AuthRegistrationService authRegistrationService) {
        this.securityUsers = securityUsers;
        this.jwtTokenService = jwtTokenService;
        this.jwtTokenInvalidationService = jwtTokenInvalidationService;
        this.authRegistrationService = authRegistrationService;
    }

    /**
     * 租户用户注册接口，注册成功后直接创建企业 owner 身份并返回 JWT。
     */
    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        SecurityUserRecord record = authRegistrationService.registerTenantOwner(
                body.getOrDefault("name", "新用户"),
                body.get("email"),
                body.get("password"),
                body.getOrDefault("tenantName", body.getOrDefault("name", "新用户") + "的企业"));
        LoginUser loginUser = new LoginUser(record.getUserId(), record.getTenantId(),
                record.getEmail(), record.getUserType(), record.getRoleCode());
        Map<String, Object> data = toUserMap(record);
        data.put("token", jwtTokenService.createToken(loginUser));
        return ApiResponse.success(data);
    }

    /**
     * 登录接口，校验密码后返回 JWT 和用户身份信息。
     */
    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Map<String, String> body,
                                                  HttpServletRequest request) {
        SecurityUserRecord record = securityUsers.login(body.get("email"), body.get("password"),
                request.getRemoteAddr(), request.getHeader("User-Agent"));
        LoginUser loginUser = new LoginUser(record.getUserId(), record.getTenantId(),
                record.getEmail(), record.getUserType(), record.getRoleCode());
        Map<String, Object> data = toUserMap(record);
        data.put("token", jwtTokenService.createToken(loginUser));
        return ApiResponse.success(data);
    }

    /**
     * 租户用户找回密码接口，本轮不生成找回 Token，只校验邮箱归属后重置为新的 BCrypt 摘要。
     */
    @PostMapping("/password/forgot")
    public ApiResponse<Map<String, Object>> forgotPassword(@RequestBody Map<String, Object> body,
                                                           HttpServletRequest request) {
        return ApiResponse.success(securityUsers.recoverTenantPassword(
                body.get("email"), body.get("newPassword"),
                request.getRemoteAddr(), request.getHeader("User-Agent")));
    }

    /**
     * 退出登录接口，记录服务端审计后由前端清理本地会话；当前 JWT 不做服务端黑名单。
     */
    @PostMapping("/logout")
    public ApiResponse<Map<String, Object>> logout(Authentication authentication,
                                                   HttpServletRequest request) {
        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        securityUsers.logout(loginUser, request.getRemoteAddr(), request.getHeader("User-Agent"));
        invalidateCurrentToken(request);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("loggedOut", true);
        return ApiResponse.success(data);
    }

    /**
     * 当前用户接口，前端刷新页面时可恢复用户身份和后台空间。
     */
    @GetMapping("/me")
    public ApiResponse<LoginUser> me(Authentication authentication) {
        return ApiResponse.success((LoginUser) authentication.getPrincipal());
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
        if (header == null || !header.startsWith("Bearer ")) {
            return;
        }
        String token = header.substring(7);
        jwtTokenInvalidationService.invalidate(token, jwtTokenService.expiration(token));
    }
}
