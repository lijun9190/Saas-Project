package com.aicode.saas;

import com.aicode.saas.service.TenantActionPermissionService;
import com.aicode.saas.service.TenantReportExportPermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 租户报表导出权限服务测试，验证导出字段只能按后端白名单和动作权限脱敏输出。
 */
class TenantReportExportPermissionServiceTest {

    /**
     * 验证明细导出必须具备导出动作权限，后端不能只依赖前端入口控制。
     */
    @Test
    void shouldRequireDetailExportActionBeforeSanitizingRows() {
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        doThrow(new AccessDeniedException("无导出权限")).when(actionPermissionService)
                .requireAction(88L, 10L, "member", "report.export.detail", "report", null);
        TenantReportExportPermissionService service =
                new TenantReportExportPermissionService(actionPermissionService);

        assertThrows(AccessDeniedException.class, () -> service.sanitizeRowsForExport(88L, 10L, "member",
                Arrays.asList("customerName", "amountCent"), Collections.singletonList(row(
                        "customerName", "未来客户", "amountCent", 120000L))));

        verify(actionPermissionService).requireAction(88L, 10L, "member", "report.export.detail", "report", null);
    }

    /**
     * 验证普通成员导出时金额、联系方式和敏感字段按权限与白名单脱敏，不输出任意前端字段。
     */
    @Test
    void shouldMaskSensitiveFieldsWhenOptionalExportActionsDenied() {
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        doThrow(new AccessDeniedException("无金额导出权限")).when(actionPermissionService)
                .requireAction(88L, 10L, "member", "report.export.amount", "report", null);
        doThrow(new AccessDeniedException("无联系方式导出权限")).when(actionPermissionService)
                .requireAction(88L, 10L, "member", "report.export.contact", "report", null);
        TenantReportExportPermissionService service =
                new TenantReportExportPermissionService(actionPermissionService);

        Map<String, Object> rawRow = row(
                "customerName", "未来客户",
                "phone", "13800000001",
                "email", "sales@example.com",
                "amountCent", 120000L,
                "attachmentPath", "D:\\secret\\contract.pdf",
                "internalRemark", "高价值客户内部备注",
                "storageKey", "tenant/88/secret.pdf",
                "password", "p@ssw0rd",
                "unsafeSql", "amount_cent desc");

        Map<String, Object> result = service.sanitizeRowsForExport(88L, 10L, "member",
                Arrays.asList("customerName", "phone", "email", "amountCent", "attachmentPath",
                        "internalRemark", "storageKey", "password", "unsafeSql"),
                Collections.singletonList(rawRow));

        List<String> headers = castList(result.get("headers"));
        List<Map<String, Object>> rows = castRows(result.get("rows"));
        Map<String, Object> exported = rows.get(0);

        assertEquals(Arrays.asList("customerName", "phone", "email", "amountCent", "attachmentPath",
                "internalRemark"), headers);
        assertEquals("未来客户", exported.get("customerName"));
        assertEquals("需联系方式导出权限", exported.get("phone"));
        assertEquals("需联系方式导出权限", exported.get("email"));
        assertEquals("需金额导出权限", exported.get("amountCent"));
        assertEquals("[已脱敏]", exported.get("attachmentPath"));
        assertEquals("[已脱敏]", exported.get("internalRemark"));
        assertFalse(exported.containsKey("storageKey"));
        assertFalse(exported.containsKey("password"));
        assertFalse(exported.containsKey("unsafeSql"));
    }

    /**
     * 验证具备金额和联系方式权限时仍不允许导出附件路径、内部备注和敏感配置字段原文。
     */
    @Test
    void shouldKeepSystemSensitiveFieldsMaskedEvenWhenOptionalActionsAllowed() {
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantReportExportPermissionService service =
                new TenantReportExportPermissionService(actionPermissionService);

        Map<String, Object> result = service.sanitizeRowsForExport(88L, 10L, "admin",
                Arrays.asList("customerName", "phone", "email", "amountCent", "attachmentPath", "internalRemark"),
                Collections.singletonList(row(
                        "customerName", "未来客户",
                        "phone", "13800000001",
                        "email", "sales@example.com",
                        "amountCent", 120000L,
                        "attachmentPath", "D:\\secret\\contract.pdf",
                        "internalRemark", "高价值客户内部备注")));

        Map<String, Object> exported = castRows(result.get("rows")).get(0);

        assertEquals("13800000001", exported.get("phone"));
        assertEquals("sales@example.com", exported.get("email"));
        assertEquals(120000L, exported.get("amountCent"));
        assertEquals("[已脱敏]", exported.get("attachmentPath"));
        assertEquals("[已脱敏]", exported.get("internalRemark"));
        assertTrue(castList(result.get("maskedFields")).contains("attachmentPath"));
    }

    /**
     * 验证销售过程指标字段属于服务端只读白名单，可随统一报表明细导出。
     */
    @Test
    void shouldAllowSalesProcessMetricFieldsForExport() {
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantReportExportPermissionService service =
                new TenantReportExportPermissionService(actionPermissionService);

        Map<String, Object> result = service.sanitizeRowsForExport(88L, 10L, "admin",
                Arrays.asList("detailType", "stage", "stayDays", "avgStayDays", "responseMinutes",
                        "avgResponseMinutes", "ratePercent", "completedCount", "respondedCount",
                        "confirmedCount", "progressedCount"),
                Collections.singletonList(row(
                        "detailType", "stage_stay",
                        "stage", "proposal",
                        "stayDays", 6L,
                        "avgStayDays", 4L,
                        "responseMinutes", 60L,
                        "avgResponseMinutes", 60L,
                        "ratePercent", 50,
                        "completedCount", 1,
                        "respondedCount", 1,
                        "confirmedCount", 1,
                        "progressedCount", 1)));

        List<String> headers = castList(result.get("headers"));
        Map<String, Object> exported = castRows(result.get("rows")).get(0);

        assertEquals(Arrays.asList("detailType", "stage", "stayDays", "avgStayDays", "responseMinutes",
                "avgResponseMinutes", "ratePercent", "completedCount", "respondedCount",
                "confirmedCount", "progressedCount"), headers);
        assertEquals(6L, exported.get("stayDays"));
        assertEquals(60L, exported.get("responseMinutes"));
        assertEquals(50, exported.get("ratePercent"));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }

    @SuppressWarnings("unchecked")
    private List<String> castList(Object value) {
        return (List<String>) value;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> castRows(Object value) {
        return (List<Map<String, Object>>) value;
    }
}
