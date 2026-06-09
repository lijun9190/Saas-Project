package com.aicode.saas;

import com.aicode.saas.service.TenantDictionaryConfigService;
import com.aicode.saas.service.TenantFieldConfigService;
import com.aicode.saas.service.TenantFieldRuleService;
import com.aicode.saas.service.TenantImportTemplateService;
import com.aicode.saas.service.TenantStageConfigService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户导入模板服务测试，验证受控模板、字段白名单和租户配置读取语义。
 */
class TenantImportTemplateServiceTest {

    /**
     * 验证导入模板覆盖首版八类 CRM 对象，且每个字段都包含导入预检需要的稳定元数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListControlledTemplatesForAllImportObjects() {
        TenantImportTemplateService service = new TenantImportTemplateService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        List<Map<String, Object>> templates = service.templates(88L);

        assertEquals(Arrays.asList("customer", "contact", "lead", "opportunity",
                "contract", "ticket", "visit", "follow_record"), objectTypes(templates));
        Map<String, Object> customer = templateByType(templates, "customer");
        List<Map<String, Object>> fields = castRows(customer.get("fields"));
        assertTrue(fields.stream().anyMatch(field -> "name".equals(field.get("fieldCode"))
                && "客户名称".equals(field.get("displayName"))
                && Boolean.TRUE.equals(field.get("required"))
                && "string".equals(field.get("dataType"))));
        assertTrue(fields.stream().allMatch(field -> field.containsKey("fieldCode")
                && field.containsKey("displayName")
                && field.containsKey("required")
                && field.containsKey("dataType")
                && field.containsKey("exampleValue")
                && field.containsKey("description")));
        Map<String, Object> opportunity = templateByType(templates, "opportunity");
        List<Map<String, Object>> opportunityFields = castRows(opportunity.get("fields"));
        assertTrue(opportunityFields.stream().anyMatch(field -> "pipelineCode".equals(field.get("fieldCode"))
                && "销售管道".equals(field.get("displayName"))
                && "string".equals(field.get("dataType"))));
        Map<String, Object> contract = templateByType(templates, "contract");
        assertTrue(castRows(contract.get("fields")).stream()
                .anyMatch(field -> "customerNo".equals(field.get("fieldCode"))
                        && "客户编号".equals(field.get("displayName"))));
    }

    /**
     * 验证模板字段会合并租户字段显示、字典、阶段和必填规则配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeTenantConfigIntoTemplateFields() {
        TenantDictionaryConfigService dictionaryService = mock(TenantDictionaryConfigService.class);
        TenantStageConfigService stageService = mock(TenantStageConfigService.class);
        TenantFieldConfigService fieldConfigService = mock(TenantFieldConfigService.class);
        TenantFieldRuleService fieldRuleService = mock(TenantFieldRuleService.class);
        when(dictionaryService.dictionaryItems(88L, "customer_level")).thenReturn(Arrays.asList(
                row("itemCode", "vip", "itemName", "战略客户", "enabled", true)
        ));
        when(dictionaryService.dictionaryItems(88L, "customer_source")).thenReturn(Collections.emptyList());
        when(stageService.stages(88L, "customer_lifecycle")).thenReturn(Arrays.asList(
                row("stageCode", "active", "stageName", "活跃客户", "enabled", true)
        ));
        when(fieldConfigService.listFields(88L, null, "customer")).thenReturn(Arrays.asList(
                row("fieldCode", "customerLevel", "displayName", "客户级别", "visible", true),
                row("fieldCode", "phone", "displayName", "联系电话", "visible", true)
        ));
        when(fieldRuleService.rules(88L, "customer")).thenReturn(Arrays.asList(
                row("ruleType", "required", "fieldCode", "phone", "status", "active")
        ));
        TenantImportTemplateService service = new TenantImportTemplateService(
                provider(dictionaryService), provider(stageService), provider(fieldConfigService), provider(fieldRuleService));

        Map<String, Object> template = service.template(88L, "customer");
        Map<String, Object> customerLevel = fieldByCode(castRows(template.get("fields")), "customerLevel");
        Map<String, Object> lifecycleStage = fieldByCode(castRows(template.get("fields")), "lifecycleStage");
        Map<String, Object> phone = fieldByCode(castRows(template.get("fields")), "phone");

        assertEquals("客户级别", customerLevel.get("displayName"));
        assertEquals("customer_level", customerLevel.get("dictionaryType"));
        assertTrue(castRows(customerLevel.get("dictionaryItems")).stream()
                .anyMatch(item -> "vip".equals(item.get("itemCode")) && "战略客户".equals(item.get("itemName"))));
        assertEquals("customer_lifecycle", lifecycleStage.get("stageGroup"));
        assertTrue(castRows(lifecycleStage.get("stageOptions")).stream()
                .anyMatch(stage -> "active".equals(stage.get("stageCode"))));
        assertEquals(Boolean.TRUE, phone.get("required"));
    }

    /**
     * 验证字段映射只允许映射到模板白名单字段，不能接受任意数据库字段名或 SQL 片段。
     */
    @Test
    void shouldRejectMappingOutsideTemplateWhitelist() {
        TenantImportTemplateService service = new TenantImportTemplateService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateFieldMapping(88L, "customer", row(
                        "客户名称", "name",
                        "恶意字段", "drop table crm_customer")));

        assertEquals("字段映射不在导入模板白名单内", error.getMessage());
    }

    /**
     * 验证合法字段映射会被规范化输出，便于预检服务直接使用后端字段编码。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNormalizeAllowedFieldMapping() {
        TenantImportTemplateService service = new TenantImportTemplateService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.validateFieldMapping(88L, "contact", row(
                "客户名称", "customerName",
                "联系人姓名", "name",
                "手机号", "phone"));

        assertEquals("contact", result.get("objectType"));
        Map<String, String> mapping = (Map<String, String>) result.get("fieldMapping");
        assertEquals("customerName", mapping.get("客户名称"));
        assertEquals("name", mapping.get("联系人姓名"));
        assertEquals("phone", mapping.get("手机号"));
        assertEquals(Arrays.asList("customerName", "name", "phone"), result.get("targetFields"));
    }

    /**
     * 验证旧版 targetField -> header 映射会兼容规范化为新版 header -> targetField 方向。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNormalizeLegacyTargetFieldToHeaderMapping() {
        TenantImportTemplateService service = new TenantImportTemplateService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> result = service.validateFieldMapping(88L, "ticket", row(
                "title", "工单标题",
                "customerName", "客户名称",
                "ticketStatus", "工单状态"));

        assertEquals("ticket", result.get("objectType"));
        Map<String, String> mapping = (Map<String, String>) result.get("fieldMapping");
        assertEquals("title", mapping.get("工单标题"));
        assertEquals("customerName", mapping.get("客户名称"));
        assertEquals("ticketStatus", mapping.get("工单状态"));
        assertEquals(Arrays.asList("title", "customerName", "ticketStatus"), result.get("targetFields"));
    }

    /**
     * 验证没有 CSV 表头上下文时，字段编码互映会被拒绝，避免旧方向兼容造成列错配。
     */
    @Test
    void shouldRejectAmbiguousFieldCodeMappingWithoutHeaders() {
        TenantImportTemplateService service = new TenantImportTemplateService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.validateFieldMapping(88L, "customer", row("name", "source")));

        assertEquals("字段映射方向存在歧义，请使用 CSV 表头到目标字段的映射", error.getMessage());
    }

    /**
     * 验证不支持的导入对象类型会被服务端拒绝，避免前端伪造导入目标。
     */
    @Test
    void shouldRejectUnsupportedTemplateObjectType() {
        TenantImportTemplateService service = new TenantImportTemplateService(
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.template(88L, "invoice"));

        assertEquals("导入对象类型无效", error.getMessage());
    }

    private List<String> objectTypes(List<Map<String, Object>> templates) {
        java.util.List<String> objectTypes = new java.util.ArrayList<>();
        for (Map<String, Object> template : templates) {
            objectTypes.add(String.valueOf(template.get("objectType")));
        }
        return objectTypes;
    }

    private Map<String, Object> templateByType(List<Map<String, Object>> templates, String objectType) {
        for (Map<String, Object> template : templates) {
            if (objectType.equals(template.get("objectType"))) {
                return template;
            }
        }
        throw new AssertionError("模板不存在：" + objectType);
    }

    private Map<String, Object> fieldByCode(List<Map<String, Object>> fields, String fieldCode) {
        for (Map<String, Object> field : fields) {
            if (fieldCode.equals(field.get("fieldCode"))) {
                return field;
            }
        }
        throw new AssertionError("字段不存在：" + fieldCode);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> castRows(Object value) {
        return (List<Map<String, Object>>) value;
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

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
