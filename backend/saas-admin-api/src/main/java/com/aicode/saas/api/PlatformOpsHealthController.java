package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.CurrentUser;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.PlatformSystemHealthService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 平台安全运维健康控制器，提供独立于租户运营工作台的只读健康摘要入口。
 */
@RestController
@RequestMapping("/api/platform/ops")
public class PlatformOpsHealthController {
    private final PlatformSystemHealthService platformSystemHealthService;

    /**
     * 注入系统健康服务，控制器只负责平台身份校验和统一响应包装。
     */
    public PlatformOpsHealthController(PlatformSystemHealthService platformSystemHealthService) {
        this.platformSystemHealthService = platformSystemHealthService;
    }

    /**
     * 查询平台系统健康摘要，仅平台身份可访问，响应内容由健康服务保证只包含脱敏聚合状态。
     */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health(Authentication authentication) {
        LoginUser user = requirePlatformUser(authentication);
        return ApiResponse.success(platformSystemHealthService.systemHealth(user.getUserId()));
    }

    /**
     * 校验调用方必须来自平台后台，避免租户用户绕过前端入口直接访问运维健康摘要。
     */
    private LoginUser requirePlatformUser(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new AccessDeniedException("当前角色无权访问平台安全运维健康摘要");
        }
        LoginUser user;
        try {
            user = CurrentUser.from(authentication);
        } catch (ClassCastException ex) {
            throw new AccessDeniedException("当前角色无权访问平台安全运维健康摘要");
        }
        if (user == null || !"platform".equals(user.getUserType())) {
            throw new AccessDeniedException("当前角色无权访问平台安全运维健康摘要");
        }
        return user;
    }
}
