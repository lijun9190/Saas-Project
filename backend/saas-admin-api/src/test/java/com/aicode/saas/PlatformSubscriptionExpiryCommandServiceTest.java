package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.PlatformSubscriptionExpiryCommandService;
import com.aicode.saas.service.SubscriptionExpiryJobMonitor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台订阅到期命令服务测试，验证提醒记录和过期降级从控制台巨型服务中独立出来。
 */
class PlatformSubscriptionExpiryCommandServiceTest {

    /**
     * 验证单租户提醒记录会校验租户存在，并写入可追踪的平台审计。
     */
    @Test
    void shouldRecordSubscriptionExpiryReminderAuditFromDedicatedService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PlatformSubscriptionExpiryCommandService service = new PlatformSubscriptionExpiryCommandService(
                provider(tenantMapper), provider(auditLogMapper), missingProvider(), (SubscriptionExpiryJobMonitor) null);

        Map<String, Object> result = service.recordSubscriptionExpiryReminder(2L, 88L, map(
                "remindChannel", "phone",
                "note", "已电话提醒续费"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("真实企业", result.get("tenantName"));
        assertEquals("phone", result.get("remindChannel"));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("subscription.expiry_reminded", auditLog.getAction());
        assertEquals("订阅到期提醒 tenantId=88，tenantName=真实企业，channel=phone，note=已电话提醒续费",
                auditLog.getDetail());
    }

    /**
     * 验证批量提醒会去重并逐租户写审计，避免一个汇总日志掩盖具体处置对象。
     */
    @Test
    void shouldRecordBatchReminderAuditPerTenantFromDedicatedService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "续费企业"));
        PlatformSubscriptionExpiryCommandService service = new PlatformSubscriptionExpiryCommandService(
                provider(tenantMapper), provider(auditLogMapper), missingProvider(), (SubscriptionExpiryJobMonitor) null);

        Map<String, Object> result = service.recordSubscriptionExpiryBatchReminder(2L, map(
                "tenantIds", Arrays.asList(88L, 89L, 88L),
                "remindChannel", "wechat",
                "note", "统一发送续费提醒"
        ));

        assertEquals(Arrays.asList(88L, 89L), result.get("tenantIds"));
        assertEquals(2, result.get("count"));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.times(2)).insert(auditLogCaptor.capture());
        List<AuditLog> auditLogs = auditLogCaptor.getAllValues();
        assertEquals("订阅到期批量提醒 tenantId=88，tenantName=真实企业，channel=wechat，note=统一发送续费提醒",
                auditLogs.get(0).getDetail());
        assertEquals("订阅到期批量提醒 tenantId=89，tenantName=续费企业，channel=wechat，note=统一发送续费提醒",
                auditLogs.get(1).getDetail());
    }

    /**
     * 验证平台手动触发过期降级复用调度观测组件，并只返回批处理统计。
     */
    @Test
    void shouldDowngradeExpiredSubscriptionsWithMonitorAndAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        SubscriptionExpiryJobMonitor monitor = new SubscriptionExpiryJobMonitor();
        when(entitlementService.downgradeExpiredSubscriptionsWithSummary()).thenReturn(
                new PlanEntitlementService.SubscriptionDowngradeSummary(3, 2, 1, 1, 0));
        PlatformSubscriptionExpiryCommandService service = new PlatformSubscriptionExpiryCommandService(
                missingProvider(), provider(auditLogMapper), provider(entitlementService), monitor);

        Map<String, Object> result = service.downgradeExpiredSubscriptionsForPlatform(2L);

        assertEquals(3, result.get("candidateCount"));
        assertEquals(2, result.get("processedCount"));
        assertEquals(1, result.get("downgradedCount"));
        assertEquals(1, result.get("repairedCount"));
        assertEquals(0, result.get("skippedCount"));
        assertEquals("SUCCESS", monitor.getLastRun().getStatus());
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("subscription.expired_downgrade_triggered", auditLogCaptor.getValue().getAction());
    }

    /**
     * 构造测试用参数 Map，保持测试输入和控制器 JSON 结构一致。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 返回包含指定依赖的 ObjectProvider，模拟 Spring 可选注入。
     */
    private <T> ObjectProvider<T> provider(T value) {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return value;
            }

            @Override
            public T getIfAvailable() {
                return value;
            }

            @Override
            public T getIfUnique() {
                return value;
            }

            @Override
            public T getObject() {
                return value;
            }
        };
    }

    /**
     * 返回不可用的 Mapper Provider，模拟当前测试不关心的可选依赖。
     */
    private <T> ObjectProvider<T> missingProvider() {
        return provider(null);
    }
}
