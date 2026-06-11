package com.aicode.saas;

import com.aicode.saas.api.PlatformConsoleController;
import com.aicode.saas.api.PlatformOpsHealthController;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.security.PlatformPermissionGuard;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 平台权限守卫测试，验证业务域映射、默认拒绝和控制器路由完整覆盖。
 */
class PlatformPermissionGuardTest {

    /**
     * 验证平台六类业务域使用稳定权限编码，避免读写接口落入错误权限范围。
     */
    @Test
    void shouldMapPlatformBusinessDomainsToExpectedPermissions() {
        PlatformPermissionGuard guard = new PlatformPermissionGuard(mock(RbacPermissionService.class));

        assertEquals(PlatformPermissionGuard.RBAC_MANAGE,
                guard.permissionFor("/api/platform/rbac/roles"));
        assertEquals(PlatformPermissionGuard.USER_MANAGE,
                guard.permissionFor("/api/platform/users/10/password"));
        assertEquals(PlatformPermissionGuard.PLAN_MANAGE,
                guard.permissionFor("/api/platform/plans/professional/entitlements"));
        assertEquals(PlatformPermissionGuard.ORDER_MANAGE,
                guard.permissionFor("/api/platform/orders/SO-001/handling"));
        assertEquals(PlatformPermissionGuard.AUDIT_VIEW,
                guard.permissionFor("/api/platform/ops/summary"));
        assertEquals(PlatformPermissionGuard.TENANT_MANAGE,
                guard.permissionFor("/api/platform/tenants/88/status"));
    }

    /**
     * 验证未登记平台路径不会回退到粗粒度平台角色，新增接口必须先进入权限矩阵。
     */
    @Test
    void shouldRejectUnregisteredPlatformRoute() {
        PlatformPermissionGuard guard = new PlatformPermissionGuard(mock(RbacPermissionService.class));
        UsernamePasswordAuthenticationToken authentication = platformAuthentication("platform_admin");

        assertNull(guard.permissionFor("/api/platform/unregistered"));
        assertThrows(AccessDeniedException.class,
                () -> guard.requirePermission(authentication, "/api/platform/unregistered"));
    }

    /**
     * 验证权限守卫只使用登录态平台角色调用 RBAC 服务，不信任请求参数提供的角色。
     */
    @Test
    void shouldRequirePermissionWithAuthenticatedPlatformRole() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformPermissionGuard guard = new PlatformPermissionGuard(rbacPermissionService);

        guard.requirePermission(platformAuthentication("platform_operator"), "/api/platform/orders");

        verify(rbacPermissionService).requirePermission(
                "platform", "platform_operator", PlatformPermissionGuard.ORDER_MANAGE);
    }

    /**
     * 验证当前两个平台控制器的全部公开路由都已进入显式矩阵，新增路由遗漏时测试立即失败。
     */
    @Test
    void shouldCoverEveryPlatformControllerRoute() {
        PlatformPermissionGuard guard = new PlatformPermissionGuard(mock(RbacPermissionService.class));

        for (String route : controllerRoutes(PlatformConsoleController.class, PlatformOpsHealthController.class)) {
            assertNotNull(guard.permissionFor(samplePath(route)), "平台路由未配置权限：" + route);
        }
    }

    /**
     * 从控制器注解提取全部平台路由，避免测试手工维护第二份接口清单。
     */
    private List<String> controllerRoutes(Class<?>... controllerTypes) {
        List<String> routes = new ArrayList<>();
        for (Class<?> controllerType : controllerTypes) {
            RequestMapping requestMapping = controllerType.getAnnotation(RequestMapping.class);
            String basePath = requestMapping == null || requestMapping.value().length == 0
                    ? "" : requestMapping.value()[0];
            for (Method method : controllerType.getDeclaredMethods()) {
                for (String path : methodPaths(method)) {
                    routes.add(basePath + path);
                }
            }
        }
        return routes;
    }

    /**
     * 读取单个控制器方法支持的映射注解，当前平台接口只使用五类标准 HTTP 映射。
     */
    private List<String> methodPaths(Method method) {
        if (method.isAnnotationPresent(GetMapping.class)) {
            return Arrays.asList(method.getAnnotation(GetMapping.class).value());
        }
        if (method.isAnnotationPresent(PostMapping.class)) {
            return Arrays.asList(method.getAnnotation(PostMapping.class).value());
        }
        if (method.isAnnotationPresent(PutMapping.class)) {
            return Arrays.asList(method.getAnnotation(PutMapping.class).value());
        }
        if (method.isAnnotationPresent(PatchMapping.class)) {
            return Arrays.asList(method.getAnnotation(PatchMapping.class).value());
        }
        if (method.isAnnotationPresent(DeleteMapping.class)) {
            return Arrays.asList(method.getAnnotation(DeleteMapping.class).value());
        }
        return java.util.Collections.emptyList();
    }

    /**
     * 将路径变量替换为普通编号，确保 Ant 风格矩阵按真实请求形式接受覆盖检查。
     */
    private String samplePath(String route) {
        return route.replaceAll("\\{[^/]+}", "1");
    }

    /**
     * 构造指定平台角色的认证对象，主体结构与 JWT 过滤器写入的登录态一致。
     */
    private UsernamePasswordAuthenticationToken platformAuthentication(String roleCode) {
        LoginUser user = new LoginUser(2L, null, "platform@example.test", "platform", roleCode);
        return new UsernamePasswordAuthenticationToken(user, null);
    }
}
