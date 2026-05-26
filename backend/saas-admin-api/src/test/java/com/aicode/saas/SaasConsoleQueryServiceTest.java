package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerScoreHistoryMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.PlatformMetricsQueryService;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.ProductionHealthAlertService;
import com.aicode.saas.service.SaasConsoleQueryService;
import com.aicode.saas.service.SubscriptionExpiryJobMonitor;
import com.aicode.saas.service.SubscriptionExpiryJobRun;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 控制台查询服务测试，验证后台页面数据优先来自真实持久化查询。
 */
class SaasConsoleQueryServiceTest {

    /**
     * 验证平台登录日志查询和导出已从巨型控制台服务拆到独立服务，后续拆分可沿用该模式渐进推进。
     */
    @Test
    void shouldDelegatePlatformLoginLogQueriesToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformLoginLogQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformLoginLogQueryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> loginLogs"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformLoginLogs"));
        assertTrue(consoleSource.contains("platformLoginLogQueryService().loginLogs"));
        assertTrue(consoleSource.contains("platformLoginLogQueryService().exportPlatformLoginLogs"));
        assertFalse(consoleSource.contains("private String loginLogExportCsv"));
        assertFalse(consoleSource.contains("private String loginRiskLevel"));
        assertFalse(consoleSource.contains("private static class LoginFailureFrequency"));
    }

    /**
     * 验证平台用户操作历史查询和导出已拆到独立服务，避免账号运营审计逻辑继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformUserOperationHistoryToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformUserOperationHistoryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformUserOperationHistoryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformUserOperationHistory"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformUserOperationHistory"));
        assertTrue(consoleSource.contains("platformUserOperationHistoryService().platformUserOperationHistory"));
        assertTrue(consoleSource.contains("platformUserOperationHistoryService().exportPlatformUserOperationHistory"));
        assertFalse(consoleSource.contains("private String platformUserOperationHistoryExportCsv"));
        assertFalse(consoleSource.contains("private boolean isPlatformUserOperationLogForTarget"));
        assertFalse(consoleSource.contains("private Map<String, Object> platformUserOperationHistoryRow"));
    }

    /**
     * 验证平台租户状态历史查询和导出已拆到独立服务，避免租户运营审计逻辑继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTenantStatusHistoryToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantStatusHistoryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantStatusHistoryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformTenantStatusHistory"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformTenantStatusHistory"));
        assertTrue(consoleSource.contains("platformTenantStatusHistoryService().platformTenantStatusHistory"));
        assertTrue(consoleSource.contains("platformTenantStatusHistoryService().exportPlatformTenantStatusHistory"));
        assertFalse(consoleSource.contains("private String platformTenantStatusHistoryExportCsv"));
        assertFalse(consoleSource.contains("private boolean isTenantStatusHistoryLog("));
        assertFalse(consoleSource.contains("private Map<String, Object> platformTenantStatusHistoryRow"));
    }

    /**
     * 验证平台订阅到期提醒历史已拆到独立服务，避免续费运营追踪逻辑继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegateSubscriptionExpiryReminderHistoryToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformSubscriptionExpiryReminderHistoryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformSubscriptionExpiryReminderHistoryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformSubscriptionExpiryReminderHistory"));
        assertTrue(consoleSource.contains("platformSubscriptionExpiryReminderHistoryService().platformSubscriptionExpiryReminderHistory"));
        assertFalse(consoleSource.contains("private String subscriptionReminderDetailPrefix"));
        assertFalse(consoleSource.contains("private boolean isSubscriptionReminderHistoryLog"));
        assertFalse(consoleSource.contains("private Map<String, Object> platformSubscriptionExpiryReminderHistoryRow"));
        assertFalse(consoleSource.contains("private String summarizeReminderNote"));
    }

    /**
     * 验证平台订阅到期列表查询和导出已拆到独立服务，避免续费风险队列逻辑继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformSubscriptionExpiryQueriesToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformSubscriptionExpiryQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformSubscriptionExpiryQueryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformSubscriptionExpiries"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformSubscriptionExpiries"));
        assertTrue(consoleSource.contains("platformSubscriptionExpiryQueryService().platformSubscriptionExpiries"));
        assertTrue(consoleSource.contains("platformSubscriptionExpiryQueryService().exportPlatformSubscriptionExpiries"));
        assertFalse(consoleSource.contains("private String platformSubscriptionExpiryExportCsv"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> filterPlatformSubscriptionExpiryRows"));
        assertFalse(consoleSource.contains("private String subscriptionExpiryListAuditSummary"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> demoPlatformSubscriptionExpiries"));
    }

    /**
     * 验证平台概览查看和导出已拆到独立服务，避免概览 CSV 和审计摘要继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformOverviewQueriesToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformOverviewQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformOverviewQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformOverview"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformOverview"));
        assertTrue(consoleSource.contains("platformOverviewQueryService().platformOverview"));
        assertTrue(consoleSource.contains("platformOverviewQueryService().exportPlatformOverview"));
        assertFalse(consoleSource.contains("private String platformOverviewAuditSummary"));
        assertFalse(consoleSource.contains("private String platformOverviewExportCsv"));
    }

    /**
     * 验证平台支付对账汇总已拆到独立服务，避免支付运营聚合和审计摘要继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePaymentReconciliationSummaryToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformPaymentReconciliationQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformPaymentReconciliationQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformPaymentReconciliationSummary()"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformPaymentReconciliationSummary(Long actorUserId)"));
        assertTrue(consoleSource.contains("platformPaymentReconciliationQueryService().platformPaymentReconciliationSummary()"));
        assertTrue(consoleSource.contains("platformPaymentReconciliationQueryService().platformPaymentReconciliationSummary(actorUserId)"));
        assertFalse(consoleSource.contains("private String paymentReconciliationSummaryAuditDetail"));
        assertFalse(consoleSource.contains("private String normalizedReconciliationStatus"));
        assertFalse(consoleSource.contains("private Map<String, Object> paymentReconciliationIssueRow"));
    }

    /**
     * 验证平台租户列表查看已拆到独立服务，避免租户列表聚合和审计摘要继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTenantListToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantListQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantListQueryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformTenants()"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformTenants(Long actorUserId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantRow"));
        assertTrue(consoleSource.contains("platformTenantListQueryService().platformTenants()"));
        assertTrue(consoleSource.contains("platformTenantListQueryService().platformTenants(actorUserId)"));
        assertFalse(consoleSource.contains("private String platformTenantListAuditSummary"));
        assertFalse(consoleSource.contains("private Map<String, Object> platformTenantRow"));
    }

    /**
     * 验证平台租户详情已拆到独立服务，避免单租户运营聚合、订阅摘要和近期订单继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTenantDetailToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantDetailQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantDetailQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantDetail(Long tenantId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantDetail(Long actorUserId, Long tenantId)"));
        assertTrue(consoleSource.contains("platformTenantDetailQueryService().platformTenantDetail(tenantId)"));
        assertTrue(consoleSource.contains("platformTenantDetailQueryService().platformTenantDetail(actorUserId, tenantId)"));
        assertFalse(consoleSource.contains("private Map<String, Object> platformTenantDetailRow"));
        assertFalse(consoleSource.contains("private Map<String, Object> platformTenantSubscriptionRow"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> recentTenantOrders"));
    }

    /**
     * 验证平台租户健康度摘要和导出已拆到独立服务，避免健康分桶包装、CSV 和审计摘要继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTenantHealthSummaryToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantHealthQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantHealthQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantHealthSummary()"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantHealthSummary(Long actorUserId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformTenantHealthSummary(Long actorUserId)"));
        assertTrue(consoleSource.contains("platformTenantHealthQueryService().platformTenantHealthSummary()"));
        assertTrue(consoleSource.contains("platformTenantHealthQueryService().platformTenantHealthSummary(actorUserId)"));
        assertTrue(consoleSource.contains("platformTenantHealthQueryService().exportPlatformTenantHealthSummary(actorUserId)"));
        assertFalse(consoleSource.contains("private String platformTenantHealthSummaryAuditDetail"));
        assertFalse(consoleSource.contains("private String platformTenantHealthSummaryExportCsv"));
        assertFalse(consoleSource.contains("private String platformTenantHealthSummaryExportAuditDetail"));
    }

    /**
     * 验证平台生产健康只读快照已拆到独立服务，避免数据库探针和订阅到期任务快照继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformProductionHealthToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformProductionHealthQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformProductionHealthQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformProductionHealth()"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformProductionHealth(Long actorUserId)"));
        assertTrue(consoleSource.contains("platformProductionHealthQueryService().platformProductionHealth()"));
        assertTrue(consoleSource.contains("platformProductionHealthQueryService().platformProductionHealth(actorUserId)"));
        assertFalse(consoleSource.contains("private Map<String, Object> subscriptionExpiryJobHealth"));
        assertFalse(consoleSource.contains("private Map<String, Object> databaseHealth"));
        assertFalse(consoleSource.contains("private String platformHealthAuditSummary"));
        assertFalse(consoleSource.contains("private String sanitizeHealthErrorSummary"));
    }

    /**
     * 验证平台套餐列表已拆到独立服务，避免套餐展示行和演示套餐兜底继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformPlanQueriesToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformPlanQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformPlanQueryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> plans()"));
        assertTrue(serviceSource.contains("public Plan findPlan(String planCode)"));
        assertTrue(consoleSource.contains("platformPlanQueryService().plans()"));
        assertTrue(consoleSource.contains("platformPlanQueryService().findPlan(planCode)"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> demoPlans"));
        assertFalse(consoleSource.contains("private Map<String, Object> planRow"));
    }

    /**
     * 验证平台租户套餐变更预览已拆到独立服务，避免补差价计算和生效策略继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTenantPlanChangePreviewToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantPlanChangePreviewService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantPlanChangePreviewService"));
        assertTrue(serviceSource.contains("public Map<String, Object> previewPlatformTenantPlanChange"));
        assertTrue(consoleSource.contains("platformTenantPlanChangePreviewService().previewPlatformTenantPlanChange(tenantId, body)"));
        assertFalse(consoleSource.contains("private int remainingSubscriptionDays"));
        assertFalse(consoleSource.contains("private String planChangeType"));
        assertFalse(consoleSource.contains("private int planChangeDueAmountCent"));
        assertFalse(consoleSource.contains("private String planChangeEffectivePolicy"));
        assertFalse(consoleSource.contains("private String planChangeBillingNote"));
    }

    /**
     * 验证平台升级差价订单创建已拆到独立服务，避免订单金额校验、订单写入和审计继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTenantUpgradeOrderCreationToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantUpgradeOrderService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantUpgradeOrderService"));
        assertTrue(serviceSource.contains("public Map<String, Object> createPlatformTenantUpgradeOrder"));
        assertTrue(consoleSource.contains("platformTenantUpgradeOrderService().createPlatformTenantUpgradeOrder(actorUserId, tenantId, body)"));
        assertFalse(consoleSource.contains("只有升级补差价允许创建支付订单"));
        assertFalse(consoleSource.contains("order.upgrade_created"));
    }

    /**
     * 验证平台手动调整租户订阅已拆到独立服务，避免套餐校验、订阅写入和租户审计继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegateManualTenantSubscriptionAdjustmentToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTenantSubscriptionAdjustmentService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTenantSubscriptionAdjustmentService"));
        assertTrue(serviceSource.contains("public Map<String, Object> manualAdjustTenantSubscription"));
        assertTrue(consoleSource.contains("platformTenantSubscriptionAdjustmentService().manualAdjustTenantSubscription(actorUserId, tenantId, body)"));
        assertFalse(consoleSource.contains("new Subscription(null, tenantId, planCode, \"manual\")"));
        assertFalse(consoleSource.contains("subscription.activate(planCode, \"manual\")"));
        assertFalse(consoleSource.contains("平台手动调整租户 \" + tenantId + \" 套餐为 \" + planCode"));
    }

    /**
     * 验证租户下单和续费订单创建已拆到独立服务，避免订单创建、mock 支付载荷和续费预览继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegateTenantBillingOrderCreationToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/TenantBillingOrderCreationService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class TenantBillingOrderCreationService"));
        assertTrue(serviceSource.contains("public Map<String, Object> createTenantOrder"));
        assertTrue(serviceSource.contains("public Map<String, Object> createTenantRenewalOrder"));
        assertTrue(consoleSource.contains("tenantBillingOrderCreationService().createTenantOrder(tenantId, body)"));
        assertTrue(consoleSource.contains("tenantBillingOrderCreationService().createTenantRenewalOrder(tenantId, body)"));
        assertFalse(consoleSource.contains("private Map<String, Object> renewalPreview"));
        assertFalse(consoleSource.contains("private Map<String, Object> paymentMock"));
        assertFalse(consoleSource.contains("private void enrichTenantPaymentOrder"));
    }

    /**
     * 验证租户账单订单详情已拆到独立服务，避免租户订单详情查询和支付页补充逻辑继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegateTenantBillingOrderDetailToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/TenantBillingOrderDetailService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class TenantBillingOrderDetailService"));
        assertTrue(serviceSource.contains("public Map<String, Object> tenantBillingOrderDetail"));
        assertTrue(consoleSource.contains("tenantBillingOrderDetailService().tenantBillingOrderDetail(tenantId, orderNo)"));
        assertFalse(consoleSource.contains("String normalizedOrderNo = stringValue(orderNo, \"订单号不能为空\")"));
        assertFalse(consoleSource.contains(".eq(\"order_no\", normalizedOrderNo)"));
    }

    /**
     * 验证租户支付结果处理已拆到独立服务，避免支付状态机、订阅激活和回调记录继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegateTenantPaymentResultHandlingToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/TenantPaymentResultService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class TenantPaymentResultService"));
        assertTrue(serviceSource.contains("public Map<String, Object> markTenantOrderPaid"));
        assertTrue(serviceSource.contains("public Map<String, Object> markTenantOrderFailed"));
        assertTrue(consoleSource.contains("tenantPaymentResultService().markTenantOrderPaid(tenantId, actorUserId, orderNo, body)"));
        assertTrue(consoleSource.contains("tenantPaymentResultService().markTenantOrderFailed(tenantId, actorUserId, orderNo, body)"));
        assertFalse(consoleSource.contains("private String resolvePaymentCallbackHandledResult"));
        assertFalse(consoleSource.contains("private void writePaymentCallbackRecord"));
        assertFalse(consoleSource.contains("private Subscription activateSubscription"));
        assertFalse(consoleSource.contains("private Subscription loadSubscriptionForPaymentResult"));
    }

    /**
     * 验证过期待支付订单自动关单已拆到独立服务，避免扫描、过期判断和平台审计继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegateExpiredPendingBillingOrderAutoCloseToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/TenantPendingOrderAutoCloseService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class TenantPendingOrderAutoCloseService"));
        assertTrue(serviceSource.contains("public Map<String, Object> closeExpiredPendingBillingOrders()"));
        assertTrue(serviceSource.contains("public Map<String, Object> closeExpiredPendingBillingOrders(LocalDateTime now)"));
        assertTrue(consoleSource.contains("tenantPendingOrderAutoCloseService().closeExpiredPendingBillingOrders()"));
        assertTrue(consoleSource.contains("tenantPendingOrderAutoCloseService().closeExpiredPendingBillingOrders(now)"));
        assertFalse(consoleSource.contains("private boolean isExpiredPendingBillingOrder"));
        assertFalse(consoleSource.contains("支付超时自动关单"));
        assertFalse(consoleSource.contains("order.auto_closed"));
    }

    /**
     * 验证平台审计日志查询已拆到独立服务，避免审计日志行转换、名称补齐和演示兜底继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformAuditLogQueriesToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformAuditLogQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformAuditLogQueryService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> auditLogs()"));
        assertTrue(consoleSource.contains("platformAuditLogQueryService().auditLogs()"));
        assertFalse(consoleSource.contains("private Map<String, Object> auditLogRow"));
        assertFalse(consoleSource.contains("\"tenantName\", \"星河科技\""));
        assertFalse(consoleSource.contains("\"subscription.manual_adjusted\", \"detail\", \"手动开通专业版\""));
    }

    /**
     * 验证平台用户管理已拆到独立服务，避免用户列表、创建、改密、改角色和启停用继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformUserManagementToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformUserManagementService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformUserManagementService"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformUsers()"));
        assertTrue(serviceSource.contains("public Map<String, Object> createPlatformUser"));
        assertTrue(serviceSource.contains("public Map<String, Object> updatePlatformUsersStatus"));
        assertTrue(consoleSource.contains("platformUserManagementService().platformUsers(status, keyword)"));
        assertTrue(consoleSource.contains("platformUserManagementService().createPlatformUser(actorUserId, body)"));
        assertTrue(consoleSource.contains("platformUserManagementService().updatePlatformUsersStatus(actorUserId, body)"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> filterPlatformUsers"));
        assertFalse(consoleSource.contains("private Map<String, Object> userAccountRow"));
        assertFalse(consoleSource.contains("private String normalizePlatformUserPassword"));
    }

    /**
     * 验证平台使用趋势摘要和导出已拆到独立服务，避免趋势 CSV 和审计摘要继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformUsageTrendSummaryToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformUsageTrendQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformUsageTrendQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformUsageTrendSummary()"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformUsageTrendSummary(Long actorUserId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformUsageTrendSummary(Long actorUserId)"));
        assertTrue(consoleSource.contains("platformUsageTrendQueryService().platformUsageTrendSummary()"));
        assertTrue(consoleSource.contains("platformUsageTrendQueryService().platformUsageTrendSummary(actorUserId)"));
        assertTrue(consoleSource.contains("platformUsageTrendQueryService().exportPlatformUsageTrendSummary(actorUserId)"));
        assertFalse(consoleSource.contains("private String platformUsageTrendSummaryAuditDetail"));
        assertFalse(consoleSource.contains("private String platformUsageTrendSummaryExportCsv"));
        assertFalse(consoleSource.contains("private String platformUsageTrendSummaryExportAuditDetail"));
    }

    /**
     * 验证平台留存摘要、导出和单租户钻取已拆到独立服务，避免留存 CSV、审计摘要和租户加载继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformRetentionToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformRetentionQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformRetentionQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformRetentionSummary()"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformRetentionSummary(Long actorUserId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> exportPlatformRetentionSummary(Long actorUserId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantRetentionDetail(Long tenantId)"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTenantRetentionDetail(Long actorUserId, Long tenantId)"));
        assertTrue(consoleSource.contains("platformRetentionQueryService().platformRetentionSummary()"));
        assertTrue(consoleSource.contains("platformRetentionQueryService().platformRetentionSummary(actorUserId)"));
        assertTrue(consoleSource.contains("platformRetentionQueryService().exportPlatformRetentionSummary(actorUserId)"));
        assertTrue(consoleSource.contains("platformRetentionQueryService().platformTenantRetentionDetail(tenantId)"));
        assertTrue(consoleSource.contains("platformRetentionQueryService().platformTenantRetentionDetail(actorUserId, tenantId)"));
        assertFalse(consoleSource.contains("private String platformRetentionSummaryAuditDetail"));
        assertFalse(consoleSource.contains("private String platformRetentionSummaryExportCsv"));
        assertFalse(consoleSource.contains("private String platformRetentionSummaryExportAuditDetail"));
        assertFalse(consoleSource.contains("private String platformTenantRetentionDetailAuditDetail"));
        assertFalse(consoleSource.contains("private Tenant loadTenantForRetentionDetail"));
    }

    /**
     * 验证平台试用运营检查清单已拆到独立服务，避免订单、回调、退款和订阅风险统计继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformTrialOperationChecklistToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformTrialOperationChecklistService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformTrialOperationChecklistService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformTrialOperationChecklist()"));
        assertTrue(consoleSource.contains("platformTrialOperationChecklistService().platformTrialOperationChecklist()"));
        assertFalse(consoleSource.contains("private List<Order> loadRecentPlatformOrders"));
        assertFalse(consoleSource.contains("private List<PaymentCallbackRecord> loadPaymentCallbacksForChecklist"));
        assertFalse(consoleSource.contains("private List<RefundRecord> loadRefundsForChecklist"));
        assertFalse(consoleSource.contains("private List<Subscription> loadSubscriptionsForChecklist"));
        assertFalse(consoleSource.contains("private int countFailedPendingOrders"));
        assertFalse(consoleSource.contains("private int countExpiringPaidSubscriptions"));
    }

    /**
     * 验证平台订单详情已拆到独立服务，避免支付回调轨迹、处理时间线和退款轨迹继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformOrderDetailToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformOrderQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformOrderQueryService"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformOrderDetail(String orderNo)"));
        assertTrue(serviceSource.contains("public Map<String, Object> platformOrderDetail(Long actorUserId, String orderNo)"));
        assertTrue(consoleSource.contains("platformOrderQueryService().platformOrderDetail(orderNo)"));
        assertTrue(consoleSource.contains("platformOrderQueryService().platformOrderDetail(actorUserId, orderNo)"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> orderHandlingTimeline"));
        assertFalse(consoleSource.contains("private Map<String, Object> orderHandlingTimelineRow"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> paymentCallbackRows"));
        assertFalse(consoleSource.contains("private Map<String, Object> paymentCallbackRow"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> refundRecordRows"));
        assertFalse(consoleSource.contains("private Map<String, Object> orderHandlingRecordRow"));
    }

    /**
     * 验证平台订单列表已拆到独立服务，避免订单运营列表筛选和演示兜底继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformOrderListToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformOrderQueryService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformOrders()"));
        assertTrue(serviceSource.contains("public List<Map<String, Object>> platformOrders(String status, String handlingStatus)"));
        assertTrue(consoleSource.contains("platformOrderQueryService().platformOrders()"));
        assertTrue(consoleSource.contains("platformOrderQueryService().platformOrders(status, handlingStatus)"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> demoPlatformOrders"));
        assertFalse(consoleSource.contains("private List<Map<String, Object>> filterPlatformOrders"));
    }

    /**
     * 验证平台异常订单处理已拆到独立服务，避免处理状态流转、历史写入和审计继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformOrderHandlingOperationsToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformOrderHandlingOperationService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformOrderHandlingOperationService"));
        assertTrue(serviceSource.contains("public Map<String, Object> updatePlatformOrderHandlingStatus"));
        assertTrue(consoleSource.contains("platformOrderHandlingOperationService().updatePlatformOrderHandlingStatus(actorUserId, orderNo, body)"));
        assertFalse(consoleSource.contains("private void insertOrderHandlingRecord"));
        assertFalse(consoleSource.contains("private String normalizeOrderHandlingStatus"));
    }

    /**
     * 验证平台退款记录和审核操作已拆到独立服务，避免人工退款写入和审核流转继续堆在巨型控制台服务。
     */
    @Test
    void shouldDelegatePlatformRefundOperationsToDedicatedService() throws Exception {
        Path servicePath = Path.of("src/main/java/com/aicode/saas/service/PlatformRefundOperationService.java");
        Path consoleServicePath = Path.of("src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java");

        assertTrue(Files.exists(servicePath));
        String serviceSource = Files.readString(servicePath);
        String consoleSource = Files.readString(consoleServicePath);

        assertTrue(serviceSource.contains("class PlatformRefundOperationService"));
        assertTrue(serviceSource.contains("public Map<String, Object> recordPlatformOrderRefund"));
        assertTrue(serviceSource.contains("public Map<String, Object> reviewPlatformRefund"));
        assertTrue(consoleSource.contains("platformRefundOperationService().recordPlatformOrderRefund(actorUserId, orderNo, body)"));
        assertTrue(consoleSource.contains("platformRefundOperationService().reviewPlatformRefund(actorUserId, refundId, body)"));
        assertFalse(consoleSource.contains("private Map<String, Object> refundRecordRow"));
        assertFalse(consoleSource.contains("private String refundReviewReason"));
        assertFalse(consoleSource.contains("private String normalizeRefundStatus"));
        assertFalse(consoleSource.contains("private String normalizeRefundReviewStatus"));
    }

    /**
     * 验证套餐列表在 Mapper 可用时优先读取 billing_plan 表，避免继续依赖硬编码演示数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlansFromPlanMapperWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(planMapper.selectList(null)).thenReturn(Arrays.asList(
                new Plan("enterprise", "企业版", 99900, 300, 20000, true, true)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> plans = service.plans();

        assertEquals(1, plans.size());
        assertEquals("enterprise", plans.get(0).get("code"));
        assertEquals("企业版", plans.get(0).get("name"));
        assertEquals(99900, plans.get(0).get("priceCent"));
        assertEquals(300, plans.get(0).get("memberLimit"));
        assertEquals(20000, plans.get(0).get("customerLimit"));
        assertEquals(true, plans.get(0).get("exportEnabled"));
        assertEquals(true, plans.get(0).get("analyticsEnabled"));
    }

    /**
     * 验证平台套餐编辑会真实更新 billing_plan，并写入平台审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformPlanDefinitionAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Plan plan = new Plan("basic", "基础版", 9900, 20, 500, true, false);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(planMapper.selectById("basic")).thenReturn(plan);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> updatedPlan = service.updatePlatformPlan(2L, "basic", map(
                "name", "基础版 Plus",
                "priceCent", 12900,
                "memberLimit", 30,
                "customerLimit", 800,
                "exportEnabled", true,
                "analyticsEnabled", true
        ));

        assertEquals("basic", updatedPlan.get("code"));
        assertEquals("基础版 Plus", updatedPlan.get("name"));
        assertEquals(12900, updatedPlan.get("priceCent"));
        assertEquals(30, updatedPlan.get("memberLimit"));
        assertEquals(800, updatedPlan.get("customerLimit"));
        assertEquals(2000, updatedPlan.get("leadLimit"));
        assertEquals(20, updatedPlan.get("monthlyExportLimit"));
        assertEquals(3, updatedPlan.get("automationRuleLimit"));
        assertEquals("basic", updatedPlan.get("reportLevel"));
        assertEquals(true, updatedPlan.get("exportEnabled"));
        assertEquals(true, updatedPlan.get("analyticsEnabled"));
        verify(planMapper).updateById(plan);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("plan.updated", auditLog.getAction());
        assertEquals("套餐 basic 更新为名称=基础版 Plus，价格=12900，成员上限=30，客户上限=800，线索上限=2000，导出=true，看板=true，月导出上限=20，自动化规则上限=3，报表等级=basic",
                auditLog.getDetail());
    }

    /**
     * 验证平台套餐编辑会拒绝无效价格和容量，避免破坏订单金额和权益校验基础。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPlatformPlanDefinition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformPlan(2L, "basic", map(
                        "name", "基础版",
                        "priceCent", -1,
                        "memberLimit", 0,
                        "customerLimit", 0,
                        "exportEnabled", true,
                        "analyticsEnabled", false
                )));

        assertEquals("套餐价格不能小于 0", exception.getMessage());
        verify(planMapper, never()).updateById(any(Plan.class));
    }

    /**
     * 验证平台手动调整租户订阅会真实更新 billing_subscription，并写入租户审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldManuallyAdjustTenantSubscriptionAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Subscription subscription = new Subscription(601L, 88L, "basic", "payment");
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.manualAdjustTenantSubscription(2L, 88L, map(
                "planCode", "professional",
                "reason", "客户线下续费"
        ));

        assertEquals(601L, result.get("subscriptionId"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals("professional", result.get("planCode"));
        assertEquals("active", result.get("status"));
        assertEquals("manual", result.get("source"));
        verify(subscriptionMapper).updateById(subscription);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("subscription.manual_adjusted", auditLog.getAction());
        assertEquals("平台手动调整租户 88 套餐为 professional，原因=客户线下续费", auditLog.getDetail());
    }

    /**
     * 验证平台预览套餐升级差价时按当前订阅剩余天数和服务端套餐价格计算补款金额。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewUpgradePlanChangeWithProratedDifference() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        Subscription subscription = new Subscription(601L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDate.now().plusDays(10).atTime(23, 59));
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> preview = service.previewPlatformTenantPlanChange(88L, map(
                "targetPlanCode", "professional",
                "amountCent", 1
        ));

        assertEquals("upgrade", preview.get("changeType"));
        assertEquals("basic", preview.get("currentPlanCode"));
        assertEquals("professional", preview.get("targetPlanCode"));
        assertEquals(10, preview.get("remainingDays"));
        assertEquals(6667, preview.get("dueAmountCent"));
        assertEquals(0, preview.get("refundAmountCent"));
        assertEquals("immediate_after_payment", preview.get("effectivePolicy"));
    }

    /**
     * 验证平台预览降级时不自动生成退款金额，只提示到期后生效，避免人工流程绕过退款审核。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewDowngradeWithoutAutomaticRefund() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        Subscription subscription = new Subscription(602L, 88L, "professional", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDate.now().plusDays(12).atTime(23, 59));
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> preview = service.previewPlatformTenantPlanChange(88L, map(
                "targetPlanCode", "basic"
        ));

        assertEquals("downgrade", preview.get("changeType"));
        assertEquals(12, preview.get("remainingDays"));
        assertEquals(0, preview.get("dueAmountCent"));
        assertEquals(0, preview.get("refundAmountCent"));
        assertEquals("after_current_period", preview.get("effectivePolicy"));
        assertEquals("降级不自动退款，如需退款必须走人工退款记录", preview.get("billingNote"));
    }

    /**
     * 验证缺少有效订阅时不能预览差价，避免平台对未知套餐状态给出错误报价。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectPlanChangePreviewWithoutActiveSubscription() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.previewPlatformTenantPlanChange(88L, map(
                        "targetPlanCode", "basic"
                )));

        assertEquals("当前租户暂无有效订阅", exception.getMessage());
    }

    /**
     * 验证平台创建升级差价订单时金额来自服务端差价预览，前端伪造金额不会生效。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateUpgradePlanChangeOrderWithServerCalculatedAmount() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Subscription subscription = new Subscription(603L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDate.now().plusDays(10).atTime(23, 59));
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> result = service.createPlatformTenantUpgradeOrder(2L, 88L, map(
                "targetPlanCode", "professional",
                "channel", "alipay",
                "amountCent", 1
        ));

        assertEquals("professional", result.get("planCode"));
        assertEquals("upgrade", result.get("orderType"));
        assertEquals(6667, result.get("amountCent"));
        assertEquals("pending", result.get("status"));
        assertEquals("alipay", result.get("channel"));
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(orderCaptor.capture());
        Order order = orderCaptor.getValue();
        assertEquals(88L, order.getTenantId());
        assertEquals("professional", order.getPlanCode());
        assertEquals("upgrade", order.getOrderType());
        assertEquals(6667, order.getAmountCent());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("order.upgrade_created", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证降级预览不能创建支付订单，降级只能走到期后生效或人工退款流程。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectUpgradeOrderForDowngradePlanChange() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Subscription subscription = new Subscription(604L, 88L, "professional", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDate.now().plusDays(10).atTime(23, 59));
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createPlatformTenantUpgradeOrder(2L, 88L, map(
                        "targetPlanCode", "basic",
                        "channel", "wechat"
                )));

        assertEquals("只有升级补差价允许创建支付订单", exception.getMessage());
        verify(orderMapper, never()).insert(any(Order.class));
    }

    /**
     * 验证客户导出会先校验套餐导出权益，再按当前租户导出客户 CSV 并写入审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportTenantCustomersWhenPlanAllowsExport() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(901L, 88L, "未来客户", 10L, null, "陈总"),
                new Customer(902L, 88L, "北辰客户", 11L, 301L, "李总")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), entitlementServiceProvider);

        Map<String, Object> exportResult = service.exportTenantCustomers(88L, 10L);

        assertEquals("customers-88.csv", exportResult.get("filename"));
        String content = String.valueOf(exportResult.get("content"));
        assertTrue(content.contains("客户ID,客户名称,联系人,优先级,负责人ID,来源线索ID"));
        assertTrue(content.contains("901,未来客户,陈总,普通客户,10,"));
        assertTrue(content.contains("902,北辰客户,李总,普通客户,11,301"));
        verify(entitlementService).ensureFeatureEnabled(88L, "export");
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("customer.exported", auditLog.getAction());
        assertEquals("导出客户 2 条", auditLog.getDetail());
    }

    /**
     * 验证客户分页列表会返回客户活跃度字段，便于销售直接识别近期跟进和长期未跟进客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnCustomerActivityFieldsInTenantCustomerPage() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        Customer recentCustomer = new Customer(901L, 88L, "近期客户", 10L, null, "陈总");
        Customer staleCustomer = new Customer(902L, 88L, "沉默客户", 10L, null, "李总");
        ReflectionTestUtils.setField(recentCustomer, "createdAt", LocalDateTime.now().minusDays(2));
        ReflectionTestUtils.setField(staleCustomer, "createdAt", LocalDateTime.now().minusDays(45));
        Page<Customer> pageResult = new Page<>(1, 10, 2);
        pageResult.setRecords(Arrays.asList(recentCustomer, staleCustomer));
        when(customerMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        FollowTask recentTask = new FollowTask(801L, 88L, 10L, "customer", 901L,
                "跟进近期客户", "已沟通", LocalDateTime.now().minusDays(1));
        recentTask.complete(LocalDateTime.now().minusDays(1));
        FollowTask staleTask = new FollowTask(802L, 88L, 10L, "customer", 902L,
                "跟进沉默客户", "已沟通", LocalDateTime.now().minusDays(31));
        staleTask.complete(LocalDateTime.now().minusDays(31));
        when(followTaskMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(recentTask))
                .thenReturn(Arrays.asList(staleTask));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.tenantCustomersPage(88L, null, 1, 10, 10L, "member");
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");

        assertEquals(2, records.size());
        assertNotNull(records.get(0).get("createdAt"));
        assertNotNull(records.get(0).get("lastFollowAt"));
        assertEquals(1L, records.get(0).get("unfollowedDays"));
        assertEquals("recent", records.get(0).get("activityStatus"));
        assertEquals("近期跟进", records.get(0).get("activityStatusName"));
        assertEquals(31L, records.get(1).get("unfollowedDays"));
        assertEquals("stale", records.get(1).get("activityStatus"));
        assertEquals("长期未跟进", records.get(1).get("activityStatusName"));
    }

    /**
     * 验证客户分页可按优先级筛选，并且普通成员的负责人范围仍由服务端登录态强制限制。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterTenantCustomersPageByPriorityWithinOwnerScope() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        Customer vipCustomer = new Customer(903L, 88L, "重点客户", 10L, null, "王总");
        vipCustomer.updatePriority("vip");
        Page<Customer> pageResult = new Page<>(1, 10, 1);
        pageResult.setRecords(Arrays.asList(vipCustomer));
        when(customerMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.tenantCustomersPage(88L, null, "vip", 1, 10, 10L, "member");
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");

        assertEquals(1, records.size());
        assertEquals("vip", records.get(0).get("priority"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectPage(any(Page.class), queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getExpression().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("priority"));
    }

    /**
     * 验证套餐未开通导出时会直接拒绝，不继续读取客户列表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerExportWhenPlanDisablesExport() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        doThrow(new IllegalStateException("当前套餐未开通该功能"))
                .when(entitlementService).ensureFeatureEnabled(88L, "export");
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.exportTenantCustomers(88L, 10L));

        assertEquals("当前套餐未开通该功能", exception.getMessage());
        verify(customerMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证线索导出会复用套餐导出权益，按当前租户边界生成 CSV 并写入审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportTenantLeadsWhenPlanAllowsExport() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        Lead websiteLead = new Lead(301L, 88L, "未来线索", "官网表单", 10L);
        websiteLead.updateContactInfo("13800000001", "lead@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                websiteLead,
                new Lead(302L, 88L, "北辰线索", "展会", 11L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), entitlementServiceProvider);

        Map<String, Object> exportResult = service.exportTenantLeads(88L, 10L);

        assertEquals("leads-88.csv", exportResult.get("filename"));
        assertEquals(2, exportResult.get("count"));
        String content = String.valueOf(exportResult.get("content"));
        assertTrue(content.contains("线索ID,线索名称,来源,电话,邮箱,负责人ID,状态,转化客户ID"));
        assertTrue(content.contains("301,未来线索,官网表单,13800000001,lead@example.com,10,new,"));
        assertTrue(content.contains("302,北辰线索,展会,,,11,new,"));
        verify(entitlementService).ensureFeatureEnabled(88L, "export");
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("lead.exported", auditLog.getAction());
        assertEquals("导出线索 2 条", auditLog.getDetail());
    }

    /**
     * 验证套餐未开通导出时会直接拒绝线索导出，不继续读取线索列表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLeadExportWhenPlanDisablesExport() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        doThrow(new IllegalStateException("当前套餐未开通该功能"))
                .when(entitlementService).ensureFeatureEnabled(88L, "export");
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.exportTenantLeads(88L, 10L));

        assertEquals("当前套餐未开通该功能", exception.getMessage());
        verify(leadMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证月导出次数耗尽时导出入口在读取明细前被服务端拦截。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLeadExportWhenMonthlyExportQuotaIsUsedUp() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        doThrow(new IllegalStateException("本月导出次数已用完"))
                .when(entitlementService).consumeMonthlyExportQuota(88L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.exportTenantLeads(88L, 10L));

        assertEquals("本月导出次数已用完", exception.getMessage());
        verify(entitlementService).ensureFeatureEnabled(88L, "export");
        verify(entitlementService).consumeMonthlyExportQuota(88L);
        verify(leadMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证用户可配置自动化规则达到套餐上限时不允许继续创建，系统内置任务不走该入口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectAutomationRuleCreationWhenPlanLimitReached() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        when(entitlementService.currentEntitlement(88L)).thenReturn(new PlanEntitlementService.PlanEntitlement(
                88L, "basic", "基础版", 500, 10L, 2000, 30L, 20, 5L,
                true, false, 20, 3, "basic"));
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);
        ReflectionTestUtils.setField(service, "automationRuleMapper", automationRuleMapper);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createTenantAutomationRule(88L, 10L, map(
                        "name", "逾期线索提醒",
                        "triggerType", "lead_overdue",
                        "actionType", "create_follow_task"
                )));

        assertEquals("自动化规则数量已达套餐上限", exception.getMessage());
        verify(automationRuleMapper, never()).insert(any(AutomationRule.class));
    }

    /**
     * 验证线索 CSV 导入会按服务端当前租户写入 crm_lead，并在全部成功后写入审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportTenantLeadsFromCsvWithinCurrentTenantAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
                "tenantId", 999,
                "content", "name,source,phone,email\n未来线索,官网表单,13800000001,lead@example.com\n北辰线索,展会,,\n"
        ));

        assertEquals(2, result.get("count"));
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper, org.mockito.Mockito.times(2)).insert(leadCaptor.capture());
        List<Lead> leads = leadCaptor.getAllValues();
        assertEquals(88L, leads.get(0).getTenantId());
        assertEquals("未来线索", leads.get(0).getName());
        assertEquals("官网表单", leads.get(0).getSource());
        assertEquals("13800000001", leads.get(0).getPhone());
        assertEquals("lead@example.com", leads.get(0).getEmail());
        assertEquals(10L, leads.get(0).getOwnerUserId());
        assertEquals(88L, leads.get(1).getTenantId());
        assertEquals(null, leads.get(1).getPhone());
        assertEquals(null, leads.get(1).getEmail());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("lead.imported", auditLog.getAction());
        assertEquals("导入线索 2 条", auditLog.getDetail());
    }

    /**
     * 验证线索导入预览只解析和返回摘要，不写入线索、不消耗容量、不记录成功导入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewTenantLeadImportWithoutWritingLeadsOrAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "已有重复", "历史导入", 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), entitlementServiceProvider);

        Map<String, Object> result = service.previewTenantLeadImport(88L, 10L, map(
                "tenantId", 999,
                "content", "name,source,phone,email\n已有重复,官网表单,13800000001,lead@example.com\n本批重复,广告投放,,\n本批重复,展会,,\n"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(3, result.get("previewCount"));
        assertEquals(false, result.get("imported"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(3, summary.get("createdCount"));
        assertEquals(2, summary.get("duplicateNameCount"));
        assertEquals(2, summary.get("conflictCount"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        verify(entitlementService, never()).ensureLeadCapacity(anyLong(), anyInt());
        verify(leadMapper, never()).insert(any(Lead.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证线索导入在写入前先按本批新增数量校验套餐线索容量，容量不足时不落库。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLeadImportWhenLeadCapacityIsReached() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        doThrow(new IllegalStateException("线索容量已达套餐上限"))
                .when(entitlementService).ensureLeadCapacity(88L, 2);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.importTenantLeads(88L, 10L, map(
                        "content", "name,source\n未来线索,官网表单\n北辰线索,展会\n"
                )));

        assertEquals("线索容量已达套餐上限", exception.getMessage());
        verify(entitlementService).ensureLeadCapacity(88L, 2);
        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证线索导入会返回清洗摘要，疑似重复名称同时覆盖库内已有线索和本批次内部重复。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnLeadImportCleaningSummaryWithDuplicateNames() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "已有重复", "历史导入", 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
                "content", "name,source\n已有重复,官网表单\n本批重复,展会\n本批重复,广告投放\n   ,   \n"
        ));

        assertEquals(3, result.get("count"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(3, summary.get("createdCount"));
        assertEquals(2, summary.get("duplicateNameCount"));
        assertEquals(1, summary.get("skippedCount"));
        assertEquals(0, summary.get("errorCount"));
        assertEquals(2, summary.get("conflictCount"));
        List<Map<String, Object>> duplicateGroups = (List<Map<String, Object>>) summary.get("duplicateGroups");
        List<Map<String, Object>> conflictGroups = (List<Map<String, Object>>) summary.get("conflictGroups");
        assertEquals(2, duplicateGroups.size());
        assertEquals(duplicateGroups, conflictGroups);
        assertTrue(hasImportDuplicateGroup(duplicateGroups, "已有重复", 2, 1, 1));
        assertTrue(hasImportDuplicateGroup(duplicateGroups, "本批重复", 2, 0, 2));
        assertTrue(hasImportConflictGroup(conflictGroups, "已有重复", "existing", "manual_merge"));
        assertTrue(hasImportConflictGroup(conflictGroups, "本批重复", "batch", "skip_duplicate_import"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        verify(leadMapper, org.mockito.Mockito.times(3)).insert(any(Lead.class));
    }

    /**
     * 验证确认导入时可跳过服务端识别出的冲突行，只写入无冲突线索并按实际写入数量校验容量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipConflictRowsWhenImportingTenantLeads() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "已有重复", "历史导入", 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), entitlementServiceProvider);

        Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
                "skipConflictRows", true,
                "content", "name,source\n已有重复,官网表单\n本批重复,展会\n本批重复,广告投放\n安全线索,官网表单\n"
        ));

        assertEquals(1, result.get("count"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(1, summary.get("createdCount"));
        assertEquals(3, summary.get("skippedConflictCount"));
        assertEquals(2, summary.get("conflictCount"));
        verify(entitlementService).ensureLeadCapacity(88L, 1);
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals("安全线索", leadCaptor.getValue().getName());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证线索 CSV 导入遇到必填字段缺失时返回清晰行号错误，并且不会写入部分脏数据或审计成功日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLeadImportWhenCsvRowMissesRequiredName() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.importTenantLeads(88L, 10L, map(
                        "content", "name,source\n,官网表单\n"
                )));

        assertEquals("第 2 行线索名称不能为空", exception.getMessage());
        verify(leadMapper, never()).insert(any(Lead.class));
        verify(leadMapper, never()).selectList(any(QueryWrapper.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证客户 CSV 导入会按服务端当前租户写入 crm_customer，并在全部成功后写入审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportTenantCustomersFromCsvWithinCurrentTenantAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.importTenantCustomers(88L, 10L, map(
                "tenantId", 999,
                "ownerUserId", 777,
                "content", "name,contactName\n未来客户,陈总\n北辰客户,李总\n"
        ));

        assertEquals(2, result.get("count"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper, org.mockito.Mockito.times(2)).insert(customerCaptor.capture());
        List<Customer> customers = customerCaptor.getAllValues();
        assertEquals(88L, customers.get(0).getTenantId());
        assertEquals("未来客户", customers.get(0).getName());
        assertEquals("陈总", customers.get(0).getContactName());
        assertEquals(10L, customers.get(0).getOwnerUserId());
        assertEquals(88L, customers.get(1).getTenantId());
        assertEquals(10L, customers.get(1).getOwnerUserId());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("customer.imported", auditLog.getAction());
        assertEquals("导入客户 2 条", auditLog.getDetail());
    }

    /**
     * 验证客户 CSV 导入遇到必填字段缺失时返回清晰行号错误，并且不会写入部分脏数据或审计成功日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerImportWhenCsvRowMissesRequiredContactName() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.importTenantCustomers(88L, 10L, map(
                        "content", "name,contactName\n未来客户,\n"
                )));

        assertEquals("第 2 行联系人姓名不能为空", exception.getMessage());
        verify(customerMapper, never()).insert(any(Customer.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证客户分页查询会保留租户隔离和关键字搜索，并返回分页元数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPageTenantCustomersWithinCurrentTenant() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "销售负责人", "owner@example.com", "[REDACTED]"));
        Page<Customer> pageResult = new Page<>(2, 10);
        pageResult.setTotal(21);
        pageResult.setRecords(Arrays.asList(new Customer(901L, 88L, "未来客户", 10L, null, "陈总")));
        when(customerMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.tenantCustomersPage(88L, "未来", 2, 10);

        assertEquals(2L, result.get("page"));
        assertEquals(10L, result.get("pageSize"));
        assertEquals(21L, result.get("total"));
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");
        assertEquals(1, records.size());
        assertEquals(901L, records.get(0).get("id"));
        assertEquals("销售负责人", records.get(0).get("owner"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectPage(any(Page.class), queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("name"));
        assertTrue(sqlSegment.contains("contact_name"));
    }

    /**
     * 验证客户分页返回服务端计算的评分构成，前端无需也不能自行拼装评分来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnCustomerScoreFactorsFromServerSideData() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        Customer customer = new Customer(901L, 88L, "解释客户", 10L, null, "陈总");
        customer.updatePriority("high");
        Page<Customer> pageResult = new Page<>(1, 10);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(customer));
        when(customerMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        FollowTask lastTask = new FollowTask(701L, 88L, 10L, "customer", 901L,
                "上次跟进", "已沟通", LocalDateTime.now().minusDays(4));
        lastTask.complete(LocalDateTime.now().minusDays(4));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(lastTask));
        Opportunity opportunity = new Opportunity(801L, 88L, 901L, "推进中商机", 10L,
                300000, "proposal", LocalDate.now().plusDays(7), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> result = service.tenantCustomersPage(88L, null, 1, 10, 10L, "member");
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");
        List<Map<String, Object>> factors = (List<Map<String, Object>>) records.get(0).get("customerScoreFactors");

        assertEquals(3, factors.size());
        assertEquals("priority", factors.get(0).get("code"));
        assertEquals("高优先级", factors.get(0).get("label"));
        assertEquals(46, factors.get(0).get("score"));
        assertEquals("unfollowed_days", factors.get(1).get("code"));
        assertEquals(4, factors.get(1).get("score"));
        assertEquals("open_opportunity_amount", factors.get(2).get("code"));
        assertEquals(30, factors.get(2).get("score"));
    }

    /**
     * 验证线索分页查询会保留租户隔离、关键字搜索、状态、来源和负责人筛选，并返回分页元数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPageTenantLeadsWithinCurrentTenant() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        Page<Lead> pageResult = new Page<>(2, 10);
        pageResult.setTotal(18);
        pageResult.setRecords(Arrays.asList(new Lead(301L, 88L, "未来线索", "官网表单", 10L)));
        when(leadMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.tenantLeadsPage(88L, "官网", "following", "展会", 10L, 2, 10);

        assertEquals(2L, result.get("page"));
        assertEquals(10L, result.get("pageSize"));
        assertEquals(18L, result.get("total"));
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");
        assertEquals(1, records.size());
        assertEquals(301L, records.get(0).get("id"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectPage(any(Page.class), queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("name"));
        assertTrue(sqlSegment.contains("source"));
        assertTrue(sqlSegment.contains("status"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue("展会"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证线索质量摘要按当前租户真实线索聚合来源和重复名称，普通成员只能统计本人负责范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildLeadQualitySummaryWithinCurrentTenantAndOwnerScope() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "未来科技", "官网表单", 10L),
                new Lead(302L, 88L, "未来科技", "展会", 10L),
                new Lead(303L, 88L, "北辰制造", "官网表单", 10L),
                new Lead(304L, 88L, "空来源线索", "   ", 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.tenantLeadQualitySummary(88L, 10L, "member");

        assertEquals(4, result.get("totalCount"));
        List<Map<String, Object>> sourceStats = (List<Map<String, Object>>) result.get("sourceStats");
        assertEquals("官网表单", sourceStats.get(0).get("source"));
        assertEquals(2, sourceStats.get(0).get("count"));
        assertEquals("展会", sourceStats.get(1).get("source"));
        assertEquals(1, sourceStats.get(1).get("count"));
        assertEquals("未标注", sourceStats.get(2).get("source"));
        List<Map<String, Object>> duplicateNameGroups = (List<Map<String, Object>>) result.get("duplicateNameGroups");
        assertEquals(1, duplicateNameGroups.size());
        assertEquals("未来科技", duplicateNameGroups.get(0).get("name"));
        assertEquals(2, duplicateNameGroups.get(0).get("count"));
        assertEquals(Arrays.asList(301L, 302L), duplicateNameGroups.get(0).get("leadIds"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证重复线索检测按标准化名称分组，并为 owner/admin 保留当前租户全量检测范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantLeadDuplicatesForAdminWithinCurrentTenant() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        Lead websiteLead = new Lead(301L, 88L, "未来科技", "官网表单", 10L);
        websiteLead.updateContactInfo("13800000001", "same@example.com");
        Lead exhibitionLead = new Lead(302L, 88L, " 未来科技 ", "展会", 11L);
        exhibitionLead.updateContactInfo("13800000002", "same@example.com");
        Lead phoneLead = new Lead(303L, 88L, "北辰制造", "官网表单", 10L);
        phoneLead.updateContactInfo("13800000001", "beichen@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                websiteLead,
                exhibitionLead,
                phoneLead
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.tenantLeadDuplicates(88L, 10L, "admin");

        assertEquals(Arrays.asList("name", "phone", "email"), result.get("supportedTypes"));
        List<Map<String, Object>> groups = (List<Map<String, Object>>) result.get("duplicateGroups");
        assertEquals(3, groups.size());
        assertTrue(hasDuplicateLeadGroup(groups, "name", "未来科技", Arrays.asList(301L, 302L)));
        assertTrue(hasDuplicateLeadGroup(groups, "phone", "13800000001", Arrays.asList(301L, 303L)));
        assertTrue(hasDuplicateLeadGroup(groups, "email", "same@example.com", Arrays.asList(301L, 302L)));
        List<Map<String, Object>> leads = (List<Map<String, Object>>) groups.get(0).get("leads");
        assertEquals(301L, leads.get(0).get("id"));
        assertEquals("官网表单", leads.get(0).get("source"));
        assertEquals("13800000001", leads.get(0).get("phone"));
        assertEquals("same@example.com", leads.get(0).get("email"));
        assertTrue(leads.get(0).containsKey("createdAt"));
        assertTrue(leads.get(0).containsKey("lastFollowAt"));
        assertTrue(leads.get(0).containsKey("unfollowedDays"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertFalse(sqlSegment.contains("owner_user_id"));
    }

    /**
     * 验证普通成员重复线索检测只能基于本人负责线索，非重复名称不会进入检测结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantLeadDuplicatesForMemberOwnerScopeOnly() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "重复线索", "官网表单", 10L),
                new Lead(302L, 88L, "重复线索", "展会", 10L),
                new Lead(303L, 88L, "单条线索", "官网表单", 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.tenantLeadDuplicates(88L, 10L, "member");

        List<Map<String, Object>> groups = (List<Map<String, Object>>) result.get("duplicateGroups");
        assertEquals(1, groups.size());
        assertEquals("重复线索", groups.get(0).get("duplicateKey"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证重复线索合并只使用服务端租户和可见范围，合并后迁移跟进记录、删除重复线索并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeTenantDuplicateLeadsWithinCurrentTenantAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", null, null),
                new Lead(302L, 88L, " 未来科技 ", "展会", 10L)
        );
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadFollowRecordMapper", leadFollowRecordMapper);

        Map<String, Object> result = service.mergeTenantLeads(88L, 10L, "admin", map(
                "tenantId", 999L,
                "masterLeadId", 301L,
                "mergedLeadIds", Arrays.asList(302L)
        ));

        assertEquals(301L, result.get("masterLeadId"));
        assertEquals(Arrays.asList(302L), result.get("mergedLeadIds"));
        assertEquals(1, result.get("mergedCount"));
        assertEquals("name", result.get("duplicateReason"));
        ArgumentCaptor<QueryWrapper> selectCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper, times(2)).selectOne(selectCaptor.capture());
        for (QueryWrapper wrapper : selectCaptor.getAllValues()) {
            String sqlSegment = wrapper.getSqlSegment();
            assertTrue(sqlSegment.contains("tenant_id"));
            assertFalse(wrapper.getParamNameValuePairs().containsValue(999L));
            assertTrue(wrapper.getParamNameValuePairs().containsValue(88L));
        }
        ArgumentCaptor<UpdateWrapper> followUpdateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(leadFollowRecordMapper).update(isNull(), followUpdateCaptor.capture());
        assertTrue(followUpdateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(followUpdateCaptor.getValue().getSqlSegment().contains("lead_id"));
        assertTrue(followUpdateCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(followUpdateCaptor.getValue().getParamNameValuePairs().containsValue(302L));
        ArgumentCaptor<QueryWrapper> deleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).delete(deleteCaptor.capture());
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("id"));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(302L));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals(88L, auditLogCaptor.getValue().getTenantId());
        assertEquals(10L, auditLogCaptor.getValue().getActorUserId());
        assertEquals("lead.merged", auditLogCaptor.getValue().getAction());
        assertTrue(auditLogCaptor.getValue().getDetail().contains("301"));
        assertTrue(auditLogCaptor.getValue().getDetail().contains("302"));
    }

    /**
     * 验证手机号或邮箱重复的线索也可以在当前租户可见范围内合并，并补齐主线索缺失联系方式。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeTenantDuplicateLeadsByEmailAndFillMissingContactInfo() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Lead masterLead = new Lead(301L, 88L, "未来科技", null, null);
        masterLead.updateContactInfo(null, "same@example.com");
        Lead mergedLead = new Lead(302L, 88L, "未来科技华东", "展会", 10L);
        mergedLead.updateContactInfo("13800000002", "same@example.com");
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(masterLead, mergedLead);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadFollowRecordMapper", leadFollowRecordMapper);

        Map<String, Object> result = service.mergeTenantLeads(88L, 10L, "admin", map(
                "masterLeadId", 301L,
                "mergedLeadIds", Arrays.asList(302L),
                "duplicateType", "email"
        ));

        assertEquals("email", result.get("duplicateReason"));
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).update(leadCaptor.capture(), any(QueryWrapper.class));
        assertEquals("展会", leadCaptor.getValue().getSource());
        assertEquals(10L, leadCaptor.getValue().getOwnerUserId());
        assertEquals("13800000002", leadCaptor.getValue().getPhone());
        assertEquals("same@example.com", leadCaptor.getValue().getEmail());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getValue().getDetail().contains("重复原因=email"));
    }

    /**
     * 验证长期未跟进客户可批量生成客户来源跟进任务，并跳过已有未完成任务的客户避免重复待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFollowTasksForStaleCustomersWithoutDuplicatePendingTasks() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Customer staleCustomer = new Customer(501L, 88L, "沉默客户", 10L, null, "陈总");
        FollowTask completedTask = new FollowTask(701L, 88L, 10L, "customer", 501L,
                "历史跟进", "已沟通", LocalDateTime.now().minusDays(45));
        completedTask.complete(LocalDateTime.now().minusDays(45));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(completedTask));
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.createStaleCustomerFollowTasks(88L, 10L, "admin");

        assertEquals(1, result.get("createdCount"));
        assertEquals(0, result.get("skippedCount"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(10L, task.getOwnerUserId());
        assertEquals("customer", task.getSourceType());
        assertEquals(501L, task.getSourceId());
        assertTrue(task.getTitle().contains("沉默客户"));
        assertEquals("pending", task.getStatus());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("follow_task.stale_customer_created", auditCaptor.getValue().getAction());
    }

    /**
     * 验证长期未跟进客户自动生成任务会沉淀执行记录，便于后续运营排查自动化是否真实运行。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAutomationExecutionLogWhenCreatingStaleCustomerTasks() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Customer staleCustomer = new Customer(501L, 88L, "沉默客户", 10L, null, "陈总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        FollowTask completedTask = new FollowTask(701L, 88L, 10L, "customer", 501L,
                "历史跟进", "已沟通", LocalDateTime.now().minusDays(45));
        completedTask.complete(LocalDateTime.now().minusDays(45));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(completedTask));
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "automationExecutionLogMapper", executionLogMapper);

        service.createStaleCustomerFollowTasks(88L, 10L, "admin");

        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(executionLogMapper).insert(logCaptor.capture());
        AutomationExecutionLog log = logCaptor.getValue();
        assertEquals(88L, log.getTenantId());
        assertEquals("stale_customer_follow_task", log.getRuleCode());
        assertEquals("success", log.getStatus());
        assertEquals(1, log.getCreatedCount());
        assertEquals(0, log.getSkippedCount());
        assertNotNull(log.getExecutedAt());
    }

    /**
     * 验证普通成员不能通过合并接口处理本人不可见线索，避免借合并动作跨负责人删除数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMergeWhenMemberCannotReadMergedLead() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", "官网表单", 10L),
                null
        );
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadFollowRecordMapper", leadFollowRecordMapper);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "member", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList(302L)
                )));

        assertEquals("线索不存在或不属于当前企业", exception.getMessage());
        verify(leadFollowRecordMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证合并请求必须提供有效且不重复的被合并线索编号，不能把主线索放入被合并列表。
     */
    @Test
    void shouldRejectInvalidMergeLeadIds() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException emptyException = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "admin", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList()
                )));
        IllegalArgumentException duplicatedException = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "admin", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList(302L, 302L)
                )));
        IllegalArgumentException masterException = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "admin", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList(301L)
                )));

        assertEquals("请选择要合并的线索", emptyException.getMessage());
        assertEquals("被合并线索编号不能重复", duplicatedException.getMessage());
        assertEquals("主线索不能同时作为被合并线索", masterException.getMessage());
        verify(leadMapper, never()).selectOne(any(QueryWrapper.class));
    }

    /**
     * 验证单条分配成功后自动生成线索首次跟进任务，并写入任务创建审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFirstFollowTaskAfterAssigningTenantLead() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 10L));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), leadMapperProvider,
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadAssignmentHistoryMapper", historyMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.assignTenantLead(88L, 10L, 301L, map("ownerUserId", 20L));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("lead", task.getSourceType());
        assertEquals(301L, task.getSourceId());
        assertEquals("跟进线索：未来科技", task.getTitle());
        assertEquals("线索分配后自动生成首次跟进任务", task.getContent());
        assertEquals("pending", task.getStatus());
        assertNotNull(task.getDueAt());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, times(2)).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(log -> "follow_task.created".equals(log.getAction())
                        && log.getDetail().contains("301")
                        && log.getDetail().contains("20")));
    }

    /**
     * 验证线索进入跟进状态时自动生成下一步待办，状态变化由服务端当前租户线索决定。
     */
    @Test
    void shouldCreateFollowTaskWhenLeadStatusChangesToFollowing() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.updateTenantLead(88L, 10L, 301L, map(
                "name", "未来科技", "source", "官网", "status", "following"));

        assertEquals("following", result.get("status"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("lead", task.getSourceType());
        assertEquals(301L, task.getSourceId());
        assertEquals("线索状态变为跟进中后自动生成待办", task.getContent());
    }

    /**
     * 验证线索编辑最终更新也必须携带租户和线索编号条件，避免后续维护只按主键改写其他租户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantLeadWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        service.updateTenantLead(88L, 10L, 301L, map("name", "未来科技华东", "source", "展会"));

        ArgumentCaptor<QueryWrapper<Lead>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).update(any(Lead.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(301L));
        verify(leadMapper, never()).updateById(any(Lead.class));
    }

    /**
     * 验证线索删除最终删除条件同时绑定租户和线索编号，避免只按主键删除跨租户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteTenantLeadWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 20L));
        when(leadMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        service.deleteTenantLead(88L, 10L, 301L);

        ArgumentCaptor<QueryWrapper<Lead>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).delete(wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(301L));
        verify(leadMapper, never()).deleteById(anyLong());
    }

    /**
     * 验证批量分配成功后为每条线索创建首次跟进任务，任务负责人使用服务端校验后的目标负责人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFirstFollowTasksAfterBatchAssigningTenantLeads() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", "官网", 10L),
                new Lead(302L, 88L, "北辰制造", "展会", 10L)
        );
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), leadMapperProvider,
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadAssignmentHistoryMapper", historyMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.batchAssignTenantLeads(88L, 10L, map("ownerUserId", 20L, "leadIds", Arrays.asList(301L, 302L)));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper, times(2)).insert(taskCaptor.capture());
        List<FollowTask> tasks = taskCaptor.getAllValues();
        assertEquals(301L, tasks.get(0).getSourceId());
        assertEquals(302L, tasks.get(1).getSourceId());
        assertEquals(20L, tasks.get(0).getOwnerUserId());
        assertEquals(20L, tasks.get(1).getOwnerUserId());
    }

    /**
     * 验证自动分配成功后按照系统选择的负责人创建首次跟进任务，前端无法指定任务租户或负责人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFirstFollowTasksAfterAutoAssigningTenantLeads() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(1L, 88L, 20L, "member"),
                new TenantMember(2L, 88L, 21L, "member")
        ));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        when(userAccountMapper.selectById(21L)).thenReturn(new UserAccount(21L, "销售C", "sales-c@example.com", "hash"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 0L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", "官网", null),
                new Lead(302L, 88L, "北辰制造", "展会", null)
        );
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), leadMapperProvider,
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadAssignmentHistoryMapper", historyMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.autoAssignTenantLeads(88L, 10L, map("tenantId", 999L, "leadIds", Arrays.asList(301L, 302L)));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper, times(2)).insert(taskCaptor.capture());
        List<FollowTask> tasks = taskCaptor.getAllValues();
        assertEquals(88L, tasks.get(0).getTenantId());
        assertEquals(88L, tasks.get(1).getTenantId());
        assertEquals(20L, tasks.get(0).getOwnerUserId());
        assertEquals(21L, tasks.get(1).getOwnerUserId());
        assertEquals(301L, tasks.get(0).getSourceId());
        assertEquals(302L, tasks.get(1).getSourceId());
    }

    /**
     * 验证线索跟进设置新的下次跟进时间时复用当前未完成任务，避免同一线索产生重复待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRescheduleExistingPendingLeadFollowTaskInsteadOfCreatingDuplicate() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        LocalDateTime oldDueAt = LocalDateTime.now().plusDays(1);
        LocalDateTime nextFollowAt = LocalDateTime.now().plusDays(3);
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "线索跟进记录设置的下次沟通时间", oldDueAt);
        FollowTask completedTask = new FollowTask(802L, 88L, 20L, "lead", 301L,
                "历史线索任务", "已完成任务不应被改期", LocalDateTime.now().minusDays(1));
        completedTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask foreignTenantTask = new FollowTask(803L, 99L, 20L, "lead", 301L,
                "其他租户任务", "防御异常 Mapper 返回", oldDueAt);
        FollowTask otherLeadTask = new FollowTask(804L, 88L, 20L, "lead", 302L,
                "其他线索任务", "不属于当前线索", oldDueAt);
        FollowTask customerTask = new FollowTask(805L, 88L, 20L, "customer", 301L,
                "客户任务", "不是 lead 来源任务", oldDueAt);
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                pendingTask, completedTask, foreignTenantTask, otherLeadTask, customerTask
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "leadFollowRecordMapper", leadFollowRecordMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.createTenantLeadFollowRecord(88L, 10L, 301L, map(
                "followType", "phone",
                "content", "客户希望三天后再沟通",
                "nextFollowAt", nextFollowAt.toString()
        ));

        verify(followTaskMapper, never()).insert(any(FollowTask.class));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), wrapperCaptor.capture());
        assertEquals(801L, taskCaptor.getValue().getId());
        assertEquals("pending", taskCaptor.getValue().getStatus());
        assertEquals(nextFollowAt, taskCaptor.getValue().getDueAt());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, times(2)).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(log -> "follow_task.rescheduled".equals(log.getAction())
                        && log.getDetail().contains("301")
                        && log.getDetail().contains("801")));
    }

    /**
     * 验证线索转客户成功后只关闭当前租户当前线索的未完成任务，不改写历史任务或其他来源任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldClosePendingLeadFollowTasksAfterConvertingTenantLead() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 501L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "线索分配后自动生成首次跟进任务", LocalDateTime.now().plusDays(1));
        FollowTask completedTask = new FollowTask(802L, 88L, 20L, "lead", 301L,
                "历史线索任务", "已经完成的任务不应被关闭", LocalDateTime.now().minusDays(1));
        completedTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask foreignTenantTask = new FollowTask(803L, 99L, 20L, "lead", 301L,
                "其他租户任务", "防御异常 Mapper 返回", LocalDateTime.now().plusDays(1));
        FollowTask otherLeadTask = new FollowTask(804L, 88L, 20L, "lead", 302L,
                "其他线索任务", "不属于当前转化线索", LocalDateTime.now().plusDays(1));
        FollowTask customerTask = new FollowTask(805L, 88L, 20L, "customer", 301L,
                "客户任务", "不是 lead 来源任务", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                pendingTask, completedTask, foreignTenantTask, otherLeadTask, customerTask
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.convertTenantLead(88L, 10L, 301L, map());

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), wrapperCaptor.capture());
        assertEquals(801L, taskCaptor.getValue().getId());
        assertEquals("closed", taskCaptor.getValue().getStatus());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("follow_task.closed", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("301"));
        assertTrue(auditCaptor.getValue().getDetail().contains("1"));
    }

    /**
     * 验证完成跟进任务时最终写入仍带当前租户条件，避免只按主键更新跨租户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteTenantFollowTaskWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        FollowTask task = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "需要电话沟通", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.completeTenantFollowTask(88L, 20L, "member", 801L);

        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(any(FollowTask.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证延期跟进任务时最终写入仍带当前租户条件，避免前置读取后退化为主键更新。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPostponeTenantFollowTaskWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        FollowTask task = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "需要电话沟通", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.postponeTenantFollowTask(88L, 20L, "member", 801L,
                map("dueAt", LocalDateTime.now().plusDays(3).toString()));

        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(any(FollowTask.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证关闭跟进任务时最终写入仍带当前租户条件，避免误改其他租户同主键任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseTenantFollowTaskWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        FollowTask task = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "需要电话沟通", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.closeTenantFollowTask(88L, 20L, "member", 801L);

        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(any(FollowTask.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证重开跟进任务时最终写入仍带当前租户条件，保持任务状态回退的租户边界。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReopenTenantFollowTaskWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        FollowTask task = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "已关闭后重新跟进", LocalDateTime.now().plusDays(1));
        task.close(LocalDateTime.now().minusHours(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.reopenTenantFollowTask(88L, 20L, "member", 801L);

        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(any(FollowTask.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证线索转客户时可按服务端生成的客户编号创建后续客户任务，避免关闭线索任务后流程断档。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerFollowTaskAfterConvertingLeadWhenNextFollowAtProvided() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 501L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        LocalDateTime nextFollowAt = LocalDateTime.now().plusDays(2);

        service.convertTenantLead(88L, 10L, 301L, map(
                "tenantId", 999L,
                "ownerUserId", 999L,
                "sourceType", "manual",
                "sourceId", 999L,
                "nextFollowAt", nextFollowAt.toString()
        ));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("customer", task.getSourceType());
        assertEquals(501L, task.getSourceId());
        assertEquals(nextFollowAt, task.getDueAt());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("follow_task.created", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("501"));
    }

    /**
     * 验证客户时间线会展示当前客户已完成的客户来源跟进任务，并过滤其他来源、其他客户和未完成任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIncludeCompletedCustomerFollowTasksInCustomerTimeline() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(ownerHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        LocalDateTime completedAt = LocalDateTime.now().minusHours(2);
        FollowTask completedCustomerTask = new FollowTask(801L, 88L, 20L, "customer", 501L,
                "回访未来客户", "已确认下次采购预算", LocalDateTime.now().minusDays(1));
        completedCustomerTask.complete(completedAt);
        FollowTask pendingCustomerTask = new FollowTask(802L, 88L, 20L, "customer", 501L,
                "待完成客户任务", "未完成任务不进入客户过程", LocalDateTime.now().plusDays(1));
        FollowTask otherCustomerTask = new FollowTask(803L, 88L, 20L, "customer", 502L,
                "其他客户任务", "不属于当前客户", LocalDateTime.now().minusDays(1));
        otherCustomerTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask leadTask = new FollowTask(804L, 88L, 20L, "lead", 501L,
                "线索任务", "来源类型不属于客户", LocalDateTime.now().minusDays(1));
        leadTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask foreignTenantTask = new FollowTask(805L, 99L, 20L, "customer", 501L,
                "其他租户客户任务", "防御异常 Mapper 返回", LocalDateTime.now().minusDays(1));
        foreignTenantTask.complete(LocalDateTime.now().minusHours(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                completedCustomerTask, pendingCustomerTask, otherCustomerTask, leadTask, foreignTenantTask
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", ownerHistoryMapper);
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 20L, "member");

        Map<String, Object> followEvent = timeline.stream()
                .filter(event -> "customer_follow".equals(event.get("type")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("客户时间线缺少客户跟进事件"));
        assertEquals("客户跟进完成", followEvent.get("title"));
        assertEquals("完成跟进任务：回访未来客户，结果=已确认下次采购预算", followEvent.get("detail"));
        assertEquals(completedAt, followEvent.get("occurredAt"));
        assertEquals(801L, followEvent.get("sourceId"));
        assertEquals("follow_task", followEvent.get("sourceType"));
        assertEquals(1L, timeline.stream()
                .filter(event -> "customer_follow".equals(event.get("type")))
                .count());
    }

    /**
     * 验证普通销售读取他人客户时间线时会先被客户负责人边界拦截，不继续查询跟进任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerTimelineFollowTasksForUnauthorizedOwner() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 21L, null, "陈总"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.tenantCustomerTimeline(88L, 501L, 20L, "member"));

        assertEquals("无权读取该 CRM 数据", exception.getMessage());
        verify(followTaskMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证客户负责人实际变化时写入结构化负责人历史，原负责人来自服务端客户记录而不是前端参数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordCustomerOwnerHistoryWhenOwnerChanges() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper historyMapper = mock(CustomerOwnerHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(1L, 88L, 21L, "member"));
        when(userAccountMapper.selectById(21L))
                .thenReturn(new UserAccount(21L, "销售B", "sales-b@example.com", "hash"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), customerMapperProvider,
                missingProvider(), userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", historyMapper);

        service.updateTenantCustomer(88L, 10L, 501L, map(
                "name", "未来客户",
                "contactName", "陈总",
                "ownerUserId", 21L,
                "fromOwnerUserId", 999L,
                "tenantId", 999L
        ));

        ArgumentCaptor<CustomerOwnerHistory> historyCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        CustomerOwnerHistory history = historyCaptor.getValue();
        assertEquals(88L, history.getTenantId());
        assertEquals(501L, history.getCustomerId());
        assertEquals(20L, history.getFromOwnerUserId());
        assertEquals(21L, history.getToOwnerUserId());
        assertEquals(10L, history.getActorUserId());
        assertNotNull(history.getChangedAt());
    }

    /**
     * 验证客户编辑最终更新也必须携带租户和客户编号条件，避免跨租户主键改写客户资料。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantCustomerWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(customerMapper.update(any(Customer.class), any(QueryWrapper.class))).thenReturn(1);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L))
                .thenReturn(new UserAccount(20L, "原负责人", "owner@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), customerMapperProvider,
                missingProvider(), userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        service.updateTenantCustomer(88L, 10L, 501L, map(
                "name", "未来客户华东",
                "contactName", "陈总",
                "priority", "normal",
                "ownerUserId", 20L
        ));

        ArgumentCaptor<QueryWrapper<Customer>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).update(any(Customer.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        verify(customerMapper, never()).updateById(any(Customer.class));
    }

    /**
     * 验证客户删除最终删除条件同时绑定租户和客户编号，避免只按主键删除其他租户客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteTenantCustomerWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(customerMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());

        service.deleteTenantCustomer(88L, 10L, 501L);

        ArgumentCaptor<QueryWrapper<Customer>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).delete(wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        verify(customerMapper, never()).deleteById(anyLong());
    }

    /**
     * 验证客户联系人编辑最终更新必须携带租户、客户和联系人编号条件，主联系人清理也只能影响当前租户当前客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantCustomerContactWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        Contact contact = new Contact(601L, 88L, 501L, "陈总", "采购负责人",
                "13800000001", "chen@example.com", false);
        when(contactMapper.selectOne(any(QueryWrapper.class))).thenReturn(contact);
        when(contactMapper.update(any(Contact.class), any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);

        service.updateTenantCustomerContact(88L, 10L, 501L, 601L, map(
                "name", "陈总",
                "title", "采购总监",
                "phone", "13800000002",
                "email", "new@example.com",
                "primary", true
        ));

        ArgumentCaptor<UpdateWrapper> clearCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(contactMapper).update((Contact) isNull(), clearCaptor.capture());
        String clearSqlSegment = clearCaptor.getValue().getSqlSegment();
        assertTrue(clearSqlSegment.contains("tenant_id"));
        assertTrue(clearSqlSegment.contains("customer_id"));
        assertTrue(clearSqlSegment.contains("is_primary"));
        assertTrue(clearCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(clearCaptor.getValue().getParamNameValuePairs().containsValue(501L));

        ArgumentCaptor<Contact> contactCaptor = ArgumentCaptor.forClass(Contact.class);
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(contactMapper, times(2)).update(contactCaptor.capture(), wrapperCaptor.capture());
        int contactUpdateIndex = -1;
        for (int i = 0; i < contactCaptor.getAllValues().size(); i++) {
            Contact updatedContact = contactCaptor.getAllValues().get(i);
            if (updatedContact != null) {
                contactUpdateIndex = i;
                assertEquals(601L, updatedContact.getId());
                assertEquals("采购总监", updatedContact.getTitle());
                break;
            }
        }
        assertTrue(contactUpdateIndex >= 0);
        String updateSqlSegment = wrapperCaptor.getAllValues().get(contactUpdateIndex).getSqlSegment();
        assertTrue(updateSqlSegment.contains("tenant_id"));
        assertTrue(updateSqlSegment.contains("customer_id"));
        assertTrue(updateSqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getAllValues().get(contactUpdateIndex).getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getAllValues().get(contactUpdateIndex).getParamNameValuePairs().containsValue(501L));
        assertTrue(wrapperCaptor.getAllValues().get(contactUpdateIndex).getParamNameValuePairs().containsValue(601L));
        verify(contactMapper, never()).updateById(any(Contact.class));
    }

    /**
     * 验证联系人条件更新遇到主联系人唯一约束冲突时返回稳定中文业务错误，不暴露底层 SQL 或索引名。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMaskPrimaryContactConflictWhenUpdatingContactWithinTenant() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        Contact contact = new Contact(601L, 88L, 501L, "陈总", "采购负责人",
                "13800000001", "chen@example.com", false);
        when(contactMapper.selectOne(any(QueryWrapper.class))).thenReturn(contact);
        when(contactMapper.update(any(Contact.class), any(QueryWrapper.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("idx_contact_primary"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.updateTenantCustomerContact(88L, 10L, 501L, 601L, map(
                        "name", "陈总",
                        "title", "采购总监",
                        "phone", "13800000002",
                        "email", "new@example.com",
                        "primary", false
                )));

        assertEquals("当前客户已存在主要联系人，请刷新后重试", exception.getMessage());
        verify(contactMapper).update(any(Contact.class), any(QueryWrapper.class));
        verify(contactMapper, never()).updateById(any(Contact.class));
    }

    /**
     * 验证客户时间线展示负责人变更事件，并只读取当前租户当前客户的历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIncludeCustomerOwnerHistoryInCustomerTimeline() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerOwnerHistoryMapper historyMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 21L, null, "陈总"));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        CustomerOwnerHistory history = new CustomerOwnerHistory(901L, 88L, 501L, 20L, 21L, 10L);
        CustomerOwnerHistory otherCustomerHistory = new CustomerOwnerHistory(902L, 88L, 502L, 20L, 21L, 10L);
        CustomerOwnerHistory foreignTenantHistory = new CustomerOwnerHistory(903L, 99L, 501L, 20L, 21L, 10L);
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                history, otherCustomerHistory, foreignTenantHistory
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", historyMapper);
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 21L, "member");

        Map<String, Object> ownerEvent = timeline.stream()
                .filter(event -> "customer_owner_changed".equals(event.get("type")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("客户时间线缺少负责人变更事件"));
        assertEquals("客户负责人变更", ownerEvent.get("title"));
        assertEquals("负责人由用户20变更为用户21，操作人=用户10", ownerEvent.get("detail"));
        assertEquals(history.getChangedAt(), ownerEvent.get("occurredAt"));
        assertEquals(901L, ownerEvent.get("sourceId"));
        assertEquals("customer_owner_history", ownerEvent.get("sourceType"));
        assertEquals(1L, timeline.stream()
                .filter(event -> "customer_owner_changed".equals(event.get("type")))
                .count());
    }

    /**
     * 验证客户负责人可以为本人客户添加内部备注，租户、客户和操作人都由服务端决定。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerNoteForReadableCustomer() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);

        Map<String, Object> result = service.createTenantCustomerNote(88L, 20L, "member", 501L, map(
                "tenantId", 999L,
                "customerId", 999L,
                "actorUserId", 999L,
                "content", "客户需要法务确认合同条款"
        ));

        ArgumentCaptor<CustomerNote> noteCaptor = ArgumentCaptor.forClass(CustomerNote.class);
        verify(noteMapper).insert(noteCaptor.capture());
        CustomerNote note = noteCaptor.getValue();
        assertEquals(88L, note.getTenantId());
        assertEquals(501L, note.getCustomerId());
        assertEquals(20L, note.getActorUserId());
        assertEquals("客户需要法务确认合同条款", note.getContent());
        assertEquals("客户需要法务确认合同条款", result.get("content"));
    }

    /**
     * 验证普通销售不能给他人负责客户添加内部备注。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerNoteForUnauthorizedOwner() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 21L, null, "陈总"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createTenantCustomerNote(88L, 20L, "member", 501L, map("content", "越权备注")));

        assertEquals("无权读取该 CRM 数据", exception.getMessage());
        verify(noteMapper, never()).insert(any(CustomerNote.class));
    }

    /**
     * 验证客户时间线展示当前客户内部备注，并过滤其他客户或其他租户备注。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIncludeCustomerNotesInCustomerTimeline() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerOwnerHistoryMapper historyMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        CustomerNote note = new CustomerNote(701L, 88L, 501L, 20L, "客户需要法务确认合同条款");
        CustomerNote otherCustomerNote = new CustomerNote(702L, 88L, 502L, 20L, "其他客户备注");
        CustomerNote foreignTenantNote = new CustomerNote(703L, 99L, 501L, 20L, "其他租户备注");
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(note, otherCustomerNote, foreignTenantNote));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", historyMapper);
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 20L, "member");

        Map<String, Object> noteEvent = timeline.stream()
                .filter(event -> "customer_note".equals(event.get("type")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("客户时间线缺少内部备注事件"));
        assertEquals("内部备注", noteEvent.get("title"));
        assertEquals("客户需要法务确认合同条款，操作人=用户20", noteEvent.get("detail"));
        assertEquals(note.getCreatedAt(), noteEvent.get("occurredAt"));
        assertEquals(701L, noteEvent.get("sourceId"));
        assertEquals("customer_note", noteEvent.get("sourceType"));
        assertEquals(1L, timeline.stream()
                .filter(event -> "customer_note".equals(event.get("type")))
                .count());
    }

    /**
     * 验证商机阶段变化时记录结构化阶段历史，客户和原阶段来自服务端已加载商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordOpportunityStageHistoryWhenStageChanges() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Opportunity(901L, 88L, 501L,
                "年度采购", 20L, 100000, "proposal", LocalDate.now().plusDays(20), null));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", historyMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", mock(FollowTaskMapper.class));

        service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map("stage", "won", "customerId", 999L));

        ArgumentCaptor<OpportunityStageHistory> historyCaptor = ArgumentCaptor.forClass(OpportunityStageHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        OpportunityStageHistory history = historyCaptor.getValue();
        assertEquals(88L, history.getTenantId());
        assertEquals(501L, history.getCustomerId());
        assertEquals(901L, history.getOpportunityId());
        assertEquals("proposal", history.getFromStage());
        assertEquals("won", history.getToStage());
        assertEquals(20L, history.getActorUserId());
    }

    /**
     * 验证商机阶段推进最终更新也必须携带租户和商机编号条件，避免跨租户主键改写商机状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantOpportunityStageWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L,
                "年度采购", 20L, 100000, "proposal", LocalDate.now().plusDays(20), null);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(opportunityMapper.update(any(Opportunity.class), any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", historyMapper);

        service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map("stage", "won"));

        ArgumentCaptor<QueryWrapper<Opportunity>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).update(any(Opportunity.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(901L));
        verify(opportunityMapper, never()).updateById(any(Opportunity.class));
    }

    /**
     * 验证商机资料编辑最终更新也必须携带租户和商机编号条件，避免跨租户主键改写商机金额或日期。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantOpportunityWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L,
                "年度采购", 20L, 100000, "proposal", LocalDate.now().plusDays(20), null);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(opportunityMapper.update(any(Opportunity.class), any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.updateTenantOpportunity(88L, 20L, "member", 901L, map(
                "name", "年度采购续约",
                "amountCent", 120000,
                "stage", "proposal",
                "expectedCloseDate", LocalDate.now().plusDays(30).toString()
        ));

        ArgumentCaptor<QueryWrapper<Opportunity>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).update(any(Opportunity.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(901L));
        verify(opportunityMapper, never()).updateById(any(Opportunity.class));
    }

    /**
     * 验证商机资料编辑触发的自动待办改期必须按租户和任务编号更新，避免只按任务主键改写其他租户任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRescheduleOpportunityFollowTaskWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L,
                "年度采购", 20L, 100000, "proposal", LocalDate.now().plusDays(20), null);
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "opportunity", 901L,
                "跟进商机：年度采购", "原计划", LocalDateTime.now().plusDays(1));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(opportunityMapper.update(any(Opportunity.class), any(QueryWrapper.class))).thenReturn(1);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(pendingTask);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.updateTenantOpportunity(88L, 20L, "member", 901L, map(
                "name", "年度采购续约",
                "amountCent", 120000,
                "stage", "proposal",
                "nextFollowAt", LocalDateTime.now().plusDays(3).toString()
        ));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), wrapperCaptor.capture());
        assertEquals(801L, taskCaptor.getValue().getId());
        assertEquals("pending", taskCaptor.getValue().getStatus());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(801L));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证商机关闭阶段触发的自动待办关闭必须按租户和任务编号更新，避免跨租户主键关闭任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseOpportunityFollowTaskWithTenantScopedCondition() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L,
                "年度采购", 20L, 100000, "proposal", LocalDate.now().plusDays(20), null);
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "opportunity", 901L,
                "跟进商机：年度采购", "预计成交日期：" + LocalDate.now().plusDays(20), LocalDateTime.now().plusDays(1));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(opportunityMapper.update(any(Opportunity.class), any(QueryWrapper.class))).thenReturn(1);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(pendingTask);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", historyMapper);

        service.updateTenantOpportunityStage(88L, 20L, "member", 901L, map("stage", "won"));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), wrapperCaptor.capture());
        assertEquals(801L, taskCaptor.getValue().getId());
        assertEquals("closed", taskCaptor.getValue().getStatus());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(801L));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证商机自动待办同步遇到异常返回的其他租户任务时不会改写该任务，而是重新按当前租户创建任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotUpdateForeignTenantOpportunityFollowTaskWhenSyncing() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L,
                "年度采购", 20L, 100000, "proposal", LocalDate.now().plusDays(20), null);
        FollowTask foreignTask = new FollowTask(801L, 99L, 20L, "opportunity", 901L,
                "其他租户任务", "不应被当前租户改写", LocalDateTime.now().plusDays(1));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(opportunityMapper.update(any(Opportunity.class), any(QueryWrapper.class))).thenReturn(1);
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(foreignTask);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.updateTenantOpportunity(88L, 20L, "member", 901L, map(
                "name", "年度采购续约",
                "amountCent", 120000,
                "stage", "proposal",
                "nextFollowAt", LocalDateTime.now().plusDays(3).toString()
        ));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals(88L, taskCaptor.getValue().getTenantId());
        assertEquals(901L, taskCaptor.getValue().getSourceId());
        verify(followTaskMapper, never()).update(any(FollowTask.class), any(QueryWrapper.class));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证客户时间线展示当前客户商机阶段历史，并过滤其他客户或其他租户历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIncludeOpportunityStageHistoryInCustomerTimeline() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(ownerHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        OpportunityStageHistory won = new OpportunityStageHistory(801L, 88L, 501L, 901L, "proposal", "won", 10L);
        OpportunityStageHistory lostOtherCustomer = new OpportunityStageHistory(802L, 88L, 502L, 902L, "proposal", "lost", 10L);
        OpportunityStageHistory foreignTenant = new OpportunityStageHistory(803L, 99L, 501L, 903L, "proposal", "won", 10L);
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won, lostOtherCustomer, foreignTenant));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", ownerHistoryMapper);
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 20L, "member");

        Map<String, Object> stageEvent = timeline.stream()
                .filter(event -> "opportunity_stage_changed".equals(event.get("type")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("客户时间线缺少商机阶段变更事件"));
        assertEquals("商机赢单", stageEvent.get("title"));
        assertEquals("商机 901 阶段由报价方案变更为赢单，操作人=用户10", stageEvent.get("detail"));
        assertEquals(won.getChangedAt(), stageEvent.get("occurredAt"));
        assertEquals(801L, stageEvent.get("sourceId"));
        assertEquals("opportunity_stage_history", stageEvent.get("sourceType"));
        assertEquals(1L, timeline.stream()
                .filter(event -> "opportunity_stage_changed".equals(event.get("type")))
                .count());
    }

    /**
     * 验证编辑客户导致评分变化时会写入评分历史，旧分数和新分数都由服务端按当前租户数据计算。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordCustomerScoreHistoryWhenCustomerScoreChanges() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerScoreHistoryMapper scoreHistoryMapper = mock(CustomerScoreHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        Customer customer = new Customer(501L, 88L, "评分客户", 20L, null, "王经理");
        customer.updatePriority("normal");
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(201L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售", "sales@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), customerMapperProvider,
                missingProvider(), userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "customerScoreHistoryMapper", scoreHistoryMapper);

        service.updateTenantCustomer(88L, 10L, 501L, map(
                "name", "评分客户",
                "contactName", "王经理",
                "priority", "vip",
                "ownerUserId", 20L
        ));

        ArgumentCaptor<CustomerScoreHistory> historyCaptor = ArgumentCaptor.forClass(CustomerScoreHistory.class);
        verify(scoreHistoryMapper).insert(historyCaptor.capture());
        CustomerScoreHistory history = historyCaptor.getValue();
        assertEquals(88L, history.getTenantId());
        assertEquals(501L, history.getCustomerId());
        assertEquals(20, history.getOldScore());
        assertEquals(65, history.getNewScore());
        assertEquals("普通维护", history.getOldLevel());
        assertEquals("重点关注", history.getNewLevel());
        assertEquals("客户优先级调整", history.getChangeReason());
        assertEquals(10L, history.getActorUserId());
    }

    /**
     * 验证客户时间线展示当前客户评分变化，并过滤其他客户或其他租户的评分历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldShowCustomerScoreHistoryInCustomerTimeline() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        CustomerScoreHistoryMapper scoreHistoryMapper = mock(CustomerScoreHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        Customer customer = new Customer(501L, 88L, "评分客户", 20L, null, "王经理");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(ownerHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(scoreHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerScoreHistory(301L, 88L, 501L, 20, 65, "普通维护", "重点关注",
                        "客户优先级调整", 10L),
                new CustomerScoreHistory(302L, 88L, 999L, 20, 65, "普通维护", "重点关注",
                        "其他客户评分", 10L),
                new CustomerScoreHistory(303L, 99L, 501L, 20, 65, "普通维护", "重点关注",
                        "其他租户评分", 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", ownerHistoryMapper);
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);
        ReflectionTestUtils.setField(service, "customerScoreHistoryMapper", scoreHistoryMapper);

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 20L, "member");

        Map<String, Object> scoreEvent = timeline.stream()
                .filter(event -> "customer_score_changed".equals(event.get("type")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("客户时间线缺少评分变化事件"));
        assertEquals("客户评分变化", scoreEvent.get("title"));
        assertEquals("评分由20（普通维护）变为65（重点关注），原因=客户优先级调整，操作人=用户10",
                scoreEvent.get("detail"));
        assertEquals(301L, scoreEvent.get("sourceId"));
        assertEquals("customer_score_history", scoreEvent.get("sourceType"));
        assertEquals(1L, timeline.stream()
                .filter(event -> "customer_score_changed".equals(event.get("type")))
                .count());
    }

    /**
     * 验证客户时间线会对联系人和商机查询结果做二次归属校验，避免异常 Mapper 返回导致跨客户或跨租户串数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterForeignContactsAndOpportunitiesInCustomerTimeline() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        Contact currentContact = new Contact(601L, 88L, 501L, "陈总", "采购负责人",
                null, null, true);
        Contact otherCustomerContact = new Contact(602L, 88L, 502L, "其他客户联系人", "法务",
                null, null, false);
        Contact foreignTenantContact = new Contact(603L, 99L, 501L, "其他租户联系人", "老板",
                null, null, false);
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                currentContact, otherCustomerContact, foreignTenantContact
        ));
        Opportunity currentOpportunity = new Opportunity(701L, 88L, 501L, "年度采购", 20L,
                100000, "proposal", LocalDate.now().plusDays(20), null);
        Opportunity otherCustomerOpportunity = new Opportunity(702L, 88L, 502L, "其他客户商机", 20L,
                200000, "proposal", LocalDate.now().plusDays(30), null);
        Opportunity foreignTenantOpportunity = new Opportunity(703L, 99L, 501L, "其他租户商机", 20L,
                300000, "proposal", LocalDate.now().plusDays(40), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                currentOpportunity, otherCustomerOpportunity, foreignTenantOpportunity
        ));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(ownerHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(stageHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "contactMapper", contactMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "customerOwnerHistoryMapper", ownerHistoryMapper);
        ReflectionTestUtils.setField(service, "customerNoteMapper", noteMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);

        List<Map<String, Object>> timeline = service.tenantCustomerTimeline(88L, 501L, 20L, "member");

        assertEquals(1L, timeline.stream()
                .filter(event -> "contact".equals(event.get("type")))
                .count());
        assertTrue(timeline.stream().anyMatch(event -> "新增联系人 陈总（采购负责人）".equals(event.get("detail"))));
        assertFalse(timeline.stream().anyMatch(event -> String.valueOf(event.get("detail")).contains("其他客户")));
        assertFalse(timeline.stream().anyMatch(event -> String.valueOf(event.get("detail")).contains("其他租户")));
        assertEquals(1L, timeline.stream()
                .filter(event -> "opportunity".equals(event.get("type")))
                .count());
        assertTrue(timeline.stream().anyMatch(event -> "商机 年度采购，阶段=报价方案".equals(event.get("detail"))));
    }

    /**
     * 验证当前租户摘要在 Mapper 可用时从真实业务表聚合，避免工作台继续展示固定演示数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadCurrentTenantSummaryFromMappersWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(tenantMapper.selectById(99L)).thenReturn(new Tenant(99L, "真实企业"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 99L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(18L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(7L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, missingProvider(), missingProvider(), missingProvider(),
                missingProvider());

        Map<String, Object> summary = service.currentTenant(99L);

        assertEquals(99L, summary.get("tenantId"));
        assertEquals("真实企业", summary.get("name"));
        assertEquals("基础版", summary.get("planName"));
        assertEquals(4L, summary.get("memberCount"));
        assertEquals(18L, summary.get("customerUsage"));
        assertEquals(500, summary.get("customerLimit"));
        assertEquals(7L, summary.get("leadCount"));
    }

    /**
     * 验证当前租户摘要查询真实表异常时回落演示数据，避免数据库未配置好时工作台接口 500。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackCurrentTenantSummaryWhenTenantMapperFails() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMapper.selectById(1L)).thenThrow(new RuntimeException("database access denied"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> summary = service.currentTenant(1L);

        assertEquals(1L, summary.get("tenantId"));
        assertEquals("星河科技", summary.get("name"));
        assertEquals("免费版", summary.get("planName"));
        assertEquals(3, summary.get("memberCount"));
    }

    /**
     * 验证租户看板摘要会先校验套餐看板权益，再读取当前租户摘要数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadTenantDashboardWhenPlanAllowsAnalytics() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        when(tenantMapper.selectById(99L)).thenReturn(new Tenant(99L, "真实企业"));
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(18L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(7L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, tenantMemberMapperProvider, missingProvider(), customerMapperProvider,
                leadMapperProvider, missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        Map<String, Object> summary = service.tenantDashboard(99L);

        assertEquals(99L, summary.get("tenantId"));
        assertEquals("真实企业", summary.get("name"));
        assertEquals(4L, summary.get("memberCount"));
        assertEquals(18L, summary.get("customerUsage"));
        assertEquals(7L, summary.get("leadCount"));
        verify(entitlementService).ensureFeatureEnabled(99L, "analytics");
    }

    /**
     * 验证演示租户在真实订阅尚未初始化时仍能进入登录后的工作台首屏，避免演示账号被权益表缺失阻断。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackDemoTenantDashboardWhenSubscriptionMissing() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        when(tenantMapper.selectById(1L)).thenReturn(null);
        doThrow(new IllegalStateException("当前租户未开通有效订阅"))
                .when(entitlementService).ensureFeatureEnabled(1L, "analytics");
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        Map<String, Object> summary = service.tenantDashboard(1L);

        assertEquals(1L, summary.get("tenantId"));
        assertEquals("星河科技", summary.get("name"));
        assertEquals("免费版", summary.get("planName"));
        verify(entitlementService).ensureFeatureEnabled(1L, "analytics");
    }

    /**
     * 验证套餐未开通看板时直接拒绝，不继续读取租户摘要数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantDashboardWhenPlanDisablesAnalytics() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        doThrow(new IllegalStateException("当前套餐未开通该功能"))
                .when(entitlementService).ensureFeatureEnabled(99L, "analytics");
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.tenantDashboard(99L));

        assertEquals("当前套餐未开通该功能", exception.getMessage());
        verify(tenantMapper, never()).selectById(99L);
    }

    /**
     * 验证平台租户列表在 Mapper 可用时读取真实租户、订阅、套餐和客户用量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformTenantsFromMappersWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业")));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, customerMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> tenants = service.platformTenants();

        assertEquals(1, tenants.size());
        assertEquals(88L, tenants.get(0).get("tenantId"));
        assertEquals("真实企业", tenants.get(0).get("name"));
        assertEquals("basic", tenants.get(0).get("planCode"));
        assertEquals("基础版", tenants.get(0).get("planName"));
        assertEquals("active", tenants.get(0).get("status"));
        assertEquals("12/500", tenants.get(0).get("usage"));
    }

    /**
     * 验证平台查看租户列表会写入脱敏审计摘要，避免跨租户只读入口无法追踪操作者。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenViewingPlatformTenants() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Tenant activeTenant = new Tenant(88L, "真实企业");
        Tenant inactiveTenant = new Tenant(89L, "欠费企业");
        inactiveTenant.changeStatus("inactive", "客户欠费");
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(activeTenant, inactiveTenant));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(1L, 88L, "professional", "manual"))
                .thenReturn(new Subscription(2L, 89L, "basic", "manual"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L).thenReturn(3L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, customerMapperProvider,
                missingProvider(), missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> tenants = service.platformTenants(2L);

        assertEquals(2, tenants.size());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.tenant_list_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看租户列表"));
        assertTrue(detail.contains("count=2"));
        assertTrue(detail.contains("activeCount=1"));
        assertTrue(detail.contains("inactiveCount=1"));
        assertTrue(detail.contains("paidPlanCount=2"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(detail.contains("真实企业"));
        assertFalse(detail.contains("欠费企业"));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("北辰咨询"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("select "));
        assertFalse(lowerDetail.contains("contact"));
        assertFalse(lowerDetail.contains("order"));
    }

    /**
     * 验证平台可停用真实租户，并写入平台操作审计，便于运营处理企业封禁或恢复。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformTenantStatusAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Tenant tenant = new Tenant(88L, "真实企业");
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.updatePlatformTenantStatus(2L, 88L, map(
                "status", "inactive",
                "statusReason", "客户长期欠费，暂停服务"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("真实企业", result.get("name"));
        assertEquals("inactive", result.get("status"));
        assertEquals("客户长期欠费，暂停服务", result.get("statusReason"));
        assertEquals("inactive", tenant.getStatus());
        assertEquals("客户长期欠费，暂停服务", tenant.getStatusReason());
        verify(tenantMapper).updateById(tenant);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("tenant.status_changed", auditLog.getAction());
        assertEquals("平台租户 88 状态更新为 inactive，原因=客户长期欠费，暂停服务", auditLog.getDetail());
    }

    /**
     * 验证平台租户状态历史会先校验企业存在，再按平台状态变更审计返回最近记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformTenantStatusHistoryFromAuditLogs() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        AuditLog newest = new AuditLog(301L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 inactive，原因=欠费停用");
        ReflectionTestUtils.setField(newest, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        AuditLog older = new AuditLog(302L, null, 3L, "tenant.status_changed",
                "平台租户 88 状态更新为 active，原因=续费恢复");
        ReflectionTestUtils.setField(older, "createdAt", LocalDateTime.of(2026, 5, 19, 9, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(newest, older));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(3L)).thenReturn(new UserAccount(3L, "平台运营",
                "platform-operator@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformTenantStatusHistory(88L);

        assertEquals(2, history.size());
        assertEquals(301L, history.get(0).get("id"));
        assertEquals(88L, history.get(0).get("tenantId"));
        assertEquals("tenant.status_changed", history.get(0).get("action"));
        assertEquals("状态变更", history.get(0).get("actionLabel"));
        assertEquals("平台租户 88 状态更新为 inactive，原因=欠费停用", history.get(0).get("detail"));
        assertEquals(2L, history.get(0).get("actorUserId"));
        assertEquals("平台管理员", history.get(0).get("actor"));
        assertEquals(LocalDateTime.of(2026, 5, 20, 10, 0), history.get(0).get("createdAt"));
        assertFalse(history.get(0).containsKey("passwordHash"));
        assertFalse(history.get(0).containsKey("token"));
        assertFalse(history.get(0).containsKey("secret"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(auditLogMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("action"));
        assertTrue(sqlSegment.contains("detail"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue("tenant.status_changed"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().values().stream()
                .anyMatch(value -> String.valueOf(value).startsWith("平台租户 88 ")));
    }

    /**
     * 验证租户状态历史查询不会把其他租户或其他动作的审计误归入当前企业。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterOtherTenantStatusHistoryRows() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new AuditLog(401L, null, 2L, "tenant.status_changed",
                        "平台租户 88 状态更新为 inactive，原因=欠费停用"),
                new AuditLog(402L, null, 2L, "tenant.status_changed",
                        "平台租户 889 状态更新为 inactive，原因=其他企业"),
                new AuditLog(403L, null, 2L, "tenant.detail_viewed",
                        "平台租户 88 状态更新为 inactive，原因=错误动作")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformTenantStatusHistory(88L);

        assertEquals(1, history.size());
        assertEquals(401L, history.get(0).get("id"));
        assertEquals("平台租户 88 状态更新为 inactive，原因=欠费停用", history.get(0).get("detail"));
    }

    /**
     * 验证平台租户状态历史支持按目标状态和状态变更时间筛选，便于运营聚焦指定处置窗口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterPlatformTenantStatusHistoryByStatusAndTimeRange() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        AuditLog inactiveInRange = new AuditLog(411L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 inactive，原因=欠费停用");
        ReflectionTestUtils.setField(inactiveInRange, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        AuditLog activeInRange = new AuditLog(412L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 active，原因=续费恢复");
        ReflectionTestUtils.setField(activeInRange, "createdAt", LocalDateTime.of(2026, 5, 20, 11, 0));
        AuditLog inactiveOutOfRange = new AuditLog(413L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 inactive，原因=历史欠费");
        ReflectionTestUtils.setField(inactiveOutOfRange, "createdAt", LocalDateTime.of(2026, 5, 19, 9, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                inactiveInRange, activeInRange, inactiveOutOfRange
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformTenantStatusHistory(88L, "inactive",
                "2026-05-20T00:00:00", "2026-05-20T23:59:59");

        assertEquals(1, history.size());
        assertEquals(411L, history.get(0).get("id"));
        assertEquals("平台租户 88 状态更新为 inactive，原因=欠费停用", history.get(0).get("detail"));
    }

    /**
     * 验证平台订阅到期提醒历史从审计日志读取，并且 tenantId 精确匹配，避免 88 误命中 889。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadSubscriptionExpiryReminderHistoryWithExactTenantMatch() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        AuditLog newest = new AuditLog(501L, null, 2L, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=88，tenantName=真实企业，channel=phone，note=已电话确认续费意向");
        ReflectionTestUtils.setField(newest, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        AuditLog batch = new AuditLog(502L, null, 3L, "subscription.expiry_reminded",
                "订阅到期批量提醒 tenantId=88，tenantName=真实企业，channel=email，note=统一发送续费提醒");
        ReflectionTestUtils.setField(batch, "createdAt", LocalDateTime.of(2026, 5, 19, 9, 0));
        AuditLog otherTenant = new AuditLog(503L, null, 2L, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=889，tenantName=其他企业，channel=phone，note=不应出现");
        AuditLog otherAction = new AuditLog(504L, null, 2L, "tenant.status_changed",
                "订阅到期提醒 tenantId=88，tenantName=真实企业，channel=phone，note=错误动作");
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(newest, batch, otherTenant, otherAction));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(3L)).thenReturn(new UserAccount(3L, "平台运营",
                "platform-operator@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformSubscriptionExpiryReminderHistory(88L);

        assertEquals(2, history.size());
        assertEquals(501L, history.get(0).get("id"));
        assertEquals(88L, history.get(0).get("tenantId"));
        assertEquals("phone", history.get(0).get("channel"));
        assertEquals("已电话确认续费意向", history.get(0).get("noteSummary"));
        assertEquals("平台管理员", history.get(0).get("actor"));
        assertEquals(LocalDateTime.of(2026, 5, 20, 10, 0), history.get(0).get("createdAt"));
        assertEquals("email", history.get(1).get("channel"));
        assertEquals("统一发送续费提醒", history.get(1).get("noteSummary"));
        assertFalse(history.get(0).containsKey("password"));
        assertFalse(history.get(0).containsKey("token"));
        assertFalse(history.get(0).containsKey("secret"));
        assertFalse(history.get(0).containsKey("providerTradeNo"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(auditLogMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("action"));
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("detail"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().values().stream()
                .anyMatch(value -> String.valueOf(value).contains("subscription.expiry_reminded")));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().values().stream()
                .anyMatch(value -> String.valueOf(value).contains("订阅到期提醒 tenantId=88，")
                        || String.valueOf(value).contains("订阅到期批量提醒 tenantId=88，")));
    }

    /**
     * 验证平台租户状态历史导出复用筛选结果，并且 CSV 只使用后端脱敏后的详情。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportFilteredPlatformTenantStatusHistoryWithSanitizedDetail() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        AuditLog sensitiveLog = new AuditLog(421L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 inactive，passwordHash=[REDACTED]");
        ReflectionTestUtils.setField(sensitiveLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        AuditLog activeLog = new AuditLog(422L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 active，原因=续费恢复");
        ReflectionTestUtils.setField(activeLog, "createdAt", LocalDateTime.of(2026, 5, 20, 11, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(sensitiveLog, activeLog));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> export = service.exportPlatformTenantStatusHistory(88L, "inactive",
                "2026-05-20T00:00:00", "2026-05-20T23:59:59");

        assertEquals("platform-tenant-88-status-history.csv", export.get("filename"));
        assertEquals(1, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("时间,动作,详情,操作者"));
        assertTrue(content.contains("[敏感审计详情已脱敏]"));
        assertTrue(content.contains("平台管理员"));
        assertFalse(content.contains("passwordHash"));
    }

    /**
     * 验证租户状态历史在查询审计前先拒绝不存在的企业，避免展示孤立审计数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantStatusHistoryWhenTenantMissing() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.platformTenantStatusHistory(88L));

        assertEquals("企业不存在", exception.getMessage());
        verify(auditLogMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证平台租户详情会聚合企业、订阅、套餐、成员、客户、线索和近期订单，支撑运营查看单个企业状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformTenantDetailFromMappersWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Tenant tenant = new Tenant(88L, "真实企业");
        tenant.updateProfile("真实企业", "企业服务", "51-200人", "王经理",
                "13800138000", "owner@example.com", "上海市浦东新区");
        Order failedOrder = new Order(701L, 88L, "SO-FAIL-701", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-701", "余额不足");
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(32L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(11L);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(failedOrder));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider, customerMapperProvider,
                leadMapperProvider, missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        Map<String, Object> detail = service.platformTenantDetail(88L);

        assertEquals(88L, detail.get("tenantId"));
        assertEquals("真实企业", detail.get("name"));
        assertEquals("企业服务", detail.get("industry"));
        assertEquals("active", detail.get("status"));
        assertEquals(5L, detail.get("memberCount"));
        assertEquals(32L, detail.get("customerUsage"));
        assertEquals(500, detail.get("customerLimit"));
        assertEquals(11L, detail.get("leadCount"));
        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals(601L, subscription.get("subscriptionId"));
        assertEquals("basic", subscription.get("planCode"));
        assertEquals("基础版", subscription.get("planName"));
        List<Map<String, Object>> recentOrders = (List<Map<String, Object>>) detail.get("recentOrders");
        assertEquals(1, recentOrders.size());
        assertEquals("SO-FAIL-701", recentOrders.get(0).get("orderNo"));
        assertEquals("failed", recentOrders.get(0).get("status"));
    }

    /**
     * 验证平台租户详情会把未到期订阅标记为 active，并返回剩余天数供运营判断续费窗口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantSubscriptionExpiryAsActiveWhenExpiresAfterSevenDays() {
        SaasConsoleQueryService service = platformTenantDetailServiceWithSubscription(
                subscriptionWithExpiresAt(LocalDate.now().plusDays(12).atStartOfDay()));

        Map<String, Object> detail = service.platformTenantDetail(88L);

        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals("active", subscription.get("expiryStatus"));
        assertEquals(12L, subscription.get("remainingDays"));
    }

    /**
     * 验证平台租户详情会把 7 天内到期订阅标记为 expiringSoon，便于运营提前跟进续费。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantSubscriptionExpiryAsExpiringSoonWithinSevenDays() {
        SaasConsoleQueryService service = platformTenantDetailServiceWithSubscription(
                subscriptionWithExpiresAt(LocalDate.now().plusDays(7).atStartOfDay()));

        Map<String, Object> detail = service.platformTenantDetail(88L);

        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals("expiringSoon", subscription.get("expiryStatus"));
        assertEquals(7L, subscription.get("remainingDays"));
    }

    /**
     * 验证平台租户详情会把已到期订阅标记为 expired，并把剩余天数归零避免前端误读负数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantSubscriptionExpiryAsExpiredWhenExpiresBeforeToday() {
        SaasConsoleQueryService service = platformTenantDetailServiceWithSubscription(
                subscriptionWithExpiresAt(LocalDate.now().minusDays(1).atStartOfDay()));

        Map<String, Object> detail = service.platformTenantDetail(88L);

        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals("expired", subscription.get("expiryStatus"));
        assertEquals(0L, subscription.get("remainingDays"));
    }

    /**
     * 验证当天稍早已过期的订阅也会标记为 expired，避免运营在到期当天误判为即将到期。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantSubscriptionExpiryAsExpiredWhenExpiresEarlierToday() {
        SaasConsoleQueryService service = platformTenantDetailServiceWithSubscription(
                subscriptionWithExpiresAt(LocalDateTime.now().minusMinutes(10)));

        Map<String, Object> detail = service.platformTenantDetail(88L);

        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals("expired", subscription.get("expiryStatus"));
        assertEquals(0L, subscription.get("remainingDays"));
    }

    /**
     * 验证平台租户详情对无到期时间的历史订阅返回 unknown，提示运营该记录仍需迁移或人工核对。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantSubscriptionExpiryAsUnknownWhenExpiresAtMissing() {
        SaasConsoleQueryService service = platformTenantDetailServiceWithSubscription(
                subscriptionWithExpiresAt(null));

        Map<String, Object> detail = service.platformTenantDetail(88L);

        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals("unknown", subscription.get("expiryStatus"));
        assertEquals(null, subscription.get("remainingDays"));
    }

    /**
     * 验证平台租户详情在企业不存在时返回清晰错误，避免平台页面展示空聚合数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMissingPlatformTenantDetail() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMapper.selectById(404L)).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.platformTenantDetail(404L));

        assertEquals("企业不存在", exception.getMessage());
    }

    /**
     * 构造只依赖租户、订阅和套餐 Mapper 的平台租户详情服务，便于聚焦验证订阅到期展示字段。
     */
    @SuppressWarnings("unchecked")
    private SaasConsoleQueryService platformTenantDetailServiceWithSubscription(Subscription subscription) {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        return new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
    }

    /**
     * 构造指定到期时间的 active 订阅，测试只关注平台运营侧到期状态派生逻辑。
     */
    private Subscription subscriptionWithExpiresAt(LocalDateTime expiresAt) {
        Subscription subscription = new Subscription(601L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", expiresAt);
        return subscription;
    }

    /**
     * 验证平台订阅到期工作台默认只返回已到期、即将到期和待核对记录，避免正常订阅淹没运营队列。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListPlatformSubscriptionExpiriesWithDefaultActionableStatuses() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "已到期企业"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "即将到期企业"));
        when(tenantMapper.selectById(90L)).thenReturn(new Tenant(90L, "正常企业"));
        when(tenantMapper.selectById(91L)).thenReturn(new Tenant(91L, "待核对企业"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscriptionRecord(601L, 88L, "basic", LocalDateTime.now().minusDays(1)),
                subscriptionRecord(602L, 89L, "professional", LocalDateTime.now().plusDays(3)),
                subscriptionRecord(603L, 90L, "professional", LocalDateTime.now().plusDays(20)),
                subscriptionRecord(604L, 91L, "basic", null)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.platformSubscriptionExpiries(null, null, null);

        assertEquals(3, rows.size());
        assertEquals("expired", rows.get(0).get("expiryStatus"));
        assertEquals("expiringSoon", rows.get(1).get("expiryStatus"));
        assertEquals("unknown", rows.get(2).get("expiryStatus"));
        assertEquals("已到期企业", rows.get(0).get("tenantName"));
        assertFalse(rows.get(0).containsKey("providerTradeNo"));
        assertFalse(rows.get(0).containsKey("password"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(subscriptionMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("status"));
    }

    /**
     * 验证平台订阅到期工作台支持按到期状态、套餐和租户关键字组合筛选，便于运营快速定位目标企业。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterPlatformSubscriptionExpiriesByStatusPlanAndKeyword() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "星河科技"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscriptionRecord(601L, 88L, "professional", LocalDateTime.now().plusDays(2)),
                subscriptionRecord(602L, 89L, "professional", LocalDateTime.now().plusDays(3))
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.platformSubscriptionExpiries("expiringSoon", "professional", "北辰");

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("北辰咨询", rows.get(0).get("tenantName"));
        assertEquals("professional", rows.get(0).get("planCode"));
        assertEquals("expiringSoon", rows.get(0).get("expiryStatus"));
    }

    /**
     * 验证平台查看订阅到期列表会写入脱敏审计摘要，便于追踪高敏只读运营入口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenViewingPlatformSubscriptionExpiries() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "星河科技"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscriptionRecord(601L, 88L, "professional", LocalDateTime.now().minusDays(1)),
                subscriptionRecord(602L, 89L, "professional", LocalDateTime.now().plusDays(3))
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.platformSubscriptionExpiries(2L,
                null, "professional", "北辰");

        assertEquals(1, rows.size());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.subscription_expiry_list_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看订阅到期列表"));
        assertTrue(detail.contains("expiryStatus=全部"));
        assertTrue(detail.contains("planCode=professional"));
        assertTrue(detail.contains("keyword=已填写"));
        assertTrue(detail.contains("count=1"));
        assertTrue(detail.contains("expiredCount=1"));
        assertTrue(detail.contains("expiringSoonCount=0"));
        assertTrue(detail.contains("unknownCount=0"));
        assertFalse(detail.contains("北辰"));
        assertFalse(detail.contains("星河"));
        assertFalse(detail.toLowerCase().contains("token"));
        assertFalse(detail.toLowerCase().contains("password"));
        assertFalse(detail.toLowerCase().contains("jdbc:mysql"));
        assertFalse(detail.toLowerCase().contains("select "));
        assertFalse(detail.toLowerCase().contains("providertradeno"));
    }

    /**
     * 验证订阅到期队列导出只输出运营字段，不包含支付流水、失败原因、密码或 Token 等敏感信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformSubscriptionExpiriesAsSafeCsv() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscriptionRecord(601L, 88L, "basic", LocalDateTime.now().minusDays(1))
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> exportResult = service.exportPlatformSubscriptionExpiries("expired", null, "北辰");

        assertEquals("platform-subscription-expiries.csv", exportResult.get("filename"));
        assertEquals(1, exportResult.get("count"));
        String content = String.valueOf(exportResult.get("content"));
        assertTrue(content.contains("租户ID,租户名称,租户状态,套餐编码,套餐名称,订阅状态,到期状态,剩余天数,到期时间"));
        assertTrue(content.contains("北辰咨询"));
        assertFalse(content.toLowerCase().contains("password"));
        assertFalse(content.toLowerCase().contains("token"));
        assertFalse(content.contains("providerTradeNo"));
    }

    /**
     * 验证平台导出订阅到期列表会写入脱敏审计摘要，便于公开商用后追踪高敏只读导出动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenExportingPlatformSubscriptionExpiries() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscriptionRecord(601L, 88L, "professional", LocalDateTime.now().plusDays(3))
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), planMapperProvider,
                tenantMapperProvider, missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> exportResult = service.exportPlatformSubscriptionExpiries(2L,
                "expiringSoon", "professional", "北辰");

        assertEquals(1, exportResult.get("count"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.subscription_expiry_list_exported", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("平台导出订阅到期列表"));
        assertTrue(auditLog.getDetail().contains("expiryStatus=expiringSoon"));
        assertTrue(auditLog.getDetail().contains("planCode=professional"));
        assertTrue(auditLog.getDetail().contains("keyword=已填写"));
        assertTrue(auditLog.getDetail().contains("数量=1"));
        assertFalse(auditLog.getDetail().contains("北辰"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("password"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("jdbc:mysql"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("select "));
        assertFalse(auditLog.getDetail().contains("密码"));
    }

    /**
     * 验证平台记录订阅到期提醒时只写入脱敏审计摘要，不触发真实外部通知。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordPlatformSubscriptionExpiryReminderAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.recordSubscriptionExpiryReminder(2L, 88L, map(
                "remindChannel", "phone",
                "note", "已电话提醒客户续费，不记录手机号"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("北辰咨询", result.get("tenantName"));
        assertEquals("phone", result.get("remindChannel"));
        assertEquals("已电话提醒客户续费，不记录手机号", result.get("note"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("subscription.expiry_reminded", auditLog.getAction());
        assertEquals("订阅到期提醒 tenantId=88，tenantName=北辰咨询，channel=phone，note=已电话提醒客户续费，不记录手机号",
                auditLog.getDetail());
    }

    /**
     * 验证平台可对多个订阅到期租户记录同一提醒渠道和备注，每个目标租户都要形成独立审计留痕。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordPlatformSubscriptionExpiryBatchReminderAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "星河科技"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(mock(SecurityUsers.class), missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.recordSubscriptionExpiryBatchReminder(2L, map(
                "tenantIds", Arrays.asList(88L, 89L),
                "remindChannel", "email",
                "note", "统一发送续费提醒，不记录凭证"
        ));

        assertEquals(2, result.get("count"));
        assertEquals("email", result.get("remindChannel"));
        assertEquals(Arrays.asList(88L, 89L), result.get("tenantIds"));
        assertEquals("统一发送续费提醒，不记录凭证", result.get("note"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, times(2)).insert(auditLogCaptor.capture());
        List<AuditLog> auditLogs = auditLogCaptor.getAllValues();
        assertEquals("subscription.expiry_reminded", auditLogs.get(0).getAction());
        assertEquals("订阅到期批量提醒 tenantId=88，tenantName=北辰咨询，channel=email，note=统一发送续费提醒，不记录凭证",
                auditLogs.get(0).getDetail());
        assertEquals("订阅到期批量提醒 tenantId=89，tenantName=星河科技，channel=email，note=统一发送续费提醒，不记录凭证",
                auditLogs.get(1).getDetail());
    }

    /**
     * 构造指定租户和套餐的订阅记录，便于测试平台订阅到期队列。
     */
    private Subscription subscriptionRecord(Long id, Long tenantId, String planCode, LocalDateTime expiresAt) {
        Subscription subscription = new Subscription(id, tenantId, planCode, "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", expiresAt);
        return subscription;
    }

    /**
     * 验证平台租户状态只允许 active/inactive，避免写入未知企业状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPlatformTenantStatus() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformTenantStatus(2L, 88L, map("status", "locked")));

        assertEquals("租户状态只能是 active 或 inactive", exception.getMessage());
        verify(tenantMapper, never()).updateById(any(Tenant.class));
    }

    /**
     * 验证平台用户列表在 Mapper 可用时读取 sys_user 表，并且不返回密码摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformUsersFromUserMapperWithoutPasswordHash() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UserAccount(10L, "真实用户", "real-user@example.com", "[REDACTED]")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> users = service.platformUsers();

        assertEquals(1, users.size());
        assertEquals(10L, users.get(0).get("userId"));
        assertEquals("real-user@example.com", users.get(0).get("email"));
        assertEquals("真实用户", users.get(0).get("name"));
        assertEquals("tenant", users.get(0).get("userType"));
        assertEquals("member", users.get(0).get("roleCode"));
        assertEquals("active", users.get(0).get("status"));
        assertFalse(users.get(0).containsKey("passwordHash"));
    }

    /**
     * 验证平台用户列表支持按账号状态筛选，便于运营快速区分启用和停用账号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterPlatformUsersByStatus() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UserAccount(10L, "启用用户", "active-user@example.com", "[REDACTED]"),
                new UserAccount(11L, "停用用户", "inactive-user@example.com", "[REDACTED]")
        ));
        UserAccount inactiveUser = new UserAccount(11L, "停用用户", "inactive-user@example.com", "[REDACTED]");
        inactiveUser.changeStatus("inactive");
        when(userAccountMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UserAccount(10L, "启用用户", "active-user@example.com", "[REDACTED]"),
                inactiveUser
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> users = service.platformUsers("inactive", null);

        assertEquals(1, users.size());
        assertEquals(11L, users.get(0).get("userId"));
        assertEquals("inactive", users.get(0).get("status"));
    }

    /**
     * 验证平台用户列表支持按姓名或邮箱关键字搜索，便于运营快速定位账号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSearchPlatformUsersByKeyword() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UserAccount(10L, "张三", "zhangsan@example.com", "[REDACTED]"),
                new UserAccount(11L, "李四", "lisi@example.com", "[REDACTED]")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> users = service.platformUsers(null, "lisi");

        assertEquals(1, users.size());
        assertEquals(11L, users.get(0).get("userId"));
        assertEquals("lisi@example.com", users.get(0).get("email"));
    }

    /**
     * 验证平台可批量启停用用户账号，并写入批量状态变更审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformUsersStatusInBatch() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account10 = new UserAccount(10L, "用户A", "user-a@example.com", "[REDACTED]");
        UserAccount account11 = new UserAccount(11L, "用户B", "user-b@example.com", "[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account10);
        when(userAccountMapper.selectById(11L)).thenReturn(account11);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.updatePlatformUsersStatus(2L, map(
                "userIds", Arrays.asList(10L, 11L),
                "status", "inactive"
        ));

        assertEquals(2, result.get("updatedCount"));
        assertEquals("inactive", result.get("status"));
        assertEquals(Arrays.asList(10L, 11L), result.get("userIds"));
        verify(userAccountMapper).updateById(account10);
        verify(userAccountMapper).updateById(account11);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("user.status_changed_batch", auditLog.getAction());
        assertEquals("批量更新平台用户状态为 inactive，用户=10,11", auditLog.getDetail());
    }

    /**
     * 验证平台可创建真实平台账号，并写入平台用户创建审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePlatformUserAndWriteAuditLog() throws Exception {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            java.lang.reflect.Field idField = UserAccount.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(account, 12L);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> user = service.createPlatformUser(2L, map(
                "name", "新运营",
                "email", "platform-operator@example.com",
                "password", "12345678",
                "roleCode", "platform_operator"
        ));

        assertEquals(12L, user.get("userId"));
        assertEquals("新运营", user.get("name"));
        assertEquals("platform-operator@example.com", user.get("email"));
        assertEquals("platform", user.get("userType"));
        assertEquals("platform_operator", user.get("roleCode"));
        assertEquals("active", user.get("status"));
        ArgumentCaptor<UserAccount> accountCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountMapper).insert(accountCaptor.capture());
        assertEquals("platform", accountCaptor.getValue().getUserType());
        assertEquals("platform_operator", accountCaptor.getValue().getRoleCode());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("user.created", auditLog.getAction());
        assertEquals("平台用户 12 已创建，邮箱=platform-operator@example.com，角色=platform_operator", auditLog.getDetail());
    }

    /**
     * 验证平台重置用户密码会写入 BCrypt 摘要和脱敏审计，不向接口结果暴露密码字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResetPlatformUserPasswordAndWriteSanitizedAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        String newPassword = "updated-pass-123";
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.resetPlatformUserPassword(2L, 10L, map("password", newPassword));

        assertEquals(10L, result.get("userId"));
        assertEquals("real-user@example.com", result.get("email"));
        assertFalse(result.containsKey("password"));
        assertFalse(result.containsKey("passwordHash"));
        assertTrue(new BCryptPasswordEncoder().matches(newPassword, account.getPasswordHash()));
        verify(userAccountMapper).updateById(account);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("user.password_reset", auditLog.getAction());
        assertEquals("平台用户 10 密码已重置", auditLog.getDetail());
        assertFalse(auditLog.getDetail().contains(newPassword));
        assertFalse(auditLog.getDetail().contains(account.getPasswordHash()));
    }

    /**
     * 验证平台可变更真实平台用户角色，并写入不含敏感信息的平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformUserRoleAndWriteSanitizedAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        account.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.updatePlatformUserRole(2L, 10L, map("roleCode", "platform_admin"));

        assertEquals(10L, result.get("userId"));
        assertEquals("platform", result.get("userType"));
        assertEquals("platform_admin", result.get("roleCode"));
        assertFalse(result.containsKey("password"));
        assertFalse(result.containsKey("passwordHash"));
        assertEquals("platform_admin", account.getRoleCode());
        verify(userAccountMapper).updateById(account);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("user.role_changed", auditLog.getAction());
        assertEquals("平台用户 10 角色由 platform_operator 更新为 platform_admin", auditLog.getDetail());
        assertFalse(auditLog.getDetail().toLowerCase().contains("password"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().contains(account.getPasswordHash()));
    }

    /**
     * 验证平台用户角色变更只允许平台角色，避免把租户角色写入平台账号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantRoleWhenUpdatingPlatformUserRole() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformUserRole(2L, 10L, map("roleCode", "owner")));

        assertEquals("平台角色无效", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证平台用户角色变更必须显式提交角色编码，避免空请求被默认降级为运营角色。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMissingRoleCodeWhenUpdatingPlatformUserRole() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformUserRole(2L, 10L, map()));

        assertEquals("平台角色不能为空", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证平台用户角色变更只能作用于 userType=platform 的真实账号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectNonPlatformUserWhenUpdatingPlatformUserRole() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount tenantAccount = new UserAccount(10L, "租户用户", "tenant-user@example.com", "[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(tenantAccount);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformUserRole(2L, 10L, map("roleCode", "platform_admin")));

        assertEquals("只能修改平台用户角色", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证平台重置密码复用平台账号密码长度规则，短密码不会写入用户表或审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectShortPlatformUserPasswordReset() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.resetPlatformUserPassword(2L, 10L, map("password", "12345")));

        assertEquals("密码长度不能少于 6 位", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证平台用户操作历史从真实审计日志聚合单人动作和批量动作，并且不返回密码摘要等敏感字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformUserOperationHistoryFromAuditLogs() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog resetLog = new AuditLog(301L, null, 2L, "user.password_reset",
                "平台用户 10 密码已重置");
        AuditLog batchLog = new AuditLog(302L, null, 2L, "user.status_changed_batch",
                "批量更新平台用户状态为 inactive，用户=8,10,12");
        AuditLog createLog = new AuditLog(303L, null, 2L, "user.created",
                "平台用户 10 已创建，邮箱=real-platform@example.com，角色=platform_operator");
        AuditLog otherUserLog = new AuditLog(303L, null, 2L, "user.status_changed",
                "平台用户 100 状态更新为 inactive");
        AuditLog sensitiveLog = new AuditLog(304L, null, 2L, "user.role_changed",
                "平台用户 10 角色由 platform_operator 更新为 platform_admin，passwordHash=[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                resetLog, batchLog, createLog, otherUserLog, sensitiveLog
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformUserOperationHistory(10L);

        assertEquals(4, history.size());
        assertEquals(301L, history.get(0).get("id"));
        assertEquals("user.password_reset", history.get(0).get("action"));
        assertEquals("重置密码", history.get(0).get("actionLabel"));
        assertEquals("平台用户 10 密码已重置", history.get(0).get("detail"));
        assertEquals(2L, history.get(0).get("actorUserId"));
        assertEquals("平台管理员", history.get(0).get("actor"));
        assertNotNull(history.get(0).get("createdAt"));
        assertEquals("user.status_changed_batch", history.get(1).get("action"));
        assertEquals("批量启停用", history.get(1).get("actionLabel"));
        assertEquals("user.created", history.get(2).get("action"));
        assertEquals("创建账号", history.get(2).get("actionLabel"));
        assertEquals("user.role_changed", history.get(3).get("action"));
        assertEquals("[敏感审计详情已脱敏]", history.get(3).get("detail"));
        assertFalse(String.valueOf(history.get(3)).toLowerCase().contains("password"));
        assertFalse(String.valueOf(history.get(3)).toLowerCase().contains("token"));
    }

    /**
     * 验证平台用户操作历史只允许查看 userType=platform 的真实账号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantUserWhenLoadingPlatformUserOperationHistory() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount tenantAccount = new UserAccount(10L, "租户用户", "tenant-user@example.com", "[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(tenantAccount);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.platformUserOperationHistory(10L));

        assertEquals("只能查看平台用户操作历史", exception.getMessage());
        verify(auditLogMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证审计 Mapper 不可用时操作历史返回空列表，但仍先校验目标账号真实存在。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnEmptyPlatformUserOperationHistoryWhenAuditMapperMissing() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformUserOperationHistory(10L);

        assertTrue(history.isEmpty());
    }

    /**
     * 验证平台用户操作历史支持按动作筛选，只返回指定账号的目标操作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterPlatformUserOperationHistoryByAction() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new AuditLog(301L, null, 2L, "user.password_reset", "平台用户 10 密码已重置"),
                new AuditLog(302L, null, 2L, "user.role_changed", "平台用户 10 角色由 platform_operator 更新为 platform_admin")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformUserOperationHistory(10L,
                "user.role_changed", null, null);

        assertEquals(1, history.size());
        assertEquals("user.role_changed", history.get(0).get("action"));
        assertEquals("调整角色", history.get(0).get("actionLabel"));
    }

    /**
     * 验证平台用户操作历史支持按起止时间筛选，日期字符串会按当天范围处理。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterPlatformUserOperationHistoryByTimeRange() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog insideLog = new AuditLog(301L, null, 2L, "user.password_reset", "平台用户 10 密码已重置");
        ReflectionTestUtils.setField(insideLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        AuditLog beforeLog = new AuditLog(302L, null, 2L, "user.role_changed", "平台用户 10 角色由 a 更新为 b");
        ReflectionTestUtils.setField(beforeLog, "createdAt", LocalDateTime.of(2026, 5, 19, 23, 59));
        AuditLog afterLog = new AuditLog(303L, null, 2L, "user.status_changed", "平台用户 10 状态更新为 inactive");
        ReflectionTestUtils.setField(afterLog, "createdAt", LocalDateTime.of(2026, 5, 21, 0, 0));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(insideLog, beforeLog, afterLog));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformUserOperationHistory(10L,
                null, "2026-05-20", "2026-05-20");

        assertEquals(1, history.size());
        assertEquals(301L, history.get(0).get("id"));
    }

    /**
     * 验证平台查看用户操作历史会写入脱敏审计记录，避免 P1 高敏只读入口缺少访问追踪。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenViewingPlatformUserOperationHistory() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog roleLog = new AuditLog(301L, null, 2L, "user.role_changed",
                "平台用户 10 角色由 platform_operator 更新为 platform_admin，passwordHash=[REDACTED]");
        ReflectionTestUtils.setField(roleLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(roleLog));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> history = service.platformUserOperationHistory(2L, 10L,
                "user.role_changed", "2026-05-20", "2026-05-20");

        assertEquals(1, history.size());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.user_operation_history_viewed", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("平台查看用户操作历史"));
        assertTrue(auditLog.getDetail().contains("targetUserId=10"));
        assertTrue(auditLog.getDetail().contains("action=user.role_changed"));
        assertTrue(auditLog.getDetail().contains("startTime=已填写"));
        assertTrue(auditLog.getDetail().contains("endTime=已填写"));
        assertTrue(auditLog.getDetail().contains("数量=1"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("passwordhash"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("jdbc:mysql"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("select "));
        assertFalse(auditLog.getDetail().contains("real-platform@example.com"));
    }

    /**
     * 验证平台用户操作历史导出复用筛选和脱敏后的详情，CSV 内容不泄露敏感摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformUserOperationHistoryAsCsv() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog resetLog = new AuditLog(301L, null, 2L, "user.password_reset",
                "平台用户 10 密码已重置，passwordHash=[REDACTED]");
        ReflectionTestUtils.setField(resetLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(resetLog));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> export = service.exportPlatformUserOperationHistory(10L,
                "user.password_reset", "2026-05-20", "2026-05-20");

        assertEquals("platform-user-10-operation-history.csv", export.get("filename"));
        assertEquals(1, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.startsWith("时间,动作,动作标签,详情,操作者"));
        assertTrue(content.contains("user.password_reset,重置密码,[敏感审计详情已脱敏],平台管理员"));
        assertFalse(content.toLowerCase().contains("passwordhash"));
        assertFalse(content.toLowerCase().contains("token"));
    }

    /**
     * 验证平台用户操作历史导出会写入脱敏审计记录，避免用户关键操作导出缺少操作者追踪。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenExportingPlatformUserOperationHistory() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog roleLog = new AuditLog(301L, null, 2L, "user.role_changed",
                "平台用户 10 角色由 platform_operator 更新为 platform_admin，passwordHash=[REDACTED]");
        ReflectionTestUtils.setField(roleLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(roleLog));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> export = service.exportPlatformUserOperationHistory(2L, 10L,
                "user.role_changed", "2026-05-20", "2026-05-20");

        assertEquals(1, export.get("count"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.user_operation_history_exported", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("平台导出用户操作历史"));
        assertTrue(auditLog.getDetail().contains("targetUserId=10"));
        assertTrue(auditLog.getDetail().contains("action=user.role_changed"));
        assertTrue(auditLog.getDetail().contains("startTime=已填写"));
        assertTrue(auditLog.getDetail().contains("endTime=已填写"));
        assertTrue(auditLog.getDetail().contains("数量=1"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("passwordhash"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("jdbc:mysql"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("select "));
        assertFalse(auditLog.getDetail().contains("real-platform@example.com"));
    }

    /**
     * 验证平台用户操作历史拒绝未知动作参数，避免任意审计动作被用户历史接口枚举。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPlatformUserOperationHistoryAction() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.platformUserOperationHistory(10L, "auth.login", null, null));

        assertEquals("平台用户操作类型不正确", exception.getMessage());
        verify(auditLogMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证平台用户操作历史拒绝非法时间格式，并返回清晰中文错误。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPlatformUserOperationHistoryTime() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.platformUserOperationHistory(10L, null, "2026/05/20", null));

        assertEquals("平台用户操作历史时间格式不正确", exception.getMessage());
        verify(auditLogMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证平台创建账号会拒绝重复邮箱，避免真实用户表出现重复可登录账号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCreatingPlatformUserWhenEmailExists() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(10L, "已存在账号", "platform-operator@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createPlatformUser(2L, map(
                        "name", "新运营",
                        "email", "platform-operator@example.com",
                        "password", "12345678"
                )));

        assertEquals("邮箱已注册", exception.getMessage());
        verify(userAccountMapper, never()).insert(any(UserAccount.class));
    }

    /**
     * 验证批量启停用会拒绝空用户列表，避免形成无意义平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectEmptyPlatformUserIdsForBatchStatusUpdate() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformUsersStatus(2L, map(
                        "userIds", Arrays.asList(),
                        "status", "inactive"
                )));

        assertEquals("用户列表不能为空", exception.getMessage());
    }

    /**
     * 验证批量启停用同样只允许 active 和 inactive 两种账号状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidBatchPlatformUserStatus() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformUsersStatus(2L, map(
                        "userIds", Arrays.asList(10L, 11L),
                        "status", "locked"
                )));

        assertEquals("用户状态只能是 active 或 inactive", exception.getMessage());
    }

    /**
     * 验证平台可启停用真实用户账号，并写入平台操作审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformUserStatusAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", "[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> user = service.updatePlatformUserStatus(2L, 10L, map("status", "inactive"));

        assertEquals(10L, user.get("userId"));
        assertEquals("inactive", user.get("status"));
        assertEquals("inactive", account.getStatus());
        verify(userAccountMapper).updateById(account);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("user.status_changed", auditLog.getAction());
        assertEquals("平台用户 10 状态更新为 inactive", auditLog.getDetail());
    }

    /**
     * 验证平台用户状态只允许 active/inactive，避免写入未知账号状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPlatformUserStatus() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformUserStatus(2L, 10L, map("status", "locked")));

        assertEquals("用户状态只能是 active 或 inactive", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证平台审计日志在 Mapper 可用时读取 audit_log 表，并补齐租户名称和操作者名称。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadAuditLogsFromAuditMapperWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new AuditLog(301L, 88L, 10L, "auth.login", "用户登录成功")
        ));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "真实用户",
                "real-user@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> logs = service.auditLogs();

        assertEquals(1, logs.size());
        assertEquals(301L, logs.get(0).get("id"));
        assertEquals(88L, logs.get(0).get("tenantId"));
        assertEquals("真实企业", logs.get(0).get("tenantName"));
        assertEquals(10L, logs.get(0).get("actorUserId"));
        assertEquals("真实用户", logs.get(0).get("actor"));
        assertEquals("auth.login", logs.get(0).get("action"));
        assertEquals("用户登录成功", logs.get(0).get("detail"));
    }

    /**
     * 验证平台登录日志列表读取结构化登录日志，并补齐企业和用户可读名称。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListStructuredLoginLogsWithReadableNames() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMapper.selectById(99L)).thenReturn(new Tenant(99L, "真实企业"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "真实用户",
                "real-user@example.com", "[REDACTED]"));
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "success", null, "10.0.0.8", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "id", 800L);
        ReflectionTestUtils.setField(loginLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("success", "tenant", null, null);

        assertEquals(1, logs.size());
        Map<String, Object> first = logs.get(0);
        assertEquals(800L, first.get("id"));
        assertEquals(99L, first.get("tenantId"));
        assertEquals("真实企业", first.get("tenantName"));
        assertEquals(10L, first.get("actorUserId"));
        assertEquals("真实用户", first.get("actor"));
        assertEquals("r***@example.com", first.get("loginAccount"));
        assertEquals("tenant", first.get("userType"));
        assertEquals("success", first.get("loginResult"));
        assertEquals("low", first.get("riskLevel"));
        assertEquals("正常", first.get("riskLabel"));
        assertEquals("内网地址", first.get("loginRegion"));
        assertEquals("10.0.0.8", first.get("ipAddress"));
        assertEquals("Mozilla/5.0", first.get("userAgent"));
    }

    /**
     * 验证未知账号登录失败会被标记为高风险，平台运营无需人工解析失败原因即可优先排查。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkUnknownFailedLoginAsHighRisk() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog loginLog = new LoginLog(null, null, "w***@example.com", "unknown",
                "failed", "账号或密码错误", "10.0.0.9", "Mozilla/5.0");
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "unknown", null, null);

        assertEquals(1, logs.size());
        assertEquals("high", logs.get(0).get("riskLevel"));
        assertEquals("高风险", logs.get(0).get("riskLabel"));
    }

    /**
     * 验证同一 IP 在当前查询窗口内多次登录失败会提升风险等级，便于平台识别异常频率。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldElevateRiskWhenSameIpFailsFrequently() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                        "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                        "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                        "账号或密码错误", "10.0.0.9", "Mozilla/5.0")
        ));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "tenant", null, null);

        assertEquals(3, logs.size());
        assertEquals("high", logs.get(0).get("riskLevel"));
        assertEquals("高风险", logs.get(0).get("riskLabel"));
        assertEquals(3, logs.get(0).get("ipFailureCount"));
        assertEquals("同一 IP 失败 3 次", logs.get(0).get("riskReason"));
    }

    /**
     * 验证平台登录日志会按脱敏账号和设备指纹汇总当前窗口失败次数，便于运营识别同账号或同设备连续失败。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSummarizeAccountAndDeviceFailureCountsInCurrentWindow() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        List<LoginLog> loginLogs = Arrays.asList(
                new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                        "账号或密码错误", "10.0.0.9", "Mozilla/5.0", "device-risk-0001"),
                new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                        "账号或密码错误", "10.0.0.10", "Mozilla/5.0", "device-risk-0001"),
                new LoginLog(88L, 11L, "s***@example.com", "tenant", "failed",
                        "账号或密码错误", "10.0.0.11", "Mozilla/5.0", "device-risk-0001")
        );
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(loginLogs, Arrays.asList(), Arrays.asList());
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "tenant",
                "2026-05-18 10:00:00", "2026-05-18 11:00:00");

        assertEquals(3, logs.size());
        assertEquals(2, logs.get(0).get("accountFailureCount"));
        assertEquals(3, logs.get(0).get("deviceFailureCount"));
        assertEquals("high", logs.get(0).get("riskLevel"));
        assertEquals("同一设备指纹失败 3 次", logs.get(0).get("riskReason"));
    }

    /**
     * 验证平台登录日志在当前筛选窗口很窄时，仍会按最近固定观察窗口统计同 IP 失败频率。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldElevateRiskByRecentFailuresOutsideCurrentFilterWindow() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog currentLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "failed", "账号或密码错误", "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(currentLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(
                Arrays.asList(currentLog),
                Arrays.asList(
                        currentLog,
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0")
                )
        );
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "tenant",
                "2026-05-18 10:00:00", "2026-05-18 11:00:00");

        assertEquals(1, logs.size());
        assertEquals("high", logs.get(0).get("riskLevel"));
        assertEquals(3, logs.get(0).get("ipFailureCount"));
        assertEquals("同一 IP 24 小时高频失败 3 次", logs.get(0).get("riskReason"));
    }

    /**
     * 验证当前筛选窗口外的 7 天持续失败会提升风险，帮助运营识别低频长期撞库尝试。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldElevateRiskBySevenDayFailuresOutsideCurrentFilterWindow() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog currentLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "failed", "账号或密码错误", "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(currentLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(
                Arrays.asList(currentLog),
                Arrays.asList(currentLog),
                Arrays.asList(
                        currentLog,
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.10", "Mozilla/5.0")
                )
        );
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "tenant",
                "2026-05-18 10:00:00", "2026-05-18 11:00:00");

        assertEquals(1, logs.size());
        assertEquals("high", logs.get(0).get("riskLevel"));
        assertEquals("同一脱敏账号 7 天持续失败 3 次", logs.get(0).get("riskReason"));
    }

    /**
     * 验证成功登录不会因为历史失败频率被标记为高风险，避免运营误判已经成功的正常访问。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepSuccessfulLoginLowRiskEvenWhenHistoricalFailuresExist() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog currentLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "success", null, "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(currentLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(
                Arrays.asList(currentLog),
                Arrays.asList(
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0")
                ),
                Arrays.asList(
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.9", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.10", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.11", "Mozilla/5.0")
                )
        );
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("success", "tenant",
                "2026-05-18 10:00:00", "2026-05-18 11:00:00");

        assertEquals(1, logs.size());
        assertEquals("low", logs.get(0).get("riskLevel"));
        assertEquals("正常", logs.get(0).get("riskLabel"));
        assertEquals(null, logs.get(0).get("riskReason"));
    }

    /**
     * 验证平台登录日志导出复用筛选和风险字段，且只输出脱敏账号等审计信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformLoginLogsAsSafeCsv() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "failed", "账号或密码错误", "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "deviceFingerprint", "a1b2c3d4e5f60708");
        ReflectionTestUtils.setField(loginLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        Map<String, Object> exportResult = service.exportPlatformLoginLogs("failed", "tenant",
                "2026-05-18", "2026-05-18");

        assertEquals("platform-login-logs.csv", exportResult.get("filename"));
        assertEquals(1, exportResult.get("count"));
        String content = String.valueOf(exportResult.get("content"));
        assertTrue(content.startsWith("时间,企业,用户,登录账号,用户类型,结果,风险,失败次数,风险原因,失败原因,登录地区,IP,UA,设备指纹"));
        assertTrue(content.contains("r***@example.com"));
        assertTrue(content.contains("内网地址"));
        assertTrue(content.contains("a1b2c3d4e5f60708"));
        assertTrue(content.contains("中风险"));
        assertFalse(content.toLowerCase().contains("token"));
        assertFalse(content.contains("[REDACTED]"));
    }

    /**
     * 验证平台登录日志列表返回短设备指纹，运营可关联同一设备来源但不会拿到原始摘要输入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnDeviceFingerprintInPlatformLoginLogs() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "success", null, "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "deviceFingerprint", "a1b2c3d4e5f60708");
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("success", "tenant", null, null);

        assertEquals(1, logs.size());
        assertEquals("a1b2c3d4e5f60708", logs.get(0).get("deviceFingerprint"));
    }

    /**
     * 验证平台登录日志导出会包含 7 天持续失败原因，且不输出密码、Token、证书等敏感字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportSevenDayRiskReasonAsSafeCsv() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "failed", "账号或密码错误", "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "createdAt", LocalDateTime.of(2026, 5, 18, 10, 30));
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(
                Arrays.asList(loginLog),
                Arrays.asList(loginLog),
                Arrays.asList(
                        loginLog,
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.10", "Mozilla/5.0"),
                        new LoginLog(99L, 10L, "r***@example.com", "tenant", "failed",
                                "账号或密码错误", "10.0.0.11", "Mozilla/5.0")
                )
        );
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        Map<String, Object> exportResult = service.exportPlatformLoginLogs("failed", "tenant",
                "2026-05-18 10:00:00", "2026-05-18 11:00:00");

        String content = String.valueOf(exportResult.get("content"));
        assertTrue(content.contains("同一脱敏账号 7 天持续失败 3 次"));
        assertFalse(content.toLowerCase().contains("password"));
        assertFalse(content.toLowerCase().contains("token"));
        assertFalse(content.contains("证书"));
        assertFalse(content.contains("[REDACTED]"));
    }

    /**
     * 验证平台登录日志关键字筛选会下推到 IP、脱敏账号、设备指纹和登录地区字段，并且返回内容不包含敏感字段。
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldFilterLoginLogsBySafeKeywordWithoutSensitiveFields() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "failed", "账号或密码错误", "10.0.0.9", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "deviceFingerprint", "a1b2c3d4e5f60708");
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("failed", "tenant",
                "2026-05-18 10:00:00", "2026-05-18 11:00:00", "10.0.0.9");

        assertEquals(1, logs.size());
        assertEquals("10.0.0.9", logs.get(0).get("ipAddress"));
        assertEquals("r***@example.com", logs.get(0).get("loginAccount"));
        assertEquals("a1b2c3d4e5f60708", logs.get(0).get("deviceFingerprint"));
        assertFalse(logs.get(0).containsKey("password"));
        assertFalse(logs.get(0).containsKey("passwordHash"));
        assertFalse(logs.get(0).containsKey("token"));
        assertFalse(logs.get(0).containsKey("secret"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(loginLogMapper, times(3)).selectList(queryCaptor.capture());
        QueryWrapper firstQuery = queryCaptor.getAllValues().get(0);
        String sqlSegment = firstQuery.getSqlSegment();
        assertTrue(sqlSegment.contains("ip_address"));
        assertTrue(sqlSegment.contains("login_account"));
        assertTrue(sqlSegment.contains("device_fingerprint"));
        assertTrue(sqlSegment.contains("login_region"));
        assertTrue(firstQuery.getParamNameValuePairs().values().stream()
                .anyMatch(value -> String.valueOf(value).contains("10.0.0.9")));
    }

    /**
     * 验证平台登录日志列表在历史数据缺少登录地区时返回兜底值，避免前端展示空白审计字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackUnknownRegionWhenLoginRegionMissing() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LoginLog loginLog = new LoginLog(99L, 10L, "r***@example.com", "tenant",
                "success", null, null, "Mozilla/5.0");
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(loginLog));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        List<Map<String, Object>> logs = service.loginLogs("success", "tenant", null, null);

        assertEquals(1, logs.size());
        assertEquals("未知地区", logs.get(0).get("loginRegion"));
    }

    /**
     * 验证平台登录日志时间范围筛选会下推到真实查询条件，避免平台运营只能在前端过滤最近记录。
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldFilterLoginLogsByCreatedTimeRange() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new LoginLog(99L, 10L,
                "r***@example.com", "tenant", "success", null, "10.0.0.8", "Mozilla/5.0")));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        service.loginLogs("success", "tenant", "2026-05-18 00:00:00", "2026-05-18 23:59:59");

        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(loginLogMapper, times(3)).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getAllValues().get(0).getSqlSegment();
        assertTrue(sqlSegment.contains("login_result"));
        assertTrue(sqlSegment.contains("user_type"));
        assertTrue(sqlSegment.contains("created_at"));
    }

    /**
     * 验证平台导出登录日志会写入脱敏审计记录，避免 P1 敏感导出动作缺少操作者追踪。
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldWriteAuditWhenExportingPlatformLoginLogs() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new LoginLog(99L, 10L,
                "r***@example.com", "tenant", "failed", "账号或密码错误", "10.0.0.8", "Mozilla/5.0")));
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "loginLogMapper", loginLogMapper);

        Map<String, Object> exportResult = service.exportPlatformLoginLogs(2L, "failed", "tenant",
                "2026-05-18", "2026-05-19", "10.0.0.8");

        assertEquals(1, exportResult.get("count"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.login_logs_exported", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("平台导出登录日志"));
        assertTrue(auditLog.getDetail().contains("loginResult=failed"));
        assertTrue(auditLog.getDetail().contains("userType=tenant"));
        assertTrue(auditLog.getDetail().contains("keyword=已填写"));
        assertTrue(auditLog.getDetail().contains("数量=1"));
        assertFalse(auditLog.getDetail().contains("10.0.0.8"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("password"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("jdbc:mysql"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("select "));
        assertFalse(auditLog.getDetail().contains("密码"));
    }

    /**
     * 验证平台订单列表在 Mapper 可用时读取 billing_order 表，并补齐租户和套餐展示字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformOrdersFromOrderMapperWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Order(501L, 88L, "SO-REAL-001", "professional", "wechat", 29900)
        ));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        List<Map<String, Object>> orders = service.platformOrders();

        assertEquals(1, orders.size());
        assertEquals(501L, orders.get(0).get("orderId"));
        assertEquals(88L, orders.get(0).get("tenantId"));
        assertEquals("SO-REAL-001", orders.get(0).get("orderNo"));
        assertEquals("真实企业", orders.get(0).get("tenantName"));
        assertEquals("professional", orders.get(0).get("planCode"));
        assertEquals("专业版", orders.get(0).get("planName"));
        assertEquals("wechat", orders.get(0).get("channel"));
        assertEquals(29900, orders.get(0).get("amountCent"));
        assertEquals("pending", orders.get(0).get("status"));
    }

    /**
     * 验证平台订单列表支持按失败状态筛选，便于运营聚焦异常订单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterFailedPlatformOrders() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        Order failedOrder = new Order(601L, 88L, "SO-FAIL-601", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-601", "余额不足");
        Order paidOrder = new Order(602L, 88L, "SO-PAID-602", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid-602");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(failedOrder, paidOrder));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        List<Map<String, Object>> orders = service.platformOrders("failed", null);

        assertEquals(1, orders.size());
        assertEquals("SO-FAIL-601", orders.get(0).get("orderNo"));
        assertEquals("failed", orders.get(0).get("status"));
    }

    /**
     * 验证平台概览会聚合真实订单收入、异常订单和业务使用量，支撑运营首页判断商业健康度。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregatePlatformOverviewRevenueAndUsageFromMappers() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Tenant activeTenant = new Tenant(88L, "真实企业");
        Tenant inactiveTenant = new Tenant(89L, "停用企业");
        inactiveTenant.changeStatus("inactive");
        Order paidBasicOrder = new Order(701L, 88L, "SO-PAID-701", "basic", "renewal", "wechat", 9900);
        paidBasicOrder.markPaid("wx-paid-701");
        Order paidProOrder = new Order(702L, 89L, "SO-PAID-702", "professional", "alipay", 29900);
        paidProOrder.markPaid("ali-paid-702");
        Order failedOrder = new Order(703L, 88L, "SO-FAIL-703", "basic", "renewal", "wechat", 9900);
        failedOrder.markFailed("wx-fail-703", "余额不足");
        LocalDateTime todayNoon = LocalDateTime.now().withHour(12).withMinute(0).withSecond(0).withNano(0);
        ReflectionTestUtils.setField(paidBasicOrder, "paidAt", null);
        ReflectionTestUtils.setField(paidBasicOrder, "createdAt", todayNoon.minusDays(1));
        ReflectionTestUtils.setField(paidProOrder, "paidAt", null);
        ReflectionTestUtils.setField(paidProOrder, "createdAt", todayNoon.minusDays(2));
        ReflectionTestUtils.setField(failedOrder, "createdAt", todayNoon.minusDays(1));
        AuditLog reminderForRenewedTenant = new AuditLog(801L, null, 2L, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=88，tenantName=真实企业，channel=phone，note=已提醒续费");
        AuditLog reminderForOtherTenant = new AuditLog(802L, null, 2L, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=889，tenantName=相似编号企业，channel=email，note=不应命中 88");
        ReflectionTestUtils.setField(reminderForRenewedTenant, "createdAt", todayNoon.minusDays(2));
        ReflectionTestUtils.setField(reminderForOtherTenant, "createdAt", todayNoon.minusDays(2));
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(activeTenant, inactiveTenant));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L, 8L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(21L);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(paidBasicOrder, paidProOrder, failedOrder));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(reminderForRenewedTenant, reminderForOtherTenant));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> overview = service.platformOverview();

        assertEquals(2, overview.get("tenantCount"));
        assertEquals(1L, overview.get("activeTenantCount"));
        assertEquals(1L, overview.get("inactiveTenantCount"));
        assertEquals(50L, overview.get("activeTenantRate"));
        assertEquals(50L, overview.get("inactiveTenantRate"));
        assertEquals(2L, overview.get("paidOrderCount"));
        assertEquals(1L, overview.get("failedOrderCount"));
        assertEquals(39800L, overview.get("paidAmountCent"));
        assertEquals(67L, overview.get("paymentSuccessRate"));
        assertEquals(33L, overview.get("failedOrderRate"));
        assertEquals(19900L, overview.get("averagePaidOrderAmountCent"));
        assertEquals(2L, overview.get("recent7PaidTenantCount"));
        assertEquals(100L, overview.get("recent7PaidTenantRate"));
        assertEquals(1L, overview.get("recent7RenewalOrderCount"));
        assertEquals(9900L, overview.get("recent7RenewalAmountCent"));
        assertEquals(1L, overview.get("recent7RenewalTenantCount"));
        assertEquals(50L, overview.get("recent7RenewalOrderRate"));
        assertEquals(2L, overview.get("recent7ExpiryReminderCount"));
        assertEquals(2L, overview.get("recent7ExpiryReminderTenantCount"));
        assertEquals(1L, overview.get("recent7ExpiryReminderRenewalOrderCount"));
        assertEquals(9900L, overview.get("recent7ExpiryReminderRenewalAmountCent"));
        assertEquals(1L, overview.get("recent7ExpiryReminderRenewalTenantCount"));
        assertEquals(50L, overview.get("recent7ExpiryReminderRenewalRate"));
        assertEquals(20L, overview.get("customerUsage"));
        assertEquals(21L, overview.get("leadCount"));
        List<Map<String, Object>> revenueByChannel = (List<Map<String, Object>>) overview.get("revenueByChannel");
        assertNotNull(revenueByChannel);
        assertEquals(2, revenueByChannel.size());
        assertEquals("wechat", revenueByChannel.get(0).get("channel"));
        assertEquals(9900L, revenueByChannel.get(0).get("amountCent"));
        assertEquals(1L, revenueByChannel.get(0).get("paidOrderCount"));
        assertEquals("alipay", revenueByChannel.get(1).get("channel"));
        assertEquals(29900L, revenueByChannel.get(1).get("amountCent"));
        assertEquals(1L, revenueByChannel.get(1).get("paidOrderCount"));
        List<Map<String, Object>> revenueByPlan = (List<Map<String, Object>>) overview.get("revenueByPlan");
        assertNotNull(revenueByPlan);
        assertEquals(2, revenueByPlan.size());
        assertEquals("basic", revenueByPlan.get(0).get("planCode"));
        assertEquals(9900L, revenueByPlan.get(0).get("amountCent"));
        assertEquals(1L, revenueByPlan.get(0).get("paidOrderCount"));
        assertEquals("professional", revenueByPlan.get(1).get("planCode"));
        assertEquals(29900L, revenueByPlan.get(1).get("amountCent"));
        assertEquals(1L, revenueByPlan.get(1).get("paidOrderCount"));
        List<Map<String, Object>> revenueTrend = (List<Map<String, Object>>) overview.get("revenueTrend");
        assertNotNull(revenueTrend);
        assertEquals(7, revenueTrend.size());
        Map<String, Object> twoDaysAgo = revenueTrend.get(4);
        Map<String, Object> yesterday = revenueTrend.get(5);
        assertEquals(todayNoon.minusDays(2).toLocalDate().toString(), twoDaysAgo.get("date"));
        assertEquals(29900L, twoDaysAgo.get("amountCent"));
        assertEquals(1L, twoDaysAgo.get("paidOrderCount"));
        assertEquals(todayNoon.minusDays(1).toLocalDate().toString(), yesterday.get("date"));
        assertEquals(9900L, yesterday.get("amountCent"));
        assertEquals(1L, yesterday.get("paidOrderCount"));
        assertFalse(yesterday.containsKey("providerTradeNo"));
        assertFalse(yesterday.containsKey("password"));
        assertFalse(yesterday.containsKey("token"));
    }

    /**
     * 验证平台租户健康度摘要来自租户和订单聚合，只输出编号、状态和数量，不暴露企业名称或订单明细。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildPlatformTenantHealthSummaryFromRealMetrics() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Tenant recentlyPaidTenant = new Tenant(88L, "真实企业A");
        Tenant followUpTenant = new Tenant(89L, "真实企业B");
        Tenant inactiveTenant = new Tenant(90L, "真实企业C");
        inactiveTenant.changeStatus("inactive", "欠费停用 password=secret token=abc");
        Order recentPaidOrder = new Order(701L, 88L, "SO-PAID-701", "basic", "wechat", 9900);
        recentPaidOrder.markPaid("wx-paid-701");
        Order failedOrder = new Order(702L, 89L, "SO-FAIL-702", "professional", "wechat", 29900);
        failedOrder.markFailed("wx-fail-702", "连接失败 jdbc:mysql://127.0.0.1:3306/app select * from orders");
        LocalDateTime todayNoon = LocalDateTime.now().withHour(12).withMinute(0).withSecond(0).withNano(0);
        ReflectionTestUtils.setField(recentPaidOrder, "paidAt", todayNoon.minusDays(1));
        ReflectionTestUtils.setField(failedOrder, "createdAt", todayNoon.minusDays(1));
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                recentlyPaidTenant, followUpTenant, inactiveTenant));
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentPaidOrder, failedOrder));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        Map<String, Object> summary = service.platformTenantHealthSummary();

        assertEquals(3, summary.get("tenantCount"));
        assertEquals(1L, summary.get("recent7ActiveTenantCount"));
        assertEquals(2L, summary.get("riskTenantCount"));
        assertEquals(1L, summary.get("followUpTenantCount"));
        List<Map<String, Object>> buckets = (List<Map<String, Object>>) summary.get("tenantHealthBuckets");
        assertEquals(3, buckets.size());
        assertEquals(88L, buckets.get(0).get("tenantId"));
        assertEquals("healthy", buckets.get(0).get("healthStatus"));
        assertEquals("recent_paid", buckets.get(0).get("reasonCode"));
        assertEquals(89L, buckets.get(1).get("tenantId"));
        assertEquals("follow_up", buckets.get(1).get("healthStatus"));
        assertEquals("payment_failed", buckets.get(1).get("reasonCode"));
        assertEquals(90L, buckets.get(2).get("tenantId"));
        assertEquals("risk", buckets.get(2).get("healthStatus"));
        assertEquals("inactive", buckets.get(2).get("reasonCode"));
        String serialized = summary.toString().toLowerCase();
        assertFalse(serialized.contains("真实企业"));
        assertFalse(serialized.contains("so-fail"));
        assertFalse(serialized.contains("wx-fail"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
    }

    /**
     * 验证平台查看租户健康度摘要会写入脱敏审计，只记录聚合数量，不记录企业名称或订单明细。
     */
    @Test
    void shouldWriteAuditWhenViewingPlatformTenantHealthSummary() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> summary = service.platformTenantHealthSummary(2L);

        assertEquals(2, summary.get("tenantCount"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.tenant_health_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看租户健康度摘要"));
        assertTrue(detail.contains("tenantCount=2"));
        assertTrue(detail.contains("recent7ActiveTenantCount="));
        assertTrue(detail.contains("riskTenantCount="));
        assertTrue(detail.contains("followUpTenantCount="));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("SO-DEMO"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台导出租户健康度摘要会写入脱敏审计，CSV 仅包含租户编号、健康状态、原因和聚合订单数量。
     */
    @Test
    void shouldExportPlatformTenantHealthSummaryWithAudit() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Order recentPaidOrder = new Order(701L, 88L, "SO-PAID-701", "basic", "wechat", 9900);
        recentPaidOrder.markPaid("wx-paid-701");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentPaidOrder));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> export = service.exportPlatformTenantHealthSummary(2L);

        assertEquals("platform-tenant-health-summary.csv", export.get("filename"));
        assertEquals(1, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("租户编号,健康状态,原因,最近7天付费订单数,失败订单数"));
        assertTrue(content.contains("88,healthy,recent_paid,1,0"));
        String serialized = export.toString().toLowerCase();
        assertFalse(serialized.contains("真实企业"));
        assertFalse(serialized.contains("so-paid-701"));
        assertFalse(serialized.contains("wx-paid-701"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.tenant_health_summary_exported", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台导出租户健康度摘要"));
        assertTrue(detail.contains("tenantCount=1"));
        assertTrue(detail.contains("bucketCount=1"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("真实企业"));
        assertFalse(lowerDetail.contains("so-paid-701"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台使用趋势摘要来自真实 CRM 聚合，只输出日期、数量和脱敏租户编号，不暴露线索或客户资料。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildPlatformUsageTrendSummaryFromRealCrmMetrics() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        LocalDate today = LocalDate.now();
        Tenant growthTenant = new Tenant(88L, "增长企业 password=secret");
        Tenant silentTenant = new Tenant(89L, "沉默企业 token=abc");
        Tenant inactiveTenant = new Tenant(90L, "停用企业 jdbc:mysql://127.0.0.1/app");
        inactiveTenant.changeStatus("inactive", "停用原因 select * from tenant");
        Lead todayLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Lead yesterdayLead = new Lead(702L, 88L, "真实线索B", "广告", 10L);
        Lead oldLead = new Lead(703L, 89L, "过期线索", "展会", 11L);
        Customer recentCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        Customer oldCustomer = new Customer(802L, 89L, "真实客户B", 11L, null, "联系人B");
        ReflectionTestUtils.setField(todayLead, "createdAt", today.atTime(9, 0));
        ReflectionTestUtils.setField(yesterdayLead, "createdAt", today.minusDays(1).atTime(10, 0));
        ReflectionTestUtils.setField(oldLead, "createdAt", today.minusDays(8).atTime(10, 0));
        ReflectionTestUtils.setField(recentCustomer, "createdAt", today.minusDays(1).atTime(11, 0));
        ReflectionTestUtils.setField(oldCustomer, "createdAt", today.minusDays(20).atTime(11, 0));
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                growthTenant, silentTenant, inactiveTenant));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(todayLead, yesterdayLead, oldLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentCustomer, oldCustomer));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> summary = service.platformUsageTrendSummary();

        assertEquals(7, summary.get("trendDays"));
        assertEquals(2L, summary.get("recent7LeadCount"));
        assertEquals(1L, summary.get("recent7CustomerCount"));
        assertEquals(1L, summary.get("growthTenantCount"));
        assertEquals(1L, summary.get("silentTenantCount"));
        List<Map<String, Object>> trend = (List<Map<String, Object>>) summary.get("usageTrend");
        assertEquals(7, trend.size());
        Map<String, Object> yesterday = trend.get(5);
        Map<String, Object> todayBucket = trend.get(6);
        assertEquals(today.minusDays(1).toString(), yesterday.get("date"));
        assertEquals(1L, yesterday.get("leadCount"));
        assertEquals(1L, yesterday.get("customerCount"));
        assertEquals(today.toString(), todayBucket.get("date"));
        assertEquals(1L, todayBucket.get("leadCount"));
        assertEquals(0L, todayBucket.get("customerCount"));
        List<Map<String, Object>> tenantBuckets = (List<Map<String, Object>>) summary.get("tenantUsageBuckets");
        assertEquals(3, tenantBuckets.size());
        assertEquals(88L, tenantBuckets.get(0).get("tenantId"));
        assertEquals("growth", tenantBuckets.get(0).get("usageStatus"));
        assertEquals("recent_crm_activity", tenantBuckets.get(0).get("reasonCode"));
        assertEquals(89L, tenantBuckets.get(1).get("tenantId"));
        assertEquals("silent", tenantBuckets.get(1).get("usageStatus"));
        assertEquals("no_recent_crm_activity", tenantBuckets.get(1).get("reasonCode"));
        assertEquals(90L, tenantBuckets.get(2).get("tenantId"));
        assertEquals("inactive", tenantBuckets.get(2).get("usageStatus"));
        assertEquals("tenant_inactive", tenantBuckets.get(2).get("reasonCode"));
        String serialized = summary.toString().toLowerCase();
        assertFalse(serialized.contains("真实线索"));
        assertFalse(serialized.contains("真实客户"));
        assertFalse(serialized.contains("联系人"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
    }

    /**
     * 验证平台查看使用趋势摘要会写入脱敏审计，只记录聚合数量和列表长度。
     */
    @Test
    void shouldWriteAuditWhenViewingPlatformUsageTrendSummary() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> summary = service.platformUsageTrendSummary(2L);

        assertEquals(7, summary.get("trendDays"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.usage_trend_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看使用趋势摘要"));
        assertTrue(detail.contains("trendDays=7"));
        assertTrue(detail.contains("recent7LeadCount="));
        assertTrue(detail.contains("recent7CustomerCount="));
        assertTrue(detail.contains("growthTenantCount="));
        assertTrue(detail.contains("silentTenantCount="));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("真实客户"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台导出使用趋势摘要会写入脱敏审计，CSV 仅包含日期、趋势数量、租户编号和枚举原因。
     */
    @Test
    void shouldExportPlatformUsageTrendSummaryWithAudit() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer recentCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentCustomer));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> export = service.exportPlatformUsageTrendSummary(2L);

        assertEquals("platform-usage-trend-summary.csv", export.get("filename"));
        assertEquals(1, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("日期,线索数,客户数"));
        assertTrue(content.contains("租户编号,使用状态,原因,最近7天线索数,最近7天客户数"));
        assertTrue(content.contains("88,growth,recent_crm_activity,1,1"));
        String serialized = export.toString().toLowerCase();
        assertFalse(serialized.contains("真实企业"));
        assertFalse(serialized.contains("真实线索"));
        assertFalse(serialized.contains("真实客户"));
        assertFalse(serialized.contains("联系人"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.usage_trend_summary_exported", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台导出使用趋势摘要"));
        assertTrue(detail.contains("trendDays=7"));
        assertTrue(detail.contains("tenantBucketCount=1"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("真实企业"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台留存摘要来自真实 CRM 活跃信号，只输出区间、数量和脱敏租户编号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildPlatformRetentionSummaryFromRealCrmMetrics() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        LocalDate today = LocalDate.now();
        Tenant retainedTenant = new Tenant(88L, "连续企业 password=secret");
        Tenant riskTenant = new Tenant(89L, "回流风险企业 token=abc");
        Tenant newActiveTenant = new Tenant(90L, "新活跃企业 jdbc:mysql://127.0.0.1/app");
        Tenant inactiveTenant = new Tenant(91L, "停用企业");
        inactiveTenant.changeStatus("inactive", "停用原因 select * from tenant");
        Lead recentLead = new Lead(701L, 88L, "近期线索", "官网", 10L);
        Customer previousCustomer = new Customer(801L, 88L, "前期客户", 10L, null, "联系人A");
        Lead previousOnlyLead = new Lead(702L, 89L, "前期线索", "广告", 11L);
        Customer recentOnlyCustomer = new Customer(802L, 90L, "近期客户", 12L, null, "联系人B");
        Lead inactivePreviousLead = new Lead(703L, 91L, "停用线索", "展会", 13L);
        Lead outsideLead = new Lead(704L, 89L, "过期线索", "展会", 11L);
        ReflectionTestUtils.setField(recentLead, "createdAt", today.minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(previousCustomer, "createdAt", today.minusDays(9).atTime(10, 0));
        ReflectionTestUtils.setField(previousOnlyLead, "createdAt", today.minusDays(8).atTime(11, 0));
        ReflectionTestUtils.setField(recentOnlyCustomer, "createdAt", today.atTime(12, 0));
        ReflectionTestUtils.setField(inactivePreviousLead, "createdAt", today.minusDays(8).atTime(13, 0));
        ReflectionTestUtils.setField(outsideLead, "createdAt", today.minusDays(20).atTime(14, 0));
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                retainedTenant, riskTenant, newActiveTenant, inactiveTenant));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                recentLead, previousOnlyLead, inactivePreviousLead, outsideLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                previousCustomer, recentOnlyCustomer));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> summary = service.platformRetentionSummary();

        assertEquals(today.minusDays(6).toString(), summary.get("recentWindowStart"));
        assertEquals(today.toString(), summary.get("recentWindowEnd"));
        assertEquals(today.minusDays(13).toString(), summary.get("previousWindowStart"));
        assertEquals(today.minusDays(7).toString(), summary.get("previousWindowEnd"));
        assertEquals(2L, summary.get("recent7ActiveTenantCount"));
        assertEquals(2L, summary.get("previous7ActiveTenantCount"));
        assertEquals(1L, summary.get("retainedTenantCount"));
        assertEquals(1L, summary.get("reactivationRiskTenantCount"));
        List<Map<String, Object>> buckets = (List<Map<String, Object>>) summary.get("tenantRetentionBuckets");
        assertEquals(4, buckets.size());
        assertEquals(88L, buckets.get(0).get("tenantId"));
        assertEquals("retained", buckets.get(0).get("retentionStatus"));
        assertEquals("active_in_both_windows", buckets.get(0).get("reasonCode"));
        assertEquals(89L, buckets.get(1).get("tenantId"));
        assertEquals("reactivation_risk", buckets.get(1).get("retentionStatus"));
        assertEquals("previous_active_only", buckets.get(1).get("reasonCode"));
        assertEquals(90L, buckets.get(2).get("tenantId"));
        assertEquals("new_active", buckets.get(2).get("retentionStatus"));
        assertEquals("recent_active_only", buckets.get(2).get("reasonCode"));
        assertEquals(91L, buckets.get(3).get("tenantId"));
        assertEquals("inactive", buckets.get(3).get("retentionStatus"));
        assertEquals("tenant_inactive", buckets.get(3).get("reasonCode"));
        String serialized = summary.toString().toLowerCase();
        assertFalse(serialized.contains("近期线索"));
        assertFalse(serialized.contains("前期客户"));
        assertFalse(serialized.contains("联系人"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
    }

    /**
     * 验证平台查看留存摘要会写入脱敏审计，只记录区间和聚合数量。
     */
    @Test
    void shouldWriteAuditWhenViewingPlatformRetentionSummary() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> summary = service.platformRetentionSummary(2L);

        assertNotNull(summary.get("recentWindowStart"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.retention_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看留存摘要"));
        assertTrue(detail.contains("recentWindow="));
        assertTrue(detail.contains("previousWindow="));
        assertTrue(detail.contains("recent7ActiveTenantCount="));
        assertTrue(detail.contains("previous7ActiveTenantCount="));
        assertTrue(detail.contains("retainedTenantCount="));
        assertTrue(detail.contains("reactivationRiskTenantCount="));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("真实客户"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台导出留存聚合结果会写入脱敏审计，导出内容只包含区间、租户编号、枚举状态和聚合数量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformRetentionSummaryWithAudit() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        LocalDate today = LocalDate.now();
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer previousCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        ReflectionTestUtils.setField(recentLead, "createdAt", today.minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(previousCustomer, "createdAt", today.minusDays(8).atTime(10, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(previousCustomer));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> export = service.exportPlatformRetentionSummary(2L);

        assertEquals("platform-retention-summary.csv", export.get("filename"));
        assertEquals(1, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("租户编号,留存状态,原因,最近7天活跃数,前7天活跃数,最近窗口,前期窗口"));
        assertTrue(content.contains("88,retained,active_in_both_windows,1,1"));
        String serialized = export.toString().toLowerCase();
        assertFalse(serialized.contains("真实企业"));
        assertFalse(serialized.contains("真实线索"));
        assertFalse(serialized.contains("真实客户"));
        assertFalse(serialized.contains("联系人"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.retention_summary_exported", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台导出留存摘要"));
        assertTrue(detail.contains("recentWindow="));
        assertTrue(detail.contains("previousWindow="));
        assertTrue(detail.contains("count=1"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("真实企业"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台单租户留存钻取来自真实 CRM 聚合，只输出区间、数量、枚举状态和脱敏租户编号。
     */
    @Test
    void shouldBuildPlatformTenantRetentionDetailFromRealCrmMetrics() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        LocalDate today = LocalDate.now();
        Tenant tenant = new Tenant(88L, "连续企业 password=secret token=abc");
        Lead recentLead = new Lead(701L, 88L, "近期线索", "官网", 10L);
        Customer previousCustomer = new Customer(801L, 88L, "前期客户", 10L, null, "联系人A");
        Lead otherTenantLead = new Lead(702L, 89L, "其他租户线索", "广告", 11L);
        ReflectionTestUtils.setField(recentLead, "createdAt", today.minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(previousCustomer, "createdAt", today.minusDays(8).atTime(10, 0));
        ReflectionTestUtils.setField(otherTenantLead, "createdAt", today.atTime(11, 0));
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead, otherTenantLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(previousCustomer));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), customerMapperProvider, leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> detail = service.platformTenantRetentionDetail(88L);

        assertEquals(88L, detail.get("tenantId"));
        assertEquals(today.minusDays(6).toString(), detail.get("recentWindowStart"));
        assertEquals(today.toString(), detail.get("recentWindowEnd"));
        assertEquals(today.minusDays(13).toString(), detail.get("previousWindowStart"));
        assertEquals(today.minusDays(7).toString(), detail.get("previousWindowEnd"));
        assertEquals(1L, detail.get("recent7ActivityCount"));
        assertEquals(1L, detail.get("previous7ActivityCount"));
        assertEquals("retained", detail.get("retentionStatus"));
        assertEquals("active_in_both_windows", detail.get("reasonCode"));
        String serialized = detail.toString().toLowerCase();
        assertFalse(serialized.contains("连续企业"));
        assertFalse(serialized.contains("近期线索"));
        assertFalse(serialized.contains("前期客户"));
        assertFalse(serialized.contains("联系人"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("select "));
    }

    /**
     * 验证平台查看单租户留存钻取会写入脱敏审计，只记录目标租户编号和聚合状态。
     */
    @Test
    void shouldWriteAuditWhenViewingPlatformTenantRetentionDetail() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> detail = service.platformTenantRetentionDetail(2L, 88L);

        assertEquals(88L, detail.get("tenantId"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.tenant_retention_detail_viewed", auditLog.getAction());
        String auditDetail = auditLog.getDetail();
        assertTrue(auditDetail.contains("平台查看租户留存钻取"));
        assertTrue(auditDetail.contains("tenantId=88"));
        assertTrue(auditDetail.contains("retentionStatus="));
        assertTrue(auditDetail.contains("recent7ActivityCount="));
        assertTrue(auditDetail.contains("previous7ActivityCount="));
        assertFalse(auditDetail.contains("真实企业"));
        String lowerDetail = auditDetail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台查看概览统计会写入平台审计，审计仅记录聚合数量摘要，不携带租户、订单或客户明细。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenViewingPlatformOverview() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> overview = service.platformOverview(2L);

        assertEquals(2, overview.get("tenantCount"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.overview_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看概览统计"));
        assertTrue(detail.contains("tenantCount=2"));
        assertTrue(detail.contains("paidOrderCount=1"));
        assertTrue(detail.contains("pendingOrderCount=1"));
        assertTrue(detail.contains("revenueByChannelCount=1"));
        assertTrue(detail.contains("revenueTrendDays=7"));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("北辰咨询"));
        assertFalse(detail.contains("SO-DEMO"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台导出概览统计会写入脱敏审计，CSV 仅包含聚合指标、收入维度和趋势分桶。
     */
    @Test
    void shouldExportPlatformOverviewWithAudit() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> export = service.exportPlatformOverview(2L);

        assertEquals("platform-overview.csv", export.get("filename"));
        assertEquals(7, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("指标,数值"));
        assertTrue(content.contains("租户数,2"));
        assertTrue(content.contains("收入渠道,金额分,已支付订单数"));
        assertTrue(content.contains("收入趋势日期,金额分,已支付订单数"));
        String serialized = export.toString().toLowerCase();
        assertFalse(serialized.contains("星河科技"));
        assertFalse(serialized.contains("北辰咨询"));
        assertFalse(serialized.contains("so-demo"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("select "));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.overview_exported", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台导出概览统计"));
        assertTrue(detail.contains("tenantCount=2"));
        assertTrue(detail.contains("revenueTrendDays=7"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("星河科技"));
        assertFalse(lowerDetail.contains("so-demo"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证提醒效果统计按审计详情中的 tenantId 精确解析，避免 889 的提醒被 88 的续费订单误命中。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotMatchReminderEffectByTenantIdSubstring() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order renewedOrder = new Order(704L, 88L, "SO-PAID-704", "basic", "renewal", "wechat", 9900);
        renewedOrder.markPaid("wx-paid-704");
        LocalDateTime todayNoon = LocalDateTime.now().withHour(12).withMinute(0).withSecond(0).withNano(0);
        ReflectionTestUtils.setField(renewedOrder, "paidAt", null);
        ReflectionTestUtils.setField(renewedOrder, "createdAt", todayNoon.minusDays(1));
        AuditLog similarTenantReminder = new AuditLog(803L, null, 2L, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=889，tenantName=相似编号企业，channel=phone，note=只提醒了 889");
        ReflectionTestUtils.setField(similarTenantReminder, "createdAt", todayNoon.minusDays(2));
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(renewedOrder));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(similarTenantReminder));
        PlatformMetricsQueryService metricsQueryService = new PlatformMetricsQueryService(
                missingProvider(), missingProvider(), missingProvider(), orderMapperProvider, auditLogMapperProvider);

        Map<String, Object> overview = metricsQueryService.platformOverview(
                Arrays.asList(map("tenantId", 88L), map("tenantId", 889L)), null, 0L);

        assertEquals(1L, overview.get("recent7ExpiryReminderCount"));
        assertEquals(1L, overview.get("recent7ExpiryReminderTenantCount"));
        assertEquals(0L, overview.get("recent7ExpiryReminderRenewalOrderCount"));
        assertEquals(0L, overview.get("recent7ExpiryReminderRenewalAmountCent"));
        assertEquals(0L, overview.get("recent7ExpiryReminderRenewalTenantCount"));
        assertEquals(0L, overview.get("recent7ExpiryReminderRenewalRate"));
    }

    /**
     * 验证平台概览兜底订单同样按渠道和套餐聚合，只统计已支付订单并返回非敏感汇总字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregateFallbackOrdersByChannelAndPlan() {
        PlatformMetricsQueryService metricsQueryService = new PlatformMetricsQueryService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());
        List<Map<String, Object>> fallbackOrders = Arrays.asList(
                map("tenantId", 88L, "status", "paid", "orderType", "renewal", "channel", "wechat", "planCode", "basic",
                        "amountCent", 9900, "paidAt", LocalDateTime.now().minusDays(1)),
                map("tenantId", 88L, "status", "paid", "orderType", "purchase", "channel", "wechat", "planCode", "professional",
                        "amountCent", 29900, "paidAt", LocalDateTime.now().minusDays(2)),
                map("tenantId", 89L, "status", "pending", "orderType", "renewal", "channel", "alipay", "planCode", "professional",
                        "amountCent", 29900, "createdAt", LocalDateTime.now().minusDays(1))
        );

        Map<String, Object> overview = metricsQueryService.platformOverview(
                Arrays.asList(map("tenantId", 88L), map("tenantId", 89L)), fallbackOrders, 0L);

        List<Map<String, Object>> revenueByChannel = (List<Map<String, Object>>) overview.get("revenueByChannel");
        assertNotNull(revenueByChannel);
        assertEquals(1, revenueByChannel.size());
        assertEquals("wechat", revenueByChannel.get(0).get("channel"));
        assertEquals(39800L, revenueByChannel.get(0).get("amountCent"));
        assertEquals(2L, revenueByChannel.get(0).get("paidOrderCount"));
        assertEquals(67L, overview.get("paymentSuccessRate"));
        assertEquals(0L, overview.get("failedOrderRate"));
        assertEquals(19900L, overview.get("averagePaidOrderAmountCent"));
        assertEquals(1L, overview.get("recent7PaidTenantCount"));
        assertEquals(50L, overview.get("recent7PaidTenantRate"));
        assertEquals(1L, overview.get("recent7RenewalOrderCount"));
        assertEquals(9900L, overview.get("recent7RenewalAmountCent"));
        assertEquals(1L, overview.get("recent7RenewalTenantCount"));
        assertEquals(50L, overview.get("recent7RenewalOrderRate"));
        List<Map<String, Object>> revenueByPlan = (List<Map<String, Object>>) overview.get("revenueByPlan");
        assertNotNull(revenueByPlan);
        assertEquals(2, revenueByPlan.size());
        assertEquals("basic", revenueByPlan.get(0).get("planCode"));
        assertEquals(9900L, revenueByPlan.get(0).get("amountCent"));
        assertEquals(1L, revenueByPlan.get(0).get("paidOrderCount"));
        assertEquals("professional", revenueByPlan.get(1).get("planCode"));
        assertEquals(29900L, revenueByPlan.get(1).get("amountCent"));
        assertEquals(1L, revenueByPlan.get(1).get("paidOrderCount"));
    }

    /**
     * 验证平台订单详情会读取订单主信息和支付回调轨迹，便于运营排查异常订单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlatformOrderDetailWithPaymentCallbacks() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        OrderHandlingRecordMapper orderHandlingRecordMapper = mock(OrderHandlingRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order failedOrder = new Order(701L, 88L, "SO-FAIL-DETAIL", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-detail", "余额不足");
        failedOrder.updateHandling("resolved", "已联系客户改用对公转账", 2L);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(failedOrder);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台运营", "platform-admin@example.com", "[REDACTED]"));
        when(orderHandlingRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new OrderHandlingRecord(801L, 88L, "SO-FAIL-DETAIL", "resolved",
                        "已联系客户改用对公转账", 2L)
        ));
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(901L, 88L, "SO-FAIL-DETAIL", "wechat",
                        "failed", "wx-fail-detail", "余额不足", "tenant_mock_failed", "state_changed")
        ));
        when(refundRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RefundRecord(1001L, 88L, "SO-FAIL-DETAIL", 9900,
                        "failed", "支付渠道拒绝退款", 2L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);
        ReflectionTestUtils.setField(service, "orderHandlingRecordMapper", orderHandlingRecordMapper);

        Map<String, Object> detail = service.platformOrderDetail("SO-FAIL-DETAIL");

        assertEquals("SO-FAIL-DETAIL", detail.get("orderNo"));
        assertEquals("真实企业", detail.get("tenantName"));
        assertEquals("基础版", detail.get("planName"));
        assertEquals("failed", detail.get("status"));
        assertEquals("平台运营", detail.get("handledByName"));
        assertNotNull(detail.get("handledAt"));
        List<Map<String, Object>> timeline = (List<Map<String, Object>>) detail.get("handlingTimeline");
        assertEquals(1, timeline.size());
        assertEquals(801L, timeline.get(0).get("id"));
        assertEquals("平台运营", timeline.get(0).get("actor"));
        assertEquals("resolved", timeline.get(0).get("handlingStatus"));
        assertEquals("已联系客户改用对公转账", timeline.get(0).get("handlingNote"));
        List<Map<String, Object>> callbacks = (List<Map<String, Object>>) detail.get("paymentCallbacks");
        assertEquals(1, callbacks.size());
        assertEquals(901L, callbacks.get(0).get("id"));
        assertEquals("failed", callbacks.get(0).get("callbackStatus"));
        assertEquals("state_changed", callbacks.get(0).get("handledResult"));
        assertEquals("matched", callbacks.get(0).get("reconciliationStatus"));
        assertEquals("SO-FAIL-DETAIL|failed|wx-fail-detail", callbacks.get(0).get("callbackKey"));
        List<Map<String, Object>> refundRecords = (List<Map<String, Object>>) detail.get("refundRecords");
        assertEquals(1, refundRecords.size());
        assertEquals(1001L, refundRecords.get(0).get("id"));
        assertEquals(9900, refundRecords.get(0).get("refundAmountCent"));
        assertEquals("failed", refundRecords.get(0).get("refundStatus"));
        assertEquals("支付渠道拒绝退款", refundRecords.get(0).get("reason"));
        assertEquals(2L, refundRecords.get(0).get("operatorUserId"));
        assertFalse(refundRecords.get(0).containsKey("providerTradeNo"));
        assertFalse(refundRecords.get(0).containsKey("token"));
    }

    /**
     * 验证平台订单详情在订单不存在时返回清晰错误，避免运营误判空数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMissingPlatformOrderDetail() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.platformOrderDetail("SO-MISSING"));

        assertEquals("订单不存在", exception.getMessage());
    }

    /**
     * 验证租户订单收到失败回调后会进入 failed 状态，并写入失败支付审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkTenantOrderFailedAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(501L, 88L, "SO-FAIL-001", "professional", "wechat", 29900);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> result = service.markTenantOrderFailed(88L, 10L, "SO-FAIL-001", map(
                "providerTradeNo", "wx-fail-001",
                "reason", "余额不足"
        ));

        assertEquals("SO-FAIL-001", result.get("orderNo"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals("professional", result.get("planCode"));
        assertEquals("failed", result.get("status"));
        assertEquals("wx-fail-001", result.get("providerTradeNo"));
        assertEquals("余额不足", result.get("failureReason"));
        verify(orderMapper).updateById(order);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("payment.failed", auditLog.getAction());
        assertEquals("订单 SO-FAIL-001 支付失败，原因=余额不足", auditLog.getDetail());
    }

    /**
     * 验证已失败订单再次收到失败回调时保持幂等，不重复更新订单和审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIgnoreDuplicateFailedOrderCallback() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(502L, 88L, "SO-FAIL-002", "basic", "wechat", 9900);
        order.markFailed("wx-fail-002", "用户取消支付");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> result = service.markTenantOrderFailed(88L, 10L, "SO-FAIL-002", map(
                "providerTradeNo", "wx-fail-duplicate",
                "reason", "用户取消支付"
        ));

        assertEquals("failed", result.get("status"));
        assertEquals("wx-fail-002", result.get("providerTradeNo"));
        assertEquals("用户取消支付", result.get("failureReason"));
        verify(orderMapper, never()).updateById(any(Order.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证已支付订单收到失败回调时保持幂等，不回滚状态或订阅。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIgnoreFailedCallbackForPaidOrder() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(503L, 88L, "SO-PAID-FAIL", "professional", "wechat", 29900);
        order.markPaid("wx-paid-001");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> result = service.markTenantOrderFailed(88L, 10L, "SO-PAID-FAIL", map(
                "providerTradeNo", "wx-fail-after-paid",
                "reason", "支付超时"
        ));

        assertEquals("paid", result.get("status"));
        assertEquals("wx-paid-001", result.get("providerTradeNo"));
        verify(orderMapper, never()).updateById(any(Order.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证已失败订单后续收到成功回调时允许转为 paid，并写入回调记录和订阅激活结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWritePaymentCallbackAndActivateSubscriptionWhenFailedOrderLaterSucceeds() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(504L, 88L, "SO-FAIL-PAID", "professional", "wechat", 29900);
        order.markFailed("wx-fail-004", "余额不足");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);

        Map<String, Object> result = service.markTenantOrderPaid(88L, 10L, "SO-FAIL-PAID", map(
                "providerTradeNo", "wx-paid-004"
        ));

        assertEquals("paid", result.get("status"));
        assertEquals("wx-paid-004", result.get("providerTradeNo"));
        assertEquals("state_changed", result.get("handledResult"));
        verify(orderMapper).updateById(order);
        verify(subscriptionMapper).insert(any(Subscription.class));
        ArgumentCaptor<PaymentCallbackRecord> callbackCaptor = ArgumentCaptor.forClass(PaymentCallbackRecord.class);
        verify(paymentCallbackRecordMapper).insert(callbackCaptor.capture());
        PaymentCallbackRecord callbackRecord = callbackCaptor.getValue();
        assertEquals("paid", callbackRecord.getCallbackStatus());
        assertEquals("tenant_mock_success", callbackRecord.getRawSource());
        assertEquals("state_changed", callbackRecord.getHandledResult());
        assertEquals("matched", callbackRecord.getReconciliationStatus());
        assertEquals("SO-FAIL-PAID|paid|wx-paid-004", callbackRecord.getCallbackKey());
    }

    /**
     * 验证支付成功更新已有订阅时会从当前 expires_at 往后续 30 天，避免未到期续费损失剩余天数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExtendSubscriptionFromCurrentExpiresAtWhenPaidBeforeExpiry() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(507L, 88L, "SO-RENEW-ACTIVE", "professional", "wechat", 29900);
        Subscription subscription = new Subscription(602L, 88L, "basic", "payment");
        LocalDateTime currentExpiresAt = LocalDateTime.now().plusDays(8);
        ReflectionTestUtils.setField(subscription, "expiresAt", currentExpiresAt);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);

        Map<String, Object> result = service.markTenantOrderPaid(88L, 10L, "SO-RENEW-ACTIVE", map(
                "providerTradeNo", "wx-renew-active"
        ));

        assertEquals("paid", result.get("status"));
        assertEquals(currentExpiresAt.plusDays(30), subscription.getExpiresAt());
        verify(subscriptionMapper).updateById(subscription);
    }

    /**
     * 验证创建续费订单会返回租户支付页所需的 mock 支付信息和预计续期结果，但不会直接改成已支付。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalOrderWithMockPaymentPayload() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        Subscription subscription = new Subscription(602L, 88L, "professional", "payment");
        LocalDateTime currentExpiresAt = LocalDateTime.now().plusDays(8);
        ReflectionTestUtils.setField(subscription, "expiresAt", currentExpiresAt);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        doAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            ReflectionTestUtils.setField(order, "id", 901L);
            return 1;
        }).when(orderMapper).insert(any(Order.class));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        Map<String, Object> result = service.createTenantRenewalOrder(88L, map(
                "channel", "wechat",
                "planCode", "free",
                "amountCent", 1
        ));

        assertEquals("renewal", result.get("orderType"));
        assertEquals("pending", result.get("status"));
        assertEquals("professional", result.get("planCode"));
        assertEquals(29900, result.get("amountCent"));
        assertTrue(result.containsKey("paymentExpiresAt"));
        Map<String, Object> renewalPreview = (Map<String, Object>) result.get("renewalPreview");
        assertEquals("professional", renewalPreview.get("planCode"));
        assertEquals("专业版", renewalPreview.get("planName"));
        assertEquals(30, renewalPreview.get("renewDays"));
        assertEquals(currentExpiresAt, renewalPreview.get("currentExpiresAt"));
        assertEquals(currentExpiresAt.plusDays(30), renewalPreview.get("expectedExpiresAt"));
        Map<String, Object> paymentMock = (Map<String, Object>) result.get("paymentMock");
        assertEquals("wechat", paymentMock.get("channel"));
        assertEquals(false, paymentMock.get("realCharge"));
        assertTrue(String.valueOf(paymentMock.get("paymentNo")).startsWith("MOCK-PAY-"));
        assertTrue(String.valueOf(paymentMock.get("mockQrText")).contains(String.valueOf(result.get("orderNo"))));
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
    }

    /**
     * 验证租户订单详情按当前登录租户和订单号联合读取，支付页不能通过订单号读取其他租户订单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadTenantBillingOrderWithinCurrentTenantOnly() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(901L, 88L, "SO-RENEW-DETAIL", "professional", "renewal", "wechat", 29900);
        Subscription subscription = new Subscription(602L, 88L, "professional", "payment");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        Map<String, Object> detail = service.tenantBillingOrderDetail(88L, "SO-RENEW-DETAIL");

        assertEquals("SO-RENEW-DETAIL", detail.get("orderNo"));
        assertEquals("renewal", detail.get("orderType"));
        assertTrue(detail.containsKey("paymentMock"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(orderMapper).selectOne(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("order_no"));
    }

    /**
     * 验证已过期或缺少 expires_at 的订阅从当前时间续 30 天，兼容历史旧数据平滑迁移。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExtendSubscriptionFromNowWhenExpiresAtIsMissingOrExpired() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(508L, 88L, "SO-RENEW-MISSING", "professional", "wechat", 29900);
        Subscription subscription = new Subscription(603L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", null);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);
        LocalDateTime beforePayment = LocalDateTime.now();

        Map<String, Object> result = service.markTenantOrderPaid(88L, 10L, "SO-RENEW-MISSING", map(
                "providerTradeNo", "wx-renew-missing"
        ));

        assertEquals("paid", result.get("status"));
        assertTrue(!subscription.getExpiresAt().isBefore(beforePayment.plusDays(30)));
        assertTrue(!subscription.getExpiresAt().isAfter(LocalDateTime.now().plusDays(30).plusSeconds(1)));
        verify(subscriptionMapper).updateById(subscription);
    }

    /**
     * 验证已支付订单收到失败回调时会写入被拒绝的回调记录，但保持 paid 主状态不变。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteRejectedCallbackRecordWhenPaidOrderReceivesFailedCallback() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(505L, 88L, "SO-PAID-FAILBACK", "basic", "wechat", 9900);
        order.markPaid("wx-paid-005");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);

        Map<String, Object> result = service.markTenantOrderFailed(88L, 10L, "SO-PAID-FAILBACK", map(
                "providerTradeNo", "wx-fail-005",
                "reason", "支付超时"
        ));

        assertEquals("paid", result.get("status"));
        assertEquals("rejected_paid_terminal", result.get("handledResult"));
        verify(orderMapper, never()).updateById(any(Order.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
        ArgumentCaptor<PaymentCallbackRecord> callbackCaptor = ArgumentCaptor.forClass(PaymentCallbackRecord.class);
        verify(paymentCallbackRecordMapper).insert(callbackCaptor.capture());
        PaymentCallbackRecord callbackRecord = callbackCaptor.getValue();
        assertEquals("failed", callbackRecord.getCallbackStatus());
        assertEquals("rejected_paid_terminal", callbackRecord.getHandledResult());
        assertEquals("conflict", callbackRecord.getReconciliationStatus());
        assertEquals("SO-PAID-FAILBACK|failed|wx-fail-005", callbackRecord.getCallbackKey());
    }

    /**
     * 验证重复成功回调会写入幂等回调记录，但不会重复改订单主状态或重复激活订阅。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteIdempotentCallbackRecordForDuplicatePaidOrder() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order order = new Order(506L, 88L, "SO-PAID-REPEAT", "professional", "wechat", 29900);
        order.markPaid("wx-paid-006");
        Subscription subscription = new Subscription(601L, 88L, "professional", "payment");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(order);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);

        Map<String, Object> result = service.markTenantOrderPaid(88L, 10L, "SO-PAID-REPEAT", map(
                "providerTradeNo", "wx-paid-repeat"
        ));

        assertEquals("paid", result.get("status"));
        assertEquals("idempotent_ignored", result.get("handledResult"));
        verify(orderMapper, never()).updateById(any(Order.class));
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
        ArgumentCaptor<PaymentCallbackRecord> callbackCaptor = ArgumentCaptor.forClass(PaymentCallbackRecord.class);
        verify(paymentCallbackRecordMapper).insert(callbackCaptor.capture());
        PaymentCallbackRecord callbackRecord = callbackCaptor.getValue();
        assertEquals("paid", callbackRecord.getCallbackStatus());
        assertEquals("idempotent_ignored", callbackRecord.getHandledResult());
        assertEquals("duplicate", callbackRecord.getReconciliationStatus());
        assertEquals("SO-PAID-REPEAT|paid|wx-paid-repeat", callbackRecord.getCallbackKey());
    }

    /**
     * 验证平台支付回调对账摘要按状态统计，并只列出需要运营关注的异常回调。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildPlatformPaymentReconciliationSummary() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-DUPLICATE", "wechat",
                        "paid", "wx-duplicate", null, "tenant_mock_success", "idempotent_ignored"),
                new PaymentCallbackRecord(703L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时", "tenant_mock_failed", "rejected_paid_terminal"),
                new PaymentCallbackRecord(704L, 88L, "SO-PENDING", "manual",
                        "failed", null, "待人工确认", "manual_import", "manual_pending")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);

        Map<String, Object> summary = service.platformPaymentReconciliationSummary();

        Map<String, Object> statusCounts = (Map<String, Object>) summary.get("statusCounts");
        assertEquals(4, summary.get("totalCallbackCount"));
        assertEquals(3, summary.get("issueCallbackCount"));
        assertEquals(1, statusCounts.get("matched"));
        assertEquals(1, statusCounts.get("duplicate"));
        assertEquals(1, statusCounts.get("conflict"));
        assertEquals(1, statusCounts.get("pending"));
        List<Map<String, Object>> issueCallbacks = (List<Map<String, Object>>) summary.get("issueCallbacks");
        assertEquals(3, issueCallbacks.size());
        assertEquals("SO-DUPLICATE", issueCallbacks.get(0).get("orderNo"));
        assertEquals("duplicate", issueCallbacks.get(0).get("reconciliationStatus"));
        assertFalse(issueCallbacks.get(0).containsKey("providerTradeNo"));
        assertFalse(issueCallbacks.get(0).containsKey("rawSource"));
    }

    /**
     * 验证平台查看支付对账汇总会写入脱敏审计摘要，避免支付运营只读入口无法追踪操作者。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenViewingPaymentReconciliationSummary() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-DUPLICATE", "wechat",
                        "paid", "wx-duplicate", null, "tenant_mock_success", "idempotent_ignored"),
                new PaymentCallbackRecord(703L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时 token=abc password=secret", "tenant_mock_failed", "rejected_paid_terminal"),
                new PaymentCallbackRecord(704L, 88L, "SO-PENDING", "manual",
                        "failed", null, "连接失败 jdbc:mysql://127.0.0.1:3306/app select * from billing_order",
                        "manual_import", "manual_pending")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);

        Map<String, Object> summary = service.platformPaymentReconciliationSummary(2L);

        assertEquals(4, summary.get("totalCallbackCount"));
        assertEquals(3, summary.get("issueCallbackCount"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.payment_reconciliation_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看支付对账汇总"));
        assertTrue(detail.contains("totalCallbackCount=4"));
        assertTrue(detail.contains("issueCallbackCount=3"));
        assertTrue(detail.contains("matchedCount=1"));
        assertTrue(detail.contains("duplicateCount=1"));
        assertTrue(detail.contains("conflictCount=1"));
        assertTrue(detail.contains("pendingCount=1"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(detail.contains("SO-CONFLICT"));
        assertFalse(detail.contains("wx-conflict"));
        assertFalse(detail.contains("支付超时"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("select "));
        assertFalse(lowerDetail.contains("providertradeno"));
        assertFalse(lowerDetail.contains("rawsource"));
    }

    /**
     * 验证小范围付费试用运营检查摘要聚合订单、回调、退款和订阅到期风险。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildPlatformTrialOperationChecklist() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        Order failedOrder = new Order(801L, 88L, "SO-FAILED-PENDING", "professional", "wechat", 29900);
        failedOrder.markFailed("wx-failed", "余额不足");
        Order paidOrder = new Order(802L, 88L, "SO-PAID", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid");
        Subscription expiringSubscription = new Subscription(901L, 88L, "professional", "payment");
        ReflectionTestUtils.setField(expiringSubscription, "expiresAt", LocalDateTime.now().plusDays(3));
        Subscription expiredSubscription = new Subscription(902L, 99L, "basic", "payment");
        ReflectionTestUtils.setField(expiredSubscription, "expiresAt", LocalDateTime.now().minusDays(1));
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(failedOrder, paidOrder));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(expiringSubscription, expiredSubscription));
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时", "tenant_mock_failed", "rejected_paid_terminal")
        ));
        when(refundRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RefundRecord(1001L, 88L, "SO-PAID", 9900, "succeeded", "客户申请退款", 2L),
                new RefundRecord(1002L, 88L, "SO-PAID", 9900, "needs_info", "缺少材料", 2L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);

        Map<String, Object> checklist = service.platformTrialOperationChecklist();

        assertEquals(1, checklist.get("failedPendingOrderCount"));
        assertEquals(1, checklist.get("issueCallbackCount"));
        assertEquals(1, checklist.get("pendingRefundReviewCount"));
        assertEquals(1, checklist.get("needsInfoRefundCount"));
        assertEquals(1, checklist.get("expiringSubscriptionCount"));
        assertEquals(1, checklist.get("expiredSubscriptionCount"));
        List<Map<String, Object>> riskItems = (List<Map<String, Object>>) checklist.get("riskItems");
        assertEquals(6, riskItems.size());
        assertTrue(riskItems.stream().anyMatch(row -> "failedPendingOrders".equals(row.get("key"))
                && Integer.valueOf(1).equals(row.get("count"))));
    }

    /**
     * 验证平台可将失败订单标记为已处理，并写入平台审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateFailedOrderHandlingStatusAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        OrderHandlingRecordMapper orderHandlingRecordMapper = mock(OrderHandlingRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order failedOrder = new Order(603L, 88L, "SO-FAIL-HANDLE", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-603", "余额不足");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(failedOrder);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "orderHandlingRecordMapper", orderHandlingRecordMapper);

        Map<String, Object> result = service.updatePlatformOrderHandlingStatus(2L, "SO-FAIL-HANDLE", map(
                "handlingStatus", "resolved",
                "handlingNote", "已联系客户改用对公转账"
        ));

        assertEquals("SO-FAIL-HANDLE", result.get("orderNo"));
        assertEquals("failed", result.get("status"));
        assertEquals("resolved", result.get("handlingStatus"));
        assertEquals("已联系客户改用对公转账", result.get("handlingNote"));
        assertEquals(2L, result.get("handledBy"));
        verify(orderMapper).updateById(failedOrder);
        ArgumentCaptor<OrderHandlingRecord> recordCaptor = ArgumentCaptor.forClass(OrderHandlingRecord.class);
        verify(orderHandlingRecordMapper).insert(recordCaptor.capture());
        OrderHandlingRecord handlingRecord = recordCaptor.getValue();
        assertEquals(88L, handlingRecord.getTenantId());
        assertEquals("SO-FAIL-HANDLE", handlingRecord.getOrderNo());
        assertEquals("resolved", handlingRecord.getHandlingStatus());
        assertEquals("已联系客户改用对公转账", handlingRecord.getHandlingNote());
        assertEquals(2L, handlingRecord.getOperatorUserId());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("order.handling_updated", auditLog.getAction());
        assertEquals("订单 SO-FAIL-HANDLE 处理状态更新为 resolved，备注=已联系客户改用对公转账", auditLog.getDetail());
    }

    /**
     * 验证平台只能对已支付订单记录人工退款结果，并写入结构化退款记录和平台审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordManualRefundForPaidOrderAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Order paidOrder = new Order(606L, 88L, "SO-PAID-REFUND", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid-refund");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(paidOrder);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);

        Map<String, Object> result = service.recordPlatformOrderRefund(2L, "SO-PAID-REFUND", map(
                "refundAmountCent", 9900,
                "refundStatus", "succeeded",
                "reason", "客户申请退款"
        ));

        assertEquals("SO-PAID-REFUND", result.get("orderNo"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals(9900, result.get("refundAmountCent"));
        assertEquals("succeeded", result.get("refundStatus"));
        assertEquals("客户申请退款", result.get("reason"));
        assertEquals(2L, result.get("operatorUserId"));
        ArgumentCaptor<RefundRecord> refundCaptor = ArgumentCaptor.forClass(RefundRecord.class);
        verify(refundRecordMapper).insert(refundCaptor.capture());
        RefundRecord refundRecord = refundCaptor.getValue();
        assertEquals(88L, refundRecord.getTenantId());
        assertEquals("SO-PAID-REFUND", refundRecord.getOrderNo());
        assertEquals(9900, refundRecord.getRefundAmountCent());
        assertEquals("succeeded", refundRecord.getRefundStatus());
        assertEquals("客户申请退款", refundRecord.getReason());
        assertEquals(2L, refundRecord.getOperatorUserId());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("order.refund_recorded", auditLog.getAction());
        assertEquals("订单 SO-PAID-REFUND 记录退款，金额=9900，状态=succeeded，原因=客户申请退款",
                auditLog.getDetail());
        assertFalse(auditLog.getDetail().contains("wx-paid-refund"));
    }

    /**
     * 验证平台可以审核退款记录，并把审核结果写入退款状态、退款轨迹和平台审计。
     */
    @Test
    void shouldReviewPlatformRefundRecordAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        RefundRecord refundRecord = new RefundRecord(1001L, 88L, "SO-PAID-REFUND", 9900,
                "succeeded", "客户申请退款", 2L);
        when(refundRecordMapper.selectById(1001L)).thenReturn(refundRecord);
        when(refundRecordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);

        Map<String, Object> result = service.reviewPlatformRefund(9L, 1001L, map(
                "reviewStatus", "approved",
                "reviewNote", "已核对线下退款凭证"
        ));

        assertEquals(1001L, result.get("id"));
        assertEquals("SO-PAID-REFUND", result.get("orderNo"));
        assertEquals("approved", result.get("refundStatus"));
        assertEquals("客户申请退款；审核说明：已核对线下退款凭证", result.get("reason"));
        assertEquals(9L, result.get("reviewerUserId"));
        verify(refundRecordMapper).update(isNull(), any(UpdateWrapper.class));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("order.refund_reviewed", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("退款记录 1001 审核为 approved"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("password"));
    }

    /**
     * 验证未支付订单不能记录退款，避免平台人工流程绕过订单终态约束。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectRefundForNonPaidOrder() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Order pendingOrder = new Order(607L, 88L, "SO-PENDING-REFUND", "basic", "wechat", 9900);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(pendingOrder);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.recordPlatformOrderRefund(2L, "SO-PENDING-REFUND", map(
                        "refundAmountCent", 9900,
                        "refundStatus", "succeeded",
                        "reason", "客户申请退款"
                )));

        assertEquals("只有已支付订单允许记录退款", exception.getMessage());
        verify(refundRecordMapper, never()).insert(any(RefundRecord.class));
    }

    /**
     * 验证退款金额不能超过订单实付金额，避免人工退款记录破坏后续对账口径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectRefundAmountGreaterThanPaidOrderAmount() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Order paidOrder = new Order(608L, 88L, "SO-PAID-OVER-REFUND", "basic", "wechat", 9900);
        paidOrder.markPaid("wx-paid-over-refund");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(paidOrder);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.recordPlatformOrderRefund(2L, "SO-PAID-OVER-REFUND", map(
                        "refundAmountCent", 10000,
                        "refundStatus", "succeeded",
                        "reason", "客户申请退款"
                )));

        assertEquals("退款金额不能超过订单金额", exception.getMessage());
        verify(refundRecordMapper, never()).insert(any(RefundRecord.class));
    }

    /**
     * 验证非失败订单不允许进入平台异常订单处理流程。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectHandlingStatusForNonFailedOrder() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Order paidOrder = new Order(604L, 88L, "SO-PAID-HANDLE", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid-604");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(paidOrder);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.updatePlatformOrderHandlingStatus(2L, "SO-PAID-HANDLE", map(
                        "handlingStatus", "resolved",
                        "handlingNote", "无须处理"
                )));

        assertEquals("只有失败订单允许进入处理流程", exception.getMessage());
        verify(orderMapper, never()).updateById(any(Order.class));
    }

    /**
     * 验证平台处理异常订单时必须填写处理备注，避免出现已处理但无依据的情况。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectBlankHandlingNote() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        Order failedOrder = new Order(605L, 88L, "SO-FAIL-NOTE", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-605", "余额不足");
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(failedOrder);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), orderMapperProvider, missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformOrderHandlingStatus(2L, "SO-FAIL-NOTE", map(
                        "handlingStatus", "ignored",
                        "handlingNote", "   "
                )));

        assertEquals("处理备注不能为空", exception.getMessage());
        verify(orderMapper, never()).updateById(any(Order.class));
    }

    /**
     * 验证租户成员列表在 Mapper 可用时按当前租户读取真实成员关系，并补齐用户基础信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadTenantMembersFromMappersWhenAvailable() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(701L, 88L, 10L, "owner"),
                new TenantMember(702L, 88L, 11L, "member")
        ));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "企业负责人",
                "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "销售成员",
                "sales@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> members = service.tenantMembers(88L);

        assertEquals(2, members.size());
        assertEquals(701L, members.get(0).get("memberId"));
        assertEquals(88L, members.get(0).get("tenantId"));
        assertEquals(10L, members.get(0).get("userId"));
        assertEquals("企业负责人", members.get(0).get("name"));
        assertEquals("owner@example.com", members.get(0).get("email"));
        assertEquals("owner", members.get(0).get("roleCode"));
        assertEquals("active", members.get(0).get("status"));
        assertFalse(members.get(0).containsKey("passwordHash"));
        assertEquals("销售成员", members.get(1).get("name"));
    }

    /**
     * 验证线索成员负载视图只统计当前租户可用成员，并单独返回未分配线索数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantLeadOwnerLoadsFromActiveMembers() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        TenantMember owner = new TenantMember(701L, 88L, 10L, "owner");
        TenantMember member = new TenantMember(702L, 88L, 11L, "member");
        TenantMember inactiveMember = new TenantMember(703L, 88L, 12L, "member");
        inactiveMember.changeStatus("inactive");
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(owner, member, inactiveMember));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "企业负责人",
                "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "销售成员",
                "sales@example.com", "[REDACTED]"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L, 1L, 3L);
        FollowTask ownerPending = new FollowTask(801L, 88L, 10L, "lead", 301L,
                "跟进线索", "待办", LocalDateTime.now().plusDays(1));
        FollowTask memberOverdue = new FollowTask(802L, 88L, 11L, "lead", 302L,
                "逾期线索", "待办", LocalDateTime.now().minusDays(1));
        FollowTask customerTask = new FollowTask(803L, 88L, 11L, "customer", 501L,
                "客户待办", "待办", LocalDateTime.now().minusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ownerPending, memberOverdue, customerTask));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), leadMapperProvider,
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.tenantLeadOwnerLoads(88L);

        assertEquals(3L, result.get("assignedCount"));
        assertEquals(3L, result.get("unassignedCount"));
        List<Map<String, Object>> ownerLoads = (List<Map<String, Object>>) result.get("ownerLoads");
        assertEquals(2, ownerLoads.size());
        assertEquals(10L, ownerLoads.get(0).get("ownerUserId"));
        assertEquals("企业负责人", ownerLoads.get(0).get("ownerName"));
        assertEquals("owner", ownerLoads.get(0).get("roleCode"));
        assertEquals(2L, ownerLoads.get(0).get("leadCount"));
        assertEquals(1, ownerLoads.get(0).get("pendingLeadTaskCount"));
        assertEquals(0, ownerLoads.get(0).get("overdueLeadTaskCount"));
        assertEquals(11L, ownerLoads.get(1).get("ownerUserId"));
        assertEquals(1L, ownerLoads.get(1).get("leadCount"));
        assertEquals(1, ownerLoads.get(1).get("pendingLeadTaskCount"));
        assertEquals(1, ownerLoads.get(1).get("overdueLeadTaskCount"));
        verify(leadMapper, times(3)).selectCount(any(QueryWrapper.class));
    }

    /**
     * 验证当前企业资料维护会真实更新 tenant 表，并写入租户侧审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateCurrentTenantProfileAndWriteAuditLog() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Tenant tenant = new Tenant(88L, "旧企业");
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> updatedTenant = service.updateCurrentTenantProfile(88L, 10L, map("name", "新企业"));

        assertEquals(88L, updatedTenant.get("tenantId"));
        assertEquals("新企业", updatedTenant.get("name"));
        assertEquals("active", updatedTenant.get("status"));
        verify(tenantMapper).updateById(tenant);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("tenant.profile_updated", auditLog.getAction());
        assertEquals("企业资料更新为名称=新企业", auditLog.getDetail());
    }

    /**
     * 验证当前企业资料维护支持行业、规模、联系人等扩展字段真实更新，并写入非敏感审计摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateCurrentTenantProfileWithExtendedFields() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Tenant tenant = new Tenant(88L, "旧企业");
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> updatedTenant = service.updateCurrentTenantProfile(88L, 10L, map(
                "name", "新企业",
                "industry", "企业服务",
                "companySize", "51-200人",
                "contactName", "王经理",
                "contactPhone", "13800138000",
                "contactEmail", "owner@example.com",
                "address", "上海市浦东新区张江高科 88 号"
        ));

        assertEquals(88L, updatedTenant.get("tenantId"));
        assertEquals("新企业", updatedTenant.get("name"));
        assertEquals("active", updatedTenant.get("status"));
        assertEquals("企业服务", updatedTenant.get("industry"));
        assertEquals("51-200人", updatedTenant.get("companySize"));
        assertEquals("王经理", updatedTenant.get("contactName"));
        assertEquals("13800138000", updatedTenant.get("contactPhone"));
        assertEquals("owner@example.com", updatedTenant.get("contactEmail"));
        assertEquals("上海市浦东新区张江高科 88 号", updatedTenant.get("address"));
        verify(tenantMapper).updateById(tenant);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("tenant.profile_updated", auditLog.getAction());
        assertEquals("企业资料更新为名称=新企业，行业=企业服务，联系人=王经理", auditLog.getDetail());
    }

    /**
     * 验证企业资料维护会拒绝非法联系邮箱，避免把错误联系信息写入租户主表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidTenantContactEmail() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updateCurrentTenantProfile(88L, 10L, map(
                        "name", "新企业",
                        "contactEmail", "bad-email"
                )));

        assertEquals("联系邮箱格式不正确", exception.getMessage());
        verify(tenantMapper, never()).updateById(any(Tenant.class));
    }

    /**
     * 验证企业资料维护会拒绝空名称，避免把无效企业名称写入租户主表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectBlankTenantProfileName() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updateCurrentTenantProfile(88L, 10L, map("name", "   ")));

        assertEquals("企业名称不能为空", exception.getMessage());
        verify(tenantMapper, never()).updateById(any(Tenant.class));
    }

    /**
     * 验证平台手动触发降级失败时会写入最近一次失败快照，便于内测排查真实执行结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordSubscriptionDowngradeFailureSnapshotForPlatformTrigger() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        ObjectProvider<PlanEntitlementService> entitlementServiceProvider = mock(ObjectProvider.class);
        when(entitlementServiceProvider.getIfAvailable()).thenReturn(entitlementService);
        IllegalStateException error = new IllegalStateException("执行失败 token=abc password=secret");
        when(entitlementService.downgradeExpiredSubscriptionsWithSummary()).thenThrow(error);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), entitlementServiceProvider);
        SubscriptionExpiryJobMonitor monitor = new SubscriptionExpiryJobMonitor();
        ReflectionTestUtils.setField(service, "subscriptionExpiryJobMonitor", monitor);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.downgradeExpiredSubscriptionsForPlatform(2L));

        SubscriptionExpiryJobRun lastRun = monitor.getLastRun();
        assertSame(error, thrown);
        assertNotNull(lastRun);
        assertEquals("FAILED", lastRun.getStatus());
        assertEquals("IllegalStateException", lastRun.getErrorType());
        assertFalse(lastRun.getErrorSummary().toLowerCase().contains("token"));
        assertFalse(lastRun.getErrorSummary().toLowerCase().contains("password"));
        assertFalse(lastRun.getErrorSummary().contains("secret"));
    }

    /**
     * 验证平台生产健康检查会聚合应用、数据库依赖和订阅到期任务最近状态，且不返回敏感排障细节。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildProductionHealthSnapshotWithoutSensitiveDetails() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        SubscriptionExpiryJobMonitor monitor = new SubscriptionExpiryJobMonitor();
        monitor.observeDowngradeRun(() -> new PlanEntitlementService.SubscriptionDowngradeSummary(3, 2, 1, 1, 0));
        ReflectionTestUtils.setField(service, "subscriptionExpiryJobMonitor", monitor);

        Map<String, Object> health = service.platformProductionHealth();
        Map<String, Object> application = (Map<String, Object>) health.get("application");
        Map<String, Object> database = (Map<String, Object>) health.get("database");
        Map<String, Object> subscriptionExpiryJob = (Map<String, Object>) health.get("subscriptionExpiryJob");

        assertEquals("UP", health.get("status"));
        assertEquals("UP", application.get("status"));
        assertEquals("UP", database.get("status"));
        assertEquals("SUCCESS", subscriptionExpiryJob.get("status"));
        assertEquals(3, subscriptionExpiryJob.get("candidateCount"));
        assertEquals(2, subscriptionExpiryJob.get("processedCount"));
        assertEquals(1, subscriptionExpiryJob.get("downgradedCount"));
        assertEquals(null, database.get("errorSummary"));
        assertEquals(null, subscriptionExpiryJob.get("errorSummary"));
        assertNotNull(health.get("healthAlerts"));
        assertTrue(((List<?>) health.get("healthAlerts")).isEmpty());
    }

    /**
     * 验证数据库探活失败时只返回脱敏摘要，不暴露 JDBC、密码、Token、SQL 或真实连接信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSanitizeDatabaseFailureInProductionHealthSnapshot() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> health = service.platformProductionHealth();
        Map<String, Object> database = (Map<String, Object>) health.get("database");
        String errorSummary = String.valueOf(database.get("errorSummary")).toLowerCase();

        assertEquals("DEGRADED", health.get("status"));
        assertEquals("DOWN", database.get("status"));
        assertFalse(errorSummary.contains("jdbc:mysql"));
        assertFalse(errorSummary.contains("password"));
        assertFalse(errorSummary.contains("token"));
        assertFalse(errorSummary.contains("secret"));
        assertFalse(errorSummary.contains("select *"));
        assertTrue(errorSummary.contains("[redacted]"));
    }

    /**
     * 验证平台查看生产健康检查会写入平台审计，审计摘要只记录状态和告警数量，不携带底层异常敏感信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenViewingProductionHealth() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> health = service.platformProductionHealth(2L);

        assertEquals("DEGRADED", health.get("status"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.health_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看生产健康检查"));
        assertTrue(detail.contains("status=DEGRADED"));
        assertTrue(detail.contains("databaseStatus=DOWN"));
        assertTrue(detail.contains("subscriptionExpiryJobStatus=UNKNOWN"));
        assertTrue(detail.contains("alertCount=1"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证数据库依赖异常会生成平台健康告警记录，告警只保存脱敏摘要，不暴露连接串、密码、Token 或 SQL。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordSanitizedDatabaseHealthAlertWhenDependencyFails() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> health = service.platformProductionHealth();
        List<Map<String, Object>> alerts = (List<Map<String, Object>>) health.get("healthAlerts");

        assertEquals("DEGRADED", health.get("status"));
        assertNotNull(alerts);
        assertEquals(1, alerts.size());
        Map<String, Object> alert = alerts.get(0);
        assertEquals("database", alert.get("source"));
        assertEquals("DOWN", alert.get("status"));
        assertEquals("critical", alert.get("severity"));
        String errorSummary = String.valueOf(alert.get("errorSummary")).toLowerCase();
        assertFalse(errorSummary.contains("jdbc:mysql"));
        assertFalse(errorSummary.contains("password"));
        assertFalse(errorSummary.contains("token"));
        assertFalse(errorSummary.contains("secret"));
        assertFalse(errorSummary.contains("select *"));
        assertTrue(errorSummary.contains("[redacted]"));
    }

    /**
     * 验证平台确认生产健康告警会写入脱敏操作审计，避免告警处置只停留在临时健康快照中。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenAcknowledgingProductionHealthAlert() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        Map<String, Object> health = service.platformProductionHealth();
        List<Map<String, Object>> alerts = (List<Map<String, Object>>) health.get("healthAlerts");
        Long alertId = Long.valueOf(String.valueOf(alerts.get(0).get("id")));

        Map<String, Object> result = service.platformHandleProductionHealthAlert(alertId, "acknowledge", 2L);

        assertEquals(alertId, result.get("alertId"));
        assertEquals("acknowledge", result.get("operation"));
        assertEquals("database", result.get("source"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.health_alert_acknowledged", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台确认生产健康告警"));
        assertTrue(detail.contains("alertId=" + alertId));
        assertTrue(detail.contains("source=database"));
        assertTrue(detail.contains("severity=critical"));
        assertTrue(detail.contains("operation=acknowledge"));
        assertTrue(detail.contains("summary="));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证平台关闭生产健康告警会写入关闭审计，并从当前活跃告警中移除。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenClosingProductionHealthAlert() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                tenantMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        Map<String, Object> health = service.platformProductionHealth();
        List<Map<String, Object>> alerts = (List<Map<String, Object>>) health.get("healthAlerts");
        Long alertId = Long.valueOf(String.valueOf(alerts.get(0).get("id")));

        Map<String, Object> result = service.platformHandleProductionHealthAlert(alertId, "close", 2L);

        assertEquals(alertId, result.get("alertId"));
        assertEquals("close", result.get("operation"));
        assertEquals("database", result.get("source"));
        ProductionHealthAlertService alertService = (ProductionHealthAlertService)
                ReflectionTestUtils.getField(service, "productionHealthAlertService");
        assertNotNull(alertService);
        assertEquals(0, alertService.activeAlertCount());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("platform.health_alert_closed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台关闭生产健康告警"));
        assertTrue(detail.contains("alertId=" + alertId));
        assertTrue(detail.contains("operation=close"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证专业版销售工作台会聚合商机漏斗、今日跟进、逾期风险和团队业绩。
     */
    @Test
    void shouldBuildProfessionalSalesWorkbenchFromOpportunities() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "销售主管", "leader@example.com", "[REDACTED]"));
        Opportunity proposal = new Opportunity(901L, 88L, 701L, "年度采购", 10L,
                1200000, "proposal", LocalDate.now().plusDays(10), LocalDateTime.now().minusDays(1));
        Opportunity won = new Opportunity(902L, 88L, 702L, "续费扩容", 10L,
                800000, "won", LocalDate.now(), LocalDateTime.now());
        won.changeStage("won", "won");
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList(proposal, won));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "owner");

        assertEquals("professional", result.get("planCode"));
        assertEquals(true, result.get("professionalAnalytics"));
        assertEquals(1, result.get("openCount"));
        assertEquals(1200000L, result.get("openAmountCent"));
        assertEquals(800000L, result.get("wonAmountCent"));
        assertEquals(1, result.get("overdueCount"));
        List<Map<String, Object>> ownerStats = (List<Map<String, Object>>) result.get("ownerStats");
        assertEquals("销售主管", ownerStats.get(0).get("ownerName"));
    }

    /**
     * 验证销售工作台会按当前角色可见范围返回长期未跟进客户提醒，普通销售不能看到他人客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnStaleCustomerRemindersInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectList(any())).thenReturn(Collections.emptyList());
        Customer mine = new Customer(901L, 88L, "我的沉默客户", 10L, null, "陈总");
        Customer otherOwner = new Customer(902L, 88L, "他人客户", 11L, null, "李总");
        ReflectionTestUtils.setField(mine, "createdAt", LocalDateTime.now().minusDays(60));
        ReflectionTestUtils.setField(otherOwner, "createdAt", LocalDateTime.now().minusDays(70));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mine, otherOwner));
        FollowTask mineTask = new FollowTask(801L, 88L, 10L, "customer", 901L,
                "跟进我的客户", "已沟通", LocalDateTime.now().minusDays(35));
        mineTask.complete(LocalDateTime.now().minusDays(35));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mineTask));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        List<Map<String, Object>> staleCustomers = (List<Map<String, Object>>) result.get("staleCustomers");

        assertEquals(1, result.get("staleCustomerCount"));
        assertEquals(1, staleCustomers.size());
        assertEquals(901L, staleCustomers.get(0).get("id"));
        assertEquals("我的沉默客户", staleCustomers.get(0).get("name"));
        assertEquals("长期未跟进", staleCustomers.get(0).get("activityStatusName"));
        assertEquals(35L, staleCustomers.get(0).get("unfollowedDays"));
    }

    /**
     * 验证销售工作台会返回最近 7 天过程趋势，且普通销售只统计本人范围内的线索、客户和跟进。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnSevenDaySalesTrendInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectList(any())).thenReturn(Collections.emptyList());
        Lead mineLead = new Lead(301L, 88L, "我的线索", "官网", 10L);
        Lead otherLead = new Lead(302L, 88L, "他人线索", "官网", 11L);
        ReflectionTestUtils.setField(mineLead, "createdAt", LocalDate.now().minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(otherLead, "createdAt", LocalDate.now().minusDays(1).atTime(10, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mineLead, otherLead));
        Customer mineCustomer = new Customer(901L, 88L, "我的客户", 10L, null, "陈总");
        Customer otherCustomer = new Customer(902L, 88L, "他人客户", 11L, null, "李总");
        ReflectionTestUtils.setField(mineCustomer, "createdAt", LocalDate.now().minusDays(1).atTime(11, 0));
        ReflectionTestUtils.setField(otherCustomer, "createdAt", LocalDate.now().minusDays(1).atTime(12, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mineCustomer, otherCustomer));
        FollowTask mineFollow = new FollowTask(801L, 88L, 10L, "customer", 901L,
                "我的跟进", "已沟通", LocalDate.now().minusDays(1).atTime(18, 0));
        mineFollow.complete(LocalDate.now().minusDays(1).atTime(18, 0));
        FollowTask otherFollow = new FollowTask(802L, 88L, 11L, "customer", 902L,
                "他人跟进", "已沟通", LocalDate.now().minusDays(1).atTime(18, 0));
        otherFollow.complete(LocalDate.now().minusDays(1).atTime(18, 0));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mineFollow, otherFollow));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider, leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        List<Map<String, Object>> trend = (List<Map<String, Object>>) result.get("salesTrend");
        Map<String, Object> yesterday = trend.get(5);

        assertEquals(7, trend.size());
        assertEquals(LocalDate.now().minusDays(1).toString(), yesterday.get("date"));
        assertEquals(1, yesterday.get("newLeadCount"));
        assertEquals(1, yesterday.get("newCustomerCount"));
        assertEquals(1, yesterday.get("completedFollowCount"));
    }

    /**
     * 验证销售工作台返回商机预计收入摘要，基础版也能按当前可见范围判断本月收入和逾期风险。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnExpectedRevenueSummaryInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity overdueExpected = new Opportunity(901L, 88L, 501L, "逾期预计", 10L,
                100000, "qualified", LocalDate.now().minusDays(2), null);
        Opportunity monthExpected = new Opportunity(902L, 88L, 502L, "本月预计", 10L,
                200000, "proposal", LocalDate.now().plusDays(5), null);
        Opportunity nextMonthExpected = new Opportunity(903L, 88L, 503L, "下月预计", 10L,
                300000, "negotiation", LocalDate.now().plusMonths(1), null);
        Opportunity lost = new Opportunity(904L, 88L, 504L, "已输单", 10L,
                400000, "lost", LocalDate.now(), null);
        lost.changeStage("lost", "lost", "价格不匹配");
        Opportunity otherOwner = new Opportunity(905L, 88L, 505L, "他人商机", 11L,
                500000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList(
                overdueExpected, monthExpected, nextMonthExpected, lost, otherOwner
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        Map<String, Object> expectedRevenue = (Map<String, Object>) result.get("expectedRevenue");

        assertEquals(300000L, expectedRevenue.get("monthExpectedAmountCent"));
        assertEquals(100000L, expectedRevenue.get("overdueExpectedAmountCent"));
        assertEquals(100000L * 20 / 100 + 200000L * 50 / 100 + 300000L * 80 / 100,
                expectedRevenue.get("weightedExpectedAmountCent"));
        assertEquals(2, expectedRevenue.get("monthExpectedCount"));
        assertEquals(1, expectedRevenue.get("overdueExpectedCount"));
    }

    /**
     * 验证销售工作台返回未来 7 天预计收入趋势，普通成员只能看到本人负责商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnSevenDayExpectedRevenueTrendInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity today = new Opportunity(901L, 88L, 501L, "今日预计", 10L,
                100000, "qualified", LocalDate.now(), null);
        Opportunity tomorrow = new Opportunity(902L, 88L, 502L, "明日预计", 10L,
                200000, "proposal", LocalDate.now().plusDays(1), null);
        Opportunity otherOwner = new Opportunity(903L, 88L, 503L, "他人预计", 11L,
                300000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(today, tomorrow, otherOwner));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        List<Map<String, Object>> trend = (List<Map<String, Object>>) result.get("expectedRevenueTrend");

        assertEquals(7, trend.size());
        assertEquals(LocalDate.now().toString(), trend.get(0).get("date"));
        assertEquals(100000L, trend.get(0).get("amountCent"));
        assertEquals(1, trend.get(0).get("count"));
        assertEquals(200000L, trend.get(1).get("amountCent"));
        assertEquals(1, trend.get(1).get("count"));
    }

    /**
     * 验证免费版不能打开销售工作台，商机和漏斗只作为付费 CRM 能力开放。
     */
    @Test
    void shouldRejectSalesWorkbenchForFreePlan() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 88L, "free", "register"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 20, false, false));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.tenantSalesWorkbench(88L, 10L, "owner"));

        assertEquals("当前套餐未开通销售工作台", thrown.getMessage());
    }

    /**
     * 验证专业版老板看板汇总今日线索、跟进风险和本月商机金额，且只统计当前租户与当前角色可见范围。
     */
    @Test
    void shouldBuildProfessionalBossDashboardSummary() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Lead todayLead = new Lead(301L, 88L, "今日线索", "官网", 20L);
        ReflectionTestUtils.setField(todayLead, "createdAt", LocalDate.now().atTime(9, 0));
        Lead yesterdayLead = new Lead(302L, 88L, "昨日线索", "展会", 20L);
        ReflectionTestUtils.setField(yesterdayLead, "createdAt", LocalDate.now().minusDays(1).atTime(18, 0));
        Lead otherOwnerLead = new Lead(303L, 88L, "他人线索", "转介绍", 21L);
        ReflectionTestUtils.setField(otherOwnerLead, "createdAt", LocalDate.now().atTime(10, 0));
        Lead foreignTenantLead = new Lead(304L, 99L, "其他租户线索", "官网", 20L);
        ReflectionTestUtils.setField(foreignTenantLead, "createdAt", LocalDate.now().atTime(11, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                todayLead, yesterdayLead, otherOwnerLead, foreignTenantLead
        ));
        FollowTask completedToday = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "今日完成", "已沟通", LocalDate.now().atTime(9, 0));
        completedToday.complete(LocalDate.now().atTime(11, 0));
        FollowTask overdueTask = new FollowTask(802L, 88L, 20L, "customer", 501L,
                "逾期跟进", "待处理", LocalDate.now().minusDays(1).atTime(9, 0));
        FollowTask otherOwnerTask = new FollowTask(803L, 88L, 21L, "customer", 502L,
                "他人任务", "不应计入普通成员", LocalDate.now().minusDays(1).atTime(9, 0));
        FollowTask foreignTenantTask = new FollowTask(804L, 99L, 20L, "customer", 501L,
                "其他租户任务", "不应计入", LocalDate.now().minusDays(1).atTime(9, 0));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                completedToday, overdueTask, otherOwnerTask, foreignTenantTask
        ));
        Opportunity wonThisMonth = new Opportunity(901L, 88L, 501L, "本月赢单", 20L,
                100000, "won", LocalDate.now(), null);
        wonThisMonth.changeStage("won", "won");
        ReflectionTestUtils.setField(wonThisMonth, "updatedAt", LocalDate.now().atTime(12, 0));
        Opportunity expectedThisMonth = new Opportunity(902L, 88L, 501L, "本月预计", 20L,
                200000, "proposal", LocalDate.now().plusDays(5), LocalDate.now().minusDays(1).atTime(9, 0));
        Opportunity nextMonth = new Opportunity(903L, 88L, 501L, "下月预计", 20L,
                300000, "proposal", LocalDate.now().plusMonths(1), LocalDate.now().plusDays(1).atTime(9, 0));
        Opportunity otherOwnerOpportunity = new Opportunity(904L, 88L, 502L, "他人商机", 21L,
                400000, "proposal", LocalDate.now(), LocalDate.now().minusDays(1).atTime(9, 0));
        Opportunity foreignTenantOpportunity = new Opportunity(905L, 99L, 501L, "其他租户商机", 20L,
                500000, "proposal", LocalDate.now(), LocalDate.now().minusDays(1).atTime(9, 0));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                wonThisMonth, expectedThisMonth, nextMonth, otherOwnerOpportunity, foreignTenantOpportunity
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> summary = service.tenantBossDashboardSummary(88L, 20L, "member");

        assertEquals("professional", summary.get("planCode"));
        assertEquals(1, summary.get("todayNewLeadCount"));
        assertEquals(1, summary.get("todayFollowedCount"));
        assertEquals(1, summary.get("overdueFollowCount"));
        assertEquals(100000L, summary.get("monthWonAmountCent"));
        assertEquals(200000L, summary.get("monthExpectedAmountCent"));
        assertEquals(1, summary.get("highRiskOpportunityCount"));
    }

    /**
     * 验证基础版不能直接读取老板看板敏感统计，避免绕过前端升级提示。
     */
    @Test
    void shouldRejectBossDashboardSummaryForNonProfessionalPlan() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic"))
                .thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> service.tenantBossDashboardSummary(88L, 10L, "owner"));

        assertEquals("当前套餐未开通老板看板", thrown.getMessage());
    }

    /**
     * 验证专业版老板看板成员排行按当前租户 active 成员聚合线索、跟进、客户、商机和逾期任务。
     */
    @Test
    void shouldBuildProfessionalBossDashboardMemberRanking() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(701L, 88L, 20L, "owner"),
                new TenantMember(702L, 88L, 21L, "member")
        ));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售主管", "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(21L)).thenReturn(new UserAccount(21L, "销售成员", "member@example.com", "[REDACTED]"));
        Lead ownerLead = new Lead(301L, 88L, "主管线索", "官网", 20L);
        Lead memberLead = new Lead(302L, 88L, "成员线索", "展会", 21L);
        Lead foreignTenantLead = new Lead(303L, 99L, "其他租户线索", "官网", 20L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownerLead, memberLead, foreignTenantLead));
        Customer ownerCustomer = new Customer(501L, 88L, "主管客户", 20L, null, "陈总");
        Customer memberCustomer = new Customer(502L, 88L, "成员客户", 21L, null, "王总");
        Customer oldCustomer = new Customer(503L, 88L, "历史客户", 20L, null, "李总");
        ReflectionTestUtils.setField(oldCustomer, "createdAt", LocalDate.now().minusMonths(1).atTime(9, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownerCustomer, memberCustomer, oldCustomer));
        FollowTask ownerCompleted = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "主管完成", "已跟进", LocalDate.now().minusDays(1).atTime(9, 0));
        ownerCompleted.complete(LocalDate.now().atTime(10, 0));
        FollowTask ownerOverdue = new FollowTask(802L, 88L, 20L, "customer", 501L,
                "主管逾期", "待处理", LocalDate.now().minusDays(1).atTime(9, 0));
        FollowTask memberCompleted = new FollowTask(803L, 88L, 21L, "lead", 302L,
                "成员完成", "已跟进", LocalDate.now().minusDays(1).atTime(9, 0));
        memberCompleted.complete(LocalDate.now().atTime(11, 0));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ownerCompleted, ownerOverdue, memberCompleted
        ));
        Opportunity ownerOpen = new Opportunity(901L, 88L, 501L, "主管商机", 20L,
                100000, "proposal", LocalDate.now().plusDays(5), null);
        Opportunity ownerWon = new Opportunity(902L, 88L, 501L, "主管赢单", 20L,
                200000, "won", LocalDate.now(), null);
        ownerWon.changeStage("won", "won");
        Opportunity memberOpen = new Opportunity(903L, 88L, 502L, "成员商机", 21L,
                300000, "proposal", LocalDate.now().plusDays(5), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownerOpen, ownerWon, memberOpen));
        when(targetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(301L, 88L, 20L, YearMonth.now().toString(), 400000L, 10L),
                new MemberSalesTarget(302L, 88L, 21L, YearMonth.now().toString(), 600000L, 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), tenantMemberMapperProvider, subscriptionMapperProvider, customerMapperProvider,
                leadMapperProvider, userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        List<Map<String, Object>> ranking = service.tenantBossDashboardMemberRanking(88L, 10L, "owner");

        assertEquals(2, ranking.size());
        Map<String, Object> ownerRow = ranking.get(0);
        assertEquals(20L, ownerRow.get("ownerUserId"));
        assertEquals("销售主管", ownerRow.get("ownerName"));
        assertEquals(1, ownerRow.get("leadCount"));
        assertEquals(1, ownerRow.get("followCount"));
        assertEquals(1, ownerRow.get("customerNewCount"));
        assertEquals(1, ownerRow.get("sevenDayLeadCount"));
        assertEquals(1, ownerRow.get("sevenDayFollowCount"));
        assertEquals(1, ownerRow.get("sevenDayCustomerCount"));
        assertEquals(300000L, ownerRow.get("opportunityAmountCent"));
        assertEquals(200000L, ownerRow.get("wonAmountCent"));
        assertEquals(400000L, ownerRow.get("monthlyGoalAmountCent"));
        assertEquals(50, ownerRow.get("targetAttainmentRate"));
        assertEquals(200000L, ownerRow.get("targetGapAmountCent"));
        assertEquals("behind", ownerRow.get("targetStatus"));
        assertEquals(1, ownerRow.get("overdueTaskCount"));
        Map<String, Object> memberRow = ranking.get(1);
        assertEquals(21L, memberRow.get("ownerUserId"));
        assertEquals(1, memberRow.get("leadCount"));
        assertEquals(1, memberRow.get("followCount"));
        assertEquals(1, memberRow.get("customerNewCount"));
        assertEquals(1, memberRow.get("sevenDayLeadCount"));
        assertEquals(1, memberRow.get("sevenDayFollowCount"));
        assertEquals(1, memberRow.get("sevenDayCustomerCount"));
        assertEquals(300000L, memberRow.get("opportunityAmountCent"));
        assertEquals(0L, memberRow.get("wonAmountCent"));
        assertEquals(600000L, memberRow.get("monthlyGoalAmountCent"));
        assertEquals(0, memberRow.get("targetAttainmentRate"));
        assertEquals(600000L, memberRow.get("targetGapAmountCent"));
        assertEquals(0, memberRow.get("overdueTaskCount"));
    }

    /**
     * 验证普通成员读取成员排行时只能看到本人范围，不能扩大到团队排行。
     */
    @Test
    void shouldLimitBossDashboardMemberRankingForMemberRole() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(701L, 88L, 20L, "owner"),
                new TenantMember(702L, 88L, 21L, "member")
        ));
        when(userAccountMapper.selectById(21L)).thenReturn(new UserAccount(21L, "销售成员", "member@example.com", "[REDACTED]"));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "主管线索", "官网", 20L),
                new Lead(302L, 88L, "成员线索", "官网", 21L)
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), tenantMemberMapperProvider, subscriptionMapperProvider, customerMapperProvider,
                leadMapperProvider, userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        List<Map<String, Object>> ranking = service.tenantBossDashboardMemberRanking(88L, 21L, "member");

        assertEquals(1, ranking.size());
        assertEquals(21L, ranking.get(0).get("ownerUserId"));
        assertEquals(1, ranking.get(0).get("leadCount"));
    }

    /**
     * 验证专业版老板看板可统计漏斗转化率和来源渠道转化率，并过滤其他租户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildProfessionalBossDashboardConversionStats() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Lead webConverted = new Lead(301L, 88L, "官网成交线索", "官网", 20L);
        webConverted.markConverted(501L);
        Lead webOpen = new Lead(302L, 88L, "官网未转化", "官网", 20L);
        Lead expoConverted = new Lead(303L, 88L, "展会成交线索", "展会", 21L);
        expoConverted.markConverted(502L);
        Lead foreignTenantLead = new Lead(304L, 99L, "其他租户线索", "官网", 20L);
        foreignTenantLead.markConverted(503L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                webConverted, webOpen, expoConverted, foreignTenantLead
        ));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "官网客户", 20L, 301L, "陈总"),
                new Customer(502L, 88L, "展会客户", 21L, 303L, "王总"),
                new Customer(503L, 99L, "其他租户客户", 20L, 304L, "李总")
        ));
        Opportunity won = new Opportunity(901L, 88L, 501L, "官网赢单", 20L,
                100000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        Opportunity proposal = new Opportunity(902L, 88L, 502L, "展会报价", 21L,
                200000, "proposal", LocalDate.now().plusDays(5), null);
        Opportunity foreignTenantOpportunity = new Opportunity(903L, 99L, 503L, "其他租户商机", 20L,
                300000, "won", LocalDate.now(), null);
        foreignTenantOpportunity.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                won, proposal, foreignTenantOpportunity
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider,
                leadMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> stats = service.tenantBossDashboardConversionStats(88L, 10L, "owner");

        assertEquals(3, stats.get("leadCount"));
        assertEquals(2, stats.get("convertedLeadCount"));
        assertEquals(67, stats.get("leadToCustomerRate"));
        assertEquals(2, stats.get("customerCount"));
        assertEquals(2, stats.get("opportunityCustomerCount"));
        assertEquals(100, stats.get("customerToOpportunityRate"));
        assertEquals(2, stats.get("opportunityCount"));
        assertEquals(1, stats.get("wonOpportunityCount"));
        assertEquals(50, stats.get("winRate"));
        List<Map<String, Object>> stageStats = (List<Map<String, Object>>) stats.get("stageStats");
        assertTrue(stageStats.stream().anyMatch(row -> "won".equals(row.get("stage")) && Integer.valueOf(1).equals(row.get("count"))));
        assertTrue(stageStats.stream().anyMatch(row -> "proposal".equals(row.get("stage")) && Integer.valueOf(1).equals(row.get("count"))));
        List<Map<String, Object>> sourceStats = (List<Map<String, Object>>) stats.get("sourceStats");
        assertTrue(sourceStats.stream().anyMatch(row -> "官网".equals(row.get("source"))
                && Integer.valueOf(2).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("convertedLeadCount"))
                && Integer.valueOf(50).equals(row.get("conversionRate"))));
        assertTrue(sourceStats.stream().anyMatch(row -> "展会".equals(row.get("source"))
                && Integer.valueOf(1).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("convertedLeadCount"))
                && Integer.valueOf(100).equals(row.get("conversionRate"))));
    }

    /**
     * 验证普通成员读取转化统计时只看到本人负责范围。
     */
    @Test
    void shouldLimitBossDashboardConversionStatsForMemberRole() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Lead ownerLead = new Lead(301L, 88L, "主管线索", "官网", 20L);
        Lead memberLead = new Lead(302L, 88L, "成员线索", "官网", 21L);
        memberLead.markConverted(502L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownerLead, memberLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "主管客户", 20L, 301L, "陈总"),
                new Customer(502L, 88L, "成员客户", 21L, 302L, "王总")
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(901L, 88L, 501L, "主管商机", 20L, 100000, "proposal", LocalDate.now(), null),
                new Opportunity(902L, 88L, 502L, "成员商机", 21L, 200000, "proposal", LocalDate.now(), null)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider,
                leadMapperProvider, missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> stats = service.tenantBossDashboardConversionStats(88L, 21L, "member");

        assertEquals(1, stats.get("leadCount"));
        assertEquals(1, stats.get("convertedLeadCount"));
        assertEquals(1, stats.get("customerCount"));
        assertEquals(1, stats.get("opportunityCount"));
    }

    /**
     * 验证商机输单时会记录输单原因，为后续老板看板归因统计提供结构化字段。
     */
    @Test
    void shouldRecordLossReasonWhenOpportunityMarkedLost() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        OpportunityStageHistoryMapper stageHistoryMapper = mock(OpportunityStageHistoryMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "重点商机", 20L,
                100000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "opportunityStageHistoryMapper", stageHistoryMapper);

        Map<String, Object> result = service.updateTenantOpportunityStage(88L, 20L, "owner", 901L, map(
                "stage", "lost",
                "lossReason", "价格过高"
        ));

        assertEquals("lost", result.get("stage"));
        assertEquals("lost", result.get("status"));
        assertEquals("价格过高", result.get("lossReason"));
        assertEquals("价格过高", opportunity.getLossReason());
        verify(opportunityMapper).update(any(Opportunity.class), any(QueryWrapper.class));
        verify(opportunityMapper, never()).updateById(any(Opportunity.class));
    }

    /**
     * 验证专业版老板看板可按输单原因聚合数量和金额，并过滤其他租户数据。
     */
    @Test
    void shouldBuildProfessionalBossDashboardLossReasonStats() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Opportunity priceLost = new Opportunity(901L, 88L, 501L, "价格输单", 20L,
                100000, "lost", LocalDate.now(), null);
        priceLost.changeStage("lost", "lost", "价格过高");
        Opportunity competitorLost = new Opportunity(902L, 88L, 502L, "竞品输单", 21L,
                200000, "lost", LocalDate.now(), null);
        competitorLost.changeStage("lost", "lost", "选择竞品");
        Opportunity openOpportunity = new Opportunity(903L, 88L, 503L, "推进中商机", 20L,
                300000, "proposal", LocalDate.now(), null);
        Opportunity foreignTenantLost = new Opportunity(904L, 99L, 504L, "其他租户输单", 20L,
                400000, "lost", LocalDate.now(), null);
        foreignTenantLost.changeStage("lost", "lost", "价格过高");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                priceLost, competitorLost, openOpportunity, foreignTenantLost
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        List<Map<String, Object>> stats = service.tenantBossDashboardLossReasonStats(88L, 10L, "owner");

        assertEquals(2, stats.size());
        assertTrue(stats.stream().anyMatch(row -> "价格过高".equals(row.get("reason"))
                && Integer.valueOf(1).equals(row.get("lostCount"))
                && Long.valueOf(100000L).equals(row.get("amountCent"))));
        assertTrue(stats.stream().anyMatch(row -> "选择竞品".equals(row.get("reason"))
                && Integer.valueOf(1).equals(row.get("lostCount"))
                && Long.valueOf(200000L).equals(row.get("amountCent"))));
    }

    /**
     * 验证普通成员读取输单原因统计时只能看到本人负责的输单商机。
     */
    @Test
    void shouldLimitBossDashboardLossReasonStatsForMemberRole() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(601L, 88L, "professional", "payment"));
        when(planMapper.selectById("professional"))
                .thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        Opportunity ownerLost = new Opportunity(901L, 88L, 501L, "主管输单", 20L,
                100000, "lost", LocalDate.now(), null);
        ownerLost.changeStage("lost", "lost", "价格过高");
        Opportunity memberLost = new Opportunity(902L, 88L, 502L, "成员输单", 21L,
                200000, "lost", LocalDate.now(), null);
        memberLost.changeStage("lost", "lost", "选择竞品");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownerLost, memberLost));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        List<Map<String, Object>> stats = service.tenantBossDashboardLossReasonStats(88L, 21L, "member");

        assertEquals(1, stats.size());
        assertEquals("选择竞品", stats.get(0).get("reason"));
        assertEquals(1, stats.get(0).get("lostCount"));
        assertEquals(200000L, stats.get(0).get("amountCent"));
    }

    /**
     * 验证 mock 支付阶段自动关单只处理超过 30 分钟的待支付订单，不回退已支付订单或未过期订单。
     */
    @Test
    void shouldCloseOnlyExpiredPendingBillingOrders() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        LocalDateTime now = LocalDateTime.of(2026, 5, 22, 10, 0);
        Order expiredPending = new Order(901L, 88L, "SO-EXPIRED-PENDING", "professional", "renewal", "wechat", 29900);
        ReflectionTestUtils.setField(expiredPending, "createdAt", now.minusMinutes(31));
        Order freshPending = new Order(902L, 88L, "SO-FRESH-PENDING", "professional", "renewal", "wechat", 29900);
        ReflectionTestUtils.setField(freshPending, "createdAt", now.minusMinutes(10));
        Order paidOrder = new Order(903L, 88L, "SO-PAID-ORDER", "professional", "renewal", "wechat", 29900);
        ReflectionTestUtils.setField(paidOrder, "createdAt", now.minusMinutes(60));
        paidOrder.markPaid("wx-paid-order");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(expiredPending, freshPending, paidOrder));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, orderMapperProvider, missingProvider());

        Map<String, Object> result = service.closeExpiredPendingBillingOrders(now);

        assertEquals(3, result.get("checkedCount"));
        assertEquals(1, result.get("closedCount"));
        assertEquals(30, result.get("paymentExpireMinutes"));
        assertTrue(((List<?>) result.get("closedOrderNos")).contains("SO-EXPIRED-PENDING"));
        assertEquals("closed", expiredPending.getStatus());
        assertEquals("支付超时自动关单", expiredPending.getFailureReason());
        assertEquals("ignored", expiredPending.getHandlingStatus());
        assertEquals("pending", freshPending.getStatus());
        assertEquals("paid", paidOrder.getStatus());
        verify(orderMapper).updateById(expiredPending);
        verify(orderMapper, never()).updateById(freshPending);
        verify(orderMapper, never()).updateById(paidOrder);
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("order.auto_closed", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("SO-EXPIRED-PENDING"));
    }

    /**
     * 验证销售工作台长期未跟进客户使用租户级阈值，并把阈值返回给前端展示。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUseTenantCrmSettingForStaleCustomerThresholdInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantCrmSetting(701L, 88L, 45, 0L, 10L));
        Customer thirtyFiveDays = new Customer(901L, 88L, "三十五天客户", 10L, null, "陈总");
        Customer fiftyDays = new Customer(902L, 88L, "五十天客户", 10L, null, "李总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(thirtyFiveDays, fiftyDays));
        FollowTask thirtyFiveTask = new FollowTask(801L, 88L, 10L, "customer", 901L,
                "三十五天跟进", "已沟通", LocalDateTime.now().minusDays(35));
        thirtyFiveTask.complete(LocalDateTime.now().minusDays(35));
        FollowTask fiftyTask = new FollowTask(802L, 88L, 10L, "customer", 902L,
                "五十天跟进", "已沟通", LocalDateTime.now().minusDays(50));
        fiftyTask.complete(LocalDateTime.now().minusDays(50));
        when(followTaskMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(thirtyFiveTask))
                .thenReturn(Arrays.asList(fiftyTask));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "tenantCrmSettingMapper", settingMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        List<Map<String, Object>> staleCustomers = (List<Map<String, Object>>) result.get("staleCustomers");

        assertEquals(45, result.get("staleCustomerThresholdDays"));
        assertEquals(1, result.get("staleCustomerCount"));
        assertEquals(902L, staleCustomers.get(0).get("id"));
    }

    /**
     * 验证新增线索会标准化手机号和邮箱，便于后续按联系方式稳定去重。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNormalizeLeadPhoneAndEmailWhenCreatingLead() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.createTenantLead(88L, 10L, map(
                "name", "标准化线索",
                "source", "官网",
                "phone", " 138-0000-0001 ",
                "email", " Sales@Example.COM "
        ));

        assertEquals("13800000001", result.get("phone"));
        assertEquals("sales@example.com", result.get("email"));
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals("13800000001", leadCaptor.getValue().getPhone());
        assertEquals("sales@example.com", leadCaptor.getValue().getEmail());
    }

    /**
     * 验证线索导入摘要会按名称、手机号和邮箱返回重复冲突，帮助销售导入后直接清洗。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSummarizeLeadImportDuplicateContacts() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Lead existingPhone = new Lead(301L, 88L, "历史电话线索", "官网", 10L);
        existingPhone.updateContactInfo("13800000001", null);
        Lead existingEmail = new Lead(302L, 88L, "历史邮箱线索", "官网", 10L);
        existingEmail.updateContactInfo(null, "same@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(existingPhone, existingEmail));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), leadMapperProvider,
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());

        Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
                "content", "name,source,phone,email\n新电话线索,官网,138-0000-0001,\n新邮箱线索,官网,,SAME@EXAMPLE.COM\n"
        ));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> groups = (List<Map<String, Object>>) summary.get("duplicateGroups");
        List<Map<String, Object>> conflictGroups = (List<Map<String, Object>>) summary.get("conflictGroups");

        assertEquals(1, summary.get("duplicatePhoneCount"));
        assertEquals(1, summary.get("duplicateEmailCount"));
        assertEquals(groups, conflictGroups);
        assertTrue(hasImportDuplicateGroup(groups, "phone", "13800000001", 2, 1, 1));
        assertTrue(hasImportDuplicateGroup(groups, "email", "same@example.com", 2, 1, 1));
    }

    /**
     * 验证客户可维护优先级并在客户列表中返回，帮助销售区分重点客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPersistAndReturnCustomerPriority() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 10L, "owner"));
        when(userAccountMapper.selectById(10L))
                .thenReturn(new UserAccount(10L, "销售主管", "leader@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), customerMapperProvider, missingProvider(),
                userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.createTenantCustomer(88L, 10L, map(
                "name", "重点客户",
                "contactName", "陈总",
                "priority", "high"
        ));

        assertEquals("high", result.get("priority"));
        assertEquals("高优先级", result.get("priorityName"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        assertEquals("high", customerCaptor.getValue().getPriority());
    }

    /**
     * 验证销售工作台按租户月目标返回赢单达成率，目标值来自租户 CRM 设置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnSalesGoalAttainmentInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantCrmSetting(701L, 88L, 30, 1000000L, 10L));
        Opportunity won = new Opportunity(901L, 88L, 501L, "本月赢单", 10L,
                250000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "tenantCrmSettingMapper", settingMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        Map<String, Object> salesGoal = (Map<String, Object>) result.get("salesGoal");

        assertEquals(1000000L, salesGoal.get("monthlyGoalAmountCent"));
        assertEquals(250000L, salesGoal.get("monthWonAmountCent"));
        assertEquals(25, salesGoal.get("attainmentRate"));
        assertEquals(750000L, salesGoal.get("gapAmountCent"));
        assertEquals("behind", salesGoal.get("goalStatus"));
    }

    /**
     * 验证销售工作台返回重点客户摘要，帮助销售先处理高优先级和重点客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnPriorityCustomerSummaryInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        Customer vipCustomer = new Customer(901L, 88L, "重点客户", 10L, null, "陈总");
        vipCustomer.updatePriority("vip");
        Customer highCustomer = new Customer(902L, 88L, "高优客户", 10L, null, "李总");
        highCustomer.updatePriority("high");
        Customer otherOwner = new Customer(903L, 88L, "他人重点", 11L, null, "王总");
        otherOwner.updatePriority("vip");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(vipCustomer, highCustomer, otherOwner));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        Map<String, Object> summary = (Map<String, Object>) result.get("priorityCustomerSummary");
        List<Map<String, Object>> vipCustomers = (List<Map<String, Object>>) summary.get("vipCustomers");

        assertEquals(1, summary.get("vipCount"));
        assertEquals(1, summary.get("highCount"));
        assertEquals(2, summary.get("priorityCount"));
        assertEquals(901L, vipCustomers.get(0).get("id"));
    }

    /**
     * 验证重点客户视图只返回当前成员可见的高优先级和重点客户，并补充商机摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnPriorityCustomerViewWithOpportunitySummaryWithinOwnerScope() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        Customer vipCustomer = new Customer(901L, 88L, "重点客户", 10L, null, "陈总");
        vipCustomer.updatePriority("vip");
        Customer highCustomer = new Customer(902L, 88L, "高优客户", 10L, null, "李总");
        highCustomer.updatePriority("high");
        Customer normalCustomer = new Customer(903L, 88L, "普通客户", 10L, null, "王总");
        Customer otherOwner = new Customer(904L, 88L, "他人重点", 11L, null, "赵总");
        otherOwner.updatePriority("vip");
        when(customerMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(vipCustomer, highCustomer, normalCustomer, otherOwner));
        Opportunity openOpportunity = new Opportunity(801L, 88L, 901L, "重点续费", 10L,
                500000, "proposal", LocalDate.now().plusDays(3), null);
        Opportunity wonOpportunity = new Opportunity(802L, 88L, 901L, "历史赢单", 10L,
                200000, "won", LocalDate.now(), null);
        wonOpportunity.changeStage("won", "won");
        Opportunity highOpportunity = new Opportunity(803L, 88L, 902L, "高优报价", 10L,
                300000, "qualified", LocalDate.now().plusDays(6), null);
        Opportunity otherOwnerOpportunity = new Opportunity(804L, 88L, 904L, "他人商机", 11L,
                900000, "proposal", LocalDate.now().plusDays(2), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(openOpportunity, wonOpportunity, highOpportunity, otherOwnerOpportunity));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        List<Map<String, Object>> rows = service.tenantPriorityCustomers(88L, 10L, "member");

        assertEquals(2, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        assertEquals("重点客户", rows.get(0).get("priorityName"));
        assertEquals(100, rows.get(0).get("customerScore"));
        assertEquals("高价值", rows.get(0).get("customerScoreLevel"));
        assertEquals(1, rows.get(0).get("openOpportunityCount"));
        assertEquals(500000L, rows.get(0).get("openOpportunityAmountCent"));
        assertEquals(LocalDate.now().plusDays(3), rows.get(0).get("nearestExpectedCloseDate"));
        assertEquals(902L, rows.get(1).get("id"));
        assertEquals("重点关注", rows.get(1).get("customerScoreLevel"));
        assertEquals(1, rows.get(1).get("openOpportunityCount"));
    }

    /**
     * 验证重点客户批量生成跟进任务会跳过已有待办，并记录自动化执行结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateFollowTasksForPriorityCustomersWithoutDuplicatePendingTasks() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        Customer vipCustomer = new Customer(901L, 88L, "重点客户", 10L, null, "陈总");
        vipCustomer.updatePriority("vip");
        Customer highCustomer = new Customer(902L, 88L, "高优客户", 10L, null, "李总");
        highCustomer.updatePriority("high");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(vipCustomer, highCustomer));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L).thenReturn(1L);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);
        ReflectionTestUtils.setField(service, "automationExecutionLogMapper", executionLogMapper);

        Map<String, Object> result = service.createPriorityCustomerFollowTasks(88L, 10L, "member");

        assertEquals(1, result.get("createdCount"));
        assertEquals(1, result.get("skippedCount"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals("customer", taskCaptor.getValue().getSourceType());
        assertEquals(901L, taskCaptor.getValue().getSourceId());
        assertTrue(taskCaptor.getValue().getTitle().contains("重点客户"));
        assertTrue(taskCaptor.getValue().getContent().contains("客户评分=65"));
        assertTrue(taskCaptor.getValue().getContent().contains("重点关注"));
        ArgumentCaptor<AutomationExecutionLog> logCaptor = ArgumentCaptor.forClass(AutomationExecutionLog.class);
        verify(executionLogMapper).insert(logCaptor.capture());
        assertEquals("priority_customer_follow_task", logCaptor.getValue().getRuleCode());
    }

    /**
     * 验证租户侧可以按当前租户读取自动化执行日志，供工作台排查任务生成情况。
     */
    @Test
    void shouldReturnAutomationExecutionLogsForTenant() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        AutomationExecutionLogMapper executionLogMapper = mock(AutomationExecutionLogMapper.class);
        AutomationExecutionLog staleLog = new AutomationExecutionLog(701L, 88L, "stale_customer_follow_task",
                "长期未跟进客户跟进任务", "manual", "success", 2, 1, "长期未跟进阈值=30天",
                LocalDateTime.now().minusHours(1));
        AutomationExecutionLog priorityLog = new AutomationExecutionLog(702L, 88L, "priority_customer_follow_task",
                "重点客户跟进任务", "manual", "success", 1, 0, "重点客户=2",
                LocalDateTime.now());
        when(executionLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(priorityLog, staleLog));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "automationExecutionLogMapper", executionLogMapper);

        List<Map<String, Object>> rows = service.tenantAutomationExecutionLogs(88L, "priority_customer_follow_task");

        assertEquals(1, rows.size());
        assertEquals("priority_customer_follow_task", rows.get(0).get("ruleCode"));
        assertEquals("重点客户跟进任务", rows.get(0).get("ruleName"));
        assertEquals(1, rows.get(0).get("createdCount"));
        assertNotNull(rows.get(0).get("executedAt"));
    }

    /**
     * 验证商机未显式设置下次跟进时，会根据近期预计成交日期自动承接为商机待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateOpportunityFollowTaskWhenExpectedCloseDateIsNear() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(901L, 88L, "重点客户", 10L, null, "陈总"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(201L, 88L, 10L, "member"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "销售", "sales@example.com", "[REDACTED]"));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), tenantMemberMapperProvider, subscriptionMapperProvider, customerMapperProvider,
                missingProvider(), userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        service.createTenantOpportunity(88L, 10L, "member", map(
                "customerId", 901L,
                "name", "近期成交商机",
                "amountCent", 100000,
                "stage", "proposal",
                "expectedCloseDate", LocalDate.now().plusDays(2).toString()
        ));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals("opportunity", taskCaptor.getValue().getSourceType());
        assertTrue(taskCaptor.getValue().getContent().contains("预计成交日期"));
    }

    /**
     * 验证销售工作台按成员拆解月度目标，主管可以看到团队各成员缺口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnMemberSalesGoalBreakdownInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantCrmSetting(701L, 88L, 30, 1000000L, 10L));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "owner"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "主管", "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "销售", "sales@example.com", "[REDACTED]"));
        Opportunity won = new Opportunity(901L, 88L, 501L, "本月赢单", 10L,
                300000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), tenantMemberMapperProvider, subscriptionMapperProvider, missingProvider(),
                missingProvider(), userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "tenantCrmSettingMapper", settingMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "owner");
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("memberGoalBreakdown");

        assertEquals(2, rows.size());
        assertEquals(10L, rows.get(0).get("ownerUserId"));
        assertEquals(500000L, rows.get(0).get("monthlyGoalAmountCent"));
        assertEquals(300000L, rows.get(0).get("monthWonAmountCent"));
        assertEquals(200000L, rows.get(0).get("gapAmountCent"));
        assertEquals("behind", rows.get(0).get("goalStatus"));
        assertEquals(11L, rows.get(1).get("ownerUserId"));
        assertEquals(500000L, rows.get(1).get("monthlyGoalAmountCent"));
    }

    /**
     * 验证销售工作台优先使用成员个人目标，未配置成员继续使用租户月目标平均拆解兜底。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreferPersonalMemberSalesTargetInWorkbenchBreakdown() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantCrmSetting(701L, 88L, 30, 1000000L, 10L));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "owner"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "主管", "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "销售", "sales@example.com", "[REDACTED]"));
        when(targetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(301L, 88L, 10L, YearMonth.now().toString(), 800000L, 10L)
        ));
        Opportunity won = new Opportunity(901L, 88L, 501L, "本月赢单", 10L,
                400000, "won", LocalDate.now(), null);
        won.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(won));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), tenantMemberMapperProvider, subscriptionMapperProvider, missingProvider(),
                missingProvider(), userAccountMapperProvider, missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "tenantCrmSettingMapper", settingMapper);
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "owner");
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("memberGoalBreakdown");
        Map<String, Object> warningSummary = (Map<String, Object>) result.get("targetWarningSummary");

        assertEquals(800000L, rows.get(0).get("monthlyGoalAmountCent"));
        assertEquals(true, rows.get(0).get("personalTargetConfigured"));
        assertEquals(400000L, rows.get(0).get("gapAmountCent"));
        assertEquals(50, rows.get(0).get("attainmentRate"));
        assertEquals(500000L, rows.get(1).get("monthlyGoalAmountCent"));
        assertEquals(false, rows.get(1).get("personalTargetConfigured"));
        assertEquals(2, warningSummary.get("memberCount"));
        assertEquals(2, warningSummary.get("behindCount"));
        assertEquals(1, warningSummary.get("unconfiguredCount"));
        assertEquals("high", warningSummary.get("warningLevel"));
    }

    /**
     * 验证销售工作台返回 CRM 风险摘要，试用企业可以快速判断需要优先处理的销售问题。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnTrialCrmRiskSummaryInSalesWorkbench() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(601L, 88L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Customer staleCustomer = new Customer(901L, 88L, "沉默客户", 10L, null, null);
        staleCustomer.updatePriority("vip");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleCustomer));
        FollowTask staleTask = new FollowTask(801L, 88L, 10L, "customer", 901L,
                "沉默跟进", "已沟通", LocalDateTime.now().minusDays(35));
        staleTask.complete(LocalDateTime.now().minusDays(35));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(staleTask));
        Opportunity overdue = new Opportunity(902L, 88L, 901L, "逾期商机", 10L,
                300000, "proposal", LocalDate.now().minusDays(1), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(overdue));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, planMapperProvider,
                missingProvider(), missingProvider(), subscriptionMapperProvider, customerMapperProvider, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "opportunityMapper", opportunityMapper);
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        Map<String, Object> result = service.tenantSalesWorkbench(88L, 10L, "member");
        Map<String, Object> riskSummary = (Map<String, Object>) result.get("crmRiskSummary");

        assertEquals(1, riskSummary.get("staleCustomerCount"));
        assertEquals(1, riskSummary.get("noContactCustomerCount"));
        assertEquals(1, riskSummary.get("overdueExpectedOpportunityCount"));
        assertEquals(1, riskSummary.get("highScoreCustomerCount"));
        assertEquals(100, riskSummary.get("averageCustomerScore"));
        assertEquals("high", riskSummary.get("riskLevel"));
    }

    /**
     * 验证主管只能为当前租户 active 成员保存月度成交目标，租户编号由服务端登录态写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveMemberSalesTargetForCurrentTenantActiveMember() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "owner"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(targetMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        List<Map<String, Object>> rows = service.saveTenantMemberSalesTargets(88L, 10L, "owner", "2026-05",
                Arrays.asList(map("ownerUserId", 11L, "targetAmountCent", 900000L)));

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals(11L, rows.get(0).get("ownerUserId"));
        assertEquals("2026-05", rows.get(0).get("targetMonth"));
        assertEquals(900000L, rows.get(0).get("targetAmountCent"));
        ArgumentCaptor<MemberSalesTarget> targetCaptor = ArgumentCaptor.forClass(MemberSalesTarget.class);
        verify(targetMapper).insert(targetCaptor.capture());
        assertEquals(88L, targetCaptor.getValue().getTenantId());
        assertEquals(11L, targetCaptor.getValue().getOwnerUserId());
        assertEquals("2026-05", targetCaptor.getValue().getTargetMonth());
        assertEquals(900000L, targetCaptor.getValue().getTargetAmountCent());
        assertEquals(10L, targetCaptor.getValue().getUpdatedBy());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("member_sales_target.updated", auditCaptor.getValue().getAction());
    }

    /**
     * 验证普通成员查询个人销售目标时，成员目标读取条件必须同时包含租户、成员和月份。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryMemberSalesTargetWithinTenantOwnerAndMonth() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "member"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(targetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(301L, 88L, 10L, "2026-05", 700000L, 10L),
                new MemberSalesTarget(302L, 99L, 10L, "2026-05", 990000L, 10L)
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        List<Map<String, Object>> rows = service.tenantMemberSalesTargets(88L, 10L, "member", "2026-05");

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals(10L, rows.get(0).get("ownerUserId"));
        assertEquals(700000L, rows.get(0).get("targetAmountCent"));
        ArgumentCaptor<QueryWrapper> targetQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(targetMapper).selectList(targetQueryCaptor.capture());
        String sqlSegment = targetQueryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("target_month"));
        assertTrue(targetQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(targetQueryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        assertTrue(targetQueryCaptor.getValue().getParamNameValuePairs().containsValue("2026-05"));
    }

    /**
     * 验证更新已存在成员销售目标时必须使用租户、成员和月份条件，禁止只按主键更新。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateMemberSalesTargetWithinTenantOwnerAndMonth() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "owner"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(targetMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new MemberSalesTarget(301L, 88L, 11L, "2026-05", 500000L, 10L));
        when(targetMapper.update(any(MemberSalesTarget.class), any(QueryWrapper.class))).thenReturn(1);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        List<Map<String, Object>> rows = service.saveTenantMemberSalesTargets(88L, 10L, "owner", "2026-05",
                Arrays.asList(map("ownerUserId", 11L, "targetAmountCent", 900000L)));

        assertEquals(1, rows.size());
        assertEquals(900000L, rows.get(0).get("targetAmountCent"));
        ArgumentCaptor<QueryWrapper> updateQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(targetMapper).update(any(MemberSalesTarget.class), updateQueryCaptor.capture());
        String sqlSegment = updateQueryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("target_month"));
        assertTrue(updateQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(updateQueryCaptor.getValue().getParamNameValuePairs().containsValue(11L));
        assertTrue(updateQueryCaptor.getValue().getParamNameValuePairs().containsValue("2026-05"));
        verify(targetMapper, never()).updateById(any(MemberSalesTarget.class));
    }

    /**
     * 验证普通成员不能为他人配置目标，避免绕过前端入口扩大团队管理权限。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMemberSavingOtherMemberSalesTarget() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "member"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), tenantMemberMapperProvider, missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> service.saveTenantMemberSalesTargets(88L, 10L, "member", "2026-05",
                        Arrays.asList(map("ownerUserId", 11L, "targetAmountCent", 900000L))));

        assertEquals("普通成员只能配置自己的销售目标", thrown.getMessage());
        verify(targetMapper, never()).insert(any(MemberSalesTarget.class));
    }

    /**
     * 验证跟进任务会返回服务端优先级并按优先级排序，帮助销售先处理逾期和高价值客户任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnFollowTasksWithPriorityAndSortedByPriority() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        FollowTask normalTask = new FollowTask(801L, 88L, 10L, "manual", null,
                "整理客户资料", "普通任务", LocalDateTime.now().plusDays(2));
        FollowTask highScoreTask = new FollowTask(802L, 88L, 10L, "customer", 901L,
                "跟进重点客户", "客户评分 92，重点客户", LocalDateTime.now().plusDays(1));
        FollowTask overdueTask = new FollowTask(803L, 88L, 10L, "manual", null,
                "补跟进逾期客户", "逾期任务", LocalDateTime.now().minusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(normalTask, highScoreTask, overdueTask));
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "followTaskMapper", followTaskMapper);

        List<Map<String, Object>> rows = service.tenantFollowTasks(88L, 10L, "member", "pending", null);

        assertEquals(803L, rows.get(0).get("id"));
        assertEquals("urgent", rows.get(0).get("priorityLevel"));
        assertEquals("最高", rows.get(0).get("priorityName"));
        assertTrue(((List<String>) rows.get(0).get("priorityReasons")).contains("任务已逾期"));
        assertEquals(802L, rows.get(1).get("id"));
        assertEquals("high", rows.get(1).get("priorityLevel"));
        assertTrue(((List<String>) rows.get(1).get("priorityReasons")).contains("高评分或重点客户"));
        assertEquals(801L, rows.get(2).get("id"));
        assertEquals("normal", rows.get(2).get("priorityLevel"));
    }

    /**
     * 验证租户提醒规则配置可以真实保存，任务临近截止和预计成交临近口径都由服务端租户上下文写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveTenantReminderRuleSettings() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SaasConsoleQueryService service = new SaasConsoleQueryService(securityUsers, missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider, missingProvider(), missingProvider());
        ReflectionTestUtils.setField(service, "tenantCrmSettingMapper", settingMapper);

        Map<String, Object> row = service.updateTenantCrmSettings(88L, 10L, map(
                "staleCustomerDays", 45,
                "monthlySalesGoalCent", 1000000L,
                "dueSoonTaskHours", 36,
                "opportunityCloseReminderDays", 10,
                "customerPriorityScoreWeight", 60,
                "customerUnfollowedScoreWeight", 25,
                "customerOpportunityScoreWeight", 15
        ));

        assertEquals(45, row.get("staleCustomerDays"));
        assertEquals(1000000L, row.get("monthlySalesGoalCent"));
        assertEquals(36, row.get("dueSoonTaskHours"));
        assertEquals(10, row.get("opportunityCloseReminderDays"));
        assertEquals(60, row.get("customerPriorityScoreWeight"));
        assertEquals(25, row.get("customerUnfollowedScoreWeight"));
        assertEquals(15, row.get("customerOpportunityScoreWeight"));
        ArgumentCaptor<TenantCrmSetting> settingCaptor = ArgumentCaptor.forClass(TenantCrmSetting.class);
        verify(settingMapper).insert(settingCaptor.capture());
        assertEquals(88L, settingCaptor.getValue().getTenantId());
        assertEquals(60, settingCaptor.getValue().getCustomerPriorityScoreWeight());
        assertEquals(25, settingCaptor.getValue().getCustomerUnfollowedScoreWeight());
        assertEquals(15, settingCaptor.getValue().getCustomerOpportunityScoreWeight());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    private boolean hasImportDuplicateGroup(List<Map<String, Object>> groups, String duplicateKey,
                                            int count, int existingCount, int importedCount) {
        for (Map<String, Object> group : groups) {
            if (duplicateKey.equals(group.get("duplicateKey"))
                    && Integer.valueOf(count).equals(group.get("count"))
                    && Integer.valueOf(existingCount).equals(group.get("existingCount"))
                    && Integer.valueOf(importedCount).equals(group.get("importedCount"))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasImportDuplicateGroup(List<Map<String, Object>> groups, String duplicateType,
                                            String duplicateKey, int count, int existingCount, int importedCount) {
        for (Map<String, Object> group : groups) {
            if (duplicateType.equals(group.get("duplicateType"))
                    && duplicateKey.equals(group.get("duplicateKey"))
                    && Integer.valueOf(count).equals(group.get("count"))
                    && Integer.valueOf(existingCount).equals(group.get("existingCount"))
                    && Integer.valueOf(importedCount).equals(group.get("importedCount"))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasImportConflictGroup(List<Map<String, Object>> groups, String duplicateKey,
                                           String conflictLevel, String suggestedAction) {
        for (Map<String, Object> group : groups) {
            if (duplicateKey.equals(group.get("duplicateKey"))
                    && conflictLevel.equals(group.get("conflictLevel"))
                    && suggestedAction.equals(group.get("suggestedAction"))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasDuplicateLeadGroup(List<Map<String, Object>> groups, String duplicateType,
                                          String duplicateKey, List<Long> leadIds) {
        for (Map<String, Object> group : groups) {
            if (duplicateType.equals(group.get("duplicateType"))
                    && duplicateKey.equals(group.get("duplicateKey"))
                    && leadIds.equals(group.get("leadIds"))) {
                return true;
            }
        }
        return false;
    }
}
