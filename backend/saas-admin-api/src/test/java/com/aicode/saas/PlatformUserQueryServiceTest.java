package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.PlatformUserQueryService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台用户查询服务测试，验证平台用户读模型从控制台巨型服务中独立出来。
 */
class PlatformUserQueryServiceTest {

    /**
     * 验证独立服务能读取真实用户表并隐藏密码摘要，避免平台用户列表泄露登录凭证字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryPlatformUsersFromDedicatedServiceWithoutPasswordHash() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]")
        ));
        PlatformUserQueryService service = new PlatformUserQueryService(securityUsers, userAccountMapperProvider,
                auditLogMapperProvider, new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));

        List<Map<String, Object>> users = service.platformUsers();

        assertEquals(1, users.size());
        assertEquals(10L, users.get(0).get("userId"));
        assertEquals("real-platform@example.com", users.get(0).get("email"));
        assertEquals("真实运营", users.get(0).get("name"));
        assertFalse(users.get(0).containsKey("password"));
        assertFalse(users.get(0).containsKey("passwordHash"));
    }

    /**
     * 验证独立服务能按目标平台账号读取操作历史，并对历史脏审计详情做兜底脱敏。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryPlatformUserOperationHistoryWithSanitizedDetail() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog resetLog = new AuditLog(301L, null, 2L, "user.password_reset",
                "平台用户 10 密码已重置，passwordHash=[REDACTED]");
        ReflectionTestUtils.setField(resetLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        AuditLog otherUserLog = new AuditLog(302L, null, 2L, "user.password_reset",
                "平台用户 100 密码已重置");
        ReflectionTestUtils.setField(otherUserLog, "createdAt", LocalDateTime.of(2026, 5, 20, 11, 30));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(resetLog, otherUserLog));
        PlatformUserQueryService service = new PlatformUserQueryService(securityUsers, userAccountMapperProvider,
                auditLogMapperProvider, new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));

        List<Map<String, Object>> history = service.platformUserOperationHistory(10L,
                "user.password_reset", "2026-05-20", "2026-05-20");

        assertEquals(1, history.size());
        assertEquals(301L, history.get(0).get("id"));
        assertEquals("user.password_reset", history.get(0).get("action"));
        assertEquals("重置密码", history.get(0).get("actionLabel"));
        assertEquals("[敏感审计详情已脱敏]", history.get(0).get("detail"));
        assertEquals("平台管理员", history.get(0).get("actor"));
    }

    /**
     * 验证独立服务导出平台用户操作历史时写入脱敏审计，避免高敏导出缺少操作者追踪。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditWhenExportingPlatformUserOperationHistoryFromDedicatedService() {
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog roleLog = new AuditLog(301L, null, 2L, "user.role_changed",
                "平台用户 10 角色由 platform_operator 更新为 platform_admin");
        ReflectionTestUtils.setField(roleLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(roleLog));
        PlatformUserQueryService service = new PlatformUserQueryService(securityUsers, userAccountMapperProvider,
                auditLogMapperProvider, new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));

        Map<String, Object> export = service.exportPlatformUserOperationHistory(2L, 10L,
                "user.role_changed", "2026-05-20", "2026-05-20");

        assertEquals("platform-user-10-operation-history.csv", export.get("filename"));
        assertEquals(1, export.get("count"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.user_operation_history_exported", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("targetUserId=10"));
        assertTrue(auditLog.getDetail().contains("action=user.role_changed"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("passwordhash"));
        assertFalse(auditLog.getDetail().contains("real-platform@example.com"));
    }
}
