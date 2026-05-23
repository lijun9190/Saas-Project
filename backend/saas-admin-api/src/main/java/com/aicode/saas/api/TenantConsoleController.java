package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.security.TenantContext;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.SaasConsoleQueryService;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * 租户后台接口，所有数据都以当前登录用户所属租户为边界。
 */
@RestController
@RequestMapping("/api/tenant")
public class TenantConsoleController {
    private final SaasConsoleQueryService queryService;
    private final RbacPermissionService rbacPermissionService;
    private final SecurityUsers securityUsers;

    /**
     * 注入查询服务，用于返回租户后台首批页面数据。
     */
    public TenantConsoleController(SaasConsoleQueryService queryService,
                                   RbacPermissionService rbacPermissionService,
                                   SecurityUsers securityUsers) {
        this.queryService = queryService;
        this.rbacPermissionService = rbacPermissionService;
        this.securityUsers = securityUsers;
    }

    /**
     * 解析租户登录上下文并校验企业仍处于启用状态，避免停用租户持旧 Token 继续访问后台。
     */
    private TenantContext tenantContext(Authentication authentication) {
        TenantContext context = TenantContext.from(authentication);
        queryService.ensureTenantActive(context.getTenantId());
        return context;
    }

    /**
     * 查询当前租户摘要，供工作台展示套餐和使用量。
     */
    @GetMapping("/current")
    public ApiResponse<Map<String, Object>> current(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.currentTenant(context.getTenantId()));
    }

    /**
     * 查询当前租户用户权限摘要，权限来自服务端角色上下文和 RBAC 服务。
     */
    @GetMapping("/permissions/me")
    public ApiResponse<Map<String, Object>> currentPermissions(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(rbacPermissionService.currentPermissions("tenant", context.getRoleCode()));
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
        return ApiResponse.success(queryService.tenantDashboard(context.getTenantId()));
    }

    /**
     * 维护当前企业基础资料，租户编号来自登录态，前端传入的 tenantId 不参与更新范围判断。
     */
    @PatchMapping("/current")
    public ApiResponse<Map<String, Object>> updateCurrent(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "tenant.profile.manage");
        return ApiResponse.success(queryService.updateCurrentTenantProfile(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询租户成员列表。
     */
    @GetMapping("/members")
    public ApiResponse<List<Map<String, Object>>> members(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantMembers(context.getTenantId()));
    }

    /**
     * 邀请租户成员，租户编号来自登录态，并由服务层完成容量校验和真实成员关系写入。
     */
    @PostMapping("/members")
    public ApiResponse<Map<String, Object>> inviteMember(Authentication authentication, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "member.manage");
        return ApiResponse.success(queryService.inviteTenantMember(context.getTenantId(),
                context.getUserId(), body));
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
        return ApiResponse.success(queryService.updateTenantMemberStatus(context.getTenantId(),
                context.getUserId(), memberId, body));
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
        return ApiResponse.success(queryService.updateTenantMemberRole(context.getTenantId(),
                context.getUserId(), memberId, body));
    }

    /**
     * 查询租户线索列表，可按线索名称或来源搜索，租户范围始终来自登录态。
     */
    @GetMapping("/crm/leads")
    public ApiResponse<List<Map<String, Object>>> leads(Authentication authentication,
                                                        @RequestParam(required = false) String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantLeads(context.getTenantId(), keyword,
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
        return ApiResponse.success(queryService.tenantLeadsPage(context.getTenantId(),
                keyword, status, source, ownerUserId, viewScope, followScope, createdStart, createdEnd, page, pageSize,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前租户线索质量摘要，来源聚合和重复线索提示都只基于登录态租户与角色可见范围。
     */
    @GetMapping("/crm/leads/quality-summary")
    public ApiResponse<Map<String, Object>> leadQualitySummary(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantLeadQualitySummary(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 检测当前租户可见范围内的重复线索，租户和负责人范围只来自登录态，不能由前端参数扩大。
     */
    @GetMapping("/crm/leads/duplicates")
    public ApiResponse<Map<String, Object>> leadDuplicates(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantLeadDuplicates(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 合并当前租户可见范围内的重复线索，租户和负责人范围均由登录态控制。
     */
    @PostMapping("/crm/leads/merge")
    public ApiResponse<Map<String, Object>> mergeLeads(Authentication authentication,
                                                       @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(queryService.mergeTenantLeads(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), body));
    }

    /**
     * 查询当前租户线索成员负载，供主管分配线索前判断团队承接情况。
     */
    @GetMapping("/crm/leads/owner-loads")
    public ApiResponse<Map<String, Object>> leadOwnerLoads(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(queryService.tenantLeadOwnerLoads(context.getTenantId()));
    }

    /**
     * 导出当前租户线索列表，复用导出权限和套餐导出权益，不接收前端 tenantId。
     */
    @GetMapping("/crm/leads/export")
    public ApiResponse<Map<String, Object>> exportLeads(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.export");
        return ApiResponse.success(queryService.exportTenantLeads(context.getTenantId(),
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
        return ApiResponse.success(queryService.previewTenantLeadImport(context.getTenantId(),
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
        return ApiResponse.success(queryService.importTenantLeads(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 新增线索，租户和负责人都来自当前登录态，防止前端伪造业务归属。
     */
    @PostMapping("/crm/leads")
    public ApiResponse<Map<String, Object>> createLead(Authentication authentication, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(queryService.createTenantLead(context.getTenantId(),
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
        return ApiResponse.success(queryService.updateTenantLead(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 删除未转化线索，租户编号来自登录态，避免误删其他企业销售数据。
     */
    @DeleteMapping("/crm/leads/{leadId}")
    public ApiResponse<Map<String, Object>> deleteLead(Authentication authentication, @PathVariable Long leadId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(queryService.deleteTenantLead(context.getTenantId(),
                context.getUserId(), leadId));
    }

    /**
     * 查询当前租户线索跟进记录，线索归属先由服务端租户边界校验。
     */
    @GetMapping("/crm/leads/{leadId}/follow-records")
    public ApiResponse<List<Map<String, Object>>> leadFollowRecords(Authentication authentication,
                                                                    @PathVariable Long leadId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantLeadFollowRecords(context.getTenantId(), leadId,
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
        return ApiResponse.success(queryService.createTenantLeadFollowRecord(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 分配线索负责人，后续落库时需要校验负责人必须属于当前租户。
     */
    @PostMapping("/crm/leads/{leadId}/assign")
    public ApiResponse<Map<String, Object>> assignLead(Authentication authentication, @PathVariable Long leadId, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.assignment.manage");
        return ApiResponse.success(queryService.assignTenantLead(context.getTenantId(),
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
        return ApiResponse.success(queryService.batchAssignTenantLeads(context.getTenantId(),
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
        return ApiResponse.success(queryService.autoAssignTenantLeads(context.getTenantId(),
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
        return ApiResponse.success(queryService.tenantLeadAssignmentHistory(context.getTenantId(), leadId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 线索转客户接口，在当前租户边界内写客户表并更新原线索状态。
     */
    @PostMapping("/crm/leads/{leadId}/convert")
    public ApiResponse<Map<String, Object>> convertLead(Authentication authentication, @PathVariable Long leadId, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.lead.manage");
        return ApiResponse.success(queryService.convertTenantLead(context.getTenantId(),
                context.getUserId(), leadId, body));
    }

    /**
     * 查询客户列表，可按客户名称或联系人搜索，租户范围始终来自登录态。
     */
    @GetMapping("/crm/customers")
    public ApiResponse<List<Map<String, Object>>> customers(Authentication authentication,
                                                            @RequestParam(required = false) String keyword) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantCustomers(context.getTenantId(), keyword,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 分页查询客户列表，租户范围始终来自登录态，避免前端伪造 tenantId 切换数据范围。
     */
    @GetMapping("/crm/customers/page")
    public ApiResponse<Map<String, Object>> customersPage(Authentication authentication,
                                                           @RequestParam(required = false) String keyword,
                                                           @RequestParam(required = false) String priority,
                                                           @RequestParam(defaultValue = "1") long page,
                                                           @RequestParam(defaultValue = "10") long pageSize) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantCustomersPage(context.getTenantId(),
                keyword, priority, page, pageSize, context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导出当前租户客户列表，导出前由服务层校验当前套餐功能开关。
     */
    @GetMapping("/crm/customers/export")
    public ApiResponse<Map<String, Object>> exportCustomers(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.export");
        return ApiResponse.success(queryService.exportTenantCustomers(context.getTenantId(),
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
        return ApiResponse.success(queryService.importTenantCustomers(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询客户详情，租户编号来自登录态，避免前端通过参数读取其他企业客户。
     */
    @GetMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> customerDetail(Authentication authentication, @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantCustomerDetail(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户时间线，聚合当前租户客户创建、来源线索、联系人和商机事件。
     */
    @GetMapping("/crm/customers/{customerId}/timeline")
    public ApiResponse<List<Map<String, Object>>> customerTimeline(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantCustomerTimeline(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 新增客户内部备注，服务层按当前租户、角色和客户负责人范围校验写入权限。
     */
    @PostMapping("/crm/customers/{customerId}/notes")
    public ApiResponse<Map<String, Object>> createCustomerNote(Authentication authentication,
                                                               @PathVariable Long customerId,
                                                               @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.createTenantCustomerNote(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), customerId, body));
    }

    /**
     * 查询当前租户销售商机列表，商机属于付费 CRM 能力，读取范围仍按当前角色的数据权限控制。
     */
    @GetMapping("/crm/opportunities")
    public ApiResponse<List<Map<String, Object>>> opportunities(Authentication authentication,
                                                                @RequestParam(required = false) String stage,
                                                                @RequestParam(required = false) String status,
                                                                @RequestParam(required = false) Long ownerUserId,
                                                                @RequestParam(required = false) Integer minAmountCent,
                                                                @RequestParam(required = false) Integer maxAmountCent,
                                                                @RequestParam(required = false) String expectedCloseStart,
                                                                @RequestParam(required = false) String expectedCloseEnd) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantOpportunities(context.getTenantId(), stage, status,
                ownerUserId, minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 创建当前租户销售商机，客户、负责人和租户边界都由服务端校验。
     */
    @PostMapping("/crm/opportunities")
    public ApiResponse<Map<String, Object>> createOpportunity(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.opportunity.manage");
        return ApiResponse.success(queryService.createTenantOpportunity(context.getTenantId(),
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
        return ApiResponse.success(queryService.updateTenantOpportunityStage(context.getTenantId(),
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
        return ApiResponse.success(queryService.updateTenantOpportunity(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), opportunityId, body));
    }

    /**
     * 查询当前租户跟进任务，普通销售只能看到本人任务，主管可按负责人查看团队任务。
     */
    @GetMapping("/crm/follow-tasks")
    public ApiResponse<List<Map<String, Object>>> followTasks(Authentication authentication,
                                                              @RequestParam(required = false) String scope,
                                                              @RequestParam(required = false) Long ownerUserId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantFollowTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), scope, ownerUserId));
    }

    /**
     * 创建当前租户跟进任务，租户来自登录态，负责人和来源对象由服务端校验。
     */
    @PostMapping("/crm/follow-tasks")
    public ApiResponse<Map<String, Object>> createFollowTask(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(queryService.createTenantFollowTask(context.getTenantId(),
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
        return ApiResponse.success(queryService.completeTenantFollowTask(context.getTenantId(),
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
        return ApiResponse.success(queryService.postponeTenantFollowTask(context.getTenantId(),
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
        return ApiResponse.success(queryService.closeTenantFollowTask(context.getTenantId(),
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
        return ApiResponse.success(queryService.reopenTenantFollowTask(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), taskId));
    }

    /**
     * 查询当前租户销售工作台，基础版返回漏斗和待办，专业版额外返回团队业绩与逾期风险指标。
     */
    @GetMapping("/crm/sales-workbench")
    public ApiResponse<Map<String, Object>> salesWorkbench(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantSalesWorkbench(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前租户重点客户视图，客户范围由登录态租户和角色负责人范围决定。
     */
    @GetMapping("/crm/priority-customers")
    public ApiResponse<List<Map<String, Object>>> priorityCustomers(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantPriorityCustomers(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 为当前可见重点客户生成跟进任务，不接受前端传入客户编号以避免绕过服务端范围。
     */
    @PostMapping("/crm/priority-customers/follow-tasks")
    public ApiResponse<Map<String, Object>> createPriorityCustomerFollowTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(queryService.createPriorityCustomerFollowTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询当前租户自动化执行日志，规则筛选只能作为当前租户日志内的附加条件。
     */
    @GetMapping("/crm/automation-execution-logs")
    public ApiResponse<List<Map<String, Object>>> automationExecutionLogs(Authentication authentication,
                                                                         @RequestParam(required = false) String ruleCode) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantAutomationExecutionLogs(context.getTenantId(), ruleCode));
    }

    /**
     * 查询当前租户 CRM 工作台设置，长期未跟进阈值和销售目标都只读取登录态租户配置。
     */
    @GetMapping("/crm/settings")
    public ApiResponse<Map<String, Object>> crmSettings(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantCrmSettings(context.getTenantId()));
    }

    /**
     * 更新当前租户 CRM 工作台设置，权限校验后由服务端按登录态租户写入。
     */
    @PatchMapping("/crm/settings")
    public ApiResponse<Map<String, Object>> updateCrmSettings(Authentication authentication,
                                                             @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(queryService.updateTenantCrmSettings(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 查询当前租户成员月度销售目标，目标范围由登录态角色决定，前端不能传入租户编号。
     */
    @GetMapping("/crm/member-sales-targets")
    public ApiResponse<List<Map<String, Object>>> memberSalesTargets(Authentication authentication,
                                                                    @RequestParam(required = false) String targetMonth) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantMemberSalesTargets(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), targetMonth));
    }

    /**
     * 保存当前租户成员月度销售目标，服务层会校验目标成员归属和普通成员只能维护本人。
     */
    @PatchMapping("/crm/member-sales-targets")
    public ApiResponse<List<Map<String, Object>>> saveMemberSalesTargets(Authentication authentication,
                                                                        @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        String targetMonth = body == null || body.get("targetMonth") == null ? null : String.valueOf(body.get("targetMonth"));
        List<Map<String, Object>> targets = body == null ? null : (List<Map<String, Object>>) body.get("targets");
        return ApiResponse.success(queryService.saveTenantMemberSalesTargets(context.getTenantId(),
                context.getUserId(), context.getRoleCode(), targetMonth, targets));
    }

    /**
     * 为当前租户长期未跟进客户生成跟进任务，客户范围和负责人归属由服务端登录态收敛。
     */
    @PostMapping("/crm/sales-workbench/stale-customers/follow-tasks")
    public ApiResponse<Map<String, Object>> createStaleCustomerFollowTasks(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.follow.manage");
        return ApiResponse.success(queryService.createStaleCustomerFollowTasks(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板汇总指标，服务层会校验套餐权益并按当前角色收敛数据范围。
     */
    @GetMapping("/crm/boss-dashboard/summary")
    public ApiResponse<Map<String, Object>> bossDashboardSummary(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantBossDashboardSummary(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板成员排行，普通成员只能读取本人范围。
     */
    @GetMapping("/crm/boss-dashboard/member-ranking")
    public ApiResponse<List<Map<String, Object>>> bossDashboardMemberRanking(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantBossDashboardMemberRanking(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板转化统计，租户和负责人范围都由登录态决定。
     */
    @GetMapping("/crm/boss-dashboard/conversion-stats")
    public ApiResponse<Map<String, Object>> bossDashboardConversionStats(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantBossDashboardConversionStats(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询专业版老板看板输单原因统计，用于解释商机流失原因。
     */
    @GetMapping("/crm/boss-dashboard/loss-reasons")
    public ApiResponse<List<Map<String, Object>>> bossDashboardLossReasons(Authentication authentication) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantBossDashboardLossReasonStats(context.getTenantId(),
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 查询客户联系人列表，租户编号来自登录态，客户归属由服务层按当前租户校验。
     */
    @GetMapping("/crm/customers/{customerId}/contacts")
    public ApiResponse<List<Map<String, Object>>> customerContacts(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        return ApiResponse.success(queryService.tenantCustomerContacts(context.getTenantId(), customerId,
                context.getUserId(), context.getRoleCode()));
    }

    /**
     * 导出当前租户指定客户的联系人 CSV，客户归属和联系人范围都由登录态租户限定。
     */
    @GetMapping("/crm/customers/{customerId}/contacts/export")
    public ApiResponse<Map<String, Object>> exportCustomerContacts(Authentication authentication,
                                                                   @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.export");
        return ApiResponse.success(queryService.exportTenantCustomerContacts(context.getTenantId(),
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
        return ApiResponse.success(queryService.importTenantCustomerContacts(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 新增客户联系人，客户必须属于当前租户，前端传入的 tenantId 或 customerId 不参与归属判断。
     */
    @PostMapping("/crm/customers/{customerId}/contacts")
    public ApiResponse<Map<String, Object>> createCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(queryService.createTenantCustomerContact(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 编辑客户联系人，租户编号来自登录态，服务层会同时校验客户和联系人都属于当前租户。
     */
    @PatchMapping("/crm/customers/{customerId}/contacts/{contactId}")
    public ApiResponse<Map<String, Object>> updateCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @PathVariable Long contactId,
                                                                  @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(queryService.updateTenantCustomerContact(context.getTenantId(),
                context.getUserId(), customerId, contactId, body));
    }

    /**
     * 删除客户联系人，删除范围由当前登录态租户、客户编号和联系人编号共同限定。
     */
    @DeleteMapping("/crm/customers/{customerId}/contacts/{contactId}")
    public ApiResponse<Map<String, Object>> deleteCustomerContact(Authentication authentication,
                                                                  @PathVariable Long customerId,
                                                                  @PathVariable Long contactId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "contact.manage");
        return ApiResponse.success(queryService.deleteTenantCustomerContact(context.getTenantId(),
                context.getUserId(), customerId, contactId));
    }

    /**
     * 直接新增客户，租户编号来自登录态，并由服务层完成容量和负责人归属校验。
     */
    @PostMapping("/crm/customers")
    public ApiResponse<Map<String, Object>> createCustomer(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(queryService.createTenantCustomer(context.getTenantId(),
                context.getUserId(), body));
    }

    /**
     * 编辑客户基础资料，租户编号来自登录态，负责人变更由服务层校验成员归属。
     */
    @PatchMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> updateCustomer(Authentication authentication,
                                                           @PathVariable Long customerId,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "crm.customer.manage");
        return ApiResponse.success(queryService.updateTenantCustomer(context.getTenantId(),
                context.getUserId(), customerId, body));
    }

    /**
     * 删除直接新增客户，租户编号来自登录态，服务层会保护线索转化客户的追溯链路。
     */
    @DeleteMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> deleteCustomer(Authentication authentication, @PathVariable Long customerId) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "customer.delete");
        return ApiResponse.success(queryService.deleteTenantCustomer(context.getTenantId(),
                context.getUserId(), customerId));
    }

    /**
     * 查询可购买套餐列表。
     */
    @GetMapping("/billing/plans")
    public ApiResponse<List<Map<String, Object>>> plans() {
        return ApiResponse.success(queryService.plans());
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
     * 创建套餐订单，租户编号来自 JWT，金额由服务端套餐配置决定，避免前端伪造价格。
     */
    @PostMapping("/billing/orders")
    public ApiResponse<Map<String, Object>> createOrder(Authentication authentication, @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(queryService.createTenantOrder(context.getTenantId(), body));
    }

    /**
     * 创建当前订阅套餐的续费订单，套餐编码由服务端订阅记录决定，避免前端篡改续费金额。
     */
    @PostMapping("/billing/renewal-orders")
    public ApiResponse<Map<String, Object>> createRenewalOrder(Authentication authentication,
                                                              @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(queryService.createTenantRenewalOrder(context.getTenantId(), body));
    }

    /**
     * 查询当前租户账单订单详情，订单号必须归属于登录态租户，供 mock 支付页展示待支付信息。
     */
    @GetMapping("/billing/orders/{orderNo}")
    public ApiResponse<Map<String, Object>> billingOrderDetail(Authentication authentication,
                                                               @PathVariable String orderNo) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(queryService.tenantBillingOrderDetail(context.getTenantId(), orderNo));
    }

    /**
     * 模拟订单支付成功，真实更新订单状态并激活当前租户订阅。
     */
    @PostMapping("/billing/orders/{orderNo}/pay-success")
    public ApiResponse<Map<String, Object>> payOrderSuccess(Authentication authentication,
                                                            @PathVariable String orderNo,
                                                            @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(queryService.markTenantOrderPaid(context.getTenantId(),
                context.getUserId(), orderNo, body));
    }

    /**
     * 模拟订单支付失败，真实更新订单失败状态并保留失败原因摘要。
     */
    @PostMapping("/billing/orders/{orderNo}/pay-failed")
    public ApiResponse<Map<String, Object>> payOrderFailed(Authentication authentication,
                                                           @PathVariable String orderNo,
                                                           @RequestBody Map<String, Object> body) {
        TenantContext context = tenantContext(authentication);
        requireTenantPermission(context, "billing.manage");
        return ApiResponse.success(queryService.markTenantOrderFailed(context.getTenantId(),
                context.getUserId(), orderNo, body));
    }

    /**
     * 租户关键操作统一走服务端权限断言，前端菜单隐藏只作为体验优化。
     */
    private void requireTenantPermission(TenantContext context, String permissionCode) {
        rbacPermissionService.requirePermission("tenant", context.getRoleCode(), permissionCode);
    }
}
