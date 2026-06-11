package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.security.SecurityUserRecord;
import com.aicode.saas.security.TenantSqlContext;
import com.aicode.saas.service.AuthRegistrationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 注册服务测试，验证单步注册会真实创建账号、租户、成员和免费订阅。
 */
class AuthRegistrationServiceTest {

    /**
     * 验证 MyBatis Mapper 可用时，注册会写入四张核心表并返回 owner 身份。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRegisterTenantOwnerWithPersistedEntitiesWhenMapperAvailable() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        ObjectProvider<UserAccountMapper> userMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> memberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        when(userMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(memberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        UserAccount[] savedAccount = new UserAccount[1];
        doAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            java.lang.reflect.Field idField = UserAccount.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(account, 101L);
            savedAccount[0] = account;
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        doAnswer(invocation -> {
            Tenant tenant = invocation.getArgument(0);
            java.lang.reflect.Field idField = Tenant.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(tenant, 201L);
            return 1;
        }).when(tenantMapper).insert(any(Tenant.class));
        doAnswer(invocation -> 1).when(tenantMemberMapper).insert(any(TenantMember.class));
        doAnswer(invocation -> {
            assertEquals(201L, TenantSqlContext.requireTenantId());
            return 1;
        }).when(subscriptionMapper).insert(any(Subscription.class));
        AuthRegistrationService registrationService = new AuthRegistrationService(passwordEncoder,
                userMapperProvider, tenantMapperProvider, memberMapperProvider, subscriptionMapperProvider);

        SecurityUserRecord record = registrationService.registerTenantOwner(
                "注册用户", "new-user@example.com", "12345678", "星河科技");

        assertEquals(101L, record.getUserId());
        assertEquals(201L, record.getTenantId());
        assertEquals("new-user@example.com", record.getEmail());
        assertEquals("注册用户", record.getName());
        assertEquals("tenant", record.getUserType());
        assertEquals("owner", record.getRoleCode());
        assertTrue(passwordEncoder.matches("12345678", savedAccount[0].getPasswordHash()));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, TenantSqlContext::requireTenantId);
    }

    /**
     * 提供空 Mapper Provider，模拟无数据库演示环境初始化 SecurityUsers。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> emptyProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
