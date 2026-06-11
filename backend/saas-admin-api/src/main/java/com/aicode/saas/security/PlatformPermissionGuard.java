package com.aicode.saas.security;

import com.aicode.saas.service.RbacPermissionService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 平台接口权限守卫，使用集中路径矩阵把平台路由映射到细粒度 RBAC 权限。
 */
@Component
public class PlatformPermissionGuard {
    public static final String TENANT_MANAGE = "platform.tenant.manage";
    public static final String USER_MANAGE = "platform.user.manage";
    public static final String ORDER_MANAGE = "platform.order.manage";
    public static final String PLAN_MANAGE = "platform.plan.manage";
    public static final String AUDIT_VIEW = "platform.audit.view";
    public static final String RBAC_MANAGE = "platform.rbac.manage";

    private final RbacPermissionService rbacPermissionService;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final List<RoutePermission> routePermissions;

    /**
     * 注入 RBAC 服务并建立平台接口权限矩阵，具体业务域优先于通用租户运营路径匹配。
     */
    public PlatformPermissionGuard(RbacPermissionService rbacPermissionService) {
        this.rbacPermissionService = rbacPermissionService;
        this.routePermissions = buildRoutePermissions();
    }

    /**
     * 校验当前平台登录人是否具备请求路径对应权限，未登记的新路由默认拒绝。
     */
    public void requirePermission(Authentication authentication, String requestPath) {
        LoginUser user = platformUser(authentication);
        String permissionCode = permissionFor(requestPath);
        if (permissionCode == null) {
            throw new AccessDeniedException("平台接口尚未配置权限矩阵");
        }
        rbacPermissionService.requirePermission("platform", user.getRoleCode(), permissionCode);
    }

    /**
     * 查询指定平台路径对应的权限编码，供拦截器和矩阵完整性测试复用。
     */
    public String permissionFor(String requestPath) {
        String normalizedPath = normalizePath(requestPath);
        for (RoutePermission routePermission : routePermissions) {
            if (routePermission.matches(pathMatcher, normalizedPath)) {
                return routePermission.permissionCode;
            }
        }
        return null;
    }

    /**
     * 返回只读矩阵快照，测试可核对所有控制器路由都已显式登记。
     */
    public List<String> registeredPatterns() {
        List<String> patterns = new ArrayList<>();
        for (RoutePermission routePermission : routePermissions) {
            patterns.addAll(routePermission.patterns);
        }
        return Collections.unmodifiableList(patterns);
    }

    /**
     * 校验认证主体必须是平台用户，防止测试或非标准调用绕过平台身份边界。
     */
    private LoginUser platformUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
            throw new AccessDeniedException("当前身份无权访问平台接口");
        }
        LoginUser user = (LoginUser) authentication.getPrincipal();
        if (!"platform".equals(user.getUserType()) || user.getRoleCode() == null) {
            throw new AccessDeniedException("当前身份无权访问平台接口");
        }
        return user;
    }

    /**
     * 构建平台接口权限矩阵，所有前缀均来自当前平台控制器公开路由。
     */
    private List<RoutePermission> buildRoutePermissions() {
        List<RoutePermission> routes = new ArrayList<>();
        routes.add(route(RBAC_MANAGE, "/api/platform/rbac/**"));
        routes.add(route(USER_MANAGE, "/api/platform/users", "/api/platform/users/**"));
        routes.add(route(PLAN_MANAGE, "/api/platform/plans", "/api/platform/plans/**"));
        routes.add(route(ORDER_MANAGE,
                "/api/platform/orders", "/api/platform/orders/**",
                "/api/platform/refunds/**",
                "/api/platform/payment-reconciliation/**",
                "/api/platform/trial-operation/**"));
        routes.add(route(AUDIT_VIEW,
                "/api/platform/audit-logs", "/api/platform/audit-logs/**",
                "/api/platform/login-logs", "/api/platform/login-logs/**",
                "/api/platform/health", "/api/platform/health/**",
                "/api/platform/ops", "/api/platform/ops/**"));
        routes.add(route(TENANT_MANAGE,
                "/api/platform/overview", "/api/platform/overview/**",
                "/api/platform/tenant-health/**",
                "/api/platform/usage-trend/**",
                "/api/platform/feature-usage/**",
                "/api/platform/customer-success/**",
                "/api/platform/retention/**",
                "/api/platform/tenants", "/api/platform/tenants/**",
                "/api/platform/tenant-delivery/**",
                "/api/platform/pilot-release/**",
                "/api/platform/pilot-feedback/**",
                "/api/platform/pilot-acceptance/**",
                "/api/platform/subscription-expiries", "/api/platform/subscription-expiries/**",
                "/api/platform/commercial-subscriptions", "/api/platform/commercial-subscriptions/**",
                "/api/platform/commercial-billing/**"));
        return Collections.unmodifiableList(routes);
    }

    /**
     * 创建同一权限下的路径规则，保持矩阵声明紧凑且可读。
     */
    private RoutePermission route(String permissionCode, String... patterns) {
        return new RoutePermission(permissionCode, Arrays.asList(patterns));
    }

    /**
     * 规范化请求路径，避免查询参数或末尾斜杠影响权限匹配。
     */
    private String normalizePath(String requestPath) {
        if (requestPath == null) {
            return "";
        }
        String normalized = requestPath.trim();
        int queryIndex = normalized.indexOf('?');
        if (queryIndex >= 0) {
            normalized = normalized.substring(0, queryIndex);
        }
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    /**
     * 单项平台路由权限规则，支持一个业务权限覆盖多个稳定路径前缀。
     */
    private static class RoutePermission {
        private final String permissionCode;
        private final List<String> patterns;

        private RoutePermission(String permissionCode, List<String> patterns) {
            this.permissionCode = permissionCode;
            this.patterns = patterns;
        }

        /**
         * 判断请求路径是否命中当前规则中的任一模式。
         */
        private boolean matches(AntPathMatcher pathMatcher, String requestPath) {
            for (String pattern : patterns) {
                if (pathMatcher.match(pattern, requestPath)) {
                    return true;
                }
            }
            return false;
        }
    }
}
