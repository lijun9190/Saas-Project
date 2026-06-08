package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionStatusHistoryMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.billing.model.SubscriptionStatusHistory;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 正式商用订阅服务测试，验证订阅模型、状态历史和内部商用边界。
 */
class CommercialSubscriptionServiceTest {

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
