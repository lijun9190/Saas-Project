package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.service.TenantImportJobDetailService;
import com.aicode.saas.service.TenantImportJobService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户导入任务详情服务测试，验证批次影响范围、错误摘要和敏感信息脱敏。
 */
class TenantImportJobDetailServiceTest {

    /**
     * 导入任务详情应聚合批次计数、创建/更新记录、引用对象和脱敏错误摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnBatchDetailImpactAndSanitizeErrors() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantImportJobDetailService service = new TenantImportJobDetailService(provider(jobMapper), provider(batchMapper));
        TenantImportJob job = new TenantImportJob(77L, 88L, "customer", "D:\\secret\\customers.csv", 2048L,
                "sha256:abc", TenantImportJobService.STATUS_IMPORT_SUCCESS, null, importJson(), 10L);
        TenantImportBatch batch = new TenantImportBatch(301L, 88L, 77L, "IMP-88-001", "customer",
                "customers.csv", 2048L, "sha256:abc", TenantImportJobService.STATUS_IMPORT_SUCCESS, 10L);
        batch.markCounts(4, 1, 1, 1);
        batch.markImportResult(TenantImportJobService.STATUS_IMPORT_SUCCESS, importJson());
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(batch));

        Map<String, Object> detail = service.jobDetail(88L, 77L);

        assertEquals(77L, detail.get("jobId"));
        assertEquals("导入成功", detail.get("statusLabel"));
        assertEquals("customers.csv", detail.get("fileName"));
        assertEquals("用户 #10", detail.get("operatorLabel"));
        Map<String, Object> summary = (Map<String, Object>) detail.get("summary");
        assertEquals(4, summary.get("totalCount"));
        assertEquals(1, summary.get("createdCount"));
        assertEquals(1, summary.get("updatedCount"));
        assertEquals(1, summary.get("skippedCount"));
        assertEquals(1, summary.get("failedCount"));
        assertEquals(1, ((List<Map<String, Object>>) detail.get("createdRecords")).size());
        assertEquals(1, ((List<Map<String, Object>>) detail.get("updatedRecords")).size());
        assertEquals(1, ((List<Map<String, Object>>) detail.get("referencedObjects")).size());
        List<Map<String, Object>> rowErrors = (List<Map<String, Object>>) detail.get("rowErrors");
        assertTrue(String.valueOf(rowErrors.get(0).get("reason")).contains("[已脱敏]"));
        String rendered = String.valueOf(detail);
        assertFalse(rendered.contains("D:\\"));
        assertFalse(rendered.contains("storageKey"));
        assertFalse(rendered.contains("tenant/88/import"));
        assertFalse(rendered.contains("sk-abcdef123456"));
    }

    /**
     * 详情查询必须按租户读取任务，Mapper 返回空值时不能泄露其他租户批次。
     */
    @Test
    void shouldRejectMissingOrOtherTenantImportJob() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        TenantImportJobDetailService service = new TenantImportJobDetailService(provider(jobMapper), provider(batchMapper));
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.jobDetail(88L, 77L));

        assertEquals("导入任务不存在", error.getMessage());
    }

    /**
     * 构造包含影响范围和敏感错误内容的导入摘要。
     */
    private String importJson() {
        return "{\"summary\":{\"totalRows\":4,\"createdCount\":1,\"updatedCount\":1,\"skippedCount\":1,\"failedCount\":1,"
                + "\"createdRecords\":[{\"objectType\":\"customer\",\"objectId\":501,\"lineNumber\":2}],"
                + "\"updatedRecords\":[{\"objectType\":\"contact\",\"objectId\":701,\"lineNumber\":3}],"
                + "\"skippedRows\":[{\"lineNumber\":4,\"reason\":\"重复客户\"}],"
                + "\"rowErrors\":[{\"lineNumber\":5,\"fieldCode\":\"phone\",\"reason\":\"手机号错误 D:\\\\secret\\\\file.csv storageKey=tenant/88/import/customers.csv token=sk-abcdef123456\"}],"
                + "\"referencedObjects\":[{\"objectType\":\"contact\",\"count\":1,\"description\":\"联系人引用\"}],"
                + "\"objectResults\":[{\"objectType\":\"customer\",\"createdCount\":1,\"updatedCount\":1}]}}";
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
