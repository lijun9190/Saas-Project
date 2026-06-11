package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.CommercialLimitExceededException;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.TenantReportExportAuditService;
import com.aicode.saas.service.TenantReportExportPermissionService;
import com.aicode.saas.service.TenantReportExportService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户报表导出服务测试，验证导出内容包含口径元数据并写入租户审计。
 */
class TenantReportExportServiceTest {

    /**
     * 验证经营报表导出返回文件名、CSV 内容、筛选说明和指标口径，并记录审计。
     */
    @Test
    void shouldExportReportWithScopeDefinitionsAndAuditLog() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper));

        Map<String, Object> result = service.exportReport(88L, 10L, "经营报表",
                "2026-05-01 至 2026-05-31", "管理员",
                Arrays.asList("赢单金额=状态为 won 的商机金额汇总", "预测收入=开放商机金额按阶段赢率加权"),
                Arrays.asList("客户", "手机"),
                Collections.singletonList(Arrays.asList("上海样例客户", "138****5678")));

        assertTrue(String.valueOf(result.get("filename")).startsWith("tenant-report-"));
        assertEquals("2026-05-01 至 2026-05-31", result.get("scopeDescription"));
        assertEquals(2, ((java.util.List<?>) result.get("metricDefinitions")).size());
        assertTrue(String.valueOf(result.get("content")).contains("指标口径"));
        assertTrue(String.valueOf(result.get("content")).contains("138****5678"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals(88L, auditCaptor.getValue().getTenantId());
        assertEquals(10L, auditCaptor.getValue().getActorUserId());
        assertEquals("tenant_report.exported", auditCaptor.getValue().getAction());
    }

    /**
     * 验证明细导出必须使用权限服务清洗后的字段生成 CSV，并保留报表元数据和脱敏说明。
     */
    @Test
    void shouldExportSanitizedDetailRowsWithMetadata() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportPermissionService permissionService = mock(TenantReportExportPermissionService.class);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper), permissionService);
        Map<String, Object> rawRow = row("customerName", "未来客户", "phone", "13800000001",
                "amountCent", 120000L, "storageKey", "tenant/88/secret.pdf", "token", "secret-token",
                "attachmentPath", "D:\\secret\\contract.pdf");
        when(permissionService.sanitizeRowsForExport(88L, 10L, "member",
                Arrays.asList("customerName", "phone", "amountCent", "attachmentPath", "storageKey", "token"),
                Collections.singletonList(rawRow))).thenReturn(row(
                "headers", Arrays.asList("customerName", "phone", "amountCent", "attachmentPath"),
                "rows", Collections.singletonList(row("customerName", "未来客户",
                        "phone", "需联系方式导出权限",
                        "amountCent", "需金额导出权限",
                        "attachmentPath", "[已脱敏]")),
                "maskedFields", Arrays.asList("phone", "amountCent", "attachmentPath")));

        Map<String, Object> result = service.exportDetailReport(88L, 10L, "member", "经营报表",
                "2026-05-01 至 2026-05-31", "管理员",
                Collections.singletonList("导出字段按当前权限和敏感信息脱敏口径生成"),
                Arrays.asList("customerName", "phone", "amountCent", "attachmentPath", "storageKey", "token"),
                Collections.singletonList(rawRow));

        String content = String.valueOf(result.get("content"));
        assertEquals(1, result.get("count"));
        assertEquals(Arrays.asList("phone", "amountCent", "attachmentPath"), result.get("maskedFields"));
        assertTrue(content.contains("报表名称,经营报表"));
        assertTrue(content.contains("筛选条件,2026-05-01 至 2026-05-31"));
        assertTrue(content.contains("customerName,phone,amountCent,attachmentPath"));
        assertTrue(content.contains("未来客户,需联系方式导出权限,需金额导出权限,[已脱敏]"));
        assertFalse(content.contains("tenant/88/secret.pdf"));
        assertFalse(content.contains("secret-token"));
        assertFalse(content.contains("D:\\secret"));
        assertEquals(null, result.get("taskId"));
        verify(permissionService).sanitizeRowsForExport(88L, 10L, "member",
                Arrays.asList("customerName", "phone", "amountCent", "attachmentPath", "storageKey", "token"),
                Collections.singletonList(rawRow));
    }

    /**
     * 验证带审计服务的明细导出会创建可下载任务，并把任务编号和过期时间返回给前端。
     */
    @Test
    void shouldCreateDownloadableExportTaskWhenAuditServiceAvailable() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportPermissionService permissionService = mock(TenantReportExportPermissionService.class);
        TenantReportExportAuditService auditService = mock(TenantReportExportAuditService.class);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper),
                permissionService, auditService);
        when(permissionService.sanitizeRowsForExport(88L, 10L, "member",
                Collections.singletonList("customerName"),
                Collections.singletonList(row("customerName", "未来客户")))).thenReturn(row(
                "headers", Collections.singletonList("customerName"),
                "rows", Collections.singletonList(row("customerName", "未来客户")),
                "maskedFields", Collections.emptyList()));
        when(auditService.recordSuccess(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq(10L),
                org.mockito.Mockito.eq("经营报表"), org.mockito.Mockito.eq("本月"),
                org.mockito.Mockito.anyString(), org.mockito.Mockito.eq(1),
                org.mockito.Mockito.eq(Collections.emptyList()), org.mockito.Mockito.anyString())).thenReturn(row(
                "taskId", "report-export-88-1",
                "filename", "tenant-report.csv",
                "status", "success",
                "downloadStatus", "ready",
                "expiresAt", "2026-06-18T00:00:00"));

        Map<String, Object> result = service.exportDetailReport(88L, 10L, "member", "经营报表", "本月",
                "10", Collections.singletonList("口径"), Collections.singletonList("customerName"),
                Collections.singletonList(row("customerName", "未来客户")));

        assertEquals("report-export-88-1", result.get("taskId"));
        assertEquals("2026-06-18T00:00:00", result.get("expiresAt"));
        assertEquals("ready", result.get("downloadStatus"));
        assertEquals("tenant-report.csv", result.get("filename"));
        verify(auditService).recordSuccess(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq(10L),
                org.mockito.Mockito.eq("经营报表"), org.mockito.Mockito.eq("本月"),
                org.mockito.Mockito.anyString(), org.mockito.Mockito.eq(1),
                org.mockito.Mockito.eq(Collections.emptyList()), org.mockito.Mockito.anyString());
    }

    /**
     * 验证明细导出设置最大行数，避免一次性导出过多数据拖垮服务。
     */
    @Test
    void shouldRejectDetailExportWhenRowsExceedLimit() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportPermissionService permissionService = mock(TenantReportExportPermissionService.class);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper), permissionService);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 5001; i++) {
            rows.add(row("customerName", "客户" + i));
        }

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.exportDetailReport(88L, 10L, "member", "经营报表", "当前可见范围",
                        "管理员", Collections.singletonList("口径"), Collections.singletonList("customerName"), rows));

        assertEquals("报表导出明细超过 5000 行，请缩小筛选范围后重试", error.getMessage());
        verifyNoInteractions(permissionService);
    }

    /**
     * 验证超限失败会写入导出失败任务记录，便于租户侧追踪失败原因。
     */
    @Test
    void shouldRecordFailedTaskWhenDetailRowsExceedLimit() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportPermissionService permissionService = mock(TenantReportExportPermissionService.class);
        TenantReportExportAuditService auditService = mock(TenantReportExportAuditService.class);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper),
                permissionService, auditService);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 5001; i++) {
            rows.add(row("customerName", "客户" + i));
        }

        assertThrows(IllegalArgumentException.class,
                () -> service.exportDetailReport(88L, 10L, "member", "经营报表", "当前可见范围",
                        "管理员", Collections.singletonList("口径"), Collections.singletonList("customerName"), rows));

        verify(auditService).recordFailure(88L, 10L, "经营报表", "当前可见范围",
                "报表导出明细超过 5000 行，请缩小筛选范围后重试");
        verifyNoInteractions(permissionService);
    }

    /**
     * 验证明细导出入口会接入正式商用月度导出次数限制，超限时不继续清洗或生成导出内容。
     */
    @Test
    void shouldBlockDetailExportWhenCommercialMonthlyExportLimitExceeded() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportPermissionService permissionService = mock(TenantReportExportPermissionService.class);
        CommercialLimitGuardService limitGuardService = mock(CommercialLimitGuardService.class);
        doThrow(new CommercialLimitExceededException("export.run", "export.monthly", "月导出次数",
                10L, 10L, 1L, "请升级套餐或联系平台设置短期豁免后再导出。"))
                .when(limitGuardService).assertQuotaAvailable(88L, "export.run", 1L);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper), permissionService);
        service.setCommercialLimitGuardServiceProvider(provider(limitGuardService));

        CommercialLimitExceededException exception = assertThrows(CommercialLimitExceededException.class,
                () -> service.exportDetailReport(88L, 10L, "member", "经营报表", "当前可见范围",
                        "销售主管", Collections.singletonList("口径说明"), Collections.singletonList("name"),
                        Collections.singletonList(row("name", "未来客户"))));

        assertEquals("月导出次数已达套餐限制（当前 10，限制 10），请升级套餐或联系平台临时扩容。", exception.getMessage());
        verify(limitGuardService).assertQuotaAvailable(88L, "export.run", 1L);
        verifyNoInteractions(permissionService);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
