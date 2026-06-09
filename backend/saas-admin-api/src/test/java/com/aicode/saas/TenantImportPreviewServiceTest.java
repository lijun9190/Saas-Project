package com.aicode.saas;

import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantImportTemplateService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户导入预检服务测试，验证 CSV 解析、字段识别、行级错误和异常脱敏。
 */
class TenantImportPreviewServiceTest {

    /**
     * 验证客户 CSV 预检会识别表头、校验必填、手机号、邮箱、字典和阶段，且不写业务表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewCustomerCsvWithRowLevelValidation() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));
        String csv = "客户名称,客户等级,生命周期,手机号,邮箱\n"
                + "未来科技,vip,active,13800000001,sales@example.com\n"
                + ",unknown,bad_stage,12345,broken-email\n";

        Map<String, Object> result = service.previewCsv(88L, "customer", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = castRows(summary.get("rowErrors"));

        assertEquals(false, result.get("imported"));
        assertEquals(2, summary.get("totalRows"));
        assertEquals(1, summary.get("validRows"));
        assertEquals(1, summary.get("errorRows"));
        assertEquals(0, summary.get("skippedRows"));
        assertTrue(((List<String>) summary.get("recognizedFields")).contains("customerLevel"));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(3).equals(error.get("lineNumber"))
                && "name".equals(error.get("fieldCode")) && String.valueOf(error.get("reason")).contains("不能为空")));
        assertTrue(errors.stream().anyMatch(error -> "customerLevel".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("字典值无效")));
        assertTrue(errors.stream().anyMatch(error -> "lifecycleStage".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("阶段值无效")));
        assertTrue(errors.stream().anyMatch(error -> "phone".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("手机号格式不正确")));
        assertTrue(errors.stream().anyMatch(error -> "email".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("邮箱格式不正确")));
    }

    /**
     * 验证字段映射可以把源文件自定义表头映射到模板白名单字段，并拒绝未知表头。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUseFieldMappingAndReportUnknownHeaders() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));
        String csv = "客户,联系人姓名,手机号,外部备注\n未来科技,张三,13800000001,不应识别";

        Map<String, Object> result = service.previewCsv(88L, "contact", map(
                "content", csv,
                "fieldMapping", map("客户", "customerName", "联系人姓名", "name", "手机号", "phone")));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> headerErrors = castRows(summary.get("headerErrors"));

        assertEquals(1, summary.get("validRows"));
        assertTrue(((List<String>) summary.get("recognizedFields")).contains("customerName"));
        assertTrue(headerErrors.stream().anyMatch(error -> "外部备注".equals(error.get("header"))
                && String.valueOf(error.get("reason")).contains("表头未识别")));
    }

    /**
     * 验证预检摘要返回可视化字段映射契约，未知表头保留在映射列表中供前端继续调整。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnVisualFieldMappingSummaryForHeaders() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));
        String csv = "客户,联系人姓名,未知列\n未来科技,张三,暂存值";

        Map<String, Object> result = service.previewCsv(88L, "contact", map(
                "content", csv,
                "fieldMapping", map("客户", "customerName", "联系人姓名", "name")));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> targetFields = castRows(summary.get("targetFields"));
        List<Map<String, Object>> fieldMappings = castRows(summary.get("fieldMappings"));

        assertEquals(Arrays.asList("客户", "联系人姓名", "未知列"), summary.get("sourceHeaders"));
        assertTrue(targetFields.stream().anyMatch(field -> "customerName".equals(field.get("fieldCode"))
                && "客户名称".equals(field.get("displayName")) && Boolean.TRUE.equals(field.get("required"))));
        assertEquals(3, fieldMappings.size());
        assertEquals(0, fieldMappings.get(0).get("index"));
        assertEquals("客户", fieldMappings.get(0).get("sourceHeader"));
        assertEquals("customerName", fieldMappings.get(0).get("targetField"));
        assertEquals("客户名称", fieldMappings.get(0).get("targetDisplayName"));
        assertEquals(Boolean.TRUE, fieldMappings.get(0).get("required"));
        assertEquals("string", fieldMappings.get(0).get("dataType"));
        assertEquals("matched", fieldMappings.get(0).get("status"));
        assertEquals("未知列", fieldMappings.get(2).get("sourceHeader"));
        assertEquals("unmatched", fieldMappings.get(2).get("status"));
        assertTrue(String.valueOf(fieldMappings.get(2).get("reason")).contains("表头未识别"));
    }

    /**
     * 验证显式字段映射的目标字段只能来自模板白名单。
     */
    @Test
    void shouldRejectPreviewMappingOutsideTemplateWhitelist() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.previewCsv(88L, "contact", map(
                        "content", "客户\n未来科技",
                        "fieldMapping", map("客户", "customer_id"))));

        assertEquals("字段映射不在导入模板白名单内", error.getMessage());
    }

    /**
     * 验证预检可利用 CSV 表头消除旧方向映射歧义，避免把合法字段编码表头错当目标字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDisambiguateLegacyMappingWhenCsvHeaderMatchesLegacyValue() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));

        Map<String, Object> result = service.previewCsv(88L, "customer", map(
                "content", "source\n未来科技",
                "fieldMapping", map("name", "source")));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");

        assertEquals(1, summary.get("validRows"));
        assertTrue(((List<String>) summary.get("recognizedFields")).contains("name"));
        assertTrue(castRows(summary.get("rowErrors")).isEmpty());
    }

    /**
     * 验证日期、金额和日期时间类型会被服务端预检，而不是留给前端或正式导入阶段才发现。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldValidateDateAmountAndDateTimeFields() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));
        String csv = "商机名称,客户名称,负责人,阶段,金额,预计成交日期\n"
                + "升级项目,未来科技,1001,qualified,120000,2026-06-30\n"
                + "异常项目,未来科技,abc,qualified,12.5,2026/06/30\n";

        Map<String, Object> result = service.previewCsv(88L, "opportunity", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = castRows(summary.get("rowErrors"));

        assertEquals(1, summary.get("validRows"));
        assertEquals(1, summary.get("errorRows"));
        assertTrue(errors.stream().anyMatch(error -> "ownerUserId".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("用户编号格式不正确")));
        assertTrue(errors.stream().anyMatch(error -> "amountCent".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("金额格式不正确")));
        assertTrue(errors.stream().anyMatch(error -> "expectedCloseDate".equals(error.get("fieldCode"))
                && String.valueOf(error.get("reason")).contains("日期格式不正确")));

        Map<String, Object> visit = service.previewCsv(88L, "visit", map(
                "content", "客户名称,拜访时间\n未来科技,2026/06/01 14:00:00"));
        assertTrue(castRows(((Map<String, Object>) visit.get("summary")).get("rowErrors")).stream()
                .anyMatch(error -> "plannedAt".equals(error.get("fieldCode"))
                        && String.valueOf(error.get("reason")).contains("日期时间格式不正确")));
    }

    /**
     * 验证 CSV 解析异常会脱敏，不返回本地绝对路径、storageKey、堆栈或原始文件内容。
     */
    @Test
    void shouldSanitizeCsvParseErrors() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.previewCsv(88L, "customer", map(
                        "fileName", "D:\\secret\\customers.csv",
                        "storageKey", "tenant/88/import/customers.csv",
                        "content", "客户名称,手机号\n\"未来科技,13800000001\n")));

        String message = error.getMessage().toLowerCase();
        assertTrue(message.contains("csv格式不正确"));
        assertFalse(message.contains("d:\\"));
        assertFalse(message.contains("storagekey"));
        assertFalse(message.contains("tenant/88"));
        assertFalse(message.contains("未来科技"));
        assertFalse(message.contains("exception"));
    }

    /**
     * 验证空行只计入跳过行，预检不会把空行当作可导入业务数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipBlankRowsWithoutCreatingErrors() {
        TenantImportPreviewService service = new TenantImportPreviewService(provider(templateService()));
        Map<String, Object> result = service.previewCsv(88L, "customer", map(
                "content", "客户名称,手机号\n未来科技,13800000001\n,\n"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");

        assertEquals(1, summary.get("validRows"));
        assertEquals(1, summary.get("skippedRows"));
        assertEquals(0, summary.get("errorRows"));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> castRows(Object value) {
        return (List<Map<String, Object>>) value;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<TenantImportTemplateService> provider(TenantImportTemplateService service) {
        ObjectProvider<TenantImportTemplateService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        return provider;
    }

    private TenantImportTemplateService templateService() {
        TenantImportTemplateService service = mock(TenantImportTemplateService.class);
        when(service.template(88L, "customer")).thenReturn(template("customer", Arrays.asList(
                field("name", "客户名称", true, "string", null, null, null, null),
                field("customerLevel", "客户等级", false, "dictionary", "customer_level", null,
                        Arrays.asList(row("itemCode", "vip", "itemName", "重点客户")), null),
                field("source", "客户来源", false, "dictionary", "customer_source", null,
                        Arrays.asList(row("itemCode", "manual", "itemName", "人工录入")), null),
                field("lifecycleStage", "生命周期", false, "stage", null, "customer_lifecycle",
                        null, Arrays.asList(row("stageCode", "active", "stageName", "活跃客户"))),
                field("phone", "手机号", false, "phone", null, null, null, null),
                field("email", "邮箱", false, "email", null, null, null, null)
        )));
        when(service.template(88L, "contact")).thenReturn(template("contact", Arrays.asList(
                field("customerName", "客户名称", true, "string", null, null, null, null),
                field("name", "联系人姓名", true, "string", null, null, null, null),
                field("phone", "手机号", false, "phone", null, null, null, null)
        )));
        when(service.template(88L, "opportunity")).thenReturn(template("opportunity", Arrays.asList(
                field("name", "商机名称", true, "string", null, null, null, null),
                field("customerName", "客户名称", true, "string", null, null, null, null),
                field("ownerUserId", "负责人", true, "user_id", null, null, null, null),
                field("stage", "阶段", true, "stage", null, "opportunity_stage",
                        null, Arrays.asList(row("stageCode", "qualified", "stageName", "需求确认"))),
                field("amountCent", "金额", false, "amount_cent", null, null, null, null),
                field("expectedCloseDate", "预计成交日期", false, "date", null, null, null, null)
        )));
        when(service.template(88L, "visit")).thenReturn(template("visit", Arrays.asList(
                field("customerName", "客户名称", true, "string", null, null, null, null),
                field("plannedAt", "拜访时间", true, "datetime", null, null, null, null)
        )));
        return service;
    }

    private Map<String, Object> template(String objectType, List<Map<String, Object>> fields) {
        return row("objectType", objectType, "fields", fields);
    }

    private Map<String, Object> field(String fieldCode, String displayName, boolean required, String dataType,
                                      String dictionaryType, String stageGroup,
                                      List<Map<String, Object>> dictionaryItems,
                                      List<Map<String, Object>> stageOptions) {
        return row("fieldCode", fieldCode, "displayName", displayName, "required", required,
                "dataType", dataType, "dictionaryType", dictionaryType, "stageGroup", stageGroup,
                "dictionaryItems", dictionaryItems == null ? java.util.Collections.emptyList() : dictionaryItems,
                "stageOptions", stageOptions == null ? java.util.Collections.emptyList() : stageOptions);
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    private Map<String, Object> row(Object... values) {
        return map(values);
    }
}
