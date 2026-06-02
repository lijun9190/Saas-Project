package com.aicode.saas;

import com.aicode.saas.api.TenantConsoleController;
import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantCustomerHealthService;
import com.aicode.saas.service.TenantProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户健康度接口测试，验证租户控制器将登录态和筛选条件透传给健康度服务。
 */
class TenantCustomerHealthApiTest {

    /**
     * 验证健康度列表接口从登录态获取租户、用户和角色，不接受前端伪造租户。
     */
    @Test
    void shouldQueryCustomerHealthPageWithTenantContext() {
        TenantCustomerHealthService service = mock(TenantCustomerHealthService.class);
        when(service.customerHealthPage(eq(88L), eq(10L), eq("member"), any(), eq(2L), eq(20L)))
                .thenReturn(Collections.singletonMap("total", 1L));
        TenantConsoleController controller = controller(service);

        ApiResponse<Map<String, Object>> response = controller.customerHealthPage(auth(), "risk", 10L,
                "2026-06-01", 2, 20);

        assertEquals(0, response.getCode());
        assertEquals(1L, response.getData().get("total"));
        verify(service).customerHealthPage(eq(88L), eq(10L), eq("member"), any(), eq(2L), eq(20L));
    }

    /**
     * 验证单客户健康详情接口只传递路径客户编号，由服务层继续执行租户和负责人校验。
     */
    @Test
    void shouldQueryCustomerHealthDetailWithTenantContext() {
        TenantCustomerHealthService service = mock(TenantCustomerHealthService.class);
        when(service.customerHealthDetail(88L, 10L, "member", 501L))
                .thenReturn(Collections.singletonMap("customerId", 501L));
        TenantConsoleController controller = controller(service);

        ApiResponse<Map<String, Object>> response = controller.customerHealthDetail(auth(), 501L);

        assertEquals(501L, response.getData().get("customerId"));
        verify(service).customerHealthDetail(88L, 10L, "member", 501L);
    }

    /**
     * 验证续约风险接口复用健康度服务的风险识别口径和当前用户数据范围。
     */
    @Test
    void shouldQueryRenewalRisksWithTenantContext() {
        TenantCustomerHealthService service = mock(TenantCustomerHealthService.class);
        when(service.renewalRisks(eq(88L), eq(10L), eq("member"), any()))
                .thenReturn(Collections.singletonList(Collections.singletonMap("riskLevel", "high")));
        TenantConsoleController controller = controller(service);

        ApiResponse<java.util.List<Map<String, Object>>> response = controller.renewalRisks(auth(), "high", 10L);

        assertEquals(1, response.getData().size());
        assertEquals("high", response.getData().get(0).get("riskLevel"));
        verify(service).renewalRisks(eq(88L), eq(10L), eq("member"), any());
    }

    private TenantConsoleController controller(TenantCustomerHealthService service) {
        TenantProfileService profileService = mock(TenantProfileService.class);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class),
                null, profileService);
        controller.setTenantCustomerHealthService(service);
        return controller;
    }

    private Authentication auth() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(new LoginUser(10L, 88L, "u@example.com", "tenant", "member"));
        return authentication;
    }
}
