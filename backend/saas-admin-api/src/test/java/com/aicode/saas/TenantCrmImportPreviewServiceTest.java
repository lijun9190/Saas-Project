package com.aicode.saas;

import com.aicode.saas.service.TenantCrmImportPreviewService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CRM 导入预览服务测试，验证客户、联系人、商机预览只解析不写入。
 */
class TenantCrmImportPreviewServiceTest {

    /**
     * 验证客户导入预览返回新增、错误和识别字段摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewCustomerImportWithoutPersisting() {
        TenantCrmImportPreviewService service = new TenantCrmImportPreviewService();

        Map<String, Object> result = service.previewImport(88L, "customer",
                map("content", "客户名称,联系人\nA公司,张三\n,李四"));

        assertEquals(false, result.get("imported"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(1, summary.get("createdCount"));
        assertEquals(1, summary.get("errorCount"));
        assertTrue(String.valueOf(summary.get("recognizedFields")).contains("name"));
    }

    /**
     * 验证联系人和商机导入预览使用对象类型区分必填字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewContactAndOpportunityImportsByObjectType() {
        TenantCrmImportPreviewService service = new TenantCrmImportPreviewService();

        Map<String, Object> contact = service.previewImport(88L, "contact",
                map("content", "客户ID,联系人姓名,电话\n501,王五,13800000000"));
        Map<String, Object> opportunity = service.previewImport(88L, "opportunity",
                map("content", "客户ID,商机名称,金额\n501,续约商机,10000"));

        assertEquals(1, ((Map<String, Object>) contact.get("summary")).get("createdCount"));
        assertEquals(1, ((Map<String, Object>) opportunity.get("summary")).get("createdCount"));
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
