package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.service.TenantActionPermissionService;
import com.aicode.saas.service.TenantImportAuditService;
import com.aicode.saas.service.TenantImportErrorReportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户导入错误报告服务测试，验证错误 CSV 脱敏、下载审计和失败批次重试关联。
 */
class TenantImportErrorReportServiceTest {

    /**
     * 验证错误报告只输出行号、字段、脱敏原因和修正建议，并写入下载审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDownloadSanitizedErrorReportAndWriteAudit() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportAuditService auditService = mock(TenantImportAuditService.class);
        TenantImportJob job = new TenantImportJob(77L, 88L, "lead", "leads.csv", 1024L,
                "sha256:abc", "preview_failed", previewJsonWithSensitiveErrors(), null, 10L);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        TenantImportErrorReportService service = new TenantImportErrorReportService(provider(jobMapper),
                provider(batchMapper), provider(actionPermissionService), provider(auditService));

        Map<String, Object> result = service.downloadErrorReport(88L, 10L, "tenant_admin", 77L);

        assertEquals("lead-import-errors-77.csv", result.get("filename"));
        assertEquals(2, result.get("errorCount"));
        String content = String.valueOf(result.get("content"));
        assertTrue(content.startsWith("行号,字段,错误原因,建议修正方式"));
        assertTrue(content.contains("2,phone"));
        assertTrue(content.contains("3,email"));
        assertFalse(content.contains("D:\\"));
        assertFalse(content.contains("storageKey"));
        assertFalse(content.contains("tenant/88/import"));
        assertFalse(content.contains("sk-abcdef123456"));
        assertFalse(content.toLowerCase().contains("password=secret"));
        verify(actionPermissionService).requireAction(88L, 10L, "tenant_admin",
                "import.error_report.download", "import_job", 77L);
        verify(auditService).recordErrorReportDownload(88L, 10L, 77L, "lead", 2);
    }

    /**
     * 验证失败导入任务可创建重试任务和批次，返回值和审计都保留源任务关联。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRetryJobForFailedImportAndPreserveSourceLink() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportAuditService auditService = mock(TenantImportAuditService.class);
        TenantImportJob sourceJob = new TenantImportJob(77L, 88L, "lead", "leads.csv", 1024L,
                "sha256:abc", "import_failed", null, "{\"summary\":{\"rowErrors\":[{\"lineNumber\":2}]}}", 10L);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(sourceJob);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportBatch(301L, 88L, 77L, "IMP-88-001", "lead",
                        "leads.csv", 1024L, "sha256:abc", "import_failed", 10L)
        ));
        doAnswer(invocation -> {
            TenantImportJob retryJob = invocation.getArgument(0);
            setId(retryJob, 78L);
            return 1;
        }).when(jobMapper).insert(any(TenantImportJob.class));
        TenantImportErrorReportService service = new TenantImportErrorReportService(provider(jobMapper),
                provider(batchMapper), provider(actionPermissionService), provider(auditService));

        Map<String, Object> result = service.createRetryJob(88L, 10L, "tenant_admin", 77L, map(
                "fileName", "C:\\fakepath\\leads-fixed.csv",
                "fileSize", 2048L,
                "fileDigest", "sha256:fixed"));

        assertEquals(77L, result.get("retryOfJobId"));
        assertEquals(78L, result.get("retryJobId"));
        assertEquals("lead", result.get("objectType"));
        assertEquals("leads-fixed.csv", result.get("fileName"));
        assertEquals("pending_preview", result.get("status"));
        assertTrue(String.valueOf(result.get("batchNo")).startsWith("RETRY-77-"));
        verify(actionPermissionService).requireAction(88L, 10L, "tenant_admin",
                "import.retry", "import_job", 77L);
        ArgumentCaptor<TenantImportJob> retryJobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        ArgumentCaptor<TenantImportBatch> retryBatchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(jobMapper).insert(retryJobCaptor.capture());
        verify(batchMapper).insert(retryBatchCaptor.capture());
        assertEquals(88L, retryJobCaptor.getValue().getTenantId());
        assertEquals("lead", retryJobCaptor.getValue().getObjectType());
        assertEquals("leads-fixed.csv", retryJobCaptor.getValue().getFileName());
        assertEquals("pending_preview", retryJobCaptor.getValue().getStatus());
        assertEquals(78L, retryBatchCaptor.getValue().getJobId());
        assertEquals("lead", retryBatchCaptor.getValue().getObjectType());
        ArgumentCaptor<TenantImportJob> sourceJobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        ArgumentCaptor<TenantImportBatch> sourceBatchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(jobMapper).updateById(sourceJobCaptor.capture());
        verify(batchMapper).updateById(sourceBatchCaptor.capture());
        assertEquals("retry_created", sourceJobCaptor.getValue().getStatus());
        assertEquals("retry_created", sourceBatchCaptor.getValue().getStatus());
        verify(auditService).recordImportRetry(88L, 10L, 77L, 78L, "lead");
    }

    /**
     * 构造包含敏感片段的预检摘要，服务必须在报告输出前完成脱敏。
     */
    private String previewJsonWithSensitiveErrors() {
        return "{\"summary\":{\"rowErrors\":["
                + "{\"lineNumber\":2,\"fieldCode\":\"phone\",\"reason\":\"手机号格式不正确 D:\\\\secret\\\\file.csv storageKey=tenant/88/import/leads.csv token=sk-abcdef123456\"},"
                + "{\"lineNumber\":3,\"fieldCode\":\"email\",\"reason\":\"邮箱不能为空 password=secret123\"}"
                + "]}}";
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

    /**
     * 反射写入自增编号，模拟 MyBatis-Plus 插入后回填主键的行为。
     */
    private void setId(TenantImportJob job, Long id) throws Exception {
        Field field = TenantImportJob.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(job, id);
    }

    /**
     * 按顺序构造测试入参。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
