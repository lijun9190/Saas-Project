package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.service.TenantActionPermissionService;
import com.aicode.saas.service.TenantBusinessConfigService;
import com.aicode.saas.service.TenantConfigAuditService;
import com.aicode.saas.service.TenantConfigHistoryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户业务配置中心服务测试，验证基础配置模型、权限、租户隔离和恢复默认值闭环。
 */
class TenantBusinessConfigServiceTest {

    /**
     * 验证查询配置时会叠加平台默认值与当前租户覆盖值，并二次过滤跨租户脏数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantConfigsWithPlatformDefaultsAndTenantOverrideOnly() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        when(configMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantBusinessConfig(1L, null, "business_rule", "renewal_reminder_days", "30", true, 1, "platform"),
                new TenantBusinessConfig(2L, 88L, "business_rule", "renewal_reminder_days", "45", true, 2, "tenant"),
                new TenantBusinessConfig(3L, 99L, "business_rule", "renewal_reminder_days", "90", true, 1, "tenant"),
                new TenantBusinessConfig(4L, null, "business_rule", "public_pool_recycle_days", "15", true, 1, "platform")
        ));
        TenantBusinessConfigService service = new TenantBusinessConfigService(provider(configMapper),
                missingProvider(), provider(actionPermissionService), missingProvider());

        List<Map<String, Object>> rows = service.configs(88L, 20L, "tenant_admin", "business_rule");

        assertTrue(rows.size() >= 5);
        Map<String, Object> renewalRule = rows.stream()
                .filter(row -> "renewal_reminder_days".equals(row.get("configKey")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("续约提醒配置不存在"));
        assertEquals("45", renewalRule.get("configValue"));
        assertEquals("tenant", renewalRule.get("source"));
        assertEquals(Boolean.FALSE, renewalRule.get("readonly"));
        Map<String, Object> poolRule = rows.stream()
                .filter(row -> "public_pool_recycle_days".equals(row.get("configKey")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("公海回收配置不存在"));
        assertEquals(Boolean.TRUE, poolRule.get("readonly"));
        verify(actionPermissionService).requireAction(88L, 20L, "tenant_admin", "config.view", "tenant_config", null);
    }

    /**
     * 验证配置表已创建但暂无平台种子数据时，仍返回内置默认业务配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackToBuiltInDefaultsWhenConfigTableIsEmpty() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        when(configMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantBusinessConfigService service = new TenantBusinessConfigService(provider(configMapper),
                missingProvider(), provider(actionPermissionService), missingProvider());

        List<Map<String, Object>> rows = service.configs(88L, 20L, "tenant_admin", "business_rule");

        assertTrue(rows.size() >= 5);
        assertTrue(rows.stream().anyMatch(row -> "renewal_reminder_days".equals(row.get("configKey"))
                && "30".equals(row.get("configValue"))));
        assertTrue(rows.stream().anyMatch(row -> "public_pool_claim_limit".equals(row.get("configKey"))));
        assertTrue(rows.stream().anyMatch(row -> "public_pool_owner_protect_days".equals(row.get("configKey"))));
        assertTrue(rows.stream().allMatch(row -> Boolean.TRUE.equals(row.get("readonly"))));
    }

    /**
     * 验证保存配置时租户编号只取登录态，版本递增，并写入不含敏感配置值的审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveTenantConfigWithinCurrentTenantAndSanitizeAuditDetail() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantConfigAuditService auditService = new TenantConfigAuditService(provider(auditLogMapper));
        TenantConfigHistoryService historyService = mock(TenantConfigHistoryService.class);
        when(configMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantBusinessConfig(8L, 88L, "integration", "api_secret", "old", true, 3, "tenant")
        );
        when(configMapper.update(any(), any())).thenReturn(1);
        TenantBusinessConfigService service = new TenantBusinessConfigService(provider(configMapper),
                provider(auditLogMapper), provider(actionPermissionService), provider(auditService),
                provider(historyService));

        Map<String, Object> row = service.saveConfig(88L, 20L, "tenant_admin", map(
                "tenantId", 999L,
                "configCategory", "integration",
                "configKey", "api_secret",
                "configValue", "sk-live-should-not-appear",
                "enabled", true
        ));

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(configMapper).update(any(), any());
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals(Integer.valueOf(4), row.get("version"));
        assertEquals("tenant", row.get("source"));
        assertEquals("sk-live-should-not-appear", row.get("configValue"));
        assertEquals("tenant_config.updated", auditCaptor.getValue().getAction());
        assertFalse(auditCaptor.getValue().getDetail().contains("sk-live-should-not-appear"));
        assertFalse(auditCaptor.getValue().getDetail().toLowerCase().contains("secret"));
        verify(actionPermissionService).requireAction(88L, 20L, "tenant_admin", "config.update", "tenant_config", 8L);
        verify(historyService).recordHistory(88L, 20L, "integration", "api_secret", "updated",
                "old", "sk-live-should-not-appear", "租户覆盖配置变更", "影响当前租户后续配置读取");
    }

    /**
     * 验证平台默认配置只读，租户不能通过更新入口改写默认模板。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectUpdatePlatformDefaultConfigDirectly() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        when(configMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantBusinessConfig(1L, null, "business_rule", "renewal_reminder_days", "30", true, 1, "platform")
        );
        TenantBusinessConfigService service = new TenantBusinessConfigService(provider(configMapper),
                missingProvider(), provider(actionPermissionService), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveConfig(88L, 20L, "tenant_admin", map(
                        "configCategory", "business_rule",
                        "configKey", "renewal_reminder_days",
                        "configValue", "45"
                )));

        assertEquals("平台默认配置只读", error.getMessage());
    }

    /**
     * 验证恢复默认值只清理当前租户覆盖配置，返回平台默认值并写入恢复审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRestoreTenantConfigToPlatformDefaultWithinTenant() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        when(configMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantBusinessConfig(1L, null, "business_rule", "renewal_reminder_days", "30", true, 1, "platform"))
                .thenReturn(new TenantBusinessConfig(2L, 88L, "business_rule", "renewal_reminder_days", "45", true, 2, "tenant"));
        when(configMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        TenantBusinessConfigService service = new TenantBusinessConfigService(provider(configMapper),
                provider(auditLogMapper), provider(actionPermissionService), provider(new TenantConfigAuditService(provider(auditLogMapper))));

        Map<String, Object> restored = service.restoreDefault(88L, 20L, "tenant_admin",
                "business_rule", "renewal_reminder_days");

        ArgumentCaptor<QueryWrapper> deleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(configMapper).delete(deleteCaptor.capture());
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertEquals("30", restored.get("configValue"));
        assertEquals("platform", restored.get("source"));
        assertEquals(Boolean.TRUE, restored.get("readonly"));
        verify(actionPermissionService).requireAction(88L, 20L, "tenant_admin", "config.restore", "tenant_config", null);
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
