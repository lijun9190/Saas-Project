package com.aicode.saas;

import com.aicode.saas.service.TenantContactImportService;
import com.aicode.saas.service.TenantCustomerImportService;
import com.aicode.saas.service.TenantFollowTaskImportService;
import com.aicode.saas.service.TenantImportDependencyService;
import com.aicode.saas.service.TenantImportJobService;
import com.aicode.saas.service.TenantLeadImportService;
import com.aicode.saas.service.TenantOpportunityImportService;
import com.aicode.saas.service.TenantContractImportService;
import com.aicode.saas.service.TenantTicketImportService;
import com.aicode.saas.service.TenantVisitImportService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户导入依赖编排服务测试，验证跨对象引用预检、执行顺序和批次统计汇总。
 */
class TenantImportDependencyServiceTest {

    /**
     * 同一批次内先导客户、后导联系人时，下游对象的客户不存在错误应由本批客户索引抵消。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResolveCustomerReferenceFromSameBatchDuringPreview() {
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        TenantContactImportService contactImportService = mock(TenantContactImportService.class);
        TenantImportDependencyService service = service(customerImportService, contactImportService,
                mock(TenantImportJobService.class));
        Map<String, Object> customerObject = object("customer", "客户名称\n明光科技\n");
        Map<String, Object> contactObject = object("contact", "客户名称,联系人姓名\n明光科技,王敏\n");
        when(customerImportService.previewCustomers(eq(88L), any(Map.class)))
                .thenReturn(preview("customer", 1, 1, 0));
        when(contactImportService.previewContacts(eq(88L), eq(10L), eq("admin"), any(Map.class)))
                .thenReturn(preview("contact", 1, 0, 1,
                        rowError(2, "customerName", "客户不存在或无法唯一关联")));

        Map<String, Object> result = service.previewBatch(88L, 10L, "admin",
                map("objects", Arrays.asList(contactObject, customerObject)));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");

        assertEquals(Arrays.asList("customer", "contact"), result.get("orderedObjectTypes"));
        assertEquals(2, summary.get("totalRows"));
        assertEquals(2, summary.get("validRows"));
        assertEquals(0, summary.get("errorRows"));
        assertTrue(((List<Map<String, Object>>) summary.get("rowErrors")).isEmpty());
        InOrder inOrder = inOrder(customerImportService, contactImportService);
        inOrder.verify(customerImportService).previewCustomers(eq(88L), any(Map.class));
        inOrder.verify(contactImportService).previewContacts(eq(88L), eq(10L), eq("admin"), any(Map.class));
    }

    /**
     * 同批依赖索引应使用可视化字段映射读取自定义表头，避免引用列换名后无法抵消下游引用错误。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResolveBatchReferenceWithVisualFieldMapping() {
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        TenantContactImportService contactImportService = mock(TenantContactImportService.class);
        TenantImportDependencyService service = service(customerImportService, contactImportService,
                mock(TenantImportJobService.class));
        Map<String, Object> customerObject = object("customer", "客户列\n明光科技\n");
        customerObject.put("fieldMapping", map("客户列", "name"));
        Map<String, Object> contactObject = object("contact", "公司列,姓名列\n明光科技,王敏\n");
        contactObject.put("fieldMapping", map("公司列", "customerName", "姓名列", "name"));
        when(customerImportService.previewCustomers(eq(88L), any(Map.class)))
                .thenReturn(preview("customer", 1, 1, 0));
        when(contactImportService.previewContacts(eq(88L), eq(10L), eq("admin"), any(Map.class)))
                .thenReturn(preview("contact", 1, 0, 1,
                        rowError(2, "customerName", "客户不存在或无法唯一关联")));

        Map<String, Object> result = service.previewBatch(88L, 10L, "admin",
                map("objects", Arrays.asList(contactObject, customerObject)));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");

        assertEquals(0, summary.get("errorRows"));
        assertTrue(((List<Map<String, Object>>) summary.get("rowErrors")).isEmpty());
    }

    /**
     * 跨对象引用在预检阶段无法解析时，正式导入必须跳过该对象，避免创建孤儿数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepUnresolvedReferenceErrorAndAvoidOrphanImport() {
        TenantContactImportService contactImportService = mock(TenantContactImportService.class);
        TenantImportJobService importJobService = mock(TenantImportJobService.class);
        TenantImportDependencyService service = service(mock(TenantCustomerImportService.class),
                contactImportService, importJobService);
        Map<String, Object> contactObject = object("contact", "客户名称,联系人姓名\n不存在客户,王敏\n");
        when(contactImportService.previewContacts(eq(88L), eq(10L), eq("admin"), any(Map.class)))
                .thenReturn(preview("contact", 1, 0, 1,
                        rowError(2, "customerName", "客户不存在或无法唯一关联")));

        Map<String, Object> result = service.importBatch(88L, 10L, "admin",
                map("jobId", 501L, "objects", Arrays.asList(contactObject)));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> rowErrors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(0, summary.get("successCount"));
        assertEquals(0, summary.get("skipCount"));
        assertEquals(1, summary.get("failCount"));
        assertEquals("customerName", rowErrors.get(0).get("fieldCode"));
        assertEquals("客户不存在或无法唯一关联", rowErrors.get(0).get("reason"));
        verify(contactImportService, never()).importContacts(any(Long.class), any(Long.class), any(String.class), any(Map.class));
        verify(importJobService).markImportResult(eq(88L), eq(10L), eq("admin"),
                eq(501L), eq(TenantImportJobService.STATUS_IMPORT_FAILED), any(String.class));
    }

    /**
     * 批次正式导入按客户、联系人顺序执行，并将每类对象的成功、跳过和失败数量写入任务结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportObjectsInDependencyOrderAndMarkObjectStatistics() {
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        TenantContactImportService contactImportService = mock(TenantContactImportService.class);
        TenantImportJobService importJobService = mock(TenantImportJobService.class);
        TenantImportDependencyService service = service(customerImportService, contactImportService, importJobService);
        Map<String, Object> customerObject = object("customer", "客户名称\n明光科技\n");
        Map<String, Object> contactObject = object("contact", "客户名称,联系人姓名\n明光科技,王敏\n");
        when(customerImportService.previewCustomers(eq(88L), any(Map.class)))
                .thenReturn(preview("customer", 1, 1, 0));
        when(contactImportService.previewContacts(eq(88L), eq(10L), eq("admin"), any(Map.class)))
                .thenReturn(preview("contact", 1, 1, 0));
        when(customerImportService.importCustomers(eq(88L), eq(10L), any(Map.class)))
                .thenReturn(importResult("customer", 1, 0, 0));
        when(contactImportService.importContacts(eq(88L), eq(10L), eq("admin"), any(Map.class)))
                .thenReturn(importResult("contact", 1, 1, 0));

        Map<String, Object> result = service.importBatch(88L, 10L, "admin",
                map("jobId", 502L, "objects", Arrays.asList(contactObject, customerObject)));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> objectResults = (List<Map<String, Object>>) summary.get("objectResults");

        assertEquals(Arrays.asList("customer", "contact"), result.get("orderedObjectTypes"));
        assertEquals(2, summary.get("successCount"));
        assertEquals(1, summary.get("skipCount"));
        assertEquals(0, summary.get("failCount"));
        assertEquals("customer", objectResults.get(0).get("objectType"));
        assertEquals(1, objectResults.get(0).get("successCount"));
        assertEquals("contact", objectResults.get(1).get("objectType"));
        assertEquals(1, objectResults.get(1).get("skipCount"));
        InOrder inOrder = inOrder(customerImportService, contactImportService);
        inOrder.verify(customerImportService).importCustomers(eq(88L), eq(10L), any(Map.class));
        inOrder.verify(contactImportService).importContacts(eq(88L), eq(10L), eq("admin"), any(Map.class));

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(importJobService).markImportResult(eq(88L), eq(10L), eq("admin"),
                eq(502L), eq(TenantImportJobService.STATUS_IMPORT_SUCCESS), jsonCaptor.capture());
        assertTrue(jsonCaptor.getValue().contains("\"objectType\":\"customer\""));
        assertTrue(jsonCaptor.getValue().contains("\"skipCount\":1"));
    }

    /**
     * 构造只注入本测试关注对象服务的依赖编排服务。
     */
    private TenantImportDependencyService service(TenantCustomerImportService customerImportService,
                                                  TenantContactImportService contactImportService,
                                                  TenantImportJobService importJobService) {
        return new TenantImportDependencyService(provider(customerImportService), provider(contactImportService),
                provider(mock(TenantLeadImportService.class)), provider(mock(TenantOpportunityImportService.class)),
                provider(mock(TenantContractImportService.class)), provider(mock(TenantTicketImportService.class)),
                provider(mock(TenantVisitImportService.class)), provider(mock(TenantFollowTaskImportService.class)),
                provider(importJobService));
    }

    /**
     * 构造预检结果，默认不包含行级错误。
     */
    private Map<String, Object> preview(String objectType, int totalRows, int validRows, int errorRows,
                                        Map<String, Object>... rowErrors) {
        return map("tenantId", 88L, "objectType", objectType, "imported", false,
                "summary", map("totalRows", totalRows, "validRows", validRows, "errorRows", errorRows,
                        "skippedRows", 0, "rowErrors", Arrays.asList(rowErrors)));
    }

    /**
     * 构造正式导入结果，模拟对象导入服务的计数字段。
     */
    private Map<String, Object> importResult(String objectType, int createdCount, int skippedCount, int errorRows) {
        return map("tenantId", 88L, "objectType", objectType, "imported", true,
                "createdCount", createdCount, "skippedDuplicateCount", skippedCount,
                "errorRows", errorRows, "rowErrors", Arrays.asList());
    }

    /**
     * 构造批次对象输入。
     */
    private Map<String, Object> object(String objectType, String content) {
        return map("objectType", objectType, "content", content);
    }

    /**
     * 构造行级错误。
     */
    private Map<String, Object> rowError(int lineNumber, String fieldCode, String reason) {
        return map("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason);
    }

    /**
     * 构造 ObjectProvider，保持测试无需启动 Spring 容器。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造有序 Map，便于断言 JSON 和列表顺序。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
