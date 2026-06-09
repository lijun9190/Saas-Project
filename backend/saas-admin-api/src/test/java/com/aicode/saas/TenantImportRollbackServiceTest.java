package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.service.TenantImportAuditService;
import com.aicode.saas.service.TenantImportJobService;
import com.aicode.saas.service.TenantImportRollbackService;
import com.aicode.saas.service.TenantActionPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户导入批次回滚服务测试，验证回滚预览、不可回滚原因和审计留痕。
 */
class TenantImportRollbackServiceTest {

    /**
     * 回滚预览应展示影响对象数量，并阻止删除已被后续联系人引用的客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewRollbackImpactAndBlockReferencedCustomer() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, customerMapper,
                contactMapper, leadMapper, mock(TenantImportAuditService.class), actionPermissionService);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(77L,
                "{\"createdRecords\":[{\"objectType\":\"customer\",\"objectId\":501},{\"objectType\":\"lead\",\"objectId\":801}]}"));
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportBatch(301L, 88L, 77L, "IMP-88-001", "customer",
                        "customers.csv", 100L, null, TenantImportJobService.STATUS_IMPORT_SUCCESS, 10L)
        ));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(701L, 88L, 501L, "王敏", null, "13800000001", null, true)));

        Map<String, Object> result = service.previewRollback(88L, 10L, "admin", 77L);
        List<Map<String, Object>> reasons = (List<Map<String, Object>>) result.get("nonRollbackReasons");

        assertEquals("non_rollbackable", result.get("status"));
        assertEquals(2, result.get("totalCount"));
        assertEquals(1, result.get("rollbackableCount"));
        assertEquals(1, result.get("blockedCount"));
        assertEquals("customer", reasons.get(0).get("objectType"));
        assertEquals(501L, reasons.get(0).get("objectId"));
        assertTrue(String.valueOf(reasons.get(0).get("reason")).contains("已有联系人引用"));
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        ArgumentCaptor<TenantImportBatch> batchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(jobMapper).updateById(jobCaptor.capture());
        verify(batchMapper).updateById(batchCaptor.capture());
        assertEquals("non_rollbackable", jobCaptor.getValue().getStatus());
        assertEquals("non_rollbackable", batchCaptor.getValue().getStatus());
        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.rollback.preview", "import_job", 77L);
        verify(customerMapper, never()).delete(any(QueryWrapper.class));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 回滚预览全部可回滚时应标记为 rollback_preview，等待后续受控执行确认。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkRollbackPreviewStatusWhenRecordsAreRollbackable() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, mock(TenantImportAuditService.class), actionPermissionService);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(79L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}"));
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportBatch(302L, 88L, 79L, "IMP-88-002", "lead",
                        "leads.csv", 100L, null, TenantImportJobService.STATUS_IMPORT_SUCCESS, 10L)
        ));

        Map<String, Object> result = service.previewRollback(88L, 10L, "admin", 79L);

        assertEquals("rollback_preview", result.get("status"));
        assertEquals(1, result.get("rollbackableCount"));
        assertEquals(0, result.get("blockedCount"));
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        ArgumentCaptor<TenantImportBatch> batchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(jobMapper).updateById(jobCaptor.capture());
        verify(batchMapper).updateById(batchCaptor.capture());
        assertEquals("rollback_preview", jobCaptor.getValue().getStatus());
        assertEquals("rollback_preview", batchCaptor.getValue().getStatus());
        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.rollback.preview", "import_job", 79L);
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 不可回滚阻塞解除后允许再次预览，并将状态重新流转为 rollback_preview。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewAgainWhenNonRollbackableBlockIsCleared() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, mock(TenantImportAuditService.class), actionPermissionService);
        TenantImportJob job = job(80L, "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":802}]}");
        job.markStatus(TenantImportJobService.STATUS_NON_ROLLBACKABLE);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportBatch(303L, 88L, 80L, "IMP-88-003", "lead",
                        "leads.csv", 100L, null, TenantImportJobService.STATUS_NON_ROLLBACKABLE, 10L)
        ));

        Map<String, Object> result = service.previewRollback(88L, 10L, "admin", 80L);

        assertEquals("rollback_preview", result.get("status"));
        assertEquals(1, result.get("rollbackableCount"));
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        verify(jobMapper).updateById(jobCaptor.capture());
        assertEquals("rollback_preview", jobCaptor.getValue().getStatus());
        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.rollback.preview", "import_job", 80L);
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 回滚执行只删除可回滚对象，并同步任务、批次状态和导入审计。
     */
    @Test
    void shouldRollbackOnlyRollbackableRecordsAndWriteAudit() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantImportAuditService auditService = mock(TenantImportAuditService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, auditService, mock(TenantActionPermissionService.class));
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(78L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}"));
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportBatch(301L, 88L, 78L, "IMP-88-001", "lead",
                        "leads.csv", 100L, null, TenantImportJobService.STATUS_IMPORT_SUCCESS, 10L)));

        Map<String, Object> result = service.rollbackJob(88L, 10L, "admin", 78L);

        assertEquals(TenantImportJobService.STATUS_ROLLED_BACK, result.get("status"));
        assertEquals(1, result.get("rolledBackCount"));
        assertEquals(0, result.get("blockedCount"));
        verify(leadMapper).delete(any(QueryWrapper.class));
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        verify(jobMapper).updateById(jobCaptor.capture());
        assertEquals(TenantImportJobService.STATUS_ROLLED_BACK, jobCaptor.getValue().getStatus());
        ArgumentCaptor<TenantImportBatch> batchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(batchMapper).updateById(batchCaptor.capture());
        assertEquals(TenantImportJobService.STATUS_ROLLED_BACK, batchCaptor.getValue().getStatus());
        verify(auditService).recordImportRollback(88L, 10L, 78L, 1, 0);
    }

    /**
     * 构造导入任务。
     */
    private TenantImportJob job(Long jobId, String importResultJson) {
        return new TenantImportJob(jobId, 88L, "batch", "batch.csv", 100L, null,
                TenantImportJobService.STATUS_IMPORT_SUCCESS, null, importResultJson, 10L);
    }

    /**
     * 构造回滚服务，未关注的对象 Mapper 使用空测试桩。
     */
    private TenantImportRollbackService service(TenantImportJobMapper jobMapper,
                                                TenantImportBatchMapper batchMapper,
                                                CustomerMapper customerMapper,
                                                ContactMapper contactMapper,
                                                LeadMapper leadMapper,
                                                TenantImportAuditService auditService,
                                                TenantActionPermissionService actionPermissionService) {
        return new TenantImportRollbackService(provider(jobMapper), provider(batchMapper),
                provider(customerMapper), provider(contactMapper), provider(leadMapper),
                provider(mock(OpportunityMapper.class)), provider(mock(ContractMapper.class)),
                provider(mock(TicketMapper.class)), provider(mock(VisitPlanMapper.class)),
                provider(mock(FollowTaskMapper.class)), provider(auditService), provider(actionPermissionService));
    }

    /**
     * 构造 ObjectProvider，避免启动 Spring 容器。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
