package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.PlatformUserCommandService;
import com.aicode.saas.service.PlatformUserQueryService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台用户命令服务测试，验证账号创建、密码和状态变更从控制台巨型服务中独立出来。
 */
class PlatformUserCommandServiceTest {

    /**
     * 验证独立命令服务能创建真实平台账号、写入 BCrypt 摘要并记录平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreatePlatformUserAndWriteAuditLogFromDedicatedCommandService() throws Exception {
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            Field idField = UserAccount.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(account, 12L);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        PlatformUserCommandService service = commandService(userAccountMapperProvider, auditLogMapperProvider);

        Map<String, Object> user = service.createPlatformUser(2L, map(
                "name", "新运营",
                "email", "platform-operator@example.com",
                "password", "12345678",
                "roleCode", "platform_operator"
        ));

        assertEquals(12L, user.get("userId"));
        assertEquals("新运营", user.get("name"));
        assertEquals("platform-operator@example.com", user.get("email"));
        assertEquals("platform", user.get("userType"));
        assertEquals("platform_operator", user.get("roleCode"));
        assertFalse(user.containsKey("password"));
        assertFalse(user.containsKey("passwordHash"));
        ArgumentCaptor<UserAccount> accountCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountMapper).insert(accountCaptor.capture());
        assertTrue(new BCryptPasswordEncoder().matches("12345678", accountCaptor.getValue().getPasswordHash()));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("user.created", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证独立命令服务能批量启停用平台账号，并记录一条批量状态审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformUsersStatusInBatchFromDedicatedCommandService() {
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account10 = new UserAccount(10L, "用户A", "user-a@example.com", "[REDACTED]");
        UserAccount account11 = new UserAccount(11L, "用户B", "user-b@example.com", "[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account10);
        when(userAccountMapper.selectById(11L)).thenReturn(account11);
        PlatformUserCommandService service = commandService(userAccountMapperProvider, auditLogMapperProvider);

        Map<String, Object> result = service.updatePlatformUsersStatus(2L, map(
                "userIds", Arrays.asList(10L, 11L),
                "status", "inactive"
        ));

        assertEquals(2, result.get("updatedCount"));
        assertEquals("inactive", result.get("status"));
        assertEquals(Arrays.asList(10L, 11L), result.get("userIds"));
        assertEquals("inactive", account10.getStatus());
        assertEquals("inactive", account11.getStatus());
        verify(userAccountMapper).updateById(account10);
        verify(userAccountMapper).updateById(account11);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("user.status_changed_batch", auditLogCaptor.getValue().getAction());
        assertEquals("批量更新平台用户状态为 inactive，用户=10,11", auditLogCaptor.getValue().getDetail());
    }

    /**
     * 验证平台重置用户密码时递增会话版本，避免被重置账号的旧 JWT 继续通过认证。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBumpSessionVersionWhenResetPlatformUserPassword() {
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "平台用户", "platform-user@example.com", "[REDACTED]");
        account.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        PlatformUserCommandService service = commandService(userAccountMapperProvider, auditLogMapperProvider);

        service.resetPlatformUserPassword(2L, 10L, map("password", "new-pass-123"));

        assertEquals(1L, account.getSessionVersion());
        assertTrue(new BCryptPasswordEncoder().matches("new-pass-123", account.getPasswordHash()));
        verify(userAccountMapper).updateById(account);
    }

    /**
     * 验证平台调整用户角色时递增会话版本，避免旧 JWT 保留旧角色权限。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBumpSessionVersionWhenUpdatePlatformUserRole() {
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "平台用户", "platform-user@example.com", "[REDACTED]");
        account.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        PlatformUserCommandService service = commandService(userAccountMapperProvider, auditLogMapperProvider);

        service.updatePlatformUserRole(2L, 10L, map("roleCode", "platform_admin"));

        assertEquals("platform_admin", account.getRoleCode());
        assertEquals(1L, account.getSessionVersion());
        verify(userAccountMapper).updateById(account);
    }

    /**
     * 验证平台启停用户时递增会话版本，确保状态变更立即淘汰旧 JWT。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBumpSessionVersionWhenUpdatePlatformUserStatus() {
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "平台用户", "platform-user@example.com", "[REDACTED]");
        account.changeIdentity("platform", "platform_operator");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        PlatformUserCommandService service = commandService(userAccountMapperProvider, auditLogMapperProvider);

        service.updatePlatformUserStatus(2L, 10L, map("status", "inactive"));

        assertEquals("inactive", account.getStatus());
        assertEquals(1L, account.getSessionVersion());
        verify(userAccountMapper).updateById(account);
    }

    /**
     * 验证平台批量启停用户时逐个递增会话版本，避免任一被影响账号旧 JWT 继续有效。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBumpSessionVersionWhenUpdatePlatformUsersStatusInBatch() {
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account10 = new UserAccount(10L, "用户A", "user-a@example.com", "[REDACTED]");
        UserAccount account11 = new UserAccount(11L, "用户B", "user-b@example.com", "[REDACTED]");
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account10);
        when(userAccountMapper.selectById(11L)).thenReturn(account11);
        PlatformUserCommandService service = commandService(userAccountMapperProvider, auditLogMapperProvider);

        service.updatePlatformUsersStatus(2L, map("userIds", Arrays.asList(10L, 11L), "status", "inactive"));

        assertEquals(1L, account10.getSessionVersion());
        assertEquals(1L, account11.getSessionVersion());
        verify(userAccountMapper).updateById(account10);
        verify(userAccountMapper).updateById(account11);
    }

    /**
     * 创建命令服务测试实例，复用真实查询服务生成安全返回行。
     */
    private PlatformUserCommandService commandService(ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        SecurityUsers securityUsers = mock(SecurityUsers.class);
        PlatformUserQueryService queryService = new PlatformUserQueryService(securityUsers, userAccountMapperProvider,
                auditLogMapperProvider, new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));
        return new PlatformUserCommandService(userAccountMapperProvider, auditLogMapperProvider, queryService);
    }

    /**
     * 构造保持插入顺序的请求体，便于测试稳定表达平台操作参数。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
