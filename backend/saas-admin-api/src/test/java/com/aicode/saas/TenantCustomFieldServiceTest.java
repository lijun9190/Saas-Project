package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomFieldDefinitionMapper;
import com.aicode.saas.module.crm.model.CustomFieldDefinition;
import com.aicode.saas.service.TenantCustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
 * 租户自定义字段定义服务测试，验证字段定义按租户和对象类型隔离。
 */
class TenantCustomFieldServiceTest {

    /**
     * 验证创建字段定义时校验类型、对象类型和租户内字段编码唯一性。
     */
    @Test
    void shouldCreateCustomFieldDefinitionWithTenantUniqueCode() {
        CustomFieldDefinitionMapper mapper = mock(CustomFieldDefinitionMapper.class);
        when(mapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantCustomFieldService service = new TenantCustomFieldService(provider(mapper));

        Map<String, Object> result = service.createFieldDefinition(88L, map(
                "objectType", "customer",
                "fieldCode", "industry_level",
                "fieldName", "行业级别",
                "fieldType", "select",
                "optionConfig", "A,B,C"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("customer", result.get("objectType"));
        assertEquals("industry_level", result.get("fieldCode"));
        ArgumentCaptor<CustomFieldDefinition> captor = ArgumentCaptor.forClass(CustomFieldDefinition.class);
        verify(mapper).insert(captor.capture());
        assertEquals("select", captor.getValue().getFieldType());
    }

    /**
     * 验证字段编码在同一租户同一对象类型内不可重复。
     */
    @Test
    void shouldRejectDuplicatedFieldCodeInTenantObjectType() {
        CustomFieldDefinitionMapper mapper = mock(CustomFieldDefinitionMapper.class);
        when(mapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        TenantCustomFieldService service = new TenantCustomFieldService(provider(mapper));

        assertThrows(IllegalArgumentException.class, () -> service.createFieldDefinition(88L, map(
                "objectType", "lead",
                "fieldCode", "source_score",
                "fieldName", "来源评分",
                "fieldType", "number"
        )));
    }

    /**
     * 验证字段定义列表按租户和对象类型查询，避免跨租户读取其他企业配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListDefinitionsByTenantAndObjectType() {
        CustomFieldDefinitionMapper mapper = mock(CustomFieldDefinitionMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomFieldDefinition(1L, 88L, "opportunity", "risk_level", "风险等级", "text", null)
        ));
        TenantCustomFieldService service = new TenantCustomFieldService(provider(mapper));

        List<Map<String, Object>> rows = service.fieldDefinitions(88L, "opportunity");

        assertEquals(1, rows.size());
        assertEquals("risk_level", rows.get(0).get("fieldCode"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
