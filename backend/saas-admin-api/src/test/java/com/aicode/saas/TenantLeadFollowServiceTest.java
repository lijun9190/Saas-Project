package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantLeadFollowService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索跟进服务测试，验证线索跟进记录和跟进待办从旧控制台门面迁入独立领域服务。
 */
class TenantLeadFollowServiceTest {

    /**
     * 验证查询线索跟进记录会先按当前租户和最小负责人权限读取线索，再读取当前租户的跟进记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantLeadFollowRecordsWithinTenantAndOwnerScope() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 10L));
        when(leadFollowRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new LeadFollowRecord(701L, 88L, 301L, 10L, "phone", "电话沟通")
        ));
        TenantLeadFollowService service = new TenantLeadFollowService(provider(leadMapper), missingProvider());
        service.setLeadFollowRecordMapper(leadFollowRecordMapper);

        List<Map<String, Object>> records = service.tenantLeadFollowRecords(88L, 301L, 10L, "member");

        assertEquals(1, records.size());
        assertEquals(701L, records.get(0).get("id"));
        assertEquals(88L, records.get(0).get("tenantId"));
        assertEquals(301L, records.get(0).get("leadId"));
        ArgumentCaptor<QueryWrapper> leadQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectOne(leadQueryCaptor.capture());
        String leadSqlSegment = leadQueryCaptor.getValue().getSqlSegment();
        assertTrue(leadSqlSegment.contains("tenant_id"));
        assertTrue(leadSqlSegment.contains("owner_user_id"));
        assertTrue(leadQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(leadQueryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        ArgumentCaptor<QueryWrapper> recordQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadFollowRecordMapper).selectList(recordQueryCaptor.capture());
        assertTrue(recordQueryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(recordQueryCaptor.getValue().getSqlSegment().contains("lead_id"));
    }

    /**
     * 验证新增线索跟进记录时复用当前未完成任务并按租户条件更新，避免同一线索产生重复待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRescheduleExistingPendingLeadFollowTaskInsteadOfCreatingDuplicate() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        LocalDateTime oldDueAt = LocalDateTime.now().plusDays(1);
        LocalDateTime nextFollowAt = LocalDateTime.now().plusDays(3);
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "线索跟进记录设置的下次沟通时间", oldDueAt);
        FollowTask completedTask = new FollowTask(802L, 88L, 20L, "lead", 301L,
                "历史线索任务", "已完成任务不应被改期", LocalDateTime.now().minusDays(1));
        completedTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask foreignTenantTask = new FollowTask(803L, 99L, 20L, "lead", 301L,
                "其他租户任务", "防御异常 Mapper 返回", oldDueAt);
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                pendingTask, completedTask, foreignTenantTask
        ));
        TenantLeadFollowService service = new TenantLeadFollowService(provider(leadMapper), provider(auditLogMapper));
        service.setLeadFollowRecordMapper(leadFollowRecordMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantActivitySyncService(activitySyncService);

        service.createTenantLeadFollowRecord(88L, 10L, 301L, map(
                "followType", "phone",
                "content", "客户希望三天后再沟通",
                "nextFollowAt", nextFollowAt.toString()
        ));

        verify(followTaskMapper, never()).insert(any(FollowTask.class));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), wrapperCaptor.capture());
        assertEquals(801L, taskCaptor.getValue().getId());
        assertEquals("pending", taskCaptor.getValue().getStatus());
        assertEquals(nextFollowAt, taskCaptor.getValue().getDueAt());
        assertTrue(wrapperCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(wrapperCaptor.getValue().getSqlSegment().contains("id"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, times(2)).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(log -> "follow_task.rescheduled".equals(log.getAction())
                        && log.getDetail().contains("301")
                        && log.getDetail().contains("801")));
        verify(activitySyncService).syncLeadFollowRecord(any(Lead.class), any(LeadFollowRecord.class));
        verify(activitySyncService).syncFollowTask(any(FollowTask.class), org.mockito.Mockito.eq(10L));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
