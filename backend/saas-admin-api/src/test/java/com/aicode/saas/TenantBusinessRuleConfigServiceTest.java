package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.service.TenantBusinessRuleConfigService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户业务规则配置服务测试，验证受控规则具备默认值、范围、说明和租户覆盖能力。
 */
class TenantBusinessRuleConfigServiceTest {

    /**
     * 验证业务规则默认值、最小值、最大值和说明完整返回，并用当前租户覆盖默认值。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListBusinessRulesWithDefaultBoundsAndTenantOverride() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        when(configMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantBusinessConfig(9L, 88L, "business_rule", "renewal_reminder_days", "45", true, 2, "tenant")
        ));
        TenantBusinessRuleConfigService service = new TenantBusinessRuleConfigService(provider(configMapper), missingProvider());

        List<Map<String, Object>> rules = service.rules(88L);

        Map<String, Object> renewal = rules.stream()
                .filter(rule -> "renewal_reminder_days".equals(rule.get("ruleKey")))
                .findFirst()
                .orElseThrow(AssertionError::new);
        assertEquals("45", renewal.get("ruleValue"));
        assertEquals("30", renewal.get("defaultValue"));
        assertEquals("1", renewal.get("minValue"));
        assertEquals("180", renewal.get("maxValue"));
        assertTrue(String.valueOf(renewal.get("description")).contains("续约"));
        Map<String, Object> claimLimit = rules.stream()
                .filter(rule -> "public_pool_claim_limit".equals(rule.get("ruleKey")))
                .findFirst()
                .orElseThrow(AssertionError::new);
        assertEquals("50", claimLimit.get("defaultValue"));
        assertEquals("1", claimLimit.get("minValue"));
        assertEquals("500", claimLimit.get("maxValue"));
        assertTrue(String.valueOf(claimLimit.get("description")).contains("领取上限"));
        assertTrue(rules.stream().anyMatch(rule -> "public_pool_retain_days".equals(rule.get("ruleKey"))));
        assertTrue(rules.stream().anyMatch(rule -> "public_pool_owner_protect_days".equals(rule.get("ruleKey"))));
    }

    /**
     * 验证保存业务规则时按服务端范围校验，并写入租户覆盖和审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveBusinessRuleWithinBoundsAndAudit() {
        TenantBusinessConfigMapper configMapper = mock(TenantBusinessConfigMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(configMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantBusinessRuleConfigService service = new TenantBusinessRuleConfigService(provider(configMapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveRule(88L, 10L, map(
                "ruleKey", "single_file_limit_mb",
                "ruleValue", "20"
        ));

        assertEquals("20", row.get("ruleValue"));
        ArgumentCaptor<TenantBusinessConfig> configCaptor = ArgumentCaptor.forClass(TenantBusinessConfig.class);
        verify(configMapper).insert(configCaptor.capture());
        assertEquals(88L, configCaptor.getValue().getTenantId());
        assertEquals("single_file_limit_mb", configCaptor.getValue().getConfigKey());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证不支持的规则或越界值会被拒绝，避免前端绕过写入任意业务参数。
     */
    @Test
    void shouldRejectUnsupportedOrOutOfRangeBusinessRule() {
        TenantBusinessRuleConfigService service = new TenantBusinessRuleConfigService(missingProvider(), missingProvider());

        IllegalArgumentException unsupported = assertThrows(IllegalArgumentException.class,
                () -> service.saveRule(88L, 10L, map("ruleKey", "external_webhook", "ruleValue", "true")));
        IllegalArgumentException outOfRange = assertThrows(IllegalArgumentException.class,
                () -> service.saveRule(88L, 10L, map("ruleKey", "public_pool_recycle_days", "ruleValue", "0")));

        assertEquals("业务规则不支持", unsupported.getMessage());
        assertEquals("业务规则值超出允许范围", outOfRange.getMessage());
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
