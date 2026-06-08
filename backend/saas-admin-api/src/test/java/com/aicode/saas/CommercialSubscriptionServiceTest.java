package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionStatusHistoryMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.billing.model.SubscriptionStatusHistory;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantAcceptanceStateMapper;
import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceState;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.CommercialSubscriptionService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 正式商用订阅服务测试，验证订阅模型、状态历史和内部商用边界。
 */
class CommercialSubscriptionServiceTest {

    /**
     * 验证平台可查看到期提醒待处理列表，列表包含到期状态、剩余天数和暂停只读策略。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildExpiryReminderWorklistWithAccessPolicy() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        LocalDateTime now = LocalDateTime.now();
        Subscription expiringSoon = new Subscription(21L, 88L, "growth", "formal",
                now.minusDays(20), now.plusDays(5), false, now.plusDays(2), "即将到期", "pilot_conversion");
        Subscription expired = new Subscription(22L, 89L, "growth", "formal",
                now.minusDays(40), now.minusDays(1), false, now.minusDays(7), "已经到期", "pilot_conversion");
        Subscription suspended = new Subscription(23L, 90L, "growth", "suspended",
                now.minusDays(10), now.plusDays(20), false, now.plusDays(10), "暂停服务", "platform_manual");
        Subscription healthy = new Subscription(24L, 91L, "growth", "formal",
                now.minusDays(5), now.plusDays(40), false, now.plusDays(30), "正常订阅", "platform_manual");
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                healthy, expiringSoon, expired, suspended
        ));
        CommercialSubscriptionService service = service(tenantMapper, mock(PlanMapper.class), subscriptionMapper,
                mock(SubscriptionStatusHistoryMapper.class), mock(AuditLogMapper.class), rbacPermissionService);

        List<Map<String, Object>> rows = service.subscriptionExpiryWorklist("platform", "platform_operator");

        assertEquals(3, rows.size());
        Map<String, Map<String, Object>> indexed = indexRows(rows, "tenantId");
        assertEquals("expiring_soon", indexed.get("88").get("expiryStatus"));
        assertEquals("expired", indexed.get("89").get("expiryStatus"));
        assertEquals("suspended", indexed.get("90").get("subscriptionStatus"));
        assertEquals("login_allowed_readonly", indexed.get("90").get("accessPolicy"));
        assertFalse(indexed.containsKey("91"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证暂停订阅必须填写原因并写入高风险审计，返回明确的登录和只读访问策略。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPauseSubscriptionWithReasonAuditAndReadOnlyPolicy() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        Subscription subscription = new Subscription(31L, 88L, "growth", "formal",
                LocalDateTime.now().minusDays(10), LocalDateTime.now().plusDays(20),
                false, LocalDateTime.now().plusDays(10), "正式订阅", "pilot_conversion");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        CommercialSubscriptionService service = service(tenantMapper, mock(PlanMapper.class), subscriptionMapper,
                historyMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.changeSubscriptionStatus(7L, "platform", "platform_operator", 88L, map(
                "status", "suspended",
                "reason", "客户申请暂停，只保留只读访问"
        ));

        assertEquals("suspended", row.get("status"));
        assertEquals("login_allowed_readonly", row.get("accessPolicy"));
        verify(subscriptionMapper).updateById(subscription);
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("high", auditCaptor.getValue().getRiskLevel());
        assertTrue(auditCaptor.getValue().getDetail().contains("noExternalNotification=true"));

        assertThrows(IllegalArgumentException.class,
                () -> service.changeSubscriptionStatus(7L, "platform", "platform_operator", 88L, map(
                        "status", "canceled",
                        "reason", "  "
                )));
    }

    /**
     * 验证试点验收通过且无阻塞问题的租户可转正式，并写入订阅、状态历史、平台审计和租户运营历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldConvertAcceptedPilotTenantToFormalSubscriptionWithLifecycleHistory() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PilotTenantAcceptanceStateMapper acceptanceStateMapper = mock(PilotTenantAcceptanceStateMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        Tenant tenant = new Tenant(88L, "星河科技");
        Subscription subscription = new Subscription(9L, 88L, "trial", "trialing",
                LocalDateTime.of(2026, 6, 1, 0, 0),
                LocalDateTime.of(2026, 6, 30, 23, 59),
                true, LocalDateTime.of(2026, 6, 25, 9, 0), "试点订阅", "pilot_trial");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        when(planMapper.selectById("growth")).thenReturn(new Plan("growth", "增长版", 19900,
                50, 3000, true, true));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(acceptanceStateMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new PilotTenantAcceptanceState(1L, 88L, "accepted", 9L,
                        LocalDateTime.of(2026, 6, 20, 10, 0), "验收通过", "准许转正式", 7L));
        when(issueMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(auditLogMapper.selectOne(any(QueryWrapper.class))).thenReturn(lifecycleAudit(88L, "trial"));
        CommercialSubscriptionService service = formalConvertService(tenantMapper, planMapper, subscriptionMapper,
                historyMapper, auditLogMapper, acceptanceStateMapper, issueMapper, rbacPermissionService);

        Map<String, Object> row = service.convertPilotToFormal(7L, "platform", "platform_operator", 88L, map(
                "planCode", "growth",
                "startedAt", "2026-07-01T00:00:00",
                "endedAt", "2027-06-30T23:59:59",
                "renewalReminderAt", "2027-06-01T09:00:00",
                "remark", "验收后转正式，商务已确认",
                "reason", "试点验收通过转正式"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("growth", row.get("planCode"));
        assertEquals("formal", row.get("status"));
        assertEquals(false, row.get("trial"));
        assertEquals("trialing", row.get("previousStatus"));
        assertEquals("验收后转正式，商务已确认", row.get("remark"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
        verify(subscriptionMapper).updateById(subscription);

        ArgumentCaptor<SubscriptionStatusHistory> historyCaptor =
                ArgumentCaptor.forClass(SubscriptionStatusHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("trialing", historyCaptor.getValue().getFromStatus());
        assertEquals("formal", historyCaptor.getValue().getToStatus());
        assertEquals("试点验收通过转正式", historyCaptor.getValue().getReason());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, times(2)).insert(auditCaptor.capture());
        List<AuditLog> audits = auditCaptor.getAllValues();
        assertTrue(audits.stream().anyMatch(audit -> "commercial_subscription.converted_formal"
                .equals(audit.getAction()) && audit.getDetail().contains("noExternalCharge=true")));
        assertTrue(audits.stream().anyMatch(audit -> "tenant.lifecycle_status_changed".equals(audit.getAction())
                && audit.getDetail().contains("toStatus=formal")));
        assertFalse(String.valueOf(audits).contains("paymentChannel"));
        assertFalse(String.valueOf(audits).contains("invoiceNo"));
    }

    /**
     * 验证存在未关闭阻塞问题时不能试用转正式，避免绕过试点验收门禁。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectFormalConversionWhenBlockingPilotIssuesExist() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PilotTenantAcceptanceStateMapper acceptanceStateMapper = mock(PilotTenantAcceptanceStateMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(acceptanceStateMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new PilotTenantAcceptanceState(1L, 88L, "accepted", 9L,
                        LocalDateTime.of(2026, 6, 20, 10, 0), "验收通过", "仍有阻塞", 7L));
        when(issueMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        CommercialSubscriptionService service = formalConvertService(tenantMapper, planMapper, subscriptionMapper,
                historyMapper, auditLogMapper, acceptanceStateMapper, issueMapper, rbacPermissionService);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.convertPilotToFormal(7L, "platform", "platform_operator", 88L, map(
                        "planCode", "growth",
                        "startedAt", "2026-07-01T00:00:00",
                        "endedAt", "2027-06-30T23:59:59",
                        "remark", "错误转正式",
                        "reason", "存在阻塞仍尝试转正式"
                )));

        assertEquals("存在未关闭阻塞问题，不能转正式", exception.getMessage());
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
        verify(historyMapper, never()).insert(any(SubscriptionStatusHistory.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证验收通过但缺少明确结论时不能转正式，避免只看状态枚举而忽略验收结论。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectFormalConversionWhenAcceptanceConclusionIsMissing() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PilotTenantAcceptanceStateMapper acceptanceStateMapper = mock(PilotTenantAcceptanceStateMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(acceptanceStateMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new PilotTenantAcceptanceState(1L, 88L, "accepted", 9L,
                        LocalDateTime.of(2026, 6, 20, 10, 0), "  ", "缺少验收结论", 7L));
        when(issueMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(planMapper.selectById("growth")).thenReturn(new Plan("growth", "增长版", 19900,
                50, 3000, true, true));
        CommercialSubscriptionService service = formalConvertService(tenantMapper, planMapper, subscriptionMapper,
                historyMapper, auditLogMapper, acceptanceStateMapper, issueMapper, mock(RbacPermissionService.class));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.convertPilotToFormal(7L, "platform", "platform_operator", 88L, map(
                        "planCode", "growth",
                        "startedAt", "2026-07-01T00:00:00",
                        "endedAt", "2027-06-30T23:59:59",
                        "remark", "错误转正式",
                        "reason", "验收结论缺失"
                )));

        assertEquals("试点验收结论不能为空，不能转正式", exception.getMessage());
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
        verify(historyMapper, never()).insert(any(SubscriptionStatusHistory.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证租户当前账号状态非启用时不能转正式，避免把停用租户误升级为正式订阅。
     */
    @Test
    void shouldRejectFormalConversionWhenTenantIsNotActive() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotTenantAcceptanceStateMapper acceptanceStateMapper = mock(PilotTenantAcceptanceStateMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        Tenant tenant = new Tenant(88L, "星河科技");
        tenant.changeStatus("disabled", "客户暂停使用");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        CommercialSubscriptionService service = formalConvertService(tenantMapper, mock(PlanMapper.class),
                mock(SubscriptionMapper.class), mock(SubscriptionStatusHistoryMapper.class),
                mock(AuditLogMapper.class), acceptanceStateMapper, issueMapper, mock(RbacPermissionService.class));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.convertPilotToFormal(7L, "platform", "platform_operator", 88L, map(
                        "planCode", "growth",
                        "startedAt", "2026-07-01T00:00:00",
                        "endedAt", "2027-06-30T23:59:59",
                        "remark", "错误转正式",
                        "reason", "停用租户误转正式"
                )));

        assertEquals("租户状态不是启用，不能转正式", exception.getMessage());
        verify(acceptanceStateMapper, never()).selectOne(any(QueryWrapper.class));
        verify(issueMapper, never()).selectCount(any(QueryWrapper.class));
    }

    /**
     * 验证平台可创建正式商用订阅，并记录初始状态历史和平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCommercialSubscriptionWithInitialHistoryAndAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(planMapper.selectById("growth")).thenReturn(new Plan("growth", "增长版", 19900,
                50, 3000, true, true));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        CommercialSubscriptionService service = service(tenantMapper, planMapper, subscriptionMapper,
                historyMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.createSubscription(7L, "platform", "platform_operator", map(
                "tenantId", 88L,
                "planCode", "growth",
                "status", "trialing",
                "startedAt", "2026-06-01T00:00:00",
                "endedAt", "2026-07-01T00:00:00",
                "trial", true,
                "renewalReminderAt", "2026-06-25T09:00:00",
                "remark", "试用订阅",
                "reason", "创建正式商用试用订阅"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("growth", row.get("planCode"));
        assertEquals("trialing", row.get("status"));
        assertEquals(true, row.get("trial"));
        assertEquals("试用订阅", row.get("remark"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<Subscription> subscriptionCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionMapper).insert(subscriptionCaptor.capture());
        Subscription subscription = subscriptionCaptor.getValue();
        assertEquals(88L, subscription.getTenantId());
        assertEquals("growth", subscription.getPlanCode());
        assertEquals("trialing", subscription.getStatus());
        assertEquals(LocalDateTime.of(2026, 6, 1, 0, 0), subscription.getStartedAt());
        assertEquals(LocalDateTime.of(2026, 7, 1, 0, 0), subscription.getEndedAt());
        assertEquals(true, subscription.isTrial());
        assertEquals(LocalDateTime.of(2026, 6, 25, 9, 0), subscription.getRenewalReminderAt());

        ArgumentCaptor<SubscriptionStatusHistory> historyCaptor =
                ArgumentCaptor.forClass(SubscriptionStatusHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals(88L, historyCaptor.getValue().getTenantId());
        assertEquals(null, historyCaptor.getValue().getFromStatus());
        assertEquals("trialing", historyCaptor.getValue().getToStatus());
        assertEquals("创建正式商用试用订阅", historyCaptor.getValue().getReason());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog audit = auditCaptor.getValue();
        assertEquals("commercial_subscription.created", audit.getAction());
        assertEquals("commercial_subscription", audit.getObjectType());
        assertTrue(audit.getDetail().contains("internalOnly=true"));
        assertTrue(audit.getDetail().contains("noExternalCharge=true"));
        assertFalse(audit.getDetail().contains("Token"));
        assertFalse(audit.getDetail().contains("密码"));
    }

    /**
     * 验证订阅状态变更会更新当前订阅，并保留 from/to、操作者、原因和时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldChangeSubscriptionStatusAndRecordHistory() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        Subscription subscription = new Subscription(9L, 88L, "growth", "trialing",
                LocalDateTime.of(2026, 6, 1, 0, 0),
                LocalDateTime.of(2026, 7, 1, 0, 0),
                true, LocalDateTime.of(2026, 6, 25, 9, 0), "试用订阅", "platform_manual");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        CommercialSubscriptionService service = service(tenantMapper, planMapper, subscriptionMapper,
                historyMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.changeSubscriptionStatus(7L, "platform", "platform_operator", 88L, map(
                "status", "formal",
                "reason", "试用验收通过"
        ));

        assertEquals("trialing", row.get("previousStatus"));
        assertEquals("formal", row.get("status"));
        verify(subscriptionMapper).updateById(subscription);
        ArgumentCaptor<SubscriptionStatusHistory> historyCaptor =
                ArgumentCaptor.forClass(SubscriptionStatusHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals(9L, historyCaptor.getValue().getSubscriptionId());
        assertEquals("trialing", historyCaptor.getValue().getFromStatus());
        assertEquals("formal", historyCaptor.getValue().getToStatus());
        assertEquals(7L, historyCaptor.getValue().getActorUserId());
        assertEquals("试用验收通过", historyCaptor.getValue().getReason());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证平台可查询订阅状态历史，历史行只包含内部运营字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnSubscriptionStatusHistoryRows() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SubscriptionStatusHistory(1L, 9L, 88L, "trialing", "formal", 7L,
                        "试用验收通过", LocalDateTime.of(2026, 6, 20, 10, 0)),
                new SubscriptionStatusHistory(2L, 9L, 88L, "formal", "suspended", 8L,
                        "客户申请暂停", LocalDateTime.of(2026, 7, 1, 10, 0))
        ));
        CommercialSubscriptionService service = service(tenantMapper, mock(PlanMapper.class), subscriptionMapper,
                historyMapper, mock(AuditLogMapper.class), rbacPermissionService);

        List<Map<String, Object>> rows = service.subscriptionStatusHistory("platform", "platform_operator", 88L);

        assertEquals(2, rows.size());
        assertEquals("trialing", rows.get(0).get("fromStatus"));
        assertEquals("formal", rows.get(0).get("toStatus"));
        assertEquals("试用验收通过", rows.get(0).get("reason"));
        assertFalse(rows.get(0).containsKey("paymentChannel"));
        assertFalse(rows.get(0).containsKey("invoiceNo"));
    }

    /**
     * 验证租户侧不能维护订阅，且外部收费或通知字段会被拒绝。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantMutationAndExternalCommercialFields() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        SubscriptionStatusHistoryMapper historyMapper = mock(SubscriptionStatusHistoryMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        CommercialSubscriptionService service = service(tenantMapper, mock(PlanMapper.class), subscriptionMapper,
                historyMapper, mock(AuditLogMapper.class), rbacPermissionService);

        AccessDeniedException denied = assertThrows(AccessDeniedException.class,
                () -> service.createSubscription(7L, "tenant", "owner", map(
                        "tenantId", 88L,
                        "planCode", "growth",
                        "status", "formal",
                        "reason", "租户自助开通"
                )));
        assertEquals("订阅只能由平台维护，租户只读", denied.getMessage());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
        verify(subscriptionMapper, never()).insert(any(Subscription.class));

        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createSubscription(7L, "platform", "platform_operator", map(
                        "tenantId", 88L,
                        "planCode", "growth",
                        "status", "formal",
                        "reason", "错误接入外部字段",
                        "paymentChannel", "external",
                        "invoiceNo", "INV-001",
                        "notifyTenant", true
                )));
        assertEquals("订阅状态不触发真实扣费或外部通知", exception.getMessage());
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
        verify(historyMapper, never()).insert(any(SubscriptionStatusHistory.class));
    }

    /**
     * 创建订阅服务测试实例，统一注入可控 Mapper 和平台权限服务。
     */
    private CommercialSubscriptionService service(TenantMapper tenantMapper,
                                                  PlanMapper planMapper,
                                                  SubscriptionMapper subscriptionMapper,
                                                  SubscriptionStatusHistoryMapper historyMapper,
                                                  AuditLogMapper auditLogMapper,
                                                  RbacPermissionService rbacPermissionService) {
        return new CommercialSubscriptionService(provider(tenantMapper), provider(planMapper),
                provider(subscriptionMapper), provider(historyMapper), provider(auditLogMapper),
                rbacPermissionService);
    }

    /**
     * 创建试用转正式测试实例，额外注入试点验收状态和阻塞问题依赖。
     */
    private CommercialSubscriptionService formalConvertService(TenantMapper tenantMapper,
                                                               PlanMapper planMapper,
                                                               SubscriptionMapper subscriptionMapper,
                                                               SubscriptionStatusHistoryMapper historyMapper,
                                                               AuditLogMapper auditLogMapper,
                                                               PilotTenantAcceptanceStateMapper acceptanceStateMapper,
                                                               PilotIssueMapper issueMapper,
                                                               RbacPermissionService rbacPermissionService) {
        return new CommercialSubscriptionService(provider(tenantMapper), provider(planMapper),
                provider(subscriptionMapper), provider(historyMapper), provider(auditLogMapper),
                provider(acceptanceStateMapper), provider(issueMapper), rbacPermissionService);
    }

    /**
     * 构造最近生命周期审计记录，详情格式与生命周期服务保持一致。
     */
    private AuditLog lifecycleAudit(Long tenantId, String toStatus) {
        AuditLog audit = new AuditLog(null, tenantId, 1L, "tenant.lifecycle_status_changed",
                "statusDomain=tenant_lifecycle，tenantId=" + tenantId
                        + "，fromStatus=unassigned"
                        + "，toStatus=" + toStatus
                        + "，reason=上一状态"
                        + "，internalOnly=true");
        audit.markObject("tenant_lifecycle", tenantId, "normal");
        return audit;
    }

    /**
     * 按指定字段索引响应行，便于断言平台待处理列表是否包含目标租户。
     */
    private Map<String, Map<String, Object>> indexRows(List<Map<String, Object>> rows, String key) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            result.put(String.valueOf(row.get(key)), row);
        }
        return result;
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(bean);
        return provider;
    }

    /**
     * 构造测试请求 Map，保持用例聚焦订阅字段语义。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
