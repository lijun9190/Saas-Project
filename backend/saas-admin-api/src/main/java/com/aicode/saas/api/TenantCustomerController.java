package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantCustomerContactCommandService;
import com.aicode.saas.service.TenantCustomerContactQueryService;
import com.aicode.saas.service.TenantCustomerNoteCommandService;
import com.aicode.saas.service.TenantCustomerPoolService;
import com.aicode.saas.service.TenantCustomerQueryService;
import com.aicode.saas.service.TenantObjectSharingService;
import com.aicode.saas.service.TenantProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 租户客户控制器，承接客户列表、详情、联系人、协作人和归属动作等客户域入口。
 */
@RestController
@RequestMapping("/api/tenant")
public class TenantCustomerController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantCustomerQueryService tenantCustomerQueryService;
    private final TenantCustomerCommandService tenantCustomerCommandService;
    private final TenantCustomerNoteCommandService tenantCustomerNoteCommandService;
    private final TenantCustomerContactQueryService tenantCustomerContactQueryService;
    private final TenantCustomerContactCommandService tenantCustomerContactCommandService;
    private final TenantObjectSharingService tenantObjectSharingService;
    private final TenantCustomerPoolService tenantCustomerPoolService;

    /**
     * 注入客户域入口所需服务，控制器只保留认证上下文、权限断言和响应包装。
     */
    @Autowired
    public TenantCustomerController(TenantRequestGuard tenantRequestGuard,
                                    TenantCustomerQueryService tenantCustomerQueryService,
                                    TenantCustomerCommandService tenantCustomerCommandService,
                                    TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                    TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                    TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                    TenantObjectSharingService tenantObjectSharingService,
                                    TenantCustomerPoolService tenantCustomerPoolService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.tenantCustomerQueryService = tenantCustomerQueryService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerNoteCommandService = tenantCustomerNoteCommandService;
        this.tenantCustomerContactQueryService = tenantCustomerContactQueryService;
        this.tenantCustomerContactCommandService = tenantCustomerContactCommandService;
        this.tenantObjectSharingService = tenantObjectSharingService;
        this.tenantCustomerPoolService = tenantCustomerPoolService;
    }

    /**
     * 保留旧控制器单测构造方式，生产装配仍只使用统一守卫构造器。
     */
    public TenantCustomerController(RbacPermissionService rbacPermissionService,
                                    TenantProfileService tenantProfileService,
                                    TenantCustomerQueryService tenantCustomerQueryService,
                                    TenantCustomerCommandService tenantCustomerCommandService,
                                    TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                    TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                    TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                    TenantObjectSharingService tenantObjectSharingService,
                                    TenantCustomerPoolService tenantCustomerPoolService) {
        this(new TenantRequestGuard(tenantProfileService, rbacPermissionService), tenantCustomerQueryService,
                tenantCustomerCommandService, tenantCustomerNoteCommandService, tenantCustomerContactQueryService,
                tenantCustomerContactCommandService, tenantObjectSharingService, tenantCustomerPoolService);
    }

    /**
     * 查询客户列表，租户编号和角色范围都来自服务端登录态。
     */
    @GetMapping("/crm/customers")
    public ApiResponse<List<Map<String, Object>>> customers(Authentication authentication,
                                                            @RequestParam(required = false) String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerQueryService.tenantCustomers(context.getTenantId(), keyword,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 分页查询客户列表，分页和筛选参数只作为当前租户范围内的查询条件。
     */
    @GetMapping("/crm/customers/page")
    public ApiResponse<Map<String, Object>> customersPage(Authentication authentication,
                                                          @RequestParam(required = false) String keyword,
                                                          @RequestParam(required = false) String priority,
                                                          @RequestParam(defaultValue = "1") long page,
                                                          @RequestParam(defaultValue = "10") long pageSize) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerQueryService.tenantCustomersPage(context.getTenantId(),
                keyword, priority, page, pageSize, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户详情，服务层继续负责客户可见范围和 360 聚合。
     */
    @GetMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> customerDetail(Authentication authentication,
                                                           @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerQueryService.tenantCustomerDetail(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户时间线，按当前租户和当前角色范围读取客户事件。
     */
    @GetMapping("/crm/customers/{customerId}/timeline")
    public ApiResponse<List<Map<String, Object>>> customerTimeline(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerQueryService.tenantCustomerTimeline(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 新增客户内部备注，控制器保留客户管理权限断言。
     */
    @PostMapping("/crm/customers/{customerId}/notes")
    public ApiResponse<Map<String, Object>> createCustomerNote(Authentication authentication,
                                                               @PathVariable Long customerId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerNoteCommandService.createTenantCustomerNote(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 删除客户内部备注，服务层使用软删除保留误删恢复和审计追溯所需数据。
     */
    @DeleteMapping("/crm/customers/{customerId}/notes/{noteId}")
    public ApiResponse<Map<String, Object>> deleteCustomerNote(Authentication authentication,
                                                               @PathVariable Long customerId,
                                                               @PathVariable Long noteId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerNoteCommandService.deleteTenantCustomerNote(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, noteId));
    }

    /**
     * 查询业务对象协作人列表，当前先迁移客户页使用的通用协作入口。
     */
    @GetMapping("/crm/{objectType}/{objectId}/sharings")
    public ApiResponse<List<Map<String, Object>>> crmObjectSharings(Authentication authentication,
                                                                    @PathVariable String objectType,
                                                                    @PathVariable Long objectId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantObjectSharingService.sharings(context.getTenantId(), objectType, objectId));
    }

    /**
     * 新增业务对象协作人，操作者编号和租户边界不接受前端覆盖。
     */
    @PostMapping("/crm/{objectType}/{objectId}/sharings")
    public ApiResponse<Map<String, Object>> addCrmObjectSharing(Authentication authentication,
                                                                @PathVariable String objectType,
                                                                @PathVariable Long objectId,
                                                                @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        Object permissionValue = body.get("permission");
        String permission = permissionValue == null || String.valueOf(permissionValue).trim().isEmpty()
                ? "read" : String.valueOf(permissionValue).trim();
        return ApiResponse.success(tenantObjectSharingService.addSharing(context.getTenantId(), objectType,
                objectId, longValue(body.get("sharedUserId"), "协作人不能为空"), permission, context.getUserId()));
    }

    /**
     * 移除业务对象协作人，服务层采用停用语义保留历史。
     */
    @DeleteMapping("/crm/{objectType}/{objectId}/sharings/{sharingId}")
    public ApiResponse<Map<String, Object>> removeCrmObjectSharing(Authentication authentication,
                                                                   @PathVariable String objectType,
                                                                   @PathVariable Long objectId,
                                                                   @PathVariable Long sharingId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(tenantObjectSharingService.removeSharing(context.getTenantId(), objectType,
                objectId, sharingId, context.getUserId()));
    }

    /**
     * 查询客户联系人，读取范围由联系人查询服务按客户和角色收敛。
     */
    @GetMapping("/crm/customers/{customerId}/contacts")
    public ApiResponse<List<Map<String, Object>>> customerContacts(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerContactQueryService.tenantCustomerContacts(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 新增客户联系人，客户编号来自路径并由服务层校验租户归属。
     */
    @PostMapping("/crm/customers/{customerId}/contacts")
    public ApiResponse<Map<String, Object>> createCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(tenantCustomerContactCommandService.createTenantCustomerContact(
                context.getTenantId(), context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 编辑客户联系人，租户、客户和联系人边界都由路径和登录态共同确定。
     */
    @PatchMapping("/crm/customers/{customerId}/contacts/{contactId}")
    public ApiResponse<Map<String, Object>> updateCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @PathVariable Long contactId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(tenantCustomerContactCommandService.updateTenantCustomerContact(
                context.getTenantId(), context.getUserId(), context.getRoleCode(), customerId, contactId, body));
    }

    /**
     * 删除客户联系人，删除权限和租户边界在后端统一执行。
     */
    @DeleteMapping("/crm/customers/{customerId}/contacts/{contactId}")
    public ApiResponse<Map<String, Object>> deleteCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @PathVariable Long contactId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(tenantCustomerContactCommandService.deleteTenantCustomerContact(
                context.getTenantId(), context.getUserId(), context.getRoleCode(), customerId, contactId));
    }

    /**
     * 直接新增客户，容量、负责人归属和字段规则继续由客户命令服务处理。
     */
    @PostMapping("/crm/customers")
    public ApiResponse<Map<String, Object>> createCustomer(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerCommandService.createTenantCustomer(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 编辑客户基础资料，控制器不接受前端覆盖租户编号。
     */
    @PatchMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> updateCustomer(Authentication authentication,
                                                           @PathVariable Long customerId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerCommandService.updateTenantCustomer(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 转移客户负责人，普通成员限制和负责人历史由服务层统一维护。
     */
    @PostMapping("/crm/customers/{customerId}/transfer")
    public ApiResponse<Map<String, Object>> transferCustomer(Authentication authentication,
                                                             @PathVariable Long customerId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerCommandService.transferTenantCustomer(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 将客户放入公海，原因字段仅作为服务层审计说明。
     */
    @PostMapping("/crm/customers/{customerId}/public-pool")
    public ApiResponse<Map<String, Object>> enterCustomerPublicPool(Authentication authentication,
                                                                    @PathVariable Long customerId,
                                                                    @RequestBody(required = false) Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerPoolService.enterPublicPool(context.getTenantId(),
                context.getUserId(), customerId, optionalString(body == null ? null : body.get("reason"))));
    }

    /**
     * 从公海领取客户，领取上限和成员状态由客户公海服务校验。
     */
    @PostMapping("/crm/customers/{customerId}/public-pool/claim")
    public ApiResponse<Map<String, Object>> claimCustomerFromPublicPool(Authentication authentication,
                                                                        @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerPoolService.claimPublicCustomer(context.getTenantId(),
                context.getUserId(), customerId));
    }

    /**
     * 标记超期客户待回收，天数缺省值保持原控制台入口行为。
     */
    @PostMapping("/crm/customers/public-pool/pending-recycle")
    public ApiResponse<Map<String, Object>> markStaleCustomersPendingRecycle(Authentication authentication,
                                                                             @RequestBody(required = false) Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerPoolService.markStaleCustomersPendingRecycle(context.getTenantId(),
                context.getUserId(), intValue(body == null ? null : body.get("staleDays"), 30)));
    }

    /**
     * 删除直接新增客户，来源线索保护仍由客户命令服务执行。
     */
    @DeleteMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> deleteCustomer(Authentication authentication,
                                                           @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.delete");
        return ApiResponse.success(tenantCustomerCommandService.deleteTenantCustomer(context.getTenantId(),
                context.getUserId(), customerId));
    }

    /**
     * 解析租户上下文并校验租户仍启用，避免停用企业继续访问客户域入口。
     */
    private TenantContext tenantContext(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 统一执行租户权限断言，前端按钮隐藏不能作为安全边界。
     */
    private void requireTenantPermission(TenantContext context, String permissionCode) {
        tenantRequestGuard.requirePermission(context, permissionCode);
    }

    /**
     * 读取必填长整型参数，避免弱类型请求体将空协作人继续下沉到服务层。
     */
    private Long longValue(Object value, String message) {
        Long parsed = toLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 将数字或数字字符串转换为长整型，供 JSON 请求体中的编号字段复用。
     */
    private Long toLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.parseLong(String.valueOf(value).trim());
    }

    /**
     * 读取可选字符串，空白值统一交由服务层默认说明处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取可选整数参数，空值时沿用原控制台入口默认值。
     */
    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.parseInt(String.valueOf(value).trim());
    }
}
