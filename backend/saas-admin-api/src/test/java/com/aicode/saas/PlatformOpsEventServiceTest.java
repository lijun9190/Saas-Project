package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.aicode.saas.service.PlatformOpsEventService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Locale;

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
