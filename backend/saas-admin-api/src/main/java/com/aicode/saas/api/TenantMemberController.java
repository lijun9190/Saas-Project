package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.TenantHandoverService;
import com.aicode.saas.service.TenantMemberService;
import com.aicode.saas.service.TenantOrgService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户成员控制器，承接成员、Owner、部门和停用前交接入口。
 */
@RestController
@RequestMapping("/api/tenant")
public class TenantMemberController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantMemberService tenantMemberService;
    private final TenantOrgService tenantOrgService;
    private final TenantHandoverService tenantHandoverService;

    /**
     * 强制注入成员域生产依赖，避免相关入口在首次请求时才暴露组件缺失。
     */
    @Autowired
    public TenantMemberController(TenantRequestGuard tenantRequestGuard,
                                  TenantMemberService tenantMemberService,
                                  TenantOrgService tenantOrgService,
                                  TenantHandoverService tenantHandoverService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.tenantMemberService = tenantMemberService;
        this.tenantOrgService = tenantOrgService;
        this.tenantHandoverService = tenantHandoverService;
    }

    /**
     * 查询当前租户成员列表。
     */
    @GetMapping("/members")
    public ApiResponse<List<Map<String, Object>>> members(Authentication authentication) {
        TenantContext context = context(authentication);
        return ApiResponse.success(tenantMemberService.tenantMembers(context.getTenantId()));
    }

    /**
     * 查询当前角色可选择的成员。
     */
    @GetMapping("/members/selectable")
    public ApiResponse<List<Map<String, Object>>> selectableMembers(Authentication authentication,
                                                                    @RequestParam(required = false) String scope,
                                                                    @RequestParam(required = false) Long departmentId,
                                                                    @RequestParam(required = false) String keyword,
                                                                    @RequestParam(required = false) Integer limit) {
        TenantContext context = context(authentication);
        return ApiResponse.success(tenantMemberService.selectableMembers(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), row("scope", scope, "departmentId", departmentId,
                        "keyword", keyword, "limit", limit)));
    }

    /**
     * 邀请租户成员，容量和真实成员关系由成员服务校验。
     */
    @PostMapping("/members")
    public ApiResponse<Map<String, Object>> inviteMember(Authentication authentication,
                                                         @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantMemberService.inviteTenantMember(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 启用或停用租户成员。
     */
    @PatchMapping("/members/{memberId}/status")
    public ApiResponse<Map<String, Object>> updateMemberStatus(Authentication authentication,
                                                               @PathVariable Long memberId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.status");
        return ApiResponse.success(tenantMemberService.updateTenantMemberStatus(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 调整租户成员角色。
     */
    @PatchMapping("/members/{memberId}/role")
    public ApiResponse<Map<String, Object>> updateMemberRole(Authentication authentication,
                                                             @PathVariable Long memberId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantMemberService.updateTenantMemberRole(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 邀请新的租户 Owner。
     */
    @PostMapping("/members/owners")
    public ApiResponse<Map<String, Object>> inviteOwner(Authentication authentication,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantMemberService.inviteTenantOwner(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 调整 Owner 状态并保护最后一个启用 Owner。
     */
    @PatchMapping("/members/{memberId}/owner-status")
    public ApiResponse<Map<String, Object>> updateOwnerStatus(Authentication authentication,
                                                              @PathVariable Long memberId,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantMemberService.updateTenantOwnerStatus(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 授予或降级 Owner 角色。
     */
    @PatchMapping("/members/{memberId}/owner-role")
    public ApiResponse<Map<String, Object>> updateOwnerRole(Authentication authentication,
                                                            @PathVariable Long memberId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantMemberService.updateTenantOwnerRole(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 原子转移 Owner，避免租户短暂无可用所有者。
     */
    @PostMapping("/members/{memberId}/owner-transfer")
    public ApiResponse<Map<String, Object>> transferOwner(Authentication authentication,
                                                          @PathVariable Long memberId,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantMemberService.transferTenantOwner(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 预检成员停用前需要交接的 CRM 数据。
     */
    @GetMapping("/members/{memberId}/handover-preview")
    public ApiResponse<Map<String, Object>> previewMemberHandover(Authentication authentication,
                                                                 @PathVariable Long memberId) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantHandoverService.previewMemberHandover(context.getTenantId(), memberId));
    }

    /**
     * 预览客户交接清单。
     */
    @GetMapping("/crm/customer-handoffs/preview")
    public ApiResponse<Map<String, Object>> previewCustomerHandoff(Authentication authentication,
                                                                   @RequestParam Long fromOwnerUserId) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.previewMemberHandover(context.getTenantId(),
                fromOwnerUserId));
    }

    /**
     * 创建客户交接批次。
     */
    @PostMapping("/crm/customer-handoffs")
    public ApiResponse<Map<String, Object>> createCustomerHandoff(Authentication authentication,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.handoverMemberCrmData(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 确认客户交接批次。
     */
    @PatchMapping("/crm/customer-handoffs/{handoffId}/confirm")
    public ApiResponse<Map<String, Object>> confirmCustomerHandoff(Authentication authentication,
                                                                   @PathVariable Long handoffId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.confirmHandover(context.getTenantId(),
                context.getUserId(), handoffId, body));
    }

    /**
     * 退回客户交接批次。
     */
    @PatchMapping("/crm/customer-handoffs/{handoffId}/reject")
    public ApiResponse<Map<String, Object>> rejectCustomerHandoff(Authentication authentication,
                                                                  @PathVariable Long handoffId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.rejectHandover(context.getTenantId(),
                context.getUserId(), handoffId, body));
    }

    /**
     * 查询租户部门列表。
     */
    @GetMapping("/departments")
    public ApiResponse<List<Map<String, Object>>> departments(Authentication authentication) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantOrgService.departments(context.getTenantId()));
    }

    /**
     * 查询当前角色可选择的部门。
     */
    @GetMapping("/departments/selectable")
    public ApiResponse<List<Map<String, Object>>> selectableDepartments(Authentication authentication,
                                                                        @RequestParam(required = false) String keyword,
                                                                        @RequestParam(required = false) Integer limit) {
        TenantContext context = context(authentication);
        return ApiResponse.success(tenantOrgService.selectableDepartments(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), row("keyword", keyword, "limit", limit)));
    }

    /**
     * 新增租户部门。
     */
    @PostMapping("/departments")
    public ApiResponse<Map<String, Object>> createDepartment(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantOrgService.createDepartment(context.getTenantId(), body));
    }

    /**
     * 调整成员所属部门。
     */
    @PatchMapping("/members/{memberId}/department")
    public ApiResponse<Map<String, Object>> assignMemberDepartment(Authentication authentication,
                                                                   @PathVariable Long memberId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = context(authentication);
        tenantRequestGuard.requirePermission(context, "member.manage");
        return ApiResponse.success(tenantOrgService.assignMemberDepartment(context.getTenantId(), memberId, body));
    }

    /**
     * 解析并校验当前租户登录上下文。
     */
    private TenantContext context(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 组装成员和部门选择器参数。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < values.length; index += 2) {
            result.put(String.valueOf(values[index]), values[index + 1]);
        }
        return result;
    }
}
