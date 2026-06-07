package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.CurrentUser;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.PlatformOpsEventService;
import com.aicode.saas.service.PlatformSystemHealthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 平台安全运维健康控制器，提供独立于租户运营工作台的只读健康摘要入口。
 */
@RestController
@RequestMapping("/api/platform/ops")
public class PlatformOpsHealthController {
    private final PlatformSystemHealthService platformSystemHealthService;
    private final PlatformOpsEventService platformOpsEventService;

    /**
     * 注入系统健康服务，控制器只负责平台身份校验和统一响应包装。
     */
    public PlatformOpsHealthController(PlatformSystemHealthService platformSystemHealthService) {
        this(platformSystemHealthService, null);
    }

    /**
     * 注入平台运维服务依赖，异常事件处理复用服务层权限和审计逻辑。
     */
    @Autowired
    public PlatformOpsHealthController(PlatformSystemHealthService platformSystemHealthService,
                                       PlatformOpsEventService platformOpsEventService) {
        this.platformSystemHealthService = platformSystemHealthService;
        this.platformOpsEventService = platformOpsEventService;
    }

    /**
     * 查询平台系统健康摘要，仅平台身份可访问，响应内容由健康服务保证只包含脱敏聚合状态。
     */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health(Authentication authentication) {
        LoginUser user = requirePlatformUser(authentication, "当前角色无权访问平台安全运维健康摘要");
        return ApiResponse.success(platformSystemHealthService.systemHealth(user.getUserId()));
    }

    /**
     * 处理平台异常事件状态，租户身份会在触发服务前被拒绝。
     */
    @PostMapping("/events/{eventId}/status")
    public ApiResponse<Map<String, Object>> handleEventStatus(@PathVariable Long eventId,
                                                              @RequestBody Map<String, Object> body,
                                                              Authentication authentication) {
        LoginUser user = requirePlatformUser(authentication, "当前角色无权处理平台异常事件");
        if (platformOpsEventService == null) {
            throw new IllegalStateException("平台异常事件服务不可用");
        }
        return ApiResponse.success(platformOpsEventService.handleEvent(user.getUserId(), user.getUserType(),
                user.getRoleCode(), eventId, stringValue(body, "status"), stringValue(body, "remark")));
    }

    /**
     * 校验调用方必须来自平台后台，避免租户用户绕过前端入口直接访问运维健康摘要。
     */
    private LoginUser requirePlatformUser(Authentication authentication, String message) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new AccessDeniedException(message);
        }
        LoginUser user;
        try {
            user = CurrentUser.from(authentication);
        } catch (ClassCastException ex) {
            throw new AccessDeniedException(message);
        }
        if (user == null || !"platform".equals(user.getUserType())) {
            throw new AccessDeniedException(message);
        }
        return user;
    }

    /**
     * 从请求体读取字符串字段，空请求体按未传处理，由服务层给出业务错误。
     */
    private String stringValue(Map<String, Object> body, String key) {
        if (body == null || !body.containsKey(key) || body.get(key) == null) {
            return null;
        }
        return String.valueOf(body.get(key));
    }
}
