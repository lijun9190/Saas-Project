package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户控制器拆分结构测试，防止领域路由回流巨型控制器或重新复制安全守卫。
 */
class TenantControllerDecompositionTest {

    /**
     * 验证已拆分控制器统一使用租户请求守卫，生产构造器不使用可选注入。
     */
    @Test
    void shouldUseSharedGuardAndRequiredDomainDependencies() throws IOException {
        List<String> controllers = Arrays.asList(
                "TenantCustomerController.java",
                "TenantApprovalAttachmentController.java",
                "TenantBusinessConfigController.java",
                "TenantAssignmentConfigController.java",
                "TenantSalesContentController.java",
                "TenantMemberController.java",
                "TenantReportController.java"
        );

        for (String controller : controllers) {
            String source = apiSource(controller);
            assertTrue(source.contains("TenantRequestGuard"), controller);
            assertFalse(source.contains("@Autowired(required = false)"), controller);
        }
    }

    /**
     * 验证报表路由只由报表控制器持有，旧控制器仅保留无注解兼容方法。
     */
    @Test
    void shouldKeepReportRoutesOutOfLegacyConsoleController() throws IOException {
        String legacy = apiSource("TenantConsoleController.java");
        String report = apiSource("TenantReportController.java");

        assertFalse(legacy.matches("(?s).*@(Get|Post|Patch|Delete)Mapping\\(\"/crm/reports.*"));
        assertTrue(report.contains("@GetMapping(\"/reports/filters\")"));
        assertTrue(report.contains("@GetMapping(\"/reports/center/{reportType}\")"));
        assertTrue(report.contains("@PostMapping(\"/reports/{reportType}/export\")"));
        assertTrue(report.contains("@GetMapping(\"/reports/exports/{taskId}/download\")"));
    }

    /**
     * 验证成员、组织与交接路由只由成员控制器持有，避免旧控制器重复注册。
     */
    @Test
    void shouldKeepMemberRoutesOutOfLegacyConsoleController() throws IOException {
        String legacy = apiSource("TenantConsoleController.java");
        String member = apiSource("TenantMemberController.java");

        assertFalse(legacy.contains("@GetMapping(\"/members\")"));
        assertFalse(legacy.contains("@PostMapping(\"/members\")"));
        assertFalse(legacy.contains("@GetMapping(\"/departments\")"));
        assertFalse(legacy.contains("@PostMapping(\"/crm/customer-handoffs\")"));
        assertTrue(member.contains("@GetMapping(\"/members\")"));
        assertTrue(member.contains("@PostMapping(\"/members\")"));
        assertTrue(member.contains("@GetMapping(\"/departments\")"));
        assertTrue(member.contains("@PostMapping(\"/crm/customer-handoffs\")"));
    }

    /**
     * 验证统一守卫同时执行租户状态与角色权限校验。
     */
    @Test
    void shouldKeepTenantRequestGuardSecurityBoundary() throws IOException {
        String guard = securitySource("TenantRequestGuard.java");

        assertTrue(guard.contains("TenantContext.from(authentication)"));
        assertTrue(guard.contains("tenantProfileService.ensureTenantActive(context.getTenantId())"));
        assertTrue(guard.contains("rbacPermissionService.requirePermission(\"tenant\""));
    }

    /**
     * 按项目源码目录读取控制器文件。
     */
    private String apiSource(String fileName) throws IOException {
        return read(projectRoot().resolve("src/main/java/com/aicode/saas/api").resolve(fileName));
    }

    /**
     * 按项目源码目录读取安全组件文件。
     */
    private String securitySource(String fileName) throws IOException {
        return read(projectRoot().resolve("src/main/java/com/aicode/saas/security").resolve(fileName));
    }

    /**
     * 读取 UTF-8 源文件，避免平台默认编码影响中文注释测试。
     */
    private String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    /**
     * 返回后端模块根目录，兼容从仓库根目录或模块目录执行 Maven。
     */
    private Path projectRoot() {
        Path current = Paths.get("").toAbsolutePath().normalize();
        Path module = current.resolve("backend/saas-admin-api");
        return Files.exists(module) ? module : current;
    }
}
