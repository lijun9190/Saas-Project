package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.security.SecurityUserRecord;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.security.LoginRateLimitService;
import com.aicode.saas.security.PasswordResetTokenService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 安全用户服务测试，验证登录账号优先来自真实用户表和租户成员关系。
 */
class SecurityUsersTest {

    /**
     * 验证 Mapper 可用时登录会读取 sys_user 和 tenant_member，生成真实租户登录身份。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoginWithPersistedTenantUserWhenMapperAvailable() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider, emptyProvider());

        SecurityUserRecord record = securityUsers.login("real-user@example.com", "12345678");

        assertEquals(10L, record.getUserId());
        assertEquals(99L, record.getTenantId());
        assertEquals("real-user@example.com", record.getEmail());
        assertEquals("真实用户", record.getName());
        assertEquals("tenant", record.getUserType());
        assertEquals("admin", record.getRoleCode());
    }

    /**
     * 验证登录邮箱会统一归一化为小写，避免大小写输入在区分大小写排序规则下登录失败。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNormalizeLoginEmailBeforeDatabaseLookup() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            QueryWrapper wrapper = invocation.getArgument(0);
            wrapper.getSqlSegment();
            return wrapper.getParamNameValuePairs().containsValue("real-user@example.com") ? account : null;
        });
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider());

        SecurityUserRecord record = securityUsers.login("REAL-USER@EXAMPLE.COM", "12345678");

        assertEquals("real-user@example.com", record.getEmail());
    }

    /**
     * 验证真实租户用户登录成功后写入审计日志，便于后续追踪账号访问行为。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditLogAfterPersistedTenantUserLogin() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                auditLogMapperProvider);

        securityUsers.login("real-user@example.com", "12345678");

        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(99L, auditLog.getTenantId());
        assertEquals(10L, auditLog.getActorUserId());
        assertEquals("auth.login", auditLog.getAction());
        assertEquals("用户登录成功", auditLog.getDetail());
    }

    /**
     * 验证登录成功审计会记录请求 IP 和 UA，便于平台排查异常访问来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteLoginAuditWithIpAndUserAgent() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                auditLogMapperProvider);

        securityUsers.login("real-user@example.com", "12345678", "10.0.0.8", "Mozilla/5.0");

        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("auth.login", auditLog.getAction());
        assertEquals("用户登录成功，IP=10.0.0.8，UA=Mozilla/5.0", auditLog.getDetail());
    }

    /**
     * 验证真实租户用户登录成功后写入结构化登录日志，便于平台按租户和用户追踪登录来源。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteStructuredLoginLogAfterTenantUserLogin() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LoginLogMapper> loginLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(loginLogMapperProvider.getIfAvailable()).thenReturn(loginLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider(), emptyProvider(), loginLogMapperProvider);

        securityUsers.login("real-user@example.com", "12345678", "10.0.0.8", "Mozilla/5.0");

        ArgumentCaptor<LoginLog> loginLogCaptor = ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper).insert(loginLogCaptor.capture());
        LoginLog loginLog = loginLogCaptor.getValue();
        assertEquals(99L, loginLog.getTenantId());
        assertEquals(10L, loginLog.getActorUserId());
        assertEquals("r***@example.com", loginLog.getLoginAccount());
        assertEquals("tenant", loginLog.getUserType());
        assertEquals("success", loginLog.getLoginResult());
        assertNull(loginLog.getFailureReason());
        assertEquals("10.0.0.8", loginLog.getIpAddress());
        assertEquals("Mozilla/5.0", loginLog.getUserAgent());
    }

    /**
     * 验证登录日志会写入基于 IP 和 UA 的不可逆短设备指纹，便于平台识别同一访问来源且不暴露原文。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteIrreversibleDeviceFingerprintIntoLoginLog() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LoginLogMapper> loginLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(loginLogMapperProvider.getIfAvailable()).thenReturn(loginLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider(), emptyProvider(), loginLogMapperProvider);

        securityUsers.login("real-user@example.com", "12345678", " 10.0.0.8 ",
                "Mozilla/5.0\r\nChrome/120");
        securityUsers.login("real-user@example.com", "12345678", "10.0.0.8",
                "Mozilla/5.0 Chrome/120");

        ArgumentCaptor<LoginLog> loginLogCaptor = ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper, times(2)).insert(loginLogCaptor.capture());
        LoginLog firstLog = loginLogCaptor.getAllValues().get(0);
        LoginLog secondLog = loginLogCaptor.getAllValues().get(1);
        assertEquals(secondLog.getDeviceFingerprint(), firstLog.getDeviceFingerprint());
        assertEquals(16, firstLog.getDeviceFingerprint().length());
        assertTrue(firstLog.getDeviceFingerprint().matches("[a-f0-9]{16}"));
        assertNotEquals("10.0.0.8", firstLog.getDeviceFingerprint());
        assertNotEquals("Mozilla/5.0 Chrome/120", firstLog.getDeviceFingerprint());
    }

    /**
     * 验证禁用状态的真实用户不能登录，账号启停状态由平台后台控制。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInactivePersistedUserLogin() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        account.changeStatus("inactive");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.login("real-user@example.com", "12345678"));

        assertEquals("账号或密码错误", exception.getMessage());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("auth.login_failed", auditLog.getAction());
        assertEquals("登录失败，账号=r***@example.com", auditLog.getDetail());
    }

    /**
     * 验证真实租户已被平台停用时，租户成员即使账号和成员关系有效也不能登录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLoginWhenPersistedTenantIsInactive() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        Tenant tenant = new Tenant(99L, "停用企业");
        tenant.changeStatus("inactive");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        when(tenantMapper.selectById(99L)).thenReturn(tenant);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                auditLogMapperProvider, tenantMapperProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> securityUsers.login("real-user@example.com", "12345678"));

        assertEquals("企业已停用，请联系平台运营", exception.getMessage());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("auth.login_failed", auditLog.getAction());
        assertEquals("登录失败，账号=r***@example.com", auditLog.getDetail());
    }

    /**
     * 验证审计表异常不会阻断真实租户用户登录，避免审计降级问题放大为登录 500。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotBlockPersistedTenantLoginWhenAuditWriteFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        doThrow(new RuntimeException("audit table missing")).when(auditLogMapper).insert(any(AuditLog.class));
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                auditLogMapperProvider);

        SecurityUserRecord record = assertDoesNotThrow(() -> securityUsers.login("real-user@example.com", "12345678"));

        assertEquals(10L, record.getUserId());
        assertEquals(99L, record.getTenantId());
        assertEquals("tenant", record.getUserType());
    }

    /**
     * 验证真实平台账号登录成功后写入审计日志，平台运营访问也需要可追溯。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditLogAfterPersistedPlatformUserLogin() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(11L, "平台运营", "platform-real@example.com",
                passwordEncoder.encode("12345678"));
        ReflectionTestUtils.setField(account, "userType", "platform");
        ReflectionTestUtils.setField(account, "roleCode", "platform_admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider);

        SecurityUserRecord record = securityUsers.login("platform-real@example.com", "12345678");

        assertEquals(11L, record.getUserId());
        assertNull(record.getTenantId());
        assertEquals("platform", record.getUserType());
        assertEquals("platform_admin", record.getRoleCode());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertNull(auditLog.getTenantId());
        assertEquals(11L, auditLog.getActorUserId());
        assertEquals("auth.platform_login", auditLog.getAction());
        assertEquals("平台账号登录成功", auditLog.getDetail());
    }

    /**
     * 验证平台登录审计异常不会阻断平台账号登录，避免审计表故障放大为运营后台不可用。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotBlockPersistedPlatformLoginWhenAuditWriteFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(11L, "平台运营", "platform-real@example.com",
                passwordEncoder.encode("12345678"));
        ReflectionTestUtils.setField(account, "userType", "platform");
        ReflectionTestUtils.setField(account, "roleCode", "platform_admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        doThrow(new RuntimeException("audit table missing")).when(auditLogMapper).insert(any(AuditLog.class));
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider);

        SecurityUserRecord record = assertDoesNotThrow(() ->
                securityUsers.login("platform-real@example.com", "12345678"));

        assertEquals(11L, record.getUserId());
        assertNull(record.getTenantId());
        assertEquals("platform", record.getUserType());
        assertEquals("platform_admin", record.getRoleCode());
    }

    /**
     * 验证登录失败会写入审计日志，但审计详情只保存脱敏账号，不记录密码或 Token。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteAuditLogAfterLoginFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.login("wrong-user@example.com", "bad-password"));

        assertEquals("账号或密码错误", exception.getMessage());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertNull(auditLog.getTenantId());
        assertNull(auditLog.getActorUserId());
        assertEquals("auth.login_failed", auditLog.getAction());
        assertEquals("登录失败，账号=w***@example.com", auditLog.getDetail());
    }

    /**
     * 验证登录失败会写入结构化登录日志，失败原因独立成字段且账号保持脱敏。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteStructuredLoginLogAfterLoginFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LoginLogMapper> loginLogMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(loginLogMapperProvider.getIfAvailable()).thenReturn(loginLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                emptyProvider(), emptyProvider(), loginLogMapperProvider);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.login("wrong-user@example.com", "bad-password", "10.0.0.9", "Bad Bot"));

        assertEquals("账号或密码错误", exception.getMessage());
        ArgumentCaptor<LoginLog> loginLogCaptor = ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper).insert(loginLogCaptor.capture());
        LoginLog loginLog = loginLogCaptor.getValue();
        assertNull(loginLog.getTenantId());
        assertNull(loginLog.getActorUserId());
        assertEquals("w***@example.com", loginLog.getLoginAccount());
        assertEquals("unknown", loginLog.getUserType());
        assertEquals("failed", loginLog.getLoginResult());
        assertEquals("账号或密码错误", loginLog.getFailureReason());
        assertEquals("10.0.0.9", loginLog.getIpAddress());
        assertEquals("Bad Bot", loginLog.getUserAgent());
    }

    /**
     * 验证登录失败审计同样记录请求来源，且账号仍保持脱敏。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteLoginFailureAuditWithIpAndUserAgent() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.login("wrong-user@example.com", "bad-password", "10.0.0.8", "Mozilla/5.0"));

        assertEquals("账号或密码错误", exception.getMessage());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("auth.login_failed", auditLog.getAction());
        assertEquals("登录失败，账号=w***@example.com，IP=10.0.0.8，UA=Mozilla/5.0", auditLog.getDetail());
    }

    /**
     * 验证同一账号连续登录失败后会被服务端限流，限流审计不包含密码、Token 或原始失败凭证。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRateLimitLoginAfterConsecutiveFailuresWithoutSensitiveDetails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LoginLogMapper> loginLogMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(loginLogMapperProvider.getIfAvailable()).thenReturn(loginLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678")));
        LoginRateLimitService rateLimitService = new LoginRateLimitService();
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider, emptyProvider(), loginLogMapperProvider, rateLimitService);

        for (int i = 0; i < 5; i++) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> securityUsers.login("real-user@example.com", "bad-password-token-secret",
                            "203.0.113.8", "Bad Bot"));
            assertEquals("账号或密码错误", exception.getMessage());
        }
        IllegalStateException limited = assertThrows(IllegalStateException.class,
                () -> securityUsers.login("real-user@example.com", "bad-password-token-secret",
                        "203.0.113.8", "Bad Bot"));

        assertEquals("登录失败次数过多，请稍后再试", limited.getMessage());
        verify(userAccountMapper, times(5)).selectOne(any(QueryWrapper.class));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, times(6)).insert(auditLogCaptor.capture());
        AuditLog limitedAuditLog = auditLogCaptor.getAllValues().get(5);
        assertEquals("auth.login_rate_limited", limitedAuditLog.getAction());
        assertFalse(limitedAuditLog.getDetail().contains("bad-password-token-secret"));
        assertFalse(limitedAuditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(limitedAuditLog.getDetail().toLowerCase().contains("password"));
        ArgumentCaptor<LoginLog> loginLogCaptor = ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper, times(6)).insert(loginLogCaptor.capture());
        LoginLog limitedLoginLog = loginLogCaptor.getAllValues().get(5);
        assertEquals("failed", limitedLoginLog.getLoginResult());
        assertEquals("登录失败次数过多，请稍后再试", limitedLoginLog.getFailureReason());
        assertFalse(limitedLoginLog.getFailureReason().toLowerCase().contains("token"));
        assertFalse(limitedLoginLog.getFailureReason().toLowerCase().contains("password"));
    }

    /**
     * 验证账号成功登录后会清空此前失败计数，避免用户输对密码后仍被旧失败次数继续阻断。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldClearLoginFailureCounterAfterSuccessfulLogin() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        LoginRateLimitService rateLimitService = new LoginRateLimitService();
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider(), emptyProvider(), emptyProvider(), rateLimitService);

        for (int i = 0; i < 4; i++) {
            assertThrows(IllegalArgumentException.class,
                    () -> securityUsers.login("real-user@example.com", "bad-password"));
        }
        SecurityUserRecord record = securityUsers.login("real-user@example.com", "12345678");
        for (int i = 0; i < 4; i++) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> securityUsers.login("real-user@example.com", "bad-password"));
            assertEquals("账号或密码错误", exception.getMessage());
        }

        assertEquals(10L, record.getUserId());
        assertEquals(4, rateLimitService.failureCount("real-user@example.com"));
        assertFalse(rateLimitService.isLimited("real-user@example.com"));
    }

    /**
     * 验证失败登录审计异常不会覆盖原始认证错误，避免审计故障影响前端错误语义。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotBlockLoginFailureWhenAuditWriteFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doThrow(new RuntimeException("audit table missing")).when(auditLogMapper).insert(any(AuditLog.class));
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(),
                auditLogMapperProvider);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.login("wrong-user@example.com", "bad-password"));

        assertEquals("账号或密码错误", exception.getMessage());
    }

    /**
     * 验证真实用户表查询异常时不再回落内存账号，登录身份必须来自数据库。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLoginWhenPersistedUserLookupFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenThrow(new RuntimeException("sys_user missing"));
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(), emptyProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> securityUsers.login("tenant-admin@example.com", "12345678"));

        assertEquals("登录服务暂不可用，请稍后重试", exception.getMessage());
    }

    /**
     * 验证租户用户可在旧密码校验通过后自助修改密码，落库内容只保存 BCrypt 摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldChangeTenantPasswordWhenOldPasswordMatches() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("old-pass-123"));
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(), emptyProvider());

        securityUsers.changeTenantPassword(10L, "old-pass-123", "new-pass-123");

        assertTrue(passwordEncoder.matches("new-pass-123", account.getPasswordHash()));
        assertEquals(1L, account.getSessionVersion());
        verify(userAccountMapper).updateById(account);
    }

    /**
     * 验证租户找回密码确认重置后递增会话版本，避免重置前签发的 JWT 继续可用。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBumpSessionVersionWhenTenantPasswordReset() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        PasswordResetTokenService passwordResetTokenService = new PasswordResetTokenService();
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "recover-user@example.com", passwordEncoder.encode("old-pass-123"));
        TenantMember member = new TenantMember(20L, 88L, 10L, "member");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        String resetToken = passwordResetTokenService.createToken("recover-user@example.com", 10L, 88L);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider(), emptyProvider(), emptyProvider(), null, passwordResetTokenService);

        securityUsers.resetTenantPassword("recover-user@example.com", resetToken, "new-pass-123",
                "203.0.113.8", "JUnit");

        assertTrue(passwordEncoder.matches("new-pass-123", account.getPasswordHash()));
        assertEquals(1L, account.getSessionVersion());
        verify(userAccountMapper).updateById(account);
    }

    /**
     * 验证旧密码错误时拒绝修改，避免攻击者持有登录态后绕过原密码校验。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantPasswordChangeWhenOldPasswordWrong() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("old-pass-123"));
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(account);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(), emptyProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.changeTenantPassword(10L, "wrong-pass", "new-pass-123"));

        assertEquals("旧密码不正确", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证新密码过短时拒绝修改，并且不会触碰现有密码摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantPasswordChangeWhenNewPasswordTooShort() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(), emptyProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.changeTenantPassword(10L, "old-pass-123", "123"));

        assertEquals("密码长度不能少于 6 位", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证账号不存在时返回清晰中文错误，避免把 Mapper 或数据库细节暴露给前端。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantPasswordChangeWhenAccountMissing() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(userAccountMapper.selectById(10L)).thenReturn(null);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(), emptyProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.changeTenantPassword(10L, "old-pass-123", "new-pass-123"));

        assertEquals("用户账号不存在", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证密码重置方法声明事务边界，确保消费 Token 和写入新密码在同一数据库事务内完成。
     */
    @Test
    void shouldWrapPasswordResetInTransaction() throws Exception {
        Method method = SecurityUsers.class.getMethod("resetTenantPassword",
                Object.class, Object.class, Object.class, String.class, String.class);

        assertTrue(method.isAnnotationPresent(Transactional.class));
    }

    /**
     * 验证新密码按 BCrypt 实际参与计算的 UTF-8 字节长度限制，避免 72 字节后内容被静默截断。
     */
    @Test
    void shouldRejectPasswordLongerThanBcryptInputLimit() {
        SecurityUsers securityUsers = new SecurityUsers(new BCryptPasswordEncoder(),
                emptyProvider(), emptyProvider(), emptyProvider());
        String tooLongPassword = "1234567890123456789012345678901234567890123456789012345678901234567890123";

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.resetTenantPassword("recover-user@example.com", "token", tooLongPassword,
                        "203.0.113.8", "JUnit"));

        assertEquals("密码长度不能超过 72 字节", exception.getMessage());
    }

    /**
     * 验证租户状态查询失败时拒绝登录，避免数据库抖动期间放行已停用企业成员。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLoginWhenTenantStatusLookupFails() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        when(tenantMapper.selectById(99L)).thenThrow(new RuntimeException("tenant table unavailable"));
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider(), tenantMapperProvider);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> securityUsers.login("real-user@example.com", "12345678"));

        assertEquals("企业状态校验失败，请稍后重试", exception.getMessage());
    }

    /**
     * 验证超长新密码会被拒绝，避免 BCrypt 对异常大输入造成 CPU 消耗放大。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantPasswordChangeWhenNewPasswordTooLong() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, emptyProvider(), emptyProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> securityUsers.changeTenantPassword(10L, "old-pass-123", repeat("a", 129)));

        assertEquals("密码长度不能超过 128 位", exception.getMessage());
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证租户成员查询带有稳定排序，多个企业成员登录时不会依赖数据库默认返回顺序。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldOrderActiveTenantMemberLookupDeterministically() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", passwordEncoder.encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        SecurityUsers securityUsers = new SecurityUsers(passwordEncoder, userMapperProvider, memberMapperProvider,
                emptyProvider());

        securityUsers.login("real-user@example.com", "12345678");

        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(tenantMemberMapper).selectOne(wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment().toLowerCase();
        assertTrue(sqlSegment.contains("order by"));
        assertTrue(sqlSegment.contains("id asc"));
    }

    /**
     * 构造指定长度的测试密码，避免测试中硬编码超长字符串影响可读性。
     */
    private String repeat(String text, int times) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < times; index++) {
            builder.append(text);
        }
        return builder.toString();
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> emptyProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
