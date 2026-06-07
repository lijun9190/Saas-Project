package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.FieldRuleMapper;
import com.aicode.saas.module.crm.model.FieldRule;
import com.aicode.saas.service.TenantFieldRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 字段规则服务测试，验证对象字段必填和条件显隐规则由后端统一执行。
 */
class TenantFieldRuleServiceTest {

    /**
     * 验证保存必填规则时限定 CRM 对象和规则类型，并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveRequiredFieldRule() throws Exception {
        FieldRuleMapper fieldRuleMapper = mock(FieldRuleMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(fieldRuleMapper.insert(any(FieldRule.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 901L);
            return 1;
        });
        TenantFieldRuleService service = new TenantFieldRuleService(provider(fieldRuleMapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveRule(88L, 10L, map(
                "objectType", "opportunity",
                "ruleType", "required",
                "fieldCode", "lostReview",
                "conditionStage", "lost",
                "conditionRole", "tenant_admin",
                "ruleConfig", "{\"message\":\"输单复盘不能为空\"}"));

        assertEquals(901L, row.get("id"));
        assertEquals("required", row.get("ruleType"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证字段规则保存时校验字段编码白名单，不能把任意字段名或动态数据库字段写入规则。
     */
    @Test
    void shouldRejectRuleFieldOutsideWhitelist() {
        TenantFieldRuleService service = new TenantFieldRuleService(missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveRule(88L, 10L, map(
                        "objectType", "customer",
                        "ruleType", "required",
                        "fieldCode", "drop table crm_customer")));

        assertEquals("字段不在当前对象白名单内", error.getMessage());
    }

    /**
     * 验证系统关键字段不能被配置为隐藏，避免前端配置破坏基础表单保存能力。
     */
    @Test
    void shouldRejectHidingSystemCriticalField() {
        TenantFieldRuleService service = new TenantFieldRuleService(missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveRule(88L, 10L, map(
                        "objectType", "lead",
                        "ruleType", "visibility",
                        "fieldCode", "name",
                        "ruleConfig", "{\"visible\":false}")));

        assertEquals("系统关键字段不能隐藏或降级必填", error.getMessage());
    }

    /**
     * 验证必填规则会按状态、阶段和角色匹配，后端写入接口不能只依赖前端校验。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldValidateRequiredFieldsByCondition() {
        FieldRuleMapper fieldRuleMapper = mock(FieldRuleMapper.class);
        when(fieldRuleMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new FieldRule(901L, 88L, "customer", "required", "industry", "active", null, null,
                        "{\"message\":\"行业不能为空\"}", "active"),
                new FieldRule(902L, 88L, "customer", "required", "region", "risk", null, null,
                        "{}", "active"),
                new FieldRule(903L, 99L, "customer", "required", "secret", null, null, null,
                        "{}", "active")
        ));
        TenantFieldRuleService service = new TenantFieldRuleService(provider(fieldRuleMapper), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateRequiredFields(88L, "customer", "active", null,
                        "tenant_admin", map("name", "客户")));

        assertEquals("行业不能为空", error.getMessage());
    }

    /**
     * 验证显隐规则读取只返回当前租户当前对象，供前端详情页按条件渲染。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListVisibilityRulesWithinTenant() {
        FieldRuleMapper fieldRuleMapper = mock(FieldRuleMapper.class);
        when(fieldRuleMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new FieldRule(901L, 88L, "opportunity", "visibility", "lostReview", null, "lost", null,
                        "{\"visible\":true}", "active"),
                new FieldRule(902L, 99L, "opportunity", "visibility", "external", null, "lost", null,
                        "{}", "active")
        ));
        TenantFieldRuleService service = new TenantFieldRuleService(provider(fieldRuleMapper), missingProvider());

        List<Map<String, Object>> rows = service.rules(88L, "opportunity");

        assertEquals(1, rows.size());
        assertEquals("lostReview", rows.get(0).get("fieldCode"));
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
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
