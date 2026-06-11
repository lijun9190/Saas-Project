package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.TenantReportExportAuditService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户报表导出审计服务测试，验证任务记录和审计日志不会保存导出明细里的敏感信息。
 */
class TenantReportExportAuditServiceTest {

    /**
     * 验证成功导出只记录任务摘要和脱敏字段，不记录手机号、邮箱或附件路径原文。
     */
    @Test
    void shouldRecordSuccessfulExportTaskWithoutSensitiveDetail() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportAuditService service = new TenantReportExportAuditService(provider(auditLogMapper));

        Map<String, Object> task = service.recordSuccess(88L, 10L, "sales",
                "2026-05-01 至 2026-05-31", "tenant-report-2026-06-04.csv", 2,
                Arrays.asList("phone", "amountCent", "attachmentPath"));

        assertEquals("success", task.get("status"));
        assertEquals("sales", task.get("reportType"));
        assertEquals(2, task.get("rowCount"));
        assertEquals("tenant-report-2026-06-04.csv", task.get("filename"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog log = auditCaptor.getValue();
        assertEquals("tenant_report.exported", log.getAction());
        assertTrue(log.getDetail().contains("报表类型=sales"));
        assertTrue(log.getDetail().contains("脱敏字段=phone|amountCent|attachmentPath"));
        assertFalse(log.getDetail().contains("13800000001"));
        assertFalse(log.getDetail().contains("sales@example.com"));
        assertFalse(log.getDetail().contains("D:\\secret"));
    }

    /**
     * 验证失败任务会写入安全错误摘要，权限或超限原因中的敏感信息必须脱敏。
     */
    @Test
    void shouldRecordFailedExportTaskWithSanitizedReason() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportAuditService service = new TenantReportExportAuditService(provider(auditLogMapper));

        Map<String, Object> task = service.recordFailure(88L, 10L, "sales", "当前可见范围",
                "报表导出明细超过 5000 行，storageKey=tenant/88/secret.pdf，token=secret-token，"
                        + "手机号 13800000001，邮箱 sales@example.com，路径 D:\\secret\\contract.pdf");

        assertEquals("failed", task.get("status"));
        assertEquals("sales", task.get("reportType"));
        assertFalse(String.valueOf(task.get("errorMessage")).contains("tenant/88/secret.pdf"));
        assertFalse(String.valueOf(task.get("errorMessage")).contains("secret-token"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog log = auditCaptor.getValue();
        assertEquals("tenant_report.export_failed", log.getAction());
        assertEquals("high", log.getRiskLevel());
        assertFalse(log.getDetail().contains("tenant/88/secret.pdf"));
        assertFalse(log.getDetail().contains("secret-token"));
        assertFalse(log.getDetail().contains("13800000001"));
        assertFalse(log.getDetail().contains("sales@example.com"));
        assertFalse(log.getDetail().contains("D:\\secret"));
    }

    /**
     * 验证普通成员只能查看自己的导出任务，管理员可以查看租户内导出任务。
     */
    @Test
    void shouldListExportTasksByCurrentRoleScope() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportAuditService service = new TenantReportExportAuditService(provider(auditLogMapper));
        service.recordSuccess(88L, 10L, "sales", "本月", "sales.csv", 1, Arrays.asList("phone"));
        service.recordFailure(88L, 20L, "contract", "本月", "超限失败");

        List<Map<String, Object>> memberTasks = service.exportTasks(88L, 10L, "member");
        List<Map<String, Object>> adminTasks = service.exportTasks(88L, 10L, "tenant_admin");

        assertEquals(1, memberTasks.size());
        assertEquals(10L, memberTasks.get(0).get("actorUserId"));
        assertEquals(2, adminTasks.size());
    }

    /**
     * 验证成功任务带任务编号、过期时间和下载状态，便于前端站内任务列表按任务下载。
     */
    @Test
    void shouldRecordDownloadableTaskMetadata() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportAuditService service = new TenantReportExportAuditService(provider(auditLogMapper));

        Map<String, Object> task = service.recordSuccess(88L, 10L, "sales", "本月",
                "sales.csv", 1, Arrays.asList("amountCent"), "csv-content");

        assertTrue(String.valueOf(task.get("taskId")).startsWith("report-export-88-"));
        assertEquals("ready", task.get("downloadStatus"));
        assertEquals(null, task.get("downloadedAt"));
        assertTrue(String.valueOf(task.get("expiresAt")).length() >= 19);
        assertEquals(false, task.get("expired"));
        assertFalse(task.containsKey("content"));
    }

    /**
     * 验证下载导出任务时校验租户、创建人和过期时间，并写入下载审计。
     */
    @Test
    void shouldDownloadTaskWithinScopeAndWriteAudit() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportAuditService service = new TenantReportExportAuditService(provider(auditLogMapper));
        Map<String, Object> task = service.recordSuccess(88L, 10L, "sales", "本月",
                "sales.csv", 1, Arrays.asList("amountCent"), "csv-content");

        Map<String, Object> downloaded = service.downloadTask(88L, 10L, "member",
                String.valueOf(task.get("taskId")));

        assertEquals("sales.csv", downloaded.get("filename"));
        assertEquals("csv-content", downloaded.get("content"));
        assertEquals("downloaded", downloaded.get("downloadStatus"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.times(2)).insert(auditCaptor.capture());
        AuditLog downloadLog = auditCaptor.getAllValues().get(1);
        assertEquals("tenant_report.export_downloaded", downloadLog.getAction());
        assertEquals("report_export", downloadLog.getObjectType());
        assertTrue(downloadLog.getDetail().contains(String.valueOf(task.get("taskId"))));
    }

    /**
     * 验证普通成员不能下载他人任务，过期任务也不能继续下载。
     */
    @Test
    void shouldRejectOutOfScopeOrExpiredDownloadTask() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportAuditService service = new TenantReportExportAuditService(provider(auditLogMapper));
        Map<String, Object> task = service.recordSuccess(88L, 10L, "sales", "本月",
                "sales.csv", 1, Arrays.asList("amountCent"), "csv-content");

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.downloadTask(88L, 20L, "member", String.valueOf(task.get("taskId"))));
        service.expireTaskForTest(String.valueOf(task.get("taskId")));
        assertThrows(IllegalStateException.class,
                () -> service.downloadTask(88L, 10L, "member", String.valueOf(task.get("taskId"))));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
