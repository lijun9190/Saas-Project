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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.inOrder;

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
        assertEquals(true, result.get("confirmationRequired"));
        assertNotNull(result.get("previewSignature"));
        assertNotNull(result.get("previewGeneratedAt"));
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
        assertEquals(true, result.get("confirmationRequired"));
        assertNotNull(result.get("previewSignature"));
        assertNotNull(result.get("previewGeneratedAt"));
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
     * 缺少确认体或确认动作不匹配时必须拒绝执行，避免旧入口绕过前端二次确认。
     */
    @Test
    void shouldRejectRollbackExecutionWithoutConfirmedPreviewOrAction() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, mock(TenantImportAuditService.class), actionPermissionService);

        IllegalArgumentException missingPreview = assertThrows(IllegalArgumentException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 78L,
                        row("confirmAction", "ROLLBACK_IMPORT_JOB")));
        IllegalArgumentException wrongAction = assertThrows(IllegalArgumentException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 78L,
                        row("confirmAction", "DELETE_ANYTHING", "confirmedPreview", row("jobId", 78L))));
        IllegalArgumentException legacyEntry = assertThrows(IllegalArgumentException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 78L));

        assertTrue(missingPreview.getMessage().contains("确认预览"));
        assertTrue(wrongAction.getMessage().contains("确认动作"));
        assertTrue(legacyEntry.getMessage().contains("确认预览"));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
        verify(actionPermissionService, times(3)).requireAction(88L, 10L, "admin",
                "import.rollback.execute", "import_job", 78L);
    }

    /**
     * 回滚执行必须先处于 rollback_preview，不能从导入成功状态直接删除业务数据。
     */
    @Test
    void shouldRequireRollbackPreviewStatusBeforeExecution() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, mock(TenantImportAuditService.class), actionPermissionService);
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job(78L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}"));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 78L,
                        confirmed(row("jobId", 78L, "status", "rollback_preview",
                                "totalCount", 1, "rollbackableCount", 1, "blockedCount", 0,
                                "objectCounts", row("lead", 1), "previewSignature", "snapshot"))));

        assertTrue(exception.getMessage().contains("回滚预览"));
        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.rollback.execute", "import_job", 78L);
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 执行前必须重新计算影响范围，若新增了阻塞引用则整体拒绝，不能先删除部分对象。
     */
    @Test
    void shouldRejectExecutionWhenRecomputedPlanHasBlockedRecords() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, customerMapper,
                contactMapper, leadMapper, mock(TenantImportAuditService.class), mock(TenantActionPermissionService.class));
        TenantImportJob job = job(81L,
                "{\"createdRecords\":[{\"objectType\":\"customer\",\"objectId\":501},{\"objectType\":\"lead\",\"objectId\":801}]}");
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(contactMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Collections.emptyList())
                .thenReturn(Collections.singletonList(new Contact(701L, 88L, 501L,
                        "王敏", null, "13800000001", null, true)));
        Map<String, Object> preview = service.previewRollback(88L, 10L, "admin", 81L);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 81L, confirmed(preview)));

        assertTrue(exception.getMessage().contains("不可回滚"));
        verify(customerMapper, never()).delete(any(QueryWrapper.class));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 确认预览签名或统计字段与当前重新计算结果不一致时必须拒绝，提示重新预览。
     */
    @Test
    void shouldRejectExecutionWhenConfirmedPreviewDiffersFromCurrentPlan() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, mock(TenantImportAuditService.class), mock(TenantActionPermissionService.class));
        TenantImportJob job = job(82L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}");
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        Map<String, Object> preview = service.previewRollback(88L, 10L, "admin", 82L);
        Map<String, Object> changedPreview = new LinkedHashMap<>(preview);
        changedPreview.put("rollbackableCount", 2);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 82L, confirmed(changedPreview)));

        assertTrue(exception.getMessage().contains("重新预览"));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 回滚执行只信任后端导入结果中的本批新增记录，删除条件必须包含租户和对象编号。
     */
    @Test
    void shouldRollbackOnlyBackendImportedRecordsAndWriteObjectAudits() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantImportAuditService auditService = mock(TenantImportAuditService.class);
        TenantActionPermissionService actionPermissionService = mock(TenantActionPermissionService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, auditService, actionPermissionService);
        TenantImportJob job = job(78L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}");
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportBatch(301L, 88L, 78L, "IMP-88-001", "lead",
                        "leads.csv", 100L, null, TenantImportJobService.STATUS_IMPORT_SUCCESS, 10L)));
        when(leadMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        Map<String, Object> preview = service.previewRollback(88L, 10L, "admin", 78L);

        Map<String, Object> result = service.rollbackJob(88L, 10L, "admin", 78L,
                confirmedWithExtraFrontendIds(preview));

        assertEquals(TenantImportJobService.STATUS_ROLLED_BACK, result.get("status"));
        assertEquals(1, result.get("rolledBackCount"));
        assertEquals(0, result.get("blockedCount"));
        ArgumentCaptor<QueryWrapper> deleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).delete(deleteCaptor.capture());
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("id"));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(801L));
        assertFalse(deleteCaptor.getValue().getParamNameValuePairs().containsValue(999L));
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        verify(jobMapper, times(2)).updateById(jobCaptor.capture());
        assertEquals(TenantImportJobService.STATUS_ROLLED_BACK, jobCaptor.getValue().getStatus());
        ArgumentCaptor<TenantImportBatch> batchCaptor = ArgumentCaptor.forClass(TenantImportBatch.class);
        verify(batchMapper, times(2)).updateById(batchCaptor.capture());
        assertEquals(TenantImportJobService.STATUS_ROLLED_BACK, batchCaptor.getValue().getStatus());
        verify(actionPermissionService).requireAction(88L, 10L, "admin",
                "import.rollback.execute", "import_job", 78L);
        verify(auditService).recordImportRollback(88L, 10L, 78L, 1, 0);
        verify(auditService).recordImportRollbackObjectDeleted(88L, 10L, 78L, "lead", 801L);
    }

    /**
     * 单条对象删除没有命中当前租户本批记录时必须抛错，依赖事务回滚避免状态被提前标记。
     */
    @Test
    void shouldFailRollbackWhenDeleteAffectedRowsIsNotOne() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantImportAuditService auditService = mock(TenantImportAuditService.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, auditService, mock(TenantActionPermissionService.class));
        TenantImportJob job = job(83L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}");
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(leadMapper.delete(any(QueryWrapper.class))).thenReturn(0);
        Map<String, Object> preview = service.previewRollback(88L, 10L, "admin", 83L);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.rollbackJob(88L, 10L, "admin", 83L, confirmed(preview)));

        assertTrue(exception.getMessage().contains("删除失败"));
        ArgumentCaptor<TenantImportJob> jobCaptor = ArgumentCaptor.forClass(TenantImportJob.class);
        verify(jobMapper).updateById(jobCaptor.capture());
        assertEquals(TenantImportJobService.STATUS_ROLLBACK_PREVIEW, jobCaptor.getValue().getStatus());
        verify(auditService, never()).recordImportRollback(anyLong(), anyLong(), anyLong(), anyInt(), anyInt());
        verify(auditService, never()).recordImportRollbackObjectDeleted(any(), any(), any(), any(), any());
    }

    /**
     * 同批父子对象引用不应阻止回滚，并必须按子对象到父对象的逆依赖顺序删除。
     */
    @Test
    void shouldRollbackBatchInternalReferencesInReverseDependencyOrder() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, customerMapper,
                contactMapper, mock(LeadMapper.class), mock(TenantImportAuditService.class),
                mock(TenantActionPermissionService.class));
        TenantImportJob job = job(84L,
                "{\"createdRecords\":["
                        + "{\"objectType\":\"customer\",\"objectId\":501},"
                        + "{\"objectType\":\"contact\",\"objectId\":701}]}");
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(701L, 88L, 501L, "批内联系人", null, "13800000001", null, true)));
        when(contactMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        when(customerMapper.delete(any(QueryWrapper.class))).thenReturn(1);

        Map<String, Object> preview = service.previewRollback(88L, 10L, "admin", 84L);
        Map<String, Object> result = service.rollbackJob(88L, 10L, "admin", 84L, confirmed(preview));

        assertEquals(2, result.get("rolledBackCount"));
        org.mockito.InOrder order = inOrder(contactMapper, customerMapper);
        order.verify(contactMapper).delete(any(QueryWrapper.class));
        order.verify(customerMapper).delete(any(QueryWrapper.class));
    }

    /**
     * 根级和 summary 重复记录同一对象时只能删除一次，避免第二次删除影响行数为零导致整批回滚失败。
     */
    @Test
    void shouldDeduplicateCreatedRecordsBeforeRollback() {
        TenantImportJobMapper jobMapper = mock(TenantImportJobMapper.class);
        TenantImportBatchMapper batchMapper = mock(TenantImportBatchMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantImportRollbackService service = service(jobMapper, batchMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), leadMapper, mock(TenantImportAuditService.class),
                mock(TenantActionPermissionService.class));
        TenantImportJob job = job(85L,
                "{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}],"
                        + "\"summary\":{\"createdRecords\":[{\"objectType\":\"lead\",\"objectId\":801}]}}");
        when(jobMapper.selectOne(any(QueryWrapper.class))).thenReturn(job);
        when(batchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(leadMapper.delete(any(QueryWrapper.class))).thenReturn(1);

        Map<String, Object> preview = service.previewRollback(88L, 10L, "admin", 85L);
        Map<String, Object> result = service.rollbackJob(88L, 10L, "admin", 85L, confirmed(preview));

        assertEquals(1, result.get("rolledBackCount"));
        verify(leadMapper, times(1)).delete(any(QueryWrapper.class));
    }

    /**
     * 构造导入任务。
     */
    private TenantImportJob job(Long jobId, String importResultJson) {
        return new TenantImportJob(jobId, 88L, "batch", "batch.csv", 100L, null,
                TenantImportJobService.STATUS_IMPORT_SUCCESS, null, importResultJson, 10L);
    }

    /**
     * 构造回滚确认请求体。
     */
    private Map<String, Object> confirmed(Map<String, Object> preview) {
        return row("confirmAction", "ROLLBACK_IMPORT_JOB", "confirmedPreview", preview);
    }

    /**
     * 构造带伪造前端额外编号的确认体，服务层必须忽略这些编号。
     */
    private Map<String, Object> confirmedWithExtraFrontendIds(Map<String, Object> preview) {
        return row("confirmAction", "ROLLBACK_IMPORT_JOB", "confirmedPreview", preview,
                "createdRecords", Collections.singletonList(row("objectType", "lead", "objectId", 999L)));
    }

    /**
     * 构造测试 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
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
