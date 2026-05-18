package com.aicode.saas.api;

import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.CurrentUser;
import com.aicode.saas.security.LoginUser;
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

    /**
     * 注入查询服务，用于返回租户后台首批页面数据。
     */
    public TenantConsoleController(SaasConsoleQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * 查询当前租户摘要，供工作台展示套餐和使用量。
     */
    @GetMapping("/current")
    public ApiResponse<Map<String, Object>> current(Authentication authentication) {
        LoginUser user = (LoginUser) authentication.getPrincipal();
        return ApiResponse.success(queryService.currentTenant(user.getTenantId()));
    }

    /**
     * 查询租户经营看板摘要，入口会校验当前套餐是否开通数据看板。
     */
    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard(Authentication authentication) {
        return ApiResponse.success(queryService.tenantDashboard(CurrentUser.tenantId(authentication)));
    }

    /**
     * 维护当前企业基础资料，租户编号来自登录态，前端传入的 tenantId 不参与更新范围判断。
     */
    @PatchMapping("/current")
    public ApiResponse<Map<String, Object>> updateCurrent(Authentication authentication,
                                                          @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updateCurrentTenantProfile(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), body));
    }

    /**
     * 查询租户成员列表。
     */
    @GetMapping("/members")
    public ApiResponse<List<Map<String, Object>>> members(Authentication authentication) {
        return ApiResponse.success(queryService.tenantMembers(CurrentUser.tenantId(authentication)));
    }

    /**
     * 邀请租户成员，租户编号来自登录态，并由服务层完成容量校验和真实成员关系写入。
     */
    @PostMapping("/members")
    public ApiResponse<Map<String, Object>> inviteMember(Authentication authentication, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.inviteTenantMember(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), body));
    }

    /**
     * 启用或停用成员，租户编号来自登录态，避免跨企业修改成员状态。
     */
    @PatchMapping("/members/{memberId}/status")
    public ApiResponse<Map<String, Object>> updateMemberStatus(Authentication authentication,
                                                               @PathVariable Long memberId,
                                                               @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updateTenantMemberStatus(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), memberId, body));
    }

    /**
     * 调整成员角色，租户编号来自登录态，后续 RBAC 将基于角色编码计算权限。
     */
    @PatchMapping("/members/{memberId}/role")
    public ApiResponse<Map<String, Object>> updateMemberRole(Authentication authentication,
                                                             @PathVariable Long memberId,
                                                             @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updateTenantMemberRole(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), memberId, body));
    }

    /**
     * 查询租户线索列表，可按线索名称或来源搜索，租户范围始终来自登录态。
     */
    @GetMapping("/crm/leads")
    public ApiResponse<List<Map<String, Object>>> leads(Authentication authentication,
                                                        @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.tenantLeads(CurrentUser.tenantId(authentication), keyword));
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
                                                      @RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.success(queryService.tenantLeadsPage(CurrentUser.tenantId(authentication),
                keyword, status, source, ownerUserId, page, pageSize));
    }

    /**
     * 新增线索，租户和负责人都来自当前登录态，防止前端伪造业务归属。
     */
    @PostMapping("/crm/leads")
    public ApiResponse<Map<String, Object>> createLead(Authentication authentication, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.createTenantLead(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), body));
    }

    /**
     * 编辑线索基础信息，租户编号与操作者都来自登录态，避免跨企业修改。
     */
    @PatchMapping("/crm/leads/{leadId}")
    public ApiResponse<Map<String, Object>> updateLead(Authentication authentication,
                                                       @PathVariable Long leadId,
                                                       @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updateTenantLead(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), leadId, body));
    }

    /**
     * 删除未转化线索，租户编号来自登录态，避免误删其他企业销售数据。
     */
    @DeleteMapping("/crm/leads/{leadId}")
    public ApiResponse<Map<String, Object>> deleteLead(Authentication authentication, @PathVariable Long leadId) {
        return ApiResponse.success(queryService.deleteTenantLead(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), leadId));
    }

    /**
     * 查询当前租户线索跟进记录，线索归属先由服务端租户边界校验。
     */
    @GetMapping("/crm/leads/{leadId}/follow-records")
    public ApiResponse<List<Map<String, Object>>> leadFollowRecords(Authentication authentication,
                                                                    @PathVariable Long leadId) {
        return ApiResponse.success(queryService.tenantLeadFollowRecords(CurrentUser.tenantId(authentication), leadId));
    }

    /**
     * 新增当前租户线索跟进记录，租户、线索和操作者都来自服务端可信上下文。
     */
    @PostMapping("/crm/leads/{leadId}/follow-records")
    public ApiResponse<Map<String, Object>> createLeadFollowRecord(Authentication authentication,
                                                                   @PathVariable Long leadId,
                                                                   @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.createTenantLeadFollowRecord(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), leadId, body));
    }

    /**
     * 分配线索负责人，后续落库时需要校验负责人必须属于当前租户。
     */
    @PostMapping("/crm/leads/{leadId}/assign")
    public ApiResponse<Map<String, Object>> assignLead(Authentication authentication, @PathVariable Long leadId, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.assignTenantLead(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), leadId, body));
    }

    /**
     * 线索转客户接口，在当前租户边界内写客户表并更新原线索状态。
     */
    @PostMapping("/crm/leads/{leadId}/convert")
    public ApiResponse<Map<String, Object>> convertLead(Authentication authentication, @PathVariable Long leadId, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.convertTenantLead(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), leadId, body));
    }

    /**
     * 查询客户列表，可按客户名称或联系人搜索，租户范围始终来自登录态。
     */
    @GetMapping("/crm/customers")
    public ApiResponse<List<Map<String, Object>>> customers(Authentication authentication,
                                                            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(queryService.tenantCustomers(CurrentUser.tenantId(authentication), keyword));
    }

    /**
     * 分页查询客户列表，租户范围始终来自登录态，避免前端伪造 tenantId 切换数据范围。
     */
    @GetMapping("/crm/customers/page")
    public ApiResponse<Map<String, Object>> customersPage(Authentication authentication,
                                                          @RequestParam(required = false) String keyword,
                                                          @RequestParam(defaultValue = "1") long page,
                                                          @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.success(queryService.tenantCustomersPage(CurrentUser.tenantId(authentication),
                keyword, page, pageSize));
    }

    /**
     * 导出当前租户客户列表，导出前由服务层校验当前套餐功能开关。
     */
    @GetMapping("/crm/customers/export")
    public ApiResponse<Map<String, Object>> exportCustomers(Authentication authentication) {
        return ApiResponse.success(queryService.exportTenantCustomers(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication)));
    }

    /**
     * 查询客户详情，租户编号来自登录态，避免前端通过参数读取其他企业客户。
     */
    @GetMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> customerDetail(Authentication authentication, @PathVariable Long customerId) {
        return ApiResponse.success(queryService.tenantCustomerDetail(CurrentUser.tenantId(authentication), customerId));
    }

    /**
     * 直接新增客户，租户编号来自登录态，并由服务层完成容量和负责人归属校验。
     */
    @PostMapping("/crm/customers")
    public ApiResponse<Map<String, Object>> createCustomer(Authentication authentication,
                                                           @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.createTenantCustomer(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), body));
    }

    /**
     * 编辑客户基础资料，租户编号来自登录态，负责人变更由服务层校验成员归属。
     */
    @PatchMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> updateCustomer(Authentication authentication,
                                                           @PathVariable Long customerId,
                                                           @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.updateTenantCustomer(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), customerId, body));
    }

    /**
     * 删除直接新增客户，租户编号来自登录态，服务层会保护线索转化客户的追溯链路。
     */
    @DeleteMapping("/crm/customers/{customerId}")
    public ApiResponse<Map<String, Object>> deleteCustomer(Authentication authentication, @PathVariable Long customerId) {
        return ApiResponse.success(queryService.deleteTenantCustomer(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), customerId));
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
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", CurrentUser.tenantId(authentication));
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
        return ApiResponse.success(queryService.createTenantOrder(CurrentUser.tenantId(authentication), body));
    }

    /**
     * 模拟订单支付成功，真实更新订单状态并激活当前租户订阅。
     */
    @PostMapping("/billing/orders/{orderNo}/pay-success")
    public ApiResponse<Map<String, Object>> payOrderSuccess(Authentication authentication,
                                                            @PathVariable String orderNo,
                                                            @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.markTenantOrderPaid(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), orderNo, body));
    }

    /**
     * 模拟订单支付失败，真实更新订单失败状态并保留失败原因摘要。
     */
    @PostMapping("/billing/orders/{orderNo}/pay-failed")
    public ApiResponse<Map<String, Object>> payOrderFailed(Authentication authentication,
                                                           @PathVariable String orderNo,
                                                           @RequestBody Map<String, Object> body) {
        return ApiResponse.success(queryService.markTenantOrderFailed(CurrentUser.tenantId(authentication),
                CurrentUser.userId(authentication), orderNo, body));
    }
}
