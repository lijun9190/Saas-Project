package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.service.TenantContactImportService;
import com.aicode.saas.service.TenantContractImportService;
import com.aicode.saas.service.TenantCustomerImportService;
import com.aicode.saas.service.TenantFollowTaskImportService;
import com.aicode.saas.service.TenantImportExecutionService;
import com.aicode.saas.service.TenantImportFailureRecorder;
import com.aicode.saas.service.TenantImportJobService;
import com.aicode.saas.service.TenantImportQualityTaskService;
import com.aicode.saas.service.TenantLeadImportService;
import com.aicode.saas.service.TenantOpportunityImportService;
import com.aicode.saas.service.TenantTicketImportService;
import com.aicode.saas.service.TenantVisitImportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户导入正式执行服务测试，验证预检任务、状态机和对象导入服务之间的受控编排。
 */
class TenantImportExecutionServiceTest {

    /**
     * 验证预检未通过的任务不能进入正式导入，避免错误文件绕过预检直接写业务表。
     */
    @Test
    void shouldRejectExecuteWhenJobIsNotPreviewPassedWithoutWritingBusinessTable() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportJobService jobService = mock(TenantImportJobService.class);
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job("preview_failed", "customer"));
        TenantImportExecutionService service = service(jobMapper, jobService, customerImportService);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.executeImport(88L, 10L, "tenant_admin", 77L, map("content", "客户名称\n未来科技")));

        assertEquals("当前导入任务尚未预检通过", exception.getMessage());
        verify(customerImportService, never()).importCustomers(eq(88L), eq(10L), anyMap());
        verify(jobService, never()).markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), any(String.class), any(String.class));
    }

    /**
     * 并发执行时只有条件更新命中的请求可以进入业务导入，未抢占请求必须立即拒绝。
     */
    @Test
    void shouldRejectExecuteWhenPreviewPassedJobWasAlreadyClaimed() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportJobService jobService = mock(TenantImportJobService.class);
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job("preview_passed", "customer"));
        when(jobMapper.claimImportExecution(eq(88L), eq(77L), any(String.class))).thenReturn(0);
        TenantImportExecutionService service = service(jobMapper, jobService, customerImportService);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.executeImport(88L, 10L, "tenant_admin", 77L,
                        map("objectType", "customer", "content", "客户名称\n未来科技")));

        assertEquals("当前导入任务已被其他请求执行", exception.getMessage());
        verify(customerImportService, never()).importCustomers(eq(88L), eq(10L), anyMap());
        verify(jobService, never()).markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), any(String.class), any(String.class));
    }

    /**
     * 验证预检通过任务会先进入导入中，再把正式导入结果和可回滚记录标识写回任务摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExecutePreviewPassedCustomerImportAndRecordCreatedRecords() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportJobService jobService = mock(TenantImportJobService.class);
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        Map<String, Object> body = map("objectType", "customer", "content", "客户名称\n未来科技");
        List<Map<String, Object>> createdRecords = Collections.singletonList(
                map("objectType", "customer", "objectId", 501L));
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job("preview_passed", "customer"));
        when(jobMapper.claimImportExecution(eq(88L), eq(77L), any(String.class))).thenReturn(1);
        when(customerImportService.previewCustomers(eq(88L), anyMap())).thenReturn(map(
                "tenantId", 88L,
                "objectType", "customer",
                "imported", false,
                "summary", map("totalRows", 1, "validRows", 1, "errorRows", 0,
                        "rowErrors", Collections.emptyList(), "headerErrors", Collections.emptyList())
        ));
        when(customerImportService.importCustomers(eq(88L), eq(10L), anyMap())).thenReturn(map(
                "tenantId", 88L,
                "objectType", "customer",
                "imported", true,
                "createdCount", 1,
                "skippedDuplicateCount", 0,
                "errorRows", 0,
                "rowErrors", Collections.emptyList(),
                "createdRecords", createdRecords
        ));
        when(jobService.markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("importing"), any(String.class))).thenReturn(map("status", "importing"));
        when(jobService.markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("import_success"), any(String.class))).thenReturn(map(
                "id", 77L,
                "status", "import_success",
                "statusLabel", "导入成功"
        ));
        TenantImportExecutionService service = service(jobMapper, jobService, customerImportService);
        TenantImportQualityTaskService qualityTaskService = mock(TenantImportQualityTaskService.class);
        service.setImportQualityTaskService(qualityTaskService);

        Map<String, Object> result = service.executeImport(88L, 10L, "tenant_admin", 77L, body);

        assertEquals("import_success", result.get("status"));
        assertEquals(createdRecords, result.get("createdRecords"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(1, summary.get("createdCount"));
        assertEquals(0, summary.get("failedCount"));
        ArgumentCaptor<String> resultJsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(jobService).markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("import_success"), resultJsonCaptor.capture());
        verify(qualityTaskService).generateTasks(88L, 10L, 77L);
        assertTrue(resultJsonCaptor.getValue().contains("\"createdRecords\""));
    }

    /**
     * 验证预检入口会创建导入任务，并按业务预检摘要把任务标记为预检通过或失败。
     */
    @Test
    void shouldCreateJobAndMarkPreviewStatusFromBusinessPreview() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportJobService jobService = mock(TenantImportJobService.class);
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        Map<String, Object> body = map("objectType", "customer", "content", "客户名称\n");
        when(jobService.createJob(eq(88L), eq(10L), eq("tenant_admin"), anyMap())).thenReturn(map(
                "id", 77L,
                "batchNo", "IMP-88-001"
        ));
        when(customerImportService.previewCustomers(eq(88L), anyMap())).thenReturn(map(
                "tenantId", 88L,
                "objectType", "customer",
                "imported", false,
                "summary", map("totalRows", 1, "validRows", 0, "errorRows", 1)
        ));
        when(jobService.markPreviewResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("preview_failed"), any(String.class))).thenReturn(map(
                "id", 77L,
                "status", "preview_failed",
                "statusLabel", "预检失败"
        ));
        TenantImportExecutionService service = service(jobMapper, jobService, customerImportService);

        Map<String, Object> result = service.previewImportCsv(88L, 10L, "tenant_admin", body);

        assertEquals(77L, result.get("jobId"));
        assertEquals("IMP-88-001", result.get("batchNo"));
        assertEquals("preview_failed", result.get("status"));
        assertEquals("预检失败", result.get("statusLabel"));
        verify(customerImportService).previewCustomers(eq(88L), anyMap());
    }

    /**
     * 业务导入事务失败后由独立失败记录器持久化 import_failed，执行服务继续抛出原异常。
     */
    @Test
    void shouldRecordUnexpectedFailureThroughIndependentRecorder() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportJobService jobService = mock(TenantImportJobService.class);
        TenantCustomerImportService customerImportService = mock(TenantCustomerImportService.class);
        TenantImportFailureRecorder failureRecorder = mock(TenantImportFailureRecorder.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job("preview_passed", "customer"));
        when(jobMapper.claimImportExecution(eq(88L), eq(77L), any(String.class))).thenReturn(1);
        when(customerImportService.previewCustomers(eq(88L), anyMap())).thenReturn(map(
                "summary", map("errorRows", 0, "rowErrors", Collections.emptyList(),
                        "headerErrors", Collections.emptyList())));
        when(customerImportService.importCustomers(eq(88L), eq(10L), anyMap()))
                .thenThrow(new IllegalStateException("数据库写入失败"));
        TenantImportExecutionService service = service(jobMapper, jobService, customerImportService);
        service.setImportFailureRecorder(failureRecorder);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.executeImport(88L, 10L, "tenant_admin", 77L,
                        map("objectType", "customer", "content", "客户名称\n未来科技")));

        assertEquals("数据库写入失败", error.getMessage());
        verify(failureRecorder).recordFailure(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), any(IllegalStateException.class));
        verify(jobService, never()).markImportResult(eq(88L), eq(10L), eq("tenant_admin"),
                eq(77L), eq("import_failed"), any(String.class));
    }

    /**
     * 构造服务实例，未参与当前测试的对象导入服务以空 Provider 表示。
     */
    private TenantImportExecutionService service(TenantImportJobMapper jobMapper,
                                                 TenantImportJobService jobService,
                                                 TenantCustomerImportService customerImportService) {
        return new TenantImportExecutionService(provider(jobMapper), provider(jobService),
                provider(customerImportService),
                missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
    }

    /**
     * 构造指定状态和对象类型的导入任务。
     */
    private TenantImportJob job(String status, String objectType) {
        return new TenantImportJob(77L, 88L, objectType, "customers.csv", 128L,
                "sha256:abc", status, "{}", null, 10L);
    }

    /**
     * 构造可返回单个对象的 Provider，贴近 Spring 可选依赖注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造空 Provider，用于表示当前对象类型不会触达的导入服务。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    /**
     * 构造测试 Map，保持用例聚焦在导入编排行为。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
