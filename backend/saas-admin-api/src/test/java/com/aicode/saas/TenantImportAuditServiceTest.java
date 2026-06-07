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
