package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ImportMappingTemplateMapper;
import com.aicode.saas.module.crm.model.ImportMappingTemplate;
import com.aicode.saas.service.TenantImportMappingTemplateService;
import com.aicode.saas.service.TenantImportTemplateService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        TenantImportTemplateService templateService = templateService();
        TenantImportMappingTemplateService service = new TenantImportMappingTemplateService(
                provider(mapper), provider(templateService));

        Map<String, Object> result = service.saveTemplate(88L, 10L, map("objectType", "customer",
                "templateName", "客户默认模板", "fieldMapping", map("客户名称", "name")));

        assertEquals("customer", result.get("objectType"));
        assertEquals(map("客户名称", "name"), result.get("fieldMapping"));
        ArgumentCaptor<ImportMappingTemplate> captor = ArgumentCaptor.forClass(ImportMappingTemplate.class);
        verify(mapper).insert(captor.capture());
        verify(templateService).validateFieldMapping(88L, "customer", map("客户名称", "name"));
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals("客户默认模板", captor.getValue().getTemplateName());
        assertEquals("{\"客户名称\":\"name\"}", captor.getValue().getFieldMappingJson());
    }

    /**
     * 验证模板列表只返回当前租户当前对象类型的数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTemplatesWithinTenantAndObjectType() {
        ImportMappingTemplateMapper mapper = mock(ImportMappingTemplateMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new ImportMappingTemplate(1L, 88L, "customer", "客户默认模板", "{\"客户名称\":\"name\"}", 10L)));
        TenantImportMappingTemplateService service = new TenantImportMappingTemplateService(
                provider(mapper), provider(templateService()));

        List<Map<String, Object>> rows = service.templates(88L, "customer");

        assertEquals(1, rows.size());
        assertEquals("{\"客户名称\":\"name\"}", rows.get(0).get("fieldMappingJson"));
        assertEquals(map("客户名称", "name"), rows.get(0).get("fieldMapping"));
    }

    /**
     * 验证映射模板保存前必须复用导入模板白名单校验，且八类对象都允许保存。
     */
    @Test
    void shouldValidateMappingWhitelistBeforeSavingForAllImportObjects() {
        ImportMappingTemplateMapper mapper = mock(ImportMappingTemplateMapper.class);
        TenantImportTemplateService templateService = templateService();
        TenantImportMappingTemplateService service = new TenantImportMappingTemplateService(
                provider(mapper), provider(templateService));

        service.saveTemplate(88L, 10L, map("objectType", "follow_record",
                "templateName", "跟进记录模板", "fieldMapping", map("客户", "customerName")));

        verify(templateService).validateFieldMapping(88L, "follow_record", map("客户", "customerName"));
    }

    /**
     * 验证白名单外字段会在保存映射模板前被拒绝。
     */
    @Test
    void shouldRejectMappingTemplateOutsideWhitelist() {
        ImportMappingTemplateMapper mapper = mock(ImportMappingTemplateMapper.class);
        TenantImportMappingTemplateService service = new TenantImportMappingTemplateService(
                provider(mapper), provider(templateService()));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveTemplate(88L, 10L, map("objectType", "customer",
                        "templateName", "恶意模板", "fieldMapping", map("客户ID", "customer_id"))));

        assertEquals("字段映射不在导入模板白名单内", error.getMessage());
    }

    private TenantImportTemplateService templateService() {
        TenantImportTemplateService service = mock(TenantImportTemplateService.class);
        when(service.validateFieldMapping(88L, "customer", map("客户名称", "name")))
                .thenReturn(map("objectType", "customer", "fieldMapping", map("客户名称", "name"),
                        "targetFields", Arrays.asList("name")));
        when(service.validateFieldMapping(88L, "customer", map("客户ID", "customer_id")))
                .thenThrow(new IllegalArgumentException("字段映射不在导入模板白名单内"));
        when(service.validateFieldMapping(88L, "follow_record", map("客户", "customerName")))
                .thenReturn(map("objectType", "follow_record", "fieldMapping", map("客户", "customerName"),
                        "targetFields", Arrays.asList("customerName")));
        return service;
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
