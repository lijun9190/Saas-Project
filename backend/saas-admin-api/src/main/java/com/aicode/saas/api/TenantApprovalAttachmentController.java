package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantAttachmentService;
import com.aicode.saas.service.TenantProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 租户审批附件控制器，承接审批中心和通用业务附件的薄入口编排。
 */
@RestController
@RequestMapping("/api/tenant")
public class TenantApprovalAttachmentController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantApprovalService tenantApprovalService;
    private final TenantAttachmentService tenantAttachmentService;

    /**
     * 注入审批和附件入口所需服务，业务状态联动和文件治理继续保留在领域服务中。
     */
    @Autowired
    public TenantApprovalAttachmentController(TenantRequestGuard tenantRequestGuard,
                                              TenantApprovalService tenantApprovalService,
                                              TenantAttachmentService tenantAttachmentService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.tenantApprovalService = tenantApprovalService;
        this.tenantAttachmentService = tenantAttachmentService;
    }

    /**
     * 保留旧控制器单测构造方式，生产装配仍只使用统一守卫构造器。
     */
    public TenantApprovalAttachmentController(RbacPermissionService rbacPermissionService,
                                              TenantProfileService tenantProfileService,
                                              TenantApprovalService tenantApprovalService,
                                              TenantAttachmentService tenantAttachmentService) {
        this(new TenantRequestGuard(tenantProfileService, rbacPermissionService), tenantApprovalService,
                tenantAttachmentService);
    }

    /**
     * 查询租户审批中心列表，普通成员范围由审批服务按登录态收敛。
     */
    @GetMapping("/crm/approvals")
    public ApiResponse<List<Map<String, Object>>> approvals(Authentication authentication,
                                                            @RequestParam(required = false) String scope) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantApprovalService.approvalCenterRows(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), scope));
    }

    /**
     * 审批通过当前租户审批实例，控制器和服务层分别校验权限与实际审批资格。
     */
    @PostMapping("/crm/approvals/{approvalId}/approve")
    public ApiResponse<Map<String, Object>> approveApproval(Authentication authentication,
                                                            @PathVariable Long approvalId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.approval.approve");
        return ApiResponse.success(tenantApprovalService.approve(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), approvalId, comment(body)));
    }

    /**
     * 审批拒绝当前租户审批实例，拒绝意见进入审批操作记录。
     */
    @PostMapping("/crm/approvals/{approvalId}/reject")
    public ApiResponse<Map<String, Object>> rejectApproval(Authentication authentication,
                                                           @PathVariable Long approvalId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.approval.approve");
        return ApiResponse.success(tenantApprovalService.reject(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), approvalId, comment(body)));
    }

    /**
     * 撤回本人发起的待处理审批，发起人校验由审批服务执行。
     */
    @PostMapping("/crm/approvals/{approvalId}/withdraw")
    public ApiResponse<Map<String, Object>> withdrawApproval(Authentication authentication,
                                                             @PathVariable Long approvalId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantApprovalService.withdraw(context.getTenantId(), context.getUserId(),
                approvalId, comment(body)));
    }

    /**
     * 查询业务对象附件列表，读取权限由附件服务按对象类型和角色范围校验。
     */
    @GetMapping("/crm/{objectType}/{objectId}/attachments")
    public ApiResponse<List<Map<String, Object>>> crmAttachments(Authentication authentication,
                                                                 @PathVariable String objectType,
                                                                 @PathVariable Long objectId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantAttachmentService.attachments(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId));
    }

    /**
     * 上传业务对象附件，前端使用 multipart 文件流，存储键由服务端生成。
     */
    @PostMapping(value = "/crm/{objectType}/{objectId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> uploadCrmAttachment(Authentication authentication,
                                                                @PathVariable String objectType,
                                                                @PathVariable Long objectId,
                                                                @RequestParam("file") MultipartFile file) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(uploadAttachmentFile(context, objectType, objectId, file));
    }

    /**
     * 下载业务对象附件，服务层按业务对象范围鉴权后以流式响应写出文件内容。
     */
    @GetMapping("/crm/{objectType}/{objectId}/attachments/{attachmentId}/download")
    public ResponseEntity<StreamingResponseBody> downloadCrmAttachment(Authentication authentication,
                                                                       @PathVariable String objectType,
                                                                       @PathVariable Long objectId,
                                                                       @PathVariable Long attachmentId) {
        TenantContext context = tenantContext(authentication);
        TenantAttachmentService.DownloadFile downloadFile = tenantAttachmentService.downloadStream(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId, attachmentId);
        return downloadResponse(downloadFile);
    }

    /**
     * 删除业务对象附件，仅专用删除权限可进入，服务层继续校验租户和对象数据范围。
     */
    @DeleteMapping("/crm/{objectType}/{objectId}/attachments/{attachmentId}")
    public ApiResponse<Map<String, Object>> deleteCrmAttachment(Authentication authentication,
                                                                @PathVariable String objectType,
                                                                @PathVariable Long objectId,
                                                                @PathVariable Long attachmentId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.attachment.delete");
        return ApiResponse.success(tenantAttachmentService.delete(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), objectType, objectId, attachmentId));
    }

    /**
     * 解析租户登录上下文并校验租户仍启用，避免停用企业继续访问审批或附件。
     */
    private TenantContext tenantContext(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 统一执行租户权限断言，保障写操作安全边界在后端生效。
     */
    private void requireTenantPermission(TenantContext context, String permissionCode) {
        tenantRequestGuard.requirePermission(context, permissionCode);
    }

    /**
     * 读取审批意见，空请求体或空字段交给审批服务使用默认说明。
     */
    private String comment(Map<String, Object> body) {
        return body == null ? null : String.valueOf(body.get("comment"));
    }

    /**
     * 将 multipart 文件流交给附件服务，控制器不读取完整字节数组。
     */
    private Map<String, Object> uploadAttachmentFile(TenantContext context, String objectType, Long objectId,
                                                     MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        try {
            return tenantAttachmentService.uploadStream(context.getTenantId(), context.getUserId(),
                    context.getRoleCode(), objectType, objectId, file.getOriginalFilename(), file.getContentType(),
                    file.getInputStream(), file.getSize());
        } catch (IOException ex) {
            throw new IllegalStateException("文件上传失败，请稍后重试", ex);
        }
    }

    /**
     * 构造附件下载响应，强制 attachment 处置并通过 StreamingResponseBody 写出内容。
     */
    private ResponseEntity<StreamingResponseBody> downloadResponse(TenantAttachmentService.DownloadFile downloadFile) {
        StreamingResponseBody body = outputStream -> {
            try (InputStream inputStream = downloadFile.getInputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, read);
                }
            }
        };
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(downloadFileName(downloadFile), StandardCharsets.UTF_8)
                .build());
        headers.setContentLength(Math.max(0L, downloadFile.getFileSize()));
        headers.setContentType(downloadMediaType(downloadFile.getContentType()));
        return ResponseEntity.ok().headers(headers).body(body);
    }

    /**
     * 返回稳定下载文件名，附件元数据异常缺失时使用安全兜底名。
     */
    private String downloadFileName(TenantAttachmentService.DownloadFile downloadFile) {
        String fileName = downloadFile.getFileName();
        return fileName == null || fileName.trim().isEmpty() ? "attachment.bin" : fileName;
    }

    /**
     * 解析服务端保存的 MIME，非法值兜底为二进制下载类型。
     */
    private MediaType downloadMediaType(String contentType) {
        try {
            return contentType == null || contentType.trim().isEmpty()
                    ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
