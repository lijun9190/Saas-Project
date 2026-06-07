package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.aicode.saas.service.PlatformOpsEventService;
import com.aicode.saas.service.PlatformOpsTaskFailureService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台任务失败聚合服务测试，验证任务失败统一收敛为脱敏平台异常事件并可按聚合维度查询。
 */
class PlatformOpsTaskFailureServiceTest {

    /**
     * 验证自动化、导出、初始化和文件清理失败都会写入平台异常事件且不保留敏感摘要。
     */
    @Test
    void shouldRecordSupportedTaskFailuresAsSanitizedOpsEvents() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        when(eventMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        AtomicLong idSequence = new AtomicLong(801L);
        doAnswer(invocation -> {
            PlatformOpsEvent event = invocation.getArgument(0);
            setId(event, idSequence.getAndIncrement());
            return 1;
        }).when(eventMapper).insert(any(PlatformOpsEvent.class));
        PlatformOpsTaskFailureService service = taskFailureService(eventMapper);
        LocalDateTime failedAt = LocalDateTime.parse("2026-06-07T10:00:00");

        service.recordAutomationFailure(88L, "renewal_notice",
                "客户名称=上海敏感公司 token=abc123 C:\\tenant\\88\\renewal.txt", "critical", failedAt);
        service.recordReportExportFailure(88L, "customer_report",
                "导出失败 /tenant/88/customer.csv password=secret 客户名称=上海敏感公司", failedAt.plusMinutes(1));
        service.recordTenantInitializationFailure(88L, "crm-v1",
                "初始化失败 jdbc:mysql://127.0.0.1/app?password=secret", failedAt.plusMinutes(2));
        service.recordFileCleanupFailure(88L, "attachment_tmp",
                "清理失败 D:\\storage\\tenant\\88\\secret.pdf bearer abc123", failedAt.plusMinutes(3));

        ArgumentCaptor<PlatformOpsEvent> eventCaptor = ArgumentCaptor.forClass(PlatformOpsEvent.class);
        verify(eventMapper, org.mockito.Mockito.times(4)).insert(eventCaptor.capture());
        List<PlatformOpsEvent> events = eventCaptor.getAllValues();
        assertEquals("automation", events.get(0).getModule());
        assertEquals("automation_failed", events.get(0).getEventType());
        assertEquals("critical", events.get(0).getSeverity());
        assertEquals("report_export", events.get(1).getModule());
        assertEquals("report_export_failed", events.get(1).getEventType());
        assertEquals("warning", events.get(1).getSeverity());
        assertEquals("tenant_initialization", events.get(2).getModule());
        assertEquals("tenant_initialization_failed", events.get(2).getEventType());
        assertEquals("critical", events.get(2).getSeverity());
        assertEquals("file_cleanup", events.get(3).getModule());
        assertEquals("file_cleanup_failed", events.get(3).getEventType());
        assertEquals("warning", events.get(3).getSeverity());
        for (PlatformOpsEvent event : events) {
            assertEquals(88L, event.getTenantId());
            assertEquals("pending", event.getStatus());
            assertSanitized(event.getSummary());
        }
    }

    /**
     * 验证任务失败列表支持按租户、模块、时间窗口和严重级别查询，并只返回脱敏聚合字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryTaskFailuresByTenantModuleWindowAndSeverity() {
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        when(eventMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PlatformOpsEvent(801L, 88L, "automation", "automation_failed", "critical",
                        "pending", "自动化执行失败，ruleCode=renewal_notice，reason=执行超时",
                        "fingerprint-a",
                        LocalDateTime.parse("2026-06-07T09:00:00"),
                        LocalDateTime.parse("2026-06-07T10:00:00"),
                        3),
                new PlatformOpsEvent(802L, 88L, "report_export", "report_export_failed", "warning",
                        "processing", "报表导出失败，reportType=customer_report，reason=异常摘要已脱敏",
                        "fingerprint-b",
                        LocalDateTime.parse("2026-06-07T11:00:00"),
                        LocalDateTime.parse("2026-06-07T11:05:00"),
                        1)));
        PlatformOpsTaskFailureService service = taskFailureService(eventMapper);

        List<Map<String, Object>> rows = service.taskFailures(88L, "automation", "critical",
                LocalDateTime.parse("2026-06-07T00:00:00"),
                LocalDateTime.parse("2026-06-08T00:00:00"));

        assertEquals(2, rows.size());
        assertEquals(801L, rows.get(0).get("eventId"));
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("automation", rows.get(0).get("module"));
        assertEquals("critical", rows.get(0).get("severity"));
        assertEquals(3, rows.get(0).get("occurrenceCount"));
        assertFalse(rows.get(0).containsKey("summaryFingerprint"));
        assertFalse(rows.get(0).containsKey("rawDetail"));
        assertFalse(String.valueOf(rows).contains("fingerprint-a"));

        ArgumentCaptor<QueryWrapper<PlatformOpsEvent>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(eventMapper).selectList(queryCaptor.capture());
        String querySql = queryCaptor.getValue().getTargetSql().toLowerCase(Locale.ROOT);
        assertTrue(querySql.contains("tenant_id"));
        assertTrue(querySql.contains("module"));
        assertTrue(querySql.contains("severity"));
        assertTrue(querySql.contains("last_occurred_at"));
    }

    /**
     * 创建任务失败聚合服务测试实例。
     */
    private PlatformOpsTaskFailureService taskFailureService(PlatformOpsEventMapper eventMapper) {
        PlatformOpsEventService eventService = new PlatformOpsEventService(provider(eventMapper));
        return new PlatformOpsTaskFailureService(eventService, provider(eventMapper));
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
     * 断言任务失败摘要不包含租户业务明细、路径、凭据或连接串。
     */
    private void assertSanitized(String summary) {
        String lowered = summary.toLowerCase(Locale.ROOT);
        assertFalse(summary.contains("上海敏感公司"));
        assertFalse(summary.contains("客户名称"));
        assertFalse(summary.contains("C:\\"));
        assertFalse(summary.contains("D:\\"));
        assertFalse(summary.contains("/tenant/88"));
        assertFalse(lowered.contains("jdbc:mysql"));
        assertFalse(lowered.contains("password"));
        assertFalse(lowered.contains("token"));
        assertFalse(lowered.contains("secret"));
        assertFalse(lowered.contains("bearer"));
    }
}
