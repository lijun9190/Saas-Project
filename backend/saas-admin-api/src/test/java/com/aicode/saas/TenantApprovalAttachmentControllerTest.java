package com.aicode.saas;

import com.aicode.saas.api.TenantApprovalAttachmentController;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantAttachmentService;
import com.aicode.saas.service.TenantProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户审批附件控制器测试，验证审批和附件入口迁出大控制器后仍保留租户边界与权限语义。
 */
class TenantApprovalAttachmentControllerTest {

    /**
     * 验证审批中心入口直接代理审批服务，审批通过和拒绝使用专用审批权限。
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
        when(approvalService.approve(88L, 10L, "tenant_admin", 301L, "同意")).thenReturn(approved);
        when(approvalService.reject(88L, 10L, "tenant_admin", 302L, "资料不足")).thenReturn(rejected);
        when(approvalService.withdraw(88L, 10L, 303L, "暂缓")).thenReturn(withdrawn);

        assertEquals(approvals, controller.approvals(tenantAuthentication(), "pending").getData());
        assertEquals(approved, controller.approveApproval(tenantAuthentication(), 301L,
                map("comment", "同意")).getData());
        assertEquals(rejected, controller.rejectApproval(tenantAuthentication(), 302L,
                map("comment", "资料不足")).getData());
        assertEquals(withdrawn, controller.withdrawApproval(tenantAuthentication(), 303L,
                map("comment", "暂缓")).getData());

        verify(tenantProfileService, times(4)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.approval.approve");
    }

    /**
     * 验证附件入口按职责代理附件服务，上传使用跟进权限，管理员删除使用专用权限。
     */
    @Test
    void shouldRouteAttachmentOperationsWithPermissions() throws Exception {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantAttachmentService attachmentService = mock(TenantAttachmentService.class);
        TenantApprovalAttachmentController controller = new TenantApprovalAttachmentController(
                rbacPermissionService, tenantProfileService, mock(TenantApprovalService.class), attachmentService);
        List<Map<String, Object>> attachments = Collections.singletonList(map("id", 701L));
        Map<String, Object> uploaded = map("id", 702L);
        TenantAttachmentService.DownloadFile downloaded = new TenantAttachmentService.DownloadFile(701L,
                "合同.pdf", "application/pdf", 5L,
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)));
        Map<String, Object> deleted = map("attachmentId", 701L, "deleted", true);
        MockMultipartFile file = new MockMultipartFile("file", "合同.pdf", "application/pdf",
                "hello".getBytes(StandardCharsets.UTF_8));
        when(attachmentService.attachments(88L, 10L, "tenant_admin", "customer", 42L)).thenReturn(attachments);
        when(attachmentService.uploadStream(eq(88L), eq(10L), eq("tenant_admin"), eq("customer"), eq(42L),
                eq("合同.pdf"), eq("application/pdf"), any(), eq(5L))).thenReturn(uploaded);
        when(attachmentService.downloadStream(88L, 10L, "tenant_admin", "customer", 42L, 701L)).thenReturn(downloaded);
        when(attachmentService.delete(88L, 10L, "tenant_admin", "customer", 42L, 701L)).thenReturn(deleted);

        assertEquals(attachments, controller.crmAttachments(tenantAuthentication(), "customer", 42L).getData());
        assertEquals(uploaded, controller.uploadCrmAttachment(tenantAuthentication(), "customer", 42L, file).getData());
        ResponseEntity<StreamingResponseBody> downloadResponse = controller.downloadCrmAttachment(
                tenantAuthentication(), "customer", 42L, 701L);
        assertEquals("application/pdf", downloadResponse.getHeaders().getContentType().toString());
        assertEquals(5L, downloadResponse.getHeaders().getContentLength());
        assertNotNull(downloadResponse.getHeaders().getContentDisposition().getFilename());
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        downloadResponse.getBody().writeTo(output);
        assertEquals("hello", output.toString("UTF-8"));
        assertEquals(deleted, controller.deleteCrmAttachment(tenantAuthentication(), "customer", 42L, 701L).getData());

        verify(tenantProfileService, times(4)).ensureTenantActive(88L);
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.attachment.delete");
        verify(attachmentService).uploadStream(eq(88L), eq(10L), eq("tenant_admin"), eq("customer"), eq(42L),
                eq("合同.pdf"), eq("application/pdf"), any(), eq(5L));
        verify(attachmentService).downloadStream(88L, 10L, "tenant_admin", "customer", 42L, 701L);
    }

    /**
     * 验证普通成员缺少附件删除专用权限时返回拒绝，且不会调用删除服务。
     */
    @Test
    void shouldRejectMemberWithoutAttachmentDeletePermission() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantAttachmentService attachmentService = mock(TenantAttachmentService.class);
        TenantApprovalAttachmentController controller = new TenantApprovalAttachmentController(
                rbacPermissionService, mock(TenantProfileService.class),
                mock(TenantApprovalService.class), attachmentService);
        doThrow(new AccessDeniedException("权限不足")).when(rbacPermissionService)
                .requirePermission("tenant", "member", "crm.attachment.delete");

        org.junit.jupiter.api.Assertions.assertThrows(AccessDeniedException.class,
                () -> controller.deleteCrmAttachment(tenantAuthentication("member"), "customer", 42L, 701L));

        verify(attachmentService, never()).delete(any(), any(), any(), any(), any(), any());
    }

    private Authentication tenantAuthentication() {
        return tenantAuthentication("tenant_admin");
    }

    /**
     * 构造指定租户角色的认证上下文，覆盖管理员成功和普通成员拒绝路径。
     */
    private Authentication tenantAuthentication(String roleCode) {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(10L, 88L, "tenant@example.com", "tenant", roleCode), "N/A");
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
