package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户自动编号规则服务测试，验证受控对象编号按租户规则生成并递增。
 */
class TenantNumberingRuleServiceTest {

    /**
     * 验证默认客户编号规则按前缀、日期片段和最小位数生成编号。
     */
    @Test
    void shouldGenerateDefaultCustomerNumber() {
        TenantNumberingRuleService service = new TenantNumberingRuleService(missingProvider(), missingProvider());

        String number = service.nextNumber(88L, "customer", LocalDate.of(2026, 6, 7));

        assertEquals("CUST202606070001", number);
    }

    /**
     * 验证租户规则会递增序列并保存回规则表，保证同一租户同一对象编号稳定唯一。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIncrementTenantNumberingRuleSequence() {
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantNumberingRule rule = new TenantNumberingRule(1L, 88L, "contract", "HT", "yyyyMM", 9, 3, true);
        when(numberingRuleMapper.selectOne(any(QueryWrapper.class))).thenReturn(rule);
        TenantNumberingRuleService service = new TenantNumberingRuleService(provider(numberingRuleMapper), missingProvider());

        String number = service.nextNumber(88L, "contract", LocalDate.of(2026, 6, 7));

        assertEquals("HT202606010", number);
        assertEquals(Integer.valueOf(10), rule.getSequenceValue());
        verify(numberingRuleMapper).updateById(rule);
    }

    /**
     * 验证保存编号规则时限制对象类型、前缀、日期格式和最小位数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectUnsupportedNumberingRuleConfig() {
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantNumberingRuleService service = new TenantNumberingRuleService(provider(numberingRuleMapper), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveRule(88L, 10L, map(
                        "objectType", "invoice",
                        "prefix", "INV",
                        "datePattern", "yyyyMMdd",
                        "minWidth", 4
                )));

        assertEquals("编号对象类型不支持", error.getMessage());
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
