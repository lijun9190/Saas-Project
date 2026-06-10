package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.mapper.TenantImportQualityTaskMapper;
import com.aicode.saas.module.crm.mapper.CrmDataQualityTaskMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.crm.model.TenantImportQualityTask;
import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.aicode.saas.service.TenantImportQualityTaskService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 导入数据质量任务服务测试，覆盖分类、幂等、脱敏、租户隔离和状态处理。
 */
class TenantImportQualityTaskServiceTest {

    /**
     * 验证正式导入结果可生成五类任务，并过滤路径和凭据等敏感文本。
     */
    @Test
    void shouldGenerateFiveIssueTypesAndSanitizeSummary() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportQualityTaskMapper taskMapper = mock(TenantImportQualityTaskMapper.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(88L, resultJson()));
        when(taskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(taskMapper.insert(any(TenantImportQualityTask.class))).thenReturn(1);
        TenantImportQualityTaskService service = service(jobMapper, taskMapper);

        Map<String, Object> result = service.generateTasks(88L, 10L, 77L);

        assertEquals(5, result.get("createdCount"));
        ArgumentCaptor<TenantImportQualityTask> captor = ArgumentCaptor.forClass(TenantImportQualityTask.class);
        verify(taskMapper, org.mockito.Mockito.times(5)).insert(captor.capture());
        List<String> issueTypes = new ArrayList<>();
        for (TenantImportQualityTask task : captor.getAllValues()) {
            issueTypes.add(task.getIssueType());
            assertFalse(task.getIssueSummary().toLowerCase().contains("storagekey"));
            assertFalse(task.getIssueSummary().contains("C:\\"));
        }
        assertEquals(java.util.Arrays.asList(
                "duplicate", "missing_field", "abnormal_amount", "missing_relation", "unassigned_owner"), issueTypes);
    }

    /**
     * 验证跨租户任务不可生成，避免通过导入任务编号探测其他租户结果。
     */
    @Test
    void shouldRejectCrossTenantJob() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportQualityTaskMapper taskMapper = mock(TenantImportQualityTaskMapper.class);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(99L, resultJson()));

        assertThrows(IllegalArgumentException.class,
                () -> service(jobMapper, taskMapper).generateTasks(88L, 10L, 77L));
    }

    /**
     * 验证相同导入任务重复扫描时复用任务键，不重复插入已有问题。
     */
    @Test
    void shouldGenerateTasksIdempotently() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportQualityTaskMapper taskMapper = mock(TenantImportQualityTaskMapper.class);
        TenantImportQualityTask existing = new TenantImportQualityTask(9L, 88L, 77L,
                "line:2:duplicate:name", "customer", null, 2,
                "duplicate", "重复数据", "name", "客户名称重复",
                "pending", "/tenant/crm/import-center?jobId=77&line=2", 10L);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(88L, resultJson()));
        when(taskMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Collections.singletonList(existing));
        when(taskMapper.insert(any(TenantImportQualityTask.class))).thenReturn(1);

        Map<String, Object> result = service(jobMapper, taskMapper).generateTasks(88L, 10L, 77L);

        assertEquals(4, result.get("createdCount"));
        verify(taskMapper, org.mockito.Mockito.times(4)).insert(any(TenantImportQualityTask.class));
    }

    /**
     * 验证导入质量任务可同步进入统一数据质量工作台，并保留导入批次和摘要。
     */
    @Test
    void shouldSyncImportQualityTasksToUnifiedWorkbench() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportQualityTaskMapper taskMapper = mock(TenantImportQualityTaskMapper.class);
        CrmDataQualityTaskMapper unifiedTaskMapper = mock(CrmDataQualityTaskMapper.class);
        TenantImportQualityTask importTask = new TenantImportQualityTask(9L, 88L, 77L,
                "line:2:duplicate:name", "customer", 501L, 2,
                "duplicate", "重复数据", "name", "客户名称重复",
                "pending", "/tenant/crm/customers?customerId=501", 10L);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(88L, resultJson()));
        when(taskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(importTask));
        when(unifiedTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(unifiedTaskMapper.insert(any(CrmDataQualityTask.class))).thenReturn(1);
        TenantImportQualityTaskService service = service(jobMapper, taskMapper);
        service.setCrmDataQualityTaskMapper(unifiedTaskMapper);

        Map<String, Object> result = service.syncToDataQualityWorkbench(88L, 10L, 77L);

        assertEquals(1, result.get("createdCount"));
        ArgumentCaptor<CrmDataQualityTask> captor = ArgumentCaptor.forClass(CrmDataQualityTask.class);
        verify(unifiedTaskMapper).insert(captor.capture());
        assertEquals("import_job", captor.getValue().getSourceType());
        assertEquals(77L, captor.getValue().getSourceId());
        assertEquals("客户名称重复", captor.getValue().getIssueSummary());
    }

    /**
     * 验证状态更新只接受受控状态，并记录处理人。
     */
    @Test
    void shouldUpdateControlledStatus() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportQualityTaskMapper taskMapper = mock(TenantImportQualityTaskMapper.class);
        TenantImportQualityTask task = new TenantImportQualityTask(9L, 88L, 77L, "line:2:duplicate:name",
                "customer", null, 2, "duplicate", "重复数据", "name", "客户名称重复",
                "pending", "/tenant/crm/import-center?jobId=77&line=2", 10L);
        when(taskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        when(taskMapper.updateById(task)).thenReturn(1);
        TenantImportQualityTaskService service = service(jobMapper, taskMapper);

        Map<String, Object> resolved = service.updateStatus(88L, 20L, 9L, "resolved");

        assertEquals("resolved", resolved.get("status"));
        assertEquals(20L, resolved.get("resolvedByUserId"));
        assertThrows(IllegalArgumentException.class,
                () -> service.updateStatus(88L, 20L, 9L, "deleted"));
    }

    private TenantImportQualityTaskService service(TenantImportJobMapper jobMapper,
                                                   TenantImportQualityTaskMapper taskMapper) {
        return new TenantImportQualityTaskService(provider(jobMapper), provider(taskMapper));
    }

    private TenantImportJob job(Long tenantId, String resultJson) {
        return new TenantImportJob(77L, tenantId, "customer", "customers.csv", 128L,
                null, "partial_success", null, resultJson, 10L);
    }

    private String resultJson() {
        return "{\"summary\":{\"rowErrors\":["
                + "{\"lineNumber\":2,\"fieldCode\":\"name\",\"reason\":\"客户名称重复，storageKey=C:\\\\secret\\\\raw.csv\"},"
                + "{\"lineNumber\":3,\"fieldCode\":\"phone\",\"reason\":\"手机号不能为空\"},"
                + "{\"lineNumber\":4,\"fieldCode\":\"amountCent\",\"reason\":\"金额格式异常\"},"
                + "{\"lineNumber\":5,\"fieldCode\":\"customerNo\",\"reason\":\"关联客户不存在\"},"
                + "{\"lineNumber\":6,\"fieldCode\":\"ownerUserId\",\"reason\":\"负责人未分配\"}]}}";
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
