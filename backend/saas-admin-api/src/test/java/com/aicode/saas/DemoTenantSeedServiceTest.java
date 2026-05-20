package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.DemoTenantSeedService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Field;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 演示租户种子服务测试，验证前端企业后台演示账号真实写入用户、租户、成员和订阅表。
 */
class DemoTenantSeedServiceTest {

    /**
     * 验证初始化服务会创建三个不同套餐级别的演示企业账号，避免继续依赖内存模拟租户。
     */
    @Test
    void shouldSeedDemoTenantOwnersWithDifferentPlanLevels() throws Exception {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        long[] userId = {10L};
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", userId[0]++);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        doAnswer(invocation -> {
            Tenant tenant = invocation.getArgument(0);
            if ("星河科技".equals(tenant.getName())) {
                assignId(tenant, "id", 1L);
            } else if ("北辰咨询".equals(tenant.getName())) {
                assignId(tenant, "id", 2L);
            } else {
                assignId(tenant, "id", 3L);
            }
            return 1;
        }).when(tenantMapper).insert(any(Tenant.class));
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, true, "Demo@123456");

        service.seedDemoTenants();

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        ArgumentCaptor<TenantMember> memberCaptor = ArgumentCaptor.forClass(TenantMember.class);
        ArgumentCaptor<Subscription> subscriptionCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(userAccountMapper, org.mockito.Mockito.times(3)).insert(userCaptor.capture());
        verify(tenantMemberMapper, org.mockito.Mockito.times(3)).insert(memberCaptor.capture());
        verify(subscriptionMapper, org.mockito.Mockito.times(3)).insert(subscriptionCaptor.capture());
        List<UserAccount> accounts = userCaptor.getAllValues();
        List<Subscription> subscriptions = subscriptionCaptor.getAllValues();
        assertEquals("tenant-free@example.com,tenant-basic@example.com,tenant-pro@example.com",
                accounts.stream().map(UserAccount::getEmail).collect(Collectors.joining(",")));
        assertEquals("owner,owner,owner",
                accounts.stream().map(UserAccount::getRoleCode).collect(Collectors.joining(",")));
        assertTrue(accounts.stream().allMatch(account -> passwordEncoder.matches("Demo@123456", account.getPasswordHash())));
        assertEquals("free,basic,professional",
                subscriptions.stream().map(Subscription::getPlanCode).collect(Collectors.joining(",")));
        assertEquals("demo_seed,demo_seed,demo_seed",
                subscriptions.stream().map(Subscription::getSource).collect(Collectors.joining(",")));
        assertEquals("1,2,3",
                memberCaptor.getAllValues().stream().map(TenantMember::getTenantId)
                        .map(String::valueOf).collect(Collectors.joining(",")));
    }

    /**
     * 验证演示账号、企业、成员和订阅已存在时不会重复写入，保证启动初始化幂等。
     */
    @Test
    void shouldSkipExistingDemoTenantRowsWhenSeedRunsAgain() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new UserAccount(11L, "演示用户", "tenant-free@example.com", "hash"));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Tenant(21L, "星河科技"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(31L, 21L, 11L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(41L, 21L, "free", "demo_seed"));
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, true, "Demo@123456");

        service.seedDemoTenants();

        verify(userAccountMapper, never()).insert(any(UserAccount.class));
        verify(tenantMapper, never()).insert(any(Tenant.class));
        verify(tenantMemberMapper, never()).insert(any(TenantMember.class));
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
    }

    /**
     * 通过反射模拟 MyBatis-Plus 回填自增主键，测试只关注初始化链路的数据关系。
     */
    private void assignId(Object target, String fieldName, Long value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
