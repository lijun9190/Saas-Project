package com.aicode.saas;

import com.aicode.saas.api.TenantApprovalAttachmentController;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantAttachmentService;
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
 * 租户审批附件控制器测试，验证审批和附件入口迁出大控制器后仍保留租户边界与权限语义。
 */
class TenantApprovalAttachmentControllerTest {

    /**
     * 验证审批中心入口直接代理审批服务，审批通过和拒绝仍保留机会管理权限断言。
     */
    @Test
    void shouldRouteApprovalOperationsWithPermissions() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        TenantApprovalAttachmentController controller = new TenantApprovalAttachmentController(
                rbacPermissionService, tenantProfileService, approvalService, mock(TenantAttachmentService.class));
        List<Map<String, Object>> approvals = Collections.singletonList(map("id", 301L));
        Map<String, Object> approved = map("id", 301L, "instanceStatus", "approved");
        Map<String, Object> rejected = map("id", 302L, "instanceStatus", "rejected");
        Map<String, Object> withdrawn = map("id", 303L, "instanceStatus", "withdrawn");
        when(approvalService.approvalCenterRows(88L, 10L, "tenant_admin", "pending")).thenReturn(approvals);
        when(approvalService.approve(88L, 10L, 301L, "同意")).thenReturn(approved);
        when(approvalService.reject(88L, 10L, 302L, "资料不足")).thenReturn(rejected);
        when(approvalService.withdraw(88L, 10L, 303L, "暂缓")).thenReturn(withdrawn);

        assertEquals(approvals, controller.approvals(tenantAuthentication(), "pending").getData());
        assertEquals(approved, controller.approveApproval(tenantAuthentication(), 301L,
                map("comment", "同意")).getData());
        assertEquals(rejected, controller.rejectApproval(tenantAuthentication(), 302L,
                map("comment", "资料不足")).getData());
        assertEquals(withdrawn, controller.withdrawApproval(tenantAuthentication(), 303L,
                map("comment", "暂缓")).getData());

        verify(tenantProfileService, times(4)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.opportunity.manage");
    }

    /**
     * 验证附件入口按原语义代理附件服务，上传和删除仍要求跟进管理权限。
     */
    @Test
    void shouldRouteAttachmentOperationsWithPermissions() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantAttachmentService attachmentService = mock(TenantAttachmentService.class);
        TenantApprovalAttachmentController controller = new TenantApprovalAttachmentController(
                rbacPermissionService, tenantProfileService, mock(TenantApprovalService.class), attachmentService);
        List<Map<String, Object>> attachments = Collections.singletonList(map("id", 701L));
        Map<String, Object> uploaded = map("id", 702L);
        Map<String, Object> downloaded = map("id", 701L, "fileName", "合同.pdf");
        Map<String, Object> deleted = map("attachmentId", 701L, "deleted", true);
        Map<String, Object> body = map("fileName", "合同.pdf", "contentType", "application/pdf");
        when(attachmentService.attachments(88L, 10L, "tenant_admin", "customer", 42L)).thenReturn(attachments);
        when(attachmentService.upload(88L, 10L, "tenant_admin", "customer", 42L, body)).thenReturn(uploaded);
        when(attachmentService.download(88L, 10L, "tenant_admin", "customer", 42L, 701L)).thenReturn(downloaded);
        when(attachmentService.delete(88L, 10L, "tenant_admin", "customer", 42L, 701L)).thenReturn(deleted);

        assertEquals(attachments, controller.crmAttachments(tenantAuthentication(), "customer", 42L).getData());
        assertEquals(uploaded, controller.uploadCrmAttachment(tenantAuthentication(), "customer", 42L, body).getData());
        assertEquals(downloaded, controller.downloadCrmAttachment(tenantAuthentication(), "customer", 42L, 701L).getData());
        assertEquals(deleted, controller.deleteCrmAttachment(tenantAuthentication(), "customer", 42L, 701L).getData());

        verify(tenantProfileService, times(4)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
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
