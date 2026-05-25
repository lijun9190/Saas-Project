package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.CurrentUser;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.SaasConsoleQueryService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 平台管理后台接口，供 SaaS 厂商运营人员跨租户管理使用。
 */
@RestController
@RequestMapping("/api/platform")
public class PlatformConsoleController {
    private final SaasConsoleQueryService queryService;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入查询服务，用于平台后台列表和审计数据展示。
     */
    public PlatformConsoleController(SaasConsoleQueryService queryService,
                                     RbacPermissionService rbacPermissionService) {
        this.queryService = queryService;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询平台运营概览。
     */
    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview(Authentication authentication) {
        return ApiResponse.success(queryService.platformOverview(CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台运营概览，返回跨租户经营聚合的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/overview/export")
    public ApiResponse<Map<String, Object>> exportOverview(Authentication authentication) {
        return ApiResponse.success(queryService.exportPlatformOverview(CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台租户健康度摘要，用于运营识别活跃、风险和待跟进租户。
     */
    @GetMapping("/tenant-health/summary")
    public ApiResponse<Map<String, Object>> tenantHealthSummary(Authentication authentication) {
        return ApiResponse.success(queryService.platformTenantHealthSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台租户健康度摘要，返回跨租户健康分桶的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/tenant-health/export")
    public ApiResponse<Map<String, Object>> exportTenantHealthSummary(Authentication authentication) {
        return ApiResponse.success(queryService.exportPlatformTenantHealthSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台使用趋势摘要，返回最近 7 天 CRM 使用聚合和租户活跃分桶。
     */
    @GetMapping("/usage-trend/summary")
    public ApiResponse<Map<String, Object>> usageTrendSummary(Authentication authentication) {
        return ApiResponse.success(queryService.platformUsageTrendSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台使用趋势摘要，返回跨租户聚合后的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/usage-trend/export")
    public ApiResponse<Map<String, Object>> exportUsageTrendSummary(Authentication authentication) {
        return ApiResponse.success(queryService.exportPlatformUsageTrendSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台留存摘要，返回最近 7 天和前 7 天 CRM 活跃租户聚合分桶。
     */
    @GetMapping("/retention/summary")
    public ApiResponse<Map<String, Object>> retentionSummary(Authentication authentication) {
        return ApiResponse.success(queryService.platformRetentionSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台留存摘要，返回跨租户聚合后的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/retention/export")
    public ApiResponse<Map<String, Object>> exportRetentionSummary(Authentication authentication) {
        return ApiResponse.success(queryService.exportPlatformRetentionSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 查询单租户留存钻取，返回目标租户的留存状态、聚合数量和脱敏原因。
     */
    @GetMapping("/retention/tenants/{tenantId}")
    public ApiResponse<Map<String, Object>> tenantRetentionDetail(Authentication authentication,
                                                                  @PathVariable Long tenantId) {
        return ApiResponse.success(queryService.platformTenantRetentionDetail(CurrentUser.userId(authentication), tenantId));
    }

    /**
     * 查询平台生产健康检查快照，只读返回应用、数据库和订阅到期任务状态。
     */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health(Authentication authentication) {
        return ApiResponse.success(queryService.platformProductionHealth(CurrentUser.userId(authentication)));
    }

    /**
     * 处理平台生产健康告警确认或关闭操作，服务层负责写入脱敏平台审计。
     */
    @PatchMapping("/health/alerts/{alertId}")
    public ApiResponse<Map<String, Object>> handleHealthAlert(Authentication authentication,
                                                              @PathVariable Long alertId,
                                                              @RequestBody Map<String, Object> body) {
        String operation = body == null ? null : String.valueOf(body.get("operation"));
        return ApiResponse.success(queryService.platformHandleProductionHealthAlert(alertId, operation,
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台租户列表。
     */
    @GetMapping("/tenants")
    public ApiResponse<List<Map<String, Object>>> tenants(Authentication authentication) {
        return ApiResponse.success(queryService.platformTenants(CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台订阅到期运营队列，支持按到期状态、套餐和租户关键字筛选。
     */
    @GetMapping("/subscription-expiries")
    public ApiResponse<List<Map<String, Object>>> subscriptionExpiries(Authentication authentication,
                                                                       @RequestParam(required = false) String expiryStatus,
                                                                       @RequestParam(required = false) String planCode,
                                                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.platformSubscriptionExpiries(CurrentUser.userId(authentication),
                expiryStatus, planCode, keyword));
    }

    /**
     * 导出平台订阅到期运营队列，后端生成脱敏 CSV 文本。
     */
    @GetMapping("/subscription-expiries/export")
    public ApiResponse<Map<String, Object>> exportSubscriptionExpiries(Authentication authentication,
                                                                       @RequestParam(required = false) String expiryStatus,
                                                                       @RequestParam(required = false) String planCode,
                                                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.exportPlatformSubscriptionExpiries(CurrentUser.userId(authentication),
                expiryStatus, planCode, keyword));
    }

    /**
     * 触发订阅到期自动降级，作为平台运营手动入口，后续可直接挂接定时任务复用同一服务能力。
     */
    @PostMapping("/subscription-expiries/downgrade-expired")
    public ApiResponse<Map<String, Object>> downgradeExpiredSubscriptions(Authentication authentication) {
        return ApiResponse.success(queryService.downgradeExpiredSubscriptionsForPlatform(
                CurrentUser.userId(authentication)));
    }

    /**
     * 记录订阅到期提醒动作，只写平台审计日志，不触发真实外部通知。
     */
    @PostMapping("/subscription-expiries/{tenantId}/reminders")
    public ApiResponse<Map<String, Object>> recordSubscriptionExpiryReminder(Authentication authentication,
                                                                            @PathVariable Long tenantId,
                                                                            @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.recordSubscriptionExpiryReminder(CurrentUser.userId(authentication),
                tenantId, body));
    }

    /**
     * 批量记录订阅到期提醒动作，多个目标租户共用同一提醒渠道和备注，并逐租户写入审计。
     */
    @PostMapping("/subscription-expiries/reminders/batch")
    public ApiResponse<Map<String, Object>> recordSubscriptionExpiryBatchReminder(Authentication authentication,
                                                                                 @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.recordSubscriptionExpiryBatchReminder(
                CurrentUser.userId(authentication), body));
    }

    /**
     * 查询指定租户最近订阅到期提醒历史，供平台运营判断是否已经联系客户。
     */
    @GetMapping("/subscription-expiries/{tenantId}/reminders")
    public ApiResponse<List<Map<String, Object>>> subscriptionExpiryReminderHistory(@PathVariable Long tenantId) {
        return ApiResponse.success(queryService.platformSubscriptionExpiryReminderHistory(tenantId));
    }

    /**
     * 查询平台租户详情，供运营查看单个企业订阅、使用量和近期订单。
     */
    @GetMapping("/tenants/{tenantId}")
    public ApiResponse<Map<String, Object>> tenantDetail(Authentication authentication,
                                                         @PathVariable Long tenantId) {
        return ApiResponse.success(queryService.platformTenantDetail(CurrentUser.userId(authentication), tenantId));
    }

    /**
     * 预览租户套餐升级或降级差价，金额由服务端套餐和订阅状态计算，不接收前端报价。
     */
    @PostMapping("/tenants/{tenantId}/plan-change-preview")
    public ApiResponse<Map<String, Object>> previewTenantPlanChange(@PathVariable Long tenantId,
                                                                    @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.previewPlatformTenantPlanChange(tenantId, body));
    }

    /**
     * 创建租户升级差价订单，订单金额由服务端差价规则计算，支付成功后复用订单激活订阅逻辑。
     */
    @PostMapping("/tenants/{tenantId}/upgrade-orders")
    public ApiResponse<Map<String, Object>> createTenantUpgradeOrder(Authentication authentication,
                                                                    @PathVariable Long tenantId,
                                                                    @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.createPlatformTenantUpgradeOrder(
                CurrentUser.userId(authentication), tenantId, body));
    }

    /**
     * 创建平台演示租户，后续会替换为写入 tenant、tenant_member 和 billing_subscription 表。
     */
    @PostMapping("/tenants")
    public ApiResponse<Map<String, Object>> createTenant(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.createPlatformTenant(
                String.valueOf(body.get("name")),
                body.get("planCode") == null ? "free" : String.valueOf(body.get("planCode"))
        ));
    }

    /**
     * 平台启用或停用企业租户，操作者来自服务端登录态并写入平台审计。
     */
    @PatchMapping("/tenants/{tenantId}/status")
    public ApiResponse<Map<String, Object>> updateTenantStatus(Authentication authentication,
                                                               @PathVariable Long tenantId,
                                                               @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updatePlatformTenantStatus(CurrentUser.userId(authentication),
                tenantId, body));
    }

    /**
     * 查询平台租户状态变更历史，数据来自平台审计日志并沿用平台后台访问控制。
     */
    @GetMapping("/tenants/{tenantId}/status-history")
    public ApiResponse<List<Map<String, Object>>> tenantStatusHistory(@PathVariable Long tenantId,
                                                                      @RequestParam(required = false) String status,
                                                                      @RequestParam(required = false) String startTime,
                                                                      @RequestParam(required = false) String endTime) {
        return ApiResponse.success(queryService.platformTenantStatusHistory(tenantId, status, startTime, endTime));
    }

    /**
     * 导出平台租户状态变更历史，复用列表筛选参数并返回 CSV 文本给前端下载。
     */
    @GetMapping("/tenants/{tenantId}/status-history/export")
    public ApiResponse<Map<String, Object>> exportTenantStatusHistory(@PathVariable Long tenantId,
                                                                      @RequestParam(required = false) String status,
                                                                      @RequestParam(required = false) String startTime,
                                                                      @RequestParam(required = false) String endTime) {
        return ApiResponse.success(queryService.exportPlatformTenantStatusHistory(tenantId, status, startTime, endTime));
    }

    /**
     * 查询平台用户列表。
     */
    @GetMapping("/users")
    public ApiResponse<List<Map<String, Object>>> users(@RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.platformUsers(status, keyword));
    }

    /**
     * 查询平台账号操作历史，供运营在用户详情中追踪账号创建、改密、角色和状态变更。
     */
    @GetMapping("/users/{userId}/operation-history")
    public ApiResponse<List<Map<String, Object>>> userOperationHistory(Authentication authentication,
                                                                       @PathVariable Long userId,
                                                                       @RequestParam(required = false) String action,
                                                                       @RequestParam(required = false) String startTime,
                                                                       @RequestParam(required = false) String endTime) {
        return ApiResponse.success(queryService.platformUserOperationHistory(CurrentUser.userId(authentication),
                userId, action, startTime, endTime));
    }

    /**
     * 导出平台账号操作历史，沿用列表筛选条件并返回 CSV 文本给前端下载。
     */
    @GetMapping("/users/{userId}/operation-history/export")
    public ApiResponse<Map<String, Object>> exportUserOperationHistory(Authentication authentication,
                                                                       @PathVariable Long userId,
                                                                       @RequestParam(required = false) String action,
                                                                       @RequestParam(required = false) String startTime,
                                                                       @RequestParam(required = false) String endTime) {
        return ApiResponse.success(queryService.exportPlatformUserOperationHistory(CurrentUser.userId(authentication),
                userId, action, startTime, endTime));
    }

    /**
     * 查询平台 RBAC 角色权限摘要，供运营在调整授权前核对当前权限集合。
     */
    @GetMapping("/rbac/roles")
    public ApiResponse<List<Map<String, Object>>> rbacRoles(@RequestParam(required = false) String roleScope) {
        return ApiResponse.success(rbacPermissionService.rolePermissionSummaries(roleScope));
    }

    /**
     * 查询平台 RBAC 权限字典，前端授权页以服务端启用权限作为可勾选全集。
     */
    @GetMapping("/rbac/permissions")
    public ApiResponse<List<Map<String, Object>>> rbacPermissions() {
        return ApiResponse.success(rbacPermissionService.permissionDictionary());
    }

    /**
     * 新增平台 RBAC 权限字典项，权限编码会成为后续菜单、按钮和接口校验的稳定契约。
     */
    @PostMapping("/rbac/permissions")
    public ApiResponse<Map<String, Object>> createRbacPermission(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        return ApiResponse.success(rbacPermissionService.createPermissionDefinition(
                CurrentUser.userId(authentication), body));
    }

    /**
     * 更新平台 RBAC 权限字典展示信息和状态，停用权限会退出新增授权集合但保留历史摘要可见性。
     */
    @PatchMapping("/rbac/permissions/{permissionCode}")
    public ApiResponse<Map<String, Object>> updateRbacPermission(Authentication authentication,
                                                                 @PathVariable String permissionCode,
                                                                 @RequestBody Map<String, Object> body) {
        return ApiResponse.success(rbacPermissionService.updatePermissionDefinition(
                CurrentUser.userId(authentication), permissionCode, body));
    }

    /**
     * 新增平台 RBAC 角色，角色定义写入真实 sys_role 表并记录平台审计。
     */
    @PostMapping("/rbac/roles")
    public ApiResponse<Map<String, Object>> createRbacRole(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        return ApiResponse.success(rbacPermissionService.createRole(CurrentUser.userId(authentication), body));
    }

    /**
     * 启用或停用平台 RBAC 角色，停用角色仍可展示但不能继续保存授权。
     */
    @PatchMapping("/rbac/roles/{roleCode}/status")
    public ApiResponse<Map<String, Object>> updateRbacRoleStatus(Authentication authentication,
                                                                 @PathVariable String roleCode,
                                                                 @RequestBody Map<String, Object> body) {
        return ApiResponse.success(rbacPermissionService.updateRoleStatus(CurrentUser.userId(authentication),
                String.valueOf(body.getOrDefault("roleScope", "platform")), roleCode,
                String.valueOf(body.get("status"))));
    }

    /**
     * 更新指定角色的权限编码集合，操作者来自服务端登录态，成功后写入平台审计日志。
     */
    @PutMapping("/rbac/roles/{roleCode}/permissions")
    public ApiResponse<Map<String, Object>> updateRolePermissions(Authentication authentication,
                                                                  @PathVariable String roleCode,
                                                                  @RequestBody Map<String, Object> body) {
        return ApiResponse.success(rbacPermissionService.updateRolePermissions(CurrentUser.userId(authentication),
                String.valueOf(body.getOrDefault("roleScope", "platform")), roleCode,
                (List<String>) body.get("permissionCodes")));
    }

    /**
     * 平台创建运营账号，初始密码只在本次创建请求中使用，不回传给前端。
     */
    @PostMapping("/users")
    public ApiResponse<Map<String, Object>> createUser(Authentication authentication,
                                                       @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.createPlatformUser(CurrentUser.userId(authentication), body));
    }

    /**
     * 启用或停用平台用户账号，操作者来自服务端登录态并写入平台审计。
     */
    @PatchMapping("/users/{userId}/status")
    public ApiResponse<Map<String, Object>> updateUserStatus(Authentication authentication,
                                                             @PathVariable Long userId,
                                                             @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updatePlatformUserStatus(CurrentUser.userId(authentication), userId, body));
    }

    /**
     * 平台重置用户密码，新密码只用于本次写入 BCrypt 摘要，不回传给前端。
     */
    @PatchMapping("/users/{userId}/password")
    public ApiResponse<Map<String, Object>> resetUserPassword(Authentication authentication,
                                                              @PathVariable Long userId,
                                                              @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.resetPlatformUserPassword(CurrentUser.userId(authentication), userId, body));
    }

    /**
     * 平台变更运营账号角色，只允许在平台角色集合内调整。
     */
    @PatchMapping("/users/{userId}/role")
    public ApiResponse<Map<String, Object>> updateUserRole(Authentication authentication,
                                                           @PathVariable Long userId,
                                                           @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updatePlatformUserRole(CurrentUser.userId(authentication), userId, body));
    }

    /**
     * 批量启用或停用平台用户账号，平台运营可一次处理多个账号状态。
     */
    @PatchMapping("/users/status")
    public ApiResponse<Map<String, Object>> updateUsersStatus(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updatePlatformUsersStatus(CurrentUser.userId(authentication), body));
    }

    /**
     * 查询平台订单列表。
     */
    @GetMapping("/orders")
    public ApiResponse<List<Map<String, Object>>> orders(@RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String handlingStatus) {
        return ApiResponse.success(queryService.platformOrders(status, handlingStatus));
    }

    /**
     * 查询平台订单详情，展示支付回调轨迹和人工处理信息。
     */
    @GetMapping("/orders/{orderNo}")
    public ApiResponse<Map<String, Object>> orderDetail(Authentication authentication,
                                                       @PathVariable String orderNo) {
        return ApiResponse.success(queryService.platformOrderDetail(CurrentUser.userId(authentication), orderNo));
    }

    /**
     * 查询支付回调对账摘要，帮助平台运营快速定位待核对、重复和冲突回调。
     */
    @GetMapping("/payment-reconciliation/summary")
    public ApiResponse<Map<String, Object>> paymentReconciliationSummary(Authentication authentication) {
        return ApiResponse.success(queryService.platformPaymentReconciliationSummary(CurrentUser.userId(authentication)));
    }

    /**
     * 查询小范围付费试用运营检查摘要，集中展示需要人工处理的商业化风险。
     */
    @GetMapping("/trial-operation/checklist")
    public ApiResponse<Map<String, Object>> trialOperationChecklist() {
        return ApiResponse.success(queryService.platformTrialOperationChecklist());
    }

    /**
     * 标记失败订单为已处理或忽略，平台运营必须填写处理备注。
     */
    @PatchMapping("/orders/{orderNo}/handling")
    public ApiResponse<Map<String, Object>> updateOrderHandling(Authentication authentication,
                                                                @PathVariable String orderNo,
                                                                @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updatePlatformOrderHandlingStatus(CurrentUser.userId(authentication),
                orderNo, body));
    }

    /**
     * 审核退款记录，平台运营必须填写审核说明，结果会写入退款轨迹和平台审计。
     */
    @PatchMapping("/refunds/{refundId}/review")
    public ApiResponse<Map<String, Object>> reviewRefund(Authentication authentication,
                                                        @PathVariable Long refundId,
                                                        @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.reviewPlatformRefund(CurrentUser.userId(authentication), refundId, body));
    }

    /**
     * 查询平台套餐配置。
     */
    @GetMapping("/plans")
    public ApiResponse<List<Map<String, Object>>> plans() {
        return ApiResponse.success(queryService.plans());
    }

    /**
     * 更新套餐配置，写入真实套餐表并记录平台审计日志，后续订单金额和权益校验都以此为准。
     */
    @PutMapping("/plans/{planCode}")
    public ApiResponse<Map<String, Object>> updatePlan(Authentication authentication,
                                                       @PathVariable String planCode,
                                                       @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updatePlatformPlan(CurrentUser.userId(authentication), planCode, body));
    }

    /**
     * 平台手动开通或调整租户订阅，必须填写原因以满足审计要求。
     */
    @PostMapping("/tenants/{tenantId}/subscriptions/manual")
    public ApiResponse<Map<String, Object>> manualSubscription(Authentication authentication,
                                                               @PathVariable Long tenantId,
                                                               @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.manualAdjustTenantSubscription(CurrentUser.userId(authentication),
                tenantId, body));
    }

    /**
     * 查询平台审计日志。
     */
    @GetMapping("/audit-logs")
    public ApiResponse<List<Map<String, Object>>> auditLogs() {
        return ApiResponse.success(queryService.auditLogs());
    }

    /**
     * 查询平台登录日志，支持按登录结果、用户类型、登录时间和安全关键字筛选。
     */
    @GetMapping("/login-logs")
    public ApiResponse<List<Map<String, Object>>> loginLogs(@RequestParam(required = false) String loginResult,
                                                            @RequestParam(required = false) String userType,
                                                            @RequestParam(required = false) String startTime,
                                                            @RequestParam(required = false) String endTime,
                                                            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.loginLogs(loginResult, userType, startTime, endTime, keyword));
    }

    /**
     * 导出平台登录日志，复用当前筛选条件并只返回脱敏后的安全审计字段。
     */
    @GetMapping("/login-logs/export")
    public ApiResponse<Map<String, Object>> exportLoginLogs(Authentication authentication,
                                                            @RequestParam(required = false) String loginResult,
                                                            @RequestParam(required = false) String userType,
                                                            @RequestParam(required = false) String startTime,
                                                            @RequestParam(required = false) String endTime,
                                                            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.exportPlatformLoginLogs(CurrentUser.userId(authentication),
                loginResult, userType, startTime, endTime, keyword));
    }
}
