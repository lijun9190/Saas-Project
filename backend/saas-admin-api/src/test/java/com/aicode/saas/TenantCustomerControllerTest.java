package com.aicode.saas;

import com.aicode.saas.api.TenantCustomerController;
import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantCustomerContactCommandService;
import com.aicode.saas.service.TenantCustomerContactQueryService;
import com.aicode.saas.service.TenantCustomerNoteCommandService;
import com.aicode.saas.service.TenantCustomerPoolService;
import com.aicode.saas.service.TenantCustomerQueryService;
import com.aicode.saas.service.TenantObjectSharingService;
import com.aicode.saas.service.TenantProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户控制器测试，验证客户与协作入口从租户控制台大入口迁出后仍保持路径语义和权限断言。
 */
class TenantCustomerControllerTest {

    /**
     * 验证客户读入口只解析登录态租户边界并代理到客户查询服务。
     */
    @Test
    void shouldRouteCustomerReadOperationsToCustomerServices() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService queryService = mock(TenantCustomerQueryService.class);
        TenantCustomerController controller = controller(mock(RbacPermissionService.class), tenantProfileService,
                queryService, mock(TenantCustomerCommandService.class), mock(TenantObjectSharingService.class),
                mock(TenantCustomerPoolService.class));
        List<Map<String, Object>> customers = Collections.singletonList(map("customerId", 42L));
        Map<String, Object> page = map("total", 1L);
        Map<String, Object> detail = map("customerId", 42L, "name", "重点客户");
        when(queryService.tenantCustomers(88L, "acme", 10L, "tenant_admin")).thenReturn(customers);
        when(queryService.tenantCustomersPage(88L, "acme", "high", 2L, 20L, 10L, "tenant_admin"))
                .thenReturn(page);
        when(queryService.tenantCustomerDetail(88L, 42L, 10L, "tenant_admin")).thenReturn(detail);

        ApiResponse<List<Map<String, Object>>> listResponse = controller.customers(tenantAuthentication(), "acme");
        ApiResponse<Map<String, Object>> pageResponse = controller.customersPage(tenantAuthentication(), "acme",
                "high", 2L, 20L);
        ApiResponse<Map<String, Object>> detailResponse = controller.customerDetail(tenantAuthentication(), 42L);

        assertEquals(customers, listResponse.getData());
        assertEquals(page, pageResponse.getData());
        assertEquals(detail, detailResponse.getData());
        verify(tenantProfileService, times(3)).ensureTenantActive(88L);
    }

    /**
     * 验证客户协作、归属和删除入口保留原有权限码，并把可信租户与操作者身份传给服务层。
     */
    @Test
    void shouldRouteCustomerSharingOwnershipAndDeleteOperationsWithPermissions() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerCommandService commandService = mock(TenantCustomerCommandService.class);
        TenantObjectSharingService sharingService = mock(TenantObjectSharingService.class);
        TenantCustomerPoolService poolService = mock(TenantCustomerPoolService.class);
        TenantCustomerController controller = controller(rbacPermissionService, tenantProfileService,
                mock(TenantCustomerQueryService.class), commandService, sharingService, poolService);
        Map<String, Object> sharing = map("id", 7L);
        Map<String, Object> removed = map("sharingId", 7L, "removed", true);
        Map<String, Object> transferred = map("customerId", 42L, "toOwnerUserId", 11L);
        Map<String, Object> claimed = map("customerId", 42L, "poolStatus", "claimed");
        Map<String, Object> deleted = map("customerId", 42L, "deleted", true);
        when(sharingService.addSharing(88L, "customer", 42L, 11L, "edit", 10L)).thenReturn(sharing);
        when(sharingService.removeSharing(88L, "customer", 42L, 7L, 10L)).thenReturn(removed);
        when(commandService.transferTenantCustomer(88L, 10L, "tenant_admin", 42L,
                map("toOwnerUserId", 11L, "reason", "区域调整"))).thenReturn(transferred);
        when(poolService.claimPublicCustomer(88L, 10L, 42L)).thenReturn(claimed);
        when(commandService.deleteTenantCustomer(88L, 10L, 42L)).thenReturn(deleted);

        assertEquals(sharing, controller.addCrmObjectSharing(tenantAuthentication(), "customer", 42L,
                map("sharedUserId", 11L, "permission", "edit")).getData());
        assertEquals(removed, controller.removeCrmObjectSharing(tenantAuthentication(), "customer", 42L, 7L).getData());
        assertEquals(transferred, controller.transferCustomer(tenantAuthentication(), 42L,
                map("toOwnerUserId", 11L, "reason", "区域调整")).getData());
        assertEquals(claimed, controller.claimCustomerFromPublicPool(tenantAuthentication(), 42L).getData());
        assertEquals(deleted, controller.deleteCustomer(tenantAuthentication(), 42L).getData());

        verify(tenantProfileService, times(5)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(rbacPermissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "customer.delete");
    }

    /**
     * 验证客户备注删除入口保留客户管理权限，并把租户、操作者和备注编号交给服务层软删除。
     */
    @Test
    void shouldRouteCustomerNoteDeleteToNoteCommandServiceWithPermission() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerNoteCommandService noteCommandService = mock(TenantCustomerNoteCommandService.class);
        TenantCustomerController controller = controller(rbacPermissionService, tenantProfileService,
                mock(TenantCustomerQueryService.class), mock(TenantCustomerCommandService.class),
                noteCommandService, mock(TenantObjectSharingService.class), mock(TenantCustomerPoolService.class));
        Map<String, Object> deleted = map("noteId", 601L, "deleted", true);
        when(noteCommandService.deleteTenantCustomerNote(88L, 10L, "tenant_admin", 501L, 601L))
                .thenReturn(deleted);

        ApiResponse<Map<String, Object>> response = controller.deleteCustomerNote(tenantAuthentication(), 501L, 601L);

        assertEquals(deleted, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(noteCommandService).deleteTenantCustomerNote(88L, 10L, "tenant_admin", 501L, 601L);
    }

    /**
     * 构造客户控制器测试实例，未覆盖的客户关联服务使用 mock 保持构造范围完整。
     */
    private TenantCustomerController controller(RbacPermissionService rbacPermissionService,
                                                TenantProfileService tenantProfileService,
                                                TenantCustomerQueryService queryService,
                                                TenantCustomerCommandService commandService,
                                                TenantObjectSharingService sharingService,
                                                TenantCustomerPoolService poolService) {
        return new TenantCustomerController(rbacPermissionService, tenantProfileService, queryService, commandService,
                mock(TenantCustomerNoteCommandService.class), mock(TenantCustomerContactQueryService.class),
                mock(TenantCustomerContactCommandService.class), sharingService, poolService);
    }

    /**
     * 构造可注入客户备注命令服务的控制器测试实例，便于验证备注删除入口。
     */
    private TenantCustomerController controller(RbacPermissionService rbacPermissionService,
                                                TenantProfileService tenantProfileService,
                                                TenantCustomerQueryService queryService,
                                                TenantCustomerCommandService commandService,
                                                TenantCustomerNoteCommandService noteCommandService,
                                                TenantObjectSharingService sharingService,
                                                TenantCustomerPoolService poolService) {
        return new TenantCustomerController(rbacPermissionService, tenantProfileService, queryService, commandService,
                noteCommandService, mock(TenantCustomerContactQueryService.class),
                mock(TenantCustomerContactCommandService.class), sharingService, poolService);
    }

    private Authentication tenantAuthentication() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(10L, 88L, "tenant@example.com", "tenant", "tenant_admin"), "N/A");
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
