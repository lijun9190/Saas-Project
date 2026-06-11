package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.service.PlatformProductionHealthService;
import com.aicode.saas.service.ProductionHealthAlertService;
import com.aicode.saas.service.SubscriptionExpiryJobMonitor;
import com.aicode.saas.service.DemoTenantSeedService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台生产健康服务测试，验证健康快照、脱敏审计和告警处置从控制台门面中独立出来。
 */
    class PlatformProductionHealthServiceTest {

    /**
     * 验证独立健康服务能在数据库探活失败时返回脱敏快照，并写入不含敏感信息的平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSanitizedHealthSnapshotAndWriteAuditFromDedicatedService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        PlatformProductionHealthService service = new PlatformProductionHealthService(tenantMapperProvider,
                auditLogMapperProvider, null, new ProductionHealthAlertService());

        Map<String, Object> health = service.platformProductionHealth(2L);
        Map<String, Object> database = (Map<String, Object>) health.get("database");
        List<Map<String, Object>> alerts = (List<Map<String, Object>>) health.get("healthAlerts");

        assertEquals("DEGRADED", health.get("status"));
        assertEquals("DOWN", database.get("status"));
        assertEquals(1, alerts.size());
        String errorSummary = String.valueOf(database.get("errorSummary")).toLowerCase();
        assertFalse(errorSummary.contains("jdbc:mysql"));
        assertFalse(errorSummary.contains("password"));
        assertFalse(errorSummary.contains("token"));
        assertFalse(errorSummary.contains("secret"));
        assertFalse(errorSummary.contains("select *"));
        assertTrue(errorSummary.contains("[redacted]"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.health_viewed", auditLog.getAction());
        String lowerDetail = auditLog.getDetail().toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 验证尚未运行的任务和未装配的演示种子使用明确未知值，不向平台页面输出含义不清的空字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUseExplicitUnknownValuesForMissingHealthDetails() {
        ObjectProvider<TenantMapper> tenantMapperProvider = missingProvider();
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = missingProvider();
        ObjectProvider<DemoTenantSeedService> demoSeedProvider = missingProvider();
        PlatformProductionHealthService service = new PlatformProductionHealthService(tenantMapperProvider,
                auditLogMapperProvider, demoSeedProvider, null, new ProductionHealthAlertService());

        Map<String, Object> health = service.platformProductionHealth();
        Map<String, Object> job = (Map<String, Object>) health.get("subscriptionExpiryJob");
        Map<String, Object> demoSeed = (Map<String, Object>) health.get("demoSeed");

        assertEquals("UNKNOWN", job.get("startedAt"));
        assertEquals("UNKNOWN", job.get("errorSummary"));
        assertEquals("UNKNOWN", demoSeed.get("status"));
        assertEquals("UNKNOWN", demoSeed.get("lastFailureType"));
    }

    /**
     * 验证独立健康服务能关闭当前活跃告警，并记录脱敏关闭审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseHealthAlertAndWriteAuditFromDedicatedService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        ProductionHealthAlertService alertService = new ProductionHealthAlertService();
        PlatformProductionHealthService service = new PlatformProductionHealthService(tenantMapperProvider,
                auditLogMapperProvider, null, alertService);
        Map<String, Object> health = service.platformProductionHealth();
        List<Map<String, Object>> alerts = (List<Map<String, Object>>) health.get("healthAlerts");
        Long alertId = Long.valueOf(String.valueOf(alerts.get(0).get("id")));

        Map<String, Object> result = service.platformHandleProductionHealthAlert(alertId, "close", 2L);

        assertEquals(alertId, result.get("alertId"));
        assertEquals("close", result.get("operation"));
        assertEquals("database", result.get("source"));
        assertEquals(0, alertService.activeAlertCount());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("platform.health_alert_closed", auditLogCaptor.getValue().getAction());
        String lowerDetail = auditLogCaptor.getValue().getDetail().toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("select "));
    }

    /**
     * 构造返回空依赖的 Provider，用于无关组件的测试隔离。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
