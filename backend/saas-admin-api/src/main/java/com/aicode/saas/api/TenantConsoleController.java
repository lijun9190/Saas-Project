package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.service.ButtonPermissionService;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBossDashboardQueryService;
import com.aicode.saas.service.TenantBillingService;
import com.aicode.saas.service.TenantAutomationService;
import com.aicode.saas.service.TenantBulkOperationService;
import com.aicode.saas.service.TenantCampaignService;
import com.aicode.saas.service.TenantCrmSettingsService;
import com.aicode.saas.service.TenantDataQualityService;
import com.aicode.saas.service.TenantDataQualityTaskService;
import com.aicode.saas.service.TenantCustomerContactCommandService;
import com.aicode.saas.service.TenantCustomerContactQueryService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantCustomerBusinessRecordService;
import com.aicode.saas.service.TenantCustomerCommunicationService;
import com.aicode.saas.service.TenantCustomerMergeService;
import com.aicode.saas.service.TenantCustomerGroupReportService;
import com.aicode.saas.service.TenantCustomerHierarchyService;
import com.aicode.saas.service.TenantCustomerRelationshipService;
import com.aicode.saas.service.TenantCustomerRelationshipImportService;
import com.aicode.saas.service.TenantContactRelationshipService;
import com.aicode.saas.service.TenantCrmImportPreviewService;
import com.aicode.saas.service.TenantContractRenewalService;
import com.aicode.saas.service.TenantCrmSelectorService;
import com.aicode.saas.service.TenantRenewalRiskService;
import com.aicode.saas.service.TenantCustomerNoteCommandService;
import com.aicode.saas.service.TenantCustomerPoolService;
import com.aicode.saas.service.TenantCustomerQueryService;
import com.aicode.saas.service.TenantFollowTaskCommandService;
import com.aicode.saas.service.TenantFollowTaskGenerationService;
import com.aicode.saas.service.TenantFollowTaskQueryService;
import com.aicode.saas.service.TenantFunnelReportService;
import com.aicode.saas.service.TenantGlobalSearchService;
import com.aicode.saas.service.TenantHandoverService;
import com.aicode.saas.service.TenantLeadAssignmentService;
import com.aicode.saas.service.TenantLeadCommandService;
import com.aicode.saas.service.TenantLeadConvertService;
import com.aicode.saas.service.TenantLeadFollowService;
import com.aicode.saas.service.TenantLeadImportExportService;
import com.aicode.saas.service.TenantLeadFormService;
import com.aicode.saas.service.TenantLeadMergeService;
import com.aicode.saas.service.TenantLeadOwnerLoadService;
import com.aicode.saas.service.TenantImportMappingTemplateService;
import com.aicode.saas.service.TenantImportErrorReportService;
import com.aicode.saas.service.TenantImportExecutionService;
import com.aicode.saas.service.TenantImportJobDetailService;
import com.aicode.saas.service.TenantImportQualityTaskService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantImportRollbackService;
import com.aicode.saas.service.TenantImportTemplateService;
import com.aicode.saas.service.TenantLeadService;
import com.aicode.saas.service.TenantMemberService;
import com.aicode.saas.service.TenantMemberSalesTargetService;
import com.aicode.saas.service.TenantNotificationDigestService;
import com.aicode.saas.service.TenantNotificationService;
import com.aicode.saas.service.TenantOpportunityCommandService;
import com.aicode.saas.service.TenantOpportunityBulkOperationService;
import com.aicode.saas.service.TenantOpportunityForecastCommitService;
import com.aicode.saas.service.TenantOpportunityQueryService;
import com.aicode.saas.service.TenantOrgService;
import com.aicode.saas.service.TenantProfileService;
import com.aicode.saas.service.TenantProductService;
import com.aicode.saas.service.TenantOpportunityLineItemService;
import com.aicode.saas.service.TenantQuoteService;
import com.aicode.saas.service.TenantContractService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantActivityService;
import com.aicode.saas.service.TenantActivityTemplateService;
import com.aicode.saas.service.TenantTicketService;
import com.aicode.saas.service.TenantCustomerHealthService;
import com.aicode.saas.service.TenantCustomerSuccessService;
import com.aicode.saas.service.TenantCustomerSuccessDashboardService;
import com.aicode.saas.service.TenantCustomerSuccessWorkbenchService;
import com.aicode.saas.service.TenantCustomerSuccessMetricsService;
import com.aicode.saas.service.TenantObjectLayoutService;
import com.aicode.saas.service.TenantFieldRuleService;
import com.aicode.saas.service.TenantIndustryTemplateService;
import com.aicode.saas.service.TenantRevenueForecastService;
import com.aicode.saas.service.TenantRecycleBinService;
import com.aicode.saas.service.TenantReportExportService;
import com.aicode.saas.service.TenantReportExportAuditService;
import com.aicode.saas.service.TenantReportFilterService;
import com.aicode.saas.service.TenantReportMetricService;
import com.aicode.saas.service.TenantReportCenterService;
import com.aicode.saas.service.TenantPivotReportService;
import com.aicode.saas.service.TenantReportSnapshotService;
import com.aicode.saas.service.TenantGoalVarianceReportService;
import com.aicode.saas.service.TenantReportViewService;
import com.aicode.saas.service.TenantBusinessGoalProgressService;
import com.aicode.saas.service.TenantBusinessGoalService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.aicode.saas.service.TenantSalesTrendReportService;
import com.aicode.saas.service.TenantSalesWorkbenchQueryService;
import com.aicode.saas.service.TenantSourceConversionReportService;
import com.aicode.saas.service.TenantTagService;
import com.aicode.saas.service.TenantTeamReportService;
import com.aicode.saas.service.TenantUserViewPreferenceService;
import com.aicode.saas.service.TenantVisitCheckinService;
import com.aicode.saas.service.TenantVisitPlanService;
import com.aicode.saas.service.TenantVisitResultService;
import com.aicode.saas.service.TenantVisitRouteService;
import com.aicode.saas.service.TenantApiKeyService;
import com.aicode.saas.service.TenantApiUsageService;
import com.aicode.saas.service.TenantWebhookService;
import com.aicode.saas.service.TenantAttachmentService;
import com.aicode.saas.service.TenantObjectSharingService;
import com.aicode.saas.service.PilotFeedbackService;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;

/**
 * 租户后台接口，所有数据都以当前登录用户所属租户为边界。
 */
@RestController
@RequestMapping("/api/tenant")
public class TenantConsoleController {
    private final TenantProfileService tenantProfileService;
    private final TenantMemberService tenantMemberService;
    private final TenantCrmSettingsService tenantCrmSettingsService;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final TenantBillingService tenantBillingService;
    private final TenantLeadService tenantLeadService;
    private final TenantLeadOwnerLoadService tenantLeadOwnerLoadService;
    private final TenantLeadImportExportService tenantLeadImportExportService;
    private final TenantLeadCommandService tenantLeadCommandService;
    private final TenantLeadFollowService tenantLeadFollowService;
    private final TenantLeadAssignmentService tenantLeadAssignmentService;
    private final TenantLeadMergeService tenantLeadMergeService;
    private final TenantLeadConvertService tenantLeadConvertService;
    private final TenantCustomerCommandService tenantCustomerCommandService;
    private final TenantCustomerContactCommandService tenantCustomerContactCommandService;
    private final TenantOpportunityQueryService tenantOpportunityQueryService;
    private final TenantOpportunityCommandService tenantOpportunityCommandService;
    private final TenantCustomerNoteCommandService tenantCustomerNoteCommandService;
    private final TenantFollowTaskCommandService tenantFollowTaskCommandService;
    private final TenantFollowTaskGenerationService tenantFollowTaskGenerationService;
    private final TenantMemberSalesTargetService tenantMemberSalesTargetService;
    private final TenantAutomationService tenantAutomationService;
    private TenantCustomerContactQueryService tenantCustomerContactQueryService;
    private TenantFollowTaskQueryService tenantFollowTaskQueryService;
    private TenantCustomerQueryService tenantCustomerQueryService;
    private TenantBossDashboardQueryService tenantBossDashboardQueryService;
    private TenantSalesWorkbenchQueryService tenantSalesWorkbenchQueryService;
    private TenantActivityService tenantActivityService;
    private TenantActivityTemplateService tenantActivityTemplateService;
    private TenantSalesProcessService tenantSalesProcessService;
    private TenantCustomerCommunicationService tenantCustomerCommunicationService;
    private TenantCustomerBusinessRecordService tenantCustomerBusinessRecordService;
    private TenantCustomerMergeService tenantCustomerMergeService;
    private TenantCustomerGroupReportService tenantCustomerGroupReportService;
    private TenantCustomerHierarchyService tenantCustomerHierarchyService;
    private TenantCustomerRelationshipService tenantCustomerRelationshipService;
    private TenantCustomerRelationshipImportService tenantCustomerRelationshipImportService;
    private TenantCustomerPoolService tenantCustomerPoolService;
    private TenantContactRelationshipService tenantContactRelationshipService;
    private TenantOrgService tenantOrgService;
    private TenantNotificationDigestService tenantNotificationDigestService;
    private TenantNotificationService tenantNotificationService;
    private TenantRevenueForecastService tenantRevenueForecastService;
    private TenantSourceConversionReportService tenantSourceConversionReportService;
    private TenantDataQualityService tenantDataQualityService;
    private TenantDataQualityTaskService tenantDataQualityTaskService;
    private TenantReportFilterService tenantReportFilterService;
    private TenantReportExportService tenantReportExportService;
    private TenantReportExportAuditService tenantReportExportAuditService;
    private TenantReportViewService tenantReportViewService;
    private TenantReportMetricService tenantReportMetricService;
    private TenantReportCenterService tenantReportCenterService;
    private TenantPivotReportService tenantPivotReportService;
    private TenantReportSnapshotService tenantReportSnapshotService;
    private TenantGoalVarianceReportService tenantGoalVarianceReportService;
    private TenantBusinessGoalService tenantBusinessGoalService;
    private TenantBusinessGoalProgressService tenantBusinessGoalProgressService;
    private TenantFunnelReportService tenantFunnelReportService;
    private TenantSalesTrendReportService tenantSalesTrendReportService;
    private TenantTeamReportService tenantTeamReportService;
    private TenantTagService tenantTagService;
    private TenantUserViewPreferenceService tenantUserViewPreferenceService;
    private TenantBulkOperationService tenantBulkOperationService;
    private TenantRecycleBinService tenantRecycleBinService;
    private TenantProductService tenantProductService;
    private TenantOpportunityLineItemService tenantOpportunityLineItemService;
    private TenantOpportunityBulkOperationService tenantOpportunityBulkOperationService;
    private TenantOpportunityForecastCommitService tenantOpportunityForecastCommitService;
    private TenantGlobalSearchService tenantGlobalSearchService;
    private TenantQuoteService tenantQuoteService;
    private TenantContractService tenantContractService;
    private TenantApprovalService tenantApprovalService;
    private TenantTicketService tenantTicketService;
    private TenantCustomerHealthService tenantCustomerHealthService;
    private TenantCustomerSuccessService tenantCustomerSuccessService;
    private TenantCustomerSuccessDashboardService tenantCustomerSuccessDashboardService;
    private TenantCustomerSuccessWorkbenchService tenantCustomerSuccessWorkbenchService;
    private TenantCustomerSuccessMetricsService tenantCustomerSuccessMetricsService;
    private TenantRenewalRiskService tenantRenewalRiskService;
    private TenantObjectLayoutService tenantObjectLayoutService;
    private TenantFieldRuleService tenantFieldRuleService;
    private TenantIndustryTemplateService tenantIndustryTemplateService;
    private TenantContractRenewalService tenantContractRenewalService;
    private TenantCrmImportPreviewService tenantCrmImportPreviewService;
    private TenantImportMappingTemplateService tenantImportMappingTemplateService;
    private TenantImportErrorReportService tenantImportErrorReportService;
    private TenantImportExecutionService tenantImportExecutionService;
    private TenantImportJobDetailService tenantImportJobDetailService;
    private TenantImportQualityTaskService tenantImportQualityTaskService;
    private TenantImportRollbackService tenantImportRollbackService;
    private TenantImportTemplateService tenantImportTemplateService;
    private TenantImportPreviewService tenantImportPreviewService;
    private TenantVisitPlanService tenantVisitPlanService;
    private TenantVisitCheckinService tenantVisitCheckinService;
    private TenantVisitResultService tenantVisitResultService;
    private TenantVisitRouteService tenantVisitRouteService;
    private TenantApiKeyService tenantApiKeyService;
    private TenantApiUsageService tenantApiUsageService;
    private TenantWebhookService tenantWebhookService;
    private TenantAttachmentService tenantAttachmentService;
    private TenantObjectSharingService tenantObjectSharingService;
    private TenantHandoverService tenantHandoverService;
    private TenantLeadFormService tenantLeadFormService;
    private TenantCampaignService tenantCampaignService;
    private TenantCrmSelectorService tenantCrmSelectorService;
    private PilotFeedbackService pilotFeedbackService;
    private ButtonPermissionService buttonPermissionService;
    private final RbacPermissionService rbacPermissionService;
    private final SecurityUsers securityUsers;

    /**
     * 注入租户后台控制器完整依赖，生产路径优先使用已拆分的租户领域服务。
     */
    @Autowired
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService,
                                   TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                   TenantFollowTaskQueryService tenantFollowTaskQueryService,
                                   TenantCustomerQueryService tenantCustomerQueryService,
                                   TenantBossDashboardQueryService tenantBossDashboardQueryService,
                                   TenantSalesWorkbenchQueryService tenantSalesWorkbenchQueryService,
                                   TenantSalesProcessService tenantSalesProcessService) {
        this(rbacPermissionService, securityUsers, tenantProfileService, tenantMemberService,
                tenantCrmSettingsService, platformPlanQueryService, tenantBillingService, tenantLeadService,
                tenantLeadOwnerLoadService, tenantLeadImportExportService, tenantLeadCommandService,
                tenantLeadFollowService, tenantLeadAssignmentService, tenantLeadMergeService,
                tenantLeadConvertService, tenantCustomerCommandService, tenantCustomerContactCommandService,
                tenantOpportunityQueryService, tenantOpportunityCommandService, tenantCustomerNoteCommandService,
                tenantFollowTaskCommandService, tenantFollowTaskGenerationService, tenantMemberSalesTargetService,
                tenantAutomationService);
        this.tenantCustomerContactQueryService = tenantCustomerContactQueryService;
        this.tenantFollowTaskQueryService = tenantFollowTaskQueryService;
        this.tenantCustomerQueryService = tenantCustomerQueryService;
        this.tenantBossDashboardQueryService = tenantBossDashboardQueryService;
        this.tenantSalesWorkbenchQueryService = tenantSalesWorkbenchQueryService;
        this.tenantSalesProcessService = tenantSalesProcessService;
    }

    /**
     * 保留销售流程配置接入前的测试构造器，旧控制器单测可继续按原依赖列表实例化。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService,
                                   TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                   TenantFollowTaskQueryService tenantFollowTaskQueryService,
                                   TenantCustomerQueryService tenantCustomerQueryService,
                                   TenantBossDashboardQueryService tenantBossDashboardQueryService,
                                   TenantSalesWorkbenchQueryService tenantSalesWorkbenchQueryService) {
        this(rbacPermissionService, securityUsers, tenantProfileService, tenantMemberService,
                tenantCrmSettingsService, platformPlanQueryService, tenantBillingService, tenantLeadService,
                tenantLeadOwnerLoadService, tenantLeadImportExportService, tenantLeadCommandService,
                tenantLeadFollowService, tenantLeadAssignmentService, tenantLeadMergeService,
                tenantLeadConvertService, tenantCustomerCommandService, tenantCustomerContactCommandService,
                tenantOpportunityQueryService, tenantOpportunityCommandService, tenantCustomerNoteCommandService,
                tenantFollowTaskCommandService, tenantFollowTaskGenerationService, tenantMemberSalesTargetService,
                tenantAutomationService, tenantCustomerContactQueryService, tenantFollowTaskQueryService,
                tenantCustomerQueryService, tenantBossDashboardQueryService, tenantSalesWorkbenchQueryService, null);
    }

    /**
     * 保留老板看板查询迁移阶段的测试构造器，销售工作台查询切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService,
                                   TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                   TenantFollowTaskQueryService tenantFollowTaskQueryService,
                                   TenantCustomerQueryService tenantCustomerQueryService,
                                   TenantBossDashboardQueryService tenantBossDashboardQueryService) {
        this(rbacPermissionService, securityUsers, tenantProfileService, tenantMemberService,
                tenantCrmSettingsService, platformPlanQueryService, tenantBillingService, tenantLeadService,
                tenantLeadOwnerLoadService, tenantLeadImportExportService, tenantLeadCommandService,
                tenantLeadFollowService, tenantLeadAssignmentService, tenantLeadMergeService,
                tenantLeadConvertService, tenantCustomerCommandService, tenantCustomerContactCommandService,
                tenantOpportunityQueryService, tenantOpportunityCommandService, tenantCustomerNoteCommandService,
                tenantFollowTaskCommandService, tenantFollowTaskGenerationService, tenantMemberSalesTargetService,
                tenantAutomationService);
        this.tenantCustomerContactQueryService = tenantCustomerContactQueryService;
        this.tenantFollowTaskQueryService = tenantFollowTaskQueryService;
        this.tenantCustomerQueryService = tenantCustomerQueryService;
        this.tenantBossDashboardQueryService = tenantBossDashboardQueryService;
    }

    /**
     * 保留客户查询迁移阶段的测试构造器，老板看板查询切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService,
                                   TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                   TenantFollowTaskQueryService tenantFollowTaskQueryService,
                                   TenantCustomerQueryService tenantCustomerQueryService) {
        this(rbacPermissionService, securityUsers, tenantProfileService, tenantMemberService,
                tenantCrmSettingsService, platformPlanQueryService, tenantBillingService, tenantLeadService,
                tenantLeadOwnerLoadService, tenantLeadImportExportService, tenantLeadCommandService,
                tenantLeadFollowService, tenantLeadAssignmentService, tenantLeadMergeService,
                tenantLeadConvertService, tenantCustomerCommandService, tenantCustomerContactCommandService,
                tenantOpportunityQueryService, tenantOpportunityCommandService, tenantCustomerNoteCommandService,
                tenantFollowTaskCommandService, tenantFollowTaskGenerationService, tenantMemberSalesTargetService,
                tenantAutomationService);
        this.tenantCustomerContactQueryService = tenantCustomerContactQueryService;
        this.tenantFollowTaskQueryService = tenantFollowTaskQueryService;
        this.tenantCustomerQueryService = tenantCustomerQueryService;
    }

    /**
     * 保留跟进任务查询迁移阶段的测试构造器，客户查询切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService,
                                   TenantCustomerContactQueryService tenantCustomerContactQueryService,
                                   TenantFollowTaskQueryService tenantFollowTaskQueryService) {
        this(rbacPermissionService, securityUsers, tenantProfileService, tenantMemberService,
                tenantCrmSettingsService, platformPlanQueryService, tenantBillingService, tenantLeadService,
                tenantLeadOwnerLoadService, tenantLeadImportExportService, tenantLeadCommandService,
                tenantLeadFollowService, tenantLeadAssignmentService, tenantLeadMergeService,
                tenantLeadConvertService, tenantCustomerCommandService, tenantCustomerContactCommandService,
                tenantOpportunityQueryService, tenantOpportunityCommandService, tenantCustomerNoteCommandService,
                tenantFollowTaskCommandService, tenantFollowTaskGenerationService, tenantMemberSalesTargetService,
                tenantAutomationService);
        this.tenantCustomerContactQueryService = tenantCustomerContactQueryService;
        this.tenantFollowTaskQueryService = tenantFollowTaskQueryService;
    }

    /**
     * 保留客户联系人查询迁移阶段的测试构造器，跟进任务查询切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService,
                                   TenantCustomerContactQueryService tenantCustomerContactQueryService) {
        this(rbacPermissionService, securityUsers, tenantProfileService, tenantMemberService,
                tenantCrmSettingsService, platformPlanQueryService, tenantBillingService, tenantLeadService,
                tenantLeadOwnerLoadService, tenantLeadImportExportService, tenantLeadCommandService,
                tenantLeadFollowService, tenantLeadAssignmentService, tenantLeadMergeService,
                tenantLeadConvertService, tenantCustomerCommandService, tenantCustomerContactCommandService,
                tenantOpportunityQueryService, tenantOpportunityCommandService, tenantCustomerNoteCommandService,
                tenantFollowTaskCommandService, tenantFollowTaskGenerationService, tenantMemberSalesTargetService,
                tenantAutomationService);
        this.tenantCustomerContactQueryService = tenantCustomerContactQueryService;
    }

    /**
     * 保留运营类迁移阶段的测试构造器，客户联系人查询切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService,
                                   TenantMemberSalesTargetService tenantMemberSalesTargetService,
                                   TenantAutomationService tenantAutomationService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerContactCommandService = tenantCustomerContactCommandService;
        this.tenantOpportunityQueryService = tenantOpportunityQueryService;
        this.tenantOpportunityCommandService = tenantOpportunityCommandService;
        this.tenantCustomerNoteCommandService = tenantCustomerNoteCommandService;
        this.tenantFollowTaskCommandService = tenantFollowTaskCommandService;
        this.tenantFollowTaskGenerationService = tenantFollowTaskGenerationService;
        this.tenantMemberSalesTargetService = tenantMemberSalesTargetService;
        this.tenantAutomationService = tenantAutomationService;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 注入客户沟通记录服务，避免改动历史测试构造器参数列表。
     */
    @Autowired(required = false)
    public void setTenantCustomerCommunicationService(TenantCustomerCommunicationService tenantCustomerCommunicationService) {
        this.tenantCustomerCommunicationService = tenantCustomerCommunicationService;
    }

    /**
     * 注入统一活动服务，避免扩展控制器主构造器影响历史 MockMvc 测试切片。
     */
    @Autowired(required = false)
    public void setTenantActivityService(TenantActivityService tenantActivityService) {
        this.tenantActivityService = tenantActivityService;
    }

    /**
     * 注入活动模板服务，避免扩展控制器主构造器影响历史 MockMvc 测试切片。
     */
    @Autowired(required = false)
    public void setTenantActivityTemplateService(TenantActivityTemplateService tenantActivityTemplateService) {
        this.tenantActivityTemplateService = tenantActivityTemplateService;
    }

    /**
     * 注入按钮权限组合服务，租户权限摘要会叠加套餐功能权益过滤按钮。
     */
    @Autowired(required = false)
    public void setButtonPermissionService(ButtonPermissionService buttonPermissionService) {
        this.buttonPermissionService = buttonPermissionService;
    }

    /**
     * 注入商机批量操作服务，用于批量分配、改阶段和关闭无效商机。
     */
    @Autowired(required = false)
    public void setTenantOpportunityBulkOperationService(TenantOpportunityBulkOperationService tenantOpportunityBulkOperationService) {
        this.tenantOpportunityBulkOperationService = tenantOpportunityBulkOperationService;
    }

    /**
     * 注入租户全局搜索服务，用于顶部搜索入口跨对象检索。
     */
    @Autowired(required = false)
    public void setTenantGlobalSearchService(TenantGlobalSearchService tenantGlobalSearchService) {
        this.tenantGlobalSearchService = tenantGlobalSearchService;
    }

    /**
     * 注入客户业务记录服务，避免改动历史测试构造器参数列表。
     */
    @Autowired(required = false)
    public void setTenantCustomerBusinessRecordService(TenantCustomerBusinessRecordService tenantCustomerBusinessRecordService) {
        this.tenantCustomerBusinessRecordService = tenantCustomerBusinessRecordService;
    }

    /**
     * 注入客户重复识别与合并服务，避免扩展控制器主构造器影响旧测试切片。
     */
    @Autowired(required = false)
    public void setTenantCustomerMergeService(TenantCustomerMergeService tenantCustomerMergeService) {
        this.tenantCustomerMergeService = tenantCustomerMergeService;
    }

    /**
     * 注入客户公海服务，客户池能力独立于历史客户命令构造器演进。
     */
    @Autowired(required = false)
    public void setTenantCustomerPoolService(TenantCustomerPoolService tenantCustomerPoolService) {
        this.tenantCustomerPoolService = tenantCustomerPoolService;
    }

    /**
     * 注入租户组织服务，避免改动历史测试构造器参数列表。
     */
    @Autowired(required = false)
    public void setTenantOrgService(TenantOrgService tenantOrgService) {
        this.tenantOrgService = tenantOrgService;
    }

    /**
     * 注入通知摘要服务，工作台和通知中心入口只读取当前登录用户范围的数据。
     */
    @Autowired(required = false)
    public void setTenantNotificationDigestService(TenantNotificationDigestService tenantNotificationDigestService) {
        this.tenantNotificationDigestService = tenantNotificationDigestService;
    }

    /**
     * 注入站内通知服务，通知列表和已读更新都由服务层绑定租户与接收人范围。
     */
    @Autowired(required = false)
    public void setTenantNotificationService(TenantNotificationService tenantNotificationService) {
        this.tenantNotificationService = tenantNotificationService;
    }

    /**
     * 注入收入预测服务，报表接口按当前登录租户和角色范围返回预测结果。
     */
    @Autowired(required = false)
    public void setTenantRevenueForecastService(TenantRevenueForecastService tenantRevenueForecastService) {
        this.tenantRevenueForecastService = tenantRevenueForecastService;
    }

    /**
     * 注入商机预测提交服务，提交接口只接收登录态租户和操作者上下文。
     */
    @Autowired(required = false)
    public void setTenantOpportunityForecastCommitService(TenantOpportunityForecastCommitService tenantOpportunityForecastCommitService) {
        this.tenantOpportunityForecastCommitService = tenantOpportunityForecastCommitService;
    }

    /**
     * 注入来源转化报表服务，用于经营报表按来源定位线索质量。
     */
    @Autowired(required = false)
    public void setTenantSourceConversionReportService(TenantSourceConversionReportService tenantSourceConversionReportService) {
        this.tenantSourceConversionReportService = tenantSourceConversionReportService;
    }

    /**
     * 注入数据质量服务，数据质量仪表盘按当前租户和角色范围聚合。
     */
    @Autowired(required = false)
    public void setTenantDataQualityService(TenantDataQualityService tenantDataQualityService) {
        this.tenantDataQualityService = tenantDataQualityService;
    }

    /**
     * 注入统一数据质量治理任务服务，任务处理必须由后端权限校验。
     */
    @Autowired(required = false)
    public void setTenantDataQualityTaskService(TenantDataQualityTaskService tenantDataQualityTaskService) {
        this.tenantDataQualityTaskService = tenantDataQualityTaskService;
    }

    /**
     * 注入报表统一筛选服务，前端筛选栏和后端钻取接口使用同一口径。
     */
    @Autowired(required = false)
    public void setTenantReportFilterService(TenantReportFilterService tenantReportFilterService) {
        this.tenantReportFilterService = tenantReportFilterService;
    }

    /**
     * 注入报表导出服务，所有核心报表 CSV 导出都复用同一套口径说明和审计逻辑。
     */
    @Autowired(required = false)
    public void setTenantReportExportService(TenantReportExportService tenantReportExportService) {
        this.tenantReportExportService = tenantReportExportService;
    }

    /**
     * 注入报表导出审计服务，用于查询最近导出任务摘要。
     */
    @Autowired(required = false)
    public void setTenantReportExportAuditService(TenantReportExportAuditService tenantReportExportAuditService) {
        this.tenantReportExportAuditService = tenantReportExportAuditService;
    }

    /**
     * 注入报表视图服务，用于保存个人和团队共享报表视图。
     */
    @Autowired(required = false)
    public void setTenantReportViewService(TenantReportViewService tenantReportViewService) {
        this.tenantReportViewService = tenantReportViewService;
    }

    /**
     * 注入报表指标服务，用于保存租户自定义指标配置。
     */
    @Autowired(required = false)
    public void setTenantReportMetricService(TenantReportMetricService tenantReportMetricService) {
        this.tenantReportMetricService = tenantReportMetricService;
    }

    /**
     * 注入报表中心服务，用统一查询入口承接核心指标卡、趋势、分布和明细。
     */
    @Autowired(required = false)
    public void setTenantReportCenterService(TenantReportCenterService tenantReportCenterService) {
        this.tenantReportCenterService = tenantReportCenterService;
    }

    /**
     * 注入交叉分析报表服务，用于生成行列维度矩阵。
     */
    @Autowired(required = false)
    public void setTenantPivotReportService(TenantPivotReportService tenantPivotReportService) {
        this.tenantPivotReportService = tenantPivotReportService;
    }

    /**
     * 注入报表快照服务，用于固化经营复盘数据。
     */
    @Autowired(required = false)
    public void setTenantReportSnapshotService(TenantReportSnapshotService tenantReportSnapshotService) {
        this.tenantReportSnapshotService = tenantReportSnapshotService;
    }

    /**
     * 注入目标偏差分析服务，用于对比目标、实际、预测和缺口。
     */
    @Autowired(required = false)
    public void setTenantGoalVarianceReportService(TenantGoalVarianceReportService tenantGoalVarianceReportService) {
        this.tenantGoalVarianceReportService = tenantGoalVarianceReportService;
    }

    /**
     * 注入经营目标服务，用于租户内目标创建、编辑和停用。
     */
    @Autowired(required = false)
    public void setTenantBusinessGoalService(TenantBusinessGoalService tenantBusinessGoalService) {
        this.tenantBusinessGoalService = tenantBusinessGoalService;
    }

    /**
     * 注入经营目标达成率服务，用于目标进度、差距和排名展示。
     */
    @Autowired(required = false)
    public void setTenantBusinessGoalProgressService(TenantBusinessGoalProgressService tenantBusinessGoalProgressService) {
        this.tenantBusinessGoalProgressService = tenantBusinessGoalProgressService;
    }

    /**
     * 注入销售漏斗报表服务，用于阶段钻取和明细导出。
     */
    @Autowired(required = false)
    public void setTenantFunnelReportService(TenantFunnelReportService tenantFunnelReportService) {
        this.tenantFunnelReportService = tenantFunnelReportService;
    }

    /**
     * 注入销售趋势报表服务，用于报表中心图表化趋势。
     */
    @Autowired(required = false)
    public void setTenantSalesTrendReportService(TenantSalesTrendReportService tenantSalesTrendReportService) {
        this.tenantSalesTrendReportService = tenantSalesTrendReportService;
    }

    /**
     * 注入团队报表服务，用于成员业绩钻取。
     */
    @Autowired(required = false)
    public void setTenantTeamReportService(TenantTeamReportService tenantTeamReportService) {
        this.tenantTeamReportService = tenantTeamReportService;
    }

    /**
     * 注入集团客户汇总服务，用于客户详情和报表按集团维度聚合经营指标。
     */
    @Autowired(required = false)
    public void setTenantCustomerGroupReportService(TenantCustomerGroupReportService tenantCustomerGroupReportService) {
        this.tenantCustomerGroupReportService = tenantCustomerGroupReportService;
    }

    /**
     * 注入客户层级服务，用于客户 360 展示母子公司和集团关系。
     */
    @Autowired(required = false)
    public void setTenantCustomerHierarchyService(TenantCustomerHierarchyService tenantCustomerHierarchyService) {
        this.tenantCustomerHierarchyService = tenantCustomerHierarchyService;
    }

    /**
     * 注入客户关系图谱服务，用于客户之间关系维护。
     */
    @Autowired(required = false)
    public void setTenantCustomerRelationshipService(TenantCustomerRelationshipService tenantCustomerRelationshipService) {
        this.tenantCustomerRelationshipService = tenantCustomerRelationshipService;
    }

    /**
     * 注入客户关系导入服务，用于 CSV 预览、错误下载和确认导入。
     */
    @Autowired(required = false)
    public void setTenantCustomerRelationshipImportService(TenantCustomerRelationshipImportService tenantCustomerRelationshipImportService) {
        this.tenantCustomerRelationshipImportService = tenantCustomerRelationshipImportService;
    }

    /**
     * 注入联系人关系网络服务，用于客户决策链维护。
     */
    @Autowired(required = false)
    public void setTenantContactRelationshipService(TenantContactRelationshipService tenantContactRelationshipService) {
        this.tenantContactRelationshipService = tenantContactRelationshipService;
    }

    /**
     * 注入拜访计划服务，用于移动端今日拜访和客户详情创建拜访。
     */
    @Autowired(required = false)
    public void setTenantVisitPlanService(TenantVisitPlanService tenantVisitPlanService) {
        this.tenantVisitPlanService = tenantVisitPlanService;
    }

    /**
     * 注入拜访签到服务，用于移动端签到和客户时间线补充。
     */
    @Autowired(required = false)
    public void setTenantVisitCheckinService(TenantVisitCheckinService tenantVisitCheckinService) {
        this.tenantVisitCheckinService = tenantVisitCheckinService;
    }

    /**
     * 注入拜访结果服务，用于移动外勤拜访完成和后续动作沉淀。
     */
    @Autowired(required = false)
    public void setTenantVisitResultService(TenantVisitResultService tenantVisitResultService) {
        this.tenantVisitResultService = tenantVisitResultService;
    }

    /**
     * 注入拜访路线服务，用于今日路线和附近客户文本筛选。
     */
    @Autowired(required = false)
    public void setTenantVisitRouteService(TenantVisitRouteService tenantVisitRouteService) {
        this.tenantVisitRouteService = tenantVisitRouteService;
    }

    /**
     * 注入 API Key 服务，用于开发者设置密钥管理。
     */
    @Autowired(required = false)
    public void setTenantApiKeyService(TenantApiKeyService tenantApiKeyService) {
        this.tenantApiKeyService = tenantApiKeyService;
    }

    /**
     * 注入 API 调用审计服务，用于开发者设置展示最近调用。
     */
    @Autowired(required = false)
    public void setTenantApiUsageService(TenantApiUsageService tenantApiUsageService) {
        this.tenantApiUsageService = tenantApiUsageService;
    }

    /**
     * 注入 Webhook 服务，用于开发者设置维护订阅。
     */
    @Autowired(required = false)
    public void setTenantWebhookService(TenantWebhookService tenantWebhookService) {
        this.tenantWebhookService = tenantWebhookService;
    }

    /**
     * 注入成员交接服务，用于停用前预检和批量交接。
     */
    @Autowired(required = false)
    public void setTenantHandoverService(TenantHandoverService tenantHandoverService) {
        this.tenantHandoverService = tenantHandoverService;
    }

    /**
     * 注入标签服务，客户、线索和商机打标都由服务层校验租户边界。
     */
    @Autowired(required = false)
    public void setTenantTagService(TenantTagService tenantTagService) {
        this.tenantTagService = tenantTagService;
    }

    /**
     * 注入用户视图偏好服务，筛选视图和列配置按当前用户隔离。
     */
    @Autowired(required = false)
    public void setTenantUserViewPreferenceService(TenantUserViewPreferenceService tenantUserViewPreferenceService) {
        this.tenantUserViewPreferenceService = tenantUserViewPreferenceService;
    }

    /**
     * 注入批量操作服务，批量客户和线索更新逐条返回成功或失败原因。
     */
    @Autowired(required = false)
    public void setTenantBulkOperationService(TenantBulkOperationService tenantBulkOperationService) {
        this.tenantBulkOperationService = tenantBulkOperationService;
    }

    /**
     * 注入回收站服务，软删除和恢复记录都限定在当前租户。
     */
    @Autowired(required = false)
    public void setTenantRecycleBinService(TenantRecycleBinService tenantRecycleBinService) {
        this.tenantRecycleBinService = tenantRecycleBinService;
    }

    /**
     * 注入产品目录服务，产品和报价合同入口不改动历史构造器参数列表。
     */
    @Autowired(required = false)
    public void setTenantProductService(TenantProductService tenantProductService) {
        this.tenantProductService = tenantProductService;
    }

    /**
     * 注入商机产品明细服务，商机金额汇总由该服务统一维护。
     */
    @Autowired(required = false)
    public void setTenantOpportunityLineItemService(TenantOpportunityLineItemService tenantOpportunityLineItemService) {
        this.tenantOpportunityLineItemService = tenantOpportunityLineItemService;
    }

    /**
     * 注入报价单服务，报价状态流转不接真实支付。
     */
    @Autowired(required = false)
    public void setTenantQuoteService(TenantQuoteService tenantQuoteService) {
        this.tenantQuoteService = tenantQuoteService;
    }

    /**
     * 注入合同服务，合同仅作为 CRM 经营记录进入客户 360。
     */
    @Autowired(required = false)
    public void setTenantContractService(TenantContractService tenantContractService) {
        this.tenantContractService = tenantContractService;
    }

    /**
     * 注入审批服务，审批中心和审批动作都限定在当前租户。
     */
    @Autowired(required = false)
    public void setTenantApprovalService(TenantApprovalService tenantApprovalService) {
        this.tenantApprovalService = tenantApprovalService;
    }

    /**
     * 注入工单服务，工单创建和流转不接入外部沟通系统。
     */
    @Autowired(required = false)
    public void setTenantTicketService(TenantTicketService tenantTicketService) {
        this.tenantTicketService = tenantTicketService;
    }

    /**
     * 注入客户成功回访服务，回访记录仅保存站内客户成功数据。
     */
    @Autowired(required = false)
    public void setTenantCustomerSuccessService(TenantCustomerSuccessService tenantCustomerSuccessService) {
        this.tenantCustomerSuccessService = tenantCustomerSuccessService;
    }

    /**
     * 注入客户健康度服务，用于客户成功和续约风险第一版读模型接口。
     */
    @Autowired(required = false)
    public void setTenantCustomerHealthService(TenantCustomerHealthService tenantCustomerHealthService) {
        this.tenantCustomerHealthService = tenantCustomerHealthService;
    }

    /**
     * 注入客户成功看板服务，用于售后和续约风险聚合。
     */
    @Autowired(required = false)
    public void setTenantCustomerSuccessDashboardService(TenantCustomerSuccessDashboardService tenantCustomerSuccessDashboardService) {
        this.tenantCustomerSuccessDashboardService = tenantCustomerSuccessDashboardService;
    }

    /**
     * 注入客户成功工作台服务，用于聚合续约风险、待办、工单和最近拜访。
     */
    @Autowired(required = false)
    public void setTenantCustomerSuccessWorkbenchService(TenantCustomerSuccessWorkbenchService tenantCustomerSuccessWorkbenchService) {
        this.tenantCustomerSuccessWorkbenchService = tenantCustomerSuccessWorkbenchService;
    }

    /**
     * 注入客户成功经营指标服务，用于续约质量和客户风险变化统计。
     */
    @Autowired(required = false)
    public void setTenantCustomerSuccessMetricsService(TenantCustomerSuccessMetricsService tenantCustomerSuccessMetricsService) {
        this.tenantCustomerSuccessMetricsService = tenantCustomerSuccessMetricsService;
    }

    /**
     * 注入续约风险服务，用于客户成功工作台处理风险状态。
     */
    @Autowired(required = false)
    public void setTenantRenewalRiskService(TenantRenewalRiskService tenantRenewalRiskService) {
        this.tenantRenewalRiskService = tenantRenewalRiskService;
    }

    /**
     * 注入对象布局服务，用于租户 CRM 配置页读取和保存布局。
     */
    @Autowired(required = false)
    public void setTenantObjectLayoutService(TenantObjectLayoutService tenantObjectLayoutService) {
        this.tenantObjectLayoutService = tenantObjectLayoutService;
    }

    /**
     * 注入字段规则服务，用于租户 CRM 配置页读取和保存字段规则。
     */
    @Autowired(required = false)
    public void setTenantFieldRuleService(TenantFieldRuleService tenantFieldRuleService) {
        this.tenantFieldRuleService = tenantFieldRuleService;
    }

    /**
     * 注入行业模板服务，用于 CRM 配置页读取和套用站内模板。
     */
    @Autowired(required = false)
    public void setTenantIndustryTemplateService(TenantIndustryTemplateService tenantIndustryTemplateService) {
        this.tenantIndustryTemplateService = tenantIndustryTemplateService;
    }

    /**
     * 注入合同续约服务，缺失时相关续约接口会返回组件不可用。
     */
    @Autowired(required = false)
    public void setTenantContractRenewalService(TenantContractRenewalService tenantContractRenewalService) {
        this.tenantContractRenewalService = tenantContractRenewalService;
    }

    /**
     * 注入 CRM 导入预览服务，用于客户、联系人和商机 CSV 预检。
     */
    @Autowired(required = false)
    public void setTenantCrmImportPreviewService(TenantCrmImportPreviewService tenantCrmImportPreviewService) {
        this.tenantCrmImportPreviewService = tenantCrmImportPreviewService;
    }

    /**
     * 注入导入字段映射模板服务，用于租户保存和复用导入模板。
     */
    @Autowired(required = false)
    public void setTenantImportMappingTemplateService(TenantImportMappingTemplateService tenantImportMappingTemplateService) {
        this.tenantImportMappingTemplateService = tenantImportMappingTemplateService;
    }

    /**
     * 注入导入错误报告服务，用于按任务下载脱敏错误报告和创建重试任务。
     */
    @Autowired(required = false)
    public void setTenantImportErrorReportService(TenantImportErrorReportService tenantImportErrorReportService) {
        this.tenantImportErrorReportService = tenantImportErrorReportService;
    }

    /**
     * 注入导入执行服务，用于预检任务持久化和正式导入状态闭环。
     */
    @Autowired(required = false)
    public void setTenantImportExecutionService(TenantImportExecutionService tenantImportExecutionService) {
        this.tenantImportExecutionService = tenantImportExecutionService;
    }

    /**
     * 注入导入任务详情服务，用于导入中心展示批次和影响范围。
     */
    @Autowired(required = false)
    public void setTenantImportJobDetailService(TenantImportJobDetailService tenantImportJobDetailService) {
        this.tenantImportJobDetailService = tenantImportJobDetailService;
    }

    /**
     * 注入导入数据质量任务服务，用于导入中心生成、查询和处理问题任务。
     */
    @Autowired(required = false)
    public void setTenantImportQualityTaskService(TenantImportQualityTaskService tenantImportQualityTaskService) {
        this.tenantImportQualityTaskService = tenantImportQualityTaskService;
    }

    /**
     * 注入导入回滚服务，控制器只负责登录态和权限边界，具体回滚确认由服务层处理。
     */
    @Autowired(required = false)
    public void setTenantImportRollbackService(TenantImportRollbackService tenantImportRollbackService) {
        this.tenantImportRollbackService = tenantImportRollbackService;
    }

    /**
     * 注入新版导入模板服务，用于导入中心读取八类 CRM 对象字段白名单。
     */
    @Autowired(required = false)
    public void setTenantImportTemplateService(TenantImportTemplateService tenantImportTemplateService) {
        this.tenantImportTemplateService = tenantImportTemplateService;
    }

    /**
     * 注入新版导入预检服务，用于导入中心执行不落库 CSV 预检。
     */
    @Autowired(required = false)
    public void setTenantImportPreviewService(TenantImportPreviewService tenantImportPreviewService) {
        this.tenantImportPreviewService = tenantImportPreviewService;
    }

    /**
     * 注入公开表单服务，公开获客配置入口不改动历史构造器参数列表。
     */
    @Autowired(required = false)
    public void setTenantLeadFormService(TenantLeadFormService tenantLeadFormService) {
        this.tenantLeadFormService = tenantLeadFormService;
    }

    /**
     * 注入 Campaign 服务，站内营销活动入口不改动历史构造器参数列表。
     */
    @Autowired(required = false)
    public void setTenantCampaignService(TenantCampaignService tenantCampaignService) {
        this.tenantCampaignService = tenantCampaignService;
    }

    /**
     * 注入 CRM 对象选择器服务，客户、线索、商机等选择器统一走服务端数据范围。
     */
    @Autowired(required = false)
    public void setTenantCrmSelectorService(TenantCrmSelectorService tenantCrmSelectorService) {
        this.tenantCrmSelectorService = tenantCrmSelectorService;
    }

    /**
     * 注入通用附件服务，客户、合同、工单和拜访资料都复用统一附件入口。
     */
    @Autowired(required = false)
    public void setTenantAttachmentService(TenantAttachmentService tenantAttachmentService) {
        this.tenantAttachmentService = tenantAttachmentService;
    }

    /**
     * 注入对象协作服务，客户详情抽屉可维护协作人而不绕过后端租户边界。
     */
    @Autowired(required = false)
    public void setTenantObjectSharingService(TenantObjectSharingService tenantObjectSharingService) {
        this.tenantObjectSharingService = tenantObjectSharingService;
    }

    /**
     * 注入试点反馈服务，租户侧只允许当前租户管理员提交和查看本租户反馈。
     */
    @Autowired(required = false)
    public void setPilotFeedbackService(PilotFeedbackService pilotFeedbackService) {
        this.pilotFeedbackService = pilotFeedbackService;
    }

    /**
     * 保留跟进任务迁移阶段的测试构造器，销售目标和自动化日志切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService,
                                   TenantFollowTaskCommandService tenantFollowTaskCommandService,
                                   TenantFollowTaskGenerationService tenantFollowTaskGenerationService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerContactCommandService = tenantCustomerContactCommandService;
        this.tenantOpportunityQueryService = tenantOpportunityQueryService;
        this.tenantOpportunityCommandService = tenantOpportunityCommandService;
        this.tenantCustomerNoteCommandService = tenantCustomerNoteCommandService;
        this.tenantFollowTaskCommandService = tenantFollowTaskCommandService;
        this.tenantFollowTaskGenerationService = tenantFollowTaskGenerationService;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留客户备注命令迁移阶段的测试构造器，跟进任务切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService,
                                   TenantCustomerNoteCommandService tenantCustomerNoteCommandService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerContactCommandService = tenantCustomerContactCommandService;
        this.tenantOpportunityQueryService = tenantOpportunityQueryService;
        this.tenantOpportunityCommandService = tenantOpportunityCommandService;
        this.tenantCustomerNoteCommandService = tenantCustomerNoteCommandService;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留商机迁移阶段的测试构造器，客户备注命令切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService,
                                   TenantOpportunityQueryService tenantOpportunityQueryService,
                                   TenantOpportunityCommandService tenantOpportunityCommandService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerContactCommandService = tenantCustomerContactCommandService;
        this.tenantOpportunityQueryService = tenantOpportunityQueryService;
        this.tenantOpportunityCommandService = tenantOpportunityCommandService;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留客户联系人命令迁移阶段的测试构造器，商机切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService,
                                   TenantCustomerContactCommandService tenantCustomerContactCommandService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerContactCommandService = tenantCustomerContactCommandService;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留客户命令迁移阶段的测试构造器，客户联系人命令切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService,
                                   TenantCustomerCommandService tenantCustomerCommandService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = tenantCustomerCommandService;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留线索合并和转化迁移阶段的测试构造器，客户命令切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService,
                                   TenantLeadMergeService tenantLeadMergeService,
                                   TenantLeadConvertService tenantLeadConvertService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = tenantLeadMergeService;
        this.tenantLeadConvertService = tenantLeadConvertService;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留线索分配迁移阶段的测试构造器，线索合并和转化切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService,
                                   TenantLeadAssignmentService tenantLeadAssignmentService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留线索跟进迁移阶段的测试构造器，线索分配切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService,
                                   TenantLeadFollowService tenantLeadFollowService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = tenantLeadFollowService;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留线索命令迁移阶段的测试构造器，线索跟进切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService,
                                   TenantLeadCommandService tenantLeadCommandService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = tenantLeadCommandService;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留线索导入导出迁移阶段的测试构造器，线索命令切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService,
                                   TenantLeadImportExportService tenantLeadImportExportService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = tenantLeadImportExportService;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留线索查询迁移阶段的测试构造器，线索导入导出切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService,
                                   TenantLeadService tenantLeadService,
                                   TenantLeadOwnerLoadService tenantLeadOwnerLoadService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = tenantLeadService;
        this.tenantLeadOwnerLoadService = tenantLeadOwnerLoadService;
        this.tenantLeadImportExportService = null;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留计费迁移阶段的测试构造器，线索查询切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService,
                                   PlatformPlanQueryService platformPlanQueryService,
                                   TenantBillingService tenantBillingService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingService = tenantBillingService;
        this.tenantLeadService = null;
        this.tenantLeadOwnerLoadService = null;
        this.tenantLeadImportExportService = null;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留 CRM 设置迁移阶段的测试构造器，计费切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService,
                                   TenantCrmSettingsService tenantCrmSettingsService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = tenantCrmSettingsService;
        this.platformPlanQueryService = null;
        this.tenantBillingService = null;
        this.tenantLeadService = null;
        this.tenantLeadOwnerLoadService = null;
        this.tenantLeadImportExportService = null;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留成员管理迁移阶段的测试构造器，CRM 设置切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService,
                                   TenantMemberService tenantMemberService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = tenantMemberService;
        this.tenantCrmSettingsService = null;
        this.platformPlanQueryService = null;
        this.tenantBillingService = null;
        this.tenantLeadService = null;
        this.tenantLeadOwnerLoadService = null;
        this.tenantLeadImportExportService = null;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留资料服务迁移阶段的测试构造器，成员管理切片尚未覆盖的旧测试可继续复用。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers,
                                   TenantProfileService tenantProfileService) {
        this.tenantProfileService = tenantProfileService;
        this.tenantMemberService = null;
        this.tenantCrmSettingsService = null;
        this.platformPlanQueryService = null;
        this.tenantBillingService = null;
        this.tenantLeadService = null;
        this.tenantLeadOwnerLoadService = null;
        this.tenantLeadImportExportService = null;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 保留旧单元测试构造器，未迁移的测试可继续按旧门面装配控制器。
     */
    public TenantConsoleController(RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers) {
        this.tenantProfileService = null;
        this.tenantMemberService = null;
        this.tenantCrmSettingsService = null;
        this.platformPlanQueryService = null;
        this.tenantBillingService = null;
        this.tenantLeadService = null;
        this.tenantLeadOwnerLoadService = null;
        this.tenantLeadImportExportService = null;
        this.tenantLeadCommandService = null;
        this.tenantLeadFollowService = null;
        this.tenantLeadAssignmentService = null;
        this.tenantLeadMergeService = null;
        this.tenantLeadConvertService = null;
        this.tenantCustomerCommandService = null;
        this.tenantCustomerContactCommandService = null;
        this.tenantOpportunityQueryService = null;
        this.tenantOpportunityCommandService = null;
        this.tenantCustomerNoteCommandService = null;
        this.tenantFollowTaskCommandService = null;
        this.tenantFollowTaskGenerationService = null;
        this.tenantMemberSalesTargetService = null;
        this.tenantAutomationService = null;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 校验租户启用状态，统一走租户资料服务，避免租户后台入口继续依赖旧控制台巨型门面。
     */
    private void ensureTenantActive(Long tenantId) {
        tenantProfileService.ensureTenantActive(tenantId);
    }

    /**
     * 解析租户登录上下文并校验企业仍处于启用状态，避免停用租户持旧 Token 继续访问后台。
     */
    private TenantContext tenantContext(Authentication authentication) {
        TenantContext context = TenantContext.from(authentication);
        ensureTenantActive(context.getTenantId());
        return context;
    }

    /**
     * 获取试点反馈服务，缺失时阻止租户反馈入口静默失败。
     */
    private PilotFeedbackService requirePilotFeedbackService() {
        if (pilotFeedbackService == null) {
            throw new IllegalStateException("试点反馈服务不可用");
        }
        return pilotFeedbackService;
    }

    /**
     * 将前端提交的编号参数转换为 Long，避免控制器直接信任弱类型请求体。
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
     * 读取必填长整型参数，批量操作入口用统一错误提示避免空值继续下沉到服务层。
     */
    private Long longValue(Object value, String message) {
        Long parsed = toLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 读取可选字符串参数，客户公海原因等空白值统一交由服务层写入默认说明。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取可选整数参数，弱类型请求体提交空值时使用服务端默认值。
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

    /**
     * 读取批量编号列表，兼容 JSON 数组和逗号分隔字符串，过滤空白项后交给服务层校验租户边界。
     */
    private List<Long> longList(Object value) {
        List<Long> ids = new ArrayList<>();
        if (value instanceof Iterable) {
            for (Object item : (Iterable<?>) value) {
                Long parsed = toLong(item);
                if (parsed != null) {
                    ids.add(parsed);
                }
            }
            return ids;
        }
        if (value != null) {
            for (String item : String.valueOf(value).split(",")) {
                Long parsed = toLong(item);
                if (parsed != null) {
                    ids.add(parsed);
                }
            }
        }
        return ids;
    }

    /**
     * 查询当前租户资料，由租户资料服务负责状态和套餐摘要聚合。
     */
    private Map<String, Object> currentTenant(Long tenantId) {
        return tenantProfileService.currentTenant(tenantId);
    }

    /**
     * 查询租户看板资料，由租户资料服务负责订阅权益和用量摘要。
     */
    private Map<String, Object> tenantDashboard(Long tenantId) {
        return tenantProfileService.tenantDashboard(tenantId);
    }

    /**
     * 更新当前租户资料，控制器只传递登录态上下文，业务校验下沉到租户资料服务。
     */
    private Map<String, Object> updateCurrentTenantProfile(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantProfileService.updateCurrentTenantProfile(tenantId, actorUserId, body);
    }

    /**
     * 查询租户成员列表，统一走成员领域服务，保持成员读模型边界清晰。
     */
    private List<Map<String, Object>> tenantMembers(Long tenantId) {
        return tenantMemberService.tenantMembers(tenantId);
    }

    /**
     * 查询成员选择器数据，租户和当前用户信息只取自服务端上下文。
     */
    private List<Map<String, Object>> selectableTenantMembers(TenantContext context, Map<String, Object> params) {
        return tenantMemberService.selectableMembers(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), params);
    }

    /**
     * 邀请租户成员，租户编号和操作者编号都来自服务端登录态。
     */
    private Map<String, Object> inviteTenantMember(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantMemberService.inviteTenantMember(tenantId, actorUserId, body);
    }

    /**
     * 更新租户成员状态，走成员领域服务保证租户边界和审计一致。
     */
    private Map<String, Object> updateTenantMemberStatus(Long tenantId, Long actorUserId,
                                                         Long memberId, Map<String, Object> body) {
        return tenantMemberService.updateTenantMemberStatus(tenantId, actorUserId, memberId, body);
    }

    /**
     * 更新租户成员角色，走成员领域服务保证角色变更逻辑集中维护。
     */
    private Map<String, Object> updateTenantMemberRole(Long tenantId, Long actorUserId,
                                                       Long memberId, Map<String, Object> body) {
        return tenantMemberService.updateTenantMemberRole(tenantId, actorUserId, memberId, body);
    }

    /**
     * 邀请 owner，服务层会再次确认操作者是数据库中的当前启用 owner。
     */
    private Map<String, Object> inviteTenantOwner(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantMemberService.inviteTenantOwner(tenantId, actorUserId, body);
    }

    /**
     * 调整 owner 状态，服务层通过事务行锁保护最后一个启用 owner。
     */
    private Map<String, Object> updateTenantOwnerStatus(Long tenantId, Long actorUserId,
                                                        Long memberId, Map<String, Object> body) {
        return tenantMemberService.updateTenantOwnerStatus(tenantId, actorUserId, memberId, body);
    }

    /**
     * 调整 owner 角色，普通成员角色接口不能授予或降级 owner。
     */
    private Map<String, Object> updateTenantOwnerRole(Long tenantId, Long actorUserId,
                                                      Long memberId, Map<String, Object> body) {
        return tenantMemberService.updateTenantOwnerRole(tenantId, actorUserId, memberId, body);
    }

    /**
     * 原子转移 owner，目标提升和原 owner 降级在同一事务中完成。
     */
    private Map<String, Object> transferTenantOwner(Long tenantId, Long actorUserId,
                                                    Long memberId, Map<String, Object> body) {
        return tenantMemberService.transferTenantOwner(tenantId, actorUserId, memberId, body);
    }

    /**
     * 查询租户部门列表，生产路径走组织服务按当前租户限定。
     */
    private List<Map<String, Object>> tenantDepartments(Long tenantId) {
        return tenantOrgService.departments(tenantId);
    }

    /**
     * 查询部门选择器数据，租户和当前用户信息只取自服务端上下文。
     */
    private List<Map<String, Object>> selectableTenantDepartments(TenantContext context, Map<String, Object> params) {
        return tenantOrgService.selectableDepartments(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), params);
    }

    /**
     * 查询 CRM 对象选择器数据，租户、用户和角色均来自服务端登录态上下文。
     */
    private List<Map<String, Object>> selectableCrmOptions(TenantContext context, String objectType,
                                                           Map<String, Object> params) {
        if (tenantCrmSelectorService == null) {
            throw new IllegalStateException("CRM 对象选择组件不可用");
        }
        return tenantCrmSelectorService.selectableOptions(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), objectType, params);
    }

    /**
     * 新增租户部门，生产路径走组织服务校验父部门归属。
     */
    private Map<String, Object> createTenantDepartment(Long tenantId, Map<String, Object> body) {
        return tenantOrgService.createDepartment(tenantId, body);
    }

    /**
     * 调整成员所属部门，生产路径走组织服务校验成员和部门归属。
     */
    private Map<String, Object> assignTenantMemberDepartment(Long tenantId, Long memberId, Map<String, Object> body) {
        return tenantOrgService.assignMemberDepartment(tenantId, memberId, body);
    }

    /**
     * 查询 CRM 设置，走 CRM 设置领域服务维护租户配置边界。
     */
    private Map<String, Object> tenantCrmSettings(Long tenantId) {
        return tenantCrmSettingsService.tenantCrmSettings(tenantId);
    }

    /**
     * 更新 CRM 设置，走 CRM 设置领域服务统一处理校验、落库和审计。
     */
    private Map<String, Object> updateTenantCrmSettings(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantCrmSettingsService.updateTenantCrmSettings(tenantId, actorUserId, body);
    }

    /**
     * 查询当前租户销售流程配置，供商机阶段筛选、新建和推进统一使用。
     */
    private Map<String, Object> tenantSalesProcess(Long tenantId) {
        return tenantSalesProcessService.tenantSalesProcess(tenantId);
    }

    /**
     * 更新当前租户销售流程配置，租户边界和审计操作者都来自登录态。
     */
    private Map<String, Object> updateTenantSalesProcess(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantSalesProcessService.saveTenantSalesProcess(tenantId, actorUserId, body);
    }

    /**
     * 查询可购买套餐列表，统一复用平台套餐查询服务。
     */
    private List<Map<String, Object>> billingPlans() {
        return platformPlanQueryService.plans();
    }

    /**
     * 创建租户套餐订单，生产路径走租户计费服务，避免控制器承载订单金额和套餐逻辑。
     */
    private Map<String, Object> createTenantOrder(Long tenantId, Map<String, Object> body) {
        return tenantBillingService.createTenantOrder(tenantId, body);
    }

    /**
     * 创建租户续费订单，生产路径走租户计费服务统一识别当前订阅。
     */
    private Map<String, Object> createTenantRenewalOrder(Long tenantId, Map<String, Object> body) {
        return tenantBillingService.createTenantRenewalOrder(tenantId, body);
    }

    /**
     * 查询租户计费订单详情，生产路径走租户计费服务保证订单租户边界。
     */
    private Map<String, Object> tenantBillingOrderDetail(Long tenantId, String orderNo) {
        return tenantBillingService.tenantBillingOrderDetail(tenantId, orderNo);
    }

    /**
     * 查询租户线索列表，生产路径走线索领域服务统一处理租户和角色数据范围。
     */
    private List<Map<String, Object>> tenantLeads(Long tenantId, String keyword,
                                                  Long currentUserId, String roleCode) {
        return tenantLeadService.tenantLeads(tenantId, keyword, currentUserId, roleCode);
    }

    /**
     * 分页查询租户线索池，生产路径走线索领域服务统一处理筛选、分页和成员可见范围。
     */
    private Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                                Long ownerUserId, String viewScope, String followScope,
                                                String createdStart, String createdEnd, long page, long pageSize,
                                                Long currentUserId, String roleCode) {
        return tenantLeadService.tenantLeadsPage(tenantId, keyword, status, source, ownerUserId,
                viewScope, followScope, createdStart, createdEnd, page, pageSize, currentUserId, roleCode);
    }

    /**
     * 汇总线索质量，生产路径走线索领域服务避免统计逻辑继续堆在旧门面。
     */
    private Map<String, Object> tenantLeadQualitySummary(Long tenantId, Long currentUserId, String roleCode) {
        return tenantLeadService.tenantLeadQualitySummary(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询重复线索，生产路径走线索领域服务统一维护重复规则。
     */
    private Map<String, Object> tenantLeadDuplicates(Long tenantId, Long currentUserId, String roleCode,
                                                     String duplicateRule) {
        return tenantLeadService.tenantLeadDuplicates(tenantId, currentUserId, roleCode, duplicateRule);
    }

    /**
     * 汇总线索负责人负载，生产路径走负责人负载服务隔离分配容量计算。
     */
    private Map<String, Object> tenantLeadOwnerLoads(Long tenantId) {
        return tenantLeadOwnerLoadService.tenantLeadOwnerLoads(tenantId);
    }

    /**
     * 导出租户线索，生产路径走线索导入导出服务统一处理套餐权益和角色数据范围。
     */
    private Map<String, Object> exportTenantLeads(Long tenantId, Long actorUserId, String roleCode) {
        return tenantLeadImportExportService.exportTenantLeads(tenantId, actorUserId, roleCode);
    }

    /**
     * 预览租户线索导入，生产路径走线索导入导出服务完成 CSV 解析和冲突摘要。
     */
    private Map<String, Object> previewTenantLeadImport(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantLeadImportExportService.previewTenantLeadImport(tenantId, actorUserId, body);
    }

    /**
     * 导入租户线索，生产路径走线索导入导出服务集中处理容量、落库和审计。
     */
    private Map<String, Object> importTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantLeadImportExportService.importTenantLeads(tenantId, actorUserId, body);
    }

    /**
     * 获取公开表单服务，缺失时显式报错，便于定位装配问题而不是返回 404。
     */
    private TenantLeadFormService requireTenantLeadFormService() {
        if (tenantLeadFormService == null) {
            throw new IllegalStateException("公开表单组件不可用");
        }
        return tenantLeadFormService;
    }

    /**
     * 获取 Campaign 服务，缺失时显式报错，避免营销活动入口静默返回空数据。
     */
    private TenantCampaignService requireTenantCampaignService() {
        if (tenantCampaignService == null) {
            throw new IllegalStateException("Campaign 组件不可用");
        }
        return tenantCampaignService;
    }

    /**
     * 获取导入错误报告服务，缺失时显式报错便于定位装配问题。
     */
    private TenantImportErrorReportService requireTenantImportErrorReportService() {
        if (tenantImportErrorReportService == null) {
            throw new IllegalStateException("导入错误报告组件不可用");
        }
        return tenantImportErrorReportService;
    }

    /**
     * 获取导入执行服务，预检任务和正式导入都必须走统一状态机闭环。
     */
    private TenantImportExecutionService requireTenantImportExecutionService() {
        if (tenantImportExecutionService == null) {
            throw new IllegalStateException("导入执行组件不可用");
        }
        return tenantImportExecutionService;
    }

    /**
     * 获取导入任务详情服务，详情读取必须复用后端租户边界。
     */
    private TenantImportJobDetailService requireTenantImportJobDetailService() {
        if (tenantImportJobDetailService == null) {
            throw new IllegalStateException("导入详情组件不可用");
        }
        return tenantImportJobDetailService;
    }

    /**
     * 获取导入质量任务服务，缺失时返回明确装配错误。
     */
    private TenantImportQualityTaskService requireTenantImportQualityTaskService() {
        if (tenantImportQualityTaskService == null) {
            throw new IllegalStateException("导入质量任务组件不可用");
        }
        return tenantImportQualityTaskService;
    }

    /**
     * 获取导入回滚服务，缺失时返回明确错误避免控制器空指针。
     */
    private TenantImportRollbackService requireTenantImportRollbackService() {
        if (tenantImportRollbackService == null) {
            throw new IllegalStateException("导入回滚组件不可用");
        }
        return tenantImportRollbackService;
    }

    /**
     * 新增租户线索，生产路径走线索命令服务统一处理容量、字段校验和审计。
     */
    private Map<String, Object> createTenantLead(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantLeadCommandService.createTenantLead(tenantId, actorUserId, body);
    }

    /**
     * 编辑租户线索，生产路径走线索命令服务保证只更新当前租户内数据。
     */
    private Map<String, Object> updateTenantLead(Long tenantId, Long actorUserId,
                                                 Long leadId, Map<String, Object> body) {
        return tenantLeadCommandService.updateTenantLead(tenantId, actorUserId, leadId, body);
    }

    /**
     * 删除租户线索，生产路径走线索命令服务统一保护已转化线索和审计链路。
     */
    private Map<String, Object> deleteTenantLead(Long tenantId, Long actorUserId, Long leadId) {
        return tenantLeadCommandService.deleteTenantLead(tenantId, actorUserId, leadId);
    }

    /**
     * 查询租户线索跟进记录，生产路径走线索跟进服务统一处理线索归属和角色范围。
     */
    private List<Map<String, Object>> tenantLeadFollowRecords(Long tenantId, Long leadId,
                                                              Long currentUserId, String roleCode) {
        return tenantLeadFollowService.tenantLeadFollowRecords(tenantId, leadId, currentUserId, roleCode);
    }

    /**
     * 新增租户线索跟进记录，生产路径走线索跟进服务集中处理记录落库、待办派生和审计。
     */
    private Map<String, Object> createTenantLeadFollowRecord(Long tenantId, Long actorUserId,
                                                             Long leadId, Map<String, Object> body) {
        return tenantLeadFollowService.createTenantLeadFollowRecord(tenantId, actorUserId, leadId, body);
    }

    /**
     * 分配租户线索负责人，生产路径走线索分配服务统一校验负责人归属和写入变更历史。
     */
    private Map<String, Object> assignTenantLead(Long tenantId, Long actorUserId,
                                                 Long leadId, Map<String, Object> body) {
        return tenantLeadAssignmentService.assignTenantLead(tenantId, actorUserId, leadId, body);
    }

    /**
     * 批量分配租户线索，生产路径走线索分配服务逐条收敛当前租户线索范围。
     */
    private Map<String, Object> batchAssignTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantLeadAssignmentService.batchAssignTenantLeads(tenantId, actorUserId, body);
    }

    /**
     * 自动分配租户线索，生产路径走线索分配服务统一计算成员负载和分配结果。
     */
    private Map<String, Object> autoAssignTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantLeadAssignmentService.autoAssignTenantLeads(tenantId, actorUserId, body);
    }

    /**
     * 查询租户线索负责人变更历史，生产路径走线索分配服务复用线索可见范围校验。
     */
    private List<Map<String, Object>> tenantLeadAssignmentHistory(Long tenantId, Long leadId,
                                                                  Long currentUserId, String roleCode) {
        return tenantLeadAssignmentService.tenantLeadAssignmentHistory(tenantId, leadId, currentUserId, roleCode);
    }

    /**
     * 合并重复线索，生产路径走线索合并服务统一处理主线索选择、从线索归档和审计。
     */
    private Map<String, Object> mergeTenantLeads(Long tenantId, Long actorUserId,
                                                 String roleCode, Map<String, Object> body) {
        return tenantLeadMergeService.mergeTenantLeads(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 将线索转化为客户，生产路径走线索转化服务维护客户创建和线索状态一致性。
     */
    private Map<String, Object> convertTenantLead(Long tenantId, Long actorUserId,
                                                  Long leadId, Map<String, Object> body) {
        return tenantLeadConvertService.convertTenantLead(tenantId, actorUserId, leadId, body);
    }

    /**
     * 查询重复客户候选组，生产路径走客户合并服务统一维护重复规则。
     */
    private Map<String, Object> tenantCustomerDuplicates(Long tenantId, String duplicateRule) {
        if (tenantCustomerMergeService == null) {
            throw new IllegalStateException("客户合并组件不可用");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("duplicateRule", duplicateRule == null || duplicateRule.trim().isEmpty() ? "name" : duplicateRule.trim());
        data.put("groups", tenantCustomerMergeService.findDuplicateTenantCustomers(tenantId, duplicateRule));
        return data;
    }

    /**
     * 合并重复客户，生产路径走客户合并服务迁移关联对象并写入审计。
     */
    private Map<String, Object> mergeTenantCustomers(Long tenantId, Long actorUserId,
                                                     String roleCode, Map<String, Object> body) {
        if (tenantCustomerMergeService == null) {
            throw new IllegalStateException("客户合并组件不可用");
        }
        return tenantCustomerMergeService.mergeTenantCustomers(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 新增租户客户，生产路径走客户命令服务统一执行套餐容量和负责人归属校验。
     */
    private Map<String, Object> createTenantCustomer(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantCustomerCommandService.createTenantCustomer(tenantId, actorUserId, body);
    }

    /**
     * 编辑租户客户，生产路径走客户命令服务维护负责人历史和客户评分变化。
     */
    private Map<String, Object> updateTenantCustomer(Long tenantId, Long actorUserId,
                                                     Long customerId, Map<String, Object> body) {
        return tenantCustomerCommandService.updateTenantCustomer(tenantId, actorUserId, customerId, body);
    }

    /**
     * 转移租户客户负责人，生产路径走客户命令服务写入交接原因和负责人历史。
     */
    private Map<String, Object> transferTenantCustomer(Long tenantId, Long actorUserId, String roleCode,
                                                       Long customerId, Map<String, Object> body) {
        return tenantCustomerCommandService.transferTenantCustomer(tenantId, actorUserId, roleCode, customerId, body);
    }

    /**
     * 将客户放入公海，生产路径走客户公海服务清空负责人并写入回收历史。
     */
    private Map<String, Object> enterTenantCustomerPublicPool(Long tenantId, Long actorUserId,
                                                              Long customerId, Map<String, Object> body) {
        if (tenantCustomerPoolService == null) {
            throw new IllegalStateException("客户公海组件不可用");
        }
        return tenantCustomerPoolService.enterPublicPool(tenantId, actorUserId, customerId,
                optionalString(body == null ? null : body.get("reason")));
    }

    /**
     * 从公海领取客户，生产路径走客户公海服务校验成员状态和领取上限。
     */
    private Map<String, Object> claimTenantCustomerFromPublicPool(Long tenantId, Long actorUserId, Long customerId) {
        if (tenantCustomerPoolService == null) {
            throw new IllegalStateException("客户公海组件不可用");
        }
        return tenantCustomerPoolService.claimPublicCustomer(tenantId, actorUserId, customerId);
    }

    /**
     * 标记当前租户超期未跟进客户为待回收，第一版只执行站内规则和审计。
     */
    private Map<String, Object> markTenantStaleCustomersPendingRecycle(Long tenantId, Long actorUserId,
                                                                       Map<String, Object> body) {
        if (tenantCustomerPoolService == null) {
            throw new IllegalStateException("客户公海组件不可用");
        }
        return tenantCustomerPoolService.markStaleCustomersPendingRecycle(tenantId, actorUserId,
                intValue(body == null ? null : body.get("staleDays"), 30));
    }

    /**
     * 删除租户客户，生产路径走客户命令服务保护来源线索客户的追溯链路。
     */
    private Map<String, Object> deleteTenantCustomer(Long tenantId, Long actorUserId, Long customerId) {
        return tenantCustomerCommandService.deleteTenantCustomer(tenantId, actorUserId, customerId);
    }

    /**
     * 查询客户列表，生产路径走客户查询服务按租户、关键字和当前角色范围读取。
     */
    private List<Map<String, Object>> tenantCustomers(Long tenantId, String keyword,
                                                      Long currentUserId, String roleCode) {
        return tenantCustomerQueryService.tenantCustomers(tenantId, keyword, currentUserId, roleCode);
    }

    /**
     * 分页查询客户，生产路径走客户查询服务统一规范分页参数和优先级筛选。
     */
    private Map<String, Object> tenantCustomersPage(Long tenantId, String keyword, String priority,
                                                    long page, long pageSize, Long currentUserId, String roleCode) {
        return tenantCustomerQueryService.tenantCustomersPage(tenantId, keyword, priority, page, pageSize,
                currentUserId, roleCode);
    }

    /**
     * 查询客户详情，生产路径走客户查询服务按当前租户和负责人范围读取。
     */
    private Map<String, Object> tenantCustomerDetail(Long tenantId, Long customerId,
                                                     Long currentUserId, String roleCode) {
        return tenantCustomerQueryService.tenantCustomerDetail(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 查询客户时间线，生产路径走客户查询服务聚合当前租户客户生命周期事件。
     */
    private List<Map<String, Object>> tenantCustomerTimeline(Long tenantId, Long customerId,
                                                            Long currentUserId, String roleCode) {
        return tenantCustomerQueryService.tenantCustomerTimeline(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 查询重点客户视图，生产路径走客户查询服务统一处理客户优先级和商机摘要。
     */
    private List<Map<String, Object>> tenantPriorityCustomers(Long tenantId, Long currentUserId, String roleCode) {
        return tenantCustomerQueryService.tenantPriorityCustomers(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询销售工作台，生产路径走销售工作台查询服务统一处理套餐权益和销售驾驶舱聚合口径。
     */
    private Map<String, Object> tenantSalesWorkbench(Long tenantId, Long currentUserId, String roleCode) {
        return tenantSalesWorkbenchQueryService.tenantSalesWorkbench(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询每日待办摘要，当前接口不触发邮件或外部通知，只返回工作台展示所需计数。
     */
    private Map<String, Object> currentUserNotificationDigest(Long tenantId, Long currentUserId) {
        return tenantNotificationDigestService.currentUserDailyDigest(tenantId, currentUserId);
    }

    /**
     * 查询当前用户站内通知列表，服务层会强制追加租户和接收人过滤条件。
     */
    private Map<String, Object> currentUserNotifications(Long tenantId, Long currentUserId, String readStatus) {
        return tenantNotificationService.currentUserNotifications(tenantId, currentUserId, readStatus);
    }

    /**
     * 标记当前用户通知已读，通知编号必须属于当前租户当前接收人。
     */
    private Map<String, Object> markCurrentUserNotificationRead(Long tenantId, Long currentUserId,
                                                                Long notificationId) {
        return tenantNotificationService.markCurrentUserNotificationRead(tenantId, currentUserId, notificationId);
    }

    /**
     * 查询预计收入预测，开放商机预测和赢单金额由服务层分开计算。
     */
    private Map<String, Object> tenantRevenueForecast(Long tenantId, Long currentUserId, String roleCode,
                                                      String rangeType, String startDate, String endDate) {
        return tenantRevenueForecastService.tenantRevenueForecast(tenantId, currentUserId, roleCode,
                rangeType, startDate, endDate);
    }

    /**
     * 提交商机预测承诺，服务层会按角色范围生成提交快照并忽略前端租户编号。
     */
    private Map<String, Object> submitTenantOpportunityForecastCommit(Long tenantId, Long currentUserId,
                                                                      String roleCode,
                                                                      Map<String, Object> body) {
        return tenantOpportunityForecastCommitService.submitForecastCommit(tenantId, currentUserId, roleCode, body);
    }

    /**
     * 查询来源转化报表，线索、客户、商机和赢单按来源聚合。
     */
    private List<Map<String, Object>> tenantSourceConversionReport(Long tenantId, Long currentUserId,
                                                                   String roleCode) {
        return tenantSourceConversionReportService.tenantSourceConversionReport(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询老板看板汇总，生产路径走老板看板查询服务收敛租户、角色和套餐指标。
     */
    private Map<String, Object> tenantBossDashboardSummary(Long tenantId, Long currentUserId, String roleCode) {
        return tenantBossDashboardQueryService.tenantBossDashboardSummary(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询老板看板成员排行，生产路径走老板看板查询服务统一处理团队读取范围。
     */
    private List<Map<String, Object>> tenantBossDashboardMemberRanking(Long tenantId, Long currentUserId,
                                                                       String roleCode) {
        return tenantBossDashboardQueryService.tenantBossDashboardMemberRanking(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询老板看板转化统计，生产路径走老板看板查询服务统一处理租户和角色数据边界。
     */
    private Map<String, Object> tenantBossDashboardConversionStats(Long tenantId, Long currentUserId,
                                                                   String roleCode) {
        return tenantBossDashboardQueryService.tenantBossDashboardConversionStats(tenantId, currentUserId, roleCode);
    }

    /**
     * 查询老板看板丢单原因统计，生产路径走老板看板查询服务统一处理租户和角色数据边界。
     */
    private List<Map<String, Object>> tenantBossDashboardLossReasonStats(Long tenantId, Long currentUserId,
                                                                         String roleCode) {
        return tenantBossDashboardQueryService.tenantBossDashboardLossReasonStats(tenantId, currentUserId, roleCode);
    }

    /**
     * 导出租户客户，生产路径走客户查询服务统一校验套餐权益、导出范围和审计。
     */
    private Map<String, Object> exportTenantCustomers(Long tenantId, Long actorUserId, String roleCode) {
        return tenantCustomerQueryService.exportTenantCustomers(tenantId, actorUserId, roleCode);
    }

    /**
     * 导入租户客户，生产路径走客户查询服务按服务端租户和操作者写入。
     */
    private Map<String, Object> importTenantCustomers(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantCustomerQueryService.importTenantCustomers(tenantId, actorUserId, body);
    }

    /**
     * 新增客户联系人，生产路径走联系人命令服务集中校验客户归属和联系人字段。
     */
    private Map<String, Object> createTenantCustomerContact(Long tenantId, Long actorUserId,
                                                            String roleCode, Long customerId,
                                                            Map<String, Object> body) {
        return tenantCustomerContactCommandService.createTenantCustomerContact(
                tenantId, actorUserId, roleCode, customerId, body);
    }

    /**
     * 编辑客户联系人，生产路径走联系人命令服务统一维护租户、客户和联系人边界。
     */
    private Map<String, Object> updateTenantCustomerContact(Long tenantId, Long actorUserId,
                                                            String roleCode, Long customerId, Long contactId,
                                                            Map<String, Object> body) {
        return tenantCustomerContactCommandService.updateTenantCustomerContact(tenantId, actorUserId,
                roleCode, customerId, contactId, body);
    }

    /**
     * 删除客户联系人，生产路径走联系人命令服务保证删除范围只落在当前租户客户下。
     */
    private Map<String, Object> deleteTenantCustomerContact(Long tenantId, Long actorUserId,
                                                            String roleCode, Long customerId, Long contactId) {
        return tenantCustomerContactCommandService.deleteTenantCustomerContact(tenantId, actorUserId,
                roleCode, customerId, contactId);
    }

    /**
     * 查询客户联系人列表，生产路径走联系人查询服务统一收敛租户、客户和角色读取范围。
     */
    private List<Map<String, Object>> tenantCustomerContacts(Long tenantId, Long customerId,
                                                             Long currentUserId, String roleCode) {
        return tenantCustomerContactQueryService.tenantCustomerContacts(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 导出客户联系人，生产路径走联系人查询服务复用读取范围、套餐权益和导出审计。
     */
    private Map<String, Object> exportTenantCustomerContacts(Long tenantId, Long actorUserId,
                                                             Long customerId, String roleCode) {
        return tenantCustomerContactQueryService.exportTenantCustomerContacts(tenantId, actorUserId,
                customerId, roleCode);
    }

    /**
     * 导入客户联系人，生产路径走联系人查询服务统一校验客户归属、容量权益和服务端租户边界。
     */
    private Map<String, Object> importTenantCustomerContacts(Long tenantId, Long actorUserId,
                                                             Long customerId, Map<String, Object> body) {
        return tenantCustomerContactQueryService.importTenantCustomerContacts(tenantId, actorUserId,
                customerId, body);
    }

    /**
     * 查询租户商机列表，生产路径走商机查询服务按角色收敛客户和负责人范围。
     */
    private List<Map<String, Object>> tenantOpportunities(Long tenantId, String pipelineCode, String stage, String status,
                                                          Long ownerUserId, Integer minAmountCent,
                                                          Integer maxAmountCent, String expectedCloseStart,
                                                          String expectedCloseEnd, Long currentUserId,
                                                          String roleCode) {
        return tenantOpportunityQueryService.tenantOpportunities(tenantId, pipelineCode, stage, status, ownerUserId,
                minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd, currentUserId, roleCode);
    }

    /**
     * 查询租户商机看板，生产路径复用商机查询服务的数据范围和阶段配置口径。
     */
    private Map<String, Object> tenantOpportunityKanban(Long tenantId, String pipelineCode, String stage, String status,
                                                        Long ownerUserId, Integer minAmountCent,
                                                        Integer maxAmountCent, String expectedCloseStart,
                                                        String expectedCloseEnd, Long currentUserId,
                                                        String roleCode) {
        return tenantOpportunityQueryService.tenantOpportunityKanban(tenantId, pipelineCode, stage, status, ownerUserId,
                minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd, currentUserId, roleCode);
    }

    /**
     * 创建租户商机，生产路径走商机命令服务统一校验客户归属、负责人和金额。
     */
    private Map<String, Object> createTenantOpportunity(Long tenantId, Long actorUserId,
                                                        String roleCode, Map<String, Object> body) {
        return tenantOpportunityCommandService.createTenantOpportunity(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 推进租户商机阶段，生产路径走商机命令服务维护赢单、输单和漏斗状态一致性。
     */
    private Map<String, Object> updateTenantOpportunityStage(Long tenantId, Long actorUserId,
                                                             String roleCode, Long opportunityId,
                                                             Map<String, Object> body) {
        return tenantOpportunityCommandService.updateTenantOpportunityStage(tenantId, actorUserId,
                roleCode, opportunityId, body);
    }

    /**
     * 编辑租户商机基础资料，生产路径走商机命令服务保护租户、客户和负责人边界。
     */
    private Map<String, Object> updateTenantOpportunity(Long tenantId, Long actorUserId,
                                                        String roleCode, Long opportunityId,
                                                        Map<String, Object> body) {
        return tenantOpportunityCommandService.updateTenantOpportunity(tenantId, actorUserId,
                roleCode, opportunityId, body);
    }

    /**
     * 查询产品目录，生产路径走产品服务按当前租户限定状态筛选。
     */
    private List<Map<String, Object>> tenantProducts(Long tenantId, String status) {
        return tenantProductService.tenantProducts(tenantId, status);
    }

    /**
     * 新增产品目录项，生产路径走产品服务校验编码、价格和租户边界。
     */
    private Map<String, Object> createTenantProduct(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantProductService.createTenantProduct(tenantId, actorUserId, body);
    }

    /**
     * 更新产品状态，停用仅影响后续选择，不改写历史成交快照。
     */
    private Map<String, Object> updateTenantProductStatus(Long tenantId, Long actorUserId,
                                                          Long productId, Map<String, Object> body) {
        String status = body == null ? null : String.valueOf(body.get("status"));
        return tenantProductService.updateTenantProductStatus(tenantId, actorUserId, productId, status);
    }

    /**
     * 查询商机产品明细，生产路径先由服务层校验商机归属当前租户。
     */
    private List<Map<String, Object>> opportunityLineItems(Long tenantId, Long currentUserId,
                                                           String roleCode, Long opportunityId) {
        return tenantOpportunityLineItemService.opportunityLineItems(tenantId, currentUserId, roleCode, opportunityId);
    }

    /**
     * 保存商机产品明细，服务层用整体替换保证明细金额和商机金额一致。
     */
    private Map<String, Object> saveOpportunityLineItems(Long tenantId, Long actorUserId,
                                                         String roleCode, Long opportunityId,
                                                         List<Map<String, Object>> items) {
        return tenantOpportunityLineItemService.saveOpportunityLineItems(tenantId, actorUserId,
                roleCode, opportunityId, items);
    }

    /**
     * 查询报价单列表，商机编号为空时返回当前租户报价。
     */
    private List<Map<String, Object>> tenantQuotes(Long tenantId, Long currentUserId,
                                                    String roleCode, Long opportunityId) {
        return tenantQuoteService.tenantQuotes(tenantId, currentUserId, roleCode, opportunityId);
    }

    /**
     * 从商机生成报价，服务层复制商机产品明细形成报价快照。
     */
    private Map<String, Object> createTenantQuoteFromOpportunity(Long tenantId, Long actorUserId,
                                                                 String roleCode, Long opportunityId,
                                                                 Map<String, Object> body) {
        return tenantQuoteService.createQuoteFromOpportunity(tenantId, actorUserId, roleCode, opportunityId, body);
    }

    /**
     * 更新报价单状态，服务层限定状态白名单并写入审计。
     */
    private Map<String, Object> updateTenantQuoteStatus(Long tenantId, Long actorUserId, String roleCode,
                                                        Long quoteId, Map<String, Object> body) {
        return tenantQuoteService.updateQuoteStatus(tenantId, actorUserId, roleCode, quoteId, body);
    }

    /**
     * 复制修订报价单，服务层按来源报价校验租户和商机关联客户写权限。
     */
    private Map<String, Object> reviseTenantQuote(Long tenantId, Long actorUserId, String roleCode,
                                                  Long quoteId, Map<String, Object> body) {
        return tenantQuoteService.reviseQuote(tenantId, actorUserId, roleCode, quoteId, body);
    }

    /**
     * 查询客户合同，服务层按角色限制普通成员只能读取本人客户。
     */
    private List<Map<String, Object>> tenantCustomerContracts(Long tenantId, Long currentUserId,
                                                              String roleCode, Long customerId) {
        return tenantContractService.customerContracts(tenantId, currentUserId, roleCode, customerId);
    }

    /**
     * 从赢单商机生成合同，合同只作为内部经营记录，不触发真实支付。
     */
    private Map<String, Object> createTenantContractFromOpportunity(Long tenantId, Long actorUserId,
                                                                    String roleCode, Long opportunityId,
                                                                    Map<String, Object> body) {
        return tenantContractService.createContractFromOpportunity(tenantId, actorUserId,
                roleCode, opportunityId, body);
    }

    /**
     * 更新合同状态，服务层校验合同属于当前租户并写入审计。
     */
    private Map<String, Object> updateTenantContractStatus(Long tenantId, Long actorUserId, String roleCode,
                                                           Long contractId, Map<String, Object> body) {
        return tenantContractService.updateContractStatus(tenantId, actorUserId, roleCode, contractId, body);
    }

    /**
     * 基于当前租户合同创建变更或续签版本，不触发真实收款、发票或税务。
     */
    private Map<String, Object> createTenantContractVersion(Long tenantId, Long actorUserId, String roleCode,
                                                            Long contractId, Map<String, Object> body) {
        return tenantContractService.createContractVersion(tenantId, actorUserId, roleCode, contractId, body);
    }

    /**
     * 查询审批中心列表，scope 控制待审、我发起和已完成分组。
     */
    private List<Map<String, Object>> tenantApprovalCenterRows(Long tenantId, Long currentUserId,
                                                               String roleCode, String scope) {
        return tenantApprovalService.approvalCenterRows(tenantId, currentUserId, roleCode, scope);
    }

    /**
     * 审批通过指定实例，审批结果由服务层同步业务对象状态。
     */
    private Map<String, Object> approveTenantApproval(Long tenantId, Long actorUserId,
                                                      Long approvalId, Map<String, Object> body) {
        return tenantApprovalService.approve(tenantId, actorUserId, approvalId,
                body == null ? null : String.valueOf(body.get("comment")));
    }

    /**
     * 审批拒绝指定实例，拒绝原因进入审批操作记录。
     */
    private Map<String, Object> rejectTenantApproval(Long tenantId, Long actorUserId,
                                                     Long approvalId, Map<String, Object> body) {
        return tenantApprovalService.reject(tenantId, actorUserId, approvalId,
                body == null ? null : String.valueOf(body.get("comment")));
    }

    /**
     * 撤回本人发起的待审批实例，服务层校验发起人和租户边界。
     */
    private Map<String, Object> withdrawTenantApproval(Long tenantId, Long actorUserId,
                                                       Long approvalId, Map<String, Object> body) {
        return tenantApprovalService.withdraw(tenantId, actorUserId, approvalId,
                body == null ? null : String.valueOf(body.get("comment")));
    }

    /**
     * 创建客户工单，服务层校验客户归属和普通成员数据范围。
     */
    private Map<String, Object> createTenantTicket(Long tenantId, Long actorUserId,
                                                   String roleCode, Map<String, Object> body) {
        return tenantTicketService.createTicket(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 更新工单状态，处理说明只作为站内记录保存。
     */
    private Map<String, Object> updateTenantTicketStatus(Long tenantId, Long actorUserId,
                                                         String roleCode, Long ticketId, Map<String, Object> body) {
        return tenantTicketService.updateTicketStatus(tenantId, actorUserId, roleCode, ticketId,
                body == null ? null : String.valueOf(body.get("status")),
                body == null ? null : String.valueOf(body.get("content")));
    }

    /**
     * 查询客户工单，客户详情页通过该接口展示最近工单。
     */
    private List<Map<String, Object>> tenantCustomerTickets(Long tenantId, Long currentUserId,
                                                            String roleCode, Long customerId) {
        return tenantTicketService.customerTickets(tenantId, currentUserId, roleCode, customerId);
    }

    /**
     * 创建客户成功回访记录，回访只作为站内客户成功记录保存。
     */
    private Map<String, Object> createCustomerSuccessVisit(Long tenantId, Long actorUserId,
                                                           String roleCode, Map<String, Object> body) {
        return tenantCustomerSuccessService.createVisit(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 查询客户回访记录，客户编号和租户编号共同限定数据范围。
     */
    private List<Map<String, Object>> tenantCustomerSuccessVisits(Long tenantId, Long currentUserId,
                                                                  String roleCode, Long customerId) {
        return tenantCustomerSuccessService.customerVisits(tenantId, currentUserId, roleCode, customerId);
    }

    /**
     * 查询客户成功看板，筛选条件只用于收敛当前可见数据。
     */
    private Map<String, Object> customerSuccessDashboard(Long tenantId, Long currentUserId,
                                                         String roleCode, Map<String, Object> filters) {
        return tenantCustomerSuccessDashboardService.dashboard(tenantId, currentUserId, roleCode, filters);
    }

    /**
     * 查询客户成功工作台聚合数据，服务层继续按当前用户角色和负责人范围收敛。
     */
    private Map<String, Object> customerSuccessWorkbench(Long tenantId, Long currentUserId,
                                                         String roleCode, Map<String, Object> filters) {
        return tenantCustomerSuccessWorkbenchService.workbench(tenantId, currentUserId, roleCode, filters);
    }

    /**
     * 查询客户成功经营指标，指标口径复用工作台和健康度读模型。
     */
    private Map<String, Object> customerSuccessMetrics(Long tenantId, Long currentUserId,
                                                       String roleCode, Map<String, Object> filters) {
        return tenantCustomerSuccessMetricsService.metrics(tenantId, currentUserId, roleCode, filters);
    }

    /**
     * 查询客户健康度分页读模型，筛选条件只缩小当前用户数据范围。
     */
    private Map<String, Object> customerHealthPage(Long tenantId, Long currentUserId, String roleCode,
                                                   Map<String, Object> filters, long page, long pageSize) {
        return tenantCustomerHealthService.customerHealthPage(tenantId, currentUserId, roleCode, filters, page, pageSize);
    }

    /**
     * 查询单客户健康详情，由服务层继续校验客户归属和负责人范围。
     */
    private Map<String, Object> customerHealthDetail(Long tenantId, Long currentUserId,
                                                     String roleCode, Long customerId) {
        return tenantCustomerHealthService.customerHealthDetail(tenantId, currentUserId, roleCode, customerId);
    }

    /**
     * 查询续约风险列表，第一版只返回站内可解释风险，不触发外部通知。
     */
    private List<Map<String, Object>> renewalRisks(Long tenantId, Long currentUserId,
                                                   String roleCode, Map<String, Object> filters) {
        return tenantCustomerHealthService.renewalRisks(tenantId, currentUserId, roleCode, filters);
    }

    /**
     * 标记续约风险处理状态，风险窗口和客户编号由服务端按当前租户写入处理记录。
     */
    private Map<String, Object> markRenewalRiskStatus(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Map<String, Object> input = body == null ? new LinkedHashMap<String, Object>() : body;
        return tenantRenewalRiskService.markRiskHandlingStatus(tenantId, actorUserId,
                toLong(input.get("customerId")), String.valueOf(input.get("riskWindowKey")),
                String.valueOf(input.get("status")), String.valueOf(input.getOrDefault("remark", "")));
    }

    /**
     * 查询对象布局配置，CRM 配置页按对象类型加载。
     */
    private List<Map<String, Object>> objectLayouts(Long tenantId, String objectType) {
        return tenantObjectLayoutService.layouts(tenantId, objectType);
    }

    /**
     * 保存对象布局配置，配置只影响站内 CRM 页面展示。
     */
    private Map<String, Object> saveObjectLayout(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantObjectLayoutService.saveLayout(tenantId, actorUserId, body);
    }

    /**
     * 查询字段规则配置，前端用来渲染必填和显隐状态。
     */
    private List<Map<String, Object>> fieldRules(Long tenantId, String objectType) {
        return tenantFieldRuleService.rules(tenantId, objectType);
    }

    /**
     * 保存字段规则配置，后端写入接口会执行必填规则。
     */
    private Map<String, Object> saveFieldRule(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantFieldRuleService.saveRule(tenantId, actorUserId, body);
    }

    /**
     * 查询预置行业模板，模板内容只用于站内 CRM 配置。
     */
    private List<Map<String, Object>> industryTemplates() {
        return tenantIndustryTemplateService.templates();
    }

    /**
     * 套用行业模板，服务层写入租户审计。
     */
    private Map<String, Object> applyIndustryTemplate(Long tenantId, Long actorUserId, Map<String, Object> body) {
        return tenantIndustryTemplateService.applyTemplate(tenantId, actorUserId, body);
    }

    /**
     * 查询即将到期合同，服务层按租户提醒窗口聚合。
     */
    private List<Map<String, Object>> expiringContracts(Long tenantId, Long currentUserId, String roleCode) {
        return tenantContractRenewalService.expiringContracts(tenantId, currentUserId, roleCode);
    }

    /**
     * 为即将到期合同生成续约提醒任务。
     */
    private Map<String, Object> createTenantContractRenewalTasks(Long tenantId, Long actorUserId) {
        return tenantContractRenewalService.createRenewalFollowTasks(tenantId, actorUserId);
    }

    /**
     * 从合同生成续约商机。
     */
    private Map<String, Object> createTenantRenewalOpportunity(Long tenantId, Long actorUserId, Long contractId) {
        return tenantContractRenewalService.createRenewalOpportunity(tenantId, actorUserId, contractId);
    }

    /**
     * 预览 CRM CSV 导入结果，预览不写入业务数据。
     */
    private Map<String, Object> previewTenantCrmImport(Long tenantId, String objectType, Map<String, Object> body) {
        return tenantCrmImportPreviewService.previewImport(tenantId, objectType, body);
    }

    /**
     * 查询导入中心受控字段模板，模板服务负责字段白名单和租户配置合并。
     */
    private List<Map<String, Object>> tenantImportTemplates(Long tenantId) {
        return tenantImportTemplateService.templates(tenantId);
    }

    /**
     * 执行新版 CSV 预检，预检服务负责解析、行级校验和错误脱敏。
     */
    private Map<String, Object> previewTenantImportCsv(Long tenantId, Long actorUserId, String roleCode,
                                                       Map<String, Object> body) {
        return requireTenantImportExecutionService().previewImportCsv(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 执行预检通过的导入任务，服务层负责状态前置条件和对象导入编排。
     */
    private Map<String, Object> executeTenantImportJob(Long tenantId, Long actorUserId, String roleCode,
                                                       Long jobId, Map<String, Object> body) {
        return requireTenantImportExecutionService().executeImport(tenantId, actorUserId, roleCode, jobId, body);
    }

    /**
     * 查询导入任务详情和影响范围，服务层负责解析批次摘要并脱敏。
     */
    private Map<String, Object> tenantImportJobDetail(Long tenantId, Long jobId) {
        return requireTenantImportJobDetailService().jobDetail(tenantId, jobId);
    }

    /**
     * 预览导入任务回滚影响，只返回可回滚数量和不可回滚原因，不执行删除。
     */
    private Map<String, Object> previewTenantImportRollback(Long tenantId, Long actorUserId, String roleCode,
                                                            Long jobId) {
        return requireTenantImportRollbackService().previewRollback(tenantId, actorUserId, roleCode, jobId);
    }

    /**
     * 执行导入任务受控回滚，确认体只作为后端预览签名校验材料，不参与删除对象选择。
     */
    private Map<String, Object> rollbackTenantImportJob(Long tenantId, Long actorUserId, String roleCode,
                                                        Long jobId, Map<String, Object> body) {
        return requireTenantImportRollbackService().rollbackJob(tenantId, actorUserId, roleCode, jobId, body);
    }

    /**
     * 导出导入预览错误行，便于运营修正原始文件。
     */
    private Map<String, Object> tenantImportErrorsCsv(Long tenantId, Map<String, Object> body) {
        return tenantCrmImportPreviewService.importErrorsCsv(tenantId, body);
    }

    /**
     * 下载指定导入任务的错误报告，报告由持久化预检/导入结果摘要生成。
     */
    private Map<String, Object> tenantImportErrorReport(Long tenantId, Long actorUserId, String roleCode, Long jobId) {
        return requireTenantImportErrorReportService().downloadErrorReport(tenantId, actorUserId, roleCode, jobId);
    }

    /**
     * 基于失败导入任务创建重试任务，保留源任务和新任务关联关系。
     */
    private Map<String, Object> retryTenantImportJob(Long tenantId, Long actorUserId, String roleCode,
                                                     Long jobId, Map<String, Object> body) {
        return requireTenantImportErrorReportService().createRetryJob(tenantId, actorUserId, roleCode, jobId, body);
    }

    /**
     * 查询导入字段映射模板。
     */
    private List<Map<String, Object>> tenantImportMappingTemplates(Long tenantId, String objectType) {
        return tenantImportMappingTemplateService.templates(tenantId, objectType);
    }

    /**
     * 保存导入字段映射模板。
     */
    private Map<String, Object> saveTenantImportMappingTemplate(Long tenantId, Long actorUserId,
                                                                Map<String, Object> body) {
        return tenantImportMappingTemplateService.saveTemplate(tenantId, actorUserId, body);
    }

    /**
     * 新增客户内部备注，生产路径走客户备注命令服务统一处理读取权限、写入和审计。
     */
    private Map<String, Object> createTenantCustomerNote(Long tenantId, Long actorUserId,
                                                         String roleCode, Long customerId,
                                                         Map<String, Object> body) {
        return tenantCustomerNoteCommandService.createTenantCustomerNote(tenantId, actorUserId,
                roleCode, customerId, body);
    }

    /**
     * 查询客户沟通记录，生产路径走沟通记录服务统一收敛租户、客户和角色读取范围。
     */
    private List<Map<String, Object>> tenantCustomerCommunications(Long tenantId, Long currentUserId,
                                                                   String roleCode, Long customerId) {
        return tenantCustomerCommunicationService.communications(tenantId, currentUserId, roleCode, customerId);
    }

    /**
     * 查询客户业务记录，生产路径走业务记录服务校验客户可见范围。
     */
    private List<Map<String, Object>> tenantCustomerBusinessRecords(Long tenantId, Long currentUserId,
                                                                    String roleCode, Long customerId) {
        return tenantCustomerBusinessRecordService.businessRecords(tenantId, currentUserId, roleCode, customerId);
    }

    /**
     * 新增客户沟通记录，生产路径走沟通记录服务校验客户归属、沟通类型和记录内容。
     */
    private Map<String, Object> createTenantCustomerCommunication(Long tenantId, Long actorUserId,
                                                                  String roleCode, Long customerId,
                                                                  Map<String, Object> body) {
        return tenantCustomerCommunicationService.createCommunication(tenantId, actorUserId, roleCode, customerId, body);
    }

    /**
     * 新增客户业务记录，生产路径走业务记录服务校验关联商机必须属于当前客户。
     */
    private Map<String, Object> createTenantCustomerBusinessRecord(Long tenantId, Long actorUserId,
                                                                   String roleCode, Long customerId,
                                                                   Map<String, Object> body) {
        return tenantCustomerBusinessRecordService.createBusinessRecord(tenantId, actorUserId, roleCode, customerId, body);
    }

    /**
     * 创建跟进任务，生产路径走跟进任务命令服务校验来源对象、负责人和租户边界。
     */
    private Map<String, Object> createTenantFollowTask(Long tenantId, Long actorUserId,
                                                       String roleCode, Map<String, Object> body) {
        return tenantFollowTaskCommandService.createTenantFollowTask(tenantId, actorUserId, roleCode, body);
    }

    /**
     * 完成跟进任务，生产路径走跟进任务命令服务保证普通成员只能操作本人任务。
     */
    private Map<String, Object> completeTenantFollowTask(Long tenantId, Long actorUserId,
                                                         String roleCode, Long taskId) {
        return tenantFollowTaskCommandService.completeTenantFollowTask(tenantId, actorUserId, roleCode, taskId);
    }

    /**
     * 延期跟进任务，生产路径走跟进任务命令服务统一解析和校验新的截止时间。
     */
    private Map<String, Object> postponeTenantFollowTask(Long tenantId, Long actorUserId,
                                                         String roleCode, Long taskId,
                                                         Map<String, Object> body) {
        return tenantFollowTaskCommandService.postponeTenantFollowTask(tenantId, actorUserId,
                roleCode, taskId, body);
    }

    /**
     * 关闭跟进任务，生产路径走跟进任务命令服务维护关闭状态和操作范围。
     */
    private Map<String, Object> closeTenantFollowTask(Long tenantId, Long actorUserId,
                                                      String roleCode, Long taskId) {
        return tenantFollowTaskCommandService.closeTenantFollowTask(tenantId, actorUserId, roleCode, taskId);
    }

    /**
     * 重开跟进任务，生产路径走跟进任务命令服务恢复待办状态并保持租户边界。
     */
    private Map<String, Object> reopenTenantFollowTask(Long tenantId, Long actorUserId,
                                                       String roleCode, Long taskId) {
        return tenantFollowTaskCommandService.reopenTenantFollowTask(tenantId, actorUserId, roleCode, taskId);
    }

    /**
     * 为重点客户生成跟进任务，生产路径走任务生成服务集中处理客户筛选和去重。
     */
    private Map<String, Object> createPriorityCustomerFollowTasks(Long tenantId, Long actorUserId,
                                                                  String roleCode) {
        return tenantFollowTaskGenerationService.createPriorityCustomerFollowTasks(tenantId, actorUserId, roleCode);
    }

    /**
     * 为长期未跟进客户生成任务，生产路径走任务生成服务按租户 CRM 设置执行规则。
     */
    private Map<String, Object> createStaleCustomerFollowTasks(Long tenantId, Long actorUserId,
                                                               String roleCode) {
        return tenantFollowTaskGenerationService.createStaleCustomerFollowTasks(tenantId, actorUserId, roleCode);
    }

    /**
     * 查询跟进任务列表，生产路径走跟进任务查询服务统一处理租户边界、负责人范围和优先级排序。
     */
    private List<Map<String, Object>> tenantFollowTasks(Long tenantId, Long currentUserId, String roleCode,
                                                        String scope, Long ownerUserId) {
        return tenantFollowTaskQueryService.tenantFollowTasks(tenantId, currentUserId, roleCode, scope, ownerUserId);
    }

    /**
     * 查询统一行动队列，生产路径复用活动服务按租户和负责人范围输出今日、逾期和未来活动。
     */
    private Map<String, Object> tenantActivityActionQueue(Long tenantId, Long currentUserId, String roleCode) {
        if (tenantActivityService == null) {
            throw new IllegalStateException("统一活动组件不可用");
        }
        return tenantActivityService.tenantActionQueue(tenantId, currentUserId, roleCode, LocalDateTime.now());
    }

    /**
     * 查询站内日历事件，日期和负责人仅作为筛选条件，实际可见范围由活动服务按登录态收敛。
     */
    private List<Map<String, Object>> tenantActivityCalendar(Long tenantId, Long currentUserId, String roleCode,
                                                             String startDate, String endDate, Long ownerUserId) {
        if (tenantActivityService == null) {
            throw new IllegalStateException("统一活动组件不可用");
        }
        return tenantActivityService.tenantActivityCalendar(tenantId, currentUserId, roleCode,
                mapOf("startDate", startDate, "endDate", endDate, "ownerUserId", ownerUserId));
    }

    /**
     * 查询站内活动模板，生产路径走模板服务返回受控白名单。
     */
    private List<Map<String, Object>> tenantActivityTemplates() {
        if (tenantActivityTemplateService == null) {
            throw new IllegalStateException("活动模板组件不可用");
        }
        return tenantActivityTemplateService.activityTemplates();
    }

    /**
     * 按模板创建站内活动，生产路径走模板服务校验对象和负责人范围。
     */
    private Map<String, Object> createTenantActivityFromTemplate(Long tenantId, Long actorUserId,
                                                                 String roleCode, String templateCode,
                                                                 Map<String, Object> body) {
        if (tenantActivityTemplateService == null) {
            throw new IllegalStateException("活动模板组件不可用");
        }
        return tenantActivityTemplateService.createActivityFromTemplate(tenantId, actorUserId,
                roleCode, templateCode, body);
    }

    /**
     * 预览模板重复任务，生产路径只读重复保护状态，不写入活动。
     */
    private Map<String, Object> previewTenantActivityTemplateRepeat(Long tenantId, Long actorUserId,
                                                                    String roleCode, String templateCode,
                                                                    Map<String, Object> body) {
        if (tenantActivityTemplateService == null) {
            throw new IllegalStateException("活动模板组件不可用");
        }
        return tenantActivityTemplateService.previewRecurringActivities(tenantId, actorUserId,
                roleCode, templateCode, body);
    }

    /**
     * 生成模板重复任务，生产路径使用活动来源幂等键防止同周期重复写入。
     */
    private Map<String, Object> generateTenantActivityTemplateRepeat(Long tenantId, Long actorUserId,
                                                                     String roleCode, String templateCode,
                                                                     Map<String, Object> body) {
        if (tenantActivityTemplateService == null) {
            throw new IllegalStateException("活动模板组件不可用");
        }
        return tenantActivityTemplateService.generateRecurringActivities(tenantId, actorUserId,
                roleCode, templateCode, body);
    }

    /**
     * 查询成员销售目标，生产路径走销售目标服务按角色收敛目标成员范围。
     */
    private List<Map<String, Object>> tenantMemberSalesTargets(Long tenantId, Long currentUserId,
                                                               String roleCode, String targetMonth) {
        return tenantMemberSalesTargetService.tenantMemberSalesTargets(tenantId, currentUserId, roleCode, targetMonth);
    }

    /**
     * 查询成员周期销售目标，生产路径走销售目标服务按角色收敛目标成员范围。
     */
    private List<Map<String, Object>> tenantMemberSalesTargets(Long tenantId, Long currentUserId,
                                                               String roleCode, String targetPeriodType,
                                                               String targetPeriodKey) {
        return tenantMemberSalesTargetService.tenantMemberSalesTargets(tenantId, currentUserId, roleCode,
                targetPeriodType, targetPeriodKey);
    }

    /**
     * 保存成员销售目标，生产路径走销售目标服务统一校验目标成员归属和可写范围。
     */
    private List<Map<String, Object>> saveTenantMemberSalesTargets(Long tenantId, Long actorUserId,
                                                                   String roleCode, String targetMonth,
                                                                   List<Map<String, Object>> targets) {
        return tenantMemberSalesTargetService.saveTenantMemberSalesTargets(tenantId, actorUserId,
                roleCode, targetMonth, targets);
    }

    /**
     * 保存成员周期销售目标，生产路径走销售目标服务统一校验目标成员归属和可写范围。
     */
    private List<Map<String, Object>> saveTenantMemberSalesTargets(Long tenantId, Long actorUserId,
                                                                   String roleCode, String targetPeriodType,
                                                                   String targetPeriodKey,
                                                                   List<Map<String, Object>> targets) {
        return tenantMemberSalesTargetService.saveTenantMemberSalesTargets(tenantId, actorUserId,
                roleCode, targetPeriodType, targetPeriodKey, targets);
    }

    /**
     * 查询自动化执行日志，生产路径走自动化服务按租户和规则编码限定日志范围。
     */
    private List<Map<String, Object>> tenantAutomationExecutionLogs(Long tenantId, String ruleCode) {
        return tenantAutomationService.tenantAutomationExecutionLogs(tenantId, ruleCode);
    }

    /**
     * 查询当前租户摘要，供工作台展示套餐和使用量。
     */
    @GetMapping("/current")
    public ApiResponse<Map<String, Object>> current(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(currentTenant(context.getTenantId()));
    }

    /**
     * 查询当前租户正式商用订阅摘要，只返回套餐、用量、权益和到期提醒等只读字段。
     */
    @GetMapping("/commercial-subscription/summary")
    public ApiResponse<Map<String, Object>> commercialSubscriptionSummary(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantProfileService.commercialSubscriptionSummary(context.getTenantId()));
    }

    /**
     * 查询当前租户用户权限摘要，权限来自服务端角色上下文和 RBAC 服务。
     */
    @GetMapping("/permissions/me")
    public ApiResponse<Map<String, Object>> currentPermissions(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        if (buttonPermissionService != null) {
            return ApiResponse.success(buttonPermissionService.currentTenantPermissions(context.getTenantId(),
                    context.getRoleCode()));
        }
        return ApiResponse.success(rbacPermissionService.currentPermissions("tenant", context.getRoleCode()));
    }

    /**
     * 租户管理员站内提交试点反馈，租户编号来自登录态，不读取请求体中的租户编号。
     */
    @PostMapping("/pilot-feedback")
    public ApiResponse<Map<String, Object>> submitTenantFeedback(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requirePilotFeedbackService().submitTenantFeedback(context.getUserId(),
                context.getTenantId(), context.getRoleCode(), body));
    }

    /**
     * 租户管理员查询本租户试点反馈列表，只返回当前租户反馈基础字段。
     */
    @GetMapping("/pilot-feedback")
    public ApiResponse<List<Map<String, Object>>> tenantFeedbackRows(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requirePilotFeedbackService().tenantFeedbackRows(context.getTenantId(),
                context.getRoleCode()));
    }

    /**
     * 租户登录用户自助修改密码，用户编号来自登录态，响应不返回密码、摘要或 Token。
     */
    @PatchMapping("/account/password")
    public ApiResponse<Map<String, Object>> changePassword(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        securityUsers.changeTenantPassword(context.getUserId(), body.get("oldPassword"), body.get("newPassword"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("changed", true);
        return ApiResponse.success(data);
    }

    /**
     * 查询租户经营看板摘要，入口会校验当前套餐是否开通数据看板。
     */
    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantDashboard(context.getTenantId()));
    }

    /**
     * 维护当前企业基础资料，租户编号来自登录态，前端传入的 tenantId 不参与更新范围判断。
     */
    @PatchMapping("/current")
    public ApiResponse<Map<String, Object>> updateCurrent(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.profile.manage");
        return ApiResponse.success(updateCurrentTenantProfile(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询租户成员列表。
     */
    @GetMapping("/members")
    public ApiResponse<List<Map<String, Object>>> members(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantMembers(context.getTenantId()));
    }

    /**
     * 查询当前租户可选成员，选择范围由服务端登录态和角色数据范围决定。
     */
    @GetMapping("/members/selectable")
    public ApiResponse<List<Map<String, Object>>> selectableMembers(Authentication authentication,
                                                                    @RequestParam(required = false) String scope,
                                                                    @RequestParam(required = false) Long departmentId,
                                                                    @RequestParam(required = false) String keyword,
                                                                    @RequestParam(required = false) Integer limit) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(selectableTenantMembers(context, row(
                "scope", scope,
                "departmentId", departmentId,
                "keyword", keyword,
                "limit", limit
        )));
    }

    /**
     * 查询当前租户可选 CRM 对象，选择范围由登录态租户、角色和数据范围共同决定。
     */
    @GetMapping("/crm/selectors/{objectType}")
    public ApiResponse<List<Map<String, Object>>> crmSelectorOptions(Authentication authentication,
                                                                     @PathVariable String objectType,
                                                                     @RequestParam(required = false) String keyword,
                                                                     @RequestParam(required = false) Long customerId,
                                                                     @RequestParam(required = false) Long ownerUserId,
                                                                     @RequestParam(required = false) String status,
                                                                     @RequestParam(required = false) Integer limit) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(selectableCrmOptions(context, objectType, row(
                "keyword", keyword,
                "customerId", customerId,
                "ownerUserId", ownerUserId,
                "status", status,
                "limit", limit
        )));
    }

    /**
     * 邀请租户成员，租户编号来自登录态，并由服务层完成容量校验和真实成员关系写入。
     */
    @PostMapping("/members")
    public ApiResponse<Map<String, Object>> inviteMember(Authentication authentication, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(inviteTenantMember(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 启用或停用成员，租户编号来自登录态，避免跨企业修改成员状态。
     */
    @PatchMapping("/members/{memberId}/status")
    public ApiResponse<Map<String, Object>> updateMemberStatus(Authentication authentication,
                                                               @PathVariable Long memberId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.status");
        return ApiResponse.success(updateTenantMemberStatus(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 预检成员停用前需要交接的 CRM 数据数量，不执行任何批量更新。
     */
    @GetMapping("/members/{memberId}/handover-preview")
    public ApiResponse<Map<String, Object>> previewMemberHandover(Authentication authentication,
                                                                 @PathVariable Long memberId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(tenantHandoverService.previewMemberHandover(context.getTenantId(), memberId));
    }

    /**
     * 预览客户交接清单，前端只传原负责人，服务端按当前租户统计其负责数据。
     */
    @GetMapping("/crm/customer-handoffs/preview")
    public ApiResponse<Map<String, Object>> previewCustomerHandoff(Authentication authentication,
                                                                   @RequestParam Long fromOwnerUserId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.previewMemberHandover(context.getTenantId(), fromOwnerUserId));
    }

    /**
     * 创建客户交接批次，线索、客户、开放商机和待办统一按服务端条件交接。
     */
    @PostMapping("/crm/customer-handoffs")
    public ApiResponse<Map<String, Object>> createCustomerHandoff(Authentication authentication,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.handoverMemberCrmData(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 确认客户交接批次，确认备注写入交接复核字段。
     */
    @PatchMapping("/crm/customer-handoffs/{handoffId}/confirm")
    public ApiResponse<Map<String, Object>> confirmCustomerHandoff(Authentication authentication,
                                                                   @PathVariable Long handoffId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.confirmHandover(context.getTenantId(),
                context.getUserId(), handoffId, body));
    }

    /**
     * 退回客户交接批次，退回备注用于重新发起交接前复核。
     */
    @PatchMapping("/crm/customer-handoffs/{handoffId}/reject")
    public ApiResponse<Map<String, Object>> rejectCustomerHandoff(Authentication authentication,
                                                                  @PathVariable Long handoffId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantHandoverService.rejectHandover(context.getTenantId(),
                context.getUserId(), handoffId, body));
    }

    /**
     * 调整成员角色，租户编号来自登录态，后续 RBAC 将基于角色编码计算权限。
     */
    @PatchMapping("/members/{memberId}/role")
    public ApiResponse<Map<String, Object>> updateMemberRole(Authentication authentication,
                                                             @PathVariable Long memberId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(updateTenantMemberRole(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 邀请新的 owner，接口独立于普通成员邀请且最终授权由服务层当前 owner 身份决定。
     */
    @PostMapping("/members/owners")
    public ApiResponse<Map<String, Object>> inviteOwner(Authentication authentication,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(inviteTenantOwner(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 启停 owner，普通成员状态接口禁止修改 owner。
     */
    @PatchMapping("/members/{memberId}/owner-status")
    public ApiResponse<Map<String, Object>> updateOwnerStatus(Authentication authentication,
                                                              @PathVariable Long memberId,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(updateTenantOwnerStatus(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 授予或降级 owner，服务层校验当前启用 owner 并保护最后一个 owner。
     */
    @PatchMapping("/members/{memberId}/owner-role")
    public ApiResponse<Map<String, Object>> updateOwnerRole(Authentication authentication,
                                                            @PathVariable Long memberId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(updateTenantOwnerRole(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 原子转移 owner，避免先降级后提升导致租户短暂无 owner。
     */
    @PostMapping("/members/{memberId}/owner-transfer")
    public ApiResponse<Map<String, Object>> transferOwner(Authentication authentication,
                                                          @PathVariable Long memberId,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(transferTenantOwner(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 查询当前租户部门列表，用于成员管理页展示组织结构。
     */
    @GetMapping("/departments")
    public ApiResponse<List<Map<String, Object>>> departments(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(tenantDepartments(context.getTenantId()));
    }

    /**
     * 查询当前租户可选部门，部门范围由服务端登录态和角色数据范围决定。
     */
    @GetMapping("/departments/selectable")
    public ApiResponse<List<Map<String, Object>>> selectableDepartments(Authentication authentication,
                                                                       @RequestParam(required = false) String keyword,
                                                                       @RequestParam(required = false) Integer limit) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(selectableTenantDepartments(context, row(
                "keyword", keyword,
                "limit", limit
        )));
    }

    /**
     * 新增当前租户部门，父部门归属由服务层校验。
     */
    @PostMapping("/departments")
    public ApiResponse<Map<String, Object>> createDepartment(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(createTenantDepartment(context.getTenantId(), body));
    }

    /**
     * 调整成员所属部门，成员和部门都以当前登录态租户为边界。
     */
    @PatchMapping("/members/{memberId}/department")
    public ApiResponse<Map<String, Object>> assignMemberDepartment(Authentication authentication,
                                                                   @PathVariable Long memberId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(assignTenantMemberDepartment(context.getTenantId(), memberId, body));
    }

    /**
     * 新增当前租户标签，标签名称唯一性由服务层按租户校验。
     */
    @PostMapping("/crm/tags")
    public ApiResponse<Map<String, Object>> createTag(Authentication authentication,
                                                      @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantTagService.createTag(context.getTenantId(), body));
    }

    /**
     * 为客户、线索或商机绑定标签，租户编号和操作者来自服务端登录态。
     */
    @PostMapping("/crm/tags/bind")
    public ApiResponse<Map<String, Object>> bindObjectTags(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> input = requiredBody(body);
        return ApiResponse.success(tenantTagService.bindObjectTags(context.getTenantId(), context.getUserId(),
                String.valueOf(input.get("objectType")), toLong(input.get("objectId")),
                requiredLongList(input.get("tagIds"), "标签编号必须是数组")));
    }

    /**
     * 按标签查询当前租户内指定对象类型的业务对象 ID。
     */
    @GetMapping("/crm/tags/{tagId}/objects")
    public ApiResponse<List<Long>> objectIdsByTag(Authentication authentication,
                                                  @PathVariable Long tagId,
                                                  @RequestParam String objectType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantTagService.objectIdsByTag(context.getTenantId(), objectType, tagId));
    }

    /**
     * 软删除当前租户标签，不删除客户、线索或商机业务对象。
     */
    @DeleteMapping("/crm/tags/{tagId}")
    public ApiResponse<Map<String, Object>> deleteTag(Authentication authentication,
                                                      @PathVariable Long tagId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantTagService.deleteTag(context.getTenantId(), tagId));
    }

    /**
     * 保存当前用户列表视图偏好，筛选条件和列配置只影响本人。
     */
    @PostMapping("/crm/view-preferences")
    public ApiResponse<Map<String, Object>> saveViewPreference(Authentication authentication,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantUserViewPreferenceService.savePreference(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询当前用户保存的视图偏好，不能读取同租户其他成员配置。
     */
    @GetMapping("/crm/view-preferences")
    public ApiResponse<List<Map<String, Object>>> viewPreferences(Authentication authentication,
                                                                  @RequestParam(required = false) String objectType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantUserViewPreferenceService.currentUserPreferences(context.getTenantId(),
                context.getUserId(), objectType));
    }

    /**
     * 批量更新客户负责人，逐条返回成功或失败原因。
     */
    @PostMapping("/crm/customers/batch-assign")
    public ApiResponse<Map<String, Object>> batchAssignCustomers(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        Map<String, Object> input = requiredBody(body);
        return ApiResponse.success(tenantBulkOperationService.batchAssignCustomers(context.getTenantId(),
                requiredLongList(input.get("customerIds"), "客户编号必须是数组"), toLong(input.get("ownerUserId"))));
    }

    /**
     * 批量更新线索状态，逐条校验当前租户归属。
     */
    @PostMapping("/crm/leads/batch-status")
    public ApiResponse<Map<String, Object>> batchUpdateLeadStatus(Authentication authentication,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        Map<String, Object> input = requiredBody(body);
        return ApiResponse.success(tenantBulkOperationService.batchUpdateLeadStatus(context.getTenantId(),
                requiredLongList(input.get("leadIds"), "线索编号必须是数组"), String.valueOf(input.get("status"))));
    }

    /**
     * 批量清洗客户基础字段，按当前租户逐条处理并返回结果。
     */
    @PostMapping("/crm/customers/batch-clean")
    public ApiResponse<Map<String, Object>> batchCleanCustomers(Authentication authentication,
                                                                @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        Map<String, Object> input = requiredBody(body);
        return ApiResponse.success(tenantBulkOperationService.batchCleanCustomers(context.getTenantId(),
                requiredLongList(input.get("customerIds"), "客户编号必须是数组")));
    }

    /**
     * 预览客户、联系人或商机导入结果，预览不落库。
     */
    @PostMapping("/crm/import/preview")
    public ApiResponse<Map<String, Object>> previewCrmImport(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(previewTenantCrmImport(context.getTenantId(),
                String.valueOf(body.get("objectType")), body));
    }

    /**
     * 查询导入中心受控模板，字段白名单和租户字典阶段配置均由后端输出。
     */
    @GetMapping("/crm/import/templates")
    public ApiResponse<List<Map<String, Object>>> importTemplates(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantImportTemplates(context.getTenantId()));
    }

    /**
     * 执行导入中心 CSV 预检，只返回表头、行级错误和统计摘要，不写业务数据。
     */
    @PostMapping("/crm/import/preview-csv")
    public ApiResponse<Map<String, Object>> previewImportCsv(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        Map<String, Object> input = requiredBody(body);
        String objectType = optionalString(input.get("objectType"));
        if (objectType == null) {
            throw new IllegalArgumentException("导入对象类型不能为空");
        }
        return ApiResponse.success(previewTenantImportCsv(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), input));
    }

    /**
     * 下载导入预览错误行 CSV，便于修正源文件。
     */
    @PostMapping("/crm/import/errors/download")
    public ApiResponse<Map<String, Object>> downloadImportErrors(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantImportErrorsCsv(context.getTenantId(), body));
    }

    /**
     * 下载指定导入任务的脱敏错误报告，任务编号必须属于当前登录租户。
     */
    @GetMapping("/crm/import/jobs/{jobId}/error-report")
    public ApiResponse<Map<String, Object>> downloadImportErrorReport(Authentication authentication,
                                                                      @PathVariable Long jobId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(tenantImportErrorReport(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), jobId));
    }

    /**
     * 为失败导入任务创建重试任务，修正文件仍需重新走预检流程。
     */
    @PostMapping("/crm/import/jobs/{jobId}/retry")
    public ApiResponse<Map<String, Object>> retryImportJob(Authentication authentication,
                                                          @PathVariable Long jobId,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(retryTenantImportJob(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), jobId, requiredBody(body)));
    }

    /**
     * 执行预检通过的导入任务，正式写业务表前服务层会再次校验预检状态和字段白名单。
     */
    @PostMapping("/crm/import/jobs/{jobId}/execute")
    public ApiResponse<Map<String, Object>> executeImportJob(Authentication authentication,
                                                            @PathVariable Long jobId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(executeTenantImportJob(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), jobId, requiredBody(body)));
    }

    /**
     * 查询指定导入任务的批次详情和影响范围，任务编号必须属于当前登录租户。
     */
    @GetMapping("/crm/import/jobs/{jobId}")
    public ApiResponse<Map<String, Object>> importJobDetail(Authentication authentication,
                                                            @PathVariable Long jobId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(tenantImportJobDetail(context.getTenantId(), jobId));
    }

    /**
     * 从已持久化导入结果补生成质量任务，重复调用由服务层幂等保护。
     */
    @PostMapping("/crm/import/jobs/{jobId}/quality-tasks/generate")
    public ApiResponse<Map<String, Object>> generateImportQualityTasks(Authentication authentication,
                                                                       @PathVariable Long jobId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(requireTenantImportQualityTaskService().generateTasks(
                context.getTenantId(), context.getUserId(), jobId));
    }

    /**
     * 查询指定导入任务的数据质量任务，筛选条件不能扩大当前租户范围。
     */
    @GetMapping("/crm/import/jobs/{jobId}/quality-tasks")
    public ApiResponse<List<Map<String, Object>>> importQualityTasks(
            Authentication authentication,
            @PathVariable Long jobId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String issueType) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(requireTenantImportQualityTaskService().listTasks(
                context.getTenantId(), jobId, status, issueType));
    }

    /**
     * 更新导入质量任务处理状态，任务和操作者均从登录态租户边界校验。
     */
    @PatchMapping("/crm/import/quality-tasks/{taskId}/status")
    public ApiResponse<Map<String, Object>> updateImportQualityTaskStatus(
            Authentication authentication,
            @PathVariable Long taskId,
            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(requireTenantImportQualityTaskService().updateStatus(
                context.getTenantId(), context.getUserId(), taskId,
                optionalString(requiredBody(body).get("status"))));
    }

    /**
     * 预览导入任务回滚影响，本入口只生成确认签名，不执行删除。
     */
    @PostMapping("/crm/import/jobs/{jobId}/rollback-preview")
    public ApiResponse<Map<String, Object>> previewImportRollback(Authentication authentication,
                                                                  @PathVariable Long jobId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(previewTenantImportRollback(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), jobId));
    }

    /**
     * 执行导入任务受控回滚，服务层会重新计算影响范围并校验确认签名后才删除本批记录。
     */
    @PostMapping("/crm/import/jobs/{jobId}/rollback")
    public ApiResponse<Map<String, Object>> rollbackImportJob(Authentication authentication,
                                                              @PathVariable Long jobId,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(rollbackTenantImportJob(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), jobId, requiredBody(body)));
    }

    /**
     * 查询导入字段映射模板，模板只在当前租户内可见。
     */
    @GetMapping("/crm/import-mapping-templates")
    public ApiResponse<List<Map<String, Object>>> importMappingTemplates(Authentication authentication,
                                                                         @RequestParam String objectType) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(tenantImportMappingTemplates(context.getTenantId(), objectType));
    }

    /**
     * 保存导入字段映射模板，租户和创建人来自登录态。
     */
    @PostMapping("/crm/import-mapping-templates")
    public ApiResponse<Map<String, Object>> saveImportMappingTemplate(Authentication authentication,
                                                                      @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.import.manage");
        return ApiResponse.success(saveTenantImportMappingTemplate(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 将对象放入当前租户回收站，业务对象本身不做物理删除。
     */
    @PostMapping("/crm/recycle-bin")
    public ApiResponse<Map<String, Object>> moveToRecycleBin(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantRecycleBinService.moveToRecycleBin(context.getTenantId(),
                context.getUserId(), String.valueOf(body.get("objectType")), toLong(body.get("objectId")),
                body.get("snapshotJson") == null ? null : String.valueOf(body.get("snapshotJson"))));
    }

    /**
     * 查询当前租户回收站记录，返回安全摘要、影响范围和可恢复状态。
     */
    @GetMapping("/crm/recycle-bin")
    public ApiResponse<List<Map<String, Object>>> recycleBinRecords(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.restore");
        return ApiResponse.success(tenantRecycleBinService.records(context.getTenantId()));
    }

    /**
     * 恢复当前租户回收站记录，后端会重建真实业务对象并记录高风险审计。
     */
    @PatchMapping("/crm/recycle-bin/{recordId}/restore")
    public ApiResponse<Map<String, Object>> restoreRecycleBin(Authentication authentication,
                                                              @PathVariable Long recordId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.config.restore");
        return ApiResponse.success(tenantRecycleBinService.restore(context.getTenantId(), context.getUserId(),
                recordId));
    }

    /**
     * 查询租户线索列表，可按线索名称或来源搜索，租户范围始终来自登录态。
     */
    @GetMapping("/crm/leads")
    public ApiResponse<List<Map<String, Object>>> leads(Authentication authentication,
                                                        @RequestParam(required = false) String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantLeads(context.getTenantId(), keyword,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 分页查询线索列表，租户范围始终来自登录态，状态、来源和负责人筛选只在当前租户边界内生效。
     */
    @GetMapping("/crm/leads/page")
    public ApiResponse<Map<String, Object>> leadsPage(Authentication authentication,
                                                      @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String source,
                                                       @RequestParam(required = false) Long ownerUserId,
                                                       @RequestParam(required = false) String viewScope,
                                                       @RequestParam(required = false) String followScope,
                                                       @RequestParam(required = false) String createdStart,
                                                       @RequestParam(required = false) String createdEnd,
                                                      @RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "10") long pageSize) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantLeadsPage(context.getTenantId(),
                keyword, status, source, ownerUserId, viewScope, followScope, createdStart, createdEnd, page, pageSize,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前租户线索质量摘要，来源聚合和重复线索提示都只基于登录态租户与角色可见范围。
     */
    @GetMapping("/crm/leads/quality-summary")
    public ApiResponse<Map<String, Object>> leadQualitySummary(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantLeadQualitySummary(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 检测当前租户可见范围内的重复线索，租户和负责人范围只来自登录态，不能由前端参数扩大。
     */
    public ApiResponse<Map<String, Object>> leadDuplicates(Authentication authentication) {
        return leadDuplicates(authentication, null);
    }

    /**
     * 检测当前租户可见范围内的重复线索，可按前端选择的重复识别规则过滤结果。
     */
    @GetMapping("/crm/leads/duplicates")
    public ApiResponse<Map<String, Object>> leadDuplicates(Authentication authentication,
                                                           @RequestParam(required = false) String duplicateRule) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantLeadDuplicates(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), duplicateRule));
    }

    /**
     * 合并当前租户可见范围内的重复线索，租户和负责人范围均由登录态控制。
     */
    @PostMapping("/crm/leads/merge")
    public ApiResponse<Map<String, Object>> mergeLeads(Authentication authentication,
                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(mergeTenantLeads(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 查询当前租户线索成员负载，供主管分配线索前判断团队承接情况。
     */
    @GetMapping("/crm/leads/owner-loads")
    public ApiResponse<Map<String, Object>> leadOwnerLoads(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(tenantLeadOwnerLoads(context.getTenantId()));
    }

    /**
     * 导出当前租户线索列表，复用导出权限和套餐导出权益，不接收前端 tenantId。
     */
    @GetMapping("/crm/leads/export")
    public ApiResponse<Map<String, Object>> exportLeads(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.export");
        return ApiResponse.success(exportTenantLeads(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导入当前租户线索 CSV，租户编号和负责人来自登录态，前端传入的 tenantId 会被忽略。
     */
    @PostMapping("/crm/leads/import/preview")
    public ApiResponse<Map<String, Object>> previewLeadImport(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(previewTenantLeadImport(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 确认导入当前租户线索 CSV，租户编号和负责人来自登录态，预览接口不产生任何落库副作用。
     */
    @PostMapping("/crm/leads/import")
    public ApiResponse<Map<String, Object>> importLeads(Authentication authentication,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(importTenantLeads(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询当前租户 Campaign 列表，租户、角色和负责人范围均来自服务端登录态。
     */
    @GetMapping("/crm/campaigns")
    public ApiResponse<List<Map<String, Object>>> campaigns(Authentication authentication,
                                                            @RequestParam(required = false) String keyword,
                                                            @RequestParam(required = false) String status,
                                                            @RequestParam(required = false) Long ownerUserId,
                                                            @RequestParam(required = false) String source,
                                                            @RequestParam(required = false) String channel,
                                                            @RequestParam(required = false) String startAt,
                                                            @RequestParam(required = false) String endAt) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantCampaignService().campaigns(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), keyword, status, ownerUserId, source, channel,
                startAt, endAt));
    }

    /**
     * 查询当前租户可选 Campaign，下拉数据仍由服务端按登录态租户和负责人范围过滤。
     */
    @GetMapping("/crm/campaigns/options")
    public ApiResponse<List<Map<String, Object>>> campaignOptions(Authentication authentication,
                                                                  @RequestParam(required = false) String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantCampaignService().campaignOptions(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), keyword));
    }

    /**
     * 查询当前租户 Campaign 详情，服务层会对负责人范围做二次防御。
     */
    @GetMapping("/crm/campaigns/{campaignId}")
    public ApiResponse<Map<String, Object>> campaignDetail(Authentication authentication,
                                                          @PathVariable Long campaignId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantCampaignService().campaignDetail(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), campaignId));
    }

    /**
     * 创建当前租户 Campaign，租户编号和创建人均来自登录态，前端提交的 tenantId 会被忽略。
     */
    @PostMapping("/crm/campaigns")
    public ApiResponse<Map<String, Object>> createCampaign(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(requireTenantCampaignService().createCampaign(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 编辑当前租户 Campaign，服务端按租户和活动编号联合定位，避免跨租户修改。
     */
    @PutMapping("/crm/campaigns/{campaignId}")
    public ApiResponse<Map<String, Object>> updateCampaign(Authentication authentication,
                                                          @PathVariable Long campaignId,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(requireTenantCampaignService().updateCampaign(context.getTenantId(),
                context.getUserId(), campaignId, body));
    }

    /**
     * 启用或停用当前租户 Campaign，状态变更由服务端白名单校验并写入审计。
     */
    @PatchMapping("/crm/campaigns/{campaignId}/status")
    public ApiResponse<Map<String, Object>> changeCampaignStatus(Authentication authentication,
                                                                @PathVariable Long campaignId,
                                                                @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(requireTenantCampaignService().changeCampaignStatus(context.getTenantId(),
                context.getUserId(), campaignId, optionalString(requiredBody(body).get("status"))));
    }

    /**
     * 查询当前租户公开线索表单，表单 key 只按登录态租户范围返回。
     */
    @GetMapping("/crm/lead-forms")
    public ApiResponse<List<Map<String, Object>>> leadForms(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(requireTenantLeadFormService().tenantLeadForms(context.getTenantId()));
    }

    /**
     * 创建当前租户公开线索表单，form key 由服务端生成，避免前端伪造租户归属。
     */
    @PostMapping("/crm/lead-forms")
    public ApiResponse<Map<String, Object>> createLeadForm(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(requireTenantLeadFormService().createTenantLeadForm(context.getTenantId(), body));
    }

    /**
     * 启用或停用当前租户公开线索表单，状态变更范围由登录态租户限定。
     */
    @PatchMapping("/crm/lead-forms/{formId}/status")
    public ApiResponse<Map<String, Object>> updateLeadFormStatus(Authentication authentication,
                                                                 @PathVariable Long formId,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(requireTenantLeadFormService().updateTenantLeadFormStatus(
                context.getTenantId(), formId, body));
    }

    /**
     * 新增线索，租户和负责人都来自当前登录态，防止前端伪造业务归属。
     */
    @PostMapping("/crm/leads")
    public ApiResponse<Map<String, Object>> createLead(Authentication authentication, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(createTenantLead(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 编辑线索基础信息，租户编号与操作者都来自登录态，避免跨企业修改。
     */
    @PatchMapping("/crm/leads/{leadId}")
    public ApiResponse<Map<String, Object>> updateLead(Authentication authentication,
                                                       @PathVariable Long leadId,
                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(updateTenantLead(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 删除未转化线索，租户编号来自登录态，避免误删其他企业销售数据。
     */
    @DeleteMapping("/crm/leads/{leadId}")
    public ApiResponse<Map<String, Object>> deleteLead(Authentication authentication, @PathVariable Long leadId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(deleteTenantLead(context.getTenantId(),
                context.getUserId(), leadId));
    }

    /**
     * 查询当前租户线索跟进记录，线索归属先由服务端租户边界校验。
     */
    @GetMapping("/crm/leads/{leadId}/follow-records")
    public ApiResponse<List<Map<String, Object>>> leadFollowRecords(Authentication authentication,
                                                                    @PathVariable Long leadId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantLeadFollowRecords(context.getTenantId(), leadId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 新增当前租户线索跟进记录，租户、线索和操作者都来自服务端可信上下文。
     */
    @PostMapping("/crm/leads/{leadId}/follow-records")
    public ApiResponse<Map<String, Object>> createLeadFollowRecord(Authentication authentication,
                                                                   @PathVariable Long leadId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createTenantLeadFollowRecord(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 分配线索负责人，后续落库时需要校验负责人必须属于当前租户。
     */
    @PostMapping("/crm/leads/{leadId}/assign")
    public ApiResponse<Map<String, Object>> assignLead(Authentication authentication, @PathVariable Long leadId, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(assignTenantLead(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 批量分配线索负责人，线索范围和负责人归属都由服务端按当前租户校验。
     */
    @PostMapping("/crm/leads/batch-assign")
    public ApiResponse<Map<String, Object>> batchAssignLeads(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(batchAssignTenantLeads(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 自动分配线索负责人，按当前租户成员线索负载尽量均衡地分配选中线索。
     */
    @PostMapping("/crm/leads/auto-assign")
    public ApiResponse<Map<String, Object>> autoAssignLeads(Authentication authentication,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(autoAssignTenantLeads(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询线索负责人变更历史，普通成员只能查看本人可读线索的分配轨迹。
     */
    @GetMapping("/crm/leads/{leadId}/assignment-history")
    public ApiResponse<List<Map<String, Object>>> leadAssignmentHistory(Authentication authentication,
                                                                        @PathVariable Long leadId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(tenantLeadAssignmentHistory(context.getTenantId(), leadId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 线索转客户接口，在当前租户边界内写客户表并更新原线索状态。
     */
    @PostMapping("/crm/leads/{leadId}/convert")
    public ApiResponse<Map<String, Object>> convertLead(Authentication authentication, @PathVariable Long leadId, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(convertTenantLead(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 查询客户列表，可按客户名称或联系人搜索，租户范围始终来自登录态。
     */
    public ApiResponse<List<Map<String, Object>>> customers(Authentication authentication,
                                                            @RequestParam(required = false) String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomers(context.getTenantId(), keyword,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 分页查询客户列表，租户范围始终来自登录态，避免前端伪造 tenantId 切换数据范围。
     */
    public ApiResponse<Map<String, Object>> customersPage(Authentication authentication,
                                                           @RequestParam(required = false) String keyword,
                                                           @RequestParam(required = false) String priority,
                                                           @RequestParam(defaultValue = "1") long page,
                                                           @RequestParam(defaultValue = "10") long pageSize) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomersPage(context.getTenantId(),
                keyword, priority, page, pageSize, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导出当前租户客户列表，导出前由服务层校验当前套餐功能开关。
     */
    @GetMapping("/crm/customers/export")
    public ApiResponse<Map<String, Object>> exportCustomers(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.export");
        return ApiResponse.success(exportTenantCustomers(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导入当前租户客户 CSV，租户编号和负责人来自登录态，前端传入的 tenantId 或 ownerUserId 会被忽略。
     */
    @PostMapping("/crm/customers/import")
    public ApiResponse<Map<String, Object>> importCustomers(Authentication authentication,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(importTenantCustomers(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 检测当前租户内的疑似重复客户，重复规则由服务端白名单校验。
     */
    @GetMapping("/crm/customers/duplicates")
    public ApiResponse<Map<String, Object>> customerDuplicates(Authentication authentication,
                                                               @RequestParam(required = false) String duplicateRule) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerDuplicates(context.getTenantId(), duplicateRule));
    }

    /**
     * 合并当前租户内的重复客户，合并权限和租户边界均由后端登录态控制。
     */
    @PostMapping("/crm/customers/merge")
    public ApiResponse<Map<String, Object>> mergeCustomers(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(mergeTenantCustomers(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 查询客户详情，租户编号来自登录态，避免前端通过参数读取其他企业客户。
     */
    public ApiResponse<Map<String, Object>> customerDetail(Authentication authentication, @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerDetail(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户时间线，聚合当前租户客户创建、来源线索、联系人和商机事件。
     */
    public ApiResponse<List<Map<String, Object>>> customerTimeline(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerTimeline(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 新增客户内部备注，服务层按当前租户、角色和客户负责人范围校验写入权限。
     */
    public ApiResponse<Map<String, Object>> createCustomerNote(Authentication authentication,
                                                               @PathVariable Long customerId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(createTenantCustomerNote(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 查询客户沟通记录，租户编号来自登录态，客户可见范围由服务层按角色收敛。
     */
    @GetMapping("/crm/customers/{customerId}/communications")
    public ApiResponse<List<Map<String, Object>>> customerCommunications(Authentication authentication,
                                                                         @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerCommunications(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId));
    }

    /**
     * 新增客户沟通记录，服务层按当前租户、角色和客户负责人范围校验写入权限。
     */
    @PostMapping("/crm/customers/{customerId}/communications")
    public ApiResponse<Map<String, Object>> createCustomerCommunication(Authentication authentication,
                                                                        @PathVariable Long customerId,
                                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(createTenantCustomerCommunication(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 查询客户业务记录，租户编号来自登录态，客户可见范围由服务层按角色收敛。
     */
    @GetMapping("/crm/customers/{customerId}/business-records")
    public ApiResponse<List<Map<String, Object>>> customerBusinessRecords(Authentication authentication,
                                                                          @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerBusinessRecords(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId));
    }

    /**
     * 新增客户业务记录，服务层校验关联商机属于当前租户当前客户。
     */
    @PostMapping("/crm/customers/{customerId}/business-records")
    public ApiResponse<Map<String, Object>> createCustomerBusinessRecord(Authentication authentication,
                                                                         @PathVariable Long customerId,
                                                                         @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(createTenantCustomerBusinessRecord(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 查询当前租户商机看板，阶段卡片由后端按登录态数据范围聚合。
     */
    @GetMapping("/crm/opportunities/kanban")
    public ApiResponse<Map<String, Object>> opportunityKanban(Authentication authentication,
                                                              @RequestParam(required = false) String pipelineCode,
                                                              @RequestParam(required = false) String stage,
                                                              @RequestParam(required = false) String status,
                                                              @RequestParam(required = false) Long ownerUserId,
                                                              @RequestParam(required = false) Integer minAmountCent,
                                                              @RequestParam(required = false) Integer maxAmountCent,
                                                              @RequestParam(required = false) String expectedCloseStart,
                                                              @RequestParam(required = false) String expectedCloseEnd) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantOpportunityKanban(context.getTenantId(), pipelineCode, stage, status,
                ownerUserId, minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前租户销售商机列表，商机属于付费 CRM 能力，读取范围仍按当前角色的数据权限控制。
     */
    @GetMapping("/crm/opportunities")
    public ApiResponse<List<Map<String, Object>>> opportunities(Authentication authentication,
                                                                @RequestParam(required = false) String pipelineCode,
                                                                @RequestParam(required = false) String stage,
                                                                @RequestParam(required = false) String status,
                                                                @RequestParam(required = false) Long ownerUserId,
                                                                @RequestParam(required = false) Integer minAmountCent,
                                                                @RequestParam(required = false) Integer maxAmountCent,
                                                                @RequestParam(required = false) String expectedCloseStart,
                                                                @RequestParam(required = false) String expectedCloseEnd) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantOpportunities(context.getTenantId(), pipelineCode, stage, status,
                ownerUserId, minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 保留旧单元测试和旧调用入口，未传管道时查询当前租户全部管道商机。
     */
    public ApiResponse<List<Map<String, Object>>> opportunities(Authentication authentication,
                                                                String stage,
                                                                String status,
                                                                Long ownerUserId,
                                                                Integer minAmountCent,
                                                                Integer maxAmountCent,
                                                                String expectedCloseStart,
                                                                String expectedCloseEnd) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantOpportunityQueryService.tenantOpportunities(context.getTenantId(), stage, status,
                ownerUserId, minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 批量分配当前租户商机负责人，服务层逐条校验租户和数据范围。
     */
    @PatchMapping("/crm/opportunities/bulk/assign")
    public ApiResponse<Map<String, Object>> bulkAssignOpportunities(Authentication authentication,
                                                                    @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantOpportunityBulkOperationService.bulkAssign(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), longList(body.get("opportunityIds")),
                longValue(body.get("ownerUserId"), "目标负责人不能为空")));
    }

    /**
     * 批量更新当前租户商机阶段，成功项写入阶段历史和审计。
     */
    @PatchMapping("/crm/opportunities/bulk/stage")
    public ApiResponse<Map<String, Object>> bulkChangeOpportunityStage(Authentication authentication,
                                                                      @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantOpportunityBulkOperationService.bulkChangeStage(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), longList(body.get("opportunityIds")), body));
    }

    /**
     * 批量关闭无效商机，当前以输单状态承接关闭结果。
     */
    @PatchMapping("/crm/opportunities/bulk/invalid")
    public ApiResponse<Map<String, Object>> bulkCloseInvalidOpportunities(Authentication authentication,
                                                                         @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantOpportunityBulkOperationService.bulkCloseInvalid(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), longList(body.get("opportunityIds")), body));
    }

    /**
     * 创建当前租户销售商机，客户、负责人和租户边界都由服务端校验。
     */
    @PostMapping("/crm/opportunities")
    public ApiResponse<Map<String, Object>> createOpportunity(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(createTenantOpportunity(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 推进当前租户商机阶段，用于销售漏斗、赢单和输单闭环。
     */
    @PatchMapping("/crm/opportunities/{opportunityId}/stage")
    public ApiResponse<Map<String, Object>> updateOpportunityStage(Authentication authentication,
                                                                   @PathVariable Long opportunityId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(updateTenantOpportunityStage(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), opportunityId, body));
    }

    /**
     * 编辑当前租户商机基础信息，租户、客户和负责人归属不接受前端覆盖。
     */
    @PatchMapping("/crm/opportunities/{opportunityId}")
    public ApiResponse<Map<String, Object>> updateOpportunity(Authentication authentication,
                                                              @PathVariable Long opportunityId,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(updateTenantOpportunity(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), opportunityId, body));
    }

    /**
     * 查询当前租户产品目录，产品状态筛选只作为租户内白名单条件。
     */
    @GetMapping("/crm/products")
    public ApiResponse<List<Map<String, Object>>> products(Authentication authentication,
                                                           @RequestParam(required = false) String status) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantProducts(context.getTenantId(), status));
    }

    /**
     * 新增当前租户产品，租户编号和操作者来自登录态。
     */
    @PostMapping("/crm/products")
    public ApiResponse<Map<String, Object>> createProduct(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(createTenantProduct(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 启用或停用当前租户产品，历史商机、报价和合同继续保留快照。
     */
    @PatchMapping("/crm/products/{productId}/status")
    public ApiResponse<Map<String, Object>> updateProductStatus(Authentication authentication,
                                                                @PathVariable Long productId,
                                                                @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(updateTenantProductStatus(context.getTenantId(),
                context.getUserId(), productId, body));
    }

    /**
     * 查询商机产品明细，普通成员的数据范围由服务层按商机归属兜底。
     */
    @GetMapping("/crm/opportunities/{opportunityId}/line-items")
    public ApiResponse<List<Map<String, Object>>> opportunityLineItems(Authentication authentication,
                                                                       @PathVariable Long opportunityId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(opportunityLineItems(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), opportunityId));
    }

    /**
     * 保存商机产品明细，前端只提交明细数组，金额汇总由服务层计算。
     */
    @PostMapping("/crm/opportunities/{opportunityId}/line-items")
    public ApiResponse<Map<String, Object>> saveOpportunityLineItems(Authentication authentication,
                                                                     @PathVariable Long opportunityId,
                                                                     @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        List<Map<String, Object>> items = optionalMapList(body == null ? null : body.get("items"), "产品明细必须是数组");
        return ApiResponse.success(saveOpportunityLineItems(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), opportunityId, items));
    }

    /**
     * 查询商机报价单，报价归属由当前租户和商机编号共同限定。
     */
    @GetMapping("/crm/opportunities/{opportunityId}/quotes")
    public ApiResponse<List<Map<String, Object>>> opportunityQuotes(Authentication authentication,
                                                                    @PathVariable Long opportunityId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantQuotes(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), opportunityId));
    }

    /**
     * 从当前租户商机生成报价草稿，报价明细由服务端复制产品明细快照。
     */
    @PostMapping("/crm/opportunities/{opportunityId}/quotes")
    public ApiResponse<Map<String, Object>> createQuoteFromOpportunity(Authentication authentication,
                                                                       @PathVariable Long opportunityId,
                                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(createTenantQuoteFromOpportunity(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), opportunityId, body));
    }

    /**
     * 更新报价状态，状态流转只记录内部经营闭环，不接真实支付。
     */
    @PatchMapping("/crm/quotes/{quoteId}/status")
    public ApiResponse<Map<String, Object>> updateQuoteStatus(Authentication authentication,
                                                              @PathVariable Long quoteId,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(updateTenantQuoteStatus(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), quoteId, body));
    }

    /**
     * 复制修订报价，修订版本保留来源报价明细快照。
     */
    @PostMapping("/crm/quotes/{quoteId}/revisions")
    public ApiResponse<Map<String, Object>> reviseQuote(Authentication authentication,
                                                        @PathVariable Long quoteId,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(reviseTenantQuote(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), quoteId, body));
    }

    /**
     * 查询客户合同记录，合同会反向进入客户 360 经营视图。
     */
    @GetMapping("/crm/customers/{customerId}/contracts")
    public ApiResponse<List<Map<String, Object>>> customerContracts(Authentication authentication,
                                                                    @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerContracts(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), customerId));
    }

    /**
     * 从赢单商机生成合同记录，合同仅用于 CRM 经营留痕。
     */
    @PostMapping("/crm/opportunities/{opportunityId}/contracts")
    public ApiResponse<Map<String, Object>> createContractFromOpportunity(Authentication authentication,
                                                                          @PathVariable Long opportunityId,
                                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(createTenantContractFromOpportunity(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), opportunityId, body));
    }

    /**
     * 更新合同状态，作废和终止等动作只影响内部合同记录。
     */
    @PatchMapping("/crm/contracts/{contractId}/status")
    public ApiResponse<Map<String, Object>> updateContractStatus(Authentication authentication,
                                                                 @PathVariable Long contractId,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(updateTenantContractStatus(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), contractId, body));
    }

    /**
     * 创建合同变更或续签版本，版本记录仅进入站内 CRM 合同链路。
     */
    @PostMapping("/crm/contracts/{contractId}/versions")
    public ApiResponse<Map<String, Object>> createContractVersion(Authentication authentication,
                                                                  @PathVariable Long contractId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(createTenantContractVersion(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), contractId, body));
    }

    /**
     * 查询即将到期合同，供销售工作台展示续约风险。
     */
    @GetMapping("/crm/contracts/expiring")
    public ApiResponse<List<Map<String, Object>>> expiringContracts(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(expiringContracts(context.getTenantId(), context.getUserId(),
                context.getRoleCode()));
    }

    /**
     * 为即将到期合同批量创建续约提醒任务。
     */
    @PostMapping("/crm/contracts/renewal-tasks")
    public ApiResponse<Map<String, Object>> createContractRenewalTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createTenantContractRenewalTasks(context.getTenantId(), context.getUserId()));
    }

    /**
     * 从合同生成续约商机，续约商机继续走当前租户商机闭环。
     */
    @PostMapping("/crm/contracts/{contractId}/renewal-opportunity")
    public ApiResponse<Map<String, Object>> createRenewalOpportunity(Authentication authentication,
                                                                     @PathVariable Long contractId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(createTenantRenewalOpportunity(context.getTenantId(),
                context.getUserId(), contractId));
    }

    /**
     * 查询租户审批中心，普通成员范围由服务端收敛。
     */
    public ApiResponse<List<Map<String, Object>>> approvals(Authentication authentication,
                                                            @RequestParam(required = false) String scope) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantApprovalCenterRows(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), scope));
    }

    /**
     * 审批通过当前租户审批实例。
     */
    public ApiResponse<Map<String, Object>> approveApproval(Authentication authentication,
                                                            @PathVariable Long approvalId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(approveTenantApproval(context.getTenantId(), context.getUserId(), approvalId, body));
    }

    /**
     * 审批拒绝当前租户审批实例。
     */
    public ApiResponse<Map<String, Object>> rejectApproval(Authentication authentication,
                                                           @PathVariable Long approvalId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(rejectTenantApproval(context.getTenantId(), context.getUserId(), approvalId, body));
    }

    /**
     * 撤回当前用户发起且仍待处理的审批实例。
     */
    public ApiResponse<Map<String, Object>> withdrawApproval(Authentication authentication,
                                                            @PathVariable Long approvalId,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(withdrawTenantApproval(context.getTenantId(), context.getUserId(), approvalId, body));
    }

    /**
     * 创建当前租户客户工单，站内流转不触发外部沟通。
     */
    @PostMapping("/crm/tickets")
    public ApiResponse<Map<String, Object>> createTicket(Authentication authentication,
                                                         @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createTenantTicket(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), body));
    }

    /**
     * 更新当前租户工单状态。
     */
    @PatchMapping("/crm/tickets/{ticketId}/status")
    public ApiResponse<Map<String, Object>> updateTicketStatus(Authentication authentication,
                                                               @PathVariable Long ticketId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(updateTenantTicketStatus(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), ticketId, body));
    }

    /**
     * 查询当前租户工单详情，服务层按工单真实客户执行读取范围校验。
     */
    @GetMapping("/crm/tickets/{ticketId}")
    public ApiResponse<Map<String, Object>> ticketDetail(Authentication authentication,
                                                         @PathVariable Long ticketId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantTicketService.ticketDetail(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), ticketId));
    }

    /**
     * 查询当前租户工单处理记录，未授权工单不会返回任何历史。
     */
    @GetMapping("/crm/tickets/{ticketId}/records")
    public ApiResponse<List<Map<String, Object>>> ticketRecords(Authentication authentication,
                                                                @PathVariable Long ticketId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantTicketService.ticketRecords(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), ticketId));
    }

    /**
     * 查询客户工单列表，供客户 360 展示未关闭和最近工单。
     */
    @GetMapping("/crm/customers/{customerId}/tickets")
    public ApiResponse<List<Map<String, Object>>> customerTickets(Authentication authentication,
                                                                  @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerTickets(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), customerId));
    }

    /**
     * 查询业务对象附件列表，客户、合同、工单和拜访对象统一走服务端鉴权。
     */
    public ApiResponse<List<Map<String, Object>>> crmAttachments(Authentication authentication,
                                                                @PathVariable String objectType,
                                                                @PathVariable Long objectId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantAttachmentService().attachments(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId));
    }

    /**
     * 查询业务对象协作人列表，租户编号只来自登录态，避免前端伪造共享范围。
     */
    public ApiResponse<List<Map<String, Object>>> crmObjectSharings(Authentication authentication,
                                                                   @PathVariable String objectType,
                                                                   @PathVariable Long objectId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantObjectSharingService()
                .sharings(context.getTenantId(), objectType, objectId));
    }

    /**
     * 新增业务对象协作人，操作者和租户边界由登录态确定。
     */
    public ApiResponse<Map<String, Object>> addCrmObjectSharing(Authentication authentication,
                                                               @PathVariable String objectType,
                                                               @PathVariable Long objectId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        Object permissionValue = body.get("permission");
        String permission = permissionValue == null || String.valueOf(permissionValue).trim().isEmpty()
                ? "read" : String.valueOf(permissionValue).trim();
        return ApiResponse.success(requireTenantObjectSharingService().addSharing(context.getTenantId(),
                objectType, objectId, longValue(body.get("sharedUserId"), "协作人不能为空"),
                permission, context.getUserId()));
    }

    /**
     * 移除业务对象协作人，采用服务层停用语义保留审计历史。
     */
    public ApiResponse<Map<String, Object>> removeCrmObjectSharing(Authentication authentication,
                                                                  @PathVariable String objectType,
                                                                  @PathVariable Long objectId,
                                                                  @PathVariable Long sharingId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(requireTenantObjectSharingService()
                .removeSharing(context.getTenantId(), objectType, objectId, sharingId, context.getUserId()));
    }

    /**
     * 上传业务对象附件，前端不传本地路径，真实 storageKey 由后端生成。
     */
    public ApiResponse<Map<String, Object>> uploadCrmAttachment(Authentication authentication,
                                                               @PathVariable String objectType,
                                                               @PathVariable Long objectId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(requireTenantAttachmentService().upload(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId, body));
    }

    /**
     * 下载业务对象附件，下载前先按对象范围鉴权，不提供匿名公开下载地址。
     */
    public ApiResponse<Map<String, Object>> downloadCrmAttachment(Authentication authentication,
                                                                 @PathVariable String objectType,
                                                                 @PathVariable Long objectId,
                                                                 @PathVariable Long attachmentId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantAttachmentService().download(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId, attachmentId));
    }

    /**
     * 软删除业务对象附件，物理文件保留给后续受控清理流程处理。
     */
    public ApiResponse<Map<String, Object>> deleteCrmAttachment(Authentication authentication,
                                                               @PathVariable String objectType,
                                                               @PathVariable Long objectId,
                                                               @PathVariable Long attachmentId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(requireTenantAttachmentService().delete(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), objectType, objectId, attachmentId));
    }

    /**
     * 创建当前租户客户成功回访，记录只留存在站内客户 360。
     */
    @PostMapping("/crm/customer-success/visits")
    public ApiResponse<Map<String, Object>> createCustomerSuccessVisit(Authentication authentication,
                                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createCustomerSuccessVisit(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), body));
    }

    /**
     * 查询客户成功回访列表，供客户详情展示最近回访。
     */
    @GetMapping("/crm/customers/{customerId}/success-visits")
    public ApiResponse<List<Map<String, Object>>> customerSuccessVisits(Authentication authentication,
                                                                        @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerSuccessVisits(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), customerId));
    }

    /**
     * 查询客户成功看板，所有指标按当前用户数据范围收敛。
     */
    @GetMapping("/crm/customer-success/dashboard")
    public ApiResponse<Map<String, Object>> customerSuccessDashboard(Authentication authentication,
                                                                     @RequestParam(required = false) Long ownerUserId,
                                                                     @RequestParam(required = false) String departmentId,
                                                                     @RequestParam(required = false) String lifecycleStage,
                                                                     @RequestParam(required = false) String healthStatus) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> filters = mapOf("ownerUserId", ownerUserId, "departmentId", departmentId,
                "lifecycleStage", lifecycleStage, "healthStatus", healthStatus);
        return ApiResponse.success(customerSuccessDashboard(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), filters));
    }

    /**
     * 查询客户成功工作台，展示风险客户、续约建议、未处理工单、逾期待办和最近拜访。
     */
    @GetMapping("/crm/customer-success/workbench")
    public ApiResponse<Map<String, Object>> customerSuccessWorkbench(Authentication authentication,
                                                                     @RequestParam(required = false) Long ownerUserId,
                                                                     @RequestParam(required = false) String riskLevel,
                                                                     @RequestParam(required = false) Integer expireWindowDays) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> filters = mapOf("ownerUserId", ownerUserId, "riskLevel", riskLevel,
                "expireWindowDays", expireWindowDays);
        return ApiResponse.success(customerSuccessWorkbench(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), filters));
    }

    /**
     * 查询客户成功经营指标，页面和后端使用同一指标口径说明。
     */
    @GetMapping("/crm/customer-success/metrics")
    public ApiResponse<Map<String, Object>> customerSuccessMetrics(Authentication authentication,
                                                                   @RequestParam(required = false) Long ownerUserId,
                                                                   @RequestParam(required = false) String riskLevel,
                                                                   @RequestParam(required = false) Integer expireWindowDays) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> filters = mapOf("ownerUserId", ownerUserId, "riskLevel", riskLevel,
                "expireWindowDays", expireWindowDays);
        return ApiResponse.success(customerSuccessMetrics(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), filters));
    }

    /**
     * 查询客户健康度分页列表，接口不接收前端租户编号，统一使用登录态租户边界。
     */
    @GetMapping("/crm/customer-health")
    public ApiResponse<Map<String, Object>> customerHealthPage(Authentication authentication,
                                                              @RequestParam(required = false) String healthLevel,
                                                              @RequestParam(required = false) Long ownerUserId,
                                                              @RequestParam(required = false) String contractExpireEnd,
                                                              @RequestParam(defaultValue = "1") long page,
                                                              @RequestParam(defaultValue = "10") long pageSize) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> filters = mapOf("healthLevel", healthLevel, "ownerUserId", ownerUserId,
                "contractExpireEnd", contractExpireEnd);
        return ApiResponse.success(customerHealthPage(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), filters, page, pageSize));
    }

    /**
     * 查询单客户健康详情，客户编号来自路径参数并由服务层校验数据范围。
     */
    @GetMapping("/crm/customers/{customerId}/health")
    public ApiResponse<Map<String, Object>> customerHealthDetail(Authentication authentication,
                                                                 @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(customerHealthDetail(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), customerId));
    }

    /**
     * 查询续约风险列表，风险结果只用于站内处理，不对接外部消息或支付状态。
     */
    @GetMapping("/crm/renewal-risks")
    public ApiResponse<List<Map<String, Object>>> renewalRisks(Authentication authentication,
                                                               @RequestParam(required = false) String riskLevel,
                                                               @RequestParam(required = false) Long ownerUserId) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> filters = mapOf("riskLevel", riskLevel, "ownerUserId", ownerUserId);
        return ApiResponse.success(renewalRisks(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), filters));
    }

    /**
     * 标记续约风险处理状态，处理记录只写入当前租户内客户风险窗口。
     */
    @PatchMapping("/crm/renewal-risks/status")
    public ApiResponse<Map<String, Object>> markRenewalRiskStatus(Authentication authentication,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(markRenewalRiskStatus(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询 CRM 对象布局配置。
     */
    @GetMapping("/crm/object-layouts")
    public ApiResponse<List<Map<String, Object>>> objectLayouts(Authentication authentication,
                                                                @RequestParam String objectType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(objectLayouts(context.getTenantId(), objectType));
    }

    /**
     * 保存 CRM 对象布局配置，普通成员不能修改配置。
     */
    @PostMapping("/crm/object-layouts")
    public ApiResponse<Map<String, Object>> saveObjectLayout(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.settings.manage");
        return ApiResponse.success(saveObjectLayout(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询 CRM 字段规则配置。
     */
    @GetMapping("/crm/field-rules")
    public ApiResponse<List<Map<String, Object>>> fieldRules(Authentication authentication,
                                                             @RequestParam String objectType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(fieldRules(context.getTenantId(), objectType));
    }

    /**
     * 保存 CRM 字段规则配置，后端会在写入接口执行必填校验。
     */
    @PostMapping("/crm/field-rules")
    public ApiResponse<Map<String, Object>> saveFieldRule(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.settings.manage");
        return ApiResponse.success(saveFieldRule(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询预置行业模板。
     */
    @GetMapping("/crm/industry-templates")
    public ApiResponse<List<Map<String, Object>>> industryTemplates(Authentication authentication) {
        tenantContext(authentication);
        return ApiResponse.success(industryTemplates());
    }

    /**
     * 套用预置行业模板，套用动作写入审计。
     */
    @PostMapping("/crm/industry-templates/apply")
    public ApiResponse<Map<String, Object>> applyIndustryTemplate(Authentication authentication,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.settings.manage");
        return ApiResponse.success(applyIndustryTemplate(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询当前租户跟进任务，普通销售只能看到本人任务，主管可按负责人查看团队任务。
     */
    @GetMapping("/crm/follow-tasks")
    public ApiResponse<List<Map<String, Object>>> followTasks(Authentication authentication,
                                                              @RequestParam(required = false) String scope,
                                                              @RequestParam(required = false) Long ownerUserId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantFollowTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), scope, ownerUserId));
    }

    /**
     * 查询当前用户统一行动队列，包含今日、逾期和未来站内活动，租户和负责人范围只取登录态。
     */
    @GetMapping("/crm/activities/action-queue")
    public ApiResponse<Map<String, Object>> activityActionQueue(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantActivityActionQueue(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询站内活动日历事件，日期窗口来自请求参数但不会扩大登录用户的数据范围。
     */
    @GetMapping("/crm/activities/calendar")
    public ApiResponse<List<Map<String, Object>>> activityCalendar(Authentication authentication,
                                                                   @RequestParam(required = false) String startDate,
                                                                   @RequestParam(required = false) String endDate,
                                                                   @RequestParam(required = false) Long ownerUserId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantActivityCalendar(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), startDate, endDate, ownerUserId));
    }

    /**
     * 查询站内活动模板，模板为系统预置白名单，不承诺外部日历或真实消息触达。
     */
    @GetMapping("/crm/activities/templates")
    public ApiResponse<List<Map<String, Object>>> activityTemplates(Authentication authentication) {
        tenantContext(authentication);
        return ApiResponse.success(tenantActivityTemplates());
    }

    /**
     * 按模板创建站内活动，租户、负责人和关联对象均由服务端登录态校验。
     */
    @PostMapping("/crm/activities/templates/{templateCode}/create")
    public ApiResponse<Map<String, Object>> createActivityFromTemplate(Authentication authentication,
                                                                       @PathVariable String templateCode,
                                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createTenantActivityFromTemplate(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), templateCode, body));
    }

    /**
     * 预览模板重复任务，不写入活动，只返回周期和重复保护命中状态。
     */
    @PostMapping("/crm/activities/templates/{templateCode}/repeat-preview")
    public ApiResponse<Map<String, Object>> previewActivityTemplateRepeat(Authentication authentication,
                                                                          @PathVariable String templateCode,
                                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(previewTenantActivityTemplateRepeat(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), templateCode, body));
    }

    /**
     * 生成模板重复任务，同一租户、模板、对象、负责人和周期已有活动时跳过。
     */
    @PostMapping("/crm/activities/templates/{templateCode}/repeat-generate")
    public ApiResponse<Map<String, Object>> generateActivityTemplateRepeat(Authentication authentication,
                                                                           @PathVariable String templateCode,
                                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(generateTenantActivityTemplateRepeat(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), templateCode, body));
    }

    /**
     * 创建当前租户跟进任务，租户来自登录态，负责人和来源对象由服务端校验。
     */
    @PostMapping("/crm/follow-tasks")
    public ApiResponse<Map<String, Object>> createFollowTask(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createTenantFollowTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 完成当前租户跟进任务，普通销售只能完成本人负责的任务。
     */
    @PatchMapping("/crm/follow-tasks/{taskId}/complete")
    public ApiResponse<Map<String, Object>> completeFollowTask(Authentication authentication,
                                                               @PathVariable Long taskId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(completeTenantFollowTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId));
    }

    /**
     * 延期当前租户跟进任务，新的截止时间来自请求体但租户和可操作范围只取登录态。
     */
    @PatchMapping("/crm/follow-tasks/{taskId}/postpone")
    public ApiResponse<Map<String, Object>> postponeFollowTask(Authentication authentication,
                                                               @PathVariable Long taskId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(postponeTenantFollowTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId, body));
    }

    /**
     * 关闭当前租户跟进任务，普通销售只能关闭自己负责的任务。
     */
    @PatchMapping("/crm/follow-tasks/{taskId}/close")
    public ApiResponse<Map<String, Object>> closeFollowTask(Authentication authentication,
                                                            @PathVariable Long taskId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(closeTenantFollowTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId));
    }

    /**
     * 重开当前租户跟进任务，重开后任务重新进入待办队列。
     */
    @PatchMapping("/crm/follow-tasks/{taskId}/reopen")
    public ApiResponse<Map<String, Object>> reopenFollowTask(Authentication authentication,
                                                             @PathVariable Long taskId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(reopenTenantFollowTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId));
    }

    /**
     * 查询当前租户销售工作台，基础版返回漏斗和待办，专业版额外返回团队业绩与逾期风险指标。
     */
    @GetMapping("/crm/sales-workbench")
    public ApiResponse<Map<String, Object>> salesWorkbench(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantSalesWorkbench(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前用户每日待办摘要，首期只用于站内和工作台展示，不发送真实邮件。
     */
    @GetMapping("/crm/notification-digest")
    public ApiResponse<Map<String, Object>> notificationDigest(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(currentUserNotificationDigest(context.getTenantId(), context.getUserId()));
    }

    /**
     * 查询当前用户通知中心列表，readStatus 可筛选 unread 或 read。
     */
    @GetMapping("/notifications")
    public ApiResponse<Map<String, Object>> notifications(Authentication authentication,
                                                         @RequestParam(required = false) String readStatus) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(currentUserNotifications(context.getTenantId(), context.getUserId(), readStatus));
    }

    /**
     * 标记当前用户的一条通知为已读，更新范围由登录态租户和用户共同限定。
     */
    @PatchMapping("/notifications/{notificationId}/read")
    public ApiResponse<Map<String, Object>> markNotificationRead(Authentication authentication,
                                                                @PathVariable Long notificationId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(markCurrentUserNotificationRead(context.getTenantId(),
                context.getUserId(), notificationId));
    }

    /**
     * 查询当前租户重点客户视图，客户范围由登录态租户和角色负责人范围决定。
     */
    @GetMapping("/crm/priority-customers")
    public ApiResponse<List<Map<String, Object>>> priorityCustomers(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantPriorityCustomers(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 为当前可见重点客户生成跟进任务，不接受前端传入客户编号以避免绕过服务端范围。
     */
    @PostMapping("/crm/priority-customers/follow-tasks")
    public ApiResponse<Map<String, Object>> createPriorityCustomerFollowTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createPriorityCustomerFollowTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前租户自动化执行日志，规则筛选只能作为当前租户日志内的附加条件。
     */
    @GetMapping("/crm/automation-execution-logs")
    public ApiResponse<List<Map<String, Object>>> automationExecutionLogs(Authentication authentication,
                                                                         @RequestParam(required = false) String ruleCode) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantAutomationExecutionLogs(context.getTenantId(), ruleCode));
    }

    /**
     * 查询当前租户自动化规则列表，规则配置只返回当前租户范围内的数据。
     */
    @GetMapping("/crm/automation-rules")
    public ApiResponse<List<Map<String, Object>>> automationRules(Authentication authentication,
                                                                  @RequestParam(required = false) String triggerType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantAutomationService.tenantAutomationRules(context.getTenantId(), triggerType));
    }

    /**
     * 创建当前租户自动化规则，租户和创建人来自登录态。
     */
    @PostMapping("/crm/automation-rules")
    public ApiResponse<Map<String, Object>> createAutomationRule(Authentication authentication,
                                                                @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantAutomationService.createTenantAutomationRule(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 启用或停用当前租户自动化规则，规则归属由后端校验。
     */
    @PatchMapping("/crm/automation-rules/{ruleId}/status")
    public ApiResponse<Map<String, Object>> updateAutomationRuleStatus(Authentication authentication,
                                                                      @PathVariable Long ruleId,
                                                                      @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantAutomationService.updateTenantAutomationRuleStatus(context.getTenantId(),
                context.getUserId(), ruleId, body));
    }

    /**
     * 试运行已保存自动化规则，只返回影响预估并写入脱敏审计。
     */
    @PostMapping("/crm/automation-rules/{ruleId}/preview")
    public ApiResponse<Map<String, Object>> previewAutomationRule(Authentication authentication,
                                                                 @PathVariable Long ruleId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantAutomationService.previewTenantAutomationRule(context.getTenantId(),
                context.getUserId(), ruleId, java.util.Collections.emptyMap()));
    }

    /**
     * 试运行自动化规则草稿，保存前不写业务数据。
     */
    @PostMapping("/crm/automation-rules/preview")
    public ApiResponse<Map<String, Object>> previewAutomationDraftRule(Authentication authentication,
                                                                      @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantAutomationService.previewTenantAutomationDraftRule(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询当前租户 CRM 工作台设置，长期未跟进阈值和销售目标都只读取登录态租户配置。
     */
    @GetMapping("/crm/settings")
    public ApiResponse<Map<String, Object>> crmSettings(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCrmSettings(context.getTenantId()));
    }

    /**
     * 更新当前租户 CRM 工作台设置，权限校验后由服务端按登录态租户写入。
     */
    @PatchMapping("/crm/settings")
    public ApiResponse<Map<String, Object>> updateCrmSettings(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(updateTenantCrmSettings(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询当前租户销售流程配置，商机页面据此展示阶段和输单原因。
     */
    @GetMapping("/crm/sales-process")
    public ApiResponse<Map<String, Object>> salesProcess(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantSalesProcess(context.getTenantId()));
    }

    /**
     * 更新当前租户销售流程配置，只有具备商机管理权限的用户可以调整漏斗阶段。
     */
    @PatchMapping("/crm/sales-process")
    public ApiResponse<Map<String, Object>> updateSalesProcess(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(updateTenantSalesProcess(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询当前租户成员月度销售目标，目标范围由登录态角色决定，前端不能传入租户编号。
     */
    @GetMapping(value = "/crm/member-sales-targets", params = "!targetPeriodType")
    public ApiResponse<List<Map<String, Object>>> memberSalesTargets(Authentication authentication,
                                                                    @RequestParam(required = false) String targetMonth) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantMemberSalesTargets(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), targetMonth));
    }

    /**
     * 查询当前租户成员周期销售目标，目标范围由登录态角色决定，前端不能传入租户编号。
     */
    public ApiResponse<List<Map<String, Object>>> memberSalesTargets(Authentication authentication,
                                                                    String targetMonth,
                                                                    String targetPeriodType,
                                                                    String targetPeriodKey) {
        TenantContext context = tenantContext(authentication);
        String effectivePeriodType = targetPeriodType == null ? "month" : targetPeriodType;
        String effectivePeriodKey = targetPeriodKey == null ? targetMonth : targetPeriodKey;
        return ApiResponse.success(tenantMemberSalesTargets(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), effectivePeriodType, effectivePeriodKey));
    }

    /**
     * 查询当前租户成员周期销售目标，绑定 Spring 查询参数并复用直接调用入口。
     */
    @GetMapping(value = "/crm/member-sales-targets", params = "targetPeriodType")
    public ApiResponse<List<Map<String, Object>>> memberSalesTargetsByPeriod(Authentication authentication,
                                                                            @RequestParam(required = false) String targetMonth,
                                                                            @RequestParam(required = false) String targetPeriodType,
                                                                            @RequestParam(required = false) String targetPeriodKey) {
        return memberSalesTargets(authentication, targetMonth, targetPeriodType, targetPeriodKey);
    }

    /**
     * 保存当前租户成员月度销售目标，服务层会校验目标成员归属和普通成员只能维护本人。
     */
    @PatchMapping("/crm/member-sales-targets")
    public ApiResponse<List<Map<String, Object>>> saveMemberSalesTargets(Authentication authentication,
                                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        String targetMonth = body == null || body.get("targetMonth") == null ? null : String.valueOf(body.get("targetMonth"));
        String targetPeriodType = body == null || body.get("targetPeriodType") == null ? "month" : String.valueOf(body.get("targetPeriodType"));
        String targetPeriodKey = body == null || body.get("targetPeriodKey") == null ? targetMonth : String.valueOf(body.get("targetPeriodKey"));
        List<Map<String, Object>> targets = optionalMapList(body == null ? null : body.get("targets"), "销售目标必须是数组");
        if ((body == null || body.get("targetPeriodType") == null) && (body == null || body.get("targetPeriodKey") == null)) {
            return ApiResponse.success(saveTenantMemberSalesTargets(context.getTenantId(),
                    context.getUserId(), context.getRoleCode(), targetMonth, targets));
        }
        return ApiResponse.success(saveTenantMemberSalesTargets(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), targetPeriodType, targetPeriodKey, targets));
    }

    /**
     * 执行租户全局搜索，结果按当前登录人的数据范围收敛。
     */
    @GetMapping("/crm/global-search")
    public ApiResponse<Map<String, Object>> globalSearch(Authentication authentication,
                                                        @RequestParam String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantGlobalSearchService.search(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), keyword));
    }

    /**
     * 为当前租户长期未跟进客户生成跟进任务，客户范围和负责人归属由服务端登录态收敛。
     */
    @PostMapping("/crm/sales-workbench/stale-customers/follow-tasks")
    public ApiResponse<Map<String, Object>> createStaleCustomerFollowTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(createStaleCustomerFollowTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板汇总指标，服务层会校验套餐权益并按当前角色收敛数据范围。
     */
    @GetMapping("/crm/boss-dashboard/summary")
    public ApiResponse<Map<String, Object>> bossDashboardSummary(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBossDashboardSummary(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板成员排行，普通成员只能读取本人范围。
     */
    @GetMapping("/crm/boss-dashboard/member-ranking")
    public ApiResponse<List<Map<String, Object>>> bossDashboardMemberRanking(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBossDashboardMemberRanking(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板转化统计，租户和负责人范围都由登录态决定。
     */
    @GetMapping("/crm/boss-dashboard/conversion-stats")
    public ApiResponse<Map<String, Object>> bossDashboardConversionStats(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBossDashboardConversionStats(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板输单原因统计，用于解释商机流失原因。
     */
    @GetMapping("/crm/boss-dashboard/loss-reasons")
    public ApiResponse<List<Map<String, Object>>> bossDashboardLossReasons(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBossDashboardLossReasonStats(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板输单复盘统计，用于按竞品和复盘动作解释商机流失。
     */
    @GetMapping("/crm/boss-dashboard/lost-reviews")
    public ApiResponse<Map<String, Object>> bossDashboardLostReviews(Authentication authentication,
                                                                    @RequestParam(required = false) Long ownerUserId,
                                                                    @RequestParam(required = false) String stage,
                                                                    @RequestParam(required = false) String source) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBossDashboardQueryService.tenantBossDashboardLostReviewStats(
                context.getTenantId(), context.getUserId(), context.getRoleCode(), ownerUserId, stage, source));
    }

    /**
     * 查询预计收入预测，支持本月、本季度和自定义日期范围。
     */
    @GetMapping("/crm/revenue-forecast")
    public ApiResponse<Map<String, Object>> revenueForecast(Authentication authentication,
                                                           @RequestParam(required = false) String rangeType,
                                                           @RequestParam(required = false) String startDate,
                                                           @RequestParam(required = false) String endDate) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantRevenueForecast(context.getTenantId(), context.getUserId(),
                context.getRoleCode(), rangeType, startDate, endDate));
    }

    /**
     * 提交当前租户商机预测承诺，租户和提交人来自登录态，权限与商机管理保持一致。
     */
    @PostMapping("/crm/opportunity-forecast/commits")
    public ApiResponse<Map<String, Object>> submitOpportunityForecastCommit(Authentication authentication,
                                                                            @RequestBody(required = false) Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(submitTenantOpportunityForecastCommit(context.getTenantId(), context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 查询来源转化报表，帮助定位低转化来源并钻取线索列表。
     */
    @GetMapping("/crm/source-conversions")
    public ApiResponse<List<Map<String, Object>>> sourceConversions(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantSourceConversionReport(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询数据质量仪表盘，质量指标按租户和当前用户可见范围收敛。
     */
    @GetMapping("/crm/data-quality/dashboard")
    public ApiResponse<Map<String, Object>> dataQualityDashboard(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantDataQualityService.tenantDataQualityDashboard(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 生成数据质量治理任务，当前只在站内创建治理摘要，不接外部系统。
     */
    @PostMapping("/crm/data-quality/tasks")
    public ApiResponse<Map<String, Object>> createDataQualityTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantDataQualityService.createDataQualityTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询统一数据质量治理任务列表，普通成员只返回本人负责人范围。
     */
    @GetMapping("/crm/data-quality/tasks")
    public ApiResponse<List<Map<String, Object>>> dataQualityTasks(Authentication authentication,
                                                                  @RequestParam Map<String, Object> filters) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(requireTenantDataQualityTaskService().tasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), filters));
    }

    /**
     * 处理数据质量治理任务，支持标记解决、忽略和分配负责人。
     */
    @PatchMapping("/crm/data-quality/tasks/{taskId}")
    public ApiResponse<Map<String, Object>> updateDataQualityTask(Authentication authentication,
                                                                 @PathVariable Long taskId,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(requireTenantDataQualityTaskService().handleTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId, body));
    }

    /**
     * 预览重复对象安全合并影响范围，只返回站内预览不执行合并。
     */
    @PostMapping("/crm/data-quality/tasks/{taskId}/merge-preview")
    public ApiResponse<Map<String, Object>> previewDataQualityMerge(Authentication authentication,
                                                                   @PathVariable Long taskId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(requireTenantDataQualityTaskService().mergePreview(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId,
                longList(body.get("candidateObjectIds")),
                longValue(body.get("primaryObjectId"), "主记录不能为空")));
    }

    private TenantDataQualityTaskService requireTenantDataQualityTaskService() {
        if (tenantDataQualityTaskService == null) {
            throw new IllegalStateException("数据质量任务组件不可用");
        }
        return tenantDataQualityTaskService;
    }

    /**
     * 预览报表统一筛选模型，前端筛选栏可直接复用服务端规范化结果。
     */
    @GetMapping("/crm/reports/filters")
    public ApiResponse<Map<String, Object>> reportFilters(Authentication authentication,
                                                         @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportFilterService.normalizeFilters(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), params));
    }

    /**
     * 查询报表中心统一数据，服务层负责报表类型和动态字段白名单校验。
     */
    @GetMapping("/crm/reports/center/{reportType}")
    public ApiResponse<Map<String, Object>> reportCenter(Authentication authentication,
                                                         @PathVariable String reportType,
                                                         @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportCenterService.queryReport(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), reportType, params));
    }

    /**
     * 查询统一报表钻取明细，服务层保留筛选和维度上下文并执行金额权限脱敏。
     */
    @GetMapping("/crm/reports/center/{reportType}/drill")
    public ApiResponse<Map<String, Object>> reportDrillDetail(Authentication authentication,
                                                             @PathVariable String reportType,
                                                             @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportCenterService.drillDetail(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), reportType, params));
    }

    /**
     * 查询报表视图，返回本人视图和团队共享视图。
     */
    @GetMapping("/crm/reports/views")
    public ApiResponse<List<Map<String, Object>>> reportViews(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportViewService.views(context.getTenantId(), context.getUserId()));
    }

    /**
     * 保存报表视图配置。
     */
    @PostMapping("/crm/reports/views")
    public ApiResponse<Map<String, Object>> saveReportView(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantReportViewService.saveView(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 更新报表视图配置，创建人或租户管理角色可维护共享视图。
     */
    @PatchMapping("/crm/reports/views/{viewId}")
    public ApiResponse<Map<String, Object>> updateReportView(Authentication authentication,
                                                             @PathVariable Long viewId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportViewService.updateView(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), viewId, body));
    }

    /**
     * 加载报表视图详情，服务层按租户、创建人和共享范围校验可见性。
     */
    @GetMapping("/crm/reports/views/{viewId}")
    public ApiResponse<Map<String, Object>> reportViewDetail(Authentication authentication,
                                                             @PathVariable Long viewId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportViewService.viewDetail(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), viewId));
    }

    /**
     * 将报表视图设为默认，默认唯一性由服务层按用户和报表类型处理。
     */
    @PostMapping("/crm/reports/views/{viewId}/default")
    public ApiResponse<Map<String, Object>> setDefaultReportView(Authentication authentication,
                                                                 @PathVariable Long viewId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportViewService.setDefaultView(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), viewId));
    }

    /**
     * 复制可见报表视图给当前用户，复制后仍按当前用户重新保存共享范围。
     */
    @PostMapping("/crm/reports/views/{viewId}/copy")
    public ApiResponse<Map<String, Object>> copyReportView(Authentication authentication,
                                                           @PathVariable Long viewId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportViewService.copyView(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), viewId, body));
    }

    /**
     * 删除报表视图配置，删除权限由服务层按创建人和管理角色校验。
     */
    @DeleteMapping("/crm/reports/views/{viewId}")
    public ApiResponse<Map<String, Object>> deleteReportView(Authentication authentication,
                                                             @PathVariable Long viewId) {
        TenantContext context = tenantContext(authentication);
        tenantReportViewService.deleteView(context.getTenantId(), context.getUserId(), context.getRoleCode(), viewId);
        return ApiResponse.success(row("deleted", true, "id", viewId));
    }

    /**
     * 查询自定义报表指标。
     */
    @GetMapping("/crm/reports/metrics")
    public ApiResponse<List<Map<String, Object>>> reportMetrics(Authentication authentication,
                                                                @RequestParam(required = false) String objectType) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportMetricService.metrics(context.getTenantId(), objectType));
    }

    /**
     * 保存自定义报表指标，指标字段由服务层白名单校验。
     */
    @PostMapping("/crm/reports/metrics")
    public ApiResponse<Map<String, Object>> saveReportMetric(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantReportMetricService.saveMetric(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询交叉分析表，行列维度由服务层白名单校验。
     */
    @GetMapping("/crm/reports/pivot")
    public ApiResponse<Map<String, Object>> pivotReport(Authentication authentication,
                                                       @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantPivotReportService.pivot(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), params));
    }

    /**
     * 生成报表快照，快照固定保存当前筛选和指标结果。
     */
    @GetMapping("/crm/reports/snapshots")
    public ApiResponse<List<Map<String, Object>>> reportSnapshots(Authentication authentication,
                                                                  @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportSnapshotService.snapshots(context.getTenantId(), params));
    }

    /**
     * 生成报表快照，快照固定保存当前筛选和指标结果。
     */
    @PostMapping("/crm/reports/snapshots")
    public ApiResponse<Map<String, Object>> createReportSnapshot(Authentication authentication,
                                                                 @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantReportSnapshotService.createSnapshot(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询目标偏差分析，返回目标、实际、预测和缺口摘要。
     */
    @GetMapping("/crm/reports/goal-variance")
    public ApiResponse<Map<String, Object>> goalVarianceReport(Authentication authentication,
                                                              @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantGoalVarianceReportService.variance(context.getTenantId(), params));
    }

    /**
     * 查询当前租户经营目标，目标范围只由登录态租户决定。
     */
    @GetMapping("/crm/business-goals")
    public ApiResponse<List<Map<String, Object>>> businessGoals(Authentication authentication,
                                                                @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBusinessGoalService.goals(context.getTenantId(), params));
    }

    /**
     * 查询经营目标达成率，金额展示由服务层按角色权限脱敏。
     */
    @GetMapping("/crm/business-goals/progress")
    public ApiResponse<List<Map<String, Object>>> businessGoalProgress(Authentication authentication,
                                                                       @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantBusinessGoalProgressService.progress(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), params));
    }

    /**
     * 创建当前租户经营目标，租户编号和创建人来自登录态。
     */
    @PostMapping("/crm/business-goals")
    public ApiResponse<Map<String, Object>> createBusinessGoal(Authentication authentication,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantBusinessGoalService.createGoal(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 编辑当前租户经营目标，服务层校验目标归属并执行重复 active 目标保护。
     */
    @PatchMapping("/crm/business-goals/{goalId}")
    public ApiResponse<Map<String, Object>> updateBusinessGoal(Authentication authentication,
                                                               @PathVariable Long goalId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(tenantBusinessGoalService.updateGoal(context.getTenantId(),
                context.getUserId(), goalId, body));
    }

    /**
     * 停用或恢复当前租户经营目标，不物理删除历史目标。
     */
    @PatchMapping("/crm/business-goals/{goalId}/status")
    public ApiResponse<Map<String, Object>> updateBusinessGoalStatus(Authentication authentication,
                                                                     @PathVariable Long goalId,
                                                                     @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        String status = body == null || body.get("status") == null ? "disabled" : String.valueOf(body.get("status"));
        return ApiResponse.success(tenantBusinessGoalService.updateGoalStatus(context.getTenantId(),
                context.getUserId(), goalId, status));
    }

    /**
     * 钻取销售漏斗阶段商机明细，阶段和筛选条件由服务端统一校验。
     */
    @GetMapping("/crm/reports/funnel/stages/{stage}/opportunities")
    public ApiResponse<Map<String, Object>> funnelStageDrillDown(Authentication authentication,
                                                                @PathVariable String stage,
                                                                @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantFunnelReportService.stageDrillDown(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), stage, params));
    }

    /**
     * 查询销售趋势图表，支持日、周、月粒度和明细钻取入口。
     */
    @GetMapping("/crm/reports/sales-trend")
    public ApiResponse<Map<String, Object>> salesTrendReport(Authentication authentication,
                                                            @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantSalesTrendReportService.salesTrend(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), params));
    }

    /**
     * 钻取成员业绩明细，普通成员只能读取本人，管理员可读取团队成员。
     */
    @GetMapping("/crm/reports/members/{ownerUserId}")
    public ApiResponse<Map<String, Object>> memberPerformanceDetail(Authentication authentication,
                                                                   @PathVariable Long ownerUserId,
                                                                   @RequestParam Map<String, Object> params) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantTeamReportService.memberPerformanceDetail(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), ownerUserId, params));
    }

    /**
     * 查询集团客户维度汇总，报表中心可复用同一口径展示集团经营指标。
     */
    @GetMapping("/crm/reports/customer-groups/{customerId}")
    public ApiResponse<Map<String, Object>> customerGroupReport(Authentication authentication,
                                                               @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerGroupReportService.groupSummary(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导出核心报表 CSV，导出内容统一包含筛选条件、生成时间、操作者和指标口径并写入审计。
     */
    @PostMapping("/crm/reports/{reportType}/export")
    public ApiResponse<Map<String, Object>> exportTenantReport(Authentication authentication,
                                                               @PathVariable String reportType,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        String reportName = "team".equals(reportType) ? "团队报表" : "经营报表";
        String scopeDescription = reportExportScope(body);
        Map<String, Object> filters = reportExportFilters(body);
        Map<String, Object> report = tenantReportCenterService.queryReport(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), reportType, filters);
        List<String> metricDefinitions = stringList(body == null ? null : body.get("metricDefinitions"));
        return ApiResponse.success(tenantReportExportService.exportDetailReport(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), reportName, scopeDescription,
                String.valueOf(context.getUserId()), metricDefinitions, reportExportFields(body),
                reportDetailRows(report)));
    }

    /**
     * 查询报表导出任务记录，普通成员只看自己的记录，管理员可看租户内记录。
     */
    @GetMapping("/crm/reports/exports")
    public ApiResponse<List<Map<String, Object>>> reportExportTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportExportAuditService.exportTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 下载报表导出任务，任务归属、过期时间和下载审计由导出审计服务统一处理。
     */
    @GetMapping("/crm/reports/exports/{taskId}/download")
    public ApiResponse<Map<String, Object>> downloadReportExportTask(Authentication authentication,
                                                                    @PathVariable String taskId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantReportExportAuditService.downloadTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId));
    }

    /**
     * 查询客户联系人列表，租户编号来自登录态，客户归属由服务层按当前租户校验。
     */
    public ApiResponse<List<Map<String, Object>>> customerContacts(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerContacts(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户集团层级，返回上级客户、下级客户和同集团客户。
     */
    @GetMapping("/crm/customers/{customerId}/hierarchy")
    public ApiResponse<Map<String, Object>> customerHierarchy(Authentication authentication,
                                                             @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerHierarchyService.hierarchy(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户所在集团的经营汇总，客户详情页用于下钻子客户和风险摘要。
     */
    @GetMapping("/crm/customers/{customerId}/group-summary")
    public ApiResponse<Map<String, Object>> customerGroupSummary(Authentication authentication,
                                                                @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerGroupReportService.groupSummary(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户关系图谱，关系范围由当前租户和客户编号共同限定。
     */
    @GetMapping("/crm/customers/{customerId}/relationships")
    public ApiResponse<List<Map<String, Object>>> customerRelationships(Authentication authentication,
                                                                       @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantCustomerRelationshipService.relationships(context.getTenantId(),
                customerId, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 新增客户关系，关系两端客户由服务层校验属于当前租户。
     */
    @PostMapping("/crm/customers/relationships")
    public ApiResponse<Map<String, Object>> createCustomerRelationship(Authentication authentication,
                                                                      @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerRelationshipService.createRelationship(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 预览客户层级和关系 CSV，先返回错误行而不直接写入业务表。
     */
    @PostMapping("/crm/customers/relationship-import/preview")
    public ApiResponse<Map<String, Object>> previewCustomerRelationshipImport(Authentication authentication,
                                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerRelationshipImportService.preview(context.getTenantId(),
                stringValue(body == null ? null : body.get("content"))));
    }

    /**
     * 下载客户关系导入错误 CSV，错误内容由预览结果转换，不读取任何敏感配置。
     */
    @PostMapping("/crm/customers/relationship-import/errors/download")
    public ApiResponse<Map<String, Object>> downloadCustomerRelationshipImportErrors(Authentication authentication,
                                                                                    @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        Map<String, Object> preview = tenantCustomerRelationshipImportService.preview(context.getTenantId(),
                stringValue(body == null ? null : body.get("content")));
        return ApiResponse.success(row("fileName", "customer-relationship-import-errors.csv",
                "content", tenantCustomerRelationshipImportService.errorCsv(preview)));
    }

    /**
     * 确认导入客户关系，服务层会复用预览校验并写入审计。
     */
    @PostMapping("/crm/customers/relationship-import")
    public ApiResponse<Map<String, Object>> importCustomerRelationships(Authentication authentication,
                                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(tenantCustomerRelationshipImportService.importRelationships(context.getTenantId(),
                context.getUserId(), stringValue(body == null ? null : body.get("content"))));
    }

    /**
     * 新建客户拜访计划，移动外勤入口和客户详情共用该接口。
     */
    @PostMapping("/crm/visit-plans")
    public ApiResponse<Map<String, Object>> createVisitPlan(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(tenantVisitPlanService.createPlan(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 查询今日拜访计划，普通成员只返回本人负责的拜访。
     */
    @GetMapping("/crm/visit-plans/today")
    public ApiResponse<List<Map<String, Object>>> todayVisitPlans(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantVisitPlanService.todayPlans(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), LocalDateTime.now()));
    }

    /**
     * 创建拜访签到，位置和附件元数据只作为站内记录保存。
     */
    @PostMapping("/crm/visit-checkins")
    public ApiResponse<Map<String, Object>> createVisitCheckin(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(tenantVisitCheckinService.checkin(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 填写拜访结果和下一步动作，可选自动创建后续跟进任务。
     */
    @PostMapping("/crm/visit-results")
    public ApiResponse<Map<String, Object>> createVisitResult(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(tenantVisitResultService.completeVisit(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 查询今日拜访路线清单，地区筛选只按站内文本字段处理。
     */
    @GetMapping("/crm/visit-routes/today")
    public ApiResponse<List<Map<String, Object>>> todayVisitRoutes(Authentication authentication,
                                                                  @RequestParam(required = false) String region) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantVisitRouteService.todayRoutes(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), region, LocalDateTime.now()));
    }

    /**
     * 查询开发者 API Key 列表，列表不返回明文密钥。
     */
    @GetMapping("/developer/api-keys")
    public ApiResponse<Map<String, Object>> apiKeys(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.settings.manage");
        return ApiResponse.success(tenantApiKeyService.keys(context.getTenantId()));
    }

    /**
     * 创建开发者 API Key，明文只在本次响应返回。
     */
    @PostMapping("/developer/api-keys")
    public ApiResponse<Map<String, Object>> createApiKey(Authentication authentication,
                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.settings.manage");
        return ApiResponse.success(tenantApiKeyService.createKey(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 更新开发者 API Key 权限，scope 由服务层按受控白名单规范化。
     */
    @PutMapping("/developer/api-keys/{apiKeyId}/scope")
    public ApiResponse<Map<String, Object>> updateApiKeyScope(Authentication authentication,
                                                             @PathVariable Long apiKeyId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.settings.manage");
        return ApiResponse.success(tenantApiKeyService.updateScope(
                context.getTenantId(), context.getUserId(), apiKeyId, body));
    }

    /**
     * 查询开放 API 最近调用日志，错误消息已经由服务层脱敏。
     */
    @GetMapping("/developer/api-usage")
    public ApiResponse<List<Map<String, Object>>> apiUsage(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.settings.manage");
        return ApiResponse.success(tenantApiUsageService.recentUsage(context.getTenantId()));
    }

    /**
     * 查询 Webhook 订阅列表。
     */
    @GetMapping("/developer/webhooks")
    public ApiResponse<List<Map<String, Object>>> webhooks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.settings.manage");
        return ApiResponse.success(tenantWebhookService.subscriptions(context.getTenantId()));
    }

    /**
     * 创建 Webhook 订阅，本轮仅写站内投递日志。
     */
    @PostMapping("/developer/webhooks")
    public ApiResponse<Map<String, Object>> createWebhook(Authentication authentication,
                                                         @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.settings.manage");
        return ApiResponse.success(tenantWebhookService.subscribe(context.getTenantId(), context.getUserId(), body));
    }

    /**
     * 查询客户联系人决策链关系。
     */
    @GetMapping("/crm/customers/{customerId}/contact-relationships")
    public ApiResponse<List<Map<String, Object>>> contactRelationships(Authentication authentication,
                                                                      @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(tenantContactRelationshipService.relationships(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId));
    }

    /**
     * 新增联系人决策链关系，联系人两端都必须属于路径客户。
     */
    @PostMapping("/crm/customers/{customerId}/contact-relationships")
    public ApiResponse<Map<String, Object>> createContactRelationship(Authentication authentication,
                                                                     @PathVariable Long customerId,
                                                                     @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(tenantContactRelationshipService.createRelationship(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 修改联系人决策链关系，关系和两端联系人都由服务层按路径客户校验。
     */
    @PatchMapping("/crm/customers/{customerId}/contact-relationships/{relationshipId}")
    public ApiResponse<Map<String, Object>> updateContactRelationship(Authentication authentication,
                                                                     @PathVariable Long customerId,
                                                                     @PathVariable Long relationshipId,
                                                                     @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(tenantContactRelationshipService.updateRelationship(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, relationshipId, body));
    }

    /**
     * 导出当前租户指定客户的联系人 CSV，客户归属和联系人范围都由登录态租户限定。
     */
    @GetMapping("/crm/customers/{customerId}/contacts/export")
    public ApiResponse<Map<String, Object>> exportCustomerContacts(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.export");
        return ApiResponse.success(exportTenantCustomerContacts(context.getTenantId(),
                context.getUserId(), customerId, context.getRoleCode()));
    }

    /**
     * 导入当前租户指定客户的联系人 CSV，导入前先校验客户属于当前登录租户。
     */
    @PostMapping("/crm/customers/{customerId}/contacts/import")
    public ApiResponse<Map<String, Object>> importCustomerContacts(Authentication authentication,
                                                                   @PathVariable Long customerId,
                                                                   @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.import");
        return ApiResponse.success(importTenantCustomerContacts(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 新增客户联系人，客户必须属于当前租户，前端传入的 tenantId 或 customerId 不参与归属判断。
     */
    public ApiResponse<Map<String, Object>> createCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(createTenantCustomerContact(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 编辑客户联系人，租户编号来自登录态，服务层会同时校验客户和联系人都属于当前租户。
     */
    public ApiResponse<Map<String, Object>> updateCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @PathVariable Long contactId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(updateTenantCustomerContact(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, contactId, body));
    }

    /**
     * 删除客户联系人，删除范围由当前登录态租户、客户编号和联系人编号共同限定。
     */
    public ApiResponse<Map<String, Object>> deleteCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @PathVariable Long contactId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(deleteTenantCustomerContact(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, contactId));
    }

    /**
     * 直接新增客户，租户编号来自登录态，并由服务层完成容量和负责人归属校验。
     */
    public ApiResponse<Map<String, Object>> createCustomer(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(createTenantCustomer(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 编辑客户基础资料，租户编号来自登录态，负责人变更由服务层校验成员归属。
     */
    public ApiResponse<Map<String, Object>> updateCustomer(Authentication authentication,
                                                           @PathVariable Long customerId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(updateTenantCustomer(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 转移客户负责人，租户编号和操作人来自登录态，普通成员限制由服务层兜底。
     */
    public ApiResponse<Map<String, Object>> transferCustomer(Authentication authentication,
                                                             @PathVariable Long customerId,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(transferTenantCustomer(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 将客户放入公海，当前版本只执行站内负责人回收和审计，不同步外部线索平台。
     */
    public ApiResponse<Map<String, Object>> enterCustomerPublicPool(Authentication authentication,
                                                                    @PathVariable Long customerId,
                                                                    @RequestBody(required = false) Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(enterTenantCustomerPublicPool(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 从客户公海领取客户，服务层会校验租户成员状态、未分配状态和领取上限。
     */
    public ApiResponse<Map<String, Object>> claimCustomerFromPublicPool(Authentication authentication,
                                                                        @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(claimTenantCustomerFromPublicPool(context.getTenantId(),
                context.getUserId(), customerId));
    }

    /**
     * 标记超期未跟进客户为待回收，第一版仅写站内风险状态和审计记录。
     */
    public ApiResponse<Map<String, Object>> markStaleCustomersPendingRecycle(Authentication authentication,
                                                                             @RequestBody(required = false) Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(markTenantStaleCustomersPendingRecycle(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 删除直接新增客户，租户编号来自登录态，服务层会保护线索转化客户的追溯链路。
     */
    public ApiResponse<Map<String, Object>> deleteCustomer(Authentication authentication, @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.delete");
        return ApiResponse.success(deleteTenantCustomer(context.getTenantId(),
                context.getUserId(), customerId));
    }

    /**
     * 查询可购买套餐列表。
     */
    @GetMapping("/billing/plans")
    public ApiResponse<List<Map<String, Object>>> plans() {
        return ApiResponse.success(billingPlans());
    }

    /**
     * 查询当前企业订阅摘要。
     */
    @GetMapping("/billing/subscription")
    public ApiResponse<Map<String, Object>> subscription(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", context.getTenantId());
        data.put("planCode", "free");
        data.put("planName", "免费版");
        data.put("status", "active");
        return ApiResponse.success(data);
    }

    /**
     * 构造简单接口参数 Map，控制器少量聚合筛选条件复用该工具。
     */
    private Map<String, Object> mapOf(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 创建套餐订单，租户编号来自 JWT，金额由服务端套餐配置决定，避免前端伪造价格。
     */
    @PostMapping("/billing/orders")
    public ApiResponse<Map<String, Object>> createOrder(Authentication authentication, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(createTenantOrder(context.getTenantId(), body));
    }

    /**
     * 创建当前订阅套餐的续费订单，套餐编码由服务端订阅记录决定，避免前端篡改续费金额。
     */
    @PostMapping("/billing/renewal-orders")
    public ApiResponse<Map<String, Object>> createRenewalOrder(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(createTenantRenewalOrder(context.getTenantId(), body));
    }

    /**
     * 查询当前租户账单订单详情，订单号必须归属于登录态租户，供 mock 支付页展示待支付信息。
     */
    @GetMapping("/billing/orders/{orderNo}")
    public ApiResponse<Map<String, Object>> billingOrderDetail(Authentication authentication,
                                                               @PathVariable String orderNo) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(tenantBillingOrderDetail(context.getTenantId(), orderNo));
    }

    /**
     * 从报表导出请求中提取筛选范围说明，避免导出文件缺少复盘上下文。
     */
    @SuppressWarnings("unchecked")
    private String reportExportScope(Map<String, Object> body) {
        Object filters = body == null ? null : body.get("filters");
        if (filters instanceof Map) {
            Object startDate = ((Map<String, Object>) filters).get("startDate");
            Object endDate = ((Map<String, Object>) filters).get("endDate");
            if (startDate != null || endDate != null) {
                return String.valueOf(startDate == null ? "-" : startDate)
                        + " 至 " + String.valueOf(endDate == null ? "-" : endDate);
            }
        }
        return "当前可见范围";
    }

    /**
     * 提取报表导出筛选条件，导出前必须交给报表中心服务重新执行租户和数据范围过滤。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> reportExportFilters(Map<String, Object> body) {
        Object filters = body == null ? null : body.get("filters");
        return filters instanceof Map ? (Map<String, Object>) filters : java.util.Collections.emptyMap();
    }

    /**
     * 提取导出字段偏好，字段白名单和敏感字段阻断仍由后端导出权限服务最终裁决。
     */
    private List<String> reportExportFields(Map<String, Object> body) {
        Object fields = body == null ? null : body.get("fields");
        if (!(fields instanceof List)) {
            return null;
        }
        List<?> raw = (List<?>) fields;
        List<String> result = new ArrayList<>();
        for (Object item : raw) {
            if (item != null && !String.valueOf(item).trim().isEmpty()) {
                result.add(String.valueOf(item).trim());
            }
        }
        return result;
    }

    /**
     * 只读取后端报表中心返回的明细行，拒绝使用请求体里可能伪造的导出明细。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> reportDetailRows(Map<String, Object> report) {
        Object rows = report == null ? null : report.get("detailRows");
        return rows instanceof List ? (List<Map<String, Object>>) rows : java.util.Collections.emptyList();
    }

    /**
     * 读取前端传入的指标口径列表，空值时返回通用脱敏口径说明。
     */
    private List<String> stringList(Object value) {
        if (!(value instanceof List)) {
            return java.util.Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成");
        }
        List<?> raw = (List<?>) value;
        java.util.List<String> result = new java.util.ArrayList<>();
        for (Object item : raw) {
            if (item != null && !String.valueOf(item).trim().isEmpty()) {
                result.add(String.valueOf(item).trim());
            }
        }
        return result.isEmpty()
                ? java.util.Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成") : result;
    }

    /**
     * 校验请求体存在，避免空请求体在控制器层触发空指针异常。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 读取必填长整型数组参数，统一拒绝字符串等错误 JSON 结构。
     */
    private List<Long> requiredLongList(Object value, String message) {
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            List<Long> result = longList(value);
            if (result.isEmpty()) {
                throw new IllegalArgumentException(message);
            }
            return result;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选对象数组参数，数组元素必须是 JSON 对象，避免服务层收到错误结构。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> optionalMapList(Object value, String message) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof List)) {
            throw new IllegalArgumentException(message);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : (List<?>) value) {
            if (!(item instanceof Map)) {
                throw new IllegalArgumentException(message);
            }
            result.add((Map<String, Object>) item);
        }
        return result;
    }

    /**
     * 读取可选字符串参数，空白内容统一转为空字符串，便于导入类接口复用。
     */
    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 组装控制器内轻量响应对象，避免为简单下载元数据额外创建 DTO。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 租户关键操作统一走服务端权限断言，前端菜单隐藏只作为体验优化。
     */
    private void requireTenantPermission(TenantContext context, String permissionCode) {
        rbacPermissionService.requirePermission("tenant", context.getRoleCode(), permissionCode);
    }

    /**
     * 获取通用附件服务，避免未装配时控制器空指针并返回稳定错误。
     */
    private TenantAttachmentService requireTenantAttachmentService() {
        if (tenantAttachmentService == null) {
            throw new IllegalStateException("附件组件不可用");
        }
        return tenantAttachmentService;
    }

    /**
     * 获取对象协作服务，避免未装配时控制器空指针并返回稳定错误。
     */
    private TenantObjectSharingService requireTenantObjectSharingService() {
        if (tenantObjectSharingService == null) {
            throw new IllegalStateException("协作组件不可用");
        }
        return tenantObjectSharingService;
    }
}
