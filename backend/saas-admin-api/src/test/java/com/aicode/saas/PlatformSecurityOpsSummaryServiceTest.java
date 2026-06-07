package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.service.PlatformSecurityOpsSummaryService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台安全运营摘要服务测试，验证安全事件只以聚合、趋势和风险等级形式输出。
 */
class PlatformSecurityOpsSummaryServiceTest {

    /**
     * 验证安全运营摘要覆盖登录、越权、敏感导出、配置变更和平台管理员操作，且响应不含敏感原文。
     */
    @Test
    void shouldBuildSecurityOpsSummaryWithoutSensitiveDetails() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(loginLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                loginLog(88L, "unknown", "failed", "u***@example.com", "10.8.0.5",
                        "Browser token=login-secret"),
                loginLog(88L, "tenant", "failed", "u***@example.com", "10.8.0.5",
                        "Browser"),
                loginLog(88L, "tenant", "failed", "x***@example.com", "10.8.0.5",
                        "Browser")));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                audit(88L, "permission.denied", "customer", "拒绝 customer.export，token=denied-secret", "high"),
                audit(88L, "customer.exported", "customer", "导出客户 13812345678 sales@example.com", "high"),
                audit(88L, "tenant_config.restored", "tenant_config", "配置 password=plain-secret", "high"),
                audit(null, "platform.ops_health_viewed", "platform_ops", "actorUserId=2", "normal")));
        PlatformSecurityOpsSummaryService service = securityOpsService(loginLogMapper, auditLogMapper,
                rbacPermissionService);

        List<Map<String, Object>> rows = service.securityOpsRows("platform", "platform_operator",
                null, null, null, null, null);

        Set<Object> modules = rows.stream().map(row -> row.get("module")).collect(Collectors.toSet());
        assertEquals(5, rows.size());
        assertTrue(modules.contains("high_risk_login"));
        assertTrue(modules.contains("access_denied"));
        assertTrue(modules.contains("sensitive_export"));
        assertTrue(modules.contains("config_change"));
        assertTrue(modules.contains("platform_admin"));
        Map<String, Object> loginRow = rowByModule(rows, "high_risk_login");
        assertEquals(88L, loginRow.get("tenantId"));
        assertEquals("high", loginRow.get("riskLevel"));
        assertEquals(3L, loginRow.get("eventCount"));
        assertNotNull(loginRow.get("latestAt"));
        assertNotNull(loginRow.get("trend"));
        assertNotNull(loginRow.get("suggestedAction"));
        String serialized = String.valueOf(rows).toLowerCase(Locale.ROOT);
        assertFalse(serialized.contains("u***@example.com"));
        assertFalse(serialized.contains("10.8.0.5"));
        assertFalse(serialized.contains("browser"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("secret"));
        assertFalse(serialized.contains("13812345678"));
        assertFalse(serialized.contains("sales@example.com"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("permission.denied"));
        assertFalse(serialized.contains("customer.exported"));
        assertFalse(serialized.contains("tenant_config.restored"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.audit.view");
    }

    /**
     * 验证租户、模块、风险级别和时间窗口筛选会进入查询条件，并只返回匹配聚合行。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterSecurityOpsSummaryByTenantModuleRiskAndWindow() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                audit(88L, "tenant_report.export_failed", "report", "失败原因 storageKey=abc token=export", "high"),
                audit(99L, "tenant_report.exported", "report", "其他租户导出", "normal")));
        PlatformSecurityOpsSummaryService service = securityOpsService(loginLogMapper, auditLogMapper,
                rbacPermissionService);
        LocalDateTime from = LocalDateTime.parse("2026-06-01T00:00:00");
        LocalDateTime to = LocalDateTime.parse("2026-06-08T23:59:59");

        List<Map<String, Object>> rows = service.securityOpsRows("platform", "platform_operator",
                88L, "sensitive_export", "high", from, to);

        assertEquals(1, rows.size());
        assertEquals("sensitive_export", rows.get(0).get("module"));
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("high", rows.get(0).get("riskLevel"));
        verify(loginLogMapper, never()).selectList(any(QueryWrapper.class));
        ArgumentCaptor<QueryWrapper<AuditLog>> auditQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(auditLogMapper).selectList(auditQueryCaptor.capture());
        String sql = auditQueryCaptor.getValue().getTargetSql().toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("created_at"));
        assertTrue(sql.contains("risk_level"));
        assertTrue(sql.contains("action"));
        assertTrue(sql.contains("order by"));
        assertTrue(sql.contains("limit"));
    }

    /**
     * 验证租户身份不能读取平台安全运营摘要，服务必须在触碰登录和审计数据前拒绝。
     */
    @Test
    void shouldRejectTenantScopeBeforeReadingSecurityOpsSummary() {
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformSecurityOpsSummaryService service = securityOpsService(loginLogMapper, auditLogMapper,
                rbacPermissionService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.securityOpsRows("tenant", "tenant_admin", null, null, null, null, null));

        assertEquals("当前角色无权访问平台安全运营摘要", exception.getMessage());
        verify(loginLogMapper, never()).selectList(any(QueryWrapper.class));
        verify(auditLogMapper, never()).selectList(any(QueryWrapper.class));
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 构造登录日志，测试只依赖结构化风险字段，不读取原始凭据。
     */
    private LoginLog loginLog(Long tenantId, String userType, String result, String account, String ip,
                              String userAgent) {
        return new LoginLog(tenantId, null, account, userType, result, "账号或密码错误", ip, userAgent,
                "device-" + account, "公网地址");
    }

    /**
     * 构造审计日志并设置审计对象和风险等级，模拟租户侧关键动作落库结果。
     */
    private AuditLog audit(Long tenantId, String action, String objectType, String detail, String riskLevel) {
        AuditLog audit = new AuditLog(null, tenantId, 2L, action, detail);
        audit.markObject(objectType, null, riskLevel);
        return audit;
    }

    /**
     * 创建安全运营摘要服务测试实例。
     */
    private PlatformSecurityOpsSummaryService securityOpsService(LoginLogMapper loginLogMapper,
                                                                 AuditLogMapper auditLogMapper,
                                                                 RbacPermissionService rbacPermissionService) {
        return new PlatformSecurityOpsSummaryService(provider(loginLogMapper), provider(auditLogMapper),
                rbacPermissionService);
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
     * 按模块获取摘要行，让断言聚焦业务结果而不是返回顺序。
     */
    private Map<String, Object> rowByModule(List<Map<String, Object>> rows, String module) {
        return rows.stream()
                .filter(row -> module.equals(row.get("module")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少模块：" + module));
    }
}
