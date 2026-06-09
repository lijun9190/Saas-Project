package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PlatformTenantOpsNoteMapper;
import com.aicode.saas.module.tenant.mapper.PlatformTenantOpsTodoMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PlatformTenantOpsNote;
import com.aicode.saas.module.tenant.model.PlatformTenantOpsTodo;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantOpsNoteService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户运营备注服务测试，验证备注、跟进待办和平台审计保持在平台运营域内。
 */
class PlatformTenantOpsNoteServiceTest {

    /**
     * 验证平台运营新增备注会写入平台备注表，并根据下一步跟进时间生成平台待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePlatformOpsNoteAndFollowTodoWithoutWritingTenantCrmNote() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        doAnswer(invocation -> {
            setId(invocation.getArgument(0), 501L);
            return 1;
        }).when(noteMapper).insert(any(PlatformTenantOpsNote.class));
        doAnswer(invocation -> {
            setId(invocation.getArgument(0), 601L);
            return 1;
        }).when(todoMapper).insert(any(PlatformTenantOpsTodo.class));
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                auditLogMapper, rbacPermissionService);
        LocalDateTime nextFollowAt = LocalDateTime.now().plusDays(1).withNano(0);

        Map<String, Object> result = service.createOpsNote(2L, "platform", "platform_operator", 88L,
                map("noteType", "delivery_issue",
                        "content", "管理员培训排期需要协调",
                        "issue", "管理员未确认培训时间",
                        "result", "已约定周二电话沟通",
                        "nextFollowAt", String.valueOf(nextFollowAt)));

        assertEquals(501L, result.get("noteId"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals("delivery_issue", result.get("noteType"));
        assertEquals("管理员培训排期需要协调", result.get("content"));
        assertFalse(result.containsKey("customerId"));
        assertFalse(result.containsKey("customerNoteId"));
        assertEquals(601L, ((Map<String, Object>) result.get("todo")).get("todoId"));
        assertEquals("pending", ((Map<String, Object>) result.get("todo")).get("status"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<PlatformTenantOpsNote> noteCaptor = ArgumentCaptor.forClass(PlatformTenantOpsNote.class);
        verify(noteMapper).insert(noteCaptor.capture());
        PlatformTenantOpsNote note = noteCaptor.getValue();
        assertEquals(88L, note.getTenantId());
        assertEquals(2L, note.getCreatedByUserId());
        assertEquals("管理员未确认培训时间", note.getIssue());
        assertFalse(note.isDeleted());

        ArgumentCaptor<PlatformTenantOpsTodo> todoCaptor = ArgumentCaptor.forClass(PlatformTenantOpsTodo.class);
        verify(todoMapper).insert(todoCaptor.capture());
        PlatformTenantOpsTodo todo = todoCaptor.getValue();
        assertEquals(88L, todo.getTenantId());
        assertEquals(501L, todo.getNoteId());
        assertEquals(2L, todo.getOwnerUserId());
        assertEquals(nextFollowAt, todo.getDueAt());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.atLeastOnce()).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(audit -> "tenant.ops_note_created".equals(audit.getAction())
                        && audit.getDetail().contains("internalOnly=true")
                        && !audit.getDetail().contains("管理员培训排期需要协调")
                        && !audit.getDetail().contains("敏感企业")));
    }

    /**
     * 验证租户侧角色不能读写平台运营备注，服务必须在触碰数据前拒绝。
     */
    @Test
    void shouldRejectTenantScopeBeforeTouchingOpsNotes() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                auditLogMapper, mock(RbacPermissionService.class));

        assertThrows(AccessDeniedException.class, () -> service.createOpsNote(2L, "tenant", "owner", 88L,
                map("content", "租户侧误调用")));
        assertThrows(AccessDeniedException.class, () -> service.opsNotes("tenant", "owner", 88L));

        verify(tenantMapper, never()).selectById(any());
        verify(noteMapper, never()).insert(any(PlatformTenantOpsNote.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证备注内容命中密码、Token、密钥或凭据关键词时直接拒绝落库。
     */
    @Test
    void shouldRejectCredentialLikeOpsNoteContent() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                auditLogMapper, mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createOpsNote(2L, "platform", "platform_admin",
                88L, map("content", "客户发来 token=abc123，等待处理")));

        verify(noteMapper, never()).insert(any(PlatformTenantOpsNote.class));
        verify(todoMapper, never()).insert(any(PlatformTenantOpsTodo.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证默认备注列表会过滤软删除记录，避免已删除备注继续出现在运营视图。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListOnlyActiveOpsNotesByDefault() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        PlatformTenantOpsNote active = new PlatformTenantOpsNote(501L, 88L, "follow_up",
                "本周安排复盘", "待确认复盘时间", "已发送议程",
                LocalDateTime.parse("2026-06-09T10:00:00"), 2L);
        PlatformTenantOpsNote deleted = new PlatformTenantOpsNote(502L, 88L, "follow_up",
                "已删除备注", null, null, null, 2L);
        deleted.markDeleted(2L, LocalDateTime.now());
        when(noteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(active, deleted));
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        List<Map<String, Object>> rows = service.opsNotes("platform", "platform_operator", 88L);

        assertEquals(1, rows.size());
        assertEquals(501L, rows.get(0).get("noteId"));
        assertFalse(String.valueOf(rows).contains("已删除备注"));
        assertFalse(String.valueOf(rows).contains("customerId"));
    }

    /**
     * 验证运营备注软删除只更新删除标记，并写入平台侧审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSoftDeleteOpsNoteAndWriteAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        when(noteMapper.selectOne(any(QueryWrapper.class))).thenReturn(new PlatformTenantOpsNote(501L, 88L,
                "follow_up", "待删除备注", null, null, null, 2L));
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                auditLogMapper, mock(RbacPermissionService.class));

        Map<String, Object> result = service.deleteOpsNote(3L, "platform", "platform_operator", 88L, 501L);

        assertEquals(501L, result.get("noteId"));
        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<PlatformTenantOpsNote> deletedCaptor = ArgumentCaptor.forClass(PlatformTenantOpsNote.class);
        verify(noteMapper).updateById(deletedCaptor.capture());
        assertTrue(deletedCaptor.getValue().isDeleted());
        assertEquals(3L, deletedCaptor.getValue().getDeletedBy());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("tenant.ops_note_deleted", auditCaptor.getValue().getAction());
        assertFalse(auditCaptor.getValue().getDetail().contains("待删除备注"));
    }

    /**
     * 验证更新同一备注的下一步跟进时间只同步既有待办，不重复生成待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateExistingTodoWhenReschedulingNoteFollowTime() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        PlatformTenantOpsNote note = new PlatformTenantOpsNote(501L, 88L, "follow_up",
                "待更新备注", null, null, LocalDateTime.parse("2026-06-09T10:00:00"), 2L);
        PlatformTenantOpsTodo todo = new PlatformTenantOpsTodo(601L, 88L, 501L, 2L,
                "跟进租户运营备注", "待更新备注", LocalDateTime.parse("2026-06-09T10:00:00"));
        when(noteMapper.selectOne(any(QueryWrapper.class))).thenReturn(note);
        when(todoMapper.selectOne(any(QueryWrapper.class))).thenReturn(todo);
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        Map<String, Object> result = service.updateNextFollowAt(2L, "platform", "platform_operator", 88L,
                501L, map("nextFollowAt", "2026-06-10T11:30:00"));

        assertEquals(LocalDateTime.parse("2026-06-10T11:30:00"), result.get("nextFollowAt"));
        verify(todoMapper, never()).insert(any(PlatformTenantOpsTodo.class));
        verify(todoMapper).updateById(todo);
        assertEquals(LocalDateTime.parse("2026-06-10T11:30:00"), todo.getDueAt());
        assertEquals("pending", todo.getStatus());
    }

    /**
     * 验证平台待办列表支持逾期、已完成和已取消筛选，逾期只在平台后台计算展示。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterOpsTodosByCompletedCanceledAndOverdueStatus() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        PlatformTenantOpsTodo overdue = new PlatformTenantOpsTodo(601L, 88L, 501L, 2L,
                "跟进租户运营备注", "逾期备注", LocalDateTime.parse("2026-06-01T09:00:00"));
        PlatformTenantOpsTodo completed = new PlatformTenantOpsTodo(602L, 88L, 502L, 2L,
                "跟进租户运营备注", "已完成备注", LocalDateTime.parse("2026-06-09T09:00:00"));
        completed.complete(3L, LocalDateTime.parse("2026-06-08T12:00:00"));
        PlatformTenantOpsTodo canceled = new PlatformTenantOpsTodo(603L, 88L, 503L, 2L,
                "跟进租户运营备注", "已取消备注", LocalDateTime.parse("2026-06-09T09:00:00"));
        canceled.cancel(3L, LocalDateTime.parse("2026-06-08T12:30:00"));
        when(todoMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(overdue, completed, canceled));
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertEquals(601L, service.opsTodos("platform", "platform_operator", 88L, "overdue",
                LocalDateTime.parse("2026-06-08T09:00:00")).get(0).get("todoId"));
        assertEquals(602L, service.opsTodos("platform", "platform_operator", 88L, "completed",
                LocalDateTime.parse("2026-06-08T09:00:00")).get(0).get("todoId"));
        assertEquals(603L, service.opsTodos("platform", "platform_operator", 88L, "canceled",
                LocalDateTime.parse("2026-06-08T09:00:00")).get(0).get("todoId"));
    }

    /**
     * 验证平台运营可完成待办，完成动作只更新平台待办表并写审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCompletePlatformOpsTodo() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformTenantOpsNoteMapper noteMapper = mock(PlatformTenantOpsNoteMapper.class);
        PlatformTenantOpsTodoMapper todoMapper = mock(PlatformTenantOpsTodoMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业"));
        PlatformTenantOpsTodo todo = new PlatformTenantOpsTodo(601L, 88L, 501L, 2L,
                "跟进租户运营备注", "待完成备注", LocalDateTime.parse("2026-06-09T09:00:00"));
        when(todoMapper.selectOne(any(QueryWrapper.class))).thenReturn(todo);
        PlatformTenantOpsNoteService service = opsNoteService(tenantMapper, noteMapper, todoMapper,
                auditLogMapper, mock(RbacPermissionService.class));

        Map<String, Object> result = service.completeTodo(3L, "platform", "platform_operator", 88L, 601L);

        assertEquals("completed", result.get("status"));
        verify(todoMapper).updateById(todo);
        assertEquals("completed", todo.getStatus());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 创建运营备注服务测试实例。
     */
    private PlatformTenantOpsNoteService opsNoteService(TenantMapper tenantMapper,
                                                        PlatformTenantOpsNoteMapper noteMapper,
                                                        PlatformTenantOpsTodoMapper todoMapper,
                                                        AuditLogMapper auditLogMapper,
                                                        RbacPermissionService rbacPermissionService) {
        return new PlatformTenantOpsNoteService(provider(tenantMapper), provider(noteMapper), provider(todoMapper),
                provider(auditLogMapper), rbacPermissionService);
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 通过反射模拟 MyBatis-Plus 回填自增主键，保持单元测试不依赖真实数据库。
     */
    private void setId(Object target, Long id) throws Exception {
        Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, id);
    }

    /**
     * 构造测试用 Map，保持请求体表达简洁稳定。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
