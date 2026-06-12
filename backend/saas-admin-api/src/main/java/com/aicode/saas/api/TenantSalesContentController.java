package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.security.TenantRequestGuard;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantProfileService;
import com.aicode.saas.service.TenantSalesContentService;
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

import java.util.List;
import java.util.Map;

/**
 * 租户销售内容控制器，提供内容管理、对象推荐、Playbook 执行和效果指标接口。
 */
@RestController
@RequestMapping("/api/tenant/crm")
public class TenantSalesContentController {
    private final TenantRequestGuard tenantRequestGuard;
    private final TenantSalesContentService salesContentService;

    /**
     * 注入权限、租户状态和销售内容服务。
     */
    @Autowired
    public TenantSalesContentController(TenantRequestGuard tenantRequestGuard,
                                        TenantSalesContentService salesContentService) {
        this.tenantRequestGuard = tenantRequestGuard;
        this.salesContentService = salesContentService;
    }

    /**
     * 保留旧控制器单测构造方式，生产装配仍只使用统一守卫构造器。
     */
    public TenantSalesContentController(RbacPermissionService rbacPermissionService,
                                        TenantProfileService tenantProfileService,
                                        TenantSalesContentService salesContentService) {
        this(new TenantRequestGuard(tenantProfileService, rbacPermissionService), salesContentService);
    }

    /**
     * 查询销售内容管理列表，租户管理员可查看启用和停用内容。
     */
    @GetMapping("/sales-content")
    public ApiResponse<List<Map<String, Object>>> contents(Authentication authentication,
                                                           @RequestParam(required = false) String contentType,
                                                           @RequestParam(required = false) Boolean enabled) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.view");
        return ApiResponse.success(salesContentService.contents(context.getTenantId(), contentType, enabled));
    }

    /**
     * 保存销售内容，维护权限由服务端 RBAC 强制校验。
     */
    @PostMapping("/sales-content")
    public ApiResponse<Map<String, Object>> saveContent(Authentication authentication,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.manage");
        return ApiResponse.success(salesContentService.saveContent(
                context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 启用或停用销售内容，历史使用记录不删除。
     */
    @PatchMapping("/sales-content/{contentId}/status")
    public ApiResponse<Map<String, Object>> changeContentStatus(Authentication authentication,
                                                                @PathVariable Long contentId,
                                                                @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.manage");
        return ApiResponse.success(salesContentService.changeContentStatus(context.getTenantId(),
                context.getUserId(), contentId, booleanValue(body == null ? null : body.get("enabled"), true)));
    }

    /**
     * 查询检查项管理列表。
     */
    @GetMapping("/playbook-checklists")
    public ApiResponse<List<Map<String, Object>>> checklists(Authentication authentication,
                                                             @RequestParam(required = false) String sceneType,
                                                             @RequestParam(required = false) Boolean enabled) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.view");
        return ApiResponse.success(salesContentService.checklists(context.getTenantId(), sceneType, enabled));
    }

    /**
     * 保存检查项定义，检查项维护仅允许租户管理员角色。
     */
    @PostMapping("/playbook-checklists")
    public ApiResponse<Map<String, Object>> saveChecklist(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.manage");
        return ApiResponse.success(salesContentService.saveChecklist(
                context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 启用或停用检查项。
     */
    @PatchMapping("/playbook-checklists/{checklistId}/status")
    public ApiResponse<Map<String, Object>> changeChecklistStatus(Authentication authentication,
                                                                  @PathVariable Long checklistId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.manage");
        return ApiResponse.success(salesContentService.changeChecklistStatus(context.getTenantId(),
                context.getUserId(), checklistId, booleanValue(body == null ? null : body.get("enabled"), true)));
    }

    /**
     * 按对象上下文推荐内容，对象数据范围由服务端重新校验。
     */
    @GetMapping("/sales-content/recommendations")
    public ApiResponse<List<Map<String, Object>>> recommendations(Authentication authentication,
                                                                  @RequestParam String objectType,
                                                                  @RequestParam Long objectId,
                                                                  @RequestParam(required = false) String contentType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(salesContentService.recommendations(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId, contentType));
    }

    /**
     * 记录内容查看、复制或应用动作。
     */
    @PostMapping("/sales-content/{contentId}/usage")
    public ApiResponse<Map<String, Object>> recordUsage(Authentication authentication,
                                                        @PathVariable Long contentId,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(salesContentService.recordContentUsage(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), contentId,
                stringValue(body, "objectType"), longValue(body, "objectId"),
                stringValue(body, "actionType")));
    }

    /**
     * 为当前对象创建匹配场景的 Playbook 执行记录。
     */
    @PostMapping("/playbooks/materialize")
    public ApiResponse<List<Map<String, Object>>> materialize(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(salesContentService.materializePlaybook(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), stringValue(body, "objectType"),
                longValue(body, "objectId"), stringValue(body, "sceneType")));
    }

    /**
     * 查询当前对象已物化的 Playbook 执行状态。
     */
    @GetMapping("/playbooks")
    public ApiResponse<List<Map<String, Object>>> playbooks(Authentication authentication,
                                                            @RequestParam String objectType,
                                                            @RequestParam Long objectId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(salesContentService.playbookExecutions(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId));
    }

    /**
     * 完成或跳过检查项，跳过原因由服务层强制校验。
     */
    @PatchMapping("/playbook-executions/{executionId}")
    public ApiResponse<Map<String, Object>> updateExecution(Authentication authentication,
                                                            @PathVariable Long executionId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(salesContentService.updateExecution(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), executionId,
                stringValue(body, "status"), optionalString(body == null ? null : body.get("skipReason"))));
    }

    /**
     * 记录对象结果，为内容效果分析提供结构化结果事件。
     */
    @PostMapping("/sales-content/object-result")
    public ApiResponse<Map<String, Object>> recordObjectResult(Authentication authentication,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(salesContentService.recordObjectResult(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), stringValue(body, "objectType"),
                longValue(body, "objectId"), stringValue(body, "objectResult")));
    }

    /**
     * 查询内容使用和检查项效果指标，指标只返回计数不返回正文。
     */
    @GetMapping("/sales-content/metrics")
    public ApiResponse<Map<String, Object>> metrics(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requirePermission(context, "crm.config.view");
        return ApiResponse.success(salesContentService.usageMetrics(context.getTenantId()));
    }

    /**
     * 从登录态解析租户并确认企业仍处于可用状态。
     */
    private TenantContext tenantContext(Authentication authentication) {
        return tenantRequestGuard.requireActiveTenant(authentication);
    }

    /**
     * 执行服务端权限断言，页面隐藏不作为安全边界。
     */
    private void requirePermission(TenantContext context, String permissionCode) {
        tenantRequestGuard.requirePermission(context, permissionCode);
    }

    private String stringValue(Map<String, Object> body, String key) {
        String value = optionalString(body == null ? null : body.get(key));
        if (value == null) {
            throw new IllegalArgumentException(key + " 不能为空");
        }
        return value;
    }

    private Long longValue(Map<String, Object> body, String key) {
        String value = stringValue(body, key);
        return Long.valueOf(value);
    }

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private boolean booleanValue(Object value, boolean defaultValue) {
        return value == null ? defaultValue
                : value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value));
    }
}
