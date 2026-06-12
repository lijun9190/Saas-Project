package com.aicode.saas.security;

import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * 租户请求统一守卫，集中解析登录态、校验租户状态并执行服务端权限断言。
 */
@Component
public class TenantRequestGuard {
    private final TenantProfileService tenantProfileService;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入租户状态和权限服务，控制器启动时即可验证核心安全依赖完整。
     */
    @Autowired
    public TenantRequestGuard(TenantProfileService tenantProfileService,
                              RbacPermissionService rbacPermissionService) {
        this.tenantProfileService = tenantProfileService;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 解析当前租户登录上下文并拒绝已停用企业继续访问租户接口。
     */
    public TenantContext requireActiveTenant(Authentication authentication) {
        TenantContext context = TenantContext.from(authentication);
        tenantProfileService.ensureTenantActive(context.getTenantId());
        return context;
    }

    /**
     * 按当前角色执行租户权限断言，前端菜单和按钮状态不参与授权判断。
     */
    public void requirePermission(TenantContext context, String permissionCode) {
        rbacPermissionService.requirePermission("tenant", context.getRoleCode(), permissionCode);
    }
}
