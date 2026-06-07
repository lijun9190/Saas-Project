package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.PlatformOpsEventService;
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
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台异常事件服务测试，验证异常摘要脱敏、重复事件聚合和状态枚举约束。
 */
class PlatformOpsEventServiceTest {

    /**
     * 验证首次记录异常事件时写入脱敏摘要、指纹和待处理状态。
     */
    @Test
    void shouldInsertSanitizedPendingOpsEvent() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        when(eventMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            setId(invocation.getArgument(0), 701L);
            return 1;
        }).when(eventMapper).insert(any(PlatformOpsEvent.class));
        PlatformOpsEventService service = opsEventService(eventMapper);

        PlatformOpsEvent event = service.recordEvent(88L, "automation", "job_failed", "critical",
                "数据库连接失败 jdbc:mysql://127.0.0.1:3306/app password=secret token=secret-token "
                        + "C:\\tenant\\88\\secret.txt\n"
                        + "at com.aicode.saas.SecretJob.run(SecretJob.java:42)",
                LocalDateTime.parse("2026-06-07T10:15:00"));

        assertEquals(701L, event.getId());
        assertEquals(88L, event.getTenantId());
        assertEquals("automation", event.getModule());
        assertEquals("job_failed", event.getEventType());
        assertEquals("critical", event.getSeverity());
        assertEquals("pending", event.getStatus());
        assertEquals(1, event.getOccurrenceCount());
        assertEquals(LocalDateTime.parse("2026-06-07T10:15:00"), event.getFirstOccurredAt());
        assertEquals(LocalDateTime.parse("2026-06-07T10:15:00"), event.getLastOccurredAt());
        assertEquals(64, event.getSummaryFingerprint().length());
        assertSanitized(event.getSummary());

        ArgumentCaptor<PlatformOpsEvent> eventCaptor = ArgumentCaptor.forClass(PlatformOpsEvent.class);
        verify(eventMapper).insert(eventCaptor.capture());
        assertEquals(event.getSummaryFingerprint(), eventCaptor.getValue().getSummaryFingerprint());
        verify(eventMapper, never()).updateById(any(PlatformOpsEvent.class));
    }

    /**
     * 验证同一租户、模块、事件类型和摘要指纹的重复事件只更新计数和最近发生时间。
     */
    @Test
    void shouldAggregateDuplicateOpsEventBySummaryFingerprint() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        PlatformOpsEventService service = opsEventService(eventMapper);
        String rawSummary = "导出任务失败 /tenant/88/export.csv token=abc123";
        String sanitizedSummary = service.sanitizeSummary(rawSummary);
        String fingerprint = service.summaryFingerprint(sanitizedSummary);
        PlatformOpsEvent existing = new PlatformOpsEvent(701L, 88L, "export", "export_failed", "warning",
                "pending", sanitizedSummary, fingerprint,
                LocalDateTime.parse("2026-06-07T09:00:00"),
                LocalDateTime.parse("2026-06-07T09:00:00"),
                2);
        when(eventMapper.selectOne(any(QueryWrapper.class))).thenReturn(existing);

        PlatformOpsEvent event = service.recordEvent(88L, "export", "export_failed", "critical", rawSummary,
                LocalDateTime.parse("2026-06-07T11:30:00"));

        assertEquals(701L, event.getId());
        assertEquals(3, event.getOccurrenceCount());
        assertEquals("critical", event.getSeverity());
        assertEquals("pending", event.getStatus());
        assertEquals(LocalDateTime.parse("2026-06-07T09:00:00"), event.getFirstOccurredAt());
        assertEquals(LocalDateTime.parse("2026-06-07T11:30:00"), event.getLastOccurredAt());
        assertEquals(fingerprint, event.getSummaryFingerprint());
        assertSanitized(event.getSummary());
        verify(eventMapper).updateById(existing);
        verify(eventMapper, never()).insert(any(PlatformOpsEvent.class));
    }

    /**
     * 验证平台异常事件状态只允许待处理、处理中、已处理和忽略四类持久化值。
     */
    @Test
    void shouldSupportOnlyExpectedOpsEventStatuses() {
        assertTrue(PlatformOpsEvent.isSupportedStatus("pending"));
        assertTrue(PlatformOpsEvent.isSupportedStatus("processing"));
        assertTrue(PlatformOpsEvent.isSupportedStatus("resolved"));
        assertTrue(PlatformOpsEvent.isSupportedStatus("ignored"));
        assertFalse(PlatformOpsEvent.isSupportedStatus("closed"));

        PlatformOpsEvent event = new PlatformOpsEvent(701L, 88L, "automation", "job_failed", "warning",
                "pending", "任务失败", "abc",
                LocalDateTime.parse("2026-06-07T09:00:00"),
                LocalDateTime.parse("2026-06-07T09:00:00"),
                1);
        event.markStatus("processing", LocalDateTime.parse("2026-06-07T09:30:00"));
        assertEquals("processing", event.getStatus());
        assertThrows(IllegalArgumentException.class,
                () -> event.markStatus("closed", LocalDateTime.parse("2026-06-07T10:00:00")));
    }

    /**
     * 验证平台角色可处理异常事件，处理人、处理时间、脱敏备注和平台审计都会落地。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldHandleOpsEventStatusWithPermissionAuditAndSanitizedRemark() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOpsEvent event = new PlatformOpsEvent(701L, 88L, "automation", "job_failed", "critical",
                "pending", "自动化失败", "abc",
                LocalDateTime.parse("2026-06-07T09:00:00"),
                LocalDateTime.parse("2026-06-07T09:00:00"),
                1);
        when(eventMapper.selectById(701L)).thenReturn(event);
        PlatformOpsEventService service = new PlatformOpsEventService(provider(eventMapper), provider(auditLogMapper),
                rbacPermissionService);

        Map<String, Object> row = service.handleEvent(2L, "platform", "platform_operator", 701L,
                "resolved", "已完成人工处理，原因=自动化规则超时");

        assertEquals("resolved", row.get("status"));
        assertEquals(2L, row.get("handledByUserId"));
        assertNotNull(row.get("handledAt"));
        assertEquals("已完成人工处理，原因=自动化规则超时", row.get("handlingRemark"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
        ArgumentCaptor<PlatformOpsEvent> eventCaptor = ArgumentCaptor.forClass(PlatformOpsEvent.class);
        verify(eventMapper).updateById(eventCaptor.capture());
        assertEquals("resolved", eventCaptor.getValue().getStatus());
        assertEquals(2L, eventCaptor.getValue().getHandledByUserId());
        assertNotNull(eventCaptor.getValue().getHandledAt());
        assertEquals("已完成人工处理，原因=自动化规则超时", eventCaptor.getValue().getHandlingRemark());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("platform.ops_event_handled", auditCaptor.getValue().getAction());
        assertEquals(null, auditCaptor.getValue().getTenantId());
        assertEquals(2L, auditCaptor.getValue().getActorUserId());
        assertEquals("platform_ops_event", auditCaptor.getValue().getObjectType());
        assertEquals(701L, auditCaptor.getValue().getObjectId());
        assertFalse(auditCaptor.getValue().getDetail().contains("自动化失败"));
    }

    /**
     * 验证平台只读异常事件摘要只返回聚合字段，不暴露异常摘要、指纹、路径、连接串或处置备注。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildActiveOpsEventSummaryRowsWithoutSensitiveDetails() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOpsEvent first = new PlatformOpsEvent(701L, 88L, "automation", "job_failed", "critical",
                "pending", "任务失败 jdbc:mysql://127.0.0.1/app token=abc /tenant/88/export.csv", "fingerprint-1",
                LocalDateTime.parse("2026-06-08T08:00:00"),
                LocalDateTime.parse("2026-06-08T09:00:00"), 2);
        PlatformOpsEvent second = new PlatformOpsEvent(702L, 88L, "automation", "job_failed", "critical",
                "pending", "任务失败 password=secret", "fingerprint-2",
                LocalDateTime.parse("2026-06-08T08:30:00"),
                LocalDateTime.parse("2026-06-08T09:30:00"), 3);
        PlatformOpsEvent resolved = new PlatformOpsEvent(703L, 88L, "export", "report_export_failed", "warning",
                "resolved", "已关闭异常 secret=closed", "fingerprint-3",
                LocalDateTime.parse("2026-06-08T07:00:00"),
                LocalDateTime.parse("2026-06-08T07:30:00"), 1);
        when(eventMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(first, second, resolved));
        PlatformOpsEventService service = new PlatformOpsEventService(provider(eventMapper), provider(auditLogMapper),
                rbacPermissionService);

        List<Map<String, Object>> rows = service.eventSummaryRows("platform", "platform_operator");

        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertEquals(88L, row.get("tenantId"));
        assertEquals("automation", row.get("module"));
        assertEquals("critical", row.get("severity"));
        assertEquals("pending", row.get("status"));
        assertEquals(2L, row.get("eventCount"));
        assertEquals(5L, row.get("occurrenceCount"));
        assertEquals("2026-06-08T09:30", row.get("latestAt"));
        assertEquals("increasing", row.get("trend"));
        assertEquals("优先处理高严重级别异常事件并跟进重复发生原因", row.get("suggestedAction"));
        String serialized = String.valueOf(rows).toLowerCase(Locale.ROOT);
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("/tenant/88"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("secret"));
        assertFalse(serialized.contains("fingerprint"));
        assertFalse(serialized.contains("summary"));
        assertFalse(serialized.contains("remark"));
        assertFalse(serialized.contains("resolved"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<QueryWrapper<PlatformOpsEvent>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(eventMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getTargetSql().toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("status"));
        assertTrue(sql.contains("severity"));
        assertTrue(sql.contains("last_occurred_at"));
        assertTrue(sql.contains("order by"));
        assertTrue(sql.contains("limit"));
    }

    /**
     * 验证租户角色不能处理平台异常事件，服务必须在触碰数据前拒绝。
     */
    @Test
    void shouldRejectTenantScopeBeforeHandlingOpsEvent() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOpsEventService service = new PlatformOpsEventService(provider(eventMapper), provider(auditLogMapper),
                rbacPermissionService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.handleEvent(10L, "tenant", "tenant_admin", 701L, "processing", "租户误操作"));

        assertEquals("当前角色无权处理平台异常事件", exception.getMessage());
        verify(eventMapper, never()).selectById(any());
        verify(eventMapper, never()).updateById(any(PlatformOpsEvent.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证租户角色不能读取平台异常事件摘要，服务必须在触碰数据前拒绝。
     */
    @Test
    void shouldRejectTenantScopeBeforeReadingOpsEventSummary() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOpsEventService service = new PlatformOpsEventService(provider(eventMapper), provider(auditLogMapper),
                rbacPermissionService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.eventSummaryRows("tenant", "tenant_admin"));

        assertEquals("当前角色无权访问平台异常事件摘要", exception.getMessage());
        verify(eventMapper, never()).selectList(any(QueryWrapper.class));
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 验证处理备注命中连接串、路径、密码或 Token 时拒绝落库。
     */
    @Test
    void shouldRejectSensitiveHandlingRemarkBeforeUpdatingOpsEvent() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(eventMapper.selectById(701L)).thenReturn(new PlatformOpsEvent(701L, 88L, "automation",
                "job_failed", "critical", "pending", "自动化失败", "abc",
                LocalDateTime.parse("2026-06-07T09:00:00"),
                LocalDateTime.parse("2026-06-07T09:00:00"), 1));
        PlatformOpsEventService service = new PlatformOpsEventService(provider(eventMapper), provider(auditLogMapper),
                rbacPermissionService);

        assertThrows(IllegalArgumentException.class, () -> service.handleEvent(2L, "platform",
                "platform_operator", 701L, "ignored",
                "忽略，token=abc jdbc:mysql://127.0.0.1/app?password=secret C:\\tenant\\88\\secret.txt"));

        verify(eventMapper, never()).updateById(any(PlatformOpsEvent.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 创建异常事件服务测试实例。
     */
    private PlatformOpsEventService opsEventService(PlatformOpsEventMapper eventMapper) {
        return new PlatformOpsEventService(provider(eventMapper));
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
     * 断言异常摘要不包含连接串、路径、凭据、堆栈或 SQL 明细。
     */
    private void assertSanitized(String summary) {
        String lowered = summary.toLowerCase(Locale.ROOT);
        assertFalse(lowered.contains("jdbc:mysql"));
        assertFalse(lowered.contains("password"));
        assertFalse(lowered.contains("token"));
        assertFalse(lowered.contains("secret"));
        assertFalse(lowered.contains("select *"));
        assertFalse(summary.contains("C:\\"));
        assertFalse(summary.contains("/tenant/88"));
        assertFalse(summary.contains("at com.aicode"));
    }
}
