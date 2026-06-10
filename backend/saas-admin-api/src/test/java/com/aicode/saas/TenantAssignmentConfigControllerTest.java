package com.aicode.saas;

import com.aicode.saas.api.TenantAssignmentConfigController;
import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantAssignmentConfigService;
import com.aicode.saas.service.TenantProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户分配配置控制器测试，验证入口只使用登录态租户和分配管理权限。
 */
class TenantAssignmentConfigControllerTest {

    /**
     * 验证配置总览接口按当前租户查询，并禁止前端通过参数伪造租户边界。
     */
    @Test
    void shouldLoadAssignmentConfigOverviewWithTenantPermission() {
        TenantAssignmentConfigService configService = mock(TenantAssignmentConfigService.class);
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        when(configService.assignmentConfigOverview(88L, "lead", 11L)).thenReturn(row("tenantId", 88L));
        TenantAssignmentConfigController controller = new TenantAssignmentConfigController(permissionService,
                mock(TenantProfileService.class), configService);

        ApiResponse<Map<String, Object>> response = controller.assignmentConfigOverview(auth(), "lead", 11L);

        assertEquals(88L, response.getData().get("tenantId"));
        verify(permissionService).requirePermission("tenant", "tenant_admin", "crm.assignment.manage");
        verify(configService).assignmentConfigOverview(88L, "lead", 11L);
    }

    private Authentication auth() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(new LoginUser(10L, 88L, "admin@example.com", "tenant", "tenant_admin"));
        return authentication;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
