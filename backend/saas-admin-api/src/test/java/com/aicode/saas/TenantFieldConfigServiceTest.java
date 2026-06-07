package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantFieldConfigMapper;
import com.aicode.saas.module.crm.model.TenantFieldConfig;
import com.aicode.saas.service.TenantFieldConfigService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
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
 * 租户字段显示配置服务测试，验证列表字段显隐排序只接受后端白名单字段。
 */
class TenantFieldConfigServiceTest {

    /**
     * 验证字段配置查询始终包含后端白名单默认字段，并合并租户覆盖、剔除跨租户配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListFieldConfigWithDefaultsAndTenantOverrides() {
        TenantFieldConfigMapper fieldConfigMapper = mock(TenantFieldConfigMapper.class);
        when(fieldConfigMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantFieldConfig(1L, null, null, "customer", "name", "客户名称", true, 10, false, false, "tenant"),
                new TenantFieldConfig(2L, 88L, null, "customer", "industry", "行业", true, 20, false, false, "tenant"),
                new TenantFieldConfig(3L, 99L, null, "customer", "phone", "外部联系方式", true, 30, false, true, "tenant")
        ));
        TenantFieldConfigService service = new TenantFieldConfigService(provider(fieldConfigMapper), missingProvider());

        List<Map<String, Object>> fields = service.listFields(88L, null, "customer");

        assertEquals(6, fields.size());
        assertTrue(fields.stream().anyMatch(field -> "name".equals(field.get("fieldCode"))
                && Boolean.FALSE.equals(field.get("defaultHidden"))));
        assertTrue(fields.stream().anyMatch(field -> "industry".equals(field.get("fieldCode"))
                && "行业".equals(field.get("displayName"))));
        assertTrue(fields.stream().noneMatch(field -> "外部联系方式".equals(field.get("displayName"))));
    }

    /**
     * 验证保存列表字段配置时只接受对象字段白名单，不允许动态数据库字段名。
     */
    @Test
    void shouldRejectFieldCodeOutsideWhitelist() {
        TenantFieldConfigService service = new TenantFieldConfigService(missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveListFields(88L, 20L, map(
                        "objectType", "customer",
                        "fields", Arrays.asList(map("fieldCode", "drop table crm_customer", "visible", true))
                )));

        assertEquals("字段不在当前对象白名单内", error.getMessage());
    }

    /**
     * 验证保存字段配置时请求体不能为空，避免空指针绕过业务校验提示。
     */
    @Test
    void shouldRejectEmptyFieldConfigBody() {
        TenantFieldConfigService service = new TenantFieldConfigService(missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveListFields(88L, 20L, null));

        assertEquals("字段配置不能为空", error.getMessage());
    }

    /**
     * 验证保存字段配置只影响当前租户或当前用户视图，不改变数据库结构。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveFieldConfigWithinTenantAndUserScope() {
        TenantFieldConfigMapper fieldConfigMapper = mock(TenantFieldConfigMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantFieldConfigService service = new TenantFieldConfigService(provider(fieldConfigMapper), provider(auditLogMapper));

        Map<String, Object> result = service.saveListFields(88L, 20L, map(
                "tenantId", 999L,
                "objectType", "opportunity",
                "scope", "user",
                "fields", Arrays.asList(
                        map("fieldCode", "name", "displayName", "商机名称", "visible", true, "sortOrder", 10),
                        map("fieldCode", "amountCent", "displayName", "金额", "visible", false, "sortOrder", 20)
                )
        ));

        ArgumentCaptor<TenantFieldConfig> captor = ArgumentCaptor.forClass(TenantFieldConfig.class);
        verify(fieldConfigMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(field -> Long.valueOf(88L).equals(field.getTenantId())));
        assertTrue(captor.getAllValues().stream().allMatch(field -> Long.valueOf(20L).equals(field.getUserId())));
        assertEquals("user", result.get("scope"));
        verify(auditLogMapper).insert(any());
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
