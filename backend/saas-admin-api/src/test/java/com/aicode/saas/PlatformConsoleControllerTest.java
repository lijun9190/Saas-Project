package com.aicode.saas;

import com.aicode.saas.api.PlatformConsoleController;
import com.aicode.saas.common.ApiResponse;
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
import com.aicode.saas.service.PlatformTenantCommandService;
import com.aicode.saas.service.PlatformTenantDeliveryService;
import com.aicode.saas.service.PlatformTenantLifecycleService;
import com.aicode.saas.service.PlatformTenantOpsChecklistService;
import com.aicode.saas.service.PlatformTenantOpsNoteService;
import com.aicode.saas.service.PlatformTenantQueryService;
import com.aicode.saas.service.PlatformTenantUsageHealthService;
import com.aicode.saas.service.PlatformUserCommandService;
import com.aicode.saas.service.PlatformUserQueryService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBillingService;
import com.aicode.saas.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台控制器测试，验证平台后台入口逐步改为直接依赖独立业务服务。
 */
class PlatformConsoleControllerTest {

    /**
     * 验证平台控制器公开构造器不再接收旧控制台巨型门面，避免平台后台继续形成隐性兼容依赖。
     */
    @Test
    void shouldNotExposeLegacyFacadeConstructorInPlatformController() {
        boolean hasLegacyFacadeConstructor = Arrays.stream(PlatformConsoleController.class.getConstructors())
                .anyMatch(constructor -> Arrays.asList(constructor.getParameterTypes())
                        .stream()
                        .anyMatch(type -> "com.aicode.saas.service.SaasConsoleQueryService".equals(type.getName())));

        assertEquals(false, hasLegacyFacadeConstructor);
    }

    /**
     * 验证套餐列表接口直接调用平台套餐查询服务，不再经过旧控制台巨型门面转发。
     */
    @Test
    void shouldLoadPlansFromDedicatedPlanQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformPlanQueryService planQueryService = mock(PlatformPlanQueryService.class);
        PlatformPlanCommandService planCommandService = mock(PlatformPlanCommandService.class);
        List<Map<String, Object>> plans = Collections.singletonList(map("code", "basic", "name", "基础版"));
        when(planQueryService.plans()).thenReturn(plans);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                planQueryService, planCommandService, mock(PlatformUserQueryService.class),
                mock(PlatformUserCommandService.class), mock(PlatformOrderQueryService.class),
                mock(PlatformOrderCommandService.class), mock(PlatformPaymentOperationsQueryService.class),
                mock(PlatformProductionHealthService.class), mock(PlatformSubscriptionExpiryQueryService.class),
                mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.plans();

        assertEquals(plans, response.getData());
        verify(planQueryService).plans();
    }

    /**
     * 验证套餐更新接口直接调用平台套餐命令服务，操作者仍来自服务端认证上下文。
     */
    @Test
    void shouldUpdatePlanFromDedicatedPlanCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformPlanQueryService planQueryService = mock(PlatformPlanQueryService.class);
        PlatformPlanCommandService planCommandService = mock(PlatformPlanCommandService.class);
        Map<String, Object> body = map("name", "基础版 Plus");
        Map<String, Object> updated = map("code", "basic", "name", "基础版 Plus");
        when(planCommandService.updatePlatformPlan(2L, "basic", body)).thenReturn(updated);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                planQueryService, planCommandService, mock(PlatformUserQueryService.class),
                mock(PlatformUserCommandService.class), mock(PlatformOrderQueryService.class),
                mock(PlatformOrderCommandService.class), mock(PlatformPaymentOperationsQueryService.class),
                mock(PlatformProductionHealthService.class), mock(PlatformSubscriptionExpiryQueryService.class),
                mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                new LoginUser(2L, null, "platform@example.com", "platform", "platform_admin"), "N/A");

        ApiResponse<Map<String, Object>> response = controller.updatePlan(authentication, "basic", body);

        assertEquals(updated, response.getData());
        verify(planCommandService).updatePlatformPlan(2L, "basic", body);
    }

    /**
     * 验证正式商用套餐创建入口传递平台身份、角色和请求体到套餐服务。
     */
    @Test
    void shouldCreateCommercialPlanFromPlatformService() {
        CommercialPlanService commercialPlanService = mock(CommercialPlanService.class);
        Map<String, Object> body = map("code", "growth", "name", "增长版");
        Map<String, Object> created = map("code", "growth", "name", "增长版");
        when(commercialPlanService.createPlan(2L, "platform", "platform_admin", body)).thenReturn(created);
        PlatformConsoleController controller = new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));
        controller.setCommercialPlanService(commercialPlanService);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                new LoginUser(2L, null, "platform@example.com", "platform", "platform_admin"), "N/A");

        ApiResponse<Map<String, Object>> response = controller.createPlan(authentication, body);

        assertEquals(created, response.getData());
        verify(commercialPlanService).createPlan(2L, "platform", "platform_admin", body);
    }

    /**
     * 验证正式商用权益维护入口传递平台身份、角色、套餐编码和请求体到权益服务。
     */
    @Test
    void shouldSaveCommercialPlanEntitlementFromPlatformService() {
        CommercialEntitlementService entitlementService = mock(CommercialEntitlementService.class);
        Map<String, Object> body = map("entitlementCode", "automation.enabled", "entitlementName", "自动化");
        Map<String, Object> saved = map("planCode", "growth", "entitlementCode", "automation.enabled");
        when(entitlementService.savePlanEntitlement(2L, "platform", "platform_admin", "growth", body))
                .thenReturn(saved);
        PlatformConsoleController controller = new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));
        controller.setCommercialEntitlementService(entitlementService);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                new LoginUser(2L, null, "platform@example.com", "platform", "platform_admin"), "N/A");

        ApiResponse<Map<String, Object>> response =
                controller.savePlanEntitlement(authentication, "growth", body);

        assertEquals(saved, response.getData());
        verify(entitlementService).savePlanEntitlement(2L, "platform", "platform_admin", "growth", body);
    }

    /**
     * 验证正式商用订阅入口透传平台身份和租户编号到订阅服务，不触发旧在线支付链路。
     */
    @Test
    void shouldExposeCommercialSubscriptionOperationsFromPlatformService() {
        CommercialSubscriptionService subscriptionService = mock(CommercialSubscriptionService.class);
        List<Map<String, Object>> subscriptions = Collections.singletonList(map("tenantId", 88L,
                "planCode", "growth", "status", "trialing"));
        List<Map<String, Object>> history = Collections.singletonList(map("tenantId", 88L,
                "fromStatus", "trialing", "toStatus", "formal"));
        Map<String, Object> convertBody = map("planCode", "growth", "reason", "试点验收通过");
        Map<String, Object> statusBody = map("status", "suspended", "reason", "客户申请暂停");
        Map<String, Object> converted = map("tenantId", 88L, "status", "formal");
        Map<String, Object> changed = map("tenantId", 88L, "status", "suspended");
        when(subscriptionService.subscriptionExpiryWorklist("platform", "platform_admin"))
                .thenReturn(subscriptions);
        when(subscriptionService.subscriptionStatusHistory("platform", "platform_admin", 88L))
                .thenReturn(history);
        when(subscriptionService.convertPilotToFormal(2L, "platform", "platform_admin", 88L, convertBody))
                .thenReturn(converted);
        when(subscriptionService.changeSubscriptionStatus(2L, "platform", "platform_admin", 88L, statusBody))
                .thenReturn(changed);
        PlatformConsoleController controller = new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));
        controller.setCommercialSubscriptionService(subscriptionService);

        ApiResponse<List<Map<String, Object>>> listResponse =
                controller.commercialSubscriptions(platformAuthentication());
        ApiResponse<List<Map<String, Object>>> historyResponse =
                controller.commercialSubscriptionStatusHistory(platformAuthentication(), 88L);
        ApiResponse<Map<String, Object>> convertResponse =
                controller.convertCommercialSubscriptionToFormal(platformAuthentication(), 88L, convertBody);
        ApiResponse<Map<String, Object>> statusResponse =
                controller.updateCommercialSubscriptionStatus(platformAuthentication(), 88L, statusBody);

        assertEquals(subscriptions, listResponse.getData());
        assertEquals(history, historyResponse.getData());
        assertEquals(converted, convertResponse.getData());
        assertEquals(changed, statusResponse.getData());
        verify(subscriptionService).subscriptionExpiryWorklist("platform", "platform_admin");
        verify(subscriptionService).subscriptionStatusHistory("platform", "platform_admin", 88L);
        verify(subscriptionService).convertPilotToFormal(2L, "platform", "platform_admin", 88L, convertBody);
        verify(subscriptionService).changeSubscriptionStatus(2L, "platform", "platform_admin", 88L, statusBody);
    }

    /**
     * 验证平台商业运营入口透传订阅、用量、内部账单和商务跟进服务，保持内部商用边界。
     */
    @Test
    void shouldExposeCommercialBillingWorkbenchOperationsFromPlatformServices() {
        CommercialSubscriptionService subscriptionService = mock(CommercialSubscriptionService.class);
        CommercialUsageMeterService usageMeterService = mock(CommercialUsageMeterService.class);
        InternalBillService internalBillService = mock(InternalBillService.class);
        CommercialFollowupService followupService = mock(CommercialFollowupService.class);
        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        List<Map<String, Object>> subscriptions = Collections.singletonList(map("tenantId", 88L, "status", "formal"));
        Map<String, Object> usage = map("tenantId", 88L, "rows", Collections.emptyList());
        List<Map<String, Object>> bills = Collections.singletonList(map("id", 41L, "status", "pending_confirm"));
        List<Map<String, Object>> followups = Collections.singletonList(map("id", 51L, "todoStatus", "pending"));
        Map<String, Object> billBody = map("subscriptionId", 31L);
        Map<String, Object> billBodyWithTenant = map("subscriptionId", 31L, "tenantId", 88L);
        Map<String, Object> reasonBody = map("reason", "商务确认");
        Map<String, Object> followupBody = map("tenantId", 88L, "content", "跟进升级");
        Map<String, Object> todoBody = map("pendingItems", "确认账期");
        Map<String, Object> createdBill = map("id", 41L, "tenantId", 88L);
        Map<String, Object> confirmedBill = map("id", 41L, "status", "confirmed");
        Map<String, Object> voidedBill = map("id", 41L, "status", "voided");
        Map<String, Object> createdFollowup = map("id", 51L, "platformSide", true);
        Map<String, Object> billFollowup = map("internalBillId", 41L, "notRealInvoice", true);
        when(subscriptionService.subscriptionExpiryWorklist("platform", "platform_operator")).thenReturn(subscriptions);
        when(usageMeterService.platformTenantUsageSummary(88L)).thenReturn(usage);
        when(internalBillService.internalBills("platform", "platform_operator", 88L)).thenReturn(bills);
        when(followupService.followups("platform", "platform_operator", 88L)).thenReturn(followups);
        when(internalBillService.createBill(2L, "platform", "platform_operator", billBodyWithTenant))
                .thenReturn(createdBill);
        when(internalBillService.confirmBill(2L, "platform", "platform_operator", 41L, reasonBody))
                .thenReturn(confirmedBill);
        when(internalBillService.voidBill(2L, "platform", "platform_operator", 41L, reasonBody))
                .thenReturn(voidedBill);
        when(followupService.createFollowup(2L, "platform", "platform_operator", followupBody))
                .thenReturn(createdFollowup);
        when(invoiceService.createPendingBillFollowupTodo(2L, "platform", "platform_operator", 41L, todoBody))
                .thenReturn(billFollowup);
        PlatformConsoleController controller = new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));
        controller.setCommercialSubscriptionService(subscriptionService);
        controller.setCommercialUsageMeterService(usageMeterService);
        controller.setInternalBillService(internalBillService);
        controller.setCommercialFollowupService(followupService);
        controller.setCommercialInvoiceService(invoiceService);

        ApiResponse<Map<String, Object>> workbench =
                controller.commercialBillingWorkbench(platformOperatorAuthentication());
        ApiResponse<Map<String, Object>> usageResponse =
                controller.tenantCommercialUsage(platformOperatorAuthentication(), 88L);
        ApiResponse<List<Map<String, Object>>> billList =
                controller.tenantInternalBills(platformOperatorAuthentication(), 88L);
        ApiResponse<List<Map<String, Object>>> followupList =
                controller.tenantCommercialFollowups(platformOperatorAuthentication(), 88L);
        ApiResponse<Map<String, Object>> createdBillResponse =
                controller.createTenantInternalBill(platformOperatorAuthentication(), 88L, billBody);
        ApiResponse<Map<String, Object>> confirmedBillResponse =
                controller.confirmTenantInternalBill(platformOperatorAuthentication(), 41L, reasonBody);
        ApiResponse<Map<String, Object>> voidedBillResponse =
                controller.voidTenantInternalBill(platformOperatorAuthentication(), 41L, reasonBody);
        ApiResponse<Map<String, Object>> followupResponse =
                controller.createCommercialFollowup(platformOperatorAuthentication(), followupBody);
        ApiResponse<Map<String, Object>> billFollowupResponse =
                controller.createPendingBillFollowup(platformOperatorAuthentication(), 41L, todoBody);

        assertEquals(subscriptions, workbench.getData().get("subscriptions"));
        assertEquals(usage, usageResponse.getData());
        assertEquals(bills, billList.getData());
        assertEquals(followups, followupList.getData());
        assertEquals(createdBill, createdBillResponse.getData());
        assertEquals(confirmedBill, confirmedBillResponse.getData());
        assertEquals(voidedBill, voidedBillResponse.getData());
        assertEquals(createdFollowup, followupResponse.getData());
        assertEquals(billFollowup, billFollowupResponse.getData());
        verify(subscriptionService).subscriptionExpiryWorklist("platform", "platform_operator");
        verify(usageMeterService).platformTenantUsageSummary(88L);
        verify(internalBillService).internalBills("platform", "platform_operator", 88L);
        verify(followupService).followups("platform", "platform_operator", 88L);
        verify(internalBillService).createBill(2L, "platform", "platform_operator", billBodyWithTenant);
        verify(internalBillService).confirmBill(2L, "platform", "platform_operator", 41L, reasonBody);
        verify(internalBillService).voidBill(2L, "platform", "platform_operator", 41L, reasonBody);
        verify(followupService).createFollowup(2L, "platform", "platform_operator", followupBody);
        verify(invoiceService).createPendingBillFollowupTodo(2L, "platform", "platform_operator", 41L, todoBody);
    }

    /**
     * 验证平台用户列表接口直接调用平台用户查询服务，不再经过旧控制台巨型门面转发。
     */
    @Test
    void shouldLoadPlatformUsersFromDedicatedUserQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformUserQueryService userQueryService = mock(PlatformUserQueryService.class);
        PlatformUserCommandService userCommandService = mock(PlatformUserCommandService.class);
        List<Map<String, Object>> users = Collections.singletonList(map("userId", 7L, "email", "ops@example.com"));
        when(userQueryService.platformUsers("active", "ops")).thenReturn(users);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                userQueryService, userCommandService, mock(PlatformOrderQueryService.class),
                mock(PlatformOrderCommandService.class), mock(PlatformPaymentOperationsQueryService.class),
                mock(PlatformProductionHealthService.class), mock(PlatformSubscriptionExpiryQueryService.class),
                mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.users("active", "ops");

        assertEquals(users, response.getData());
        verify(userQueryService).platformUsers("active", "ops");
    }

    /**
     * 验证平台用户创建接口直接调用平台用户命令服务，操作者仍来自服务端认证上下文。
     */
    @Test
    void shouldCreatePlatformUserFromDedicatedUserCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformUserQueryService userQueryService = mock(PlatformUserQueryService.class);
        PlatformUserCommandService userCommandService = mock(PlatformUserCommandService.class);
        Map<String, Object> body = map("email", "ops@example.com", "name", "运营");
        Map<String, Object> created = map("userId", 7L, "email", "ops@example.com");
        when(userCommandService.createPlatformUser(2L, body)).thenReturn(created);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                userQueryService, userCommandService, mock(PlatformOrderQueryService.class),
                mock(PlatformOrderCommandService.class), mock(PlatformPaymentOperationsQueryService.class),
                mock(PlatformProductionHealthService.class), mock(PlatformSubscriptionExpiryQueryService.class),
                mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));
        Authentication authentication = platformAuthentication();

        ApiResponse<Map<String, Object>> response = controller.createUser(authentication, body);

        assertEquals(created, response.getData());
        verify(userCommandService).createPlatformUser(2L, body);
    }

    /**
     * 验证平台订单列表接口直接调用平台订单查询服务，不再经过旧控制台巨型门面转发。
     */
    @Test
    void shouldLoadPlatformOrdersFromDedicatedOrderQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOrderQueryService orderQueryService = mock(PlatformOrderQueryService.class);
        PlatformOrderCommandService orderCommandService = mock(PlatformOrderCommandService.class);
        List<Map<String, Object>> orders = Collections.singletonList(map("orderNo", "SO-1", "status", "failed"));
        when(orderQueryService.platformOrders("failed", "pending")).thenReturn(orders);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                orderQueryService, orderCommandService, mock(PlatformPaymentOperationsQueryService.class),
                mock(PlatformProductionHealthService.class), mock(PlatformSubscriptionExpiryQueryService.class),
                mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.orders("failed", "pending");

        assertEquals(orders, response.getData());
        verify(orderQueryService).platformOrders("failed", "pending");
    }

    /**
     * 验证异常订单处理接口直接调用平台订单命令服务，操作者仍来自服务端认证上下文。
     */
    @Test
    void shouldUpdateOrderHandlingFromDedicatedOrderCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOrderQueryService orderQueryService = mock(PlatformOrderQueryService.class);
        PlatformOrderCommandService orderCommandService = mock(PlatformOrderCommandService.class);
        Map<String, Object> body = map("handlingStatus", "resolved", "handlingNote", "已补偿");
        Map<String, Object> updated = map("orderNo", "SO-1", "handlingStatus", "resolved");
        when(orderCommandService.updatePlatformOrderHandlingStatus(2L, "SO-1", body)).thenReturn(updated);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                orderQueryService, orderCommandService, mock(PlatformPaymentOperationsQueryService.class),
                mock(PlatformProductionHealthService.class), mock(PlatformSubscriptionExpiryQueryService.class),
                mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.updateOrderHandling(platformAuthentication(),
                "SO-1", body);

        assertEquals(updated, response.getData());
        verify(orderCommandService).updatePlatformOrderHandlingStatus(2L, "SO-1", body);
    }

    /**
     * 验证支付对账汇总接口直接调用平台支付运营查询服务，避免继续扩大旧门面职责。
     */
    @Test
    void shouldLoadPaymentReconciliationSummaryFromDedicatedPaymentOperationsQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformPaymentOperationsQueryService paymentOperationsQueryService =
                mock(PlatformPaymentOperationsQueryService.class);
        Map<String, Object> summary = map("totalCallbackCount", 3, "issueCallbackCount", 1);
        when(paymentOperationsQueryService.platformPaymentReconciliationSummary(2L)).thenReturn(summary);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                paymentOperationsQueryService, mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.paymentReconciliationSummary(platformAuthentication());

        assertEquals(summary, response.getData());
        verify(paymentOperationsQueryService).platformPaymentReconciliationSummary(2L);
    }

    /**
     * 验证试用运营清单接口直接调用平台支付运营查询服务，保持运营检查能力独立分层。
     */
    @Test
    void shouldLoadTrialOperationChecklistFromDedicatedPaymentOperationsQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformPaymentOperationsQueryService paymentOperationsQueryService =
                mock(PlatformPaymentOperationsQueryService.class);
        Map<String, Object> checklist = map("failedPendingOrderCount", 1, "issueCallbackCount", 2);
        when(paymentOperationsQueryService.platformTrialOperationChecklist()).thenReturn(checklist);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                paymentOperationsQueryService, mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.trialOperationChecklist();

        assertEquals(checklist, response.getData());
        verify(paymentOperationsQueryService).platformTrialOperationChecklist();
    }

    /**
     * 验证生产健康快照接口直接调用平台生产健康服务，避免健康排障逻辑继续挂在旧门面上。
     */
    @Test
    void shouldLoadProductionHealthFromDedicatedHealthService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformProductionHealthService healthService = mock(PlatformProductionHealthService.class);
        Map<String, Object> health = map("status", "UP");
        when(healthService.platformProductionHealth(2L)).thenReturn(health);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), healthService,
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.health(platformAuthentication());

        assertEquals(health, response.getData());
        verify(healthService).platformProductionHealth(2L);
    }

    /**
     * 验证生产健康告警处理接口直接调用平台生产健康服务，操作者仍来自认证上下文。
     */
    @Test
    void shouldHandleProductionHealthAlertFromDedicatedHealthService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformProductionHealthService healthService = mock(PlatformProductionHealthService.class);
        Map<String, Object> body = map("operation", "close");
        Map<String, Object> result = map("alertId", 9L, "operation", "close");
        when(healthService.platformHandleProductionHealthAlert(9L, "close", 2L)).thenReturn(result);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), healthService,
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.handleHealthAlert(platformAuthentication(), 9L, body);

        assertEquals(result, response.getData());
        verify(healthService).platformHandleProductionHealthAlert(9L, "close", 2L);
    }

    /**
     * 验证平台订阅到期列表接口直接调用订阅到期查询服务，避免运营队列继续依赖旧门面。
     */
    @Test
    void shouldLoadSubscriptionExpiriesFromDedicatedExpiryQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSubscriptionExpiryQueryService expiryQueryService =
                mock(PlatformSubscriptionExpiryQueryService.class);
        List<Map<String, Object>> expiries = Collections.singletonList(map("tenantId", 8L, "expiryStatus", "soon"));
        when(expiryQueryService.platformSubscriptionExpiries(2L, "soon", "basic", "alpha")).thenReturn(expiries);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                expiryQueryService, mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.subscriptionExpiries(platformAuthentication(),
                "soon", "basic", "alpha");

        assertEquals(expiries, response.getData());
        verify(expiryQueryService).platformSubscriptionExpiries(2L, "soon", "basic", "alpha");
    }

    /**
     * 验证订阅到期提醒记录接口直接调用订阅到期命令服务，操作者仍来自认证上下文。
     */
    @Test
    void shouldRecordSubscriptionExpiryReminderFromDedicatedExpiryCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSubscriptionExpiryCommandService expiryCommandService =
                mock(PlatformSubscriptionExpiryCommandService.class);
        Map<String, Object> body = map("channel", "phone", "remark", "已联系客户");
        Map<String, Object> result = map("tenantId", 8L, "channel", "phone");
        when(expiryCommandService.recordSubscriptionExpiryReminder(2L, 8L, body)).thenReturn(result);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), expiryCommandService, mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.recordSubscriptionExpiryReminder(
                platformAuthentication(), 8L, body);

        assertEquals(result, response.getData());
        verify(expiryCommandService).recordSubscriptionExpiryReminder(2L, 8L, body);
    }

    /**
     * 验证订阅到期导出接口直接调用订阅到期查询服务，由领域服务负责生成脱敏导出内容。
     */
    @Test
    void shouldExportSubscriptionExpiriesFromDedicatedExpiryQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSubscriptionExpiryQueryService expiryQueryService =
                mock(PlatformSubscriptionExpiryQueryService.class);
        Map<String, Object> exported = map("fileName", "subscription-expiries.csv", "content", "tenantName,status");
        when(expiryQueryService.exportPlatformSubscriptionExpiries(2L, "expired", "pro", "beta"))
                .thenReturn(exported);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                expiryQueryService, mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.exportSubscriptionExpiries(platformAuthentication(),
                "expired", "pro", "beta");

        assertEquals(exported, response.getData());
        verify(expiryQueryService).exportPlatformSubscriptionExpiries(2L, "expired", "pro", "beta");
    }

    /**
     * 验证手动降级入口直接调用订阅到期命令服务，保证定时任务能力可被平台入口复用。
     */
    @Test
    void shouldDowngradeExpiredSubscriptionsFromDedicatedExpiryCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSubscriptionExpiryCommandService expiryCommandService =
                mock(PlatformSubscriptionExpiryCommandService.class);
        Map<String, Object> result = map("processedCount", 2, "downgradedCount", 1);
        when(expiryCommandService.downgradeExpiredSubscriptionsForPlatform(2L)).thenReturn(result);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), expiryCommandService, mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.downgradeExpiredSubscriptions(platformAuthentication());

        assertEquals(result, response.getData());
        verify(expiryCommandService).downgradeExpiredSubscriptionsForPlatform(2L);
    }

    /**
     * 验证批量提醒入口直接调用订阅到期命令服务，批量参数由领域服务统一校验和审计。
     */
    @Test
    void shouldRecordBatchReminderFromDedicatedExpiryCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSubscriptionExpiryCommandService expiryCommandService =
                mock(PlatformSubscriptionExpiryCommandService.class);
        Map<String, Object> body = map("tenantIds", Collections.singletonList(8L), "channel", "email");
        Map<String, Object> result = map("targetCount", 1, "channel", "email");
        when(expiryCommandService.recordSubscriptionExpiryBatchReminder(2L, body)).thenReturn(result);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), expiryCommandService, mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.recordSubscriptionExpiryBatchReminder(
                platformAuthentication(), body);

        assertEquals(result, response.getData());
        verify(expiryCommandService).recordSubscriptionExpiryBatchReminder(2L, body);
    }

    /**
     * 验证提醒历史接口直接调用订阅到期查询服务，平台运营视图不再从旧门面读取历史。
     */
    @Test
    void shouldLoadReminderHistoryFromDedicatedExpiryQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSubscriptionExpiryQueryService expiryQueryService =
                mock(PlatformSubscriptionExpiryQueryService.class);
        List<Map<String, Object>> history = Collections.singletonList(map("tenantId", 8L, "channel", "email"));
        when(expiryQueryService.platformSubscriptionExpiryReminderHistory(8L)).thenReturn(history);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                expiryQueryService, mock(PlatformSubscriptionExpiryCommandService.class), mock(TenantBillingService.class),
                mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.subscriptionExpiryReminderHistory(8L);

        assertEquals(history, response.getData());
        verify(expiryQueryService).platformSubscriptionExpiryReminderHistory(8L);
    }

    /**
     * 验证租户套餐变更预览接口直接调用租户订阅计费服务，报价逻辑不再经过旧控制台门面。
     */
    @Test
    void shouldPreviewTenantPlanChangeFromTenantBillingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantBillingService tenantBillingService = mock(TenantBillingService.class);
        Map<String, Object> body = map("targetPlanCode", "professional");
        Map<String, Object> preview = map("tenantId", 8L, "payableCent", 9900);
        when(tenantBillingService.previewPlatformTenantPlanChange(8L, body)).thenReturn(preview);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                tenantBillingService, mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.previewTenantPlanChange(8L, body);

        assertEquals(preview, response.getData());
        verify(tenantBillingService).previewPlatformTenantPlanChange(8L, body);
    }

    /**
     * 验证租户升级订单创建接口直接调用租户订阅计费服务，操作者仍来自认证上下文。
     */
    @Test
    void shouldCreateTenantUpgradeOrderFromTenantBillingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantBillingService tenantBillingService = mock(TenantBillingService.class);
        Map<String, Object> body = map("targetPlanCode", "professional");
        Map<String, Object> order = map("tenantId", 8L, "orderNo", "SO-8");
        when(tenantBillingService.createPlatformTenantUpgradeOrder(2L, 8L, body)).thenReturn(order);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                tenantBillingService, mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.createTenantUpgradeOrder(platformAuthentication(),
                8L, body);

        assertEquals(order, response.getData());
        verify(tenantBillingService).createPlatformTenantUpgradeOrder(2L, 8L, body);
    }

    /**
     * 验证手动订阅调整接口直接调用租户订阅计费服务，平台控制器只负责传递认证操作者。
     */
    @Test
    void shouldAdjustTenantSubscriptionFromTenantBillingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        TenantBillingService tenantBillingService = mock(TenantBillingService.class);
        Map<String, Object> body = map("planCode", "professional", "reason", "商务补偿");
        Map<String, Object> adjusted = map("tenantId", 8L, "planCode", "professional");
        when(tenantBillingService.manualAdjustTenantSubscription(2L, 8L, body)).thenReturn(adjusted);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                tenantBillingService, mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        ApiResponse<Map<String, Object>> response = controller.manualSubscription(platformAuthentication(), 8L, body);

        assertEquals(adjusted, response.getData());
        verify(tenantBillingService).manualAdjustTenantSubscription(2L, 8L, body);
    }

    /**
     * 验证角色授权接口拒绝非数组权限编码，避免控制器强转异常变成裸 500。
     */
    @Test
    void shouldRejectInvalidPermissionCodeBodyBeforeCallingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> controller.updateRolePermissions(platformAuthentication(), "platform_admin",
                        map("roleScope", "platform", "permissionCodes", "all")));

        assertEquals("权限编码必须是数组", exception.getMessage());
        verifyNoInteractions(rbacPermissionService);
    }

    /**
     * 验证角色授权接口拒绝空请求体，避免 body.get 空指针穿透到默认 500。
     */
    @Test
    void shouldRejectEmptyPermissionBodyBeforeCallingService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class), mock(PlatformLoginLogQueryService.class));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> controller.updateRolePermissions(platformAuthentication(), "platform_admin", null));

        assertEquals("请求体不能为空", exception.getMessage());
        verifyNoInteractions(rbacPermissionService);
    }

    /**
     * 验证平台审计日志接口直接调用平台审计查询服务，审计读模型不再挂在旧控制台门面上。
     */
    @Test
    void shouldLoadAuditLogsFromDedicatedAuditLogQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformAuditLogQueryService auditLogQueryService = mock(PlatformAuditLogQueryService.class);
        List<Map<String, Object>> logs = Collections.singletonList(map("action", "tenant.created", "actor", "平台管理员"));
        when(auditLogQueryService.auditLogs()).thenReturn(logs);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), auditLogQueryService, mock(PlatformLoginLogQueryService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.auditLogs();

        assertEquals(logs, response.getData());
        verify(auditLogQueryService).auditLogs();
    }

    /**
     * 验证平台登录日志接口直接调用平台登录日志查询服务，安全筛选参数保持原样下沉。
     */
    @Test
    void shouldLoadLoginLogsFromDedicatedLoginLogQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformLoginLogQueryService loginLogQueryService = mock(PlatformLoginLogQueryService.class);
        List<Map<String, Object>> logs = Collections.singletonList(map("loginResult", "failed", "userType", "tenant"));
        when(loginLogQueryService.loginLogs("failed", "tenant", "2026-05-01", "2026-05-27", "10.0"))
                .thenReturn(logs);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class), loginLogQueryService);

        ApiResponse<List<Map<String, Object>>> response = controller.loginLogs("failed", "tenant",
                "2026-05-01", "2026-05-27", "10.0");

        assertEquals(logs, response.getData());
        verify(loginLogQueryService).loginLogs("failed", "tenant", "2026-05-01", "2026-05-27", "10.0");
    }

    /**
     * 验证平台登录日志导出接口直接调用平台登录日志查询服务，导出审计操作者仍来自认证上下文。
     */
    @Test
    void shouldExportLoginLogsFromDedicatedLoginLogQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformLoginLogQueryService loginLogQueryService = mock(PlatformLoginLogQueryService.class);
        Map<String, Object> exported = map("filename", "platform-login-logs.csv", "count", 1);
        when(loginLogQueryService.exportPlatformLoginLogs(2L, "failed", "tenant",
                "2026-05-01", "2026-05-27", "10.0")).thenReturn(exported);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class), loginLogQueryService);

        ApiResponse<Map<String, Object>> response = controller.exportLoginLogs(platformAuthentication(), "failed",
                "tenant", "2026-05-01", "2026-05-27", "10.0");

        assertEquals(exported, response.getData());
        verify(loginLogQueryService).exportPlatformLoginLogs(2L, "failed", "tenant",
                "2026-05-01", "2026-05-27", "10.0");
    }

    /**
     * 验证平台租户详情接口直接调用平台租户查询服务，跨租户详情读取不再经过旧控制台门面。
     */
    @Test
    void shouldLoadTenantDetailFromDedicatedTenantQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantQueryService tenantQueryService = mock(PlatformTenantQueryService.class);
        Map<String, Object> detail = map("tenantId", 88L, "name", "北辰咨询");
        when(tenantQueryService.platformTenantDetail(2L, 88L)).thenReturn(detail);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), tenantQueryService, mock(PlatformTenantCommandService.class));

        ApiResponse<Map<String, Object>> response = controller.tenantDetail(platformAuthentication(), 88L);

        assertEquals(detail, response.getData());
        verify(tenantQueryService).platformTenantDetail(2L, 88L);
    }

    /**
     * 验证平台租户状态更新接口直接调用平台租户命令服务，状态校验和审计由领域服务负责。
     */
    @Test
    void shouldUpdateTenantStatusFromDedicatedTenantCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantCommandService tenantCommandService = mock(PlatformTenantCommandService.class);
        Map<String, Object> body = map("status", "inactive", "statusReason", "合同到期");
        Map<String, Object> updated = map("tenantId", 88L, "status", "inactive");
        when(tenantCommandService.updatePlatformTenantStatus(2L, 88L, body)).thenReturn(updated);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), mock(PlatformTenantQueryService.class), tenantCommandService);

        ApiResponse<Map<String, Object>> response = controller.updateTenantStatus(platformAuthentication(), 88L, body);

        assertEquals(updated, response.getData());
        verify(tenantCommandService).updatePlatformTenantStatus(2L, 88L, body);
    }

    /**
     * 验证平台租户状态历史接口直接调用平台租户查询服务，筛选参数保持原样下沉。
     */
    @Test
    void shouldLoadTenantStatusHistoryFromDedicatedTenantQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantQueryService tenantQueryService = mock(PlatformTenantQueryService.class);
        List<Map<String, Object>> history = Collections.singletonList(map("tenantId", 88L, "action", "tenant.status_changed"));
        when(tenantQueryService.platformTenantStatusHistory(88L, "inactive", "2026-05-01", "2026-05-27"))
                .thenReturn(history);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), tenantQueryService, mock(PlatformTenantCommandService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.tenantStatusHistory(88L, "inactive",
                "2026-05-01", "2026-05-27");

        assertEquals(history, response.getData());
        verify(tenantQueryService).platformTenantStatusHistory(88L, "inactive", "2026-05-01", "2026-05-27");
    }

    /**
     * 验证平台租户状态历史导出接口直接调用平台租户查询服务，导出内容复用领域服务的脱敏结果。
     */
    @Test
    void shouldExportTenantStatusHistoryFromDedicatedTenantQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantQueryService tenantQueryService = mock(PlatformTenantQueryService.class);
        Map<String, Object> exported = map("filename", "platform-tenant-88-status-history.csv", "count", 1);
        when(tenantQueryService.exportPlatformTenantStatusHistory(88L, "inactive", "2026-05-01", "2026-05-27"))
                .thenReturn(exported);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), tenantQueryService, mock(PlatformTenantCommandService.class));

        ApiResponse<Map<String, Object>> response = controller.exportTenantStatusHistory(88L, "inactive",
                "2026-05-01", "2026-05-27");

        assertEquals(exported, response.getData());
        verify(tenantQueryService).exportPlatformTenantStatusHistory(88L, "inactive", "2026-05-01", "2026-05-27");
    }

    /**
     * 验证平台租户列表接口直接调用平台租户查询服务，旧控制台门面不再承载租户列表入口。
     */
    @Test
    void shouldLoadPlatformTenantsFromDedicatedTenantQueryService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantQueryService tenantQueryService = mock(PlatformTenantQueryService.class);
        List<Map<String, Object>> tenants = Collections.singletonList(map("tenantId", 88L, "name", "测试企业"));
        when(tenantQueryService.platformTenants(2L)).thenReturn(tenants);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), tenantQueryService, mock(PlatformTenantCommandService.class));

        ApiResponse<List<Map<String, Object>>> response = controller.tenants(platformAuthentication());

        assertEquals(tenants, response.getData());
        verify(tenantQueryService).platformTenants(2L);
    }

    /**
     * 验证平台租户交付工作台接口直接调用交付服务，并传递平台角色范围和筛选参数。
     */
    @Test
    void shouldLoadPlatformTenantDeliveryWorkbenchFromDedicatedDeliveryService() {
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        List<Map<String, Object>> rows = Collections.singletonList(map("tenantId", 88L, "riskStatus", "high"));
        when(deliveryService.deliveryWorkbenchRows("platform", "platform_operator", "pending_training",
                "high", "2026-01-01 00:00:00", "2026-01-31 23:59:59", 2L)).thenReturn(rows);
        PlatformConsoleController controller = controllerWithDeliveryService(deliveryService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantDeliveryWorkbench(platformOperatorAuthentication(),
                "pending_training", "high", "2026-01-01 00:00:00", "2026-01-31 23:59:59", 2L);

        assertEquals(rows, response.getData());
        verify(deliveryService).deliveryWorkbenchRows("platform", "platform_operator", "pending_training",
                "high", "2026-01-01 00:00:00", "2026-01-31 23:59:59", 2L);
    }

    /**
     * 验证单租户交付准备度接口只返回交付服务生成的聚合摘要。
     */
    @Test
    void shouldLoadPlatformTenantDeliveryReadinessFromDedicatedDeliveryService() {
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        Map<String, Object> readiness = map("tenantId", 88L, "configurationCompletionPercent", 60);
        when(deliveryService.deliveryReadinessSummary("platform", "platform_operator", 88L)).thenReturn(readiness);
        PlatformConsoleController controller = controllerWithDeliveryService(deliveryService);

        ApiResponse<Map<String, Object>> response = controller.tenantDeliveryReadiness(platformOperatorAuthentication(), 88L);

        assertEquals(readiness, response.getData());
        verify(deliveryService).deliveryReadinessSummary("platform", "platform_operator", 88L);
    }

    /**
     * 验证平台交付状态变更接口调用交付服务，并使用服务端登录态中的操作者和角色。
     */
    @Test
    void shouldUpdatePlatformTenantDeliveryStatusFromDedicatedDeliveryService() {
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        Map<String, Object> body = map("deliveryStatus", "suspended", "reason", "客户申请暂停实施");
        Map<String, Object> updated = map("tenantId", 88L, "deliveryStatus", "suspended");
        when(deliveryService.changeDeliveryStatus(2L, "platform", "platform_operator", 88L, body)).thenReturn(updated);
        PlatformConsoleController controller = controllerWithDeliveryService(deliveryService);

        ApiResponse<Map<String, Object>> response = controller.updateTenantDeliveryStatus(platformOperatorAuthentication(),
                88L, body);

        assertEquals(updated, response.getData());
        verify(deliveryService).changeDeliveryStatus(2L, "platform", "platform_operator", 88L, body);
    }

    /**
     * 验证平台交付状态历史接口直接读取交付服务的流转记录。
     */
    @Test
    void shouldLoadPlatformTenantDeliveryStatusHistoryFromDedicatedDeliveryService() {
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        List<Map<String, Object>> history = Collections.singletonList(map("tenantId", 88L, "toStatus", "trial"));
        when(deliveryService.deliveryStatusHistory("platform", "platform_operator", 88L)).thenReturn(history);
        PlatformConsoleController controller = controllerWithDeliveryService(deliveryService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantDeliveryStatusHistory(
                platformOperatorAuthentication(), 88L);

        assertEquals(history, response.getData());
        verify(deliveryService).deliveryStatusHistory("platform", "platform_operator", 88L);
    }

    /**
     * 验证平台租户使用健康度入口直接调用使用健康度服务，并透传平台角色范围。
     */
    @Test
    void shouldLoadPlatformTenantUsageHealthRowsFromDedicatedUsageHealthService() {
        PlatformTenantUsageHealthService usageHealthService = mock(PlatformTenantUsageHealthService.class);
        PlatformTenantOpsChecklistService checklistService = mock(PlatformTenantOpsChecklistService.class);
        List<Map<String, Object>> rows = Collections.singletonList(map("tenantId", 88L, "healthLevel", "high_risk"));
        when(usageHealthService.usageHealthRows(2L, "platform", "platform_operator")).thenReturn(rows);
        PlatformConsoleController controller = controllerWithTenantOpsServices(usageHealthService, checklistService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantUsageHealth(platformOperatorAuthentication());

        assertEquals(rows, response.getData());
        verify(usageHealthService).usageHealthRows(2L, "platform", "platform_operator");
        verifyNoInteractions(checklistService);
    }

    /**
     * 验证平台租户运维检查清单入口直接调用检查清单服务，并透传租户编号和平台角色。
     */
    @Test
    void shouldLoadPlatformTenantOpsChecklistFromDedicatedChecklistService() {
        PlatformTenantUsageHealthService usageHealthService = mock(PlatformTenantUsageHealthService.class);
        PlatformTenantOpsChecklistService checklistService = mock(PlatformTenantOpsChecklistService.class);
        List<Map<String, Object>> rows = Collections.singletonList(map("checkCode", "initialization", "status", "risk"));
        when(checklistService.tenantOpsChecklist("platform", "platform_operator", 88L)).thenReturn(rows);
        PlatformConsoleController controller = controllerWithTenantOpsServices(usageHealthService, checklistService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantOpsChecklist(platformOperatorAuthentication(), 88L);

        assertEquals(rows, response.getData());
        verify(checklistService).tenantOpsChecklist("platform", "platform_operator", 88L);
        verifyNoInteractions(usageHealthService);
    }

    /**
     * 验证平台租户生命周期状态接口直接调用生命周期服务，并传递平台操作者和角色范围。
     */
    @Test
    void shouldUpdatePlatformTenantLifecycleStatusFromDedicatedLifecycleService() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        Map<String, Object> body = map("lifecycleStatus", "formal", "reason", "试用完成");
        Map<String, Object> updated = map("tenantId", 88L, "lifecycleStatus", "formal");
        when(lifecycleService.changeLifecycleStatus(2L, "platform", "platform_operator", 88L, body))
                .thenReturn(updated);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<Map<String, Object>> response = controller.updateTenantLifecycleStatus(
                platformOperatorAuthentication(), 88L, body);

        assertEquals(updated, response.getData());
        verify(lifecycleService).changeLifecycleStatus(2L, "platform", "platform_operator", 88L, body);
        verifyNoInteractions(opsNoteService);
    }

    /**
     * 验证平台租户生命周期历史接口只读取生命周期服务的内部运营流转记录。
     */
    @Test
    void shouldLoadPlatformTenantLifecycleHistoryFromDedicatedLifecycleService() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        List<Map<String, Object>> history = Collections.singletonList(map("tenantId", 88L, "toStatus", "formal"));
        when(lifecycleService.lifecycleStatusHistory("platform", "platform_operator", 88L)).thenReturn(history);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantLifecycleStatusHistory(
                platformOperatorAuthentication(), 88L);

        assertEquals(history, response.getData());
        verify(lifecycleService).lifecycleStatusHistory("platform", "platform_operator", 88L);
        verifyNoInteractions(opsNoteService);
    }

    /**
     * 验证新增平台运营备注接口调用运营备注服务，不进入租户 CRM 备注入口。
     */
    @Test
    void shouldCreatePlatformTenantOpsNoteFromDedicatedOpsNoteService() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        Map<String, Object> body = map("content", "安排管理员培训", "nextFollowAt", "2026-06-09T10:00:00");
        Map<String, Object> created = map("tenantId", 88L, "noteId", 501L);
        when(opsNoteService.createOpsNote(2L, "platform", "platform_operator", 88L, body)).thenReturn(created);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<Map<String, Object>> response = controller.createTenantOpsNote(platformOperatorAuthentication(),
                88L, body);

        assertEquals(created, response.getData());
        verify(opsNoteService).createOpsNote(2L, "platform", "platform_operator", 88L, body);
        verifyNoInteractions(lifecycleService);
    }

    /**
     * 验证运营备注列表接口直接读取平台运营备注服务。
     */
    @Test
    void shouldLoadPlatformTenantOpsNotesFromDedicatedOpsNoteService() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        List<Map<String, Object>> notes = Collections.singletonList(map("noteId", 501L, "tenantId", 88L));
        when(opsNoteService.opsNotes("platform", "platform_operator", 88L)).thenReturn(notes);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantOpsNotes(
                platformOperatorAuthentication(), 88L);

        assertEquals(notes, response.getData());
        verify(opsNoteService).opsNotes("platform", "platform_operator", 88L);
        verifyNoInteractions(lifecycleService);
    }

    /**
     * 验证更新运营备注跟进时间接口会同步同一备注的待办，不由控制器生成重复待办。
     */
    @Test
    void shouldUpdatePlatformTenantOpsNoteFollowTimeFromDedicatedOpsNoteService() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        Map<String, Object> body = map("nextFollowAt", "2026-06-10T11:30:00");
        Map<String, Object> updated = map("noteId", 501L, "nextFollowAt", "2026-06-10T11:30:00");
        when(opsNoteService.updateNextFollowAt(2L, "platform", "platform_operator", 88L, 501L, body))
                .thenReturn(updated);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<Map<String, Object>> response = controller.updateTenantOpsNoteFollowTime(
                platformOperatorAuthentication(), 88L, 501L, body);

        assertEquals(updated, response.getData());
        verify(opsNoteService).updateNextFollowAt(2L, "platform", "platform_operator", 88L, 501L, body);
    }

    /**
     * 验证平台运营待办接口透传状态筛选，逾期、已完成和已取消筛选由服务层处理。
     */
    @Test
    void shouldLoadPlatformTenantOpsTodosWithStatusFilter() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        List<Map<String, Object>> todos = Collections.singletonList(map("todoId", 601L, "status", "overdue"));
        when(opsNoteService.opsTodos("platform", "platform_operator", 88L, "overdue", null)).thenReturn(todos);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<List<Map<String, Object>>> response = controller.tenantOpsTodos(
                platformOperatorAuthentication(), 88L, "overdue");

        assertEquals(todos, response.getData());
        verify(opsNoteService).opsTodos("platform", "platform_operator", 88L, "overdue", null);
    }

    /**
     * 验证完成平台运营待办接口直接下沉到运营备注服务。
     */
    @Test
    void shouldCompletePlatformTenantOpsTodoFromDedicatedOpsNoteService() {
        PlatformTenantLifecycleService lifecycleService = mock(PlatformTenantLifecycleService.class);
        PlatformTenantOpsNoteService opsNoteService = mock(PlatformTenantOpsNoteService.class);
        Map<String, Object> completed = map("todoId", 601L, "status", "completed");
        when(opsNoteService.completeTodo(2L, "platform", "platform_operator", 88L, 601L)).thenReturn(completed);
        PlatformConsoleController controller = controllerWithLifecycleAndOpsNoteServices(lifecycleService,
                opsNoteService);

        ApiResponse<Map<String, Object>> response = controller.completeTenantOpsTodo(
                platformOperatorAuthentication(), 88L, 601L);

        assertEquals(completed, response.getData());
        verify(opsNoteService).completeTodo(2L, "platform", "platform_operator", 88L, 601L);
    }

    /**
     * 验证平台租户创建接口直接调用平台租户命令服务，创建兜底逻辑从旧控制台门面迁入租户领域服务。
     */
    @Test
    void shouldCreatePlatformTenantFromDedicatedTenantCommandService() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantCommandService tenantCommandService = mock(PlatformTenantCommandService.class);
        Map<String, Object> body = map("name", "测试企业", "planCode", "professional");
        Map<String, Object> tenant = map("tenantId", 88L, "name", "测试企业", "planCode", "professional");
        when(tenantCommandService.createPlatformTenant("测试企业", "professional")).thenReturn(tenant);
        PlatformConsoleController controller = new PlatformConsoleController(rbacPermissionService,
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), mock(PlatformTenantQueryService.class), tenantCommandService);

        ApiResponse<Map<String, Object>> response = controller.createTenant(body);

        assertEquals(tenant, response.getData());
        verify(tenantCommandService).createPlatformTenant("测试企业", "professional");
    }

    /**
     * 验证平台概览查询和导出接口直接调用平台指标服务，控制器不再通过旧门面传递指标请求。
     */
    @Test
    void shouldLoadAndExportOverviewFromDedicatedMetricsService() {
        PlatformMetricsQueryService metricsQueryService = mock(PlatformMetricsQueryService.class);
        Map<String, Object> overview = map("tenantCount", 3);
        Map<String, Object> exported = map("filename", "platform-overview.csv", "count", 7);
        when(metricsQueryService.platformOverview(2L)).thenReturn(overview);
        when(metricsQueryService.exportPlatformOverview(2L)).thenReturn(exported);
        PlatformConsoleController controller = metricsController(metricsQueryService);

        ApiResponse<Map<String, Object>> overviewResponse = controller.overview(platformAuthentication());
        ApiResponse<Map<String, Object>> exportResponse = controller.exportOverview(platformAuthentication());

        assertEquals(overview, overviewResponse.getData());
        assertEquals(exported, exportResponse.getData());
        verify(metricsQueryService).platformOverview(2L);
        verify(metricsQueryService).exportPlatformOverview(2L);
    }

    /**
     * 验证平台租户健康查询和导出接口直接调用平台指标服务，租户健康聚合不再停留在旧门面。
     */
    @Test
    void shouldLoadAndExportTenantHealthFromDedicatedMetricsService() {
        PlatformMetricsQueryService metricsQueryService = mock(PlatformMetricsQueryService.class);
        Map<String, Object> summary = map("tenantCount", 3);
        Map<String, Object> exported = map("filename", "platform-tenant-health-summary.csv", "count", 3);
        when(metricsQueryService.platformTenantHealthSummary(2L)).thenReturn(summary);
        when(metricsQueryService.exportPlatformTenantHealthSummary(2L)).thenReturn(exported);
        PlatformConsoleController controller = metricsController(metricsQueryService);

        ApiResponse<Map<String, Object>> summaryResponse = controller.tenantHealthSummary(platformAuthentication());
        ApiResponse<Map<String, Object>> exportResponse = controller.exportTenantHealthSummary(platformAuthentication());

        assertEquals(summary, summaryResponse.getData());
        assertEquals(exported, exportResponse.getData());
        verify(metricsQueryService).platformTenantHealthSummary(2L);
        verify(metricsQueryService).exportPlatformTenantHealthSummary(2L);
    }

    /**
     * 验证使用趋势查询和导出接口直接调用平台指标服务，CRM 使用聚合从控制台门面迁出。
     */
    @Test
    void shouldLoadAndExportUsageTrendFromDedicatedMetricsService() {
        PlatformMetricsQueryService metricsQueryService = mock(PlatformMetricsQueryService.class);
        Map<String, Object> summary = map("trendDays", 7);
        Map<String, Object> exported = map("filename", "platform-usage-trend-summary.csv", "count", 3);
        when(metricsQueryService.platformUsageTrendSummary(2L)).thenReturn(summary);
        when(metricsQueryService.exportPlatformUsageTrendSummary(2L)).thenReturn(exported);
        PlatformConsoleController controller = metricsController(metricsQueryService);

        ApiResponse<Map<String, Object>> summaryResponse = controller.usageTrendSummary(platformAuthentication());
        ApiResponse<Map<String, Object>> exportResponse = controller.exportUsageTrendSummary(platformAuthentication());

        assertEquals(summary, summaryResponse.getData());
        assertEquals(exported, exportResponse.getData());
        verify(metricsQueryService).platformUsageTrendSummary(2L);
        verify(metricsQueryService).exportPlatformUsageTrendSummary(2L);
    }

    /**
     * 验证留存摘要、导出和单租户留存钻取接口直接调用平台指标服务。
     */
    @Test
    void shouldLoadRetentionMetricsFromDedicatedMetricsService() {
        PlatformMetricsQueryService metricsQueryService = mock(PlatformMetricsQueryService.class);
        Map<String, Object> summary = map("retainedTenantCount", 1);
        Map<String, Object> exported = map("filename", "platform-retention-summary.csv", "count", 3);
        Map<String, Object> detail = map("tenantId", 88L, "retentionStatus", "retained");
        when(metricsQueryService.platformRetentionSummary(2L)).thenReturn(summary);
        when(metricsQueryService.exportPlatformRetentionSummary(2L)).thenReturn(exported);
        when(metricsQueryService.platformTenantRetentionDetail(2L, 88L)).thenReturn(detail);
        PlatformConsoleController controller = metricsController(metricsQueryService);

        ApiResponse<Map<String, Object>> summaryResponse = controller.retentionSummary(platformAuthentication());
        ApiResponse<Map<String, Object>> exportResponse = controller.exportRetentionSummary(platformAuthentication());
        ApiResponse<Map<String, Object>> detailResponse = controller.tenantRetentionDetail(platformAuthentication(), 88L);

        assertEquals(summary, summaryResponse.getData());
        assertEquals(exported, exportResponse.getData());
        assertEquals(detail, detailResponse.getData());
        verify(metricsQueryService).platformRetentionSummary(2L);
        verify(metricsQueryService).exportPlatformRetentionSummary(2L);
        verify(metricsQueryService).platformTenantRetentionDetail(2L, 88L);
    }

    /**
     * 构造测试 Map，保持断言关注控制器路由到哪个业务服务。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 构造接入指标服务的控制器实例，测试聚焦平台指标端点是否绕开旧控制台门面。
     */
    private PlatformConsoleController metricsController(PlatformMetricsQueryService metricsQueryService) {
        return new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), mock(PlatformTenantQueryService.class),
                mock(PlatformTenantCommandService.class), metricsQueryService);
    }

    /**
     * 创建带租户交付服务的控制器实例，测试聚焦平台交付工作台入口。
     */
    private PlatformConsoleController controllerWithDeliveryService(PlatformTenantDeliveryService deliveryService) {
        PlatformConsoleController controller = new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), mock(PlatformTenantQueryService.class),
                mock(PlatformTenantCommandService.class));
        controller.setPlatformTenantDeliveryService(deliveryService);
        return controller;
    }

    /**
     * 创建带租户运营健康度和检查清单服务的控制器实例。
     */
    private PlatformConsoleController controllerWithTenantOpsServices(PlatformTenantUsageHealthService usageHealthService,
                                                                      PlatformTenantOpsChecklistService checklistService) {
        PlatformConsoleController controller = new PlatformConsoleController(mock(RbacPermissionService.class),
                mock(PlatformPlanQueryService.class), mock(PlatformPlanCommandService.class),
                mock(PlatformUserQueryService.class), mock(PlatformUserCommandService.class),
                mock(PlatformOrderQueryService.class), mock(PlatformOrderCommandService.class),
                mock(PlatformPaymentOperationsQueryService.class), mock(PlatformProductionHealthService.class),
                mock(PlatformSubscriptionExpiryQueryService.class), mock(PlatformSubscriptionExpiryCommandService.class),
                mock(TenantBillingService.class), mock(PlatformAuditLogQueryService.class),
                mock(PlatformLoginLogQueryService.class), mock(PlatformTenantQueryService.class),
                mock(PlatformTenantCommandService.class));
        controller.setPlatformTenantUsageHealthService(usageHealthService);
        controller.setPlatformTenantOpsChecklistService(checklistService);
        return controller;
    }

    /**
     * 创建带租户生命周期和运营备注服务的控制器实例。
     */
    private PlatformConsoleController controllerWithLifecycleAndOpsNoteServices(
            PlatformTenantLifecycleService lifecycleService,
            PlatformTenantOpsNoteService opsNoteService) {
        PlatformConsoleController controller = controllerWithTenantOpsServices(
                mock(PlatformTenantUsageHealthService.class), mock(PlatformTenantOpsChecklistService.class));
        controller.setPlatformTenantLifecycleService(lifecycleService);
        controller.setPlatformTenantOpsNoteService(opsNoteService);
        return controller;
    }

    /**
     * 构造平台用户认证上下文，保持测试与 CurrentUser 的 principal 约定一致。
     */
    private Authentication platformAuthentication() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(2L, null, "platform@example.com", "platform", "platform_admin"), "N/A");
    }

    /**
     * 构造平台运营员认证上下文，用于验证控制器透传实际平台角色。
     */
    private Authentication platformOperatorAuthentication() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(2L, null, "operator@example.com", "platform", "platform_operator"), "N/A");
    }
}
