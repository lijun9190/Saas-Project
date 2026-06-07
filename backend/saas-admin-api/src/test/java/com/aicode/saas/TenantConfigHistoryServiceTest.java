package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantConfigHistoryMapper;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.module.crm.model.TenantConfigHistory;
import com.aicode.saas.service.TenantConfigAuditService;
import com.aicode.saas.service.TenantConfigHistoryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户配置历史服务测试，验证配置变更前后值、恢复原因、影响范围和审计闭环。
 */
class TenantConfigHistoryServiceTest {

    /**
     * 验证配置历史以结构化字段记录 before/after、操作者、原因和影响范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordConfigHistoryWithBeforeAfterReasonAndImpact() {
        TenantConfigHistoryMapper historyMapper = mock(TenantConfigHistoryMapper.class);
        TenantConfigHistoryService service = service(historyMapper, null, null);

        Map<String, Object> row = service.recordHistory(88L, 10L, "business_rule",
                "renewal_reminder_days", "updated", "30", "45",
                "租户调整续约提醒窗口", "影响续约风险筛选和提醒");

        ArgumentCaptor<TenantConfigHistory> captor = ArgumentCaptor.forClass(TenantConfigHistory.class);
        verify(historyMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals("30", captor.getValue().getBeforeValue());
        assertEquals("45", captor.getValue().getAfterValue());
        assertEquals("租户调整续约提醒窗口", captor.getValue().getReason());
        assertEquals("影响续约风险筛选和提醒", captor.getValue().getImpactScope());
        assertEquals("updated", row.get("changeType"));
    }

    /**
     * 验证恢复默认值会删除当前租户覆盖、写入历史并调用配置审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRestoreBusinessConfigDefaultAndWriteHistoryAndAudit() {
        TenantConfigHistoryMapper historyMapper = mock(TenantConfigHistoryMapper.class);
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(configMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantBusinessConfig(1L, null, "business_rule", "renewal_reminder_days", "30", true, 1, "platform"))
                .thenReturn(new TenantBusinessConfig(2L, 88L, "business_rule", "renewal_reminder_days", "45", true, 2, "tenant"));
        TenantConfigHistoryService service = service(historyMapper, configMapper, auditLogMapper);

        Map<String, Object> restored = service.restoreBusinessConfigDefault(88L, 10L,
                "business_rule", "renewal_reminder_days", "恢复平台默认续约提醒");

        assertEquals("30", restored.get("configValue"));
        assertEquals("platform", restored.get("source"));
        verify(configMapper).delete(any(QueryWrapper.class));
        ArgumentCaptor<TenantConfigHistory> historyCaptor = ArgumentCaptor.forClass(TenantConfigHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("45", historyCaptor.getValue().getBeforeValue());
        assertEquals("30", historyCaptor.getValue().getAfterValue());
        assertEquals("restored", historyCaptor.getValue().getChangeType());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证历史查询只返回当前租户指定配置项，并保留结构化历史内容。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantConfigHistoryByCategoryAndKey() {
        TenantConfigHistoryMapper historyMapper = mock(TenantConfigHistoryMapper.class);
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantConfigHistory(1L, 88L, "business_rule", "renewal_reminder_days",
                        "updated", "30", "45", "调高提醒窗口", "影响续约提醒", 10L)
        ));
        TenantConfigHistoryService service = service(historyMapper, null, null);

        List<Map<String, Object>> rows = service.histories(88L, "business_rule", "renewal_reminder_days");

        assertEquals(1, rows.size());
        assertEquals("30", rows.get(0).get("beforeValue"));
        assertEquals("45", rows.get(0).get("afterValue"));
        assertEquals("影响续约提醒", rows.get(0).get("impactScope"));
    }

    /**
     * 验证恢复前影响范围可按配置分类和键返回，便于前端二次确认。
     */
    @Test
    void shouldPreviewRestoreImpactScope() {
        TenantConfigHistoryService service = service(null, null, null);

        Map<String, Object> impact = service.impactPreview("business_rule", "renewal_reminder_days");

        assertEquals("business_rule", impact.get("configCategory"));
        assertEquals("renewal_reminder_days", impact.get("configKey"));
        assertTrue(String.valueOf(impact.get("impactScope")).contains("续约风险"));
    }

    private TenantConfigHistoryService service(TenantConfigHistoryMapper historyMapper,
                                               TenantBusinessConfigMapper configMapper,
                                               AuditLogMapper auditLogMapper) {
        return new TenantConfigHistoryService(provider(historyMapper), provider(configMapper),
                provider(new TenantConfigAuditService(provider(auditLogMapper))));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
