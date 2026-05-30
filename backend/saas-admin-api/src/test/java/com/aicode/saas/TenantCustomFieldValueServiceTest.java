package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomFieldDefinitionMapper;
import com.aicode.saas.module.crm.mapper.CustomFieldValueMapper;
import com.aicode.saas.module.crm.model.CustomFieldDefinition;
import com.aicode.saas.module.crm.model.CustomFieldValue;
import com.aicode.saas.service.TenantCustomFieldValueService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户自定义字段值服务测试，验证字段值按定义类型校验并按对象隔离。
 */
class TenantCustomFieldValueServiceTest {

    /**
     * 验证保存自定义字段值时按字段定义类型校验，并绑定租户、对象类型和对象编号。
     */
    @Test
    void shouldSaveTypedCustomFieldValuesWithinTenantObject() {
        CustomFieldDefinitionMapper definitionMapper = mock(CustomFieldDefinitionMapper.class);
        CustomFieldValueMapper valueMapper = mock(CustomFieldValueMapper.class);
        when(definitionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomFieldDefinition(1L, 88L, "customer", "level", "等级", "select", "A,B"),
                new CustomFieldDefinition(2L, 88L, "customer", "renewal_date", "续费日", "date", null),
                new CustomFieldDefinition(3L, 88L, "customer", "score", "评分", "number", null)
        ));
        TenantCustomFieldValueService service = new TenantCustomFieldValueService(
                provider(definitionMapper), provider(valueMapper));

        Map<String, Object> result = service.saveFieldValues(88L, "customer", 401L, map(
                "level", "A",
                "renewal_date", "2026-06-30",
                "score", "98.5"
        ));

        assertEquals(3, result.get("savedCount"));
        ArgumentCaptor<CustomFieldValue> captor = ArgumentCaptor.forClass(CustomFieldValue.class);
        verify(valueMapper, org.mockito.Mockito.times(3)).insert(captor.capture());
        assertEquals(88L, captor.getAllValues().get(0).getTenantId());
        assertEquals("customer", captor.getAllValues().get(0).getObjectType());
        assertEquals(401L, captor.getAllValues().get(0).getObjectId());
    }

    /**
     * 验证数字字段不能保存非数字内容，避免脏数据进入后续筛选和报表。
     */
    @Test
    void shouldRejectInvalidNumberValue() {
        CustomFieldDefinitionMapper definitionMapper = mock(CustomFieldDefinitionMapper.class);
        CustomFieldValueMapper valueMapper = mock(CustomFieldValueMapper.class);
        when(definitionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomFieldDefinition(3L, 88L, "lead", "score", "评分", "number", null)
        ));
        TenantCustomFieldValueService service = new TenantCustomFieldValueService(
                provider(definitionMapper), provider(valueMapper));

        assertThrows(IllegalArgumentException.class, () -> service.saveFieldValues(88L, "lead", 301L,
                map("score", "high")));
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
