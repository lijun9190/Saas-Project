package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.service.CommercialLimitExceededException;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.TenantActionPermissionService;
import com.aicode.saas.service.TenantImportAuditService;
import com.aicode.saas.service.TenantImportJobService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户导入任务服务测试，验证导入任务底座的租户隔离、权限校验和敏感字段保护。
 */
class TenantImportJobServiceTest {

    /**
     * 验证创建导入任务会同步创建批次，并且返回给前端的文件摘要不包含本地路径或存储键。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateImportJobAndBatchWithSanitizedFileSummary() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(batchMapper),
                provider(actionPermissionService));

        Map<String, Object> result = service.createJob(88L, 10L, "admin", map(
                "objectType", "customer",
                "fileName", "D:\\secret\\customers.csv",
                "fileSize", 2048L,
                "fileDigest", "sha256:abc",
                "storageKey", "tenant/88/import/customers.csv",
                "localPath", "D:\\secret\\customers.csv"));

        assertEquals("customer", result.get("objectType"));
        assertEquals("customers.csv", result.get("fileName"));
        assertEquals(2048L, result.get("fileSize"));
        assertEquals("pending_preview", result.get("status"));
        assertEquals("待预检", result.get("statusLabel"));
        assertNotNull(result.get("batchNo"));
        assertFalse(result.containsKey("storageKey"));
        assertFalse(result.containsKey("localPath"));

        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.upload", "import_job", null);
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        ArgumentCaptor<TenantImportBatch> batchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(jobMapper).insert(jobCaptor.capture());
        verify(batchMapper).insert(batchCaptor.capture());
        assertEquals(88L, jobCaptor.getValue().getTenantId());
        assertEquals("customers.csv", jobCaptor.getValue().getFileName());
        assertEquals("pending_preview", jobCaptor.getValue().getStatus());
        assertEquals(88L, batchCaptor.getValue().getTenantId());
        assertEquals("customer", batchCaptor.getValue().getObjectType());
        assertEquals("pending_preview", batchCaptor.getValue().getStatus());
    }

    /**
     * 验证导入任务创建前必须执行后端动作权限校验，拒绝时不得写入任务或批次。
     */
    @Test
    void shouldRequireImportActionBeforeCreatingJob() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        doThrow(new AccessDeniedException("无导入权限")).when(actionPermissionService)
                .requireAction(88L, 10L, "member", "import.upload", "import_job", null);
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(batchMapper),
                provider(actionPermissionService));

        assertThrows(AccessDeniedException.class, () -> service.createJob(88L, 10L, "member", map(
                "objectType", "customer", "fileName", "customers.csv", "fileSize", 10L)));

        verify(jobMapper, never()).insert(any(TenantImportJob.class));
        verify(batchMapper, never()).insert(any(TenantImportBatch.class));
    }

    /**
     * 验证导入任务创建入口会接入正式商用月导入批次数限制，超限时不写任务和批次。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockImportJobCreationWhenCommercialBatchLimitExceeded() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        CommercialLimitGuardService limitGuardService = mock(CommercialLimitGuardService.class);
        doThrow(new CommercialLimitExceededException("import.batch.create", "import.batch.monthly", "月导入批次数",
                5L, 5L, 1L, "请升级套餐或联系平台设置短期豁免后再创建导入批次。"))
                .when(limitGuardService).assertQuotaAvailable(88L, "import.batch.create", 1L);
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(batchMapper),
                provider(actionPermissionService));
        service.setCommercialLimitGuardServiceProvider(provider(limitGuardService));

        CommercialLimitExceededException exception = assertThrows(CommercialLimitExceededException.class,
                () -> service.createJob(88L, 10L, "admin", map(
                        "objectType", "customer",
                        "fileName", "customers.csv",
                        "fileSize", 2048L
                )));

        assertEquals("月导入批次数已达套餐限制（当前 5，限制 5），请升级套餐或联系平台临时扩容。", exception.getMessage());
        verify(actionPermissionService).requireAction(88L, 10L, "admin", "import.upload", "import_job", null);
        verify(limitGuardService).assertQuotaAvailable(88L, "import.batch.create", 1L);
        verify(jobMapper, never()).insert(any(TenantImportJob.class));
        verify(batchMapper, never()).insert(any(TenantImportBatch.class));
    }

    /**
     * 验证任务列表按租户和对象类型查询，并对 Mapper 返回值再次执行租户边界过滤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListImportJobsWithinTenantAndObjectTypeOnly() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        when(jobMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantImportJob(1L, 88L, "customer", "customers.csv", 2048L,
                        "sha256:abc", "preview_passed", "{\"total\":1}", null, 10L),
                new TenantImportJob(2L, 99L, "customer", "other.csv", 1024L,
                        "sha256:def", "preview_passed", "{\"total\":1}", null, 11L)
        ));
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(mock(TenantImportBatchMapper.class)),
                provider(mock(TenantActionPermissionService.class)));

        List<Map<String, Object>> jobs = service.jobs(88L, "customer");

        assertEquals(1, jobs.size());
        assertEquals(1L, jobs.get(0).get("id"));
        assertEquals(88L, jobs.get(0).get("tenantId"));
        assertEquals("预检通过", jobs.get(0).get("statusLabel"));
        assertFalse(jobs.get(0).containsKey("storageKey"));
    }

    /**
     * 验证预检结果只能在当前租户任务上流转到受支持状态，避免跨租户修改导入任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkPreviewResultWithinTenant() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantImportJob(1L, 88L, "customer", "customers.csv", 2048L,
                        "sha256:abc", "pending_preview", null, null, 10L));
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(mock(TenantImportBatchMapper.class)),
                provider(actionPermissionService));

        Map<String, Object> result = service.markPreviewResult(88L, 10L, "admin",
                1L, "preview_passed", "{\"total\":1,\"errors\":0}");

        assertEquals("preview_passed", result.get("status"));
        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.preview", "import_job", 1L);
        ArgumentCaptor<TenantImportJob> captor = ArgumentCaptor.forClass(TenantImportJob.class);
        verify(jobMapper).updateById(captor.capture());
        assertEquals("preview_passed", captor.getValue().getStatus());
        assertEquals("{\"total\":1,\"errors\":0}", captor.getValue().getPreviewResultJson());
    }

    /**
     * 验证正式导入结果只接受导入中、成功、部分成功和失败等受控状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectUnsupportedImportStatus() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantImportJob(1L, 88L, "customer", "customers.csv", 2048L,
                        "sha256:abc", "preview_passed", null, null, 10L));
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(mock(TenantImportBatchMapper.class)),
                provider(mock(TenantActionPermissionService.class)));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.markImportResult(88L, 10L, "admin", 1L, "deleted", "{}"));

        assertEquals("导入状态不受支持", error.getMessage());
        verify(jobMapper, never()).updateById(any(TenantImportJob.class));
    }

    /**
     * 验证正式导入状态不能绕过预检通过状态，状态机由后端任务当前状态判断。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectImportTransitionBeforePreviewPassed() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantImportJob(1L, 88L, "customer", "customers.csv", 2048L,
                        "sha256:abc", "pending_preview", null, null, 10L));
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper),
                provider(mock(TenantImportBatchMapper.class)), provider(mock(TenantActionPermissionService.class)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.markImportResult(88L, 10L, "admin", 1L, "importing", "{}"));

        assertEquals("当前导入任务状态不能流转为 importing", error.getMessage());
        verify(jobMapper, never()).updateById(any(TenantImportJob.class));
    }

    /**
     * 验证正式导入结果会把统计摘要同步到批次计数，支撑部分成功和失败状态展示。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSyncImportResultCountsToBatchStatusMachine() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantImportJob(1L, 88L, "customer", "customers.csv", 2048L,
                        "sha256:abc", "preview_passed", "{\"summary\":{\"totalRows\":3}}", null, 10L));
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantImportBatch(301L, 88L, 1L, "IMP-88-001", "customer",
                        "customers.csv", 2048L, "sha256:abc", "preview_passed", 10L)
        ));
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(batchMapper),
                provider(mock(TenantActionPermissionService.class)));

        Map<String, Object> result = service.markImportResult(88L, 10L, "admin", 1L,
                "partial_success", "{\"summary\":{\"totalRows\":3,\"successRows\":1,\"errorRows\":1,\"skippedRows\":1}}");

        assertEquals("partial_success", result.get("status"));
        ArgumentCaptor<TenantImportBatch> batchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(batchMapper).updateById(batchCaptor.capture());
        assertEquals("partial_success", batchCaptor.getValue().getStatus());
        assertEquals(3, batchCaptor.getValue().getTotalCount());
        assertEquals(1, batchCaptor.getValue().getSuccessCount());
        assertEquals(1, batchCaptor.getValue().getFailedCount());
        assertEquals(1, batchCaptor.getValue().getSkippedCount());
    }

    /**
     * 验证上传、预检和正式导入都会写入导入审计，不能只依赖前端流程记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditForUploadPreviewAndImportLifecycle() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportAuditService auditService = mock(TenantImportAuditService.class);
        doAnswer(invocation -> {
            TenantImportJob job = invocation.getArgument(0);
            ReflectionTestUtils.setField(job, "id", 77L);
            return 1;
        }).when(jobMapper).insert(any(TenantImportJob.class));
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantImportJob(77L, 88L, "customer", "customers.csv", 2048L,
                        "sha256:abc", "preview_passed", null, null, 10L));
        TenantImportJobService service = new TenantImportJobService(provider(jobMapper), provider(batchMapper),
                provider(actionPermissionService));
        service.setImportAuditService(provider(auditService));

        service.createJob(88L, 10L, "admin", map(
                "objectType", "customer", "fileName", "customers.csv", "fileSize", 2048L));
        service.markPreviewResult(88L, 10L, "admin", 77L, "preview_passed", "{\"total\":1}");
        service.markImportResult(88L, 10L, "admin", 77L, "import_success", "{\"success\":1}");

        verify(auditService).recordImportUpload(88L, 10L, 77L, "customer", "customers.csv");
        verify(auditService).recordImportPreview(88L, 10L, 77L, "customer", "preview_passed");
        verify(auditService).recordImportExecute(88L, 10L, 77L, "customer", "import_success");
    }

    /**
     * 构造 ObjectProvider，保持单元测试只关注服务逻辑而不启动 Spring 容器。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造请求体 Map，避免测试用例被重复样板代码干扰。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
