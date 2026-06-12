package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.BackgroundTaskMapper;
import com.aicode.saas.module.crm.model.BackgroundTask;
import com.aicode.saas.service.TenantReportExportAuditService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户报表导出审计服务测试，验证任务持久化、租户范围和下载内容脱敏边界。
 */
class TenantReportExportAuditServiceTest {

    /**
     * 验证导出结果写入统一任务表，公开摘要不返回持久化内容。
     */
    @Test
    void shouldPersistDownloadableExportTask() {
        AuditLogMapper auditMapper = mock(AuditLogMapper.class);
        List<BackgroundTask> tasks = new ArrayList<>();
        BackgroundTaskMapper taskMapper = taskMapper(tasks);
        TenantReportExportAuditService service = service(auditMapper, taskMapper);

        Map<String, Object> task = service.recordSuccess(88L, 10L, "sales", "本月",
                "sales.csv", 2, Arrays.asList("phone"), "csv-content");

        assertTrue(String.valueOf(task.get("taskId")).startsWith("report-export-88-"));
        assertEquals("ready", task.get("downloadStatus"));
        assertFalse(task.containsKey("content"));
        assertEquals(1, tasks.size());
        assertEquals("csv-content", tasks.get(0).getResultContent());
    }

    /**
     * 验证持久化任务可在新服务实例中查询和下载，模拟服务重启后的读取行为。
     */
    @Test
    void shouldReadPersistedTaskAfterServiceRestart() {
        AuditLogMapper auditMapper = mock(AuditLogMapper.class);
        List<BackgroundTask> tasks = new ArrayList<>();
        BackgroundTaskMapper taskMapper = taskMapper(tasks);
        Map<String, Object> created = service(auditMapper, taskMapper).recordSuccess(
                88L, 10L, "sales", "本月", "sales.csv", 1,
                Arrays.asList("amountCent"), "csv-content");

        TenantReportExportAuditService restarted = service(auditMapper, taskMapper);
        List<Map<String, Object>> listed = restarted.exportTasks(88L, 10L, "member");
        Map<String, Object> downloaded = restarted.downloadTask(88L, 10L, "member",
                String.valueOf(created.get("taskId")));

        assertEquals(1, listed.size());
        assertEquals("csv-content", downloaded.get("content"));
    }

    /**
     * 验证普通成员不能下载其他操作者创建的任务。
     */
    @Test
    void shouldRejectDownloadOutsideActorScope() {
        AuditLogMapper auditMapper = mock(AuditLogMapper.class);
        List<BackgroundTask> tasks = new ArrayList<>();
        BackgroundTaskMapper taskMapper = taskMapper(tasks);
        TenantReportExportAuditService service = service(auditMapper, taskMapper);
        Map<String, Object> task = service.recordSuccess(88L, 10L, "sales", "本月",
                "sales.csv", 1, Arrays.asList("amountCent"), "csv-content");

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.downloadTask(88L, 20L, "member", String.valueOf(task.get("taskId"))));
    }

    /**
     * 验证失败摘要和审计日志不会保留凭证、联系方式或本地路径原文。
     */
    @Test
    void shouldSanitizeFailureSummaryAndAudit() {
        AuditLogMapper auditMapper = mock(AuditLogMapper.class);
        List<BackgroundTask> tasks = new ArrayList<>();
        TenantReportExportAuditService service = service(auditMapper, taskMapper(tasks));

        Map<String, Object> task = service.recordFailure(88L, 10L, "sales", "当前范围",
                "storageKey=private/file token=secret 手机号13800000001 邮箱sales@example.com 路径D:\\secret\\a.csv");

        assertFalse(String.valueOf(task.get("errorMessage")).contains("secret"));
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditMapper).insert(captor.capture());
        assertFalse(captor.getValue().getDetail().contains("13800000001"));
        assertFalse(captor.getValue().getDetail().contains("sales@example.com"));
    }

    private TenantReportExportAuditService service(AuditLogMapper auditMapper, BackgroundTaskMapper taskMapper) {
        return new TenantReportExportAuditService(provider(auditMapper), provider(taskMapper));
    }

    /**
     * 创建保留任务对象的 Mapper 替身，用于模拟数据库跨服务实例持久化。
     */
    private BackgroundTaskMapper taskMapper(List<BackgroundTask> tasks) {
        BackgroundTaskMapper mapper = mock(BackgroundTaskMapper.class);
        when(mapper.insert(any(BackgroundTask.class))).thenAnswer(invocation -> {
            tasks.add(invocation.getArgument(0));
            return 1;
        });
        when(mapper.updateById(any(BackgroundTask.class))).thenReturn(1);
        when(mapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(tasks));
        when(mapper.selectOne(any())).thenAnswer(invocation -> tasks.isEmpty() ? null : tasks.get(0));
        return mapper;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
