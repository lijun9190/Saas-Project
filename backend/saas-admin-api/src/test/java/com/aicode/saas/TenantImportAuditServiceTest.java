package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.TenantImportAuditService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户导入审计服务测试，验证错误报告下载和重试任务创建都会写入脱敏审计。
 */
class TenantImportAuditServiceTest {

    /**
     * 验证错误报告下载审计只记录任务、对象和错误数量，不写入行级敏感原因。
     */
    @Test
    void shouldRecordErrorReportDownloadAudit() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantImportAuditService service = new TenantImportAuditService(provider(auditLogMapper));

        service.recordErrorReportDownload(88L, 10L, 77L, "lead", 3);

        AuditLog log = capturedLog(auditLogMapper);
        assertEquals(88L, log.getTenantId());
        assertEquals(10L, log.getActorUserId());
        assertEquals("import.error_report.downloaded", log.getAction());
        assertEquals("import_job", log.getObjectType());
        assertEquals(77L, log.getObjectId());
        assertEquals("normal", log.getRiskLevel());
        assertEquals("下载导入错误报告，对象=lead，错误行=3", log.getDetail());
        assertFalse(log.getDetail().contains("token"));
    }

    /**
     * 验证上传、预检和正式导入审计覆盖导入任务主流程。
     */
    @Test
    void shouldRecordImportLifecycleAudits() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantImportAuditService service = new TenantImportAuditService(provider(auditLogMapper));

        service.recordImportUpload(88L, 10L, 77L, "customer", "customers.csv");
        service.recordImportPreview(88L, 10L, 77L, "customer", "preview_passed");
        service.recordImportExecute(88L, 10L, 77L, "customer", "import_success");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.times(3)).insert(captor.capture());
        assertEquals("import.uploaded", captor.getAllValues().get(0).getAction());
        assertEquals("import.preview.completed", captor.getAllValues().get(1).getAction());
        assertEquals("import.execute.completed", captor.getAllValues().get(2).getAction());
        assertEquals("import_job", captor.getAllValues().get(0).getObjectType());
        assertFalse(captor.getAllValues().get(0).getDetail().contains("D:\\"));
    }

    /**
     * 验证重试任务审计保留源任务和新任务关联，便于后续追溯失败批次修正链路。
     */
    @Test
    void shouldRecordImportRetryAudit() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantImportAuditService service = new TenantImportAuditService(provider(auditLogMapper));

        service.recordImportRetry(88L, 10L, 77L, 78L, "lead");

        AuditLog log = capturedLog(auditLogMapper);
        assertEquals("import.retry.created", log.getAction());
        assertEquals("import_job", log.getObjectType());
        assertEquals(78L, log.getObjectId());
        assertEquals("基于失败导入任务 77 创建重试任务 78，对象=lead", log.getDetail());
    }

    /**
     * 验证导入批次回滚审计记录已回滚和阻止数量，便于追溯高风险撤销动作。
     */
    @Test
    void shouldRecordImportRollbackAudit() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantImportAuditService service = new TenantImportAuditService(provider(auditLogMapper));

        service.recordImportRollback(88L, 10L, 77L, 2, 1);

        AuditLog log = capturedLog(auditLogMapper);
        assertEquals("import.rollback.executed", log.getAction());
        assertEquals("import_job", log.getObjectType());
        assertEquals(77L, log.getObjectId());
        assertEquals("high", log.getRiskLevel());
        assertEquals("执行导入批次回滚，已回滚=2，阻止=1", log.getDetail());
    }

    /**
     * 验证逐对象回滚删除审计只记录对象类型、编号和任务链路，不泄露外部传入的异常文本。
     */
    @Test
    void shouldRecordImportRollbackObjectDeletedAuditWithSanitizedDetail() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantImportAuditService service = new TenantImportAuditService(provider(auditLogMapper));

        service.recordImportRollbackObjectDeleted(88L, 10L, 77L, "lead token=secret", 801L);

        AuditLog log = capturedLog(auditLogMapper);
        assertEquals(88L, log.getTenantId());
        assertEquals(10L, log.getActorUserId());
        assertEquals("import.rollback.object_deleted", log.getAction());
        assertEquals("unknown", log.getObjectType());
        assertEquals(801L, log.getObjectId());
        assertEquals("high", log.getRiskLevel());
        assertEquals("回滚删除导入对象，任务=77，对象=unknown，记录=801", log.getDetail());
        assertFalse(log.getDetail().contains("secret"));
        assertFalse(log.getDetail().contains("token"));
    }

    /**
     * 捕获写入的审计日志。
     */
    private AuditLog capturedLog(AuditLogMapper auditLogMapper) {
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        return captor.getValue();
    }

    /**
     * 构造可返回指定 Bean 的 ObjectProvider。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
