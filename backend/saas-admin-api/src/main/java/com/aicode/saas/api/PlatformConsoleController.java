package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.CurrentUser;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.CommercialEntitlementService;
import com.aicode.saas.service.CommercialFollowupService;
import com.aicode.saas.service.CommercialInvoiceService;
import com.aicode.saas.service.CommercialPlanService;
import com.aicode.saas.service.CommercialSubscriptionService;
import com.aicode.saas.service.CommercialUsageMeterService;
import com.aicode.saas.service.InternalBillService;
import com.aicode.saas.service.PlatformAuditLogQueryService;
import com.aicode.saas.service.PlatformLoginLogQueryService;
import com.aicode.saas.service.PlatformMetricsQueryService;
import com.aicode.saas.service.PlatformOrderCommandService;
import com.aicode.saas.service.PlatformOrderQueryService;
import com.aicode.saas.service.PlatformPaymentOperationsQueryService;
import com.aicode.saas.service.PlatformPlanCommandService;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.PlatformProductionHealthService;
import com.aicode.saas.service.PlatformSubscriptionExpiryCommandService;
import com.aicode.saas.service.PlatformSubscriptionExpiryQueryService;
import com.aicode.saas.service.PlatformTenantHealthService;
import com.aicode.saas.service.PlatformTenantCommandService;
import com.aicode.saas.service.PlatformTenantDeliveryService;
import com.aicode.saas.service.PlatformTenantLifecycleService;
import com.aicode.saas.service.PlatformTenantOpsChecklistService;
import com.aicode.saas.service.PlatformTenantOpsNoteService;
import com.aicode.saas.service.PlatformTenantQueryService;
import com.aicode.saas.service.PlatformTenantUsageHealthService;
import com.aicode.saas.service.PlatformUsageAnalyticsService;
import com.aicode.saas.service.PlatformUserCommandService;
import com.aicode.saas.service.PlatformUserQueryService;
import com.aicode.saas.service.PilotFeedbackService;
import com.aicode.saas.service.PilotIssueService;
import com.aicode.saas.service.PilotRegressionChecklistService;
import com.aicode.saas.service.PilotReleaseGateService;
import com.aicode.saas.service.PilotReleaseVersionService;
import com.aicode.saas.service.PilotReleaseWorkbenchService;
import com.aicode.saas.service.PilotTenantAcceptanceService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBillingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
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

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台管理后台接口，供 SaaS 厂商运营人员跨租户管理使用。
 */
@RestController
@RequestMapping("/api/platform")
public class PlatformConsoleController {
    private final RbacPermissionService rbacPermissionService;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final PlatformPlanCommandService platformPlanCommandService;
    private final PlatformUserQueryService platformUserQueryService;
    private final PlatformUserCommandService platformUserCommandService;
    private final PlatformOrderQueryService platformOrderQueryService;
    private final PlatformOrderCommandService platformOrderCommandService;
    private final PlatformPaymentOperationsQueryService platformPaymentOperationsQueryService;
    private final PlatformProductionHealthService platformProductionHealthService;
    private final PlatformSubscriptionExpiryQueryService platformSubscriptionExpiryQueryService;
    private final PlatformSubscriptionExpiryCommandService platformSubscriptionExpiryCommandService;
    private final TenantBillingService tenantBillingService;
    private final PlatformAuditLogQueryService platformAuditLogQueryService;
    private final PlatformLoginLogQueryService platformLoginLogQueryService;
    private final PlatformTenantQueryService platformTenantQueryService;
    private final PlatformTenantCommandService platformTenantCommandService;
    private final PlatformMetricsQueryService platformMetricsQueryService;
    private PlatformTenantHealthService platformTenantHealthService;
    private PlatformUsageAnalyticsService platformUsageAnalyticsService;
    private PlatformTenantDeliveryService platformTenantDeliveryService;
    private PlatformTenantUsageHealthService platformTenantUsageHealthService;
    private PlatformTenantOpsChecklistService platformTenantOpsChecklistService;
    private PlatformTenantLifecycleService platformTenantLifecycleService;
    private PlatformTenantOpsNoteService platformTenantOpsNoteService;
    private PilotReleaseWorkbenchService pilotReleaseWorkbenchService;
    private PilotReleaseGateService pilotReleaseGateService;
    private PilotReleaseVersionService pilotReleaseVersionService;
    private PilotFeedbackService pilotFeedbackService;
    private PilotIssueService pilotIssueService;
    private PilotTenantAcceptanceService pilotTenantAcceptanceService;
    private PilotRegressionChecklistService pilotRegressionChecklistService;
    private CommercialPlanService commercialPlanService;
    private CommercialEntitlementService commercialEntitlementService;
    private CommercialSubscriptionService commercialSubscriptionService;
    private CommercialUsageMeterService commercialUsageMeterService;
    private InternalBillService internalBillService;
    private CommercialFollowupService commercialFollowupService;
    private CommercialInvoiceService commercialInvoiceService;

    /**
     * 保留平台指标迁移前测试构造器，平台控制器不再接收旧控制台门面。
     */
    public PlatformConsoleController(RbacPermissionService rbacPermissionService,
                                     PlatformPlanQueryService platformPlanQueryService,
                                     PlatformPlanCommandService platformPlanCommandService,
                                     PlatformUserQueryService platformUserQueryService,
                                     PlatformUserCommandService platformUserCommandService,
                                     PlatformOrderQueryService platformOrderQueryService,
                                     PlatformOrderCommandService platformOrderCommandService,
                                     PlatformPaymentOperationsQueryService platformPaymentOperationsQueryService,
                                     PlatformProductionHealthService platformProductionHealthService,
                                     PlatformSubscriptionExpiryQueryService platformSubscriptionExpiryQueryService,
                                     PlatformSubscriptionExpiryCommandService platformSubscriptionExpiryCommandService,
                                     TenantBillingService tenantBillingService,
                                     PlatformAuditLogQueryService platformAuditLogQueryService,
                                     PlatformLoginLogQueryService platformLoginLogQueryService) {
        this(rbacPermissionService, platformPlanQueryService, platformPlanCommandService, platformUserQueryService,
                platformUserCommandService, platformOrderQueryService, platformOrderCommandService,
                platformPaymentOperationsQueryService, platformProductionHealthService,
                platformSubscriptionExpiryQueryService, platformSubscriptionExpiryCommandService, tenantBillingService,
                platformAuditLogQueryService, platformLoginLogQueryService, null, null, null);
    }

    /**
     * 保留平台租户领域迁移后的测试构造器，未传入指标服务的旧测试按空依赖处理。
     */
    public PlatformConsoleController(RbacPermissionService rbacPermissionService,
                                     PlatformPlanQueryService platformPlanQueryService,
                                     PlatformPlanCommandService platformPlanCommandService,
                                     PlatformUserQueryService platformUserQueryService,
                                     PlatformUserCommandService platformUserCommandService,
                                     PlatformOrderQueryService platformOrderQueryService,
                                     PlatformOrderCommandService platformOrderCommandService,
                                     PlatformPaymentOperationsQueryService platformPaymentOperationsQueryService,
                                     PlatformProductionHealthService platformProductionHealthService,
                                     PlatformSubscriptionExpiryQueryService platformSubscriptionExpiryQueryService,
                                     PlatformSubscriptionExpiryCommandService platformSubscriptionExpiryCommandService,
                                     TenantBillingService tenantBillingService,
                                     PlatformAuditLogQueryService platformAuditLogQueryService,
                                     PlatformLoginLogQueryService platformLoginLogQueryService,
                                     PlatformTenantQueryService platformTenantQueryService,
                                     PlatformTenantCommandService platformTenantCommandService) {
        this(rbacPermissionService, platformPlanQueryService, platformPlanCommandService, platformUserQueryService,
                platformUserCommandService, platformOrderQueryService, platformOrderCommandService,
                platformPaymentOperationsQueryService, platformProductionHealthService,
                platformSubscriptionExpiryQueryService, platformSubscriptionExpiryCommandService, tenantBillingService,
                platformAuditLogQueryService, platformLoginLogQueryService, platformTenantQueryService,
                platformTenantCommandService, null);
    }

    /**
     * 注入平台后台各领域服务，平台控制器生产路径不再接收旧控制台巨型门面。
     */
    @Autowired
    public PlatformConsoleController(RbacPermissionService rbacPermissionService,
                                     PlatformPlanQueryService platformPlanQueryService,
                                     PlatformPlanCommandService platformPlanCommandService,
                                     PlatformUserQueryService platformUserQueryService,
                                     PlatformUserCommandService platformUserCommandService,
                                     PlatformOrderQueryService platformOrderQueryService,
                                     PlatformOrderCommandService platformOrderCommandService,
                                     PlatformPaymentOperationsQueryService platformPaymentOperationsQueryService,
                                     PlatformProductionHealthService platformProductionHealthService,
                                     PlatformSubscriptionExpiryQueryService platformSubscriptionExpiryQueryService,
                                     PlatformSubscriptionExpiryCommandService platformSubscriptionExpiryCommandService,
                                     TenantBillingService tenantBillingService,
                                     PlatformAuditLogQueryService platformAuditLogQueryService,
                                     PlatformLoginLogQueryService platformLoginLogQueryService,
                                     PlatformTenantQueryService platformTenantQueryService,
                                     PlatformTenantCommandService platformTenantCommandService,
                                     PlatformMetricsQueryService platformMetricsQueryService) {
        this.rbacPermissionService = rbacPermissionService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.platformPlanCommandService = platformPlanCommandService;
        this.platformUserQueryService = platformUserQueryService;
        this.platformUserCommandService = platformUserCommandService;
        this.platformOrderQueryService = platformOrderQueryService;
        this.platformOrderCommandService = platformOrderCommandService;
        this.platformPaymentOperationsQueryService = platformPaymentOperationsQueryService;
        this.platformProductionHealthService = platformProductionHealthService;
        this.platformSubscriptionExpiryQueryService = platformSubscriptionExpiryQueryService;
        this.platformSubscriptionExpiryCommandService = platformSubscriptionExpiryCommandService;
        this.tenantBillingService = tenantBillingService;
        this.platformAuditLogQueryService = platformAuditLogQueryService;
        this.platformLoginLogQueryService = platformLoginLogQueryService;
        this.platformTenantQueryService = platformTenantQueryService;
        this.platformTenantCommandService = platformTenantCommandService;
        this.platformMetricsQueryService = platformMetricsQueryService;
    }

    /**
     * 注入平台租户健康度服务，健康度明细只返回非敏感运营统计字段。
     */
    @Autowired(required = false)
    public void setPlatformTenantHealthService(PlatformTenantHealthService platformTenantHealthService) {
        this.platformTenantHealthService = platformTenantHealthService;
    }

    /**
     * 注入平台功能使用统计服务，客户成功视图只展示聚合用量和跟进优先级。
     */
    @Autowired(required = false)
    public void setPlatformUsageAnalyticsService(PlatformUsageAnalyticsService platformUsageAnalyticsService) {
        this.platformUsageAnalyticsService = platformUsageAnalyticsService;
    }

    /**
     * 注入平台租户交付服务，交付工作台只展示平台运营聚合字段。
     */
    @Autowired(required = false)
    public void setPlatformTenantDeliveryService(PlatformTenantDeliveryService platformTenantDeliveryService) {
        this.platformTenantDeliveryService = platformTenantDeliveryService;
    }

    /**
     * 注入平台租户使用健康度服务，交付工作台只展示聚合使用指标。
     */
    @Autowired(required = false)
    public void setPlatformTenantUsageHealthService(PlatformTenantUsageHealthService platformTenantUsageHealthService) {
        this.platformTenantUsageHealthService = platformTenantUsageHealthService;
    }

    /**
     * 注入平台租户运维检查清单服务，检查项只读展示不执行自动修复。
     */
    @Autowired(required = false)
    public void setPlatformTenantOpsChecklistService(PlatformTenantOpsChecklistService platformTenantOpsChecklistService) {
        this.platformTenantOpsChecklistService = platformTenantOpsChecklistService;
    }

    /**
     * 注入平台租户生命周期服务，生命周期状态只作为内部运营状态展示和流转。
     */
    @Autowired(required = false)
    public void setPlatformTenantLifecycleService(PlatformTenantLifecycleService platformTenantLifecycleService) {
        this.platformTenantLifecycleService = platformTenantLifecycleService;
    }

    /**
     * 注入平台租户运营备注服务，备注和待办只属于平台运营域。
     */
    @Autowired(required = false)
    public void setPlatformTenantOpsNoteService(PlatformTenantOpsNoteService platformTenantOpsNoteService) {
        this.platformTenantOpsNoteService = platformTenantOpsNoteService;
    }

    /**
     * 注入试点发布工作台服务，工作台只聚合门禁、版本和试点状态字段。
     */
    @Autowired(required = false)
    public void setPilotReleaseWorkbenchService(PilotReleaseWorkbenchService pilotReleaseWorkbenchService) {
        this.pilotReleaseWorkbenchService = pilotReleaseWorkbenchService;
    }

    /**
     * 注入试点发布门禁服务，供平台查看门禁清单和准入摘要。
     */
    @Autowired(required = false)
    public void setPilotReleaseGateService(PilotReleaseGateService pilotReleaseGateService) {
        this.pilotReleaseGateService = pilotReleaseGateService;
    }

    /**
     * 注入试点版本发布服务，供平台查看租户当前版本和最近升级记录。
     */
    @Autowired(required = false)
    public void setPilotReleaseVersionService(PilotReleaseVersionService pilotReleaseVersionService) {
        this.pilotReleaseVersionService = pilotReleaseVersionService;
    }

    /**
     * 注入试点反馈服务，平台运营可代租户登记和查询反馈。
     */
    @Autowired(required = false)
    public void setPilotFeedbackService(PilotFeedbackService pilotFeedbackService) {
        this.pilotFeedbackService = pilotFeedbackService;
    }

    /**
     * 注入试点问题服务，平台运营可代租户登记和查询问题。
     */
    @Autowired(required = false)
    public void setPilotIssueService(PilotIssueService pilotIssueService) {
        this.pilotIssueService = pilotIssueService;
    }

    /**
     * 注入试点验收服务，供平台看板查看指标、阻塞问题和维护验收状态。
     */
    @Autowired(required = false)
    public void setPilotTenantAcceptanceService(PilotTenantAcceptanceService pilotTenantAcceptanceService) {
        this.pilotTenantAcceptanceService = pilotTenantAcceptanceService;
    }

    /**
     * 注入试点回归清单服务，供平台看板维护版本回归检查项。
     */
    @Autowired(required = false)
    public void setPilotRegressionChecklistService(PilotRegressionChecklistService pilotRegressionChecklistService) {
        this.pilotRegressionChecklistService = pilotRegressionChecklistService;
    }

    /**
     * 注入正式商用套餐服务，保持旧测试构造器兼容的同时让生产接口使用权限校验和审计。
     */
    @Autowired(required = false)
    public void setCommercialPlanService(CommercialPlanService commercialPlanService) {
        this.commercialPlanService = commercialPlanService;
    }

    /**
     * 注入正式商用权益服务，平台套餐页通过该服务维护权益定义。
     */
    @Autowired(required = false)
    public void setCommercialEntitlementService(CommercialEntitlementService commercialEntitlementService) {
        this.commercialEntitlementService = commercialEntitlementService;
    }

    /**
     * 注入正式商用订阅服务，平台订阅页通过该服务维护内部订阅状态和状态历史。
     */
    @Autowired(required = false)
    public void setCommercialSubscriptionService(CommercialSubscriptionService commercialSubscriptionService) {
        this.commercialSubscriptionService = commercialSubscriptionService;
    }

    /**
     * 注入正式商用用量服务，平台商业运营页通过该服务读取统一用量口径。
     */
    @Autowired(required = false)
    public void setCommercialUsageMeterService(CommercialUsageMeterService commercialUsageMeterService) {
        this.commercialUsageMeterService = commercialUsageMeterService;
    }

    /**
     * 注入内部账单服务，平台商业运营页通过该服务维护内部应收状态。
     */
    @Autowired(required = false)
    public void setInternalBillService(InternalBillService internalBillService) {
        this.internalBillService = internalBillService;
    }

    /**
     * 注入商业跟进服务，平台商业运营页通过该服务记录商务沟通和待办。
     */
    @Autowired(required = false)
    public void setCommercialFollowupService(CommercialFollowupService commercialFollowupService) {
        this.commercialFollowupService = commercialFollowupService;
    }

    /**
     * 注入内部账单跟进服务，待确认账单可生成平台侧商务跟进待办。
     */
    @Autowired(required = false)
    public void setCommercialInvoiceService(CommercialInvoiceService commercialInvoiceService) {
        this.commercialInvoiceService = commercialInvoiceService;
    }

    /**
     * 查询平台运营概览。
     */
    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.platformOverview(CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台运营概览，返回跨租户经营聚合的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/overview/export")
    public ApiResponse<Map<String, Object>> exportOverview(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.exportPlatformOverview(CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台租户健康度摘要，用于运营识别活跃、风险和待跟进租户。
     */
    @GetMapping("/tenant-health/summary")
    public ApiResponse<Map<String, Object>> tenantHealthSummary(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.platformTenantHealthSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台租户健康度摘要，返回跨租户健康分桶的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/tenant-health/export")
    public ApiResponse<Map<String, Object>> exportTenantHealthSummary(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.exportPlatformTenantHealthSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台租户健康度明细，返回租户编号、登录次数、CRM 用量和风险等级。
     */
    @GetMapping("/tenant-health/rows")
    public ApiResponse<List<Map<String, Object>>> tenantHealthRows() {
        return ApiResponse.success(platformTenantHealthService.tenantHealthRows());
    }

    /**
     * 查询平台使用趋势摘要，返回最近 7 天 CRM 使用聚合和租户活跃分桶。
     */
    @GetMapping("/usage-trend/summary")
    public ApiResponse<Map<String, Object>> usageTrendSummary(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.platformUsageTrendSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台使用趋势摘要，返回跨租户聚合后的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/usage-trend/export")
    public ApiResponse<Map<String, Object>> exportUsageTrendSummary(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.exportPlatformUsageTrendSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台功能使用统计，支持按租户、功能和日期范围聚合。
     */
    @GetMapping("/feature-usage/summary")
    public ApiResponse<Map<String, Object>> featureUsageSummary(@RequestParam(required = false) Long tenantId,
                                                                @RequestParam(required = false) String featureCode,
                                                                @RequestParam(required = false) String startDate,
                                                                @RequestParam(required = false) String endDate) {
        return ApiResponse.success(platformUsageAnalyticsService.featureUsageSummary(tenantId, featureCode,
                parseDate(startDate), parseDate(endDate)));
    }

    /**
     * 导出平台功能使用统计，CSV 仅包含租户编号、功能编码和使用次数。
     */
    @GetMapping("/feature-usage/export")
    public ApiResponse<Map<String, Object>> exportFeatureUsageSummary(@RequestParam(required = false) Long tenantId,
                                                                      @RequestParam(required = false) String featureCode,
                                                                      @RequestParam(required = false) String startDate,
                                                                      @RequestParam(required = false) String endDate) {
        return ApiResponse.success(platformUsageAnalyticsService.exportFeatureUsageSummary(tenantId, featureCode,
                parseDate(startDate), parseDate(endDate)));
    }

    /**
     * 查询客户成功跟进列表，按功能使用量给出租户跟进优先级。
     */
    @GetMapping("/customer-success/follow-ups")
    public ApiResponse<List<Map<String, Object>>> customerSuccessFollowUps() {
        return ApiResponse.success(platformUsageAnalyticsService.customerSuccessRows());
    }

    /**
     * 查询平台留存摘要，返回最近 7 天和前 7 天 CRM 活跃租户聚合分桶。
     */
    @GetMapping("/retention/summary")
    public ApiResponse<Map<String, Object>> retentionSummary(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.platformRetentionSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 导出平台留存摘要，返回跨租户聚合后的脱敏 CSV 文本并写入平台审计。
     */
    @GetMapping("/retention/export")
    public ApiResponse<Map<String, Object>> exportRetentionSummary(Authentication authentication) {
        return ApiResponse.success(platformMetricsQueryService.exportPlatformRetentionSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询单租户留存钻取，返回目标租户的留存状态、聚合数量和脱敏原因。
     */
    @GetMapping("/retention/tenants/{tenantId}")
    public ApiResponse<Map<String, Object>> tenantRetentionDetail(Authentication authentication,
                                                                  @PathVariable Long tenantId) {
        return ApiResponse.success(platformMetricsQueryService.platformTenantRetentionDetail(
                CurrentUser.userId(authentication), tenantId));
    }

    /**
     * 查询平台生产健康检查快照，只读返回应用、数据库和订阅到期任务状态。
     */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health(Authentication authentication) {
        return ApiResponse.success(platformProductionHealthService.platformProductionHealth(
                CurrentUser.userId(authentication)));
    }

    /**
     * 处理平台生产健康告警确认或关闭操作，服务层负责写入脱敏平台审计。
     */
    @PatchMapping("/health/alerts/{alertId}")
    public ApiResponse<Map<String, Object>> handleHealthAlert(Authentication authentication,
                                                              @PathVariable Long alertId,
                                                              @RequestBody Map<String, Object> body) {
        String operation = body == null ? null : String.valueOf(body.get("operation"));
        return ApiResponse.success(platformProductionHealthService.platformHandleProductionHealthAlert(alertId, operation,
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台租户列表。
     */
    @GetMapping("/tenants")
    public ApiResponse<List<Map<String, Object>>> tenants(Authentication authentication) {
        return ApiResponse.success(platformTenantQueryService.platformTenants(CurrentUser.userId(authentication)));
    }

    /**
     * 查询平台租户交付工作台列表，支持按交付状态、风险、创建时间和负责人筛选。
     */
    @GetMapping("/tenant-delivery/workbench")
    public ApiResponse<List<Map<String, Object>>> tenantDeliveryWorkbench(Authentication authentication,
                                                                          @RequestParam(required = false) String deliveryStatus,
                                                                          @RequestParam(required = false) String riskStatus,
                                                                          @RequestParam(required = false) String createdStartTime,
                                                                          @RequestParam(required = false) String createdEndTime,
                                                                          @RequestParam(required = false) Long operatorUserId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantDeliveryService().deliveryWorkbenchRows(user.getUserType(),
                user.getRoleCode(), deliveryStatus, riskStatus, createdStartTime, createdEndTime, operatorUserId));
    }

    /**
     * 查询平台试点发布工作台，返回试点租户、门禁结论、当前版本和最近升级记录。
     */
    @GetMapping("/pilot-release/workbench")
    public ApiResponse<List<Map<String, Object>>> pilotReleaseWorkbench(Authentication authentication,
                                                                        @RequestParam(required = false) String gateStatus,
                                                                        @RequestParam(required = false) String versionNo,
                                                                        @RequestParam(required = false) Long operatorUserId,
                                                                        @RequestParam(required = false) String pilotStatus) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotReleaseWorkbenchService().workbenchRows(user.getUserType(),
                user.getRoleCode(), gateStatus, versionNo, operatorUserId, pilotStatus));
    }

    /**
     * 查询单租户试点发布门禁清单，只返回门禁状态和受控原因摘要。
     */
    @GetMapping("/pilot-release/tenants/{tenantId}/gates")
    public ApiResponse<List<Map<String, Object>>> pilotReleaseTenantGates(Authentication authentication,
                                                                          @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotReleaseGateService().gateChecklist(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 查询单租户发布前准入摘要，不返回租户客户、合同或附件等业务明细。
     */
    @GetMapping("/pilot-release/tenants/{tenantId}/readiness")
    public ApiResponse<Map<String, Object>> pilotReleaseTenantReadiness(Authentication authentication,
                                                                        @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotReleaseGateService().releaseReadinessSummary(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 查询单租户当前试点版本和最近升级记录。
     */
    @GetMapping("/pilot-release/tenants/{tenantId}/versions")
    public ApiResponse<Map<String, Object>> pilotReleaseTenantVersionSummary(Authentication authentication,
                                                                            @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotReleaseVersionService().tenantVersionSummary(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 平台运营代租户登记试点反馈，服务层负责平台权限、租户校验和敏感内容拒绝。
     */
    @PostMapping("/pilot-feedback/tenants/{tenantId}/feedback")
    public ApiResponse<Map<String, Object>> createPilotFeedback(Authentication authentication,
                                                                @PathVariable Long tenantId,
                                                                @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotFeedbackService().createFeedback(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 平台查询单租户试点反馈列表，只返回反馈基础字段。
     */
    @GetMapping("/pilot-feedback/tenants/{tenantId}/feedback")
    public ApiResponse<List<Map<String, Object>>> pilotFeedbackRows(Authentication authentication,
                                                                    @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotFeedbackService().feedbackRows(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 平台运营代租户登记试点问题，服务层负责平台权限、租户校验和敏感内容拒绝。
     */
    @PostMapping("/pilot-feedback/tenants/{tenantId}/issues")
    public ApiResponse<Map<String, Object>> createPilotIssue(Authentication authentication,
                                                             @PathVariable Long tenantId,
                                                             @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotIssueService().createIssue(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 平台查询单租户试点问题列表，只返回问题基础字段和处理字段。
     */
    @GetMapping("/pilot-feedback/tenants/{tenantId}/issues")
    public ApiResponse<List<Map<String, Object>>> pilotIssueRows(Authentication authentication,
                                                                 @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotIssueService().issueRows(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 平台更新试点问题处理状态、负责人、阻塞标记和处理备注。
     */
    @PatchMapping("/pilot-feedback/tenants/{tenantId}/issues/{issueId}/handling")
    public ApiResponse<Map<String, Object>> updatePilotIssueHandling(Authentication authentication,
                                                                     @PathVariable Long tenantId,
                                                                     @PathVariable Long issueId,
                                                                     @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotIssueService().updateIssueHandling(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, issueId, body));
    }

    /**
     * 查询单租户试点验收指标，只返回聚合指标、状态和建议，不展示敏感业务明细。
     */
    @GetMapping("/pilot-acceptance/tenants/{tenantId}/metrics")
    public ApiResponse<Map<String, Object>> pilotAcceptanceMetrics(Authentication authentication,
                                                                   @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotTenantAcceptanceService().acceptanceMetrics(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 查询单租户阻塞试点问题摘要，只返回问题基础字段和处理状态。
     */
    @GetMapping("/pilot-acceptance/tenants/{tenantId}/blocking-issues")
    public ApiResponse<Map<String, Object>> pilotAcceptanceBlockingIssues(Authentication authentication,
                                                                         @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotTenantAcceptanceService().blockingIssueSummary(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 更新单租户试点验收状态，服务层负责状态枚举、审计和退出试点不删数据。
     */
    @PatchMapping("/pilot-acceptance/tenants/{tenantId}/status")
    public ApiResponse<Map<String, Object>> updatePilotAcceptanceStatus(Authentication authentication,
                                                                       @PathVariable Long tenantId,
                                                                       @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotTenantAcceptanceService().updateAcceptanceStatus(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 初始化指定版本的试点发布回归清单，已存在清单项不会重复创建。
     */
    @PostMapping("/pilot-acceptance/tenants/{tenantId}/versions/{versionNo}/regression-checklist")
    public ApiResponse<List<Map<String, Object>>> initializePilotRegressionChecklist(Authentication authentication,
                                                                                    @PathVariable Long tenantId,
                                                                                    @PathVariable String versionNo) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotRegressionChecklistService().initializeChecklist(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), tenantId, versionNo));
    }

    /**
     * 查询指定版本的试点发布回归清单。
     */
    @GetMapping("/pilot-acceptance/tenants/{tenantId}/versions/{versionNo}/regression-checklist")
    public ApiResponse<List<Map<String, Object>>> pilotRegressionChecklistRows(Authentication authentication,
                                                                               @PathVariable Long tenantId,
                                                                               @PathVariable String versionNo) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotRegressionChecklistService().checklistRows(user.getUserType(),
                user.getRoleCode(), tenantId, versionNo));
    }

    /**
     * 更新回归清单项状态，失败项必须在服务层关联同租户问题。
     */
    @PatchMapping("/pilot-acceptance/tenants/{tenantId}/regression-checklist/{itemId}")
    public ApiResponse<Map<String, Object>> updatePilotRegressionChecklistItem(Authentication authentication,
                                                                              @PathVariable Long tenantId,
                                                                              @PathVariable Long itemId,
                                                                              @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requirePilotRegressionChecklistService().updateChecklistItem(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), tenantId, itemId, body));
    }

    /**
     * 查询单租户交付准备度摘要，只返回初始化、配置完成度和管理员状态聚合字段。
     */
    @GetMapping("/tenants/{tenantId}/delivery-readiness")
    public ApiResponse<Map<String, Object>> tenantDeliveryReadiness(Authentication authentication,
                                                                    @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantDeliveryService().deliveryReadinessSummary(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 更新单租户交付状态，操作者和平台权限由服务端登录态传入交付服务统一校验。
     */
    @PatchMapping("/tenant-delivery/tenants/{tenantId}/status")
    public ApiResponse<Map<String, Object>> updateTenantDeliveryStatus(Authentication authentication,
                                                                       @PathVariable Long tenantId,
                                                                       @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantDeliveryService().changeDeliveryStatus(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 查询单租户交付状态流转历史，只返回状态、原因、操作者和时间等平台运营字段。
     */
    @GetMapping("/tenant-delivery/tenants/{tenantId}/status-history")
    public ApiResponse<List<Map<String, Object>>> tenantDeliveryStatusHistory(Authentication authentication,
                                                                              @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantDeliveryService().deliveryStatusHistory(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 查询平台租户使用健康度列表，返回登录、成员、CRM、自动化和报表等聚合指标。
     */
    @GetMapping("/tenant-delivery/usage-health")
    public ApiResponse<List<Map<String, Object>>> tenantUsageHealth(Authentication authentication) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantUsageHealthService().usageHealthRows(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode()));
    }

    /**
     * 查询单租户运维检查清单，检查项只包含状态、影响、建议和检查时间。
     */
    @GetMapping("/tenant-delivery/tenants/{tenantId}/ops-checklist")
    public ApiResponse<List<Map<String, Object>>> tenantOpsChecklist(Authentication authentication,
                                                                     @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsChecklistService().tenantOpsChecklist(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 更新租户内部生命周期状态，状态仅用于平台运营，不代表真实支付、合同或发票状态。
     */
    @PatchMapping("/tenant-delivery/tenants/{tenantId}/lifecycle-status")
    public ApiResponse<Map<String, Object>> updateTenantLifecycleStatus(Authentication authentication,
                                                                        @PathVariable Long tenantId,
                                                                        @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantLifecycleService().changeLifecycleStatus(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 查询租户内部生命周期状态历史，只返回平台运营流转字段。
     */
    @GetMapping("/tenant-delivery/tenants/{tenantId}/lifecycle-history")
    public ApiResponse<List<Map<String, Object>>> tenantLifecycleStatusHistory(Authentication authentication,
                                                                               @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantLifecycleService().lifecycleStatusHistory(user.getUserType(),
                user.getRoleCode(), tenantId));
    }

    /**
     * 新增平台运营备注，服务层负责敏感凭据识别、审计和待办生成。
     */
    @PostMapping("/tenant-delivery/tenants/{tenantId}/ops-notes")
    public ApiResponse<Map<String, Object>> createTenantOpsNote(Authentication authentication,
                                                                @PathVariable Long tenantId,
                                                                @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().createOpsNote(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 查询平台运营备注列表，默认不返回已软删除备注。
     */
    @GetMapping("/tenant-delivery/tenants/{tenantId}/ops-notes")
    public ApiResponse<List<Map<String, Object>>> tenantOpsNotes(Authentication authentication,
                                                                 @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().opsNotes(user.getUserType(), user.getRoleCode(),
                tenantId));
    }

    /**
     * 软删除平台运营备注，删除动作不会影响租户 CRM 客户备注。
     */
    @DeleteMapping("/tenant-delivery/tenants/{tenantId}/ops-notes/{noteId}")
    public ApiResponse<Map<String, Object>> deleteTenantOpsNote(Authentication authentication,
                                                                @PathVariable Long tenantId,
                                                                @PathVariable Long noteId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().deleteOpsNote(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, noteId));
    }

    /**
     * 更新运营备注下一步跟进时间，服务层同步同一备注的既有平台待办。
     */
    @PatchMapping("/tenant-delivery/tenants/{tenantId}/ops-notes/{noteId}/follow-time")
    public ApiResponse<Map<String, Object>> updateTenantOpsNoteFollowTime(Authentication authentication,
                                                                          @PathVariable Long tenantId,
                                                                          @PathVariable Long noteId,
                                                                          @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().updateNextFollowAt(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, noteId, body));
    }

    /**
     * 查询平台运营待办，支持 pending、overdue、completed 和 canceled 筛选。
     */
    @GetMapping("/tenant-delivery/tenants/{tenantId}/ops-todos")
    public ApiResponse<List<Map<String, Object>>> tenantOpsTodos(Authentication authentication,
                                                                 @PathVariable Long tenantId,
                                                                 @RequestParam(required = false) String status) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().opsTodos(user.getUserType(), user.getRoleCode(),
                tenantId, status, null));
    }

    /**
     * 标记平台运营待办完成，完成动作只更新平台后台待办状态。
     */
    @PatchMapping("/tenant-delivery/tenants/{tenantId}/ops-todos/{todoId}/complete")
    public ApiResponse<Map<String, Object>> completeTenantOpsTodo(Authentication authentication,
                                                                  @PathVariable Long tenantId,
                                                                  @PathVariable Long todoId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().completeTodo(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, todoId));
    }

    /**
     * 取消平台运营待办，取消动作只影响平台后台筛选。
     */
    @PatchMapping("/tenant-delivery/tenants/{tenantId}/ops-todos/{todoId}/cancel")
    public ApiResponse<Map<String, Object>> cancelTenantOpsTodo(Authentication authentication,
                                                                @PathVariable Long tenantId,
                                                                @PathVariable Long todoId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireTenantOpsNoteService().cancelTodo(CurrentUser.userId(authentication),
                user.getUserType(), user.getRoleCode(), tenantId, todoId));
    }

    /**
     * 查询平台订阅到期运营队列，支持按到期状态、套餐和租户关键字筛选。
     */
    @GetMapping("/subscription-expiries")
    public ApiResponse<List<Map<String, Object>>> subscriptionExpiries(Authentication authentication,
                                                                       @RequestParam(required = false) String expiryStatus,
                                                                       @RequestParam(required = false) String planCode,
                                                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.success(platformSubscriptionExpiryQueryService.platformSubscriptionExpiries(
                CurrentUser.userId(authentication), expiryStatus, planCode, keyword));
    }

    /**
     * 导出平台订阅到期运营队列，后端生成脱敏 CSV 文本。
     */
    @GetMapping("/subscription-expiries/export")
    public ApiResponse<Map<String, Object>> exportSubscriptionExpiries(Authentication authentication,
                                                                       @RequestParam(required = false) String expiryStatus,
                                                                       @RequestParam(required = false) String planCode,
                                                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.success(platformSubscriptionExpiryQueryService.exportPlatformSubscriptionExpiries(
                CurrentUser.userId(authentication), expiryStatus, planCode, keyword));
    }

    /**
     * 触发订阅到期自动降级，作为平台运营手动入口，后续可直接挂接定时任务复用同一服务能力。
     */
    @PostMapping("/subscription-expiries/downgrade-expired")
    public ApiResponse<Map<String, Object>> downgradeExpiredSubscriptions(Authentication authentication) {
        return ApiResponse.success(platformSubscriptionExpiryCommandService.downgradeExpiredSubscriptionsForPlatform(
                CurrentUser.userId(authentication)));
    }

    /**
     * 记录订阅到期提醒动作，只写平台审计日志，不触发真实外部通知。
     */
    @PostMapping("/subscription-expiries/{tenantId}/reminders")
    public ApiResponse<Map<String, Object>> recordSubscriptionExpiryReminder(Authentication authentication,
                                                                            @PathVariable Long tenantId,
                                                                            @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformSubscriptionExpiryCommandService.recordSubscriptionExpiryReminder(
                CurrentUser.userId(authentication), tenantId, body));
    }

    /**
     * 批量记录订阅到期提醒动作，多个目标租户共用同一提醒渠道和备注，并逐租户写入审计。
     */
    @PostMapping("/subscription-expiries/reminders/batch")
    public ApiResponse<Map<String, Object>> recordSubscriptionExpiryBatchReminder(Authentication authentication,
                                                                                 @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformSubscriptionExpiryCommandService.recordSubscriptionExpiryBatchReminder(
                CurrentUser.userId(authentication), body));
    }

    /**
     * 查询指定租户最近订阅到期提醒历史，供平台运营判断是否已经联系客户。
     */
    @GetMapping("/subscription-expiries/{tenantId}/reminders")
    public ApiResponse<List<Map<String, Object>>> subscriptionExpiryReminderHistory(@PathVariable Long tenantId) {
        return ApiResponse.success(platformSubscriptionExpiryQueryService.platformSubscriptionExpiryReminderHistory(
                tenantId));
    }

    /**
     * 查询平台租户详情，供运营查看单个企业订阅、使用量和近期订单。
     */
    @GetMapping("/tenants/{tenantId}")
    public ApiResponse<Map<String, Object>> tenantDetail(Authentication authentication,
                                                         @PathVariable Long tenantId) {
        return ApiResponse.success(platformTenantQueryService.platformTenantDetail(
                CurrentUser.userId(authentication), tenantId));
    }

    /**
     * 预览租户套餐升级或降级差价，金额由服务端套餐和订阅状态计算，不接收前端报价。
     */
    @PostMapping("/tenants/{tenantId}/plan-change-preview")
    public ApiResponse<Map<String, Object>> previewTenantPlanChange(@PathVariable Long tenantId,
                                                                    @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tenantBillingService.previewPlatformTenantPlanChange(tenantId, body));
    }

    /**
     * 创建租户升级差价订单，订单金额由服务端差价规则计算，支付成功后复用订单激活订阅逻辑。
     */
    @PostMapping("/tenants/{tenantId}/upgrade-orders")
    public ApiResponse<Map<String, Object>> createTenantUpgradeOrder(Authentication authentication,
                                                                    @PathVariable Long tenantId,
                                                                    @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tenantBillingService.createPlatformTenantUpgradeOrder(
                CurrentUser.userId(authentication), tenantId, body));
    }

    /**
     * 创建平台演示租户，后续会替换为写入 tenant、tenant_member 和 billing_subscription 表。
     */
    @PostMapping("/tenants")
    public ApiResponse<Map<String, Object>> createTenant(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformTenantCommandService.createPlatformTenant(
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
        return ApiResponse.success(platformTenantCommandService.updatePlatformTenantStatus(
                CurrentUser.userId(authentication), tenantId, body));
    }

    /**
     * 查询平台租户状态变更历史，数据来自平台审计日志并沿用平台后台访问控制。
     */
    @GetMapping("/tenants/{tenantId}/status-history")
    public ApiResponse<List<Map<String, Object>>> tenantStatusHistory(@PathVariable Long tenantId,
                                                                      @RequestParam(required = false) String status,
                                                                      @RequestParam(required = false) String startTime,
                                                                      @RequestParam(required = false) String endTime) {
        return ApiResponse.success(platformTenantQueryService.platformTenantStatusHistory(tenantId, status,
                startTime, endTime));
    }

    /**
     * 导出平台租户状态变更历史，复用列表筛选参数并返回 CSV 文本给前端下载。
     */
    @GetMapping("/tenants/{tenantId}/status-history/export")
    public ApiResponse<Map<String, Object>> exportTenantStatusHistory(@PathVariable Long tenantId,
                                                                      @RequestParam(required = false) String status,
                                                                      @RequestParam(required = false) String startTime,
                                                                      @RequestParam(required = false) String endTime) {
        return ApiResponse.success(platformTenantQueryService.exportPlatformTenantStatusHistory(tenantId, status,
                startTime, endTime));
    }

    /**
     * 获取平台租户交付服务，生产路径必须注入该服务后才能开放交付工作台接口。
     */
    private PlatformTenantDeliveryService requireTenantDeliveryService() {
        if (platformTenantDeliveryService == null) {
            throw new IllegalStateException("租户交付服务不可用");
        }
        return platformTenantDeliveryService;
    }

    /**
     * 获取平台租户使用健康度服务，缺失时暴露装配问题避免静默返回空指标。
     */
    private PlatformTenantUsageHealthService requireTenantUsageHealthService() {
        if (platformTenantUsageHealthService == null) {
            throw new IllegalStateException("租户使用健康度服务不可用");
        }
        return platformTenantUsageHealthService;
    }

    /**
     * 获取平台租户运维检查清单服务，缺失时暴露装配问题避免检查结果误判。
     */
    private PlatformTenantOpsChecklistService requireTenantOpsChecklistService() {
        if (platformTenantOpsChecklistService == null) {
            throw new IllegalStateException("租户运维检查清单服务不可用");
        }
        return platformTenantOpsChecklistService;
    }

    /**
     * 获取平台租户生命周期服务，缺失时阻止页面展示不可信生命周期状态。
     */
    private PlatformTenantLifecycleService requireTenantLifecycleService() {
        if (platformTenantLifecycleService == null) {
            throw new IllegalStateException("租户生命周期服务不可用");
        }
        return platformTenantLifecycleService;
    }

    /**
     * 获取平台租户运营备注服务，缺失时阻止备注和待办入口静默失败。
     */
    private PlatformTenantOpsNoteService requireTenantOpsNoteService() {
        if (platformTenantOpsNoteService == null) {
            throw new IllegalStateException("租户运营备注服务不可用");
        }
        return platformTenantOpsNoteService;
    }

    /**
     * 获取试点发布工作台服务，缺失时阻止页面展示不可信试点聚合状态。
     */
    private PilotReleaseWorkbenchService requirePilotReleaseWorkbenchService() {
        if (pilotReleaseWorkbenchService == null) {
            throw new IllegalStateException("试点发布工作台服务不可用");
        }
        return pilotReleaseWorkbenchService;
    }

    /**
     * 获取试点发布门禁服务，缺失时阻止门禁详情静默返回空数据。
     */
    private PilotReleaseGateService requirePilotReleaseGateService() {
        if (pilotReleaseGateService == null) {
            throw new IllegalStateException("试点发布门禁服务不可用");
        }
        return pilotReleaseGateService;
    }

    /**
     * 获取试点版本发布服务，缺失时阻止版本详情静默返回空数据。
     */
    private PilotReleaseVersionService requirePilotReleaseVersionService() {
        if (pilotReleaseVersionService == null) {
            throw new IllegalStateException("试点版本发布服务不可用");
        }
        return pilotReleaseVersionService;
    }

    /**
     * 获取试点反馈服务，缺失时阻止反馈入口静默失败。
     */
    private PilotFeedbackService requirePilotFeedbackService() {
        if (pilotFeedbackService == null) {
            throw new IllegalStateException("试点反馈服务不可用");
        }
        return pilotFeedbackService;
    }

    /**
     * 获取试点问题服务，缺失时阻止问题登记入口静默失败。
     */
    private PilotIssueService requirePilotIssueService() {
        if (pilotIssueService == null) {
            throw new IllegalStateException("试点问题服务不可用");
        }
        return pilotIssueService;
    }

    /**
     * 获取试点验收服务，缺失时阻止验收看板返回不完整数据。
     */
    private PilotTenantAcceptanceService requirePilotTenantAcceptanceService() {
        if (pilotTenantAcceptanceService == null) {
            throw new IllegalStateException("试点验收服务不可用");
        }
        return pilotTenantAcceptanceService;
    }

    /**
     * 获取试点回归清单服务，缺失时阻止回归清单入口静默失败。
     */
    private PilotRegressionChecklistService requirePilotRegressionChecklistService() {
        if (pilotRegressionChecklistService == null) {
            throw new IllegalStateException("试点回归清单服务不可用");
        }
        return pilotRegressionChecklistService;
    }

    /**
     * 获取正式商用套餐服务，缺失时阻止套餐维护入口返回不可信结果。
     */
    private CommercialPlanService requireCommercialPlanService() {
        if (commercialPlanService == null) {
            throw new IllegalStateException("正式商用套餐服务不可用");
        }
        return commercialPlanService;
    }

    /**
     * 获取正式商用权益服务，缺失时阻止权益维护入口静默失败。
     */
    private CommercialEntitlementService requireCommercialEntitlementService() {
        if (commercialEntitlementService == null) {
            throw new IllegalStateException("正式商用权益服务不可用");
        }
        return commercialEntitlementService;
    }

    /**
     * 获取正式商用订阅服务，缺失时阻止订阅状态维护入口返回不可信结果。
     */
    private CommercialSubscriptionService requireCommercialSubscriptionService() {
        if (commercialSubscriptionService == null) {
            throw new IllegalStateException("正式商用订阅服务不可用");
        }
        return commercialSubscriptionService;
    }

    /**
     * 获取正式商用用量服务，缺失时阻止商业运营页返回不可信用量。
     */
    private CommercialUsageMeterService requireCommercialUsageMeterService() {
        if (commercialUsageMeterService == null) {
            throw new IllegalStateException("正式商用用量服务不可用");
        }
        return commercialUsageMeterService;
    }

    /**
     * 获取内部账单服务，缺失时阻止内部应收动作静默失败。
     */
    private InternalBillService requireInternalBillService() {
        if (internalBillService == null) {
            throw new IllegalStateException("内部账单服务不可用");
        }
        return internalBillService;
    }

    /**
     * 获取商业跟进服务，缺失时阻止平台商务跟进动作静默失败。
     */
    private CommercialFollowupService requireCommercialFollowupService() {
        if (commercialFollowupService == null) {
            throw new IllegalStateException("商业跟进服务不可用");
        }
        return commercialFollowupService;
    }

    /**
     * 获取内部账单跟进服务，缺失时阻止待确认账单生成跟进待办。
     */
    private CommercialInvoiceService requireCommercialInvoiceService() {
        if (commercialInvoiceService == null) {
            throw new IllegalStateException("内部账单跟进服务不可用");
        }
        return commercialInvoiceService;
    }

    /**
     * 查询平台用户列表。
     */
    @GetMapping("/users")
    public ApiResponse<List<Map<String, Object>>> users(@RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String keyword) {
        return ApiResponse.success(platformUserQueryService.platformUsers(status, keyword));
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
        return ApiResponse.success(platformUserQueryService.platformUserOperationHistory(
                CurrentUser.userId(authentication), userId, action, startTime, endTime));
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
        return ApiResponse.success(platformUserQueryService.exportPlatformUserOperationHistory(
                CurrentUser.userId(authentication), userId, action, startTime, endTime));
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
        Map<String, Object> input = requiredBody(body);
        return ApiResponse.success(rbacPermissionService.updateRolePermissions(CurrentUser.userId(authentication),
                String.valueOf(input.getOrDefault("roleScope", "platform")), roleCode,
                requiredStringList(input.get("permissionCodes"), "权限编码必须是数组")));
    }

    /**
     * 平台创建运营账号，初始密码只在本次创建请求中使用，不回传给前端。
     */
    @PostMapping("/users")
    public ApiResponse<Map<String, Object>> createUser(Authentication authentication,
                                                       @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformUserCommandService.createPlatformUser(
                CurrentUser.userId(authentication), body));
    }

    /**
     * 启用或停用平台用户账号，操作者来自服务端登录态并写入平台审计。
     */
    @PatchMapping("/users/{userId}/status")
    public ApiResponse<Map<String, Object>> updateUserStatus(Authentication authentication,
                                                             @PathVariable Long userId,
                                                             @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformUserCommandService.updatePlatformUserStatus(
                CurrentUser.userId(authentication), userId, body));
    }

    /**
     * 平台重置用户密码，新密码只用于本次写入 BCrypt 摘要，不回传给前端。
     */
    @PatchMapping("/users/{userId}/password")
    public ApiResponse<Map<String, Object>> resetUserPassword(Authentication authentication,
                                                              @PathVariable Long userId,
                                                              @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformUserCommandService.resetPlatformUserPassword(
                CurrentUser.userId(authentication), userId, body));
    }

    /**
     * 平台变更运营账号角色，只允许在平台角色集合内调整。
     */
    @PatchMapping("/users/{userId}/role")
    public ApiResponse<Map<String, Object>> updateUserRole(Authentication authentication,
                                                           @PathVariable Long userId,
                                                           @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformUserCommandService.updatePlatformUserRole(
                CurrentUser.userId(authentication), userId, body));
    }

    /**
     * 批量启用或停用平台用户账号，平台运营可一次处理多个账号状态。
     */
    @PatchMapping("/users/status")
    public ApiResponse<Map<String, Object>> updateUsersStatus(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformUserCommandService.updatePlatformUsersStatus(
                CurrentUser.userId(authentication), body));
    }

    /**
     * 查询平台订单列表。
     */
    @GetMapping("/orders")
    public ApiResponse<List<Map<String, Object>>> orders(@RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String handlingStatus) {
        return ApiResponse.success(platformOrderQueryService.platformOrders(status, handlingStatus));
    }

    /**
     * 查询平台订单详情，展示支付回调轨迹和人工处理信息。
     */
    @GetMapping("/orders/{orderNo}")
    public ApiResponse<Map<String, Object>> orderDetail(Authentication authentication,
                                                       @PathVariable String orderNo) {
        return ApiResponse.success(platformOrderQueryService.platformOrderDetail(
                CurrentUser.userId(authentication), orderNo));
    }

    /**
     * 查询支付回调对账摘要，帮助平台运营快速定位待核对、重复和冲突回调。
     */
    @GetMapping("/payment-reconciliation/summary")
    public ApiResponse<Map<String, Object>> paymentReconciliationSummary(Authentication authentication) {
        return ApiResponse.success(platformPaymentOperationsQueryService.platformPaymentReconciliationSummary(
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询小范围付费试用运营检查摘要，集中展示需要人工处理的商业化风险。
     */
    @GetMapping("/trial-operation/checklist")
    public ApiResponse<Map<String, Object>> trialOperationChecklist() {
        return ApiResponse.success(platformPaymentOperationsQueryService.platformTrialOperationChecklist());
    }

    /**
     * 标记失败订单为已处理或忽略，平台运营必须填写处理备注。
     */
    @PatchMapping("/orders/{orderNo}/handling")
    public ApiResponse<Map<String, Object>> updateOrderHandling(Authentication authentication,
                                                                @PathVariable String orderNo,
                                                                @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformOrderCommandService.updatePlatformOrderHandlingStatus(
                CurrentUser.userId(authentication), orderNo, body));
    }

    /**
     * 审核退款记录，平台运营必须填写审核说明，结果会写入退款轨迹和平台审计。
     */
    @PatchMapping("/refunds/{refundId}/review")
    public ApiResponse<Map<String, Object>> reviewRefund(Authentication authentication,
                                                        @PathVariable Long refundId,
                                                        @RequestBody Map<String, Object> body) {
        return ApiResponse.success(platformOrderCommandService.reviewPlatformRefund(
                CurrentUser.userId(authentication), refundId, body));
    }

    /**
     * 查询平台套餐配置。
     */
    @GetMapping("/plans")
    public ApiResponse<List<Map<String, Object>>> plans() {
        return ApiResponse.success(platformPlanQueryService.plans());
    }

    /**
     * 创建正式商用套餐，服务端负责平台权限、字段口径和审计留痕。
     */
    @PostMapping("/plans")
    public ApiResponse<Map<String, Object>> createPlan(Authentication authentication,
                                                       @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialPlanService().createPlan(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), body));
    }

    /**
     * 更新套餐配置，正式商用服务可用时会校验平台权限并维护完整商用字段。
     */
    @PutMapping("/plans/{planCode}")
    public ApiResponse<Map<String, Object>> updatePlan(Authentication authentication,
                                                       @PathVariable String planCode,
                                                       @RequestBody Map<String, Object> body) {
        if (commercialPlanService != null) {
            LoginUser user = CurrentUser.from(authentication);
            return ApiResponse.success(commercialPlanService.updatePlan(
                    CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), planCode, body));
        }
        return ApiResponse.success(platformPlanCommandService.updatePlatformPlan(
                CurrentUser.userId(authentication), planCode, body));
    }

    /**
     * 启用或停用正式商用套餐，只变更套餐状态并保留其余配置字段。
     */
    @PatchMapping("/plans/{planCode}/status")
    public ApiResponse<Map<String, Object>> updatePlanStatus(Authentication authentication,
                                                             @PathVariable String planCode,
                                                             @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialPlanService().updatePlanStatus(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), planCode, body));
    }

    /**
     * 维护正式商用套餐权益定义，权益编码会作为租户侧功能和限额判断的稳定契约。
     */
    @PutMapping("/plans/{planCode}/entitlements")
    public ApiResponse<Map<String, Object>> savePlanEntitlement(Authentication authentication,
                                                               @PathVariable String planCode,
                                                               @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialEntitlementService().savePlanEntitlement(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), planCode, body));
    }

    /**
     * 查询正式商用订阅运营列表，只返回内部订阅状态、到期和访问策略字段。
     */
    @GetMapping("/commercial-subscriptions")
    public ApiResponse<List<Map<String, Object>>> commercialSubscriptions(Authentication authentication) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialSubscriptionService().subscriptionExpiryWorklist(
                user.getUserType(), user.getRoleCode()));
    }

    /**
     * 查询单租户订阅状态历史，供平台订阅页展示暂停、恢复、取消和转正式轨迹。
     */
    @GetMapping("/tenants/{tenantId}/commercial-subscriptions/status-history")
    public ApiResponse<List<Map<String, Object>>> commercialSubscriptionStatusHistory(
            Authentication authentication, @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialSubscriptionService().subscriptionStatusHistory(
                user.getUserType(), user.getRoleCode(), tenantId));
    }

    /**
     * 将试点租户转为正式订阅，只写内部订阅和生命周期历史，不触发在线支付或外部通知。
     */
    @PostMapping("/tenants/{tenantId}/commercial-subscriptions/convert-formal")
    public ApiResponse<Map<String, Object>> convertCommercialSubscriptionToFormal(
            Authentication authentication, @PathVariable Long tenantId, @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialSubscriptionService().convertPilotToFormal(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 更新租户订阅状态，支持暂停、恢复和取消等内部运营动作并写入状态历史。
     */
    @PatchMapping("/tenants/{tenantId}/commercial-subscriptions/status")
    public ApiResponse<Map<String, Object>> updateCommercialSubscriptionStatus(
            Authentication authentication, @PathVariable Long tenantId, @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialSubscriptionService().changeSubscriptionStatus(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), tenantId, body));
    }

    /**
     * 查询平台商业运营工作台，聚合订阅列表并明确本页只处理内部商用口径。
     */
    @GetMapping("/commercial-billing/workbench")
    public ApiResponse<Map<String, Object>> commercialBillingWorkbench(Authentication authentication) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(row(
                "subscriptions", requireCommercialSubscriptionService().subscriptionExpiryWorklist(
                        user.getUserType(), user.getRoleCode()),
                "internalOnly", true,
                "notRealInvoice", true,
                "noExternalFinance", true
        ));
    }

    /**
     * 查询指定租户的商业用量摘要，用量口径与后端限额拦截保持一致。
     */
    @GetMapping("/commercial-billing/tenants/{tenantId}/usage")
    public ApiResponse<Map<String, Object>> tenantCommercialUsage(Authentication authentication,
                                                                  @PathVariable Long tenantId) {
        CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialUsageMeterService().platformTenantUsageSummary(tenantId));
    }

    /**
     * 查询指定租户内部账单列表，只返回内部应收字段。
     */
    @GetMapping("/commercial-billing/tenants/{tenantId}/internal-bills")
    public ApiResponse<List<Map<String, Object>>> tenantInternalBills(Authentication authentication,
                                                                      @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireInternalBillService().internalBills(
                user.getUserType(), user.getRoleCode(), tenantId));
    }

    /**
     * 查询指定租户商业跟进记录，只返回平台侧商务跟进字段。
     */
    @GetMapping("/commercial-billing/tenants/{tenantId}/followups")
    public ApiResponse<List<Map<String, Object>>> tenantCommercialFollowups(Authentication authentication,
                                                                            @PathVariable Long tenantId) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialFollowupService().followups(
                user.getUserType(), user.getRoleCode(), tenantId));
    }

    /**
     * 创建租户内部账单，路径租户号会写入请求体后交由服务层统一校验。
     */
    @PostMapping("/commercial-billing/tenants/{tenantId}/internal-bills")
    public ApiResponse<Map<String, Object>> createTenantInternalBill(Authentication authentication,
                                                                    @PathVariable Long tenantId,
                                                                    @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireInternalBillService().createBill(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), withTenantId(body, tenantId)));
    }

    /**
     * 确认内部账单，只变更内部应收状态，不触发真实收款动作。
     */
    @PatchMapping("/commercial-billing/internal-bills/{billId}/confirm")
    public ApiResponse<Map<String, Object>> confirmTenantInternalBill(Authentication authentication,
                                                                     @PathVariable Long billId,
                                                                     @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireInternalBillService().confirmBill(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), billId, body));
    }

    /**
     * 作废内部账单，服务层会要求原因并写入高风险审计。
     */
    @PatchMapping("/commercial-billing/internal-bills/{billId}/void")
    public ApiResponse<Map<String, Object>> voidTenantInternalBill(Authentication authentication,
                                                                  @PathVariable Long billId,
                                                                  @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireInternalBillService().voidBill(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), billId, body));
    }

    /**
     * 新增平台商业跟进记录，服务层负责敏感内容和外部支付信息拦截。
     */
    @PostMapping("/commercial-billing/followups")
    public ApiResponse<Map<String, Object>> createCommercialFollowup(Authentication authentication,
                                                                    @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialFollowupService().createFollowup(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), body));
    }

    /**
     * 为待确认内部账单生成商业跟进待办，不生成真实发票或外部财务记录。
     */
    @PostMapping("/commercial-billing/internal-bills/{billId}/followup-todo")
    public ApiResponse<Map<String, Object>> createPendingBillFollowup(Authentication authentication,
                                                                     @PathVariable Long billId,
                                                                     @RequestBody Map<String, Object> body) {
        LoginUser user = CurrentUser.from(authentication);
        return ApiResponse.success(requireCommercialInvoiceService().createPendingBillFollowupTodo(
                CurrentUser.userId(authentication), user.getUserType(), user.getRoleCode(), billId, body));
    }

    /**
     * 平台手动开通或调整租户订阅，必须填写原因以满足审计要求。
     */
    @PostMapping("/tenants/{tenantId}/subscriptions/manual")
    public ApiResponse<Map<String, Object>> manualSubscription(Authentication authentication,
                                                               @PathVariable Long tenantId,
                                                               @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tenantBillingService.manualAdjustTenantSubscription(CurrentUser.userId(authentication),
                tenantId, body));
    }

    /**
     * 查询平台审计日志，支持按结构化对象、操作者和时间范围筛选高风险动作。
     */
    @GetMapping("/audit-logs")
    public ApiResponse<List<Map<String, Object>>> auditLogs(@RequestParam(required = false) Long tenantId,
                                                            @RequestParam(required = false) String action,
                                                            @RequestParam(required = false) String objectType,
                                                            @RequestParam(required = false) Long objectId,
                                                            @RequestParam(required = false) Long actorUserId,
                                                            @RequestParam(required = false) String startDate,
                                                            @RequestParam(required = false) String endDate) {
        return ApiResponse.success(platformAuditLogQueryService.auditLogs(tenantId, action, objectType, objectId,
                actorUserId, startDate, endDate));
    }

    /**
     * 保留测试和旧门面直接调用入口，默认查询最近平台审计。
     */
    public ApiResponse<List<Map<String, Object>>> auditLogs() {
        return ApiResponse.success(platformAuditLogQueryService.auditLogs());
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
        return ApiResponse.success(platformLoginLogQueryService.loginLogs(loginResult, userType, startTime, endTime,
                keyword));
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
        return ApiResponse.success(platformLoginLogQueryService.exportPlatformLoginLogs(CurrentUser.userId(authentication),
                loginResult, userType, startTime, endTime, keyword));
    }

    /**
     * 校验请求体存在，避免控制器空指针穿透到统一异常兜底。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 将路径租户号补入请求体，避免前端漏传租户 ID 时创建内部账单缺少归属。
     */
    private Map<String, Object> withTenantId(Map<String, Object> body, Long tenantId) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (body != null) {
            data.putAll(body);
        }
        data.put("tenantId", tenantId);
        return data;
    }

    /**
     * 构造保持插入顺序的响应行，便于前端和测试稳定读取平台聚合字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 读取字符串数组参数，拒绝字符串等错误结构导致的强制类型转换异常。
     */
    private List<String> requiredStringList(Object value, String message) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException(message);
        }
        List<String> result = new java.util.ArrayList<>();
        for (Object item : (List<?>) value) {
            if (item == null || String.valueOf(item).trim().isEmpty()) {
                throw new IllegalArgumentException(message);
            }
            result.add(String.valueOf(item).trim());
        }
        return result;
    }

    /**
     * 解析日期筛选参数，空字符串视为不限制日期范围。
     */
    private LocalDate parseDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return LocalDate.parse(value.trim());
    }
}
