package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantAssignmentConfigService;
import com.aicode.saas.service.TenantProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 租户分配配置控制器，提供区域、队列、容量和规则影响的配置页总览入口。
 */
@RestController
@RequestMapping("/api/tenant/crm/assignment-config")
public class TenantAssignmentConfigController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantAssignmentConfigService assignmentConfigService;

    /**
     * 注入分配配置总览依赖，控制器负责租户上下文、权限断言和响应包装。
     */
    @Autowired
    public TenantAssignmentConfigController(TenantRequestGuard tenantRequestGuard,
                                            TenantAssignmentConfigService assignmentConfigService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.assignmentConfigService = assignmentConfigService;
    }

    /**
     * 保留旧控制器单测构造方式，生产装配仍只使用统一守卫构造器。
     */
    public TenantAssignmentConfigController(RbacPermissionService rbacPermissionService,
                                            TenantProfileService tenantProfileService,
                                            TenantAssignmentConfigService assignmentConfigService) {
        this(new TenantRequestGuard(tenantProfileService, rbacPermissionService), assignmentConfigService);
    }

    /**
     * 查询当前租户分配配置总览，租户编号只从登录态获取，前端参数仅作为规则预览筛选。
     */
    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> assignmentConfigOverview(Authentication authentication,
                                                                     @RequestParam(required = false) String objectScope,
                                                                     @RequestParam(required = false) Long queueId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(assignmentConfigService.assignmentConfigOverview(context.getTenantId(),
                objectScope, queueId));
    }

    /**
     * 解析并校验当前租户仍处于可用状态，停用企业不能继续维护分配规则。
     */
    private TenantContext tenantContext(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 执行服务端 RBAC 权限断言，配置页菜单隐藏不能替代接口权限。
     */
    private void requireTenantPermission(TenantContext context, String permissionCode) {
        tenantRequestGuard.requirePermission(context, permissionCode);
    }
}
