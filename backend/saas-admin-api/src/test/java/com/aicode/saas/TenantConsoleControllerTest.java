package com.aicode.saas;

import com.aicode.saas.api.TenantConsoleController;
import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.TenantAutomationService;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBillingService;
import com.aicode.saas.service.TenantBossDashboardQueryService;
import com.aicode.saas.service.TenantCampaignService;
import com.aicode.saas.service.TenantCrmSettingsService;
import com.aicode.saas.service.TenantCrmSelectorService;
import com.aicode.saas.service.TenantCustomerContactCommandService;
import com.aicode.saas.service.TenantCustomerContactQueryService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantCustomerNoteCommandService;
import com.aicode.saas.service.TenantCustomerQueryService;
import com.aicode.saas.service.TenantFollowTaskCommandService;
import com.aicode.saas.service.TenantFollowTaskGenerationService;
import com.aicode.saas.service.TenantFollowTaskQueryService;
import com.aicode.saas.service.TenantLeadAssignmentService;
import com.aicode.saas.service.TenantLeadCommandService;
import com.aicode.saas.service.TenantLeadFollowService;
import com.aicode.saas.service.TenantLeadImportExportService;
import com.aicode.saas.service.TenantLeadConvertService;
import com.aicode.saas.service.TenantLeadFormService;
import com.aicode.saas.service.TenantLeadMergeService;
import com.aicode.saas.service.TenantLeadOwnerLoadService;
import com.aicode.saas.service.TenantLeadService;
import com.aicode.saas.service.TenantImportExecutionService;
import com.aicode.saas.service.TenantImportMappingTemplateService;
import com.aicode.saas.service.TenantImportTemplateService;
import com.aicode.saas.service.TenantImportJobDetailService;
import com.aicode.saas.service.TenantImportQualityTaskService;
import com.aicode.saas.service.TenantImportRollbackService;
import com.aicode.saas.service.TenantMemberService;
import com.aicode.saas.service.TenantMemberSalesTargetService;
import com.aicode.saas.service.TenantOrgService;
import com.aicode.saas.service.TenantOpportunityCommandService;
import com.aicode.saas.service.TenantOpportunityForecastCommitService;
import com.aicode.saas.service.TenantOpportunityQueryService;
import com.aicode.saas.service.TenantProfileService;
import com.aicode.saas.service.TenantReportCenterService;
import com.aicode.saas.service.TenantReportExportAuditService;
import com.aicode.saas.service.TenantReportExportService;
import com.aicode.saas.service.TenantSalesWorkbenchQueryService;
import com.aicode.saas.service.TenantTagService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 租户控制器测试，验证租户后台入口逐步改为直接依赖独立租户领域服务。
 */
class TenantConsoleControllerTest {

    /**
     * 验证租户控制器不再声明旧控制台巨型门面依赖，生产装配必须只依赖租户领域服务和共享能力。
     */
    @Test
    void shouldNotDeclareLegacyConsoleQueryServiceDependencyInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("SaasConsoleQueryService"));
        assertFalse(source.contains("queryService"));
    }

    /**
     * 验证老板看板入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepBossDashboardLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantBossDashboardSummary("));
        assertFalse(source.contains("queryService.tenantBossDashboardMemberRanking("));
        assertFalse(source.contains("queryService.tenantBossDashboardConversionStats("));
        assertFalse(source.contains("queryService.tenantBossDashboardLossReasonStats("));
    }

    /**
     * 验证销售工作台入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepSalesWorkbenchLegacyFallbackInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantSalesWorkbench("));
    }

    /**
     * 验证跟进任务查询入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepFollowTaskLegacyFallbackInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantFollowTasks("));
    }

    /**
     * 验证租户资料、成员与 CRM 设置入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantProfileMemberAndCrmSettingsLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.ensureTenantActive("));
        assertFalse(source.contains("queryService.currentTenant("));
        assertFalse(source.contains("queryService.tenantDashboard("));
        assertFalse(source.contains("queryService.updateCurrentTenantProfile("));
        assertFalse(source.contains("queryService.tenantMembers("));
        assertFalse(source.contains("queryService.inviteTenantMember("));
        assertFalse(source.contains("queryService.updateTenantMemberStatus("));
        assertFalse(source.contains("queryService.updateTenantMemberRole("));
        assertFalse(source.contains("queryService.tenantCrmSettings("));
        assertFalse(source.contains("queryService.updateTenantCrmSettings("));
    }

    /**
     * 验证租户计费入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantBillingLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.plans("));
        assertFalse(source.contains("queryService.createTenantOrder("));
        assertFalse(source.contains("queryService.createTenantRenewalOrder("));
        assertFalse(source.contains("queryService.tenantBillingOrderDetail("));
        assertFalse(source.contains("queryService.markTenantOrderPaid("));
        assertFalse(source.contains("queryService.markTenantOrderFailed("));
    }

    /**
     * 验证线索基础查询入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantLeadQueryLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantLeads("));
        assertFalse(source.contains("queryService.tenantLeadsPage("));
    }

    /**
     * 验证线索导入导出和质量分析入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantLeadImportExportLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantLeadQualitySummary("));
        assertFalse(source.contains("queryService.tenantLeadDuplicates("));
        assertFalse(source.contains("queryService.tenantLeadOwnerLoads("));
        assertFalse(source.contains("queryService.exportTenantLeads("));
        assertFalse(source.contains("queryService.previewTenantLeadImport("));
        assertFalse(source.contains("queryService.importTenantLeads("));
    }

    /**
     * 验证线索命令、跟进、分配、合并和转化入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantLeadCommandAndWorkflowLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.createTenantLead("));
        assertFalse(source.contains("queryService.updateTenantLead("));
        assertFalse(source.contains("queryService.deleteTenantLead("));
        assertFalse(source.contains("queryService.tenantLeadFollowRecords("));
        assertFalse(source.contains("queryService.createTenantLeadFollowRecord("));
        assertFalse(source.contains("queryService.assignTenantLead("));
        assertFalse(source.contains("queryService.batchAssignTenantLeads("));
        assertFalse(source.contains("queryService.autoAssignTenantLeads("));
        assertFalse(source.contains("queryService.tenantLeadAssignmentHistory("));
        assertFalse(source.contains("queryService.mergeTenantLeads("));
        assertFalse(source.contains("queryService.convertTenantLead("));
    }

    /**
     * 验证客户基础命令和查询入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantCustomerCommandAndQueryLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.createTenantCustomer("));
        assertFalse(source.contains("queryService.updateTenantCustomer("));
        assertFalse(source.contains("queryService.deleteTenantCustomer("));
        assertFalse(source.contains("queryService.tenantCustomers("));
        assertFalse(source.contains("queryService.tenantCustomersPage("));
    }

    /**
     * 验证客户详情、时间线、重点客户和导入导出入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantCustomerDetailAndExportLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantCustomerDetail("));
        assertFalse(source.contains("queryService.tenantCustomerTimeline("));
        assertFalse(source.contains("queryService.tenantPriorityCustomers("));
        assertFalse(source.contains("queryService.exportTenantCustomers("));
        assertFalse(source.contains("queryService.importTenantCustomers("));
    }

    /**
     * 验证客户联系人与客户备注入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantCustomerContactAndNoteLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.createTenantCustomerContact("));
        assertFalse(source.contains("queryService.updateTenantCustomerContact("));
        assertFalse(source.contains("queryService.deleteTenantCustomerContact("));
        assertFalse(source.contains("queryService.tenantCustomerContacts("));
        assertFalse(source.contains("queryService.exportTenantCustomerContacts("));
        assertFalse(source.contains("queryService.importTenantCustomerContacts("));
        assertFalse(source.contains("queryService.createTenantCustomerNote("));
    }

    /**
     * 验证商机查询与命令入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantOpportunityLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.tenantOpportunities("));
        assertFalse(source.contains("queryService.createTenantOpportunity("));
        assertFalse(source.contains("queryService.updateTenantOpportunityStage("));
        assertFalse(source.contains("queryService.updateTenantOpportunity("));
    }

    /**
     * 验证跟进任务命令、销售目标和自动化日志入口不再保留旧控制台巨型门面的兼容回退路径。
     */
    @Test
    void shouldNotKeepTenantFollowTaskTargetAndAutomationLegacyFallbacksInTenantController() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("queryService.createTenantFollowTask("));
        assertFalse(source.contains("queryService.completeTenantFollowTask("));
        assertFalse(source.contains("queryService.postponeTenantFollowTask("));
        assertFalse(source.contains("queryService.closeTenantFollowTask("));
        assertFalse(source.contains("queryService.reopenTenantFollowTask("));
        assertFalse(source.contains("queryService.createPriorityCustomerFollowTasks("));
        assertFalse(source.contains("queryService.createStaleCustomerFollowTasks("));
        assertFalse(source.contains("queryService.tenantMemberSalesTargets("));
        assertFalse(source.contains("queryService.saveTenantMemberSalesTargets("));
        assertFalse(source.contains("queryService.tenantAutomationExecutionLogs("));
    }

    /**
     * 验证自动化规则写操作权限与前端菜单入口一致，避免用户能进入页面但保存时报权限错误。
     */
    @Test
    void shouldUseOpportunityPermissionForAutomationRuleMutations() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/api/TenantConsoleController.java")),
                StandardCharsets.UTF_8);

        assertTrue(Pattern.compile("createAutomationRule\\([\\s\\S]*?requireTenantPermission\\(context,\\s*\"crm\\.opportunity\\.manage\"\\);[\\s\\S]*?tenantAutomationService\\.createTenantAutomationRule",
                        Pattern.CASE_INSENSITIVE)
                .matcher(source)
                .find());
        assertTrue(Pattern.compile("updateAutomationRuleStatus\\([\\s\\S]*?requireTenantPermission\\(context,\\s*\"crm\\.opportunity\\.manage\"\\);[\\s\\S]*?tenantAutomationService\\.updateTenantAutomationRuleStatus",
                        Pattern.CASE_INSENSITIVE)
                .matcher(source)
                .find());
    }

    /**
     * 验证 Campaign 管理入口直接调用 Campaign 服务，并由控制器保留租户状态和线索管理权限校验。
     */
    @Test
    void shouldManageCampaignsFromDedicatedService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCampaignService campaignService = mock(TenantCampaignService.class);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantCampaignService(campaignService);
        List<Map<String, Object>> campaigns = Collections.singletonList(map("campaignCode", "CAMP-001"));
        List<Map<String, Object>> options = Collections.singletonList(map("campaignName", "官网试用"));
        Map<String, Object> detail = map("id", 101L, "campaignCode", "CAMP-001");
        Map<String, Object> body = map("campaignCode", "CAMP-001", "campaignName", "官网试用");
        Map<String, Object> statusBody = map("status", "active");
        when(campaignService.campaigns(88L, 10L, "tenant_admin", "官网", "active", 20L,
                "官网表单", "web", null, null)).thenReturn(campaigns);
        when(campaignService.campaignOptions(88L, 10L, "tenant_admin", "官网")).thenReturn(options);
        when(campaignService.campaignDetail(88L, 10L, "tenant_admin", 101L)).thenReturn(detail);
        when(campaignService.createCampaign(88L, 10L, body)).thenReturn(detail);
        when(campaignService.updateCampaign(88L, 10L, 101L, body)).thenReturn(detail);
        when(campaignService.changeCampaignStatus(88L, 10L, 101L, "active")).thenReturn(detail);

        assertEquals(campaigns, controller.campaigns(tenantAuthentication(), "官网", "active", 20L,
                "官网表单", "web", null, null).getData());
        assertEquals(options, controller.campaignOptions(tenantAuthentication(), "官网").getData());
        assertEquals(detail, controller.campaignDetail(tenantAuthentication(), 101L).getData());
        assertEquals(detail, controller.createCampaign(tenantAuthentication(), body).getData());
        assertEquals(detail, controller.updateCampaign(tenantAuthentication(), 101L, body).getData());
        assertEquals(detail, controller.changeCampaignStatus(tenantAuthentication(), 101L, statusBody).getData());

        verify(tenantProfileService, times(6)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(3)).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(campaignService).campaigns(88L, 10L, "tenant_admin", "官网", "active", 20L,
                "官网表单", "web", null, null);
        verify(campaignService).campaignOptions(88L, 10L, "tenant_admin", "官网");
        verify(campaignService).campaignDetail(88L, 10L, "tenant_admin", 101L);
        verify(campaignService).createCampaign(88L, 10L, body);
        verify(campaignService).updateCampaign(88L, 10L, 101L, body);
        verify(campaignService).changeCampaignStatus(88L, 10L, 101L, "active");
    }

    /**
     * 验证公开表单管理入口直接调用公开表单服务，租户边界和权限校验仍保留在控制器层。
     */
    @Test
    void shouldManageLeadFormsFromDedicatedService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadFormService tenantLeadFormService = mock(TenantLeadFormService.class);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantLeadFormService(tenantLeadFormService);
        List<Map<String, Object>> forms = Collections.singletonList(map("formKey", "public-form"));
        Map<String, Object> body = map("defaultSource", "官网表单", "ownerStrategy", "load");
        Map<String, Object> created = map("formKey", "created-form");
        Map<String, Object> statusBody = map("status", "inactive");
        Map<String, Object> updated = map("formKey", "public-form", "status", "inactive");
        when(tenantLeadFormService.tenantLeadForms(88L)).thenReturn(forms);
        when(tenantLeadFormService.createTenantLeadForm(88L, body)).thenReturn(created);
        when(tenantLeadFormService.updateTenantLeadFormStatus(88L, 101L, statusBody)).thenReturn(updated);

        assertEquals(forms, controller.leadForms(tenantAuthentication()).getData());
        assertEquals(created, controller.createLeadForm(tenantAuthentication(), body).getData());
        assertEquals(updated, controller.updateLeadFormStatus(tenantAuthentication(), 101L, statusBody).getData());

        verify(tenantProfileService, times(3)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(3)).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantLeadFormService).tenantLeadForms(88L);
        verify(tenantLeadFormService).createTenantLeadForm(88L, body);
        verify(tenantLeadFormService).updateTenantLeadFormStatus(88L, 101L, statusBody);
    }

    /**
     * 验证当前租户摘要直接调用租户资料服务，租户状态守卫也不再经过旧控制台巨型门面。
     */
    @Test
    void shouldLoadCurrentTenantFromDedicatedProfileService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        Map<String, Object> currentTenant = map("tenantId", 88L, "name", "真实企业");
        when(tenantProfileService.currentTenant(88L)).thenReturn(currentTenant);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService);

        ApiResponse<Map<String, Object>> response = controller.current(tenantAuthentication());

        assertEquals(currentTenant, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantProfileService).currentTenant(88L);
    }

    /**
     * 验证租户订阅摘要入口直接调用租户资料服务，页面只读展示不进入账单支付链路。
     */
    @Test
    void shouldLoadCommercialSubscriptionSummaryFromDedicatedProfileService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        Map<String, Object> summary = map("tenantId", 88L, "planCode", "growth",
                "onlinePaymentSupported", false);
        when(tenantProfileService.commercialSubscriptionSummary(88L)).thenReturn(summary);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class),
                mock(SecurityUsers.class), tenantProfileService);

        ApiResponse<Map<String, Object>> response =
                controller.commercialSubscriptionSummary(tenantAuthentication());

        assertEquals(summary, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantProfileService).commercialSubscriptionSummary(88L);
    }

    /**
     * 验证租户看板直接调用租户资料服务，由领域服务负责套餐权益和摘要聚合。
     */
    @Test
    void shouldLoadDashboardFromDedicatedProfileService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        Map<String, Object> dashboard = map("tenantId", 88L, "customerUsage", 18);
        when(tenantProfileService.tenantDashboard(88L)).thenReturn(dashboard);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService);

        ApiResponse<Map<String, Object>> response = controller.dashboard(tenantAuthentication());

        assertEquals(dashboard, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantProfileService).tenantDashboard(88L);
    }

    /**
     * 验证维护当前企业资料直接调用租户资料服务，权限仍由控制器在进入命令前校验。
     */
    @Test
    void shouldUpdateCurrentTenantFromDedicatedProfileService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        Map<String, Object> body = map("name", "新企业");
        Map<String, Object> updated = map("tenantId", 88L, "name", "新企业");
        when(tenantProfileService.updateCurrentTenantProfile(88L, 10L, body)).thenReturn(updated);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);

        ApiResponse<Map<String, Object>> response = controller.updateCurrent(tenantAuthentication(), body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "tenant.profile.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantProfileService).updateCurrentTenantProfile(88L, 10L, body);
    }

    /**
     * 验证成员列表直接调用租户成员服务，成员数据不再经由旧控制台巨型门面转发。
     */
    @Test
    void shouldLoadMembersFromDedicatedMemberService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        List<Map<String, Object>> members = Collections.singletonList(map("memberId", 701L, "name", "销售一号"));
        when(tenantMemberService.tenantMembers(88L)).thenReturn(members);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService, tenantMemberService);

        ApiResponse<List<Map<String, Object>>> response = controller.members(tenantAuthentication());

        assertEquals(members, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantMemberService).tenantMembers(88L);
    }

    /**
     * 验证成员和部门选择器入口只传登录态上下文与筛选参数，不接收前端租户编号。
     */
    @Test
    void shouldExposeSelectableMemberAndDepartmentSourcesFromLoginTenant() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        TenantOrgService tenantOrgService = mock(TenantOrgService.class);
        List<Map<String, Object>> members = Collections.singletonList(map("userId", 11L, "label", "王销售"));
        List<Map<String, Object>> departments = Collections.singletonList(map("id", 30L, "label", "华东销售部"));
        when(tenantMemberService.selectableMembers(88L, 10L, "tenant_admin", map(
                "scope", "assignable",
                "departmentId", 30L,
                "keyword", "王",
                "limit", 20
        ))).thenReturn(members);
        when(tenantOrgService.selectableDepartments(88L, 10L, "tenant_admin", map(
                "keyword", "华东",
                "limit", 20
        ))).thenReturn(departments);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class),
                mock(SecurityUsers.class), tenantProfileService, tenantMemberService);
        controller.setTenantOrgService(tenantOrgService);

        ApiResponse<List<Map<String, Object>>> memberResponse = controller.selectableMembers(
                tenantAuthentication(), "assignable", 30L, "王", 20);
        ApiResponse<List<Map<String, Object>>> departmentResponse = controller.selectableDepartments(
                tenantAuthentication(), "华东", 20);

        assertEquals(members, memberResponse.getData());
        assertEquals(departments, departmentResponse.getData());
        verify(tenantProfileService, times(2)).ensureTenantActive(88L);
        verify(tenantMemberService).selectableMembers(88L, 10L, "tenant_admin", map(
                "scope", "assignable",
                "departmentId", 30L,
                "keyword", "王",
                "limit", 20
        ));
        verify(tenantOrgService).selectableDepartments(88L, 10L, "tenant_admin", map(
                "keyword", "华东",
                "limit", 20
        ));
    }

    /**
     * 验证 CRM 对象选择器入口只传登录态租户、当前用户和白名单筛选参数。
     */
    @Test
    void shouldExposeCrmSelectorOptionsFromLoginTenant() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCrmSelectorService selectorService = mock(TenantCrmSelectorService.class);
        List<Map<String, Object>> options = Collections.singletonList(map(
                "id", 501L,
                "label", "未来科技",
                "subtitle", "负责人：20",
                "objectType", "customer",
                "status", "active"
        ));
        when(selectorService.selectableOptions(88L, 10L, "tenant_admin", "customer", map(
                "keyword", "未来",
                "customerId", 501L,
                "ownerUserId", 20L,
                "status", "active",
                "limit", 30
        ))).thenReturn(options);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class),
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantCrmSelectorService(selectorService);

        ApiResponse<List<Map<String, Object>>> response = controller.crmSelectorOptions(
                tenantAuthentication(), "customer", "未来", 501L, 20L, "active", 30);

        assertEquals(options, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(selectorService).selectableOptions(88L, 10L, "tenant_admin", "customer", map(
                "keyword", "未来",
                "customerId", 501L,
                "ownerUserId", 20L,
                "status", "active",
                "limit", 30
        ));
    }

    /**
     * 验证导入中心直接调用导入模板和 CSV 预检服务，控制器层保留租户状态与导入权限校验。
     */
    @Test
    void shouldExposeImportCenterTemplateAndPreviewEndpointsFromDedicatedServices() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantImportTemplateService templateService = mock(TenantImportTemplateService.class);
        TenantImportExecutionService executionService = mock(TenantImportExecutionService.class);
        List<Map<String, Object>> templates = Collections.singletonList(map("objectType", "customer"));
        Map<String, Object> body = map("objectType", "customer", "content", "客户名称\n未来科技");
        Map<String, Object> preview = map("jobId", 77L, "status", "preview_passed",
                "statusLabel", "预检通过", "imported", false, "summary", map("totalRows", 1));
        when(templateService.templates(88L)).thenReturn(templates);
        when(executionService.previewImportCsv(88L, 10L, "tenant_admin", body)).thenReturn(preview);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantImportTemplateService(templateService);
        controller.setTenantImportExecutionService(executionService);

        ApiResponse<List<Map<String, Object>>> templateResponse = controller.importTemplates(tenantAuthentication());
        ApiResponse<Map<String, Object>> previewResponse = controller.previewImportCsv(tenantAuthentication(), body);

        assertEquals(templates, templateResponse.getData());
        assertEquals(preview, previewResponse.getData());
        verify(tenantProfileService, times(2)).ensureTenantActive(88L);
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.import.manage");
        verify(templateService).templates(88L);
        verify(executionService).previewImportCsv(88L, 10L, "tenant_admin", body);
    }

    /**
     * 验证正式导入执行入口只从登录态读取租户和操作者，并通过导入执行服务处理状态机。
     */
    @Test
    void shouldExecuteImportJobFromDedicatedExecutionService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantImportExecutionService executionService = mock(TenantImportExecutionService.class);
        Map<String, Object> body = map("objectType", "customer", "content", "客户名称\n未来科技");
        Map<String, Object> imported = map("jobId", 77L, "status", "import_success",
                "statusLabel", "导入成功", "summary", map("createdCount", 1));
        when(executionService.executeImport(88L, 10L, "tenant_admin", 77L, body)).thenReturn(imported);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantImportExecutionService(executionService);

        ApiResponse<Map<String, Object>> response = controller.executeImportJob(tenantAuthentication(), 77L, body);

        assertEquals(imported, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.import.manage");
        verify(executionService).executeImport(88L, 10L, "tenant_admin", 77L, body);
    }

    /**
     * 验证导入任务详情、回滚预览和回滚执行入口只从登录态读取上下文，并保留导入管理权限校验。
     */
    @Test
    void shouldExposeImportJobDetailRollbackPreviewAndRollbackExecutionFromDedicatedServices() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantImportJobDetailService detailService = mock(TenantImportJobDetailService.class);
        TenantImportRollbackService rollbackService = mock(TenantImportRollbackService.class);
        Map<String, Object> detail = map("jobId", 77L, "summary", map("createdCount", 1));
        Map<String, Object> rollbackPreview = map("jobId", 77L, "status", "rollback_preview",
                "rollbackableCount", 1, "blockedCount", 0);
        Map<String, Object> rollbackBody = map("confirmAction", "ROLLBACK_IMPORT_JOB",
                "confirmedPreview", rollbackPreview);
        Map<String, Object> rollbackExecuted = map("jobId", 77L, "status", "rolled_back",
                "rolledBackCount", 1);
        when(detailService.jobDetail(88L, 77L)).thenReturn(detail);
        when(rollbackService.previewRollback(88L, 10L, "tenant_admin", 77L)).thenReturn(rollbackPreview);
        when(rollbackService.rollbackJob(88L, 10L, "tenant_admin", 77L, rollbackBody)).thenReturn(rollbackExecuted);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantImportJobDetailService(detailService);
        controller.setTenantImportRollbackService(rollbackService);

        ApiResponse<Map<String, Object>> detailResponse = controller.importJobDetail(tenantAuthentication(), 77L);
        ApiResponse<Map<String, Object>> rollbackResponse = controller.previewImportRollback(tenantAuthentication(), 77L);
        ApiResponse<Map<String, Object>> rollbackExecuteResponse =
                controller.rollbackImportJob(tenantAuthentication(), 77L, rollbackBody);

        assertEquals(detail, detailResponse.getData());
        assertEquals(rollbackPreview, rollbackResponse.getData());
        assertEquals(rollbackExecuted, rollbackExecuteResponse.getData());
        verify(tenantProfileService, times(3)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(3)).requirePermission("tenant", "tenant_admin", "crm.import.manage");
        verify(detailService).jobDetail(88L, 77L);
        verify(rollbackService).previewRollback(88L, 10L, "tenant_admin", 77L);
        verify(rollbackService).rollbackJob(88L, 10L, "tenant_admin", 77L, rollbackBody);
    }

    /**
     * 验证导入质量任务生成、查询和状态更新都使用登录态租户及导入管理权限。
     */
    @Test
    void shouldManageImportQualityTasksWithinTenantPermission() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantImportQualityTaskService qualityTaskService = mock(TenantImportQualityTaskService.class);
        Map<String, Object> generated = map("jobId", 77L, "createdCount", 2);
        List<Map<String, Object>> tasks = Collections.singletonList(
                map("id", 9L, "issueType", "duplicate", "status", "pending"));
        Map<String, Object> resolved = map("id", 9L, "status", "resolved");
        when(qualityTaskService.generateTasks(88L, 10L, 77L)).thenReturn(generated);
        when(qualityTaskService.listTasks(88L, 77L, "pending", "duplicate")).thenReturn(tasks);
        when(qualityTaskService.updateStatus(88L, 10L, 9L, "resolved")).thenReturn(resolved);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantImportQualityTaskService(qualityTaskService);

        assertEquals(generated, controller.generateImportQualityTasks(tenantAuthentication(), 77L).getData());
        assertEquals(tasks, controller.importQualityTasks(
                tenantAuthentication(), 77L, "pending", "duplicate").getData());
        assertEquals(resolved, controller.updateImportQualityTaskStatus(
                tenantAuthentication(), 9L, map("status", "resolved")).getData());

        verify(tenantProfileService, times(3)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(3))
                .requirePermission("tenant", "tenant_admin", "crm.import.manage");
        verify(qualityTaskService).generateTasks(88L, 10L, 77L);
        verify(qualityTaskService).listTasks(88L, 77L, "pending", "duplicate");
        verify(qualityTaskService).updateStatus(88L, 10L, 9L, "resolved");
    }

    /**
     * 验证导入字段映射模板读取和保存都使用导入管理权限，避免导入中心入口与客户管理权限错配。
     */
    @Test
    void shouldGuardImportMappingTemplatesWithImportPermission() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantImportMappingTemplateService mappingTemplateService = mock(TenantImportMappingTemplateService.class);
        List<Map<String, Object>> templates = Collections.singletonList(map(
                "templateName", "客户映射", "fieldMapping", map("客户", "name")));
        Map<String, Object> body = map("objectType", "customer",
                "templateName", "客户映射", "fieldMapping", map("客户", "name"));
        Map<String, Object> saved = map("id", 1L, "objectType", "customer",
                "templateName", "客户映射", "fieldMapping", map("客户", "name"));
        when(mappingTemplateService.templates(88L, "customer")).thenReturn(templates);
        when(mappingTemplateService.saveTemplate(88L, 10L, body)).thenReturn(saved);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantImportMappingTemplateService(mappingTemplateService);

        ApiResponse<List<Map<String, Object>>> listResponse =
                controller.importMappingTemplates(tenantAuthentication(), "customer");
        ApiResponse<Map<String, Object>> saveResponse =
                controller.saveImportMappingTemplate(tenantAuthentication(), body);

        assertEquals(templates, listResponse.getData());
        assertEquals(saved, saveResponse.getData());
        verify(tenantProfileService, times(2)).ensureTenantActive(88L);
        verify(rbacPermissionService, times(2)).requirePermission("tenant", "tenant_admin", "crm.import.manage");
        verify(mappingTemplateService).templates(88L, "customer");
        verify(mappingTemplateService).saveTemplate(88L, 10L, body);
    }

    /**
     * 验证邀请成员直接调用租户成员服务，控制器仍负责在命令前断言成员管理权限。
     */
    @Test
    void shouldInviteMemberFromDedicatedMemberService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        Map<String, Object> body = map("email", "sales@example.com", "roleCode", "sales");
        Map<String, Object> invited = map("memberId", 702L, "email", "sales@example.com");
        when(tenantMemberService.inviteTenantMember(88L, 10L, body)).thenReturn(invited);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, tenantMemberService);

        ApiResponse<Map<String, Object>> response = controller.inviteMember(tenantAuthentication(), body);

        assertEquals(invited, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "member.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantMemberService).inviteTenantMember(88L, 10L, body);
    }

    /**
     * 验证调整成员状态直接调用租户成员服务，避免继续依赖旧控制台巨型门面。
     */
    @Test
    void shouldUpdateMemberStatusFromDedicatedMemberService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        Map<String, Object> body = map("status", "inactive");
        Map<String, Object> updated = map("memberId", 701L, "status", "inactive");
        when(tenantMemberService.updateTenantMemberStatus(88L, 10L, 701L, body)).thenReturn(updated);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, tenantMemberService);

        ApiResponse<Map<String, Object>> response = controller.updateMemberStatus(tenantAuthentication(), 701L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "member.status");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantMemberService).updateTenantMemberStatus(88L, 10L, 701L, body);
    }

    /**
     * 验证调整成员角色直接调用租户成员服务，权限校验保留在控制器入口。
     */
    @Test
    void shouldUpdateMemberRoleFromDedicatedMemberService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        Map<String, Object> body = map("roleCode", "sales_manager");
        Map<String, Object> updated = map("memberId", 701L, "roleCode", "sales_manager");
        when(tenantMemberService.updateTenantMemberRole(88L, 10L, 701L, body)).thenReturn(updated);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, tenantMemberService);

        ApiResponse<Map<String, Object>> response = controller.updateMemberRole(tenantAuthentication(), 701L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "member.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(tenantMemberService).updateTenantMemberRole(88L, 10L, 701L, body);
    }

    /**
     * 验证 CRM 设置读取直接调用租户 CRM 设置服务，配置页不再经过旧控制台巨型门面。
     */
    @Test
    void shouldLoadCrmSettingsFromDedicatedCrmSettingsService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        TenantCrmSettingsService crmSettingsService = mock(TenantCrmSettingsService.class);
        Map<String, Object> settings = map("tenantId", 88L, "staleCustomerDays", 30);
        when(crmSettingsService.tenantCrmSettings(88L)).thenReturn(settings);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService,
                tenantMemberService, crmSettingsService);

        ApiResponse<Map<String, Object>> response = controller.crmSettings(tenantAuthentication());

        assertEquals(settings, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(crmSettingsService).tenantCrmSettings(88L);
    }

    /**
     * 验证 CRM 设置保存直接调用租户 CRM 设置服务，权限断言仍保留在控制器入口。
     */
    @Test
    void shouldUpdateCrmSettingsFromDedicatedCrmSettingsService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberService tenantMemberService = mock(TenantMemberService.class);
        TenantCrmSettingsService crmSettingsService = mock(TenantCrmSettingsService.class);
        Map<String, Object> body = map("staleCustomerDays", 45);
        Map<String, Object> updated = map("tenantId", 88L, "staleCustomerDays", 45);
        when(crmSettingsService.updateTenantCrmSettings(88L, 10L, body)).thenReturn(updated);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, tenantMemberService, crmSettingsService);

        ApiResponse<Map<String, Object>> response = controller.updateCrmSettings(tenantAuthentication(), body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(crmSettingsService).updateTenantCrmSettings(88L, 10L, body);
    }

    /**
     * 验证租户可购买套餐列表直接复用平台套餐查询服务，套餐展示不再经过旧控制台巨型门面。
     */
    @Test
    void shouldLoadBillingPlansFromDedicatedPlanQueryService() {
        PlatformPlanQueryService planQueryService = mock(PlatformPlanQueryService.class);
        List<Map<String, Object>> plans = Collections.singletonList(map("code", "professional", "name", "专业版"));
        when(planQueryService.plans()).thenReturn(plans);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), mock(TenantProfileService.class),
                mock(TenantMemberService.class), mock(TenantCrmSettingsService.class), planQueryService,
                mock(TenantBillingService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.plans();

        assertEquals(plans, response.getData());
        verify(planQueryService).plans();
    }

    /**
     * 验证租户创建套餐订单直接调用租户计费服务，金额和套餐校验由计费领域负责。
     */
    @Test
    void shouldCreateBillingOrderFromDedicatedBillingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBillingService billingService = mock(TenantBillingService.class);
        Map<String, Object> body = map("planCode", "professional");
        Map<String, Object> order = map("orderNo", "SO-001", "planCode", "professional");
        when(billingService.createTenantOrder(88L, body)).thenReturn(order);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, mock(TenantMemberService.class),
                mock(TenantCrmSettingsService.class), mock(PlatformPlanQueryService.class), billingService);

        ApiResponse<Map<String, Object>> response = controller.createOrder(tenantAuthentication(), body);

        assertEquals(order, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "billing.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(billingService).createTenantOrder(88L, body);
    }

    /**
     * 验证租户续费订单直接调用租户计费服务，当前订阅识别集中在计费领域维护。
     */
    @Test
    void shouldCreateRenewalOrderFromDedicatedBillingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBillingService billingService = mock(TenantBillingService.class);
        Map<String, Object> body = map("channel", "manual");
        Map<String, Object> order = map("orderNo", "SO-RENEW-001", "orderType", "renewal");
        when(billingService.createTenantRenewalOrder(88L, body)).thenReturn(order);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, mock(TenantMemberService.class),
                mock(TenantCrmSettingsService.class), mock(PlatformPlanQueryService.class), billingService);

        ApiResponse<Map<String, Object>> response = controller.createRenewalOrder(tenantAuthentication(), body);

        assertEquals(order, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "billing.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(billingService).createTenantRenewalOrder(88L, body);
    }

    /**
     * 验证租户订单详情直接调用租户计费服务，订单号必须在计费领域内按租户限定查询。
     */
    @Test
    void shouldLoadBillingOrderDetailFromDedicatedBillingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBillingService billingService = mock(TenantBillingService.class);
        Map<String, Object> order = map("orderNo", "SO-001", "status", "pending");
        when(billingService.tenantBillingOrderDetail(88L, "SO-001")).thenReturn(order);
        TenantConsoleController controller = new TenantConsoleController(rbacPermissionService,
                mock(SecurityUsers.class), tenantProfileService, mock(TenantMemberService.class),
                mock(TenantCrmSettingsService.class), mock(PlatformPlanQueryService.class), billingService);

        ApiResponse<Map<String, Object>> response = controller.billingOrderDetail(tenantAuthentication(), "SO-001");

        assertEquals(order, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "billing.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(billingService).tenantBillingOrderDetail(88L, "SO-001");
    }

    /**
     * 验证线索列表直接调用租户线索服务，普通成员的数据权限参数仍来自服务端登录态。
     */
    @Test
    void shouldLoadLeadsFromDedicatedLeadService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadService leadService = mock(TenantLeadService.class);
        List<Map<String, Object>> leads = Collections.singletonList(map("id", 301L, "name", "海风制造"));
        when(leadService.tenantLeads(88L, "海风", 10L, "tenant_admin")).thenReturn(leads);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService,
                mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                leadService, mock(TenantLeadOwnerLoadService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.leads(tenantAuthentication(), "海风");

        assertEquals(leads, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(leadService).tenantLeads(88L, "海风", 10L, "tenant_admin");
    }

    /**
     * 验证线索分页直接调用租户线索服务，筛选条件和分页参数保持由领域服务处理。
     */
    @Test
    void shouldLoadLeadsPageFromDedicatedLeadService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadService leadService = mock(TenantLeadService.class);
        Map<String, Object> page = map("records", Collections.emptyList(), "total", 0L);
        when(leadService.tenantLeadsPage(88L, "官网", "following", "展会", 10L,
                "mine", "overdue", "2026-05-01", "2026-05-28", 2L, 20L, 10L, "tenant_admin"))
                .thenReturn(page);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService,
                mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                leadService, mock(TenantLeadOwnerLoadService.class));

        ApiResponse<Map<String, Object>> response = controller.leadsPage(tenantAuthentication(), "官网",
                "following", "展会", 10L, "mine", "overdue", "2026-05-01", "2026-05-28", 2L, 20L);

        assertEquals(page, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(leadService).tenantLeadsPage(88L, "官网", "following", "展会", 10L,
                "mine", "overdue", "2026-05-01", "2026-05-28", 2L, 20L, 10L, "tenant_admin");
    }

    /**
     * 验证线索质量摘要直接调用租户线索服务，重复和来源统计不再经过旧门面。
     */
    @Test
    void shouldLoadLeadQualitySummaryFromDedicatedLeadService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadService leadService = mock(TenantLeadService.class);
        Map<String, Object> summary = map("totalCount", 3);
        when(leadService.tenantLeadQualitySummary(88L, 10L, "tenant_admin")).thenReturn(summary);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService,
                mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                leadService, mock(TenantLeadOwnerLoadService.class));

        ApiResponse<Map<String, Object>> response = controller.leadQualitySummary(tenantAuthentication());

        assertEquals(summary, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(leadService).tenantLeadQualitySummary(88L, 10L, "tenant_admin");
    }

    /**
     * 验证重复线索检测直接调用租户线索服务，数据权限范围由领域服务统一处理。
     */
    @Test
    void shouldLoadLeadDuplicatesFromDedicatedLeadService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadService leadService = mock(TenantLeadService.class);
        Map<String, Object> duplicates = map("duplicateGroups", Collections.emptyList());
        when(leadService.tenantLeadDuplicates(88L, 10L, "tenant_admin", null)).thenReturn(duplicates);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService,
                mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                leadService, mock(TenantLeadOwnerLoadService.class));

        ApiResponse<Map<String, Object>> response = controller.leadDuplicates(tenantAuthentication());

        assertEquals(duplicates, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(leadService).tenantLeadDuplicates(88L, 10L, "tenant_admin", null);
    }

    /**
     * 验证线索负责人负载直接调用负责人负载服务，分配容量统计不再经过旧门面。
     */
    @Test
    void shouldLoadLeadOwnerLoadsFromDedicatedOwnerLoadService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadOwnerLoadService ownerLoadService = mock(TenantLeadOwnerLoadService.class);
        Map<String, Object> loads = map("assignedCount", 2L, "unassignedCount", 1L);
        when(ownerLoadService.tenantLeadOwnerLoads(88L)).thenReturn(loads);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class), mock(SecurityUsers.class), tenantProfileService,
                mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), ownerLoadService);

        ApiResponse<Map<String, Object>> response = controller.leadOwnerLoads(tenantAuthentication());

        assertEquals(loads, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(ownerLoadService).tenantLeadOwnerLoads(88L);
    }

    /**
     * 验证标签绑定接口拒绝非数组 tagIds，避免控制器强转异常穿透成 500。
     */
    @Test
    void shouldRejectInvalidTagIdsBeforeBindingTags() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantTagService tenantTagService = mock(TenantTagService.class);
        TenantConsoleController controller = new TenantConsoleController(mock(RbacPermissionService.class),
                mock(SecurityUsers.class), tenantProfileService);
        controller.setTenantTagService(tenantTagService);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> controller.bindObjectTags(tenantAuthentication(),
                        map("objectType", "customer", "objectId", 501L, "tagIds", "all")));

        assertEquals("标签编号必须是数组", exception.getMessage());
        verify(tenantProfileService).ensureTenantActive(88L);
        verifyNoInteractions(tenantTagService);
    }

    /**
     * 验证线索导出直接调用租户线索导入导出服务，权限仍由控制器在入口统一校验。
     */
    @Test
    void shouldExportLeadsFromDedicatedImportExportService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadImportExportService importExportService = mock(TenantLeadImportExportService.class);
        Map<String, Object> exported = map("filename", "leads-88.csv", "count", 2);
        when(importExportService.exportTenantLeads(88L, 10L, "tenant_admin")).thenReturn(exported);
        TenantConsoleController controller = tenantLeadImportExportController(rbacPermissionService,
                tenantProfileService, importExportService);

        ApiResponse<Map<String, Object>> response = controller.exportLeads(tenantAuthentication());

        assertEquals(exported, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "customer.export");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(importExportService).exportTenantLeads(88L, 10L, "tenant_admin");
    }

    /**
     * 验证线索导入预览直接调用租户线索导入导出服务，预览解析不再经由旧控制台巨型门面。
     */
    @Test
    void shouldPreviewLeadImportFromDedicatedImportExportService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadImportExportService importExportService = mock(TenantLeadImportExportService.class);
        Map<String, Object> body = map("content", "线索名称,来源\n海风制造,官网");
        Map<String, Object> preview = map("previewCount", 1, "imported", false);
        when(importExportService.previewTenantLeadImport(88L, 10L, body)).thenReturn(preview);
        TenantConsoleController controller = tenantLeadImportExportController(rbacPermissionService,
                tenantProfileService, importExportService);

        ApiResponse<Map<String, Object>> response = controller.previewLeadImport(tenantAuthentication(), body);

        assertEquals(preview, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(importExportService).previewTenantLeadImport(88L, 10L, body);
    }

    /**
     * 验证线索正式导入直接调用租户线索导入导出服务，容量校验和审计由导入导出领域承载。
     */
    @Test
    void shouldImportLeadsFromDedicatedImportExportService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadImportExportService importExportService = mock(TenantLeadImportExportService.class);
        Map<String, Object> body = map("content", "线索名称,来源\n海风制造,官网");
        Map<String, Object> imported = map("count", 1);
        when(importExportService.importTenantLeads(88L, 10L, body)).thenReturn(imported);
        TenantConsoleController controller = tenantLeadImportExportController(rbacPermissionService,
                tenantProfileService, importExportService);

        ApiResponse<Map<String, Object>> response = controller.importLeads(tenantAuthentication(), body);

        assertEquals(imported, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(importExportService).importTenantLeads(88L, 10L, body);
    }

    /**
     * 验证新增线索直接调用租户线索命令服务，控制器只负责权限和登录态租户边界。
     */
    @Test
    void shouldCreateLeadFromDedicatedCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadCommandService commandService = mock(TenantLeadCommandService.class);
        Map<String, Object> body = map("name", "海风制造", "source", "官网");
        Map<String, Object> created = map("id", 301L, "name", "海风制造");
        when(commandService.createTenantLead(88L, 10L, body)).thenReturn(created);
        TenantConsoleController controller = tenantLeadCommandController(rbacPermissionService,
                tenantProfileService, commandService);

        ApiResponse<Map<String, Object>> response = controller.createLead(tenantAuthentication(), body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).createTenantLead(88L, 10L, body);
    }

    /**
     * 验证编辑线索直接调用租户线索命令服务，租户与操作者仍全部来自服务端上下文。
     */
    @Test
    void shouldUpdateLeadFromDedicatedCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadCommandService commandService = mock(TenantLeadCommandService.class);
        Map<String, Object> body = map("name", "海风制造华东");
        Map<String, Object> updated = map("id", 301L, "name", "海风制造华东");
        when(commandService.updateTenantLead(88L, 10L, 301L, body)).thenReturn(updated);
        TenantConsoleController controller = tenantLeadCommandController(rbacPermissionService,
                tenantProfileService, commandService);

        ApiResponse<Map<String, Object>> response = controller.updateLead(tenantAuthentication(), 301L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).updateTenantLead(88L, 10L, 301L, body);
    }

    /**
     * 验证删除线索直接调用租户线索命令服务，由领域服务负责未转化保护和租户限定删除。
     */
    @Test
    void shouldDeleteLeadFromDedicatedCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadCommandService commandService = mock(TenantLeadCommandService.class);
        Map<String, Object> deleted = map("deleted", true, "id", 301L);
        when(commandService.deleteTenantLead(88L, 10L, 301L)).thenReturn(deleted);
        TenantConsoleController controller = tenantLeadCommandController(rbacPermissionService,
                tenantProfileService, commandService);

        ApiResponse<Map<String, Object>> response = controller.deleteLead(tenantAuthentication(), 301L);

        assertEquals(deleted, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).deleteTenantLead(88L, 10L, 301L);
    }

    /**
     * 验证线索跟进记录查询直接调用租户线索跟进服务，角色数据范围仍来自服务端登录态。
     */
    @Test
    void shouldLoadLeadFollowRecordsFromDedicatedFollowService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadFollowService followService = mock(TenantLeadFollowService.class);
        List<Map<String, Object>> records = Collections.singletonList(map("id", 901L, "content", "已电话沟通"));
        when(followService.tenantLeadFollowRecords(88L, 301L, 10L, "tenant_admin")).thenReturn(records);
        TenantConsoleController controller = tenantLeadFollowController(mock(RbacPermissionService.class), tenantProfileService, followService);

        ApiResponse<List<Map<String, Object>>> response = controller.leadFollowRecords(tenantAuthentication(), 301L);

        assertEquals(records, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(followService).tenantLeadFollowRecords(88L, 301L, 10L, "tenant_admin");
    }

    /**
     * 验证新增线索跟进记录直接调用租户线索跟进服务，后续待办派生逻辑不再经由旧门面。
     */
    @Test
    void shouldCreateLeadFollowRecordFromDedicatedFollowService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadFollowService followService = mock(TenantLeadFollowService.class);
        Map<String, Object> body = map("followType", "phone", "content", "已电话沟通");
        Map<String, Object> created = map("id", 901L, "content", "已电话沟通");
        when(followService.createTenantLeadFollowRecord(88L, 10L, 301L, body)).thenReturn(created);
        TenantConsoleController controller = tenantLeadFollowController(rbacPermissionService,
                tenantProfileService, followService);

        ApiResponse<Map<String, Object>> response = controller.createLeadFollowRecord(tenantAuthentication(), 301L, body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(followService).createTenantLeadFollowRecord(88L, 10L, 301L, body);
    }

    /**
     * 验证单条线索分配直接调用租户线索分配服务，负责人归属校验留在领域服务内完成。
     */
    @Test
    void shouldAssignLeadFromDedicatedAssignmentService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadAssignmentService assignmentService = mock(TenantLeadAssignmentService.class);
        Map<String, Object> body = map("ownerUserId", 20L);
        Map<String, Object> assigned = map("id", 301L, "ownerUserId", 20L);
        when(assignmentService.assignTenantLead(88L, 10L, 301L, body)).thenReturn(assigned);
        TenantConsoleController controller = tenantLeadAssignmentController(rbacPermissionService,
                tenantProfileService, assignmentService);

        ApiResponse<Map<String, Object>> response = controller.assignLead(tenantAuthentication(), 301L, body);

        assertEquals(assigned, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.assignment.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(assignmentService).assignTenantLead(88L, 10L, 301L, body);
    }

    /**
     * 验证批量线索分配直接调用租户线索分配服务，批量范围不再经由旧控制台巨型门面。
     */
    @Test
    void shouldBatchAssignLeadsFromDedicatedAssignmentService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadAssignmentService assignmentService = mock(TenantLeadAssignmentService.class);
        Map<String, Object> body = map("ownerUserId", 20L, "leadIds", Collections.singletonList(301L));
        Map<String, Object> assigned = map("assignedCount", 1);
        when(assignmentService.batchAssignTenantLeads(88L, 10L, body)).thenReturn(assigned);
        TenantConsoleController controller = tenantLeadAssignmentController(rbacPermissionService,
                tenantProfileService, assignmentService);

        ApiResponse<Map<String, Object>> response = controller.batchAssignLeads(tenantAuthentication(), body);

        assertEquals(assigned, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.assignment.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(assignmentService).batchAssignTenantLeads(88L, 10L, body);
    }

    /**
     * 验证自动分配线索直接调用租户线索分配服务，负载计算不再由旧门面承载。
     */
    @Test
    void shouldAutoAssignLeadsFromDedicatedAssignmentService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadAssignmentService assignmentService = mock(TenantLeadAssignmentService.class);
        Map<String, Object> body = map("leadIds", Collections.singletonList(301L));
        Map<String, Object> assigned = map("assignedCount", 1);
        when(assignmentService.autoAssignTenantLeads(88L, 10L, body)).thenReturn(assigned);
        TenantConsoleController controller = tenantLeadAssignmentController(rbacPermissionService,
                tenantProfileService, assignmentService);

        ApiResponse<Map<String, Object>> response = controller.autoAssignLeads(tenantAuthentication(), body);

        assertEquals(assigned, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.assignment.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(assignmentService).autoAssignTenantLeads(88L, 10L, body);
    }

    /**
     * 验证线索负责人变更历史直接调用租户线索分配服务，读取范围由当前角色上下文收敛。
     */
    @Test
    void shouldLoadLeadAssignmentHistoryFromDedicatedAssignmentService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadAssignmentService assignmentService = mock(TenantLeadAssignmentService.class);
        List<Map<String, Object>> histories = Collections.singletonList(map("id", 801L, "toOwnerUserId", 20L));
        when(assignmentService.tenantLeadAssignmentHistory(88L, 301L, 10L, "tenant_admin")).thenReturn(histories);
        TenantConsoleController controller = tenantLeadAssignmentController(mock(RbacPermissionService.class), tenantProfileService, assignmentService);

        ApiResponse<List<Map<String, Object>>> response = controller.leadAssignmentHistory(tenantAuthentication(), 301L);

        assertEquals(histories, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(assignmentService).tenantLeadAssignmentHistory(88L, 301L, 10L, "tenant_admin");
    }

    /**
     * 验证重复线索合并直接调用租户线索合并服务，主从线索归并规则不再经由旧门面承载。
     */
    @Test
    void shouldMergeLeadsFromDedicatedMergeService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadMergeService mergeService = mock(TenantLeadMergeService.class);
        Map<String, Object> body = map("masterLeadId", 301L, "mergedLeadIds", Collections.singletonList(302L));
        Map<String, Object> merged = map("masterLeadId", 301L, "mergedCount", 1);
        when(mergeService.mergeTenantLeads(88L, 10L, "tenant_admin", body)).thenReturn(merged);
        TenantConsoleController controller = tenantLeadMergeConvertController(rbacPermissionService,
                tenantProfileService, mergeService, mock(TenantLeadConvertService.class));

        ApiResponse<Map<String, Object>> response = controller.mergeLeads(tenantAuthentication(), body);

        assertEquals(merged, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(mergeService).mergeTenantLeads(88L, 10L, "tenant_admin", body);
    }

    /**
     * 验证线索转化客户直接调用租户线索转化服务，客户创建和线索状态变更集中在转化领域。
     */
    @Test
    void shouldConvertLeadFromDedicatedConvertService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantLeadConvertService convertService = mock(TenantLeadConvertService.class);
        Map<String, Object> body = map("customerName", "海风制造");
        Map<String, Object> converted = map("leadId", 301L, "customerId", 501L);
        when(convertService.convertTenantLead(88L, 10L, 301L, body)).thenReturn(converted);
        TenantConsoleController controller = tenantLeadMergeConvertController(rbacPermissionService,
                tenantProfileService, mock(TenantLeadMergeService.class), convertService);

        ApiResponse<Map<String, Object>> response = controller.convertLead(tenantAuthentication(), 301L, body);

        assertEquals(converted, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.lead.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(convertService).convertTenantLead(88L, 10L, 301L, body);
    }

    /**
     * 验证直接新增客户调用租户客户命令服务，客户容量和负责人归属由客户领域负责。
     */
    @Test
    void shouldCreateCustomerFromDedicatedCustomerCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerCommandService commandService = mock(TenantCustomerCommandService.class);
        Map<String, Object> body = map("name", "海风制造", "ownerUserId", 20L);
        Map<String, Object> created = map("id", 501L, "name", "海风制造");
        when(commandService.createTenantCustomer(88L, 10L, body)).thenReturn(created);
        TenantConsoleController controller = tenantCustomerCommandController(rbacPermissionService,
                tenantProfileService, commandService);

        ApiResponse<Map<String, Object>> response = controller.createCustomer(tenantAuthentication(), body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).createTenantCustomer(88L, 10L, body);
    }

    /**
     * 验证编辑客户基础资料调用租户客户命令服务，负责人和评分历史由客户领域维护。
     */
    @Test
    void shouldUpdateCustomerFromDedicatedCustomerCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerCommandService commandService = mock(TenantCustomerCommandService.class);
        Map<String, Object> body = map("name", "海风制造华东", "ownerUserId", 20L);
        Map<String, Object> updated = map("id", 501L, "name", "海风制造华东");
        when(commandService.updateTenantCustomer(88L, 10L, 501L, body)).thenReturn(updated);
        TenantConsoleController controller = tenantCustomerCommandController(rbacPermissionService,
                tenantProfileService, commandService);

        ApiResponse<Map<String, Object>> response = controller.updateCustomer(tenantAuthentication(), 501L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).updateTenantCustomer(88L, 10L, 501L, body);
    }

    /**
     * 验证删除直接新增客户调用租户客户命令服务，来源线索保护不再经由旧门面承载。
     */
    @Test
    void shouldDeleteCustomerFromDedicatedCustomerCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerCommandService commandService = mock(TenantCustomerCommandService.class);
        Map<String, Object> deleted = map("customerId", 501L, "deleted", true);
        when(commandService.deleteTenantCustomer(88L, 10L, 501L)).thenReturn(deleted);
        TenantConsoleController controller = tenantCustomerCommandController(rbacPermissionService,
                tenantProfileService, commandService);

        ApiResponse<Map<String, Object>> response = controller.deleteCustomer(tenantAuthentication(), 501L);

        assertEquals(deleted, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "customer.delete");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).deleteTenantCustomer(88L, 10L, 501L);
    }

    /**
     * 验证客户列表直接调用客户查询服务，列表读路径不再经由旧控制台巨型门面。
     */
    @Test
    void shouldLoadCustomersFromDedicatedCustomerQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        List<Map<String, Object>> customers = Collections.singletonList(map("id", 501L, "name", "未来客户"));
        when(customerQueryService.tenantCustomers(88L, "未来", 10L, "tenant_admin")).thenReturn(customers);
        TenantConsoleController controller = tenantCustomerQueryController(mock(RbacPermissionService.class), tenantProfileService, customerQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.customers(tenantAuthentication(), "未来");

        assertEquals(customers, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).tenantCustomers(88L, "未来", 10L, "tenant_admin");
    }

    /**
     * 验证客户分页直接调用客户查询服务，分页和优先级筛选不再由旧门面承载。
     */
    @Test
    void shouldPageCustomersFromDedicatedCustomerQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        Map<String, Object> page = map("total", 1L, "records", Collections.singletonList(map("id", 501L)));
        when(customerQueryService.tenantCustomersPage(88L, "未来", "vip", 2L, 20L, 10L, "tenant_admin"))
                .thenReturn(page);
        TenantConsoleController controller = tenantCustomerQueryController(mock(RbacPermissionService.class), tenantProfileService, customerQueryService);

        ApiResponse<Map<String, Object>> response = controller.customersPage(tenantAuthentication(), "未来", "vip",
                2L, 20L);

        assertEquals(page, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).tenantCustomersPage(88L, "未来", "vip", 2L, 20L, 10L, "tenant_admin");
    }

    /**
     * 验证客户详情直接调用客户查询服务，详情读权限由客户查询领域统一收敛。
     */
    @Test
    void shouldLoadCustomerDetailFromDedicatedCustomerQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        Map<String, Object> customer = map("id", 501L, "name", "未来客户");
        when(customerQueryService.tenantCustomerDetail(88L, 501L, 10L, "tenant_admin")).thenReturn(customer);
        TenantConsoleController controller = tenantCustomerQueryController(mock(RbacPermissionService.class), tenantProfileService, customerQueryService);

        ApiResponse<Map<String, Object>> response = controller.customerDetail(tenantAuthentication(), 501L);

        assertEquals(customer, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).tenantCustomerDetail(88L, 501L, 10L, "tenant_admin");
    }

    /**
     * 验证客户时间线直接调用客户查询服务，时间线聚合不再经由旧控制台巨型门面。
     */
    @Test
    void shouldLoadCustomerTimelineFromDedicatedCustomerQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        List<Map<String, Object>> timeline = Collections.singletonList(map("type", "customer_created"));
        when(customerQueryService.tenantCustomerTimeline(88L, 501L, 10L, "tenant_admin")).thenReturn(timeline);
        TenantConsoleController controller = tenantCustomerQueryController(mock(RbacPermissionService.class), tenantProfileService, customerQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.customerTimeline(tenantAuthentication(), 501L);

        assertEquals(timeline, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).tenantCustomerTimeline(88L, 501L, 10L, "tenant_admin");
    }

    /**
     * 验证重点客户视图直接调用客户查询服务，客户读模型不再经由旧控制台巨型门面。
     */
    @Test
    void shouldLoadPriorityCustomersFromDedicatedCustomerQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        List<Map<String, Object>> customers = Collections.singletonList(map("id", 501L, "priority", "vip"));
        when(customerQueryService.tenantPriorityCustomers(88L, 10L, "tenant_admin")).thenReturn(customers);
        TenantConsoleController controller = tenantCustomerQueryController(mock(RbacPermissionService.class), tenantProfileService, customerQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.priorityCustomers(tenantAuthentication());

        assertEquals(customers, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).tenantPriorityCustomers(88L, 10L, "tenant_admin");
    }

    /**
     * 验证客户导出直接调用客户查询服务，导出权限仍在控制器入口统一校验。
     */
    @Test
    void shouldExportCustomersFromDedicatedCustomerQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        Map<String, Object> exported = map("filename", "customers-88.csv", "count", 1);
        when(customerQueryService.exportTenantCustomers(88L, 10L, "tenant_admin")).thenReturn(exported);
        TenantConsoleController controller = tenantCustomerQueryController(rbacPermissionService,
                tenantProfileService, customerQueryService);

        ApiResponse<Map<String, Object>> response = controller.exportCustomers(tenantAuthentication());

        assertEquals(exported, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "customer.export");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).exportTenantCustomers(88L, 10L, "tenant_admin");
    }

    /**
     * 验证客户导入直接调用客户查询服务，导入内容由客户领域按服务端租户写入。
     */
    @Test
    void shouldImportCustomersFromDedicatedCustomerQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerQueryService customerQueryService = mock(TenantCustomerQueryService.class);
        Map<String, Object> body = map("content", "name,contactName\n未来客户,陈总\n");
        Map<String, Object> imported = map("tenantId", 88L, "count", 1);
        when(customerQueryService.importTenantCustomers(88L, 10L, body)).thenReturn(imported);
        TenantConsoleController controller = tenantCustomerQueryController(rbacPermissionService,
                tenantProfileService, customerQueryService);

        ApiResponse<Map<String, Object>> response = controller.importCustomers(tenantAuthentication(), body);

        assertEquals(imported, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(customerQueryService).importTenantCustomers(88L, 10L, body);
    }

    /**
     * 验证新增客户联系人直接调用联系人命令服务，客户归属和联系人字段校验下沉到客户领域。
     */
    @Test
    void shouldCreateCustomerContactFromDedicatedContactCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerContactCommandService contactCommandService = mock(TenantCustomerContactCommandService.class);
        Map<String, Object> body = map("name", "王经理", "phone", "13800138000");
        Map<String, Object> created = map("id", 601L, "name", "王经理");
        when(contactCommandService.createTenantCustomerContact(88L, 10L, "tenant_admin", 501L, body))
                .thenReturn(created);
        TenantConsoleController controller = tenantCustomerContactCommandController(rbacPermissionService,
                tenantProfileService, contactCommandService);

        ApiResponse<Map<String, Object>> response = controller.createCustomerContact(tenantAuthentication(), 501L, body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "contact.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(contactCommandService).createTenantCustomerContact(88L, 10L, "tenant_admin", 501L, body);
    }

    /**
     * 验证编辑客户联系人直接调用联系人命令服务，避免写路径继续依赖旧控制台门面。
     */
    @Test
    void shouldUpdateCustomerContactFromDedicatedContactCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerContactCommandService contactCommandService = mock(TenantCustomerContactCommandService.class);
        Map<String, Object> body = map("name", "王经理", "email", "wang@example.com");
        Map<String, Object> updated = map("id", 601L, "email", "wang@example.com");
        when(contactCommandService.updateTenantCustomerContact(88L, 10L, "tenant_admin", 501L, 601L, body))
                .thenReturn(updated);
        TenantConsoleController controller = tenantCustomerContactCommandController(rbacPermissionService,
                tenantProfileService, contactCommandService);

        ApiResponse<Map<String, Object>> response = controller.updateCustomerContact(tenantAuthentication(), 501L,
                601L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "contact.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(contactCommandService).updateTenantCustomerContact(88L, 10L, "tenant_admin", 501L, 601L, body);
    }

    /**
     * 验证删除客户联系人直接调用联系人命令服务，删除范围仍由登录态租户和客户编号共同限定。
     */
    @Test
    void shouldDeleteCustomerContactFromDedicatedContactCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerContactCommandService contactCommandService = mock(TenantCustomerContactCommandService.class);
        Map<String, Object> deleted = map("contactId", 601L, "deleted", true);
        when(contactCommandService.deleteTenantCustomerContact(88L, 10L, "tenant_admin", 501L, 601L))
                .thenReturn(deleted);
        TenantConsoleController controller = tenantCustomerContactCommandController(rbacPermissionService,
                tenantProfileService, contactCommandService);

        ApiResponse<Map<String, Object>> response = controller.deleteCustomerContact(tenantAuthentication(), 501L, 601L);

        assertEquals(deleted, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "contact.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(contactCommandService).deleteTenantCustomerContact(88L, 10L, "tenant_admin", 501L, 601L);
    }

    /**
     * 验证客户联系人列表直接调用联系人查询服务，读取范围不再由旧控制台门面承载。
     */
    @Test
    void shouldLoadCustomerContactsFromDedicatedContactQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerContactQueryService contactQueryService = mock(TenantCustomerContactQueryService.class);
        List<Map<String, Object>> contacts = Collections.singletonList(map("id", 601L, "name", "王经理"));
        when(contactQueryService.tenantCustomerContacts(88L, 501L, 10L, "tenant_admin")).thenReturn(contacts);
        TenantConsoleController controller = tenantCustomerContactQueryController(mock(RbacPermissionService.class), tenantProfileService, contactQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.customerContacts(tenantAuthentication(), 501L);

        assertEquals(contacts, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(contactQueryService).tenantCustomerContacts(88L, 501L, 10L, "tenant_admin");
    }

    /**
     * 验证客户联系人导出直接调用联系人查询服务，导出权限仍在控制器入口统一校验。
     */
    @Test
    void shouldExportCustomerContactsFromDedicatedContactQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerContactQueryService contactQueryService = mock(TenantCustomerContactQueryService.class);
        Map<String, Object> exported = map("fileName", "customer_contacts.csv", "content", "name\n王经理");
        when(contactQueryService.exportTenantCustomerContacts(88L, 10L, 501L, "tenant_admin")).thenReturn(exported);
        TenantConsoleController controller = tenantCustomerContactQueryController(rbacPermissionService,
                tenantProfileService, contactQueryService);

        ApiResponse<Map<String, Object>> response = controller.exportCustomerContacts(tenantAuthentication(), 501L);

        assertEquals(exported, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "contact.export");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(contactQueryService).exportTenantCustomerContacts(88L, 10L, 501L, "tenant_admin");
    }

    /**
     * 验证客户联系人导入直接调用联系人查询服务，导入内容仍使用登录态租户和客户编号限定。
     */
    @Test
    void shouldImportCustomerContactsFromDedicatedContactQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerContactQueryService contactQueryService = mock(TenantCustomerContactQueryService.class);
        Map<String, Object> body = map("content", "name\n王经理");
        Map<String, Object> imported = map("importedCount", 1);
        when(contactQueryService.importTenantCustomerContacts(88L, 10L, 501L, body)).thenReturn(imported);
        TenantConsoleController controller = tenantCustomerContactQueryController(rbacPermissionService,
                tenantProfileService, contactQueryService);

        ApiResponse<Map<String, Object>> response = controller.importCustomerContacts(tenantAuthentication(), 501L, body);

        assertEquals(imported, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "contact.import");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(contactQueryService).importTenantCustomerContacts(88L, 10L, 501L, body);
    }

    /**
     * 验证商机列表直接调用商机查询服务，筛选条件和角色范围不再经由旧门面中转。
     */
    @Test
    void shouldLoadOpportunitiesFromDedicatedOpportunityQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantOpportunityQueryService opportunityQueryService = mock(TenantOpportunityQueryService.class);
        List<Map<String, Object>> opportunities = Collections.singletonList(map("id", 701L, "stage", "proposal"));
        when(opportunityQueryService.tenantOpportunities(88L, "proposal", "open", 20L,
                1000, 9000, "2026-06-01", "2026-06-30", 10L, "tenant_admin")).thenReturn(opportunities);
        TenantConsoleController controller = tenantOpportunityController(mock(RbacPermissionService.class), tenantProfileService, opportunityQueryService,
                mock(TenantOpportunityCommandService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.opportunities(tenantAuthentication(),
                "proposal", "open", 20L, 1000, 9000, "2026-06-01", "2026-06-30");

        assertEquals(opportunities, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(opportunityQueryService).tenantOpportunities(88L, "proposal", "open", 20L,
                1000, 9000, "2026-06-01", "2026-06-30", 10L, "tenant_admin");
    }

    /**
     * 验证创建商机直接调用商机命令服务，客户、负责人和租户边界由商机领域维护。
     */
    @Test
    void shouldCreateOpportunityFromDedicatedOpportunityCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantOpportunityCommandService opportunityCommandService = mock(TenantOpportunityCommandService.class);
        Map<String, Object> body = map("customerId", 501L, "amountCent", 120000);
        Map<String, Object> created = map("id", 701L, "amountCent", 120000);
        when(opportunityCommandService.createTenantOpportunity(88L, 10L, "tenant_admin", body)).thenReturn(created);
        TenantConsoleController controller = tenantOpportunityController(rbacPermissionService,
                tenantProfileService, mock(TenantOpportunityQueryService.class), opportunityCommandService);

        ApiResponse<Map<String, Object>> response = controller.createOpportunity(tenantAuthentication(), body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.opportunity.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(opportunityCommandService).createTenantOpportunity(88L, 10L, "tenant_admin", body);
    }

    /**
     * 验证推进商机阶段直接调用商机命令服务，漏斗状态变化不再依赖旧控制台门面。
     */
    @Test
    void shouldUpdateOpportunityStageFromDedicatedOpportunityCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantOpportunityCommandService opportunityCommandService = mock(TenantOpportunityCommandService.class);
        Map<String, Object> body = map("stage", "won");
        Map<String, Object> updated = map("id", 701L, "stage", "won");
        when(opportunityCommandService.updateTenantOpportunityStage(88L, 10L, "tenant_admin", 701L, body))
                .thenReturn(updated);
        TenantConsoleController controller = tenantOpportunityController(rbacPermissionService,
                tenantProfileService, mock(TenantOpportunityQueryService.class), opportunityCommandService);

        ApiResponse<Map<String, Object>> response = controller.updateOpportunityStage(tenantAuthentication(), 701L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.opportunity.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(opportunityCommandService).updateTenantOpportunityStage(88L, 10L, "tenant_admin", 701L, body);
    }

    /**
     * 验证编辑商机基础资料直接调用商机命令服务，金额、客户和负责人校验集中在商机领域。
     */
    @Test
    void shouldUpdateOpportunityFromDedicatedOpportunityCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantOpportunityCommandService opportunityCommandService = mock(TenantOpportunityCommandService.class);
        Map<String, Object> body = map("amountCent", 150000);
        Map<String, Object> updated = map("id", 701L, "amountCent", 150000);
        when(opportunityCommandService.updateTenantOpportunity(88L, 10L, "tenant_admin", 701L, body))
                .thenReturn(updated);
        TenantConsoleController controller = tenantOpportunityController(rbacPermissionService,
                tenantProfileService, mock(TenantOpportunityQueryService.class), opportunityCommandService);

        ApiResponse<Map<String, Object>> response = controller.updateOpportunity(tenantAuthentication(), 701L, body);

        assertEquals(updated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.opportunity.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(opportunityCommandService).updateTenantOpportunity(88L, 10L, "tenant_admin", 701L, body);
    }

    /**
     * 验证新增客户备注直接调用客户备注命令服务，协作备注写入和审计不再经过旧门面。
     */
    @Test
    void shouldCreateCustomerNoteFromDedicatedNoteCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantCustomerNoteCommandService noteCommandService = mock(TenantCustomerNoteCommandService.class);
        Map<String, Object> body = map("content", "已确认下周复访");
        Map<String, Object> created = map("id", 801L, "content", "已确认下周复访");
        when(noteCommandService.createTenantCustomerNote(88L, 10L, "tenant_admin", 501L, body)).thenReturn(created);
        TenantConsoleController controller = tenantCustomerNoteCommandController(rbacPermissionService,
                tenantProfileService, noteCommandService);

        ApiResponse<Map<String, Object>> response = controller.createCustomerNote(tenantAuthentication(), 501L, body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.customer.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(noteCommandService).createTenantCustomerNote(88L, 10L, "tenant_admin", 501L, body);
    }

    /**
     * 验证创建跟进任务直接调用跟进任务命令服务，来源对象和负责人归属由跟进领域校验。
     */
    @Test
    void shouldCreateFollowTaskFromDedicatedFollowTaskCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskCommandService commandService = mock(TenantFollowTaskCommandService.class);
        Map<String, Object> body = map("customerId", 501L, "title", "复访");
        Map<String, Object> created = map("id", 901L, "title", "复访");
        when(commandService.createTenantFollowTask(88L, 10L, "tenant_admin", body)).thenReturn(created);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, commandService, mock(TenantFollowTaskGenerationService.class));

        ApiResponse<Map<String, Object>> response = controller.createFollowTask(tenantAuthentication(), body);

        assertEquals(created, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).createTenantFollowTask(88L, 10L, "tenant_admin", body);
    }

    /**
     * 验证完成跟进任务直接调用跟进任务命令服务，任务可操作范围不再由旧门面承载。
     */
    @Test
    void shouldCompleteFollowTaskFromDedicatedFollowTaskCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskCommandService commandService = mock(TenantFollowTaskCommandService.class);
        Map<String, Object> completed = map("id", 901L, "status", "completed");
        when(commandService.completeTenantFollowTask(88L, 10L, "tenant_admin", 901L)).thenReturn(completed);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, commandService, mock(TenantFollowTaskGenerationService.class));

        ApiResponse<Map<String, Object>> response = controller.completeFollowTask(tenantAuthentication(), 901L);

        assertEquals(completed, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).completeTenantFollowTask(88L, 10L, "tenant_admin", 901L);
    }

    /**
     * 验证延期跟进任务直接调用跟进任务命令服务，截止时间变更由任务领域集中校验。
     */
    @Test
    void shouldPostponeFollowTaskFromDedicatedFollowTaskCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskCommandService commandService = mock(TenantFollowTaskCommandService.class);
        Map<String, Object> body = map("dueAt", "2026-06-30 10:00:00");
        Map<String, Object> postponed = map("id", 901L, "status", "pending");
        when(commandService.postponeTenantFollowTask(88L, 10L, "tenant_admin", 901L, body)).thenReturn(postponed);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, commandService, mock(TenantFollowTaskGenerationService.class));

        ApiResponse<Map<String, Object>> response = controller.postponeFollowTask(tenantAuthentication(), 901L, body);

        assertEquals(postponed, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).postponeTenantFollowTask(88L, 10L, "tenant_admin", 901L, body);
    }

    /**
     * 验证关闭跟进任务直接调用跟进任务命令服务，关闭动作和审计不再绕回旧门面。
     */
    @Test
    void shouldCloseFollowTaskFromDedicatedFollowTaskCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskCommandService commandService = mock(TenantFollowTaskCommandService.class);
        Map<String, Object> closed = map("id", 901L, "status", "closed");
        when(commandService.closeTenantFollowTask(88L, 10L, "tenant_admin", 901L)).thenReturn(closed);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, commandService, mock(TenantFollowTaskGenerationService.class));

        ApiResponse<Map<String, Object>> response = controller.closeFollowTask(tenantAuthentication(), 901L);

        assertEquals(closed, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).closeTenantFollowTask(88L, 10L, "tenant_admin", 901L);
    }

    /**
     * 验证重开跟进任务直接调用跟进任务命令服务，待办状态恢复由任务领域维护。
     */
    @Test
    void shouldReopenFollowTaskFromDedicatedFollowTaskCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskCommandService commandService = mock(TenantFollowTaskCommandService.class);
        Map<String, Object> reopened = map("id", 901L, "status", "pending");
        when(commandService.reopenTenantFollowTask(88L, 10L, "tenant_admin", 901L)).thenReturn(reopened);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, commandService, mock(TenantFollowTaskGenerationService.class));

        ApiResponse<Map<String, Object>> response = controller.reopenFollowTask(tenantAuthentication(), 901L);

        assertEquals(reopened, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(commandService).reopenTenantFollowTask(88L, 10L, "tenant_admin", 901L);
    }

    /**
     * 验证重点客户任务生成直接调用跟进任务生成服务，客户筛选和去重规则集中在任务生成领域。
     */
    @Test
    void shouldCreatePriorityCustomerFollowTasksFromDedicatedGenerationService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskGenerationService generationService = mock(TenantFollowTaskGenerationService.class);
        Map<String, Object> generated = map("createdCount", 2);
        when(generationService.createPriorityCustomerFollowTasks(88L, 10L, "tenant_admin")).thenReturn(generated);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, mock(TenantFollowTaskCommandService.class), generationService);

        ApiResponse<Map<String, Object>> response = controller.createPriorityCustomerFollowTasks(tenantAuthentication());

        assertEquals(generated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(generationService).createPriorityCustomerFollowTasks(88L, 10L, "tenant_admin");
    }

    /**
     * 验证长期未跟进客户任务生成直接调用跟进任务生成服务，规则执行不再依赖旧控制台门面。
     */
    @Test
    void shouldCreateStaleCustomerFollowTasksFromDedicatedGenerationService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskGenerationService generationService = mock(TenantFollowTaskGenerationService.class);
        Map<String, Object> generated = map("createdCount", 3);
        when(generationService.createStaleCustomerFollowTasks(88L, 10L, "tenant_admin")).thenReturn(generated);
        TenantConsoleController controller = tenantFollowTaskCommandController(rbacPermissionService,
                tenantProfileService, mock(TenantFollowTaskCommandService.class), generationService);

        ApiResponse<Map<String, Object>> response = controller.createStaleCustomerFollowTasks(tenantAuthentication());

        assertEquals(generated, response.getData());
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.follow.manage");
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(generationService).createStaleCustomerFollowTasks(88L, 10L, "tenant_admin");
    }

    /**
     * 验证跟进任务列表直接调用跟进任务查询服务，列表读取不再经由旧控制台巨型门面。
     */
    @Test
    void shouldLoadFollowTasksFromDedicatedFollowTaskQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantFollowTaskQueryService queryService = mock(TenantFollowTaskQueryService.class);
        List<Map<String, Object>> tasks = Collections.singletonList(map("id", 901L, "title", "复访客户"));
        when(queryService.tenantFollowTasks(88L, 10L, "tenant_admin", "today", 20L)).thenReturn(tasks);
        TenantConsoleController controller = tenantFollowTaskQueryController(mock(RbacPermissionService.class), tenantProfileService, queryService);

        ApiResponse<List<Map<String, Object>>> response = controller.followTasks(tenantAuthentication(), "today", 20L);

        assertEquals(tasks, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(queryService).tenantFollowTasks(88L, 10L, "tenant_admin", "today", 20L);
    }

    /**
     * 验证销售工作台直接调用销售工作台查询服务，销售驾驶舱读模型不再由控制器直连旧门面。
     */
    @Test
    void shouldLoadSalesWorkbenchFromDedicatedSalesWorkbenchQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantSalesWorkbenchQueryService queryService = mock(TenantSalesWorkbenchQueryService.class);
        Map<String, Object> workbench = map("planCode", "professional", "pipelineAmountCent", 100000L);
        when(queryService.tenantSalesWorkbench(88L, 10L, "tenant_admin")).thenReturn(workbench);
        TenantConsoleController controller = tenantSalesWorkbenchQueryController(mock(RbacPermissionService.class), tenantProfileService, queryService);

        ApiResponse<Map<String, Object>> response = controller.salesWorkbench(tenantAuthentication());

        assertEquals(workbench, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(queryService).tenantSalesWorkbench(88L, 10L, "tenant_admin");
    }

    /**
     * 验证老板看板汇总直接调用老板看板查询服务，敏感团队统计不再由控制器直连旧门面。
     */
    @Test
    void shouldLoadBossDashboardSummaryFromDedicatedBossDashboardQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBossDashboardQueryService bossDashboardQueryService = mock(TenantBossDashboardQueryService.class);
        Map<String, Object> summary = map("planCode", "professional", "todayNewLeadCount", 1);
        when(bossDashboardQueryService.tenantBossDashboardSummary(88L, 10L, "tenant_admin")).thenReturn(summary);
        TenantConsoleController controller = tenantBossDashboardQueryController(mock(RbacPermissionService.class), tenantProfileService, bossDashboardQueryService);

        ApiResponse<Map<String, Object>> response = controller.bossDashboardSummary(tenantAuthentication());

        assertEquals(summary, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(bossDashboardQueryService).tenantBossDashboardSummary(88L, 10L, "tenant_admin");
    }

    /**
     * 验证老板看板成员排行直接调用老板看板查询服务，排行聚合从控制器旧门面迁出。
     */
    @Test
    void shouldLoadBossDashboardMemberRankingFromDedicatedBossDashboardQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBossDashboardQueryService bossDashboardQueryService = mock(TenantBossDashboardQueryService.class);
        List<Map<String, Object>> ranking = Collections.singletonList(map("ownerUserId", 10L, "wonAmountCent", 100000L));
        when(bossDashboardQueryService.tenantBossDashboardMemberRanking(88L, 10L, "tenant_admin")).thenReturn(ranking);
        TenantConsoleController controller = tenantBossDashboardQueryController(mock(RbacPermissionService.class), tenantProfileService, bossDashboardQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.bossDashboardMemberRanking(tenantAuthentication());

        assertEquals(ranking, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(bossDashboardQueryService).tenantBossDashboardMemberRanking(88L, 10L, "tenant_admin");
    }

    /**
     * 验证老板看板转化统计直接调用老板看板查询服务，漏斗统计不再经由旧控制台门面。
     */
    @Test
    void shouldLoadBossDashboardConversionStatsFromDedicatedBossDashboardQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBossDashboardQueryService bossDashboardQueryService = mock(TenantBossDashboardQueryService.class);
        Map<String, Object> stats = map("leadCount", 8, "winRate", 25);
        when(bossDashboardQueryService.tenantBossDashboardConversionStats(88L, 10L, "tenant_admin")).thenReturn(stats);
        TenantConsoleController controller = tenantBossDashboardQueryController(mock(RbacPermissionService.class), tenantProfileService, bossDashboardQueryService);

        ApiResponse<Map<String, Object>> response = controller.bossDashboardConversionStats(tenantAuthentication());

        assertEquals(stats, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(bossDashboardQueryService).tenantBossDashboardConversionStats(88L, 10L, "tenant_admin");
    }

    /**
     * 验证老板看板输单原因直接调用老板看板查询服务，输单聚合不再由控制器直连旧门面。
     */
    @Test
    void shouldLoadBossDashboardLossReasonsFromDedicatedBossDashboardQueryService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantBossDashboardQueryService bossDashboardQueryService = mock(TenantBossDashboardQueryService.class);
        List<Map<String, Object>> reasons = Collections.singletonList(map("reason", "价格过高", "lostCount", 1));
        when(bossDashboardQueryService.tenantBossDashboardLossReasonStats(88L, 10L, "tenant_admin")).thenReturn(reasons);
        TenantConsoleController controller = tenantBossDashboardQueryController(mock(RbacPermissionService.class), tenantProfileService, bossDashboardQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.bossDashboardLossReasons(tenantAuthentication());

        assertEquals(reasons, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(bossDashboardQueryService).tenantBossDashboardLossReasonStats(88L, 10L, "tenant_admin");
    }

    /**
     * 验证预测提交接口从登录态绑定租户、提交人和角色，前端请求体中的 tenantId 不会成为控制器参数。
     */
    @Test
    void shouldSubmitOpportunityForecastCommitFromTenantContext() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantOpportunityForecastCommitService forecastCommitService = mock(TenantOpportunityForecastCommitService.class);
        Map<String, Object> body = map("tenantId", 999L, "scopeType", "tenant", "ownerUserId", 99L,
                "periodType", "month", "periodKey", "2026-06", "commitAmountCent", 880000L);
        Map<String, Object> submitted = map("scopeType", "owner", "ownerUserId", 10L, "snapshotCount", 2);
        when(forecastCommitService.submitForecastCommit(88L, 10L, "tenant_admin", body)).thenReturn(submitted);
        TenantConsoleController controller = tenantOperationsController(rbacPermissionService,
                tenantProfileService, mock(TenantMemberSalesTargetService.class), mock(TenantAutomationService.class));
        controller.setTenantOpportunityForecastCommitService(forecastCommitService);

        ApiResponse<Map<String, Object>> response = controller.submitOpportunityForecastCommit(tenantAuthentication(), body);

        assertEquals(submitted, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(rbacPermissionService).requirePermission("tenant", "tenant_admin", "crm.opportunity.manage");
        verify(forecastCommitService).submitForecastCommit(88L, 10L, "tenant_admin", body);
    }

    /**
     * 验证成员销售目标读取直接调用销售目标服务，目标范围按当前租户和角色在领域内收敛。
     */
    @Test
    void shouldLoadMemberSalesTargetsFromDedicatedSalesTargetService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberSalesTargetService salesTargetService = mock(TenantMemberSalesTargetService.class);
        List<Map<String, Object>> targets = Collections.singletonList(map("memberId", 20L, "targetAmountCent", 500000));
        when(salesTargetService.tenantMemberSalesTargets(88L, 10L, "tenant_admin", "2026-05")).thenReturn(targets);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, salesTargetService, mock(TenantAutomationService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.memberSalesTargets(tenantAuthentication(), "2026-05");

        assertEquals(targets, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(salesTargetService).tenantMemberSalesTargets(88L, 10L, "tenant_admin", "2026-05");
    }

    /**
     * 验证保存成员销售目标直接调用销售目标服务，目标月份和目标行由控制器拆出后交给领域服务。
     */
    @Test
    void shouldSaveMemberSalesTargetsFromDedicatedSalesTargetService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantMemberSalesTargetService salesTargetService = mock(TenantMemberSalesTargetService.class);
        List<Map<String, Object>> targets = Collections.singletonList(map("memberId", 20L, "targetAmountCent", 600000));
        Map<String, Object> body = map("targetMonth", "2026-05", "targets", targets);
        List<Map<String, Object>> saved = Collections.singletonList(map("memberId", 20L, "targetAmountCent", 600000));
        when(salesTargetService.saveTenantMemberSalesTargets(88L, 10L, "tenant_admin", "2026-05", targets))
                .thenReturn(saved);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, salesTargetService, mock(TenantAutomationService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.saveMemberSalesTargets(tenantAuthentication(), body);

        assertEquals(saved, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(salesTargetService).saveTenantMemberSalesTargets(88L, 10L, "tenant_admin", "2026-05", targets);
    }

    /**
     * 验证自动化执行日志直接调用租户自动化服务，规则筛选不再经由旧控制台门面转发。
     */
    @Test
    void shouldLoadAutomationExecutionLogsFromDedicatedAutomationService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantAutomationService automationService = mock(TenantAutomationService.class);
        List<Map<String, Object>> logs = Collections.singletonList(map("ruleCode", "priority_customer_follow_task"));
        when(automationService.tenantAutomationExecutionLogs(88L, "priority_customer_follow_task")).thenReturn(logs);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, mock(TenantMemberSalesTargetService.class), automationService);

        ApiResponse<List<Map<String, Object>>> response = controller.automationExecutionLogs(tenantAuthentication(),
                "priority_customer_follow_task");

        assertEquals(logs, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(automationService).tenantAutomationExecutionLogs(88L, "priority_customer_follow_task");
    }

    /**
     * 验证报表中心入口直接委托统一报表查询服务，并携带当前登录租户、用户和角色上下文。
     */
    @Test
    void shouldLoadReportCenterFromDedicatedReportCenterService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantReportCenterService reportCenterService = mock(TenantReportCenterService.class);
        Map<String, Object> params = map("sortField", "amountCent");
        Map<String, Object> report = map("reportType", "sales", "metricCards", Collections.emptyList());
        when(reportCenterService.queryReport(88L, 10L, "tenant_admin", "sales", params)).thenReturn(report);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, mock(TenantMemberSalesTargetService.class), mock(TenantAutomationService.class));
        controller.setTenantReportCenterService(reportCenterService);

        ApiResponse<Map<String, Object>> response = controller.reportCenter(tenantAuthentication(), "sales", params);

        assertEquals(report, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(reportCenterService).queryReport(88L, 10L, "tenant_admin", "sales", params);
    }

    /**
     * 验证报表钻取入口委托统一钻取服务，并携带报表类型、指标和维度筛选上下文。
     */
    @Test
    void shouldLoadReportDrillDetailFromDedicatedReportCenterService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantReportCenterService reportCenterService = mock(TenantReportCenterService.class);
        Map<String, Object> params = map("metricCode", "sales_funnel_conversion",
                "dimensionKey", "stage", "dimensionValue", "proposal");
        Map<String, Object> detail = map("reportType", "sales", "metricCode", "sales_funnel_conversion",
                "rows", Collections.emptyList());
        when(reportCenterService.drillDetail(88L, 10L, "tenant_admin", "sales", params)).thenReturn(detail);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, mock(TenantMemberSalesTargetService.class), mock(TenantAutomationService.class));
        controller.setTenantReportCenterService(reportCenterService);

        ApiResponse<Map<String, Object>> response = controller.reportDrillDetail(tenantAuthentication(), "sales", params);

        assertEquals(detail, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(reportCenterService).drillDetail(88L, 10L, "tenant_admin", "sales", params);
    }

    /**
     * 验证报表导出入口复用后端报表中心明细和数据范围，不接受前端伪造的导出明细。
     */
    @Test
    void shouldExportReportDetailsFromBackendReportCenterRows() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantReportCenterService reportCenterService = mock(TenantReportCenterService.class);
        TenantReportExportService reportExportService = mock(TenantReportExportService.class);
        Map<String, Object> filters = map("startDate", "2026-05-01", "endDate", "2026-05-31");
        List<Map<String, Object>> backendRows = Collections.singletonList(map("customerName", "后端客户",
                "amountCent", 120000L));
        Map<String, Object> report = map("reportType", "sales", "detailRows", backendRows);
        Map<String, Object> exported = map("filename", "tenant-report.csv", "count", 1);
        when(reportCenterService.queryReport(88L, 10L, "tenant_admin", "sales", filters)).thenReturn(report);
        when(reportExportService.exportDetailReport(88L, 10L, "tenant_admin", "经营报表",
                "2026-05-01 至 2026-05-31", "10",
                Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成"),
                Arrays.asList("customerName", "amountCent"), backendRows)).thenReturn(exported);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, mock(TenantMemberSalesTargetService.class), mock(TenantAutomationService.class));
        controller.setTenantReportCenterService(reportCenterService);
        controller.setTenantReportExportService(reportExportService);

        ApiResponse<Map<String, Object>> response = controller.exportTenantReport(tenantAuthentication(), "sales",
                map("filters", filters, "fields", Arrays.asList("customerName", "amountCent"),
                        "detailRows", Collections.singletonList(map("storageKey", "tenant/88/secret.pdf"))));

        assertEquals(exported, response.getData());
        verify(reportCenterService).queryReport(88L, 10L, "tenant_admin", "sales", filters);
        verify(reportExportService).exportDetailReport(88L, 10L, "tenant_admin", "经营报表",
                "2026-05-01 至 2026-05-31", "10",
                Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成"),
                Arrays.asList("customerName", "amountCent"), backendRows);
    }

    /**
     * 验证导出记录入口按当前租户、用户和角色查询任务摘要。
     */
    @Test
    void shouldLoadReportExportTasksFromAuditService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantReportExportAuditService exportAuditService = mock(TenantReportExportAuditService.class);
        List<Map<String, Object>> tasks = Collections.singletonList(map("status", "success", "filename", "sales.csv"));
        when(exportAuditService.exportTasks(88L, 10L, "tenant_admin")).thenReturn(tasks);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, mock(TenantMemberSalesTargetService.class), mock(TenantAutomationService.class));
        controller.setTenantReportExportAuditService(exportAuditService);

        ApiResponse<List<Map<String, Object>>> response = controller.reportExportTasks(tenantAuthentication());

        assertEquals(tasks, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(exportAuditService).exportTasks(88L, 10L, "tenant_admin");
    }

    /**
     * 验证报表导出任务下载入口按当前租户、用户和角色委托任务审计服务。
     */
    @Test
    void shouldDownloadReportExportTaskFromAuditService() {
        TenantProfileService tenantProfileService = mock(TenantProfileService.class);
        TenantReportExportAuditService exportAuditService = mock(TenantReportExportAuditService.class);
        Map<String, Object> downloaded = map("taskId", "report-export-88-1",
                "filename", "sales.csv", "content", "csv-content");
        when(exportAuditService.downloadTask(88L, 10L, "tenant_admin", "report-export-88-1"))
                .thenReturn(downloaded);
        TenantConsoleController controller = tenantOperationsController(mock(RbacPermissionService.class),
                tenantProfileService, mock(TenantMemberSalesTargetService.class), mock(TenantAutomationService.class));
        controller.setTenantReportExportAuditService(exportAuditService);

        ApiResponse<Map<String, Object>> response = controller.downloadReportExportTask(tenantAuthentication(),
                "report-export-88-1");

        assertEquals(downloaded, response.getData());
        verify(tenantProfileService).ensureTenantActive(88L);
        verify(exportAuditService).downloadTask(88L, 10L, "tenant_admin", "report-export-88-1");
    }

    /**
     * 构造线索导入导出迁移后的控制器，减少单测里长构造参数造成的噪音。
     */
    private TenantConsoleController tenantLeadImportExportController(RbacPermissionService rbacPermissionService,
                                                                     TenantProfileService tenantProfileService,
                                                                     TenantLeadImportExportService importExportService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class), importExportService);
    }

    /**
     * 构造线索命令迁移后的控制器，明确注入命令服务以证明入口不再依赖旧门面。
     */
    private TenantConsoleController tenantLeadCommandController(RbacPermissionService rbacPermissionService,
                                                                TenantProfileService tenantProfileService,
                                                                TenantLeadCommandService commandService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), commandService);
    }

    /**
     * 构造线索跟进迁移后的控制器，验证跟进读写入口直接依赖跟进领域服务。
     */
    private TenantConsoleController tenantLeadFollowController(RbacPermissionService rbacPermissionService,
                                                               TenantProfileService tenantProfileService,
                                                               TenantLeadFollowService followService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class), followService);
    }

    /**
     * 构造线索分配迁移后的控制器，验证分配入口直接依赖分配领域服务。
     */
    private TenantConsoleController tenantLeadAssignmentController(RbacPermissionService rbacPermissionService,
                                                                   TenantProfileService tenantProfileService,
                                                                   TenantLeadAssignmentService assignmentService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), assignmentService);
    }

    /**
     * 构造线索合并和转化迁移后的控制器，验证最后两类线索命令不再依赖旧门面。
     */
    private TenantConsoleController tenantLeadMergeConvertController(RbacPermissionService rbacPermissionService,
                                                                     TenantProfileService tenantProfileService,
                                                                     TenantLeadMergeService mergeService,
                                                                     TenantLeadConvertService convertService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mergeService, convertService);
    }

    /**
     * 构造客户命令迁移后的控制器，验证客户写入口直接依赖客户领域服务。
     */
    private TenantConsoleController tenantCustomerCommandController(RbacPermissionService rbacPermissionService,
                                                                    TenantProfileService tenantProfileService,
                                                                    TenantCustomerCommandService commandService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class), commandService);
    }

    /**
     * 构造客户查询迁移后的控制器，验证客户列表、分页和详情直接依赖客户查询服务。
     */
    private TenantConsoleController tenantCustomerQueryController(RbacPermissionService rbacPermissionService,
                                                                  TenantProfileService tenantProfileService,
                                                                  TenantCustomerQueryService customerQueryService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), mock(TenantFollowTaskCommandService.class),
                mock(TenantFollowTaskGenerationService.class), mock(TenantMemberSalesTargetService.class),
                mock(TenantAutomationService.class), mock(TenantCustomerContactQueryService.class),
                mock(TenantFollowTaskQueryService.class), customerQueryService);
    }

    /**
     * 构造客户联系人命令迁移后的控制器，验证联系人写入口直接依赖客户联系人领域服务。
     */
    private TenantConsoleController tenantCustomerContactCommandController(RbacPermissionService rbacPermissionService,
                                                                           TenantProfileService tenantProfileService,
                                                                           TenantCustomerContactCommandService contactCommandService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), contactCommandService);
    }

    /**
     * 构造客户联系人查询迁移后的控制器，验证列表和导入导出入口直接依赖联系人查询服务。
     */
    private TenantConsoleController tenantCustomerContactQueryController(RbacPermissionService rbacPermissionService,
                                                                         TenantProfileService tenantProfileService,
                                                                         TenantCustomerContactQueryService contactQueryService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), mock(TenantFollowTaskCommandService.class),
                mock(TenantFollowTaskGenerationService.class), mock(TenantMemberSalesTargetService.class),
                mock(TenantAutomationService.class), contactQueryService);
    }

    /**
     * 构造商机迁移后的控制器，验证商机查询和写入入口直接依赖商机领域服务。
     */
    private TenantConsoleController tenantOpportunityController(RbacPermissionService rbacPermissionService,
                                                                TenantProfileService tenantProfileService,
                                                                TenantOpportunityQueryService opportunityQueryService,
                                                                TenantOpportunityCommandService opportunityCommandService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                opportunityQueryService, opportunityCommandService);
    }

    /**
     * 构造客户备注命令迁移后的控制器，验证备注写入口直接依赖客户备注领域服务。
     */
    private TenantConsoleController tenantCustomerNoteCommandController(RbacPermissionService rbacPermissionService,
                                                                        TenantProfileService tenantProfileService,
                                                                        TenantCustomerNoteCommandService noteCommandService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                noteCommandService);
    }

    /**
     * 构造跟进任务迁移后的控制器，验证任务写入和批量生成入口直接依赖跟进任务领域服务。
     */
    private TenantConsoleController tenantFollowTaskCommandController(RbacPermissionService rbacPermissionService,
                                                                      TenantProfileService tenantProfileService,
                                                                      TenantFollowTaskCommandService commandService,
                                                                      TenantFollowTaskGenerationService generationService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), commandService, generationService);
    }

    /**
     * 构造跟进任务查询迁移后的控制器，验证任务列表入口直接依赖跟进任务查询服务。
     */
    private TenantConsoleController tenantFollowTaskQueryController(RbacPermissionService rbacPermissionService,
                                                                    TenantProfileService tenantProfileService,
                                                                    TenantFollowTaskQueryService queryService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), mock(TenantFollowTaskCommandService.class),
                mock(TenantFollowTaskGenerationService.class), mock(TenantMemberSalesTargetService.class),
                mock(TenantAutomationService.class), mock(TenantCustomerContactQueryService.class), queryService);
    }

    /**
     * 构造销售工作台查询迁移后的控制器，验证销售驾驶舱入口直接依赖销售工作台查询服务。
     */
    private TenantConsoleController tenantSalesWorkbenchQueryController(RbacPermissionService rbacPermissionService,
                                                                        TenantProfileService tenantProfileService,
                                                                        TenantSalesWorkbenchQueryService queryService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), mock(TenantFollowTaskCommandService.class),
                mock(TenantFollowTaskGenerationService.class), mock(TenantMemberSalesTargetService.class),
                mock(TenantAutomationService.class), mock(TenantCustomerContactQueryService.class),
                mock(TenantFollowTaskQueryService.class), mock(TenantCustomerQueryService.class),
                mock(TenantBossDashboardQueryService.class), queryService);
    }

    /**
     * 构造老板看板查询迁移后的控制器，验证经营驾驶舱读入口直接依赖老板看板查询服务。
     */
    private TenantConsoleController tenantBossDashboardQueryController(RbacPermissionService rbacPermissionService,
                                                                       TenantProfileService tenantProfileService,
                                                                       TenantBossDashboardQueryService queryService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), mock(TenantFollowTaskCommandService.class),
                mock(TenantFollowTaskGenerationService.class), mock(TenantMemberSalesTargetService.class),
                mock(TenantAutomationService.class), mock(TenantCustomerContactQueryService.class),
                mock(TenantFollowTaskQueryService.class), mock(TenantCustomerQueryService.class), queryService);
    }

    /**
     * 构造租户运营类迁移后的控制器，验证销售目标和自动化日志入口直接依赖独立服务。
     */
    private TenantConsoleController tenantOperationsController(RbacPermissionService rbacPermissionService,
                                                               TenantProfileService tenantProfileService,
                                                               TenantMemberSalesTargetService salesTargetService,
                                                               TenantAutomationService automationService) {
        return new TenantConsoleController(rbacPermissionService, mock(SecurityUsers.class),
                tenantProfileService, mock(TenantMemberService.class), mock(TenantCrmSettingsService.class),
                mock(PlatformPlanQueryService.class), mock(TenantBillingService.class),
                mock(TenantLeadService.class), mock(TenantLeadOwnerLoadService.class),
                mock(TenantLeadImportExportService.class), mock(TenantLeadCommandService.class),
                mock(TenantLeadFollowService.class), mock(TenantLeadAssignmentService.class),
                mock(TenantLeadMergeService.class), mock(TenantLeadConvertService.class),
                mock(TenantCustomerCommandService.class), mock(TenantCustomerContactCommandService.class),
                mock(TenantOpportunityQueryService.class), mock(TenantOpportunityCommandService.class),
                mock(TenantCustomerNoteCommandService.class), mock(TenantFollowTaskCommandService.class),
                mock(TenantFollowTaskGenerationService.class), salesTargetService, automationService);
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
