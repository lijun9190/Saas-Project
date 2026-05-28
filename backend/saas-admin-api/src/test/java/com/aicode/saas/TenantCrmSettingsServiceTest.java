package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.service.TenantCrmSettingsService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户 CRM 设置服务测试，验证提醒规则读取、保存和审计从旧控制台门面迁入独立领域服务。
 */
class TenantCrmSettingsServiceTest {

    /**
     * 验证配置表不可用时仍返回稳定默认提醒规则，避免租户工作台配置页加载失败。
     */
    @Test
    void shouldReturnDefaultTenantCrmSettingsWhenMapperMissing() {
        TenantCrmSettingsService service = new TenantCrmSettingsService(missingProvider(), missingProvider());

        Map<String, Object> row = service.tenantCrmSettings(88L);

        assertEquals(88L, row.get("tenantId"));
        assertEquals(30, row.get("staleCustomerDays"));
        assertEquals(0L, row.get("monthlySalesGoalCent"));
        assertEquals(24, row.get("dueSoonTaskHours"));
        assertEquals(7, row.get("opportunityCloseReminderDays"));
        assertEquals(65, row.get("customerPriorityScoreWeight"));
        assertEquals(20, row.get("customerUnfollowedScoreWeight"));
        assertEquals(35, row.get("customerOpportunityScoreWeight"));
    }

    /**
     * 验证租户提醒规则配置可以真实保存，并写入租户审计追踪配置来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveTenantReminderRuleSettingsAndWriteAuditLog() {
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantCrmSettingsService service = new TenantCrmSettingsService(provider(settingMapper),
                provider(auditLogMapper));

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
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("crm_setting.updated", auditCaptor.getValue().getAction());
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
