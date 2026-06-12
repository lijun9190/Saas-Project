package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.service.PlatformSystemHealthService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantReportExportAuditService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台系统健康检查服务测试，验证只读健康底座只输出脱敏聚合状态。
 */
class PlatformSystemHealthServiceTest {

    @TempDir
    Path storageRoot;

    /**
     * 验证系统健康检查聚合数据库、存储、自动化、导出和初始化状态，且不泄露敏感路径或明细。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSanitizedSystemHealthSummaryFromOpsDependencies() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AutomationExecutionLogMapper automationExecutionLogMapper = mock(AutomationExecutionLogMapper.class);
        TenantInitializationStatusMapper initializationStatusMapper = mock(TenantInitializationStatusMapper.class);
        StorageProperties storageProperties = new StorageProperties();
        storageProperties.setRootPath(storageRoot.toString());
        TenantReportExportAuditService exportAuditService = mock(TenantReportExportAuditService.class);

        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        when(automationExecutionLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new AutomationExecutionLog(null, 88L, "rule_1", "高风险规则", "lead_created",
                        "assign_lead", "lead", 9001L, 10L, "failed", 0, 0,
                        "执行失败 token=secret D:\\tenant\\secret.txt", LocalDateTime.of(2026, 6, 7, 9, 30))));
        when(initializationStatusMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantInitializationStatus(null, 88L, "crm-v1", "failed", 0, 0,
                        "jdbc:mysql://127.0.0.1/app?password=secret", "初始化失败"),
                new TenantInitializationStatus(null, 99L, "crm-v1", "pending", 0, 0,
                        null, "等待初始化")));
        when(exportAuditService.recentFailedTaskForPlatform()).thenReturn(
                row("status", "failed", "createdAt", LocalDateTime.of(2026, 6, 7, 9, 31)));

        PlatformSystemHealthService service = new PlatformSystemHealthService(provider(tenantMapper),
                provider(automationExecutionLogMapper), provider(initializationStatusMapper), storageProperties,
                exportAuditService);

        Map<String, Object> health = service.systemHealth();
        List<Map<String, Object>> items = (List<Map<String, Object>>) health.get("items");

        assertEquals("异常", health.get("overallLevel"));
        assertEquals(5, items.size());
        assertHealthItem(items, "database", "正常", "数据库连接正常");
        assertHealthItem(items, "local_storage", "正常", "本地文件存储根目录可访问");
        assertHealthItem(items, "automation_executor", "异常", "最近自动化执行失败");
        assertHealthItem(items, "report_export", "异常", "最近导出任务失败");
        assertHealthItem(items, "tenant_initialization", "异常", "租户初始化存在失败 1 个、待处理 1 个");

        String serialized = String.valueOf(health).toLowerCase();
        assertFalse(serialized.contains(storageRoot.toString().toLowerCase()));
        assertFalse(serialized.contains("d:\\"));
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("secret"));
        assertFalse(serialized.contains("9001"));
        assertFalse(serialized.contains("tenantid"));
    }

    /**
     * 验证数据库探活失败时只返回异常等级和脱敏摘要，不输出连接串、SQL、密码或堆栈。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSanitizeDatabaseFailureWithoutLeakingConnectionOrSqlDetail() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        StorageProperties storageProperties = new StorageProperties();
        storageProperties.setRootPath(storageRoot.toString());
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret select * from sys_user"));
        PlatformSystemHealthService service = new PlatformSystemHealthService(provider(tenantMapper),
                missingProvider(), missingProvider(), storageProperties, null);

        Map<String, Object> health = service.systemHealth();
        List<Map<String, Object>> items = (List<Map<String, Object>>) health.get("items");
        Map<String, Object> database = item(items, "database");

        assertEquals("异常", database.get("level"));
        assertEquals("数据库连接异常", database.get("summary"));
        assertNotNull(database.get("suggestedAction"));
        String serialized = String.valueOf(database).toLowerCase();
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("secret"));
        assertFalse(serialized.contains("select *"));
        assertTrue(serialized.contains("[redacted]"));
    }

    /**
     * 验证平台用户查看健康检查时会写入平台审计，审计详情只记录查看人、模块和等级。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteSanitizedAuditWhenPlatformUserViewsSystemHealth() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AutomationExecutionLogMapper automationExecutionLogMapper = mock(AutomationExecutionLogMapper.class);
        TenantInitializationStatusMapper initializationStatusMapper = mock(TenantInitializationStatusMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        StorageProperties storageProperties = new StorageProperties();
        storageProperties.setRootPath(storageRoot.toString());
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret select * from sys_user"));
        when(automationExecutionLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new AutomationExecutionLog(null, 88L, "rule_1", "高风险规则", "lead_created",
                        "assign_lead", "lead", 9001L, 10L, "failed", 0, 0,
                        "执行失败 token=secret", LocalDateTime.of(2026, 6, 7, 9, 30))));
        when(initializationStatusMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantInitializationStatus(null, 88L, "crm-v1", "success", 1, 0, null, "初始化完成")));
        PlatformSystemHealthService service = new PlatformSystemHealthService(provider(tenantMapper),
                provider(automationExecutionLogMapper), provider(initializationStatusMapper), storageProperties,
                null, provider(auditLogMapper));

        service.systemHealth(2L);

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog auditLog = auditCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.ops_health_viewed", auditLog.getAction());
        assertEquals("normal", auditLog.getRiskLevel());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("actorUserId=2"));
        assertTrue(detail.contains("database=异常"));
        assertTrue(detail.contains("automation_executor=异常"));
        assertTrue(detail.contains("local_storage=正常"));
        String lowerDetail = detail.toLowerCase();
        assertFalse(lowerDetail.contains("jdbc:mysql"));
        assertFalse(lowerDetail.contains("password"));
        assertFalse(lowerDetail.contains("secret"));
        assertFalse(lowerDetail.contains("token"));
        assertFalse(lowerDetail.contains("select *"));
        assertFalse(lowerDetail.contains("exception"));
        assertFalse(lowerDetail.contains("9001"));
        assertFalse(lowerDetail.contains("tenantid"));
        assertFalse(lowerDetail.contains(storageRoot.toString().toLowerCase()));
    }

    /**
     * 校验指定模块健康项的等级和摘要，避免测试重复展开列表查找逻辑。
     */
    private void assertHealthItem(List<Map<String, Object>> items, String module, String level, String summary) {
        Map<String, Object> item = item(items, module);
        assertEquals(level, item.get("level"));
        assertEquals(summary, item.get("summary"));
        assertNotNull(item.get("checkedAt"));
        assertTrue(item.containsKey("lastSeenAt"));
        assertNotNull(item.get("suggestedAction"));
    }

    /**
     * 从健康检查项列表中按模块编码查找单项，找不到时直接让断言失败。
     */
    private Map<String, Object> item(List<Map<String, Object>> items, String module) {
        return items.stream()
                .filter(row -> module.equals(row.get("module")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少健康检查模块: " + module));
    }

    /**
     * 构造有序测试数据，避免健康检查替身依赖具体任务存储实现。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int index = 0; index < values.length; index += 2) {
            data.put(String.valueOf(values[index]), values[index + 1]);
        }
        return data;
    }

    /**
     * 构造返回固定依赖的 Provider，保持单元测试不启动 Spring 容器。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造返回空依赖的 Provider，用于模拟组件暂不可用的降级场景。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
