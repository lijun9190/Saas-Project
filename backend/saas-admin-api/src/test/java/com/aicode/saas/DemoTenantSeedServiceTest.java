package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.ApprovalDefinitionMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.ImportMappingTemplateMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.ApprovalDefinition;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.ImportMappingTemplate;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Product;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.notification.mapper.NotificationMapper;
import com.aicode.saas.module.notification.model.Notification;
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
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 演示租户种子服务测试，验证前端企业后台演示账号真实写入用户、租户、成员和订阅表。
 */
class DemoTenantSeedServiceTest {

    /**
     * 验证演示种子在数据库不可用时提前跳过，避免启动阶段输出冗长连接异常栈。
     */
    @Test
    void shouldSkipDemoSeedWhenDatabaseUnavailable() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                mock(TenantMapper.class), mock(TenantMemberMapper.class), mock(SubscriptionMapper.class),
                mock(LeadMapper.class), mock(CustomerMapper.class), mock(ContactMapper.class),
                mock(OpportunityMapper.class), mock(FollowTaskMapper.class), true, "Demo@123456");
        DataSourceProperties dataSourceProperties = new DataSourceProperties();
        dataSourceProperties.setUrl("jdbc:invalid://localhost/demo");
        ReflectionTestUtils.setField(service, "dataSourceProperties", dataSourceProperties);

        service.run(null);

        verify(userAccountMapper, never()).selectOne(any(QueryWrapper.class));
        assertEquals("WAITING_DATABASE", service.healthSnapshot().get("status"));
        assertEquals("SQLException", service.healthSnapshot().get("lastFailureType"));
        assertTrue(!"UNKNOWN".equals(service.healthSnapshot().get("lastFailureAt")));
    }

    /**
     * 验证初始化服务会创建平台账号和三个不同套餐级别的演示企业账号，避免继续依赖内存模拟用户。
     */
    @Test
    void shouldSeedDemoTenantOwnersWithDifferentPlanLevels() throws Exception {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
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
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");

        service.seedDemoTenants();

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        ArgumentCaptor<TenantMember> memberCaptor = ArgumentCaptor.forClass(TenantMember.class);
        ArgumentCaptor<Subscription> subscriptionCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(userAccountMapper, org.mockito.Mockito.times(13)).insert(userCaptor.capture());
        verify(tenantMemberMapper, org.mockito.Mockito.times(12)).insert(memberCaptor.capture());
        verify(subscriptionMapper, org.mockito.Mockito.times(3)).insert(subscriptionCaptor.capture());
        List<UserAccount> ownerAccounts = userCaptor.getAllValues().stream()
                .filter(account -> account.getEmail().equals("platform-admin@example.com")
                        || account.getEmail().startsWith("tenant-"))
                .collect(Collectors.toList());
        List<Subscription> subscriptions = subscriptionCaptor.getAllValues();
        assertEquals("platform-admin@example.com,tenant-free@example.com,tenant-basic@example.com,tenant-pro@example.com",
                ownerAccounts.stream().map(UserAccount::getEmail).collect(Collectors.joining(",")));
        assertEquals("platform_admin,owner,owner,owner",
                ownerAccounts.stream().map(UserAccount::getRoleCode).collect(Collectors.joining(",")));
        assertTrue(ownerAccounts.stream().allMatch(account -> passwordEncoder.matches("Demo@123456", account.getPasswordHash())));
        assertEquals("free,basic,professional",
                subscriptions.stream().map(Subscription::getPlanCode).collect(Collectors.joining(",")));
        assertEquals("demo_seed,demo_seed,demo_seed",
                subscriptions.stream().map(Subscription::getSource).collect(Collectors.joining(",")));
        assertEquals("1,2,3",
                memberCaptor.getAllValues().stream().filter(member -> "owner".equals(member.getRoleCode()))
                        .map(TenantMember::getTenantId)
                        .map(String::valueOf).collect(Collectors.joining(",")));
    }

    /**
     * 验证演示企业会按套餐写入多名真实团队成员，成员管理页面读取的是 sys_user 和 tenant_member。
     */
    @Test
    void shouldSeedDemoTenantTeamMembersIntoDatabase() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(tenantMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Tenant(21L, "星河科技"), new Tenant(22L, "北辰咨询"), new Tenant(23L, "云帆贸易"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Subscription(41L, 21L, "free", "demo_seed"),
                new Subscription(42L, 22L, "basic", "demo_seed"),
                new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        long[] userId = {100L};
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", userId[0]++);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");

        service.seedDemoTenants();

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        ArgumentCaptor<TenantMember> memberCaptor = ArgumentCaptor.forClass(TenantMember.class);
        verify(userAccountMapper, times(13)).insert(userCaptor.capture());
        verify(tenantMemberMapper, times(12)).insert(memberCaptor.capture());
        List<UserAccount> teamAccounts = userCaptor.getAllValues().stream()
                .filter(account -> account.getEmail().startsWith("demo-"))
                .collect(Collectors.toList());
        List<TenantMember> teamMembers = memberCaptor.getAllValues().stream()
                .filter(member -> !"owner".equals(member.getRoleCode()))
                .collect(Collectors.toList());
        assertEquals(9, teamAccounts.size());
        assertEquals(9, teamMembers.size());
        assertEquals(2, teamMembers.stream().filter(member -> Long.valueOf(21L).equals(member.getTenantId())).count());
        assertEquals(3, teamMembers.stream().filter(member -> Long.valueOf(22L).equals(member.getTenantId())).count());
        assertEquals(4, teamMembers.stream().filter(member -> Long.valueOf(23L).equals(member.getTenantId())).count());
        assertTrue(teamAccounts.stream().allMatch(account -> "tenant".equals(account.getUserType())));
        assertTrue(teamAccounts.stream().allMatch(account -> passwordEncoder.matches("Demo@123456", account.getPasswordHash())));
        assertTrue(teamMembers.stream().anyMatch(member -> "admin".equals(member.getRoleCode())));
        assertTrue(teamMembers.stream().anyMatch(member -> "member".equals(member.getRoleCode())));
    }

    /**
     * 验证专业版演示租户会写入真实数据库线索，线索列表页面应通过 crm_lead 表读取而不是内存模拟。
     */
    @Test
    void shouldSeedProfessionalTenantLeadsIntoDatabase() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        UserAccount platformAccount = new UserAccount(9L, "平台管理员", "platform-admin@example.com",
                passwordEncoder.encode("Demo@123456"));
        platformAccount.changeIdentity("platform", "platform_admin");
        UserAccount freeAccount = new UserAccount(11L, "免费版用户", "tenant-free@example.com",
                passwordEncoder.encode("Demo@123456"));
        UserAccount basicAccount = new UserAccount(12L, "基础版用户", "tenant-basic@example.com",
                passwordEncoder.encode("Demo@123456"));
        UserAccount proAccount = new UserAccount(13L, "专业版用户", "tenant-pro@example.com",
                passwordEncoder.encode("Demo@123456"));
        Tenant freeTenant = new Tenant(21L, "星河科技");
        Tenant basicTenant = new Tenant(22L, "北辰咨询");
        Tenant proTenant = new Tenant(23L, "云帆贸易");
        when(userAccountMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(platformAccount, freeAccount,
                        new UserAccount(101L, "星河销售主管", "demo-free-admin@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(102L, "星河客户经理", "demo-free-sales@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        basicAccount,
                        new UserAccount(103L, "北辰销售主管", "demo-basic-admin@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(104L, "北辰客户经理", "demo-basic-sales@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(105L, "北辰交付顾问", "demo-basic-consultant@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        proAccount,
                        new UserAccount(106L, "云帆销售主管", "demo-pro-admin@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(107L, "云帆华东销售", "demo-pro-east@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(108L, "云帆华南销售", "demo-pro-south@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(109L, "云帆售前顾问", "demo-pro-presales@example.com",
                                passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(freeTenant, basicTenant, proTenant);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(31L, 21L, 11L, "owner"),
                        new TenantMember(32L, 22L, 12L, "owner"),
                        new TenantMember(33L, 23L, 13L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(41L, 21L, "free", "demo_seed"),
                        new Subscription(42L, 22L, "basic", "demo_seed"),
                        new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");

        service.seedDemoTenants();

        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper, times(15)).insert(leadCaptor.capture());
        List<Lead> leads = leadCaptor.getAllValues();
        assertTrue(leads.stream().allMatch(lead -> Long.valueOf(23L).equals(lead.getTenantId())));
        assertTrue(leads.stream().allMatch(lead -> Long.valueOf(13L).equals(lead.getOwnerUserId())));
        assertEquals(15, leads.stream().map(Lead::getName).distinct().count());
        assertTrue(leads.stream().map(Lead::getSource).collect(Collectors.toSet()).size() >= 5);
    }

    /**
     * 验证三类演示企业会写入真实 CRM 样例数据，避免免费版和基础版进入系统后仍是空页面。
     */
    @Test
    void shouldSeedDemoCrmSamplesForAllPlanLevels() throws Exception {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(9L, "平台管理员", "platform-admin@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(11L, "免费版用户", "tenant-free@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(12L, "基础版用户", "tenant-basic@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(13L, "专业版用户", "tenant-pro@example.com", passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Tenant(21L, "星河科技"), new Tenant(22L, "北辰咨询"), new Tenant(23L, "云帆贸易"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantMember(31L, 21L, 11L, "owner"),
                new TenantMember(32L, 22L, 12L, "owner"),
                new TenantMember(33L, 23L, 13L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Subscription(41L, 21L, "free", "demo_seed"),
                new Subscription(42L, 22L, "basic", "demo_seed"),
                new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contactMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        long[] customerId = {100L};
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", customerId[0]++);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, customerMapper, contactMapper,
                opportunityMapper, followTaskMapper, true, "Demo@123456");

        service.seedDemoTenants();

        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        ArgumentCaptor<Contact> contactCaptor = ArgumentCaptor.forClass(Contact.class);
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(customerMapper, times(10)).insert(customerCaptor.capture());
        verify(contactMapper, times(10)).insert(contactCaptor.capture());
        verify(opportunityMapper, times(10)).insert(opportunityCaptor.capture());
        verify(followTaskMapper, times(10)).insert(taskCaptor.capture());
        assertEquals("21,21,22,22,23,23,23,23,23,23", customerCaptor.getAllValues().stream()
                .map(Customer::getTenantId).map(String::valueOf).collect(Collectors.joining(",")));
        assertTrue(opportunityCaptor.getAllValues().stream().anyMatch(opportunity -> "won".equals(opportunity.getStatus())));
        assertTrue(opportunityCaptor.getAllValues().stream().anyMatch(opportunity -> "lost".equals(opportunity.getStatus())
                && opportunity.getLossReason() != null));
        assertTrue(taskCaptor.getAllValues().stream().anyMatch(task -> "completed".equals(task.getStatus())));
        assertTrue(taskCaptor.getAllValues().stream().anyMatch(task -> "pending".equals(task.getStatus())));
        List<Customer> professionalCustomers = customerCaptor.getAllValues().stream()
                .filter(customer -> Long.valueOf(23L).equals(customer.getTenantId()))
                .collect(Collectors.toList());
        assertEquals(2, professionalCustomers.stream().filter(customer -> "vip".equals(customer.getPriority())).count());
        assertTrue(professionalCustomers.stream().filter(customer -> "high".equals(customer.getPriority())).count() >= 1);
        List<FollowTask> professionalTasks = taskCaptor.getAllValues().stream()
                .filter(task -> Long.valueOf(23L).equals(task.getTenantId()))
                .collect(Collectors.toList());
        LocalDate today = LocalDate.now();
        assertTrue(professionalTasks.stream().anyMatch(task -> "pending".equals(task.getStatus())
                && task.getDueAt().toLocalDate().equals(today)));
        assertTrue(professionalTasks.stream().anyMatch(task -> "pending".equals(task.getStatus())
                && task.getDueAt().toLocalDate().isBefore(today)));
        assertTrue(professionalTasks.stream().anyMatch(task -> "pending".equals(task.getStatus())
                && task.getDueAt().toLocalDate().isAfter(today)));
        assertTrue(professionalTasks.stream().anyMatch(task -> "completed".equals(task.getStatus())
                && task.getCompletedAt() != null && task.getCompletedAt().toLocalDate().isBefore(today.minusDays(30))));
        assertTrue(professionalTasks.stream().anyMatch(task -> "closed".equals(task.getStatus())));
        assertTrue(professionalTasks.stream().allMatch(task -> task.getSourceId() != null));
    }

    /**
     * 验证专业版演示租户会写入真实站内通知，通知来源必须指向已落库的客户、商机和跟进任务。
     */
    @Test
    void shouldSeedProfessionalTenantNotificationsWithBusinessSources() throws Exception {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(9L, "平台管理员", "platform-admin@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(11L, "免费版用户", "tenant-free@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(12L, "基础版用户", "tenant-basic@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(13L, "专业版用户", "tenant-pro@example.com", passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Tenant(21L, "星河科技"), new Tenant(22L, "北辰咨询"), new Tenant(23L, "云帆贸易"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantMember(31L, 21L, 11L, "owner"),
                new TenantMember(32L, 22L, 12L, "owner"),
                new TenantMember(33L, 23L, 13L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Subscription(41L, 21L, "free", "demo_seed"),
                new Subscription(42L, 22L, "basic", "demo_seed"),
                new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contactMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(notificationMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        long[] customerId = {100L};
        long[] opportunityId = {900L};
        long[] taskId = {800L};
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", customerId[0]++);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", opportunityId[0]++);
            return 1;
        }).when(opportunityMapper).insert(any(Opportunity.class));
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", taskId[0]++);
            return 1;
        }).when(followTaskMapper).insert(any(FollowTask.class));
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, customerMapper, contactMapper,
                opportunityMapper, followTaskMapper, true, "Demo@123456");
        ReflectionTestUtils.setField(service, "notificationMapper", notificationMapper);

        service.seedDemoTenants();

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationMapper, times(12)).insert(notificationCaptor.capture());
        List<Notification> professionalNotifications = notificationCaptor.getAllValues().stream()
                .filter(notification -> Long.valueOf(23L).equals(notification.getTenantId()))
                .collect(Collectors.toList());
        assertTrue(professionalNotifications.stream().allMatch(notification -> Long.valueOf(13L).equals(notification.getRecipientUserId())));
        assertTrue(professionalNotifications.stream().anyMatch(notification -> "customer".equals(notification.getSourceType())
                && notification.getSourceId() != null && "priority_customer".equals(notification.getNotificationType())));
        assertTrue(professionalNotifications.stream().anyMatch(notification -> "follow_task".equals(notification.getSourceType())
                && notification.getSourceId() != null && "task_overdue".equals(notification.getNotificationType())));
        assertTrue(professionalNotifications.stream().anyMatch(notification -> "opportunity".equals(notification.getSourceType())
                && notification.getSourceId() != null && "opportunity_stage_changed".equals(notification.getNotificationType())));
    }

    /**
     * 验证三类演示企业会写入订单、支付回调和退款样例，支撑小范围付费试用阶段展示商业闭环。
     */
    @Test
    void shouldSeedDemoBillingSamplesForAllPlanLevels() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        PaymentCallbackRecordMapper paymentCallbackRecordMapper = mock(PaymentCallbackRecordMapper.class);
        RefundRecordMapper refundRecordMapper = mock(RefundRecordMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(9L, "平台管理员", "platform-admin@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(11L, "免费版用户", "tenant-free@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(12L, "基础版用户", "tenant-basic@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(13L, "专业版用户", "tenant-pro@example.com", passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Tenant(21L, "星河科技"), new Tenant(22L, "北辰咨询"), new Tenant(23L, "云帆贸易"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantMember(31L, 21L, 11L, "owner"),
                new TenantMember(32L, 22L, 12L, "owner"),
                new TenantMember(33L, 23L, 13L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Subscription(41L, 21L, "free", "demo_seed"),
                new Subscription(42L, 22L, "basic", "demo_seed"),
                new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        when(orderMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(paymentCallbackRecordMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(refundRecordMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");
        ReflectionTestUtils.setField(service, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(service, "paymentCallbackRecordMapper", paymentCallbackRecordMapper);
        ReflectionTestUtils.setField(service, "refundRecordMapper", refundRecordMapper);

        service.seedDemoTenants();

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        ArgumentCaptor<PaymentCallbackRecord> callbackCaptor = ArgumentCaptor.forClass(PaymentCallbackRecord.class);
        ArgumentCaptor<RefundRecord> refundCaptor = ArgumentCaptor.forClass(RefundRecord.class);
        verify(orderMapper, times(8)).insert(orderCaptor.capture());
        verify(paymentCallbackRecordMapper, times(8)).insert(callbackCaptor.capture());
        verify(refundRecordMapper).insert(refundCaptor.capture());
        List<Order> orders = orderCaptor.getAllValues();
        assertEquals(3, orders.stream().filter(order -> "failed".equals(order.getStatus())).count());
        assertEquals(2, orders.stream().filter(order -> "renewal".equals(order.getOrderType())).count());
        assertTrue(orders.stream().anyMatch(order -> "DEMO-professional-PURCHASE".equals(order.getOrderNo())
                && "paid".equals(order.getStatus())));
        assertTrue(callbackCaptor.getAllValues().stream()
                .anyMatch(callback -> "conflict".equals(callback.getReconciliationStatus())
                        || "matched".equals(callback.getReconciliationStatus())));
        RefundRecord refund = refundCaptor.getValue();
        assertEquals("DEMO-professional-PURCHASE", refund.getOrderNo());
        assertEquals("succeeded", refund.getRefundStatus());
    }

    /**
     * 验证演示租户补齐产品、报价、合同、生命周期、导入模板和目标样例，支撑准商业验收演示。
     */
    @Test
    void shouldSeedDemoCommercialReadinessSamplesForAllPlanLevels() throws Exception {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ProductMapper productMapper = mock(ProductMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        ApprovalDefinitionMapper approvalDefinitionMapper = mock(ApprovalDefinitionMapper.class);
        CustomerLifecycleHistoryMapper lifecycleHistoryMapper = mock(CustomerLifecycleHistoryMapper.class);
        ImportMappingTemplateMapper templateMapper = mock(ImportMappingTemplateMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(9L, "平台管理员", "platform-admin@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(11L, "免费版用户", "tenant-free@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(12L, "基础版用户", "tenant-basic@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(13L, "专业版用户", "tenant-pro@example.com", passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Tenant(21L, "星河科技"), new Tenant(22L, "北辰咨询"), new Tenant(23L, "云帆贸易"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantMember(31L, 21L, 11L, "owner"),
                new TenantMember(32L, 22L, 12L, "owner"),
                new TenantMember(33L, 23L, 13L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Subscription(41L, 21L, "free", "demo_seed"),
                new Subscription(42L, 22L, "basic", "demo_seed"),
                new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contactMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(productMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(quoteMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contractMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(approvalDefinitionMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(lifecycleHistoryMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(templateMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(targetMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        long[] customerId = {100L};
        long[] opportunityId = {900L};
        long[] quoteId = {1200L};
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", customerId[0]++);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", opportunityId[0]++);
            return 1;
        }).when(opportunityMapper).insert(any(Opportunity.class));
        doAnswer(invocation -> {
            assignId(invocation.getArgument(0), "id", quoteId[0]++);
            return 1;
        }).when(quoteMapper).insert(any(Quote.class));
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, customerMapper, contactMapper,
                opportunityMapper, followTaskMapper, true, "Demo@123456");
        ReflectionTestUtils.setField(service, "productMapper", productMapper);
        ReflectionTestUtils.setField(service, "quoteMapper", quoteMapper);
        ReflectionTestUtils.setField(service, "contractMapper", contractMapper);
        ReflectionTestUtils.setField(service, "approvalDefinitionMapper", approvalDefinitionMapper);
        ReflectionTestUtils.setField(service, "customerLifecycleHistoryMapper", lifecycleHistoryMapper);
        ReflectionTestUtils.setField(service, "importMappingTemplateMapper", templateMapper);
        ReflectionTestUtils.setField(service, "memberSalesTargetMapper", targetMapper);

        service.seedDemoTenants();

        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        ArgumentCaptor<Quote> quoteCaptor = ArgumentCaptor.forClass(Quote.class);
        ArgumentCaptor<Contract> contractCaptor = ArgumentCaptor.forClass(Contract.class);
        ArgumentCaptor<ApprovalDefinition> approvalDefinitionCaptor = ArgumentCaptor.forClass(ApprovalDefinition.class);
        ArgumentCaptor<CustomerLifecycleHistory> lifecycleCaptor = ArgumentCaptor.forClass(CustomerLifecycleHistory.class);
        ArgumentCaptor<ImportMappingTemplate> templateCaptor = ArgumentCaptor.forClass(ImportMappingTemplate.class);
        ArgumentCaptor<MemberSalesTarget> targetCaptor = ArgumentCaptor.forClass(MemberSalesTarget.class);
        verify(productMapper, times(6)).insert(productCaptor.capture());
        verify(quoteMapper, times(3)).insert(quoteCaptor.capture());
        verify(contractMapper, times(3)).insert(contractCaptor.capture());
        verify(approvalDefinitionMapper, times(12)).insert(approvalDefinitionCaptor.capture());
        verify(lifecycleHistoryMapper, times(10)).insert(lifecycleCaptor.capture());
        verify(templateMapper, times(6)).insert(templateCaptor.capture());
        verify(targetMapper, times(9)).insert(targetCaptor.capture());
        assertEquals("21,21,22,22,23,23", productCaptor.getAllValues().stream()
                .map(Product::getTenantId).map(String::valueOf).collect(Collectors.joining(",")));
        assertTrue(quoteCaptor.getAllValues().stream().allMatch(quote -> quote.getOpportunityId() != null));
        assertTrue(contractCaptor.getAllValues().stream().allMatch(contract -> contract.getCustomerId() != null
                && contract.getOpportunityId() != null && contract.getContractNo().startsWith("DEMO-CRM-")));
        assertEquals("quote,contract,customer_transfer,bulk_operation", approvalDefinitionCaptor.getAllValues().stream()
                .filter(definition -> Long.valueOf(23L).equals(definition.getTenantId()))
                .map(ApprovalDefinition::getObjectType).collect(Collectors.joining(",")));
        assertTrue(lifecycleCaptor.getAllValues().stream().anyMatch(history -> "active".equals(history.getToStage())));
        assertTrue(templateCaptor.getAllValues().stream().anyMatch(template -> "customer".equals(template.getObjectType())));
        assertEquals("month,quarter,year", targetCaptor.getAllValues().stream()
                .filter(target -> Long.valueOf(23L).equals(target.getTenantId()))
                .map(MemberSalesTarget::getTargetPeriodType).collect(Collectors.joining(",")));
    }

    /**
     * 验证专业版演示线索按名称幂等写入，应用重复启动不会污染线索池。
     */
    @Test
    void shouldSkipExistingProfessionalDemoLeadsWhenSeedRunsAgain() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new UserAccount(9L, "平台管理员", "platform-admin@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(11L, "免费版用户", "tenant-free@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(12L, "基础版用户", "tenant-basic@example.com", passwordEncoder.encode("Demo@123456")),
                new UserAccount(13L, "专业版用户", "tenant-pro@example.com", passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Tenant(21L, "星河科技"), new Tenant(22L, "北辰咨询"), new Tenant(23L, "云帆贸易"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantMember(31L, 21L, 11L, "owner"),
                new TenantMember(32L, 22L, 12L, "owner"),
                new TenantMember(33L, 23L, 13L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Subscription(41L, 21L, "free", "demo_seed"),
                new Subscription(42L, 22L, "basic", "demo_seed"),
                new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");

        service.seedDemoTenants();

        verify(leadMapper, never()).insert(any(Lead.class));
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
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(userAccountMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new UserAccount(11L, "演示用户", "tenant-free@example.com",
                        passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Tenant(21L, "星河科技"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(31L, 21L, 11L, "owner"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(41L, 21L, "free", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");

        service.seedDemoTenants();

        verify(userAccountMapper, never()).insert(any(UserAccount.class));
        verify(tenantMapper, never()).insert(any(Tenant.class));
        verify(tenantMemberMapper, never()).insert(any(TenantMember.class));
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
    }

    /**
     * 验证旧库中已存在但不可登录的演示账号会被幂等修复，避免移除内存兜底后演示登录失败。
     */
    @Test
    void shouldRepairExistingDemoTenantLoginRowsWhenSeedRunsAgain() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        UserAccount platformAccount = new UserAccount(9L, "平台旧账号", "platform-admin@example.com",
                passwordEncoder.encode("old-password"));
        platformAccount.changeStatus("inactive");
        UserAccount freeAccount = new UserAccount(11L, "演示用户", "tenant-free@example.com",
                passwordEncoder.encode("old-password"));
        freeAccount.changeStatus("inactive");
        UserAccount basicAccount = new UserAccount(12L, "基础版用户", "tenant-basic@example.com",
                passwordEncoder.encode("Demo@123456"));
        UserAccount proAccount = new UserAccount(13L, "专业版用户", "tenant-pro@example.com",
                passwordEncoder.encode("Demo@123456"));
        Tenant freeTenant = new Tenant(21L, "星河科技");
        Tenant basicTenant = new Tenant(22L, "北辰咨询");
        Tenant proTenant = new Tenant(23L, "云帆贸易");
        TenantMember inactiveMember = new TenantMember(31L, 21L, 11L, "member");
        inactiveMember.changeStatus("inactive");
        when(userAccountMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(platformAccount, freeAccount,
                        new UserAccount(101L, "星河销售主管", "demo-free-admin@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(102L, "星河客户经理", "demo-free-sales@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        basicAccount,
                        new UserAccount(103L, "北辰销售主管", "demo-basic-admin@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(104L, "北辰客户经理", "demo-basic-sales@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(105L, "北辰交付顾问", "demo-basic-consultant@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        proAccount,
                        new UserAccount(106L, "云帆销售主管", "demo-pro-admin@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(107L, "云帆华东销售", "demo-pro-east@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(108L, "云帆华南销售", "demo-pro-south@example.com",
                                passwordEncoder.encode("Demo@123456")),
                        new UserAccount(109L, "云帆售前顾问", "demo-pro-presales@example.com",
                                passwordEncoder.encode("Demo@123456")));
        when(tenantMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(freeTenant, basicTenant, proTenant);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(inactiveMember,
                        new TenantMember(101L, 21L, 101L, "admin"),
                        new TenantMember(102L, 21L, 102L, "member"),
                        new TenantMember(32L, 22L, 12L, "owner"),
                        new TenantMember(103L, 22L, 103L, "admin"),
                        new TenantMember(104L, 22L, 104L, "member"),
                        new TenantMember(105L, 22L, 105L, "member"),
                        new TenantMember(33L, 23L, 13L, "owner"),
                        new TenantMember(106L, 23L, 106L, "admin"),
                        new TenantMember(107L, 23L, 107L, "member"),
                        new TenantMember(108L, 23L, 108L, "member"),
                        new TenantMember(109L, 23L, 109L, "member"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(41L, 21L, "free", "demo_seed"),
                        new Subscription(42L, 22L, "basic", "demo_seed"),
                        new Subscription(43L, 23L, "professional", "demo_seed"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        DemoTenantSeedService service = new DemoTenantSeedService(passwordEncoder, userAccountMapper,
                tenantMapper, tenantMemberMapper, subscriptionMapper, leadMapper, mock(CustomerMapper.class),
                mock(ContactMapper.class), mock(OpportunityMapper.class), mock(FollowTaskMapper.class),
                true, "Demo@123456");

        service.seedDemoTenants();

        assertEquals("active", platformAccount.getStatus());
        assertEquals("platform", platformAccount.getUserType());
        assertEquals("platform_admin", platformAccount.getRoleCode());
        assertTrue(passwordEncoder.matches("Demo@123456", platformAccount.getPasswordHash()));
        assertEquals("active", freeAccount.getStatus());
        assertEquals("tenant", freeAccount.getUserType());
        assertEquals("owner", freeAccount.getRoleCode());
        assertTrue(passwordEncoder.matches("Demo@123456", freeAccount.getPasswordHash()));
        assertEquals("owner", basicAccount.getRoleCode());
        assertEquals("owner", proAccount.getRoleCode());
        assertEquals("active", inactiveMember.getStatus());
        assertEquals("owner", inactiveMember.getRoleCode());
        verify(userAccountMapper, org.mockito.Mockito.times(7)).updateById(any(UserAccount.class));
        verify(tenantMemberMapper).updateById(inactiveMember);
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
