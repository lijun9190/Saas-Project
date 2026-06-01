package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ObjectLayoutMapper;
import com.aicode.saas.module.crm.model.ObjectLayout;
import com.aicode.saas.service.TenantObjectLayoutService;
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
 * 对象布局配置服务测试，验证租户对象字段分组、排序和隐藏配置。
 */
class TenantObjectLayoutServiceTest {

    /**
     * 验证保存客户对象布局时只接受 CRM 对象白名单并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveObjectLayoutForAllowedCrmObject() throws Exception {
        ObjectLayoutMapper layoutMapper = mock(ObjectLayoutMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(layoutMapper.insert(any(ObjectLayout.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 801L);
            return 1;
        });
        TenantObjectLayoutService service = new TenantObjectLayoutService(provider(layoutMapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveLayout(88L, 10L, map(
                "objectType", "customer",
                "layoutName", "客户详情默认布局",
                "fieldGroups", "[{\"name\":\"基础信息\",\"fields\":[\"name\",\"industry\"]}]"));

        assertEquals(801L, row.get("id"));
        assertEquals("customer", row.get("objectType"));
        assertEquals("客户详情默认布局", row.get("layoutName"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证查询对象布局时会过滤跨租户记录，并保留布局配置 JSON 原文供前端渲染。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListLayoutsWithinTenantAndObjectType() {
        ObjectLayoutMapper layoutMapper = mock(ObjectLayoutMapper.class);
        when(layoutMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ObjectLayout(801L, 88L, "customer", "客户布局", "[{\"fields\":[\"name\"]}]", "active"),
                new ObjectLayout(802L, 99L, "customer", "外部布局", "[]", "active")
        ));
        TenantObjectLayoutService service = new TenantObjectLayoutService(provider(layoutMapper), missingProvider());

        List<Map<String, Object>> rows = service.layouts(88L, "customer");

        assertEquals(1, rows.size());
        assertEquals("[{\"fields\":[\"name\"]}]", rows.get(0).get("fieldGroups"));
    }

    /**
     * 验证非法对象类型不能保存布局，避免配置污染非 CRM 对象。
     */
    @Test
    void shouldRejectUnsupportedObjectType() {
        TenantObjectLayoutService service = new TenantObjectLayoutService(missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.saveLayout(88L, 10L, map(
                "objectType", "invoice", "layoutName", "非法布局", "fieldGroups", "[]")));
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
