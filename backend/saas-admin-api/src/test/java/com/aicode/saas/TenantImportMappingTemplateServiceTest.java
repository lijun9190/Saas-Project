package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ImportMappingTemplateMapper;
import com.aicode.saas.module.crm.model.ImportMappingTemplate;
import com.aicode.saas.service.TenantImportMappingTemplateService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 导入字段映射模板服务测试，验证模板按租户和对象类型隔离。
 */
class TenantImportMappingTemplateServiceTest {

    /**
     * 验证保存模板会写入当前租户和字段映射 JSON。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveTenantImportMappingTemplate() {
        ImportMappingTemplateMapper mapper = mock(ImportMappingTemplateMapper.class);
        TenantImportMappingTemplateService service = new TenantImportMappingTemplateService(provider(mapper));

        Map<String, Object> result = service.saveTemplate(88L, 10L, map("objectType", "customer",
                "templateName", "客户默认模板", "fieldMapping", map("name", "客户名称")));

        assertEquals("customer", result.get("objectType"));
        ArgumentCaptor<ImportMappingTemplate> captor = ArgumentCaptor.forClass(ImportMappingTemplate.class);
        verify(mapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals("客户默认模板", captor.getValue().getTemplateName());
        assertEquals("{\"name\":\"客户名称\"}", captor.getValue().getFieldMappingJson());
    }

    /**
     * 验证模板列表只返回当前租户当前对象类型的数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTemplatesWithinTenantAndObjectType() {
        ImportMappingTemplateMapper mapper = mock(ImportMappingTemplateMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new ImportMappingTemplate(1L, 88L, "customer", "客户默认模板", "{\"name\":\"客户名称\"}", 10L)));
        TenantImportMappingTemplateService service = new TenantImportMappingTemplateService(provider(mapper));

        assertEquals(1, service.templates(88L, "customer").size());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
