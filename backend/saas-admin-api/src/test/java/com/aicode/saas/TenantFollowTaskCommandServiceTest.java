package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantFollowTaskCommandService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户跟进任务命令服务测试，验证手动任务创建和任务状态流转从旧控制台门面迁入独立领域服务。
 */
class TenantFollowTaskCommandServiceTest {

    /**
     * 验证普通成员创建跟进任务时忽略前端伪造租户和负责人，只使用服务端当前销售身份。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantFollowTaskWithinCurrentTenantAndIgnoreForgedOwnerForMember() {
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L))
                .thenReturn(new UserAccount(20L, "销售A", "sales-a@example.com", "[REDACTED]"));
        doAnswer(invocation -> {
            FollowTask inserted = invocation.getArgument(0);
            ReflectionTestUtils.setField(inserted, "id", 801L);
            return 1;
        }).when(followTaskMapper).insert(any(FollowTask.class));
        TenantFollowTaskCommandService service = new TenantFollowTaskCommandService(provider(followTaskMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), provider(auditLogMapper));
        service.setTenantActivitySyncService(activitySyncService);

        Map<String, Object> result = service.createTenantFollowTask(88L, 20L, "member", map(
                "tenantId", 999L,
                "ownerUserId", 999L,
                "sourceType", "customer",
                "sourceId", 501L,
                "title", "联系重点客户",
                "content", "确认续费意向",
                "dueAt", "2026-06-01T09:30:00"
        ));

        assertEquals(801L, result.get("id"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals(20L, result.get("ownerUserId"));
        assertEquals("customer", result.get("sourceType"));
        assertEquals(501L, result.get("sourceId"));
        ArgumentCaptor<QueryWrapper> memberQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(tenantMemberMapper).selectOne(memberQueryCaptor.capture());
        assertTenantScoped(memberQueryCaptor.getValue(), 88L);
        assertTrue(memberQueryCaptor.getValue().getSqlSegment().contains("user_id"));
        assertTrue(memberQueryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("pending", task.getStatus());
        assertEquals(LocalDateTime.parse("2026-06-01T09:30:00"), task.getDueAt());
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(activitySyncService).syncFollowTask(any(FollowTask.class), org.mockito.Mockito.eq(20L));
    }

    /**
     * 验证完成任务时按当前租户和负责人权限读取，并带租户和任务编号条件更新。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteTenantFollowTaskWithTenantScopedConditionAndAudit() {
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        FollowTask task = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "需要电话沟通", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        TenantFollowTaskCommandService service = new TenantFollowTaskCommandService(provider(followTaskMapper),
                missingProvider(), missingProvider(), provider(auditLogMapper));
        service.setTenantActivitySyncService(activitySyncService);

        Map<String, Object> result = service.completeTenantFollowTask(88L, 20L, "member", 801L);

        assertEquals("completed", result.get("status"));
        ArgumentCaptor<QueryWrapper> readQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).selectOne(readQueryCaptor.capture());
        assertTenantScoped(readQueryCaptor.getValue(), 88L);
        assertTrue(readQueryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> updateQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), updateQueryCaptor.capture());
        assertEquals("completed", taskCaptor.getValue().getStatus());
        assertTenantScoped(updateQueryCaptor.getValue(), 88L);
        assertTrue(updateQueryCaptor.getValue().getParamNameValuePairs().containsValue(801L));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(activitySyncService).syncFollowTask(any(FollowTask.class), org.mockito.Mockito.eq(20L));
    }

    /**
     * 验证延期任务必须使用未来截止时间，并按当前租户和任务编号条件更新。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPostponeTenantFollowTaskWithTenantScopedCondition() {
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        FollowTask task = new FollowTask(801L, 88L, 20L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);
        TenantFollowTaskCommandService service = new TenantFollowTaskCommandService(provider(followTaskMapper),
                missingProvider(), missingProvider(), missingProvider());

        service.postponeTenantFollowTask(88L, 20L, "member", 801L,
                map("dueAt", "2026-06-23T10:00:00", "tenantId", 999L));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> updateQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), updateQueryCaptor.capture());
        assertEquals(LocalDateTime.parse("2026-06-23T10:00:00"), taskCaptor.getValue().getDueAt());
        assertEquals("pending", taskCaptor.getValue().getStatus());
        assertTenantScoped(updateQueryCaptor.getValue(), 88L);
        assertTrue(updateQueryCaptor.getValue().getParamNameValuePairs().containsValue(801L));
    }

    /**
     * 验证关闭和重开任务都沿用当前租户边界，避免状态流转只按主键写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseAndReopenTenantFollowTaskWithTenantScopedCondition() {
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().plusDays(1));
        FollowTask closedTask = new FollowTask(801L, 88L, 20L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().plusDays(1));
        closedTask.close(LocalDateTime.now().minusHours(1));
        when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(pendingTask, closedTask);
        TenantFollowTaskCommandService service = new TenantFollowTaskCommandService(provider(followTaskMapper),
                missingProvider(), missingProvider(), provider(auditLogMapper));

        service.closeTenantFollowTask(88L, 20L, "member", 801L);
        service.reopenTenantFollowTask(88L, 20L, "member", 801L);

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> updateQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper, org.mockito.Mockito.times(2))
                .update(taskCaptor.capture(), updateQueryCaptor.capture());
        assertEquals("closed", taskCaptor.getAllValues().get(0).getStatus());
        assertEquals("pending", taskCaptor.getAllValues().get(1).getStatus());
        for (QueryWrapper wrapper : updateQueryCaptor.getAllValues()) {
            assertTenantScoped(wrapper, 88L);
            assertTrue(wrapper.getParamNameValuePairs().containsValue(801L));
        }
        verify(auditLogMapper, org.mockito.Mockito.times(2)).insert(any(AuditLog.class));
    }

    /**
     * 断言查询或更新条件包含 tenant_id 及当前租户值，防止写操作退化为跨租户主键操作。
     */
    private void assertTenantScoped(QueryWrapper<?> wrapper, Long tenantId) {
        assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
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
