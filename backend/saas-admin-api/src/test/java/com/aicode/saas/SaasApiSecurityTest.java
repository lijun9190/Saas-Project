package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.billing.mapper.EntitlementUsageMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.mapper.ApprovalRuleMapper;
import com.aicode.saas.module.crm.mapper.FieldRuleMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.ObjectSharingMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketRecordMapper;
import com.aicode.saas.module.crm.mapper.TicketSlaRuleMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.module.rbac.mapper.PermissionMapper;
import com.aicode.saas.module.rbac.mapper.RoleMapper;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.Permission;
import com.aicode.saas.module.rbac.model.Role;
import com.aicode.saas.module.rbac.model.RolePermission;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.security.JwtTokenService;
import com.aicode.saas.security.LoginUser;
import com.jayway.jsonpath.JsonPath;
import com.aicode.saas.service.CommercialFeatureEntitlements;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.SaasMvpService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SaaS API 安全测试，验证租户后台与平台后台的认证和权限边界。
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
        "saas.mybatis.enabled=false",
        "saas.demo.seed.enabled=false",
        "saas.demo.seed.default-password=test-demo-seed-password",
        "saas.security.jwt-secret=test-jwt-secret-for-saas-api-security-tests-2026",
        "saas.security.expose-password-reset-token=true"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SaasApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockBean
    private SaasMvpService legacyService;

    @MockBean
    private PlanMapper planMapper;

    @MockBean
    private PlanEntitlementMapper planEntitlementMapper;

    @MockBean
    private OrderMapper orderMapper;

    @MockBean
    private SubscriptionMapper subscriptionMapper;

    @MockBean
    private EntitlementUsageMapper entitlementUsageMapper;

    @MockBean
    private PaymentCallbackRecordMapper paymentCallbackRecordMapper;

    @MockBean
    private RefundRecordMapper refundRecordMapper;

    @MockBean
    private LeadMapper leadMapper;

    @MockBean
    private LeadFollowRecordMapper leadFollowRecordMapper;

    @MockBean
    private CustomerMapper customerMapper;

    @MockBean
    private ContactMapper contactMapper;

    @MockBean
    private OpportunityMapper opportunityMapper;

    @MockBean
    private FollowTaskMapper followTaskMapper;

    @MockBean
    private CrmActivityMapper crmActivityMapper;

    @MockBean
    private CrmActivityRelationMapper crmActivityRelationMapper;

    @MockBean
    private LeadAssignmentHistoryMapper leadAssignmentHistoryMapper;

    @MockBean
    private CustomerOwnerHistoryMapper customerOwnerHistoryMapper;

    @MockBean
    private ObjectSharingMapper objectSharingMapper;

    @MockBean
    private CustomerSuccessVisitMapper customerSuccessVisitMapper;

    @MockBean
    private CustomerNoteMapper customerNoteMapper;

    @MockBean
    private ApprovalRuleMapper approvalRuleMapper;

    @MockBean
    private FieldRuleMapper fieldRuleMapper;

    @MockBean
    private TicketMapper ticketMapper;

    @MockBean
    private TicketRecordMapper ticketRecordMapper;

    @MockBean
    private TicketSlaRuleMapper ticketSlaRuleMapper;

    @MockBean
    private OpportunityStageHistoryMapper opportunityStageHistoryMapper;

    @MockBean
    private SalesStageMapper salesStageMapper;

    @MockBean
    private TenantMapper tenantMapper;

    @MockBean
    private TenantDepartmentMapper tenantDepartmentMapper;

    @MockBean
    private TenantMemberMapper tenantMemberMapper;

    @MockBean
    private UserAccountMapper userAccountMapper;

    @MockBean
    private AuditLogMapper auditLogMapper;

    @MockBean
    private LoginLogMapper loginLogMapper;

    @MockBean
    private RolePermissionMapper rolePermissionMapper;

    @MockBean
    private PermissionMapper permissionMapper;

    @MockBean
    private RoleMapper roleMapper;

    @MockBean
    private CommercialLimitGuardService commercialLimitGuardService;

    /**
     * 为无真实数据源的 MockMvc 测试准备数据库账号，认证链路不再依赖内存兜底用户。
     */
    @BeforeEach
    void stubDefaultDatabaseLoginUsers() {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccount tenantAdmin = new UserAccount(1L, "租户管理员", "tenant-admin@example.com",
                passwordEncoder.encode("12345678"));
        when(userAccountMapper.selectOne(any())).thenReturn(tenantAdmin);
        doAnswer(invocation -> defaultTokenUserById(invocation.getArgument(0)))
                .when(userAccountMapper).selectById(any());
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(1L, 1L, 1L, "owner"));
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "free", "register"));
        when(planEntitlementMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(planEntitlementMapper.selectOne(any())).thenReturn(null);
        when(entitlementUsageMapper.selectOne(any())).thenReturn(null);
        when(fieldRuleMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(customerSuccessVisitMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(crmActivityMapper.selectOne(any())).thenReturn(null);
        when(crmActivityMapper.update(any(), any())).thenReturn(1);
        when(crmActivityRelationMapper.selectOne(any())).thenReturn(null);
        // 自动生成的跟进任务和商机阶段历史也依赖数据库主键回填，用默认桩覆盖未单独设置的安全用例。
        doAnswer(invocation -> {
            FollowTask task = invocation.getArgument(0);
            if (task.getId() == null) {
                ReflectionTestUtils.setField(task, "id", 99003L);
            }
            return 1;
        }).when(followTaskMapper).insert(any(FollowTask.class));
        doAnswer(invocation -> {
            OpportunityStageHistory history = invocation.getArgument(0);
            if (history.getId() == null) {
                ReflectionTestUtils.setField(history, "id", 99004L);
            }
            return 1;
        }).when(opportunityStageHistoryMapper).insert(any(OpportunityStageHistory.class));
        // 统一活动同步依赖数据库回填主键，MockMvc 安全测试需要模拟 MyBatis 插入后的 ID 行为。
        doAnswer(invocation -> {
            CrmActivity activity = invocation.getArgument(0);
            ReflectionTestUtils.setField(activity, "id", 99001L);
            return 1;
        }).when(crmActivityMapper).insert(any(CrmActivity.class));
        doAnswer(invocation -> {
            CrmActivityRelation relation = invocation.getArgument(0);
            ReflectionTestUtils.setField(relation, "id", 99002L);
            return 1;
        }).when(crmActivityRelationMapper).insert(any(CrmActivityRelation.class));
        doAnswer(invocation -> 1).when(entitlementUsageMapper).insert(any());
    }

    /**
     * 验证登录成功后返回 JWT，前端可用该凭证访问受保护接口。
     */
    @Test
    void shouldLoginAndReturnToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"12345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token", not(blankOrNullString())));
    }

    /**
     * 验证登录接口返回的 JWT 可立即访问受保护接口，覆盖前端登录后进入工作台的认证闭环。
     */
    @Test
    void shouldUseReturnedLoginTokenForAuthenticatedApi() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"12345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.data.token");

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.email").value("tenant-admin@example.com"));
    }

    /**
     * 验证登录成功会写入非精确登录地区，平台只保留内网/本机/公网等区域归类。
     */
    @Test
    void shouldWriteCoarseLoginRegionWhenLoginSucceeds() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(request -> {
                            request.setRemoteAddr("10.0.0.8");
                            return request;
                        })
                        .contentType("application/json")
                        .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"12345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        org.mockito.ArgumentCaptor<LoginLog> loginLogCaptor = org.mockito.ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper).insert(loginLogCaptor.capture());
        Assertions.assertEquals("内网地址", reflectedLoginRegion(loginLogCaptor.getValue()));
    }

    /**
     * 验证登录失败同样写入非精确登录地区，避免只记录成功登录来源而漏掉异常尝试。
     */
    @Test
    void shouldWriteCoarseLoginRegionWhenLoginFails() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(request -> {
                            request.setRemoteAddr("203.0.113.10");
                            return request;
                        })
                        .contentType("application/json")
                        .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"bad-password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        org.mockito.ArgumentCaptor<LoginLog> loginLogCaptor = org.mockito.ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper).insert(loginLogCaptor.capture());
        Assertions.assertEquals("公网地址", reflectedLoginRegion(loginLogCaptor.getValue()));
    }

    /**
     * 验证真实用户登录时审计写入异常不会放大成登录接口 500。
     */
    @Test
    void shouldReturnTokenWhenLoginAuditWriteFails() throws Exception {
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com",
                new BCryptPasswordEncoder().encode("12345678"));
        TenantMember member = new TenantMember(20L, 99L, 10L, "admin");
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        doThrow(new RuntimeException("audit table missing")).when(auditLogMapper).insert(any(AuditLog.class));

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":\"real-user@example.com\",\"password\":\"12345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.tenantId").value(99));
    }

    /**
     * 验证真实用户表查询异常时不会回落内存演示账号，并返回认证存储不可用的稳定提示。
     */
    @Test
    void shouldRejectDemoUserWhenPersistedUserLookupFails() throws Exception {
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenThrow(new RuntimeException("sys_user missing"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"12345678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("登录服务暂不可用，请稍后重试"));
    }

    /**
     * 验证连续登录失败会触发服务端限流，响应和限流日志不返回密码、Token 或敏感凭证。
     */
    @Test
    void shouldRateLimitRepeatedLoginFailuresWithoutLeakingCredentials() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType("application/json")
                            .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"bad-password-token-secret\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(400))
                    .andExpect(jsonPath("$.message").value("账号或密码错误"));
        }

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":\"tenant-admin@example.com\",\"password\":\"bad-password-token-secret\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("登录失败次数过多，请稍后再试"))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.message", not(containsString("bad-password-token-secret"))))
                .andExpect(jsonPath("$.message", not(containsString("token"))))
                .andExpect(jsonPath("$.message", not(containsString("password"))));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        AuditLog lastAudit = auditLogCaptor.getAllValues().get(auditLogCaptor.getAllValues().size() - 1);
        Assertions.assertEquals("auth.login_rate_limited", lastAudit.getAction());
        Assertions.assertFalse(lastAudit.getDetail().contains("bad-password-token-secret"));
        Assertions.assertFalse(lastAudit.getDetail().toLowerCase().contains("token"));
        Assertions.assertFalse(lastAudit.getDetail().toLowerCase().contains("password"));
        org.mockito.ArgumentCaptor<LoginLog> loginLogCaptor = org.mockito.ArgumentCaptor.forClass(LoginLog.class);
        verify(loginLogMapper, atLeastOnce()).insert(loginLogCaptor.capture());
        LoginLog lastLoginLog = loginLogCaptor.getAllValues().get(loginLogCaptor.getAllValues().size() - 1);
        Assertions.assertEquals("failed", lastLoginLog.getLoginResult());
        Assertions.assertEquals("登录失败次数过多，请稍后再试", lastLoginLog.getFailureReason());
    }

    /**
     * 验证退出登录接口必须携带有效登录态，避免匿名请求制造无归属审计记录。
     */
    @Test
    void shouldRejectAnonymousLogout() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());

        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证租户用户退出登录会写入安全审计，响应和审计详情都不能包含 Token。
     */
    @Test
    void shouldLogoutTenantUserAndWriteAuditLogWithoutToken() throws Exception {
        String token = tenantToken("owner");

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.loggedOut").value(true))
                .andExpect(jsonPath("$.data.token").doesNotExist());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(10L, auditLog.getActorUserId());
        Assertions.assertEquals("auth.logout", auditLog.getAction());
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        Assertions.assertFalse(auditLog.getDetail().contains(token));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 验证 Bearer 认证方案名大小写不敏感，兼容标准客户端发送的小写 scheme。
     */
    @Test
    void shouldAuthenticateLowercaseBearerToken() throws Exception {
        String token = tenantToken("owner");

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.email").value("tenant-member@example.com"));
    }

    /**
     * 验证平台用户退出登录会写入平台级审计，不绑定租户编号。
     */
    @Test
    void shouldLogoutPlatformUserAndWritePlatformAuditLog() throws Exception {
        String token = jwtTokenService.createToken(new LoginUser(2L, null,
                "platform-admin@example.com", "platform", "platform_admin"));

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.loggedOut").value(true))
                .andExpect(jsonPath("$.data.token").doesNotExist());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("auth.platform_logout", auditLog.getAction());
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        Assertions.assertFalse(auditLog.getDetail().contains(token));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 验证租户用户注册成功后会直接拿到 JWT 和租户管理员身份，前端可无缝进入企业后台。
     */
    @Test
    void shouldRegisterTenantOwnerAndReturnToken() throws Exception {
        when(userAccountMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            ReflectionTestUtils.setField(account, "id", 100L);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        doAnswer(invocation -> {
            Tenant tenant = invocation.getArgument(0);
            ReflectionTestUtils.setField(tenant, "id", 200L);
            return 1;
        }).when(tenantMapper).insert(any(Tenant.class));

        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"name\":\"新注册用户\",\"email\":\"new-user@example.com\",\"password\":\"12345678\",\"tenantName\":\"星河科技\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.userType").value("tenant"))
                .andExpect(jsonPath("$.data.roleCode").value("owner"))
                .andExpect(jsonPath("$.data.tenantId", not(blankOrNullString())));
    }

    /**
     * 验证注册接口具备基础限速，避免公开注册入口被高频滥用。
     */
    @Test
    void shouldRateLimitRepeatedTenantRegistrations() throws Exception {
        when(userAccountMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            ReflectionTestUtils.setField(account, "id", 100L);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));
        doAnswer(invocation -> {
            Tenant tenant = invocation.getArgument(0);
            ReflectionTestUtils.setField(tenant, "id", 200L);
            return 1;
        }).when(tenantMapper).insert(any(Tenant.class));

        for (int index = 0; index < 5; index++) {
            mockMvc.perform(post("/api/auth/register")
                            .contentType("application/json")
                            .content("{\"name\":\"注册用户\",\"email\":\"register-user@example.com\","
                                    + "\"password\":\"12345678\",\"tenantName\":\"星河科技\"}"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"name\":\"注册用户\",\"email\":\"register-user@example.com\","
                                + "\"password\":\"12345678\",\"tenantName\":\"星河科技\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.message").value("操作过于频繁，请稍后再试"));
    }

    /**
     * 验证未登录用户不能访问租户后台接口，避免业务数据裸露。
     */
    @Test
    void shouldRejectAnonymousTenantApi() throws Exception {
        mockMvc.perform(get("/api/tenant/current"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 验证平台账号不能进入租户后台接口，避免平台 Token 绕过租户角色边界触发租户上下文异常。
     */
    @Test
    void shouldRejectPlatformUserFromTenantApi() throws Exception {
        String token = jwtTokenService.createToken(new LoginUser(2L, null,
                "platform-admin@example.com", "platform", "platform_admin"));

        mockMvc.perform(get("/api/tenant/current")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证登录后当前租户摘要查询真实表异常时回落演示数据，避免数据库连接失败导致 500。
     */
    @Test
    void shouldReturnCurrentTenantFallbackWhenTenantMapperFails() throws Exception {
        String token = login("tenant-admin@example.com");
        when(tenantMapper.selectById(1L)).thenThrow(new RuntimeException("database access denied"));

        mockMvc.perform(get("/api/tenant/current")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("星河科技"));
    }

    /**
     * 验证租户用户可读取自己的 RBAC 权限摘要，权限由服务端登录角色计算。
     */
    @Test
    void shouldReturnCurrentTenantPermissions() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/tenant/permissions/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.roleScope").value("tenant"))
                .andExpect(jsonPath("$.data.roleCode").value("owner"))
                .andExpect(jsonPath("$.data.permissions", hasItem("member.manage")))
                .andExpect(jsonPath("$.data.permissions", hasItem("crm.lead.manage")))
                .andExpect(jsonPath("$.data.permissions", hasItem("billing.manage")));
    }

    /**
     * 验证租户登录用户可通过租户后台修改自己的密码，响应不返回明文密码或密码摘要。
     */
    @Test
    void shouldChangeCurrentTenantUserPassword() throws Exception {
        String token = login("tenant-admin@example.com");
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccount account = new UserAccount(1L, "租户管理员", "tenant-admin@example.com",
                passwordEncoder.encode("old-pass-123"));
        when(userAccountMapper.selectById(1L)).thenReturn(account);

        mockMvc.perform(patch("/api/tenant/account/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"oldPassword\":\"old-pass-123\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.changed").value(true))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.token").doesNotExist());

        Assertions.assertTrue(passwordEncoder.matches("new-pass-123", account.getPasswordHash()));
        verify(userAccountMapper).updateById(account);
    }

    /**
     * 验证旧密码错误时租户改密返回清晰中文错误，并且不会写入新密码摘要。
     */
    @Test
    void shouldRejectTenantPasswordChangeWhenOldPasswordWrong() throws Exception {
        String token = login("tenant-admin@example.com");
        UserAccount account = new UserAccount(1L, "租户管理员", "tenant-admin@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        when(userAccountMapper.selectById(1L)).thenReturn(account);

        mockMvc.perform(patch("/api/tenant/account/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"oldPassword\":\"wrong-pass\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("旧密码不正确"));

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证新密码过短时租户改密返回清晰中文错误，并且不会查询或更新账号。
     */
    @Test
    void shouldRejectTenantPasswordChangeWhenNewPasswordTooShort() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(patch("/api/tenant/account/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"oldPassword\":\"old-pass-123\",\"newPassword\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("密码长度不能少于 6 位"));

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证登录态用户账号不存在时租户改密返回清晰中文错误，不泄露数据库细节。
     */
    @Test
    void shouldRejectTenantPasswordChangeWhenAccountMissing() throws Exception {
        String token = login("tenant-admin@example.com");
        // 第一次查询供 JWT 会话版本校验使用，第二次查询才模拟业务改密时账号已不存在。
        when(userAccountMapper.selectById(1L))
                .thenReturn(defaultTokenUserById(1L))
                .thenReturn(null);

        mockMvc.perform(patch("/api/tenant/account/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"oldPassword\":\"old-pass-123\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("用户账号不存在"));

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证公开找回密码接口只发起重置流程，不能在未校验一次性令牌时直接改密。
     */
    @Test
    void shouldStartTenantPasswordRecoveryWithoutChangingPassword() throws Exception {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccount account = new UserAccount(30L, "租户成员", "recover-user@example.com",
                passwordEncoder.encode("old-pass-123"));
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(40L, 300L, 30L, "admin"));
        when(tenantMapper.selectById(300L)).thenReturn(new Tenant(300L, "恢复密码企业"));

        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType("application/json")
                        .content("{\"email\":\"recover-user@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.requested").value(true))
                .andExpect(jsonPath("$.data.email").value("r***@example.com"))
                .andExpect(jsonPath("$.data.resetToken").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.jwt").doesNotExist());

        Assertions.assertTrue(passwordEncoder.matches("old-pass-123", account.getPasswordHash()));
        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证租户用户必须携带有效一次性重置令牌才能完成改密，响应和审计都不包含明文密码或密码摘要。
     */
    @Test
    void shouldResetTenantPasswordOnlyWithValidRecoveryToken() throws Exception {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        UserAccount account = new UserAccount(30L, "租户成员", "recover-user@example.com",
                passwordEncoder.encode("old-pass-123"));
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(40L, 300L, 30L, "admin"));
        when(tenantMapper.selectById(300L)).thenReturn(new Tenant(300L, "恢复密码企业"));

        String resetToken = passwordResetToken("recover-user@example.com");

        mockMvc.perform(post("/api/auth/password/reset")
                        .contentType("application/json")
                        .content("{\"email\":\"recover-user@example.com\",\"resetToken\":\"" + resetToken
                                + "\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.reset").value(true))
                .andExpect(jsonPath("$.data.email").value("r***@example.com"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.token").doesNotExist());

        Assertions.assertTrue(passwordEncoder.matches("new-pass-123", account.getPasswordHash()));
        verify(userAccountMapper).updateById(account);
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        Assertions.assertEquals(300L, auditLog.getTenantId());
        Assertions.assertEquals(30L, auditLog.getActorUserId());
        Assertions.assertEquals("auth.password_recovered", auditLog.getAction());
        Assertions.assertFalse(auditLog.getDetail().contains("new-pass-123"));
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("passwordhash"));
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
    }

    /**
     * 验证无效重置令牌不能改密，避免攻击者只凭邮箱和新密码接管账号。
     */
    @Test
    void shouldRejectPasswordResetWhenRecoveryTokenInvalid() throws Exception {
        UserAccount account = new UserAccount(30L, "租户成员", "recover-user@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(40L, 300L, 30L, "admin"));
        when(tenantMapper.selectById(300L)).thenReturn(new Tenant(300L, "恢复密码企业"));

        mockMvc.perform(post("/api/auth/password/reset")
                        .contentType("application/json")
                        .content("{\"email\":\"recover-user@example.com\",\"resetToken\":\"bad-token\","
                                + "\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("密码重置令牌无效或已过期"));

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证找回密码发起接口具备基础限速，避免高频邮箱枚举和重置令牌轰炸。
     */
    @Test
    void shouldRateLimitRepeatedPasswordRecoveryRequests() throws Exception {
        UserAccount account = new UserAccount(30L, "租户成员", "recover-user@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(40L, 300L, 30L, "admin"));
        when(tenantMapper.selectById(300L)).thenReturn(new Tenant(300L, "恢复密码企业"));

        for (int index = 0; index < 5; index++) {
            mockMvc.perform(post("/api/auth/password/forgot")
                            .contentType("application/json")
                            .content("{\"email\":\"recover-user@example.com\"}"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType("application/json")
                        .content("{\"email\":\"recover-user@example.com\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.message").value("操作过于频繁，请稍后再试"));
    }

    /**
     * 验证平台账号不能通过租户找回密码接口重置，避免绕过平台账号安全策略。
     */
    @Test
    void shouldRejectPlatformUserPasswordRecovery() throws Exception {
        UserAccount account = new UserAccount(2L, "平台管理员", "platform-admin@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        account.changeIdentity("platform", "platform_admin");
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);

        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType("application/json")
                        .content("{\"email\":\"platform-admin@example.com\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.requested").value(true))
                .andExpect(jsonPath("$.data.resetToken").doesNotExist());

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证不存在账号找回密码时返回清晰业务错误，不暴露数据库查询细节。
     */
    @Test
    void shouldRejectPasswordRecoveryWhenAccountMissing() throws Exception {
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType("application/json")
                        .content("{\"email\":\"missing-user@example.com\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.requested").value(true))
                .andExpect(jsonPath("$.data.resetToken").doesNotExist());

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证停用账号不能通过找回密码恢复可登录状态，必须先由管理员处理账号状态。
     */
    @Test
    void shouldRejectPasswordRecoveryWhenAccountDisabled() throws Exception {
        UserAccount account = new UserAccount(32L, "停用成员", "disabled-user@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        account.changeStatus("inactive");
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);

        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType("application/json")
                        .content("{\"email\":\"disabled-user@example.com\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.requested").value(true))
                .andExpect(jsonPath("$.data.resetToken").doesNotExist());

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证停用租户下的账号不能自助找回密码，避免恢复后绕过企业停用策略。
     */
    @Test
    void shouldRejectPasswordRecoveryWhenTenantDisabled() throws Exception {
        UserAccount account = new UserAccount(31L, "停用企业成员", "disabled-tenant-user@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(41L, 301L, 31L, "admin"));
        Tenant tenant = new Tenant(301L, "停用企业");
        tenant.changeStatus("disabled");
        when(tenantMapper.selectById(301L)).thenReturn(tenant);

        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType("application/json")
                        .content("{\"email\":\"disabled-tenant-user@example.com\",\"newPassword\":\"new-pass-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.requested").value(true))
                .andExpect(jsonPath("$.data.resetToken").doesNotExist());

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证普通成员不能绕过前端菜单直接调用成员管理接口。
     */
    @Test
    void shouldRejectTenantMemberFromManagingMembers() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(post("/api/tenant/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"email\":\"new-member@example.com\",\"roleCode\":\"member\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证普通成员不能绕过前端按钮隐藏直接启停用其他成员。
     */
    @Test
    void shouldRejectTenantMemberFromUpdatingMemberStatus() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(patch("/api/tenant/members/701/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"status\":\"inactive\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(tenantMemberMapper, never()).updateById(any(TenantMember.class));
    }

    /**
     * 验证普通成员不能绕过前端菜单直接创建套餐订单。
     */
    @Test
    void shouldRejectTenantMemberFromCreatingBillingOrder() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(post("/api/tenant/billing/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"planCode\":\"basic\",\"channel\":\"wechat\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证普通成员不能绕过前端菜单直接导出客户。
     */
    @Test
    void shouldRejectTenantMemberFromExportingCustomers() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(get("/api/tenant/crm/customers/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证普通成员不能绕过前端菜单直接导出线索。
     */
    @Test
    void shouldRejectTenantMemberFromExportingLeads() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(get("/api/tenant/crm/leads/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证只有客户编辑权限的角色不能绕过按钮权限直接删除客户，删除动作必须具备客户删除权限。
     */
    @Test
    void shouldRejectCustomerDeletionWithoutCustomerDeleteButtonPermission() throws Exception {
        String token = tenantToken("customer_editor");
        stubTenantRolePermissions("customer_editor", "crm.customer.manage");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "待删客户", 1L, null, "李总"));

        mockMvc.perform(delete("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(customerMapper, never()).delete(any());
    }

    /**
     * 验证只有客户编辑权限的角色不能直接新增、编辑或删除联系人，联系人维护必须具备联系人维护按钮权限。
     */
    @Test
    void shouldRejectContactMutationWithoutContactManageButtonPermission() throws Exception {
        String token = tenantToken("customer_editor");
        stubTenantRolePermissions("customer_editor", "crm.customer.manage");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "客户", 1L, null, "李总"));
        when(contactMapper.selectOne(any())).thenReturn(new Contact(3012L, 1L, 901L, "旧联系人", "采购", null, null, false));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"新联系人\",\"title\":\"采购\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(patch("/api/tenant/crm/customers/901/contacts/3012")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"更新联系人\",\"title\":\"采购负责人\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(delete("/api/tenant/crm/customers/901/contacts/3012")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(contactMapper, never()).insert(any(Contact.class));
        verify(contactMapper, never()).updateById(any(Contact.class));
        verify(contactMapper, never()).delete(any());
    }

    /**
     * 验证只有客户编辑权限的角色不能直接导入联系人，联系人导入必须具备联系人导入按钮权限。
     */
    @Test
    void shouldRejectContactImportWithoutContactImportButtonPermission() throws Exception {
        String token = tenantToken("customer_editor");
        stubTenantRolePermissions("customer_editor", "crm.customer.manage");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "客户", 1L, null, "李总"));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"content\":\"name,title\\n王总,采购\\n\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(contactMapper, never()).insert(any(Contact.class));
    }

    /**
     * 验证只有客户导出权限的角色不能直接导出联系人，联系人导出必须具备联系人导出按钮权限。
     */
    @Test
    void shouldRejectContactExportWithoutContactExportButtonPermission() throws Exception {
        String token = tenantToken("customer_exporter");
        stubTenantRolePermissions("customer_exporter", "customer.export");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "客户", 1L, null, "李总"));
        when(contactMapper.selectList(any())).thenReturn(Arrays.asList(
                new Contact(3012L, 1L, 901L, "李总", "采购", null, null, true)
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/901/contacts/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(contactMapper, never()).selectList(any());
    }

    /**
     * 验证拥有客户删除按钮权限的角色可以删除客户，并继续沿用客户删除审计语义。
     */
    @Test
    void shouldAllowCustomerDeleteButtonPermissionToDeleteCustomer() throws Exception {
        String token = tenantToken("customer_deleter");
        stubTenantRolePermissions("customer_deleter", "customer.delete");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "待删客户", 1L, null, "李总"));
        when(customerMapper.delete(any())).thenReturn(1);

        mockMvc.perform(delete("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.deleted").value(true));

        verify(customerMapper).delete(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Customer>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
    }

    /**
     * 验证拥有联系人维护按钮权限的角色可以新增联系人，维护权限不再依赖客户编辑权限。
     */
    @Test
    void shouldAllowContactManageButtonPermissionToCreateContact() throws Exception {
        String token = tenantToken("contact_operator");
        stubTenantRolePermissions("contact_operator", "contact.manage");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "客户", 1L, null, "李总"));
        doAnswer(invocation -> {
            Contact contact = invocation.getArgument(0);
            ReflectionTestUtils.setField(contact, "id", 3013L);
            return 1;
        }).when(contactMapper).insert(any(Contact.class));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"新联系人\",\"title\":\"采购\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(3013))
                .andExpect(jsonPath("$.data.name").value("新联系人"));

        verify(contactMapper).insert(any(Contact.class));
    }

    /**
     * 验证拥有联系人导入按钮权限的角色可以导入联系人，导入动作不再依赖客户编辑权限。
     */
    @Test
    void shouldAllowContactImportButtonPermissionToImportContacts() throws Exception {
        String token = tenantToken("contact_importer");
        stubTenantRolePermissions("contact_importer", "contact.import");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "客户", 1L, null, "李总"));
        doAnswer(invocation -> 1).when(contactMapper).insert(any(Contact.class));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"content\":\"name,title\\n王总,采购\\n\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.count").value(1));

        verify(contactMapper).insert(any(Contact.class));
    }

    /**
     * 验证拥有联系人导出按钮权限的角色可以导出联系人，导出动作使用独立按钮权限判断。
     */
    @Test
    void shouldAllowContactExportButtonPermissionToExportContacts() throws Exception {
        String token = tenantToken("contact_exporter");
        stubTenantRolePermissions("contact_exporter", "contact.export");
        stubCustomerCapacity(1L, 500, 1L);
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 500, 50,
                true, false, 20, 0, "none"));
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "客户", 10L, null, "李总"));
        when(contactMapper.selectList(any())).thenReturn(Arrays.asList(
                new Contact(3012L, 1L, 901L, "李总", "采购", null, null, true)
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/901/contacts/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.count").value(1));

        verify(contactMapper).selectList(any());
    }

    /**
     * 验证无 CRM 权限的租户角色不能绕过前端菜单直接新增线索。
     */
    @Test
    void shouldRejectTenantViewerFromCreatingLead() throws Exception {
        String token = tenantToken("viewer");

        mockMvc.perform(post("/api/tenant/crm/leads")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"无权限线索\",\"source\":\"官网\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证无 CRM 权限的租户角色不能绕过前端菜单直接分配线索。
     */
    @Test
    void shouldRejectTenantViewerFromAssigningLead() throws Exception {
        String token = tenantToken("viewer");

        mockMvc.perform(post("/api/tenant/crm/leads/301/assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"ownerUserId\":20}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证普通成员即使具备基础 CRM 权限，也不能执行线索分配。
     */
    @Test
    void shouldRejectTenantMemberFromAssigningLead() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(post("/api/tenant/crm/leads/301/assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"ownerUserId\":20}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证无 CRM 权限的租户角色不能绕过前端菜单直接编辑客户。
     */
    @Test
    void shouldRejectTenantViewerFromUpdatingCustomer() throws Exception {
        String token = tenantToken("viewer");

        mockMvc.perform(patch("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"无权限客户\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 验证租户看板接口会在套餐开通看板权益时返回当前企业摘要。
     */
    @Test
    void shouldReturnTenantDashboardWhenPlanAllowsAnalytics() throws Exception {
        String token = login("tenant-admin@example.com");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "professional", "payment"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(tenantMapper.selectById(1L)).thenReturn(new Tenant(1L, "星河科技"));
        when(tenantMemberMapper.selectCount(any())).thenReturn(3L);
        when(customerMapper.selectCount(any())).thenReturn(18L);
        when(leadMapper.selectCount(any())).thenReturn(12L);

        mockMvc.perform(get("/api/tenant/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("星河科技"))
                .andExpect(jsonPath("$.data.planName").value("专业版"))
                .andExpect(jsonPath("$.data.customerUsage").value(18));
    }

    /**
     * 验证套餐未开通看板功能时，租户看板接口返回业务错误并停止查询摘要数据。
     */
    @Test
    void shouldRejectTenantDashboardWhenPlanDisablesAnalytics() throws Exception {
        String token = login("tenant-admin@example.com");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "free", "register"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 20, false, false));

        mockMvc.perform(get("/api/tenant/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("当前套餐未开通该功能"));
    }

    /**
     * 验证专业版可通过老板看板接口读取汇总指标，接口租户和角色范围都来自登录态。
     */
    @Test
    void shouldReturnBossDashboardSummaryWhenPlanAllowsAnalytics() throws Exception {
        String token = login("tenant-admin@example.com");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "professional", "payment"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList());
        when(followTaskMapper.selectList(any())).thenReturn(Arrays.asList());
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList());

        mockMvc.perform(get("/api/tenant/crm/boss-dashboard/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.planCode").value("professional"))
                .andExpect(jsonPath("$.data.todayNewLeadCount").value(0))
                .andExpect(jsonPath("$.data.highRiskOpportunityCount").value(0));
    }

    /**
     * 验证基础版直接调用老板看板敏感统计接口会被服务端套餐权益拦截，不能绕过前端升级引导。
     */
    @Test
    void shouldRejectBossDashboardEndpointsWhenPlanDisablesAnalytics() throws Exception {
        String token = login("tenant-admin@example.com");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        String[] endpoints = new String[] {
                "/api/tenant/crm/boss-dashboard/summary",
                "/api/tenant/crm/boss-dashboard/member-ranking",
                "/api/tenant/crm/boss-dashboard/conversion-stats",
                "/api/tenant/crm/boss-dashboard/loss-reasons"
        };

        for (String endpoint : endpoints) {
            mockMvc.perform(get(endpoint)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(400))
                    .andExpect(jsonPath("$.message").value("当前套餐未开通老板看板"));
        }
    }

    /**
     * 验证当前企业资料维护只使用登录态租户编号，前端伪造 tenantId 不能修改其他企业资料。
     */
    @Test
    void shouldUpdateCurrentTenantProfileWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Tenant tenant = new Tenant(1L, "旧企业");
        when(tenantMapper.selectById(1L)).thenReturn(tenant);
        doAnswer(invocation -> 1).when(tenantMapper).updateById(any(Tenant.class));

        mockMvc.perform(patch("/api/tenant/current")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"新企业\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("新企业"))
                .andExpect(jsonPath("$.data.status").value("active"));

        verify(tenantMapper).updateById(any(Tenant.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("tenant.profile_updated", auditLog.getAction());
        Assertions.assertEquals("企业资料更新为名称=新企业", auditLog.getDetail());
    }

    /**
     * 验证当前企业资料维护会返回行业、规模、联系人等扩展字段，并继续忽略前端伪造 tenantId。
     */
    @Test
    void shouldUpdateCurrentTenantProfileWithExtendedFields() throws Exception {
        String token = login("tenant-admin@example.com");
        Tenant tenant = new Tenant(1L, "旧企业");
        when(tenantMapper.selectById(1L)).thenReturn(tenant);
        doAnswer(invocation -> 1).when(tenantMapper).updateById(any(Tenant.class));

        mockMvc.perform(patch("/api/tenant/current")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"新企业\",\"industry\":\"企业服务\",\"companySize\":\"51-200人\",\"contactName\":\"王经理\",\"contactPhone\":\"13800138000\",\"contactEmail\":\"owner@example.com\",\"address\":\"上海市浦东新区张江高科 88 号\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("新企业"))
                .andExpect(jsonPath("$.data.status").value("active"))
                .andExpect(jsonPath("$.data.industry").value("企业服务"))
                .andExpect(jsonPath("$.data.companySize").value("51-200人"))
                .andExpect(jsonPath("$.data.contactName").value("王经理"))
                .andExpect(jsonPath("$.data.contactPhone").value("13800138000"))
                .andExpect(jsonPath("$.data.contactEmail").value("owner@example.com"))
                .andExpect(jsonPath("$.data.address").value("上海市浦东新区张江高科 88 号"));

        verify(tenantMapper).updateById(any(Tenant.class));
    }

    /**
     * 验证普通租户用户不能访问平台后台接口，平台运营权限必须单独校验。
     */
    @Test
    void shouldRejectTenantUserFromPlatformApi() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/platform/tenants")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证平台运营账号可以访问平台后台租户列表。
     */
    @Test
    void shouldAllowPlatformUserToAccessPlatformApi() throws Exception {
        String token = login("platform-admin@example.com");

        mockMvc.perform(get("/api/platform/tenants")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    /**
     * 验证平台账号可以读取生产健康检查，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToViewProductionHealthOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);

        mockMvc.perform(get("/api/platform/health")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/health")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.application.status").value("UP"))
                .andExpect(jsonPath("$.data.database.status").value("UP"))
                .andExpect(jsonPath("$.data.subscriptionExpiryJob.status").value("UNKNOWN"))
                .andExpect(jsonPath("$.data.database.errorSummary").doesNotExist());
    }

    /**
     * 验证生产健康检查中的数据库失败摘要会脱敏，避免平台排障入口泄露连接串、密码、Token 或 SQL。
     */
    @Test
    void shouldSanitizeProductionHealthDatabaseFailureResponse() throws Exception {
        String token = login("platform-admin@example.com");
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));

        mockMvc.perform(get("/api/platform/health")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("DEGRADED"))
                .andExpect(jsonPath("$.data.database.status").value("DOWN"))
                .andExpect(jsonPath("$.data.database.errorSummary", not(containsString("jdbc:mysql"))))
                .andExpect(jsonPath("$.data.database.errorSummary", not(containsString("password"))))
                .andExpect(jsonPath("$.data.database.errorSummary", not(containsString("token"))))
                .andExpect(jsonPath("$.data.database.errorSummary", not(containsString("secret"))))
                .andExpect(jsonPath("$.data.database.errorSummary", not(containsString("select *"))))
                .andExpect(jsonPath("$.data.database.errorSummary", containsString("[REDACTED]")));
    }

    /**
     * 验证平台账号可以查看租户健康度摘要，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToViewTenantHealthSummaryOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Order recentPaidOrder = new Order(701L, 88L, "SO-PAID-701", "basic", "wechat", 9900);
        recentPaidOrder.markPaid("wx-paid-701");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentPaidOrder));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/platform/tenant-health/summary")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/tenant-health/summary")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantCount").value(1))
                .andExpect(jsonPath("$.data.recent7ActiveTenantCount").value(1))
                .andExpect(jsonPath("$.data.tenantHealthBuckets[0].tenantId").value(88))
                .andExpect(jsonPath("$.data.tenantHealthBuckets[0].healthStatus").value("healthy"))
                .andExpect(jsonPath("$.data.tenantHealthBuckets[0].reasonCode").value("recent_paid"))
                .andExpect(jsonPath("$.data.tenantHealthBuckets[0].name").doesNotExist())
                .andExpect(jsonPath("$.data.tenantHealthBuckets[0].orderNo").doesNotExist());
    }

    /**
     * 验证平台账号可以导出租户健康度摘要，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToExportTenantHealthSummaryOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Order recentPaidOrder = new Order(701L, 88L, "SO-PAID-701", "basic", "wechat", 9900);
        recentPaidOrder.markPaid("wx-paid-701");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentPaidOrder));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/platform/tenant-health/export")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/tenant-health/export")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("platform-tenant-health-summary.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("88,healthy")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("真实企业"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SO-PAID-701"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("wx-paid-701"))));
    }

    /**
     * 验证平台账号可以查看使用趋势摘要，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToViewUsageTrendSummaryOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer recentCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentCustomer));

        mockMvc.perform(get("/api/platform/usage-trend/summary")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/usage-trend/summary")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.trendDays").value(7))
                .andExpect(jsonPath("$.data.recent7LeadCount").value(1))
                .andExpect(jsonPath("$.data.recent7CustomerCount").value(1))
                .andExpect(jsonPath("$.data.growthTenantCount").value(1))
                .andExpect(jsonPath("$.data.tenantUsageBuckets[0].tenantId").value(88))
                .andExpect(jsonPath("$.data.tenantUsageBuckets[0].usageStatus").value("growth"))
                .andExpect(jsonPath("$.data.tenantUsageBuckets[0].name").doesNotExist())
                .andExpect(jsonPath("$.data.tenantUsageBuckets[0].customerName").doesNotExist())
                .andExpect(jsonPath("$.data.tenantUsageBuckets[0].contactName").doesNotExist());
    }

    /**
     * 验证平台账号可以导出使用趋势摘要，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToExportUsageTrendSummaryOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer recentCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentCustomer));

        mockMvc.perform(get("/api/platform/usage-trend/export")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/usage-trend/export")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("platform-usage-trend-summary.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("88,growth")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("真实企业"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("真实客户"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("联系人"))));
    }

    /**
     * 验证平台账号可以查看留存摘要，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToViewRetentionSummaryOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer previousCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        ReflectionTestUtils.setField(recentLead, "createdAt", LocalDate.now().minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(previousCustomer, "createdAt", LocalDate.now().minusDays(8).atTime(10, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(previousCustomer));

        mockMvc.perform(get("/api/platform/retention/summary")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/retention/summary")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.recent7ActiveTenantCount").value(1))
                .andExpect(jsonPath("$.data.previous7ActiveTenantCount").value(1))
                .andExpect(jsonPath("$.data.retainedTenantCount").value(1))
                .andExpect(jsonPath("$.data.tenantRetentionBuckets[0].tenantId").value(88))
                .andExpect(jsonPath("$.data.tenantRetentionBuckets[0].retentionStatus").value("retained"))
                .andExpect(jsonPath("$.data.tenantRetentionBuckets[0].name").doesNotExist())
                .andExpect(jsonPath("$.data.tenantRetentionBuckets[0].customerName").doesNotExist())
                .andExpect(jsonPath("$.data.tenantRetentionBuckets[0].contactName").doesNotExist());
    }

    /**
     * 验证平台账号可以导出留存摘要，普通租户用户仍被平台后台边界拦截，导出字段保持脱敏。
     */
    @Test
    void shouldAllowPlatformUserToExportRetentionSummaryOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业A")));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer previousCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        ReflectionTestUtils.setField(recentLead, "createdAt", LocalDate.now().minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(previousCustomer, "createdAt", LocalDate.now().minusDays(8).atTime(10, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(previousCustomer));

        mockMvc.perform(get("/api/platform/retention/export")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/retention/export")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("platform-retention-summary.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("88,retained")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("真实企业"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("真实客户"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("联系人"))));
    }

    /**
     * 验证平台账号可以查看单租户留存钻取，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToViewTenantRetentionDetailOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业A"));
        Lead recentLead = new Lead(701L, 88L, "真实线索A", "官网", 10L);
        Customer previousCustomer = new Customer(801L, 88L, "真实客户A", 10L, null, "联系人A");
        ReflectionTestUtils.setField(recentLead, "createdAt", LocalDate.now().minusDays(1).atTime(9, 0));
        ReflectionTestUtils.setField(previousCustomer, "createdAt", LocalDate.now().minusDays(8).atTime(10, 0));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(recentLead));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(previousCustomer));

        mockMvc.perform(get("/api/platform/retention/tenants/88")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/retention/tenants/88")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(88))
                .andExpect(jsonPath("$.data.retentionStatus").value("retained"))
                .andExpect(jsonPath("$.data.reasonCode").value("active_in_both_windows"))
                .andExpect(jsonPath("$.data.recent7ActivityCount").value(1))
                .andExpect(jsonPath("$.data.previous7ActivityCount").value(1))
                .andExpect(jsonPath("$.data.name").doesNotExist())
                .andExpect(jsonPath("$.data.customerName").doesNotExist())
                .andExpect(jsonPath("$.data.contactName").doesNotExist());
    }

    /**
     * 验证平台账号可以确认生产健康告警，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToAcknowledgeProductionHealthAlertOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        when(tenantMapper.selectCount(any(QueryWrapper.class))).thenThrow(new RuntimeException(
                "连接失败 jdbc:mysql://127.0.0.1:3306/app?password=secret&token=abc select * from sys_user"));
        mockMvc.perform(get("/api/platform/health")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.healthAlerts[0].id").value(1));

        mockMvc.perform(patch("/api/platform/health/alerts/1")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType("application/json")
                        .content("{\"operation\":\"acknowledge\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/platform/health/alerts/1")
                        .header("Authorization", "Bearer " + platformToken)
                        .contentType("application/json")
                        .content("{\"operation\":\"acknowledge\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.alertId").value(1))
                .andExpect(jsonPath("$.data.operation").value("acknowledge"))
                .andExpect(jsonPath("$.data.source").value("database"))
                .andExpect(jsonPath("$.data.severity").value("critical"));
    }

    /**
     * 验证平台账号可以读取支付回调对账摘要，用于小范围付费试用期间快速发现异常支付回调。
     */
    @Test
    void shouldAllowPlatformUserToViewPaymentReconciliationSummary() throws Exception {
        String token = login("platform-admin@example.com");
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(701L, 88L, "SO-MATCHED", "wechat",
                        "paid", "wx-matched", null, "tenant_mock_success", "state_changed"),
                new PaymentCallbackRecord(702L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时", "tenant_mock_failed", "rejected_paid_terminal")
        ));

        mockMvc.perform(get("/api/platform/payment-reconciliation/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalCallbackCount").value(2))
                .andExpect(jsonPath("$.data.issueCallbackCount").value(1))
                .andExpect(jsonPath("$.data.statusCounts.matched").value(1))
                .andExpect(jsonPath("$.data.statusCounts.conflict").value(1))
                .andExpect(jsonPath("$.data.issueCallbacks[0].orderNo").value("SO-CONFLICT"))
                .andExpect(jsonPath("$.data.issueCallbacks[0].providerTradeNo").doesNotExist())
                .andExpect(jsonPath("$.data.issueCallbacks[0].rawSource").doesNotExist());
    }

    /**
     * 验证租户账号不能读取平台支付回调对账摘要，避免运营级支付信息跨后台暴露。
     */
    @Test
    void shouldRejectTenantUserFromPaymentReconciliationSummary() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/platform/payment-reconciliation/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证平台账号可以审核退款记录，退款审核入口必须写入结构化结果。
     */
    @Test
    void shouldAllowPlatformUserToReviewRefundRecord() throws Exception {
        String token = login("platform-admin@example.com");
        when(refundRecordMapper.selectById(1001L)).thenReturn(new RefundRecord(1001L, 88L,
                "SO-PAID-REFUND", 9900, "succeeded", "客户申请退款", 2L));
        when(refundRecordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/platform/refunds/1001/review")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"reviewStatus\":\"approved\",\"reviewNote\":\"已核对线下退款凭证\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.refundStatus").value("approved"))
                .andExpect(jsonPath("$.data.orderNo").value("SO-PAID-REFUND"))
                .andExpect(jsonPath("$.data.reviewerUserId").value(2));
    }

    /**
     * 验证租户账号不能调用平台退款审核入口，避免企业成员绕过平台运营边界。
     */
    @Test
    void shouldRejectTenantUserFromRefundReview() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(patch("/api/platform/refunds/1001/review")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"reviewStatus\":\"approved\",\"reviewNote\":\"已核对线下退款凭证\"}"))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证平台账号可以读取小范围付费试用运营检查摘要。
     */
    @Test
    void shouldAllowPlatformUserToViewTrialOperationChecklist() throws Exception {
        String token = login("platform-admin@example.com");
        Order failedOrder = new Order(801L, 88L, "SO-FAILED-PENDING", "professional", "wechat", 29900);
        failedOrder.markFailed("wx-failed", "余额不足");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(failedOrder));
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(702L, 88L, "SO-CONFLICT", "wechat",
                        "failed", "wx-conflict", "支付超时", "tenant_mock_failed", "rejected_paid_terminal")
        ));
        when(refundRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RefundRecord(1001L, 88L, "SO-PAID", 9900, "succeeded", "客户申请退款", 2L)
        ));

        mockMvc.perform(get("/api/platform/trial-operation/checklist")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.failedPendingOrderCount").value(1))
                .andExpect(jsonPath("$.data.issueCallbackCount").value(1))
                .andExpect(jsonPath("$.data.pendingRefundReviewCount").value(1));
    }

    /**
     * 验证租户账号不能读取平台付费试用运营检查摘要。
     */
    @Test
    void shouldRejectTenantUserFromTrialOperationChecklist() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/platform/trial-operation/checklist")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证平台账号可以查询平台角色权限摘要，授权维护入口必须基于真实 RBAC 表返回当前关系。
     */
    @Test
    void shouldAllowPlatformUserToViewRbacRolePermissionSummary() throws Exception {
        String token = login("platform-admin@example.com");
        when(roleMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Role(10L, "platform_admin", "平台管理员", "platform")
        ));
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(20L, "platform_admin", "platform", "platform.audit.view")
        ));
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(30L, "platform.audit.view", "审计查看", "平台")
        ));

        mockMvc.perform(get("/api/platform/rbac/roles")
                        .header("Authorization", "Bearer " + token)
                        .param("roleScope", "platform"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].roleCode").value("platform_admin"))
                .andExpect(jsonPath("$.data[0].permissionCodes[0]").value("platform.audit.view"));
    }

    /**
     * 验证平台账号可以查询 RBAC 权限字典，前端授权页不再依赖硬编码权限全集。
     */
    @Test
    void shouldAllowPlatformUserToViewRbacPermissionDictionary() throws Exception {
        String token = login("platform-admin@example.com");
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(31L, "crm.lead.manage", "线索管理", "crm"),
                new Permission(30L, "platform.audit.view", "审计查看", "platform")
        ));

        mockMvc.perform(get("/api/platform/rbac/permissions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].permissionCode").value("crm.lead.manage"))
                .andExpect(jsonPath("$.data[0].permissionName").value("线索管理"))
                .andExpect(jsonPath("$.data[0].permissionGroup").value("crm"))
                .andExpect(jsonPath("$.data[1].permissionCode").value("platform.audit.view"));
    }

    /**
     * 验证平台账号可以新增 RBAC 权限字典项，后续角色授权可直接使用真实权限表。
     */
    @Test
    void shouldAllowPlatformUserToCreateRbacPermissionDefinition() throws Exception {
        String token = login("platform-admin@example.com");
        when(permissionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> 1).when(permissionMapper).insert(any(Permission.class));

        mockMvc.perform(post("/api/platform/rbac/permissions")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"permissionCode\":\"platform.report.view\",\"permissionName\":\"平台报表查看\",\"permissionDescription\":\"platform\",\"status\":\"active\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.permissionCode").value("platform.report.view"))
                .andExpect(jsonPath("$.data.permissionName").value("平台报表查看"))
                .andExpect(jsonPath("$.data.permissionGroup").value("platform"))
                .andExpect(jsonPath("$.data.status").value("active"));

        org.mockito.ArgumentCaptor<Permission> permissionCaptor = org.mockito.ArgumentCaptor.forClass(Permission.class);
        verify(permissionMapper).insert(permissionCaptor.capture());
        Assertions.assertEquals("platform.report.view", permissionCaptor.getValue().getPermissionCode());
        verify(auditLogMapper, atLeastOnce()).insert(any(AuditLog.class));
    }

    /**
     * 验证平台账号可新增真实 RBAC 角色，角色默认启用并写入平台审计日志。
     */
    @Test
    void shouldAllowPlatformUserToCreateRbacRoleAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

        mockMvc.perform(post("/api/platform/rbac/roles")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleScope\":\"platform\",\"roleCode\":\"platform_finance\",\"roleName\":\"财务运营\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.roleScope").value("platform"))
                .andExpect(jsonPath("$.data.roleCode").value("platform_finance"))
                .andExpect(jsonPath("$.data.roleName").value("财务运营"))
                .andExpect(jsonPath("$.data.status").value("active"));

        org.mockito.ArgumentCaptor<Role> roleCaptor = org.mockito.ArgumentCaptor.forClass(Role.class);
        verify(roleMapper).insert(roleCaptor.capture());
        Assertions.assertEquals("platform_finance", roleCaptor.getValue().getRoleCode());
        Assertions.assertEquals("active", roleCaptor.getValue().getStatus());
        verify(auditLogMapper).insert(argThat(log -> "rbac.role_created".equals(log.getAction())
                && Long.valueOf(2L).equals(log.getActorUserId())
                && !log.getDetail().toLowerCase().contains("password")
                && !log.getDetail().toLowerCase().contains("token")));
    }

    /**
     * 验证平台账号可停用角色，停用状态写入真实角色表并返回给角色权限页面展示。
     */
    @Test
    void shouldAllowPlatformUserToUpdateRbacRoleStatusAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Role(10L, "platform_operator", "平台运营", "platform")
        );

        mockMvc.perform(patch("/api/platform/rbac/roles/platform_operator/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleScope\":\"platform\",\"status\":\"inactive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.roleCode").value("platform_operator"))
                .andExpect(jsonPath("$.data.status").value("inactive"));

        org.mockito.ArgumentCaptor<Role> roleCaptor = org.mockito.ArgumentCaptor.forClass(Role.class);
        verify(roleMapper).updateById(roleCaptor.capture());
        Assertions.assertEquals("inactive", roleCaptor.getValue().getStatus());
        verify(auditLogMapper).insert(argThat(log -> "rbac.role_status_changed".equals(log.getAction())
                && Long.valueOf(2L).equals(log.getActorUserId())));
    }

    /**
     * 验证平台账号更新角色权限集合后会写入平台审计日志，普通租户用户仍由平台接口安全边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToUpdateRbacRolePermissionsAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Role(10L, "platform_operator", "平台运营", "platform")
        );
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(30L, "platform.audit.view", "审计查看", "平台")
        ));

        mockMvc.perform(put("/api/platform/rbac/roles/platform_operator/permissions")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleScope\":\"platform\",\"permissionCodes\":[\"platform.audit.view\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.roleCode").value("platform_operator"))
                .andExpect(jsonPath("$.data.permissionCodes[0]").value("platform.audit.view"));

        verify(rolePermissionMapper).delete(any(QueryWrapper.class));
        verify(rolePermissionMapper).insert(any(RolePermission.class));
        verify(auditLogMapper).insert(argThat(log -> "rbac.role_permissions_updated".equals(log.getAction())
                && Long.valueOf(2L).equals(log.getActorUserId())));
    }

    /**
     * 验证平台运营账号可以查看单个租户详情，详情聚合企业状态、订阅套餐和关键使用量。
     */
    @Test
    void shouldAllowPlatformUserToViewTenantDetail() throws Exception {
        String token = login("platform-admin@example.com");
        Subscription subscription = new Subscription(601L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDate.now().plusDays(5).atStartOfDay());
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(subscriptionMapper.selectOne(any())).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(tenantMemberMapper.selectCount(any())).thenReturn(5L);
        when(customerMapper.selectCount(any())).thenReturn(32L);
        when(leadMapper.selectCount(any())).thenReturn(11L);
        when(orderMapper.selectList(any())).thenReturn(Arrays.asList(
                new Order(701L, 88L, "SO-REAL-701", "basic", "wechat", 9900)
        ));

        mockMvc.perform(get("/api/platform/tenants/88")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(88))
                .andExpect(jsonPath("$.data.name").value("真实企业"))
                .andExpect(jsonPath("$.data.subscription.planCode").value("basic"))
                .andExpect(jsonPath("$.data.subscription.planName").value("基础版"))
                .andExpect(jsonPath("$.data.subscription.expiryStatus").value("expiringSoon"))
                .andExpect(jsonPath("$.data.subscription.remainingDays").value(5))
                .andExpect(jsonPath("$.data.memberCount").value(5))
                .andExpect(jsonPath("$.data.customerUsage").value(32))
                .andExpect(jsonPath("$.data.leadCount").value(11))
                .andExpect(jsonPath("$.data.recentOrders[0].orderNo").value("SO-REAL-701"));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("tenant.detail_viewed", auditLog.getAction());
        Assertions.assertEquals("平台查看租户 88 详情", auditLog.getDetail());
    }

    /**
     * 验证平台账号可查询订阅到期运营队列，并按到期状态返回安全字段。
     */
    @Test
    void shouldListPlatformSubscriptionExpiriesForPlatformUser() throws Exception {
        String token = login("platform-admin@example.com");
        Subscription subscription = new Subscription(601L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDateTime.now().minusDays(1));
        when(subscriptionMapper.selectList(any())).thenReturn(Arrays.asList(subscription));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));

        mockMvc.perform(get("/api/platform/subscription-expiries")
                        .param("expiryStatus", "expired")
                        .param("planCode", "basic")
                        .param("keyword", "北辰")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].tenantId").value(88))
                .andExpect(jsonPath("$.data[0].tenantName").value("北辰咨询"))
                .andExpect(jsonPath("$.data[0].planCode").value("basic"))
                .andExpect(jsonPath("$.data[0].expiryStatus").value("expired"))
                .andExpect(jsonPath("$.data[0].providerTradeNo").doesNotExist())
                .andExpect(jsonPath("$.data[0].password").doesNotExist());
    }

    /**
     * 验证平台运营可触发订阅到期降级调度入口，并返回批处理统计；普通租户用户仍被平台权限拦截。
     */
    @Test
    void shouldAllowPlatformUserToTriggerExpiredSubscriptionDowngradeScheduler() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");
        Subscription expiredPaid = new Subscription(701L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(expiredPaid, "expiresAt", LocalDateTime.now().minusDays(2));
        Subscription expiredFree = new Subscription(702L, 99L, "free", "system_default");
        ReflectionTestUtils.setField(expiredFree, "expiresAt", LocalDateTime.now().minusDays(1));
        Subscription validPaid = new Subscription(703L, 100L, "professional", "payment");
        ReflectionTestUtils.setField(validPaid, "expiresAt", LocalDateTime.now().plusDays(5));
        when(subscriptionMapper.selectList(any())).thenReturn(Arrays.asList(expiredPaid, expiredFree, validPaid));

        mockMvc.perform(post("/api/platform/subscription-expiries/downgrade-expired")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/platform/subscription-expiries/downgrade-expired")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.processedCount").value(2))
                .andExpect(jsonPath("$.data.downgradedCount").value(1))
                .andExpect(jsonPath("$.data.repairedCount").value(1))
                .andExpect(jsonPath("$.data.skippedCount").value(1));

        verify(subscriptionMapper).updateById(expiredPaid);
        verify(subscriptionMapper).updateById(expiredFree);
        verify(subscriptionMapper, never()).updateById(validPaid);
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("subscription.expired_downgrade_triggered", auditLog.getAction());
        Assertions.assertTrue(auditLog.getDetail().contains("降级=1"));
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        Assertions.assertFalse(auditLog.getDetail().contains("密码"));
    }

    /**
     * 验证平台记录订阅到期提醒会写入审计，普通租户账号仍不能访问平台接口。
     */
    @Test
    void shouldRecordSubscriptionExpiryReminderForPlatformUserOnly() throws Exception {
        String platformToken = login("platform-admin@example.com");
        String tenantToken = login("tenant-admin@example.com");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));

        mockMvc.perform(post("/api/platform/subscription-expiries/88/reminders")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType("application/json")
                        .content("{\"remindChannel\":\"phone\",\"note\":\"已电话提醒客户续费\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/platform/subscription-expiries/88/reminders")
                        .header("Authorization", "Bearer " + platformToken)
                        .contentType("application/json")
                        .content("{\"remindChannel\":\"phone\",\"note\":\"已电话提醒客户续费\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(88))
                .andExpect(jsonPath("$.data.remindChannel").value("phone"));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        Assertions.assertEquals("subscription.expiry_reminded", logs.get(logs.size() - 1).getAction());
    }

    /**
     * 验证平台批量记录订阅到期提醒仍受 /api/platform 权限边界保护，普通租户账号不能访问。
     */
    @Test
    void shouldRecordSubscriptionExpiryBatchReminderForPlatformUserOnly() throws Exception {
        String platformToken = login("platform-admin@example.com");
        String tenantToken = login("tenant-admin@example.com");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "星河科技"));

        mockMvc.perform(post("/api/platform/subscription-expiries/reminders/batch")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType("application/json")
                        .content("{\"tenantIds\":[88,89],\"remindChannel\":\"email\",\"note\":\"统一发送续费提醒\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/platform/subscription-expiries/reminders/batch")
                        .header("Authorization", "Bearer " + platformToken)
                        .contentType("application/json")
                        .content("{\"tenantIds\":[88,89],\"remindChannel\":\"email\",\"note\":\"统一发送续费提醒\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.count").value(2))
                .andExpect(jsonPath("$.data.remindChannel").value("email"));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeast(2)).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        Assertions.assertEquals("subscription.expiry_reminded", logs.get(logs.size() - 1).getAction());
    }

    /**
     * 验证平台订阅到期提醒历史接口仅允许平台账号访问，并且返回内容不包含敏感排障字段。
     */
    @Test
    void shouldLoadSubscriptionExpiryReminderHistoryForPlatformUserOnly() throws Exception {
        String platformToken = login("platform-admin@example.com");
        String tenantToken = login("tenant-admin@example.com");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "北辰咨询"));
        AuditLog log = new AuditLog(501L, null, 2L, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=88，tenantName=北辰咨询，channel=phone，note=已电话确认续费");
        ReflectionTestUtils.setField(log, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(log));

        mockMvc.perform(get("/api/platform/subscription-expiries/88/reminders")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/subscription-expiries/88/reminders")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].tenantId").value(88))
                .andExpect(jsonPath("$.data[0].channel").value("phone"))
                .andExpect(jsonPath("$.data[0].noteSummary").value("已电话确认续费"))
                .andExpect(jsonPath("$.data[0].actorUserId").value(2))
                .andExpect(jsonPath("$.data[0].password").doesNotExist())
                .andExpect(jsonPath("$.data[0].token").doesNotExist())
                .andExpect(jsonPath("$.data[0].secret").doesNotExist())
                .andExpect(jsonPath("$.data[0].providerTradeNo").doesNotExist());
    }

    /**
     * 验证已停用租户即使持有旧 Token，也不能继续访问租户后台接口。
     */
    @Test
    void shouldRejectTenantApiWhenTenantIsInactive() throws Exception {
        String token = login("tenant-admin@example.com");
        Tenant tenant = new Tenant(1L, "停用企业");
        tenant.changeStatus("inactive");
        when(tenantMapper.selectById(1L)).thenReturn(tenant);

        mockMvc.perform(get("/api/tenant/current")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("企业已停用，请联系平台运营"));
    }

    /**
     * 验证平台账号可启停用真实租户，并写入平台租户状态变更审计。
     */
    @Test
    void shouldUpdatePlatformTenantStatusAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        Tenant tenant = new Tenant(88L, "真实企业");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);

        mockMvc.perform(patch("/api/platform/tenants/88/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"status\":\"inactive\",\"statusReason\":\"客户长期欠费，暂停服务\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(88))
                .andExpect(jsonPath("$.data.name").value("真实企业"))
                .andExpect(jsonPath("$.data.status").value("inactive"))
                .andExpect(jsonPath("$.data.statusReason").value("客户长期欠费，暂停服务"));

        verify(tenantMapper).updateById(any(Tenant.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("tenant.status_changed", auditLog.getAction());
        Assertions.assertEquals("平台租户 88 状态更新为 inactive，原因=客户长期欠费，暂停服务", auditLog.getDetail());
    }

    /**
     * 验证平台账号可查看租户状态变更历史，接口只返回状态审计展示字段和非敏感操作者信息。
     */
    @Test
    void shouldAllowPlatformUserToViewTenantStatusHistory() throws Exception {
        String token = login("platform-admin@example.com");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        AuditLog log = new AuditLog(301L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 inactive，原因=欠费停用");
        ReflectionTestUtils.setField(log, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(log));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));

        mockMvc.perform(get("/api/platform/tenants/88/status-history")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(301))
                .andExpect(jsonPath("$.data[0].tenantId").value(88))
                .andExpect(jsonPath("$.data[0].action").value("tenant.status_changed"))
                .andExpect(jsonPath("$.data[0].actionLabel").value("状态变更"))
                .andExpect(jsonPath("$.data[0].detail").value("平台租户 88 状态更新为 inactive，原因=欠费停用"))
                .andExpect(jsonPath("$.data[0].actorUserId").value(2))
                .andExpect(jsonPath("$.data[0].actor").value("平台管理员"))
                .andExpect(jsonPath("$.data[0].createdAt").exists())
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data[0].token").doesNotExist());
    }

    /**
     * 验证平台租户状态历史导出接口返回 CSV 内容、文件名和导出数量，并沿用同样筛选参数。
     */
    @Test
    void shouldExportPlatformTenantStatusHistory() throws Exception {
        String token = login("platform-admin@example.com");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        AuditLog log = new AuditLog(301L, null, 2L, "tenant.status_changed",
                "平台租户 88 状态更新为 inactive，原因=欠费停用");
        ReflectionTestUtils.setField(log, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 0));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(log));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));

        mockMvc.perform(get("/api/platform/tenants/88/status-history/export")
                        .param("status", "inactive")
                        .param("startTime", "2026-05-20T00:00:00")
                        .param("endTime", "2026-05-20T23:59:59")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.filename").value("platform-tenant-88-status-history.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("时间,动作,详情,操作者")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("tenant.status_changed")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("平台租户 88 状态更新为 inactive，原因=欠费停用")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("平台管理员")));
    }

    /**
     * 验证平台账号可创建真实平台用户，并写入平台用户创建审计日志。
     */
    @Test
    void shouldCreatePlatformUserAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            ReflectionTestUtils.setField(account, "id", 12L);
            return 1;
        }).when(userAccountMapper).insert(any(UserAccount.class));

        mockMvc.perform(post("/api/platform/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"新运营\",\"email\":\"platform-operator@example.com\",\"password\":\"12345678\",\"roleCode\":\"platform_operator\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(12))
                .andExpect(jsonPath("$.data.name").value("新运营"))
                .andExpect(jsonPath("$.data.email").value("platform-operator@example.com"))
                .andExpect(jsonPath("$.data.userType").value("platform"))
                .andExpect(jsonPath("$.data.roleCode").value("platform_operator"))
                .andExpect(jsonPath("$.data.status").value("active"));

        verify(userAccountMapper).insert(any(UserAccount.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("user.created", auditLog.getAction());
        Assertions.assertEquals("平台用户 12 已创建，邮箱=pl***@example.com，角色=platform_operator",
                auditLog.getDetail());
    }

    /**
     * 验证平台账号可启停用真实用户账号，并写入平台用户状态变更审计。
     */
    @Test
    void shouldUpdatePlatformUserStatusAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com", "[REDACTED]");
        when(userAccountMapper.selectById(10L)).thenReturn(account);

        mockMvc.perform(patch("/api/platform/users/10/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"status\":\"inactive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(10))
                .andExpect(jsonPath("$.data.email").value("real-user@example.com"))
                .andExpect(jsonPath("$.data.status").value("inactive"));

        verify(userAccountMapper).updateById(any(UserAccount.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("user.status_changed", auditLog.getAction());
        Assertions.assertEquals("平台用户 10 状态更新为 inactive", auditLog.getDetail());
    }

    /**
     * 验证平台账号可重置用户密码，接口不返回密码摘要且审计详情不包含新密码。
     */
    @Test
    void shouldResetPlatformUserPasswordAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        String newPassword = "updated-pass-123";
        UserAccount account = new UserAccount(10L, "真实用户", "real-user@example.com",
                new BCryptPasswordEncoder().encode("old-pass-123"));
        when(userAccountMapper.selectById(10L)).thenReturn(account);

        mockMvc.perform(patch("/api/platform/users/10/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"password\":\"" + newPassword + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(10))
                .andExpect(jsonPath("$.data.email").value("real-user@example.com"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        Assertions.assertTrue(new BCryptPasswordEncoder().matches(newPassword, account.getPasswordHash()));
        verify(userAccountMapper).updateById(account);
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("user.password_reset", auditLog.getAction());
        Assertions.assertEquals("平台用户 10 密码已重置", auditLog.getDetail());
        Assertions.assertFalse(auditLog.getDetail().contains(newPassword));
    }

    /**
     * 验证平台账号可变更平台用户角色，接口结果和审计日志都不暴露密码摘要。
     */
    @Test
    void shouldUpdatePlatformUserRoleAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount account = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        account.changeIdentity("platform", "platform_operator");
        when(userAccountMapper.selectById(10L)).thenReturn(account);

        mockMvc.perform(patch("/api/platform/users/10/role")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleCode\":\"platform_admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(10))
                .andExpect(jsonPath("$.data.email").value("real-platform@example.com"))
                .andExpect(jsonPath("$.data.userType").value("platform"))
                .andExpect(jsonPath("$.data.roleCode").value("platform_admin"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        verify(userAccountMapper).updateById(account);
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("user.role_changed", auditLog.getAction());
        Assertions.assertEquals("平台用户 10 角色由 platform_operator 更新为 platform_admin", auditLog.getDetail());
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("password"));
        Assertions.assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        Assertions.assertFalse(auditLog.getDetail().contains(account.getPasswordHash()));
    }

    /**
     * 验证平台用户角色接口拒绝租户角色，避免平台账号被写入 tenant/member/admin/owner 等角色。
     */
    @Test
    void shouldRejectTenantRoleWhenUpdatingPlatformUserRole() throws Exception {
        String token = login("platform-admin@example.com");

        mockMvc.perform(patch("/api/platform/users/10/role")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleCode\":\"owner\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("平台角色无效"));

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证平台用户角色接口拒绝修改租户用户，避免跨后台身份边界被破坏。
     */
    @Test
    void shouldRejectTenantUserWhenUpdatingPlatformUserRole() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount tenantAccount = new UserAccount(10L, "租户用户", "tenant-user@example.com", "[REDACTED]");
        when(userAccountMapper.selectById(10L)).thenReturn(tenantAccount);

        mockMvc.perform(patch("/api/platform/users/10/role")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleCode\":\"platform_admin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("只能修改平台用户角色"));

        verify(userAccountMapper, never()).updateById(any(UserAccount.class));
    }

    /**
     * 验证平台账号可查看平台用户操作历史，接口只返回脱敏审计字段并沿用平台安全边界。
     */
    @Test
    void shouldLoadPlatformUserOperationHistory() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new AuditLog(301L, null, 2L, "user.password_reset", "平台用户 10 密码已重置"),
                new AuditLog(302L, null, 2L, "user.status_changed_batch", "批量更新平台用户状态为 inactive，用户=8,10,12")
        ));

        mockMvc.perform(get("/api/platform/users/10/operation-history")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(301))
                .andExpect(jsonPath("$.data[0].action").value("user.password_reset"))
                .andExpect(jsonPath("$.data[0].actionLabel").value("重置密码"))
                .andExpect(jsonPath("$.data[0].actorUserId").value(2))
                .andExpect(jsonPath("$.data[0].actor").value("平台管理员"))
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data[1].action").value("user.status_changed_batch"));
    }

    /**
     * 验证平台用户操作历史接口支持按动作和时间筛选。
     */
    @Test
    void shouldFilterPlatformUserOperationHistory() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog resetLog = new AuditLog(301L, null, 2L, "user.password_reset", "平台用户 10 密码已重置");
        ReflectionTestUtils.setField(resetLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        AuditLog roleLog = new AuditLog(302L, null, 2L, "user.role_changed", "平台用户 10 角色由 a 更新为 b");
        ReflectionTestUtils.setField(roleLog, "createdAt", LocalDateTime.of(2026, 5, 19, 10, 30));
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(resetLog, roleLog));

        mockMvc.perform(get("/api/platform/users/10/operation-history")
                        .param("action", "user.password_reset")
                        .param("startTime", "2026-05-20")
                        .param("endTime", "2026-05-20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].action").value("user.password_reset"));
    }

    /**
     * 验证平台用户操作历史导出接口返回 CSV 内容和导出数量。
     */
    @Test
    void shouldExportPlatformUserOperationHistory() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        AuditLog resetLog = new AuditLog(301L, null, 2L, "user.password_reset", "平台用户 10 密码已重置");
        ReflectionTestUtils.setField(resetLog, "createdAt", LocalDateTime.of(2026, 5, 20, 10, 30));
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台管理员",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(resetLog));

        mockMvc.perform(get("/api/platform/users/10/operation-history/export")
                        .param("action", "user.password_reset")
                        .param("startTime", "2026-05-20")
                        .param("endTime", "2026-05-20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.filename").value("platform-user-10-operation-history.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("时间,动作,动作标签,详情,操作者")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("user.password_reset,重置密码,平台用户 10 密码已重置,平台管理员")));
    }

    /**
     * 验证平台用户操作历史接口拒绝非法动作。
     */
    @Test
    void shouldRejectInvalidPlatformUserOperationHistoryAction() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);

        mockMvc.perform(get("/api/platform/users/10/operation-history")
                        .param("action", "auth.login")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("平台用户操作类型不正确"));
    }

    /**
     * 验证平台用户操作历史接口拒绝非法时间。
     */
    @Test
    void shouldRejectInvalidPlatformUserOperationHistoryTime() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount platformAccount = new UserAccount(10L, "真实运营", "real-platform@example.com", "[REDACTED]");
        platformAccount.changeIdentity("platform", "platform_operator");
        when(userAccountMapper.selectById(10L)).thenReturn(platformAccount);

        mockMvc.perform(get("/api/platform/users/10/operation-history")
                        .param("startTime", "2026/05/20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("平台用户操作历史时间格式不正确"));
    }

    /**
     * 验证普通租户用户不能访问平台用户操作历史接口。
     */
    @Test
    void shouldRejectTenantUserWhenLoadingPlatformUserOperationHistory() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/platform/users/10/operation-history")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /**
     * 验证平台用户列表支持按状态和关键字过滤，便于运营快速定位目标账号。
     */
    @Test
    void shouldFilterPlatformUsersByStatusAndKeyword() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount inactiveUser = new UserAccount(10L, "张三", "zhangsan@example.com", "[REDACTED]");
        inactiveUser.changeStatus("inactive");
        when(userAccountMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                inactiveUser,
                new UserAccount(11L, "李四", "lisi@example.com", "[REDACTED]")
        ));

        mockMvc.perform(get("/api/platform/users")
                        .param("status", "inactive")
                        .param("keyword", "zhang")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].userId").value(10))
                .andExpect(jsonPath("$.data[0].email").value("zhangsan@example.com"))
                .andExpect(jsonPath("$.data[0].status").value("inactive"));
    }

    /**
     * 验证平台账号可查询结构化登录日志，登录账号以脱敏形式展示。
     */
    @Test
    void shouldListPlatformLoginLogsForPlatformUser() throws Exception {
        String token = login("platform-admin@example.com");
        when(tenantMapper.selectById(99L)).thenReturn(new Tenant(99L, "真实企业"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "真实用户",
                "real-user@example.com", "[REDACTED]"));
        LoginLog loginLog = new LoginLog(99L, 10L,
                "r***@example.com", "tenant", "success", null, "10.0.0.8", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "deviceFingerprint", "a1b2c3d4e5f60708");
        when(loginLogMapper.selectList(any())).thenReturn(Arrays.asList(loginLog));

        mockMvc.perform(get("/api/platform/login-logs")
                        .param("loginResult", "success")
                        .param("userType", "tenant")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].tenantName").value("真实企业"))
                .andExpect(jsonPath("$.data[0].actor").value("真实用户"))
                .andExpect(jsonPath("$.data[0].loginAccount").value("r***@example.com"))
                .andExpect(jsonPath("$.data[0].loginResult").value("success"))
                .andExpect(jsonPath("$.data[0].riskLevel").value("low"))
                .andExpect(jsonPath("$.data[0].riskLabel").value("正常"))
                .andExpect(jsonPath("$.data[0].ipAddress").value("10.0.0.8"))
                .andExpect(jsonPath("$.data[0].deviceFingerprint").value("a1b2c3d4e5f60708"));
    }

    /**
     * 验证平台账号可导出登录日志，导出内容只包含脱敏账号和安全审计字段。
     */
    @Test
    void shouldExportPlatformLoginLogsForPlatformUser() throws Exception {
        String token = login("platform-admin@example.com");
        LoginLog loginLog = new LoginLog(99L, 10L,
                "r***@example.com", "tenant", "failed", "账号或密码错误", "10.0.0.8", "Mozilla/5.0");
        ReflectionTestUtils.setField(loginLog, "deviceFingerprint", "a1b2c3d4e5f60708");
        when(loginLogMapper.selectList(any())).thenReturn(Arrays.asList(loginLog));

        mockMvc.perform(get("/api/platform/login-logs/export")
                        .param("loginResult", "failed")
                        .param("userType", "tenant")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("platform-login-logs.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("r***@example.com")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("a1b2c3d4e5f60708")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("token"))));
    }

    /**
     * 验证平台支持批量启停用用户账号，并写入批量状态变更审计。
     */
    @Test
    void shouldUpdatePlatformUsersStatusInBatch() throws Exception {
        String token = login("platform-admin@example.com");
        UserAccount account10 = new UserAccount(10L, "用户A", "user-a@example.com", "[REDACTED]");
        UserAccount account11 = new UserAccount(11L, "用户B", "user-b@example.com", "[REDACTED]");
        when(userAccountMapper.selectById(10L)).thenReturn(account10);
        when(userAccountMapper.selectById(11L)).thenReturn(account11);

        mockMvc.perform(patch("/api/platform/users/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"userIds\":[10,11],\"status\":\"inactive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.updatedCount").value(2))
                .andExpect(jsonPath("$.data.status").value("inactive"))
                .andExpect(jsonPath("$.data.userIds[0]").value(10))
                .andExpect(jsonPath("$.data.userIds[1]").value(11));

        verify(userAccountMapper).updateById(account10);
        verify(userAccountMapper).updateById(account11);
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("user.status_changed_batch", auditLog.getAction());
        Assertions.assertEquals("批量更新平台用户状态为 inactive，用户=10,11", auditLog.getDetail());
    }

    /**
     * 验证平台订单列表支持按失败状态筛选，便于运营聚焦异常订单。
     */
    @Test
    void shouldFilterFailedPlatformOrders() throws Exception {
        String token = login("platform-admin@example.com");
        Order failedOrder = new Order(701L, 1L, "SO-FAIL-701", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-701", "余额不足");
        Order paidOrder = new Order(702L, 1L, "SO-PAID-702", "professional", "wechat", 29900);
        paidOrder.markPaid("wx-paid-702");
        when(orderMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(failedOrder, paidOrder));

        mockMvc.perform(get("/api/platform/orders")
                        .param("status", "failed")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].orderNo").value("SO-FAIL-701"))
                .andExpect(jsonPath("$.data[0].orderType").value("purchase"))
                .andExpect(jsonPath("$.data[0].status").value("failed"));
    }

    /**
     * 验证平台运营可以查看订单详情和支付回调轨迹，便于处理异常订单。
     */
    @Test
    void shouldAllowPlatformUserToViewOrderDetail() throws Exception {
        String token = login("platform-admin@example.com");
        Order failedOrder = new Order(703L, 1L, "SO-FAIL-703", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-703", "余额不足");
        when(orderMapper.selectOne(any(QueryWrapper.class))).thenReturn(failedOrder);
        when(paymentCallbackRecordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PaymentCallbackRecord(901L, 1L, "SO-FAIL-703", "wechat",
                        "failed", "wx-fail-703", "余额不足", "tenant_mock_failed", "state_changed")
        ));

        mockMvc.perform(get("/api/platform/orders/SO-FAIL-703")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderNo").value("SO-FAIL-703"))
                .andExpect(jsonPath("$.data.orderType").value("purchase"))
                .andExpect(jsonPath("$.data.status").value("failed"))
                .andExpect(jsonPath("$.data.paymentCallbacks[0].callbackStatus").value("failed"))
                .andExpect(jsonPath("$.data.paymentCallbacks[0].handledResult").value("state_changed"));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("order.detail_viewed", auditLog.getAction());
        Assertions.assertEquals("平台查看订单 SO-FAIL-703 详情", auditLog.getDetail());
        Assertions.assertFalse(auditLog.getDetail().contains("wx-fail-703"));
        Assertions.assertFalse(auditLog.getDetail().contains("余额不足"));
    }

    /**
     * 验证平台可标记失败订单为已处理，并写入处理审计日志。
     */
    @Test
    void shouldUpdatePlatformOrderHandlingStatus() throws Exception {
        String token = login("platform-admin@example.com");
        Order failedOrder = new Order(703L, 1L, "SO-FAIL-703", "basic", "wechat", 9900);
        failedOrder.markFailed("wx-fail-703", "余额不足");
        when(orderMapper.selectOne(any())).thenReturn(failedOrder);

        mockMvc.perform(patch("/api/platform/orders/SO-FAIL-703/handling")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"handlingStatus\":\"resolved\",\"handlingNote\":\"已联系客户改用线下转账\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderNo").value("SO-FAIL-703"))
                .andExpect(jsonPath("$.data.status").value("failed"))
                .andExpect(jsonPath("$.data.handlingStatus").value("resolved"))
                .andExpect(jsonPath("$.data.handlingNote").value("已联系客户改用线下转账"))
                .andExpect(jsonPath("$.data.handledBy").value(2));

        verify(orderMapper).updateById(any(Order.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("order.handling_updated", auditLog.getAction());
        Assertions.assertEquals("订单 SO-FAIL-703 处理状态更新为 resolved，备注=已联系客户改用线下转账", auditLog.getDetail());
    }

    /**
     * 验证平台套餐编辑会更新真实套餐表，并把运营动作写入平台审计日志。
     */
    @Test
    void shouldUpdatePlatformPlanAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        Plan plan = new Plan("basic", "基础版", 9900, 20, 500, true, false);
        when(planMapper.selectById("basic")).thenReturn(plan);

        mockMvc.perform(put("/api/platform/plans/basic")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"基础版 Plus\",\"priceCent\":12900,\"memberLimit\":30,\"customerLimit\":800,\"leadLimit\":3000,\"monthlyExportLimit\":50,\"automationRuleLimit\":5,\"reportLevel\":\"basic\",\"exportEnabled\":true,\"analyticsEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.code").value("basic"))
                .andExpect(jsonPath("$.data.name").value("基础版 Plus"))
                .andExpect(jsonPath("$.data.priceCent").value(12900))
                .andExpect(jsonPath("$.data.memberLimit").value(30))
                .andExpect(jsonPath("$.data.customerLimit").value(800))
                .andExpect(jsonPath("$.data.leadLimit").value(3000))
                .andExpect(jsonPath("$.data.monthlyExportLimit").value(50))
                .andExpect(jsonPath("$.data.automationRuleLimit").value(5))
                .andExpect(jsonPath("$.data.exportEnabled").value(true))
                .andExpect(jsonPath("$.data.analyticsEnabled").value(true));

        verify(planMapper).updateById(any(Plan.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertNull(auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("commercial_plan.updated", auditLog.getAction());
    }

    /**
     * 验证平台手动调整租户订阅会写入真实订阅表，并记录手动调整原因。
     */
    @Test
    void shouldManuallyAdjustTenantSubscriptionAndWriteAuditLog() throws Exception {
        String token = login("platform-admin@example.com");
        Subscription subscription = new Subscription(601L, 88L, "basic", "payment");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        when(subscriptionMapper.selectOne(any())).thenReturn(subscription);

        mockMvc.perform(post("/api/platform/tenants/88/subscriptions/manual")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"planCode\":\"professional\",\"reason\":\"客户线下续费\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.subscriptionId").value(601))
                .andExpect(jsonPath("$.data.tenantId").value(88))
                .andExpect(jsonPath("$.data.planCode").value("professional"))
                .andExpect(jsonPath("$.data.status").value("active"))
                .andExpect(jsonPath("$.data.source").value("manual"));

        verify(subscriptionMapper).updateById(any(Subscription.class));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(88L, auditLog.getTenantId());
        Assertions.assertEquals(2L, auditLog.getActorUserId());
        Assertions.assertEquals("subscription.manual_adjusted", auditLog.getAction());
    }

    /**
     * 验证租户邀请成员时会按当前登录租户真实写入成员关系，并忽略前端伪造的 tenantId。
     */
    @Test
    void shouldInviteExistingUserFromCurrentTenantAndPersistMember() throws Exception {
        String token = login("tenant-admin@example.com");
        stubMemberCapacity(1L, 3, 2L);
        when(userAccountMapper.selectOne(any())).thenReturn(new UserAccount(20L, "新成员",
                "new-member@example.com", "[REDACTED]"));
        when(tenantMemberMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            TenantMember member = invocation.getArgument(0);
            ReflectionTestUtils.setField(member, "id", 701L);
            return 1;
        }).when(tenantMemberMapper).insert(any(TenantMember.class));

        mockMvc.perform(post("/api/tenant/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"email\":\"new-member@example.com\",\"roleCode\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.memberId").value(701))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.userId").value(20))
                .andExpect(jsonPath("$.data.email").value("new-member@example.com"))
                .andExpect(jsonPath("$.data.roleCode").value("admin"))
                .andExpect(jsonPath("$.data.status").value("active"));

        verify(tenantMemberMapper).insert(any(TenantMember.class));
    }

    /**
     * 验证邀请成员成功后会写入成员邀请审计日志，便于后续追踪企业成员变更历史。
     */
    @Test
    void shouldWriteAuditLogAfterInvitingTenantMember() throws Exception {
        String token = login("tenant-admin@example.com");
        stubMemberCapacity(1L, 3, 2L);
        when(userAccountMapper.selectOne(any())).thenReturn(new UserAccount(20L, "新成员",
                "new-member@example.com", "[REDACTED]"));
        when(tenantMemberMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            TenantMember member = invocation.getArgument(0);
            ReflectionTestUtils.setField(member, "id", 701L);
            return 1;
        }).when(tenantMemberMapper).insert(any(TenantMember.class));

        mockMvc.perform(post("/api/tenant/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"email\":\"new-member@example.com\",\"roleCode\":\"admin\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("member.invited", auditLog.getAction());
        Assertions.assertEquals("邀请成员 new-member@example.com 加入企业，角色为 admin", auditLog.getDetail());
    }

    /**
     * 验证成员容量达到套餐上限时邀请会被拦截，不能继续写入 tenant_member。
     */
    @Test
    void shouldRejectMemberInviteWhenMemberLimitReached() throws Exception {
        String token = login("tenant-admin@example.com");
        stubMemberCapacity(1L, 3, 3L);

        mockMvc.perform(post("/api/tenant/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"email\":\"new-member@example.com\",\"roleCode\":\"member\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("成员数量已达套餐上限"));

        verify(tenantMemberMapper, never()).insert(any(TenantMember.class));
    }

    /**
     * 验证启停用成员时会按当前租户查询并真实更新 tenant_member 状态。
     */
    @Test
    void shouldUpdateTenantMemberStatusWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        TenantMember member = new TenantMember(701L, 1L, 20L, "member");
        when(tenantMemberMapper.selectOne(any())).thenReturn(member);
        doAnswer(invocation -> 1).when(tenantMemberMapper).updateById(any(TenantMember.class));

        mockMvc.perform(patch("/api/tenant/members/701/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"status\":\"inactive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.memberId").value(701))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.status").value("inactive"));

        verify(tenantMemberMapper).updateById(any(TenantMember.class));
        Assertions.assertEquals("inactive", member.getStatus());
    }

    /**
     * 验证成员状态更新成功后会写入审计日志，避免成员启停用缺少追溯记录。
     */
    @Test
    void shouldWriteAuditLogAfterUpdatingTenantMemberStatus() throws Exception {
        String token = login("tenant-admin@example.com");
        TenantMember member = new TenantMember(701L, 1L, 20L, "member");
        when(tenantMemberMapper.selectOne(any())).thenReturn(member);
        doAnswer(invocation -> 1).when(tenantMemberMapper).updateById(any(TenantMember.class));

        mockMvc.perform(patch("/api/tenant/members/701/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"status\":\"inactive\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("member.status_changed", auditLog.getAction());
        Assertions.assertEquals("成员 701 状态更新为 inactive", auditLog.getDetail());
    }

    /**
     * 验证只拥有成员启停用按钮权限的角色可以执行状态调整，并继续保留成员状态审计语义。
     */
    @Test
    void shouldAllowStatusButtonPermissionToUpdateTenantMemberStatusAndWriteAudit() throws Exception {
        String token = tenantToken("status_operator");
        stubTenantRolePermissions("status_operator", "member.status");
        TenantMember member = new TenantMember(701L, 1L, 20L, "member");
        when(tenantMemberMapper.selectOne(any())).thenReturn(member);
        doAnswer(invocation -> 1).when(tenantMemberMapper).updateById(any(TenantMember.class));

        mockMvc.perform(patch("/api/tenant/members/701/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"status\":\"inactive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("inactive"));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(10L, auditLog.getActorUserId());
        Assertions.assertEquals("member.status_changed", auditLog.getAction());
        Assertions.assertEquals("成员 701 状态更新为 inactive", auditLog.getDetail());
    }

    /**
     * 验证调整成员角色时会按当前租户查询并真实更新 tenant_member 角色。
     */
    @Test
    void shouldUpdateTenantMemberRoleWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        TenantMember member = new TenantMember(701L, 1L, 20L, "member");
        when(tenantMemberMapper.selectOne(any())).thenReturn(member);
        doAnswer(invocation -> 1).when(tenantMemberMapper).updateById(any(TenantMember.class));

        mockMvc.perform(patch("/api/tenant/members/701/role")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"roleCode\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.memberId").value(701))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.roleCode").value("admin"));

        verify(tenantMemberMapper).updateById(any(TenantMember.class));
        Assertions.assertEquals("admin", member.getRoleCode());
    }

    /**
     * 验证成员角色调整成功后会写入审计日志，便于平台后续补齐权限变更审计闭环。
     */
    @Test
    void shouldWriteAuditLogAfterUpdatingTenantMemberRole() throws Exception {
        String token = login("tenant-admin@example.com");
        TenantMember member = new TenantMember(701L, 1L, 20L, "member");
        when(tenantMemberMapper.selectOne(any())).thenReturn(member);
        doAnswer(invocation -> 1).when(tenantMemberMapper).updateById(any(TenantMember.class));

        mockMvc.perform(patch("/api/tenant/members/701/role")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"roleCode\":\"admin\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("member.role_changed", auditLog.getAction());
        Assertions.assertEquals("成员 701 角色调整为 admin", auditLog.getDetail());
    }

    /**
     * 验证平台概览接口返回当前演示租户数量，平台首页不再写死统计值。
     */
    @Test
    void shouldReturnPlatformOverviewTenantCount() throws Exception {
        String token = login("platform-admin@example.com");

        mockMvc.perform(get("/api/platform/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantCount").value(2))
                .andExpect(jsonPath("$.data.paidOrderCount").value(1))
                .andExpect(jsonPath("$.data.pendingOrderCount").value(1));
    }

    /**
     * 验证平台账号可以导出平台概览，普通租户用户仍被平台后台边界拦截。
     */
    @Test
    void shouldAllowPlatformUserToExportOverviewOnly() throws Exception {
        String tenantToken = login("tenant-admin@example.com");
        String platformToken = login("platform-admin@example.com");

        mockMvc.perform(get("/api/platform/overview/export")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/platform/overview/export")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("platform-overview.csv"))
                .andExpect(jsonPath("$.data.count").value(7))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("租户数,2")))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("星河科技"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("北辰咨询"))))
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SO-DEMO"))));
    }

    /**
     * 验证平台运营可以创建演示租户，创建后租户数量会同步反映到平台概览。
     */
    @Test
    void shouldCreatePlatformTenantAndRefreshOverviewCount() throws Exception {
        String token = login("platform-admin@example.com");

        mockMvc.perform(post("/api/platform/tenants")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"凌云软件\",\"planCode\":\"basic\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("凌云软件"))
                .andExpect(jsonPath("$.data.planName").value("基础版"));

        mockMvc.perform(get("/api/platform/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantCount").value(3));
    }

    /**
     * 验证租户后台接口始终使用 JWT 中的租户编号，前端不能通过请求参数切换租户。
     */
    @Test
    void shouldUseJwtTenantIdForTenantConsoleData() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/tenant/crm/leads")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].tenantId").value(1));
    }

    /**
     * 验证创建租户业务数据时会忽略前端伪造的 tenantId，只使用当前登录用户租户。
     */
    @Test
    void shouldIgnoreForgedTenantIdWhenCreatingTenantData() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 20, 18L);

        mockMvc.perform(post("/api/tenant/crm/leads")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"伪造租户线索\",\"source\":\"测试\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value(1));
    }

    /**
     * 验证租户线索列表优先读取真实 crm_lead 表，并始终按当前登录租户隔离。
     */
    @Test
    void shouldLoadTenantLeadsFromLeadMapper() throws Exception {
        String token = login("tenant-admin@example.com");
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "真实线索", "官网表单", 1L)
        ));

        mockMvc.perform(get("/api/tenant/crm/leads")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(301))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].name").value("真实线索"))
                .andExpect(jsonPath("$.data[0].source").value("官网表单"))
                .andExpect(jsonPath("$.data[0].ownerUserId").value(1))
                .andExpect(jsonPath("$.data[0].status").value("new"));
    }

    /**
     * 验证线索列表搜索会在当前租户范围内按线索名称或来源查询，不能丢失 tenant_id 隔离条件。
     */
    @Test
    void shouldSearchTenantLeadsWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(leadMapper.selectList(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("name")
                    && sqlSegment.contains("source");
        }))).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "真实线索", "官网表单", 1L)
        ));

        mockMvc.perform(get("/api/tenant/crm/leads")
                        .param("tenantId", "999")
                        .param("keyword", "官网")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(301))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].name").value("真实线索"))
                .andExpect(jsonPath("$.data[0].source").value("官网表单"));

        verify(leadMapper).selectList(any());
    }

    /**
     * 验证线索分页接口按当前登录租户分页查询，支持状态、来源和负责人筛选并返回分页元数据。
     */
    @Test
    void shouldPageTenantLeadsWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Page<Lead> pageResult = new Page<>(2, 10);
        pageResult.setTotal(18);
        pageResult.setRecords(Arrays.asList(new Lead(301L, 1L, "真实线索", "官网表单", 1L)));
        when(leadMapper.selectPage(any(Page.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("name")
                    && sqlSegment.contains("source")
                    && sqlSegment.contains("status")
                    && sqlSegment.contains("owner_user_id")
                    && ((QueryWrapper<Lead>) wrapper).getParamNameValuePairs().containsValue("展会")
                    && ((QueryWrapper<Lead>) wrapper).getParamNameValuePairs().containsValue(10L);
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/leads/page")
                        .param("tenantId", "999")
                        .param("keyword", "真实")
                        .param("status", "following")
                        .param("source", "展会")
                        .param("ownerUserId", "10")
                        .param("page", "2")
                        .param("pageSize", "10")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.total").value(18))
                .andExpect(jsonPath("$.data.records[0].id").value(301))
                .andExpect(jsonPath("$.data.records[0].tenantId").value(1))
                .andExpect(jsonPath("$.data.records[0].name").value("真实线索"))
                .andExpect(jsonPath("$.data.records[0].source").value("官网表单"));
    }

    /**
     * 验证租户管理员分页查询线索时可以按指定负责人筛选，不会被强制缩小为当前操作者本人。
     */
    @Test
    void shouldAllowTenantAdminToFilterLeadsByRequestedOwner() throws Exception {
        String token = tenantToken("admin");
        Page<Lead> pageResult = new Page<>(1, 10);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(new Lead(302L, 1L, "销售B线索", "展会", 20L)));
        when(leadMapper.selectPage(any(Page.class), argThat(wrapper -> {
            QueryWrapper<Lead> queryWrapper = (QueryWrapper<Lead>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("owner_user_id")
                    && queryWrapper.getParamNameValuePairs().containsValue(20L)
                    && !queryWrapper.getParamNameValuePairs().containsValue(10L);
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/leads/page")
                        .param("ownerUserId", "20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].ownerUserId").value(20));
    }

    /**
     * 验证普通成员分页查询线索时只能读取本人负责的数据，伪造 ownerUserId 不能扩大数据范围。
     */
    @Test
    void shouldRestrictTenantMemberLeadPageToCurrentUserAndIgnoreForgedOwner() throws Exception {
        String token = tenantToken("member");
        Page<Lead> pageResult = new Page<>(1, 10);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(new Lead(301L, 1L, "本人线索", "官网表单", 10L)));
        when(leadMapper.selectPage(any(Page.class), argThat(wrapper -> {
            QueryWrapper<Lead> queryWrapper = (QueryWrapper<Lead>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("owner_user_id")
                    && queryWrapper.getParamNameValuePairs().containsValue(10L)
                    && !queryWrapper.getParamNameValuePairs().containsValue(20L);
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/leads/page")
                        .param("ownerUserId", "20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].ownerUserId").value(10));
    }

    /**
     * 验证线索池增强筛选仍服从租户和负责人边界，并返回最近跟进与逾期风险字段。
     */
    @Test
    void shouldFilterLeadPoolByViewFollowAndCreatedRangeWithLastFollowSummary() throws Exception {
        String token = tenantToken("admin");
        Page<Lead> pageResult = new Page<>(1, 10);
        Lead lead = new Lead(303L, 1L, "逾期未跟进线索", "官网表单", null);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(lead));
        when(leadMapper.selectPage(any(Page.class), argThat(wrapper -> {
            QueryWrapper<Lead> queryWrapper = (QueryWrapper<Lead>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("owner_user_id IS NULL")
                    && sqlSegment.contains("created_at")
                    && sqlSegment.contains("crm_lead_follow_record");
        }))).thenReturn(pageResult);
        LeadFollowRecord oldRecord = new LeadFollowRecord(801L, 1L, 303L, 10L, "phone", "上周沟通");
        ReflectionTestUtils.setField(oldRecord, "followedAt", LocalDateTime.now().minusDays(5));
        when(leadFollowRecordMapper.selectList(any())).thenReturn(Arrays.asList(oldRecord));

        mockMvc.perform(get("/api/tenant/crm/leads/page")
                        .param("viewScope", "unassigned")
                        .param("followScope", "overdue")
                        .param("createdStart", "2026-05-01")
                        .param("createdEnd", "2026-05-21")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].id").value(303))
                .andExpect(jsonPath("$.data.records[0].unassigned").value(true))
                .andExpect(jsonPath("$.data.records[0].lastFollowAt").exists())
                .andExpect(jsonPath("$.data.records[0].unfollowedDays").value(5))
                .andExpect(jsonPath("$.data.records[0].overdue").value(true));
    }

    /**
     * 验证普通销售伪造团队视图和负责人筛选时仍只能读取本人负责线索。
     */
    @Test
    void shouldRestrictMemberLeadPoolTeamViewToCurrentOwner() throws Exception {
        String token = tenantToken("member");
        Page<Lead> pageResult = new Page<>(1, 10);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(new Lead(304L, 1L, "本人团队视图线索", "活动", 10L)));
        when(leadMapper.selectPage(any(Page.class), argThat(wrapper -> {
            QueryWrapper<Lead> queryWrapper = (QueryWrapper<Lead>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("owner_user_id")
                    && queryWrapper.getParamNameValuePairs().containsValue(10L)
                    && !queryWrapper.getParamNameValuePairs().containsValue(20L);
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/leads/page")
                        .param("viewScope", "team")
                        .param("ownerUserId", "20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].ownerUserId").value(10));
    }

    /**
     * 验证线索质量摘要只使用当前登录态租户和角色数据范围，前端伪造 tenantId 不能切换统计边界。
     */
    @Test
    void shouldReturnLeadQualitySummaryWithinCurrentTenantAndMemberScope() throws Exception {
        String token = tenantToken("member");
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "重复线索", "官网表单", 10L),
                new Lead(302L, 1L, "重复线索", "展会", 10L),
                new Lead(303L, 1L, "普通线索", "官网表单", 10L)
        ));

        mockMvc.perform(get("/api/tenant/crm/leads/quality-summary")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.sourceStats[0].source").value("官网表单"))
                .andExpect(jsonPath("$.data.sourceStats[0].count").value(2))
                .andExpect(jsonPath("$.data.duplicateNameGroups[0].name").value("重复线索"))
                .andExpect(jsonPath("$.data.duplicateNameGroups[0].count").value(2));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        Assertions.assertTrue(sqlSegment.contains("tenant_id"));
        Assertions.assertTrue(sqlSegment.contains("owner_user_id"));
        Assertions.assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(999L));
    }

    /**
     * 验证重复线索检测接口只使用登录态租户和普通成员本人范围，前端伪造 tenantId 不能扩大检测边界。
     */
    @Test
    void shouldReturnLeadDuplicatesWithinCurrentTenantAndMemberScope() throws Exception {
        String token = tenantToken("member");
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "重复线索", "官网表单", 10L),
                new Lead(302L, 1L, "重复线索", "展会", 10L),
                new Lead(303L, 1L, "普通线索", "官网表单", 10L)
        ));

        mockMvc.perform(get("/api/tenant/crm/leads/duplicates")
                        .param("tenantId", "999")
                        .param("ownerUserId", "20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.supportedTypes[0]").value("name"))
                .andExpect(jsonPath("$.data.duplicateGroups[0].duplicateKey").value("重复线索"))
                .andExpect(jsonPath("$.data.duplicateGroups[0].duplicateType").value("name"))
                .andExpect(jsonPath("$.data.duplicateGroups[0].count").value(2))
                .andExpect(jsonPath("$.data.duplicateGroups[0].leadIds[0]").value(301))
                .andExpect(jsonPath("$.data.duplicateGroups[0].leads[0].id").value(301))
                .andExpect(jsonPath("$.data.duplicateGroups[0].leads[0].ownerUserId").value(10))
                .andExpect(jsonPath("$.data.duplicateGroups[0].leads[0].unfollowedDays").exists());

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        Assertions.assertTrue(sqlSegment.contains("tenant_id"));
        Assertions.assertTrue(sqlSegment.contains("owner_user_id"));
        Assertions.assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(999L));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
    }

    /**
     * 验证普通成员不能读取其他负责人线索的跟进记录，即使线索仍属于当前租户。
     */
    @Test
    void shouldRejectTenantMemberFromReadingOtherOwnerLeadFollowRecords() throws Exception {
        String token = tenantToken("member");
        when(leadMapper.selectOne(any())).thenReturn(new Lead(301L, 1L, "他人线索", "官网表单", 20L));
        when(leadFollowRecordMapper.selectList(any())).thenReturn(Arrays.asList(
                new LeadFollowRecord(701L, 1L, 301L, 20L, "phone", "他人跟进")
        ));

        mockMvc.perform(get("/api/tenant/crm/leads/301/follow-records")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("无权读取该 CRM 数据"));

        verify(leadFollowRecordMapper, never()).selectList(any());
    }

    /**
     * 验证线索状态筛选只接受系统已知状态，避免任意状态值污染查询语义。
     */
    @Test
    void shouldRejectUnknownLeadStatusFilter() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(get("/api/tenant/crm/leads/page")
                        .param("status", "archived")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("线索状态只能是 new、following 或 converted"));
    }

    /**
     * 验证租户只能查询当前企业内线索的跟进记录，前端伪造 tenantId 不能扩大读取范围。
     */
    @Test
    void shouldLoadLeadFollowRecordsWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(leadMapper.selectOne(any())).thenReturn(new Lead(301L, 1L, "真实线索", "官网表单", 1L));
        when(leadFollowRecordMapper.selectList(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<LeadFollowRecord>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("lead_id");
        }))).thenReturn(Arrays.asList(
                new LeadFollowRecord(701L, 1L, 301L, 1L, "phone", "已电话沟通")
        ));

        mockMvc.perform(get("/api/tenant/crm/leads/301/follow-records")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(701))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].leadId").value(301))
                .andExpect(jsonPath("$.data[0].actorUserId").value(1))
                .andExpect(jsonPath("$.data[0].followType").value("phone"))
                .andExpect(jsonPath("$.data[0].content").value("已电话沟通"));
    }

    /**
     * 验证新增线索跟进记录时租户、线索和操作者都来自服务端登录态与当前线索归属。
     */
    @Test
    void shouldCreateLeadFollowRecordWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(leadMapper.selectOne(any())).thenReturn(new Lead(301L, 1L, "真实线索", "官网表单", 1L));
        doAnswer(invocation -> {
            LeadFollowRecord record = invocation.getArgument(0);
            ReflectionTestUtils.setField(record, "id", 702L);
            return 1;
        }).when(leadFollowRecordMapper).insert(any(LeadFollowRecord.class));

        mockMvc.perform(post("/api/tenant/crm/leads/301/follow-records")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"leadId\":999,\"actorUserId\":999,\"followType\":\"phone\",\"content\":\"已电话沟通\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(702))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.leadId").value(301))
                .andExpect(jsonPath("$.data.actorUserId").value(1))
                .andExpect(jsonPath("$.data.followType").value("phone"))
                .andExpect(jsonPath("$.data.content").value("已电话沟通"));

        verify(leadFollowRecordMapper).insert(any(LeadFollowRecord.class));
    }

    /**
     * 验证线索跟进填写下次跟进时间后会自动生成真实跟进任务，销售工作台可从数据库待办读取该计划。
     */
    @Test
    void shouldCreateLeadFollowTaskFromNextFollowAt() throws Exception {
        String token = login("tenant-admin@example.com");
        when(leadMapper.selectOne(any())).thenReturn(new Lead(301L, 1L, "真实线索", "官网表单", 1L));
        doAnswer(invocation -> {
            LeadFollowRecord record = invocation.getArgument(0);
            ReflectionTestUtils.setField(record, "id", 702L);
            return 1;
        }).when(leadFollowRecordMapper).insert(any(LeadFollowRecord.class));

        mockMvc.perform(post("/api/tenant/crm/leads/301/follow-records")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"followType\":\"phone\",\"content\":\"客户要求下周再联系\",\"nextFollowAt\":\"2026-05-24T10:30:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        org.mockito.ArgumentCaptor<FollowTask> taskCaptor = org.mockito.ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        Assertions.assertEquals(1L, task.getTenantId());
        Assertions.assertEquals(1L, task.getOwnerUserId());
        Assertions.assertEquals("lead", task.getSourceType());
        Assertions.assertEquals(301L, task.getSourceId());
        Assertions.assertEquals("跟进线索：真实线索", task.getTitle());
        Assertions.assertEquals(LocalDateTime.of(2026, 5, 24, 10, 30), task.getDueAt());
        Assertions.assertEquals("pending", task.getStatus());
    }

    /**
     * 验证新增线索会真实写入 crm_lead，租户和负责人都来自服务端登录态。
     */
    @Test
    void shouldCreateLeadFromCurrentTenantAndPersistIt() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 20, 18L);
        doAnswer(invocation -> {
            Lead lead = invocation.getArgument(0);
            ReflectionTestUtils.setField(lead, "id", 801L);
            return 1;
        }).when(leadMapper).insert(any(Lead.class));

        mockMvc.perform(post("/api/tenant/crm/leads")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"真实新增线索\",\"source\":\"展会\",\"ownerUserId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(801))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("真实新增线索"))
                .andExpect(jsonPath("$.data.source").value("展会"))
                .andExpect(jsonPath("$.data.ownerUserId").value(1))
                .andExpect(jsonPath("$.data.status").value("new"));

        verify(leadMapper).insert(any(Lead.class));
    }

    /**
     * 验证新增线索前会执行套餐线索容量校验，容量已满时不能继续写入 CRM 数据。
     */
    @Test
    void shouldRejectLeadCreationWhenLeadLimitReached() throws Exception {
        String token = login("tenant-admin@example.com");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "free", "register"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 20, 20,
                false, false, 0, 0, "none"));
        when(leadMapper.selectCount(any())).thenReturn(20L);

        mockMvc.perform(post("/api/tenant/crm/leads")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"超额线索\",\"source\":\"官网表单\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("线索容量已达套餐上限"));

        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证线索转客户会在当前租户边界内写入客户，并把原线索标记为已转化。
     */
    @Test
    void shouldConvertLeadToCustomerAndUpdateOriginalLead() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 20, 18L);
        Lead lead = new Lead(301L, 1L, "待转化线索", "官网表单", 1L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 901L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/301/convert")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"contactName\":\"陈总\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.customerId").value(901))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("待转化线索"))
                .andExpect(jsonPath("$.data.contactName").value("陈总"))
                .andExpect(jsonPath("$.data.sourceLeadId").value(301))
                .andExpect(jsonPath("$.data.status").value("converted"));

        org.mockito.ArgumentCaptor<Customer> customerCaptor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        Customer insertedCustomer = customerCaptor.getValue();
        Assertions.assertEquals(1L, insertedCustomer.getTenantId());
        Assertions.assertEquals("陈总", insertedCustomer.getContactName());
        org.mockito.ArgumentCaptor<Contact> contactCaptor = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).insert(contactCaptor.capture());
        Contact insertedContact = contactCaptor.getValue();
        Assertions.assertEquals(1L, insertedContact.getTenantId());
        Assertions.assertEquals(901L, insertedContact.getCustomerId());
        Assertions.assertEquals("陈总", insertedContact.getName());
        Assertions.assertTrue(insertedContact.getPrimaryContact());
        verify(leadMapper).update(any(Lead.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        Assertions.assertEquals("converted", lead.getStatus());
        Assertions.assertEquals(901L, lead.getConvertedCustomerId());
    }

    /**
     * 验证线索转客户前会执行套餐客户容量校验，容量已满时不能创建客户或更新线索状态。
     */
    @Test
    void shouldRejectLeadConversionWhenCustomerLimitReached() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 20, 20L);

        mockMvc.perform(post("/api/tenant/crm/leads/301/convert")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"contactName\":\"陈总\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("客户容量已达套餐上限"));

        verify(customerMapper, never()).insert(any(Customer.class));
        verify(leadMapper, never()).updateById(any(Lead.class));
    }

    /**
     * 验证线索编辑会在当前租户边界内真实更新 crm_lead，忽略前端伪造的租户与负责人字段。
     */
    @Test
    void shouldUpdateLeadWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "旧线索名称", "旧来源", 1L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/leads/301")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"新线索名称\",\"source\":\"官网投放\",\"ownerUserId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(301))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("新线索名称"))
                .andExpect(jsonPath("$.data.source").value("官网投放"))
                .andExpect(jsonPath("$.data.ownerUserId").value(1))
                .andExpect(jsonPath("$.data.status").value("new"));

        verify(leadMapper).update(any(Lead.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
    }

    /**
     * 验证线索编辑成功后会写入审计日志，便于追踪销售线索信息变更历史。
     */
    @Test
    void shouldWriteAuditLogAfterUpdatingLead() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "旧线索名称", "旧来源", 1L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/leads/301")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"新线索名称\",\"source\":\"官网投放\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("lead.updated", auditLog.getAction());
        Assertions.assertEquals("线索 301 更新为名称=新线索名称，来源=官网投放", auditLog.getDetail());
    }

    /**
     * 验证线索删除会在当前租户边界内真实删除未转化线索。
     */
    @Test
    void shouldDeleteLeadWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "待删除线索", "展会", 1L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(leadMapper.delete(any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(delete("/api/tenant/crm/leads/301")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.leadId").value(301))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.deleted").value(true));

        verify(leadMapper).delete(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
    }

    /**
     * 验证删除已转化线索会被拦截，避免破坏客户来源追溯链路。
     */
    @Test
    void shouldRejectDeletingConvertedLead() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "已转化线索", "官网表单", 1L);
        lead.markConverted(901L);
        when(leadMapper.selectOne(any())).thenReturn(lead);

        mockMvc.perform(delete("/api/tenant/crm/leads/301")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("已转化线索不允许删除"));

        verify(leadMapper, never()).deleteById(org.mockito.ArgumentMatchers.any(java.io.Serializable.class));
    }

    /**
     * 验证分配线索负责人时会按当前租户校验成员身份并真实更新负责人。
     */
    @Test
    void shouldAssignLeadToMemberWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "待分配线索", "官网表单", 1L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(701L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/301/assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(301))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.ownerUserId").value(20));

        verify(leadMapper).update(any(Lead.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
    }

    /**
     * 验证线索分配成功后会写入审计日志，便于追踪销售负责人调整。
     */
    @Test
    void shouldWriteAuditLogAfterAssigningLead() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "待分配线索", "官网表单", 1L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(701L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/301/assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"ownerUserId\":20}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.stream()
                .filter(log -> "lead.assigned".equals(log.getAction()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("未写入线索分配审计日志"));
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("lead.assigned", auditLog.getAction());
        Assertions.assertEquals("线索 301 分配给成员 20", auditLog.getDetail());
    }

    /**
     * 验证批量分配线索时逐条限定当前租户线索，并为每条负责人变更写入历史。
     */
    @Test
    void shouldBatchAssignLeadsAndWriteAssignmentHistory() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead firstLead = new Lead(301L, 1L, "官网线索A", "官网表单", 1L);
        Lead secondLead = new Lead(302L, 1L, "官网线索B", "官网表单", 2L);
        when(leadMapper.selectOne(any())).thenReturn(firstLead, secondLead);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(701L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/batch-assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"leadIds\":[301,302],\"ownerUserId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.ownerUserId").value(20))
                .andExpect(jsonPath("$.data.assignedCount").value(2));

        verify(leadMapper, atLeast(2)).update(any(Lead.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        org.mockito.ArgumentCaptor<LeadAssignmentHistory> historyCaptor =
                org.mockito.ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(leadAssignmentHistoryMapper, atLeast(2)).insert(historyCaptor.capture());
        List<LeadAssignmentHistory> histories = historyCaptor.getAllValues();
        Assertions.assertEquals(301L, histories.get(0).getLeadId());
        Assertions.assertEquals(1L, histories.get(0).getFromOwnerUserId());
        Assertions.assertEquals(20L, histories.get(0).getToOwnerUserId());
        Assertions.assertEquals(1L, histories.get(0).getActorUserId());
        Assertions.assertEquals(302L, histories.get(1).getLeadId());
        Assertions.assertEquals(2L, histories.get(1).getFromOwnerUserId());
    }

    /**
     * 验证自动分配线索时会按当前成员线索负载选择负责人，并为每条变更写入历史。
     */
    @Test
    void shouldAutoAssignLeadsByCurrentMemberLoad() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead firstLead = new Lead(301L, 1L, "自动线索A", "官网表单", 1L);
        Lead secondLead = new Lead(302L, 1L, "自动线索B", "官网表单", 1L);
        when(tenantMemberMapper.selectList(any())).thenReturn(Arrays.asList(
                new TenantMember(701L, 1L, 20L, "member"),
                new TenantMember(702L, 1L, 21L, "member")
        ));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "sales-a@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(21L)).thenReturn(new UserAccount(21L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(leadMapper.selectCount(any())).thenReturn(5L, 4L);
        when(leadMapper.selectOne(any())).thenReturn(firstLead, secondLead);
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/auto-assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"leadIds\":[301,302]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.assignedCount").value(2))
                .andExpect(jsonPath("$.data.assignments[0].leadId").value(301))
                .andExpect(jsonPath("$.data.assignments[0].ownerUserId").value(21))
                .andExpect(jsonPath("$.data.assignments[1].leadId").value(302))
                .andExpect(jsonPath("$.data.assignments[1].ownerUserId").value(20));

        org.mockito.ArgumentCaptor<LeadAssignmentHistory> historyCaptor =
                org.mockito.ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(leadAssignmentHistoryMapper, atLeast(2)).insert(historyCaptor.capture());
        List<LeadAssignmentHistory> histories = historyCaptor.getAllValues();
        Assertions.assertEquals(21L, histories.get(0).getToOwnerUserId());
        Assertions.assertEquals(20L, histories.get(1).getToOwnerUserId());
    }

    /**
     * 验证自动分配没有可用候选成员时直接返回业务错误，避免线索被写入空负责人或产生错误历史。
     */
    @Test
    void shouldRejectAutoAssignWhenNoAssignableMembers() throws Exception {
        String token = login("tenant-admin@example.com");
        when(tenantMemberMapper.selectList(any())).thenReturn(java.util.Collections.emptyList());

        mockMvc.perform(post("/api/tenant/crm/leads/auto-assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"leadIds\":[301]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("当前企业没有可分配成员"));

        verify(leadMapper, never()).updateById(any(Lead.class));
        verify(leadAssignmentHistoryMapper, never()).insert(any(LeadAssignmentHistory.class));
    }

    /**
     * 验证自动分配候选池只查询当前租户 active 成员，并继续过滤已停用账号。
     */
    @Test
    void shouldAutoAssignOnlyToActiveMembersWithActiveAccounts() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "待分配线索", "官网表单", null);
        UserAccount inactiveAccount = new UserAccount(21L, "停用销售", "inactive-sales@example.com", "[REDACTED]");
        inactiveAccount.changeStatus("inactive");
        when(tenantMemberMapper.selectList(argThat(wrapper -> wrapper.getSqlSegment().contains("tenant_id")
                && wrapper.getSqlSegment().contains("status")))).thenReturn(Arrays.asList(
                new TenantMember(701L, 1L, 20L, "member"),
                new TenantMember(702L, 1L, 21L, "member")
        ));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "可用销售", "active-sales@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(21L)).thenReturn(inactiveAccount);
        when(leadMapper.selectCount(any())).thenReturn(0L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/auto-assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"leadIds\":[301]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.assignedCount").value(1))
                .andExpect(jsonPath("$.data.assignments[0].ownerUserId").value(20));

        Assertions.assertEquals(20L, lead.getOwnerUserId());
        verify(leadAssignmentHistoryMapper).insert(argThat(history -> Long.valueOf(20L).equals(history.getToOwnerUserId())));
    }

    /**
     * 验证批量分配会对重复 leadIds 去重，避免同一线索被重复更新和重复写入负责人历史。
     */
    @Test
    void shouldDeduplicateLeadIdsWhenBatchAssigningLeads() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead firstLead = new Lead(301L, 1L, "官网线索A", "官网表单", 1L);
        Lead secondLead = new Lead(302L, 1L, "官网线索B", "官网表单", 2L);
        when(leadMapper.selectOne(any())).thenReturn(firstLead, secondLead);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(701L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(leadMapper.update(any(Lead.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(post("/api/tenant/crm/leads/batch-assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"leadIds\":[301,301,302],\"ownerUserId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.assignedCount").value(2))
                .andExpect(jsonPath("$.data.leadIds[0]").value(301))
                .andExpect(jsonPath("$.data.leadIds[1]").value(302));

        verify(leadMapper, atLeast(2)).update(any(Lead.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Lead>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        org.mockito.ArgumentCaptor<LeadAssignmentHistory> historyCaptor =
                org.mockito.ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(leadAssignmentHistoryMapper, atLeast(2)).insert(historyCaptor.capture());
        Assertions.assertEquals(2, historyCaptor.getAllValues().size());
    }

    /**
     * 验证单次分配超过 100 条会被拦截，避免一次请求锁定过多租户线索数据。
     */
    @Test
    void shouldRejectBatchAssignWhenLeadIdsExceedLimit() throws Exception {
        String token = login("tenant-admin@example.com");

        mockMvc.perform(post("/api/tenant/crm/leads/batch-assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"leadIds\":" + leadIdsJson(101) + ",\"ownerUserId\":20}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("单次最多分配 100 条线索"));

        verify(leadMapper, never()).selectOne(any());
        verify(leadMapper, never()).updateById(any(Lead.class));
        verify(leadAssignmentHistoryMapper, never()).insert(any(LeadAssignmentHistory.class));
    }

    /**
     * 验证线索负责人历史只在当前租户和当前线索范围内读取。
     */
    @Test
    void shouldLoadLeadAssignmentHistoryWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Lead lead = new Lead(301L, 1L, "待查看线索", "官网表单", 20L);
        when(leadMapper.selectOne(any())).thenReturn(lead);
        when(leadAssignmentHistoryMapper.selectList(any())).thenReturn(Arrays.asList(
                new LeadAssignmentHistory(801L, 1L, 301L, 1L, 20L, 1L)
        ));

        mockMvc.perform(get("/api/tenant/crm/leads/301/assignment-history")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].leadId").value(301))
                .andExpect(jsonPath("$.data[0].fromOwnerUserId").value(1))
                .andExpect(jsonPath("$.data[0].toOwnerUserId").value(20));
    }

    /**
     * 验证租户客户列表优先读取真实 crm_customer 表，并按当前登录租户隔离。
     */
    @Test
    void shouldLoadTenantCustomersFromCustomerMapper() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectList(any())).thenReturn(Arrays.asList(
                new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总")
        ));

        mockMvc.perform(get("/api/tenant/crm/customers")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(901))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].name").value("真实客户"))
                .andExpect(jsonPath("$.data[0].ownerUserId").value(1))
                .andExpect(jsonPath("$.data[0].sourceLeadId").value(301))
                .andExpect(jsonPath("$.data[0].contactName").value("陈总"));
    }

    /**
     * 验证客户导出接口只按当前登录租户导出，并受套餐导出权益控制。
     */
    @Test
    void shouldExportCustomersWhenPlanAllowsExport() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 500, 1L);
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 500, 50,
                true, false, 20, 0, "none"));
        when(customerMapper.selectList(any())).thenReturn(Arrays.asList(
                new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总")
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("customers-1.csv"))
                .andExpect(jsonPath("$.data.content").value(containsString("真实客户")));
    }

    /**
     * 验证套餐未开通导出功能时，客户导出接口返回业务错误。
     */
    @Test
    void shouldRejectCustomerExportWhenPlanDisablesExport() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 500, 1L);
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 500, false, false));

        mockMvc.perform(get("/api/tenant/crm/customers/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(4601))
                .andExpect(jsonPath("$.message").value("报表导出未在当前套餐开通，请升级套餐后使用。"))
                .andExpect(jsonPath("$.data.errorCode").value("COMMERCIAL_FEATURE_DISABLED"))
                .andExpect(jsonPath("$.data.featureCode").value("report.export"));

        verify(customerMapper, never()).selectList(any());
    }

    /**
     * 验证线索导出接口只按当前登录租户导出，并受套餐导出权益控制。
     */
    @Test
    void shouldExportLeadsWhenPlanAllowsExport() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 500, 1L);
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 500, 50,
                true, false, 20, 0, "none"));
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "真实线索", "官网表单", 1L)
        ));

        mockMvc.perform(get("/api/tenant/crm/leads/export")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("leads-1.csv"))
                .andExpect(jsonPath("$.data.content").value(containsString("真实线索")));
    }

    /**
     * 验证租户导入线索时只使用 JWT 中的租户编号，前端伪造 tenantId 不能改变落库范围。
     */
    @Test
    void shouldImportLeadsWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 500, 1L);
        stubDataImportEntitlementEnabled();
        when(leadMapper.selectCount(any())).thenReturn(0L);
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "导入线索", "历史导入", 1L)
        ));
        doAnswer(invocation -> 1).when(leadMapper).insert(any(Lead.class));

        mockMvc.perform(post("/api/tenant/crm/leads/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":20,\"content\":\"name,source\\n导入线索,官网表单\\n\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.summary.createdCount").value(1))
                .andExpect(jsonPath("$.data.summary.duplicateNameCount").value(1))
                .andExpect(jsonPath("$.data.summary.skippedCount").value(0))
                .andExpect(jsonPath("$.data.summary.errorCount").value(0))
                .andExpect(jsonPath("$.data.summary.duplicateGroups[0].duplicateKey").value("导入线索"))
                .andExpect(jsonPath("$.data.summary.duplicateGroups[0].duplicateType").value("name"))
                .andExpect(jsonPath("$.data.summary.duplicateGroups[0].existingCount").value(1))
                .andExpect(jsonPath("$.data.summary.duplicateGroups[0].importedCount").value(1));

        org.mockito.ArgumentCaptor<Lead> leadCaptor = org.mockito.ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        Lead importedLead = leadCaptor.getValue();
        Assertions.assertEquals(1L, importedLead.getTenantId());
        Assertions.assertEquals(1L, importedLead.getOwnerUserId());
        Assertions.assertEquals("导入线索", importedLead.getName());
        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        Assertions.assertTrue(queryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(999L));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
    }

    /**
     * 验证租户导入预览只使用 JWT 中的租户编号，并且不会提前写入线索或导入审计。
     */
    @Test
    void shouldPreviewLeadImportWithinCurrentTenantWithoutWriting() throws Exception {
        String token = login("tenant-admin@example.com");
        when(leadMapper.selectList(any())).thenReturn(Arrays.asList(
                new Lead(301L, 1L, "导入线索", "历史导入", 1L)
        ));

        mockMvc.perform(post("/api/tenant/crm/leads/import/preview")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":20,\"content\":\"name,source\\n导入线索,官网表单\\n\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.previewCount").value(1))
                .andExpect(jsonPath("$.data.imported").value(false))
                .andExpect(jsonPath("$.data.summary.createdCount").value(1))
                .andExpect(jsonPath("$.data.summary.duplicateNameCount").value(1));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        Assertions.assertTrue(queryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(999L));
        Assertions.assertFalse(queryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
        verify(leadMapper, never()).insert(any(Lead.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证租户导入客户时只使用 JWT 中的租户编号和负责人，前端伪造 tenantId 或 ownerUserId 不能改变落库范围。
     */
    @Test
    void shouldImportCustomersWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        doAnswer(invocation -> 1).when(customerMapper).insert(any(Customer.class));

        mockMvc.perform(post("/api/tenant/crm/customers/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":777,\"content\":\"name,contactName\\n导入客户,陈总\\n\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.count").value(1));

        org.mockito.ArgumentCaptor<Customer> customerCaptor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        Customer importedCustomer = customerCaptor.getValue();
        Assertions.assertEquals(1L, importedCustomer.getTenantId());
        Assertions.assertEquals(1L, importedCustomer.getOwnerUserId());
        Assertions.assertEquals("导入客户", importedCustomer.getName());
        Assertions.assertEquals("陈总", importedCustomer.getContactName());
    }

    /**
     * 验证套餐未开通导出功能时，线索导出接口返回业务错误。
     */
    @Test
    void shouldRejectLeadExportWhenPlanDisablesExport() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 500, 1L);
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 500, false, false));

        mockMvc.perform(get("/api/tenant/crm/leads/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(4601))
                .andExpect(jsonPath("$.message").value("报表导出未在当前套餐开通，请升级套餐后使用。"))
                .andExpect(jsonPath("$.data.errorCode").value("COMMERCIAL_FEATURE_DISABLED"))
                .andExpect(jsonPath("$.data.featureCode").value("report.export"));

        verify(leadMapper, never()).selectList(any());
    }

    /**
     * 验证客户列表搜索会在当前租户范围内按客户名称或联系人查询，不能丢失 tenant_id 隔离条件。
     */
    @Test
    void shouldSearchTenantCustomersWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectList(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Customer>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("name")
                    && sqlSegment.contains("contact_name");
        }))).thenReturn(Arrays.asList(
                new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总")
        ));

        mockMvc.perform(get("/api/tenant/crm/customers")
                        .param("tenantId", "999")
                        .param("keyword", "陈")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(901))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].contactName").value("陈总"));

        verify(customerMapper).selectList(any());
    }

    /**
     * 验证客户分页接口按当前登录租户分页查询，并返回分页元数据。
     */
    @Test
    void shouldPageTenantCustomersWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Page<Customer> pageResult = new Page<>(2, 10);
        pageResult.setTotal(21);
        pageResult.setRecords(Arrays.asList(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总")));
        when(customerMapper.selectPage(any(Page.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Customer>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("name")
                    && sqlSegment.contains("contact_name");
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/customers/page")
                        .param("keyword", "真实")
                        .param("page", "2")
                        .param("pageSize", "10")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.total").value(21))
                .andExpect(jsonPath("$.data.records[0].id").value(901))
                .andExpect(jsonPath("$.data.records[0].tenantId").value(1))
                .andExpect(jsonPath("$.data.records[0].name").value("真实客户"));
    }

    /**
     * 验证租户所有者分页查询客户时仍可读取当前租户全部客户，不会被强制追加本人负责人条件。
     */
    @Test
    void shouldAllowTenantOwnerToReadAllCustomersWithoutOwnerScope() throws Exception {
        String token = tenantToken("owner");
        Page<Customer> pageResult = new Page<>(1, 10);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(new Customer(902L, 1L, "他人客户", 20L, null, "李总")));
        when(customerMapper.selectPage(any(Page.class), argThat(wrapper -> {
            QueryWrapper<Customer> queryWrapper = (QueryWrapper<Customer>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id") && !sqlSegment.contains("owner_user_id");
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/customers/page")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].ownerUserId").value(20));
    }

    /**
     * 验证普通成员分页查询客户时只能读取本人负责的数据。
     */
    @Test
    void shouldRestrictTenantMemberCustomerPageToCurrentUser() throws Exception {
        String token = tenantToken("member");
        Page<Customer> pageResult = new Page<>(1, 10);
        pageResult.setTotal(1);
        pageResult.setRecords(Arrays.asList(new Customer(901L, 1L, "本人客户", 10L, null, "陈总")));
        when(customerMapper.selectPage(any(Page.class), argThat(wrapper -> {
            QueryWrapper<Customer> queryWrapper = (QueryWrapper<Customer>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("owner_user_id")
                    && queryWrapper.getParamNameValuePairs().containsValue(10L);
        }))).thenReturn(pageResult);

        mockMvc.perform(get("/api/tenant/crm/customers/page")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records[0].ownerUserId").value(10));
    }

    /**
     * 验证租户客户详情按当前登录租户读取，前端伪造 tenantId 不能切换查询范围。
     */
    @Test
    void shouldLoadTenantCustomerDetailWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));

        mockMvc.perform(get("/api/tenant/crm/customers/901")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(901))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("真实客户"))
                .andExpect(jsonPath("$.data.ownerUserId").value(1))
                .andExpect(jsonPath("$.data.sourceLeadId").value(301))
                .andExpect(jsonPath("$.data.contactName").value("陈总"));
    }

    /**
     * 验证普通成员可以读取本人负责的客户详情，服务层必须把负责人范围合入查询条件。
     */
    @Test
    void shouldAllowTenantMemberToReadOwnCustomerDetail() throws Exception {
        String token = tenantToken("member");
        when(customerMapper.selectOne(argThat(wrapper -> {
            QueryWrapper<Customer> queryWrapper = (QueryWrapper<Customer>) wrapper;
            String sqlSegment = queryWrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("id")
                    && sqlSegment.contains("owner_user_id")
                    && queryWrapper.getParamNameValuePairs().containsValue(10L);
        }))).thenReturn(new Customer(901L, 1L, "本人客户", 10L, null, "陈总"));

        mockMvc.perform(get("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.ownerUserId").value(10));
    }

    /**
     * 验证普通成员不能读取其他负责人客户详情，即使客户仍属于当前租户。
     */
    @Test
    void shouldRejectTenantMemberFromReadingOtherOwnerCustomerDetail() throws Exception {
        String token = tenantToken("member");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(902L, 1L, "他人客户", 20L, null, "李总"));

        mockMvc.perform(get("/api/tenant/crm/customers/902")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("无权读取该 CRM 数据"));
    }

    /**
     * 验证客户时间线聚合当前租户真实客户、来源线索、联系人和商机数据，便于前端后续按统一结构展示客户活动。
     */
    @Test
    void shouldLoadCustomerTimelineWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Customer customer = new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(leadMapper.selectOne(any())).thenReturn(new Lead(301L, 1L, "官网线索", "官网", 1L));
        when(contactMapper.selectList(any())).thenReturn(Arrays.asList(
                new Contact(3011L, 1L, 901L, "陈总", "CEO", "13800000000", "chen@example.com", true)
        ));
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList(
                new Opportunity(4011L, 1L, 901L, "年度采购", 1L, 300000,
                        "qualified", LocalDate.parse("2026-06-30"), LocalDateTime.parse("2026-05-22T09:00:00"))
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/901/timeline")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[*].type", hasItem("opportunity")))
                .andExpect(jsonPath("$.data[*].sourceId", hasItem("4011")))
                .andExpect(jsonPath("$.data[*].type", hasItem("contact")))
                .andExpect(jsonPath("$.data[*].sourceId", hasItem("3011")))
                .andExpect(jsonPath("$.data[*].type", hasItem("lead_converted")))
                .andExpect(jsonPath("$.data[*].sourceId", hasItem("301")))
                .andExpect(jsonPath("$.data[*].type", hasItem("customer_created")))
                .andExpect(jsonPath("$.data[*].sourceId", hasItem("901")));
    }

    /**
     * 验证普通成员不能读取其他负责人客户时间线，避免通过时间线聚合绕过客户详情的最小数据权限。
     */
    @Test
    void shouldRejectTenantMemberFromReadingOtherOwnerCustomerTimeline() throws Exception {
        String token = tenantToken("member");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(902L, 1L, "他人客户", 20L, 301L, "李总"));

        mockMvc.perform(get("/api/tenant/crm/customers/902/timeline")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("无权读取该 CRM 数据"));
    }

    /**
     * 验证联系人列表只按当前登录租户和当前客户读取，前端伪造 tenantId 不能切换范围。
     */
    @Test
    void shouldLoadCustomerContactsWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        when(contactMapper.selectList(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Contact>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("customer_id");
        }))).thenReturn(Arrays.asList(
                new Contact(3011L, 1L, 901L, "陈总", "CEO", "13800000000", "chen@example.com", true)
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/901/contacts")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(3011))
                .andExpect(jsonPath("$.data[0].tenantId").value(1))
                .andExpect(jsonPath("$.data[0].customerId").value(901))
                .andExpect(jsonPath("$.data[0].name").value("陈总"))
                .andExpect(jsonPath("$.data[0].title").value("CEO"))
                .andExpect(jsonPath("$.data[0].phone").value("13800000000"))
                .andExpect(jsonPath("$.data[0].email").value("chen@example.com"))
                .andExpect(jsonPath("$.data[0].primary").value(true));
    }

    /**
     * 验证普通成员不能读取其他负责人客户下的联系人列表。
     */
    @Test
    void shouldRejectTenantMemberFromReadingOtherOwnerCustomerContacts() throws Exception {
        String token = tenantToken("member");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(902L, 1L, "他人客户", 20L, null, "李总"));
        when(contactMapper.selectList(any())).thenReturn(Arrays.asList(
                new Contact(3011L, 1L, 902L, "李总", "CEO", null, null, true)
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/902/contacts")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("无权读取该 CRM 数据"));

        verify(contactMapper, never()).selectList(any());
    }

    /**
     * 验证新增联系人时租户编号来自登录态，且客户必须先在当前租户边界内校验通过。
     */
    @Test
    void shouldCreateCustomerContactWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        doAnswer(invocation -> {
            Contact contact = invocation.getArgument(0);
            ReflectionTestUtils.setField(contact, "id", 3012L);
            return 1;
        }).when(contactMapper).insert(any(Contact.class));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"customerId\":777,\"name\":\"李总\",\"title\":\"采购负责人\",\"phone\":\"13900000000\",\"email\":\"li@example.com\",\"primary\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(3012))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.customerId").value(901))
                .andExpect(jsonPath("$.data.name").value("李总"))
                .andExpect(jsonPath("$.data.primary").value(true));

        org.mockito.ArgumentCaptor<Contact> contactCaptor = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).insert(contactCaptor.capture());
        Contact insertedContact = contactCaptor.getValue();
        Assertions.assertEquals(1L, insertedContact.getTenantId());
        Assertions.assertEquals(901L, insertedContact.getCustomerId());
        Assertions.assertEquals("李总", insertedContact.getName());
        verify(contactMapper).update(org.mockito.ArgumentMatchers.isNull(), argThat(wrapper -> {
            String sqlSegment = wrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("customer_id")
                    && sqlSegment.contains("is_primary");
        }));
    }

    /**
     * 验证客户不属于当前登录租户时不会新增联系人，避免租户 A 给租户 B 客户写入联系人。
     */
    @Test
    void shouldRejectCreatingContactForCustomerOutsideCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(null);

        mockMvc.perform(post("/api/tenant/crm/customers/902/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"越权联系人\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verify(contactMapper, never()).insert(any(Contact.class));
    }

    /**
     * 验证新增主联系人遇到数据库唯一约束冲突时返回稳定中文业务错误，不暴露 SQL 或表结构。
     */
    @Test
    void shouldReturnBusinessErrorWhenCreatingDuplicatePrimaryContact() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        doThrow(new DuplicateKeyException("Duplicate entry '1-901' for key 'uk_tenant_primary_contact'; table crm_contact"))
                .when(contactMapper).insert(any(Contact.class));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"王总\",\"primary\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("当前客户已存在主要联系人，请刷新后重试"))
                .andExpect(jsonPath("$.message").value(not(containsString("Duplicate entry"))))
                .andExpect(jsonPath("$.message").value(not(containsString("uk_tenant_primary_contact"))))
                .andExpect(jsonPath("$.message").value(not(containsString("crm_contact"))));
    }

    /**
     * 验证编辑联系人必须同时命中当前租户、客户和联系人编号，前端伪造 tenantId 或 customerId 不参与更新范围。
     */
    @Test
    void shouldUpdateCustomerContactWithinCurrentTenantAndIgnoreForgedTenantId() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        when(contactMapper.selectOne(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Contact>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("customer_id")
                    && sqlSegment.contains("id");
        }))).thenReturn(new Contact(3012L, 1L, 901L, "旧联系人", "旧职务", "13800000000", "old@example.com", false));
        when(contactMapper.update(any(Contact.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/customers/901/contacts/3012")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"customerId\":777,\"name\":\"王总\",\"title\":\"采购总监\",\"phone\":\"13900000000\",\"email\":\"wang@example.com\",\"primary\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(3012))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.customerId").value(901))
                .andExpect(jsonPath("$.data.name").value("王总"))
                .andExpect(jsonPath("$.data.primary").value(true));

        verify(contactMapper).update(org.mockito.ArgumentMatchers.isNull(), argThat(wrapper -> {
            String sqlSegment = wrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("customer_id")
                    && sqlSegment.contains("is_primary");
        }));
        org.mockito.ArgumentCaptor<Contact> contactCaptor = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).update(contactCaptor.capture(), argThat(wrapper -> {
            if (!(wrapper instanceof QueryWrapper)) {
                return false;
            }
            String sqlSegment = wrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("customer_id")
                    && sqlSegment.contains("id");
        }));
        Contact updatedContact = contactCaptor.getValue();
        Assertions.assertEquals(1L, updatedContact.getTenantId());
        Assertions.assertEquals(901L, updatedContact.getCustomerId());
        Assertions.assertEquals("王总", updatedContact.getName());
        Assertions.assertEquals(Boolean.TRUE, updatedContact.getPrimaryContact());
    }

    /**
     * 验证编辑为主联系人遇到数据库唯一约束冲突时返回稳定中文业务错误，不暴露 SQL 或驱动异常。
     */
    @Test
    void shouldReturnBusinessErrorWhenUpdatingDuplicatePrimaryContact() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        when(contactMapper.selectOne(any())).thenReturn(new Contact(3012L, 1L, 901L, "旧联系人", "旧职务", null, null, false));
        doThrow(new DuplicateKeyException("Duplicate entry '1-901' for key 'uk_tenant_primary_contact'; SQL [update crm_contact]"))
                .when(contactMapper).update(any(Contact.class), any(QueryWrapper.class));

        mockMvc.perform(patch("/api/tenant/crm/customers/901/contacts/3012")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"王总\",\"primary\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("当前客户已存在主要联系人，请刷新后重试"))
                .andExpect(jsonPath("$.message").value(not(containsString("Duplicate entry"))))
                .andExpect(jsonPath("$.message").value(not(containsString("SQL"))))
                .andExpect(jsonPath("$.message").value(not(containsString("crm_contact"))));
    }

    /**
     * 验证删除联系人按当前租户、客户和联系人编号联合限定，不能退化为仅按 contactId 删除。
     */
    @Test
    void shouldDeleteCustomerContactWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        when(contactMapper.selectOne(any())).thenReturn(new Contact(3012L, 1L, 901L, "李总", "采购负责人", null, null, false));
        when(contactMapper.delete(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Contact>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("customer_id")
                    && sqlSegment.contains("id");
        }))).thenReturn(1);

        mockMvc.perform(delete("/api/tenant/crm/customers/901/contacts/3012")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.deleted").value(true))
                .andExpect(jsonPath("$.data.contactId").value(3012))
                .andExpect(jsonPath("$.data.customerId").value(901))
                .andExpect(jsonPath("$.data.tenantId").value(1));

        verify(contactMapper, never()).deleteById(org.mockito.ArgumentMatchers.any(java.io.Serializable.class));
    }

    /**
     * 验证联系人导出先校验客户属于当前租户，再按登录态租户和客户编号读取联系人并写入审计。
     */
    @Test
    void shouldExportCustomerContactsWithinCurrentTenantAndWriteAuditLog() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 500, 1L);
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 500, 50,
                true, false, 20, 0, "none"));
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        when(contactMapper.selectList(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Contact>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("customer_id");
        }))).thenReturn(Arrays.asList(
                new Contact(3011L, 1L, 901L, "陈总", "CEO", "13800000000", "chen@example.com", true)
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/901/contacts/export")
                        .param("tenantId", "999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.filename").value("customer-901-contacts.csv"))
                .andExpect(jsonPath("$.data.count").value(1))
                .andExpect(jsonPath("$.data.content", containsString("联系人ID,客户ID,姓名,职务,电话,邮箱,决策角色,决策关系,影响力,关键联系人,部门,备注,主要联系人")))
                .andExpect(jsonPath("$.data.content", containsString("3011,901,陈总,CEO,13800000000,chen@example.com,,,,false,,,true")));

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getAllValues().get(auditLogCaptor.getAllValues().size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("contact.exported", auditLog.getAction());
        Assertions.assertEquals("客户 901 导出联系人 1 条", auditLog.getDetail());
    }

    /**
     * 验证拥有联系人导出权限的普通业务角色也不能导出其他负责人客户的联系人。
     */
    @Test
    void shouldRejectNonPrivilegedRoleFromExportingOtherOwnerCustomerContacts() throws Exception {
        String token = tenantToken("contact_exporter");
        stubTenantRolePermissions("contact_exporter", "contact.export");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(902L, 1L, "他人客户", 20L, null, "李总"));
        when(contactMapper.selectList(any())).thenReturn(Arrays.asList(
                new Contact(3011L, 1L, 902L, "李总", "CEO", null, null, true)
        ));

        mockMvc.perform(get("/api/tenant/crm/customers/902/contacts/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("无权读取该 CRM 数据"));

        verify(contactMapper, never()).selectList(any());
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证导出客户联系人前必须先通过当前租户客户归属校验，客户不属于当前租户时不读取联系人。
     */
    @Test
    void shouldRejectExportingContactsForCustomerOutsideCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(null);

        mockMvc.perform(get("/api/tenant/crm/customers/902/contacts/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verify(contactMapper, never()).selectList(any());
    }

    /**
     * 验证联系人导入先校验客户属于当前租户，CSV 字段按当前登录态租户和路径客户编号落库并写入审计。
     */
    @Test
    void shouldImportCustomerContactsWithinCurrentTenantAndClearOtherPrimaryContacts() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        doAnswer(invocation -> {
            Contact contact = invocation.getArgument(0);
            ReflectionTestUtils.setField(contact, "id", 3100L);
            return 1;
        }).when(contactMapper).insert(any(Contact.class));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"customerId\":777,\"content\":\"name,title,phone,email,primary\\n张三,采购经理,13800000000,zhangsan@example.com,true\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.customerId").value(901))
                .andExpect(jsonPath("$.data.count").value(1));

        verify(contactMapper).update(org.mockito.ArgumentMatchers.isNull(), argThat(wrapper -> {
            String sqlSegment = wrapper.getSqlSegment();
            return sqlSegment.contains("tenant_id")
                    && sqlSegment.contains("customer_id")
                    && sqlSegment.contains("is_primary");
        }));
        org.mockito.ArgumentCaptor<Contact> contactCaptor = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).insert(contactCaptor.capture());
        Contact insertedContact = contactCaptor.getValue();
        Assertions.assertEquals(1L, insertedContact.getTenantId());
        Assertions.assertEquals(901L, insertedContact.getCustomerId());
        Assertions.assertEquals("张三", insertedContact.getName());
        Assertions.assertEquals(Boolean.TRUE, insertedContact.getPrimaryContact());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getAllValues().get(auditLogCaptor.getAllValues().size() - 1);
        Assertions.assertEquals("contact.imported", auditLog.getAction());
        Assertions.assertEquals("客户 901 导入联系人 1 条", auditLog.getDetail());
    }

    /**
     * 验证联系人导入 CSV 行校验失败时返回中文行号错误，且不会写入任何联系人。
     */
    @Test
    void shouldReturnChineseLineNumberErrorWhenImportingInvalidCustomerContactCsv() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"content\":\"name,title,phone,email,primary\\n,采购经理,13800000000,zhangsan@example.com,false\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("第 2 行联系人姓名不能为空"));

        verify(contactMapper, never()).insert(any(Contact.class));
    }

    /**
     * 验证导入主联系人遇到数据库唯一约束冲突时返回统一业务错误，而不是通用导入失败或底层 SQL。
     */
    @Test
    void shouldReturnBusinessErrorWhenImportingDuplicatePrimaryContact() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(901L, 1L, "真实客户", 1L, 301L, "陈总"));
        doThrow(new DuplicateKeyException("Duplicate entry '1-901' for key 'uk_tenant_primary_contact'; table crm_contact"))
                .when(contactMapper).insert(any(Contact.class));

        mockMvc.perform(post("/api/tenant/crm/customers/901/contacts/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"content\":\"name,title,phone,email,primary\\n王总,采购总监,13900000000,wang@example.com,true\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("当前客户已存在主要联系人，请刷新后重试"))
                .andExpect(jsonPath("$.message").value(not(containsString("联系人导入失败"))))
                .andExpect(jsonPath("$.message").value(not(containsString("uk_tenant_primary_contact"))))
                .andExpect(jsonPath("$.message").value(not(containsString("crm_contact"))));
    }

    /**
     * 验证租户可直接新增客户，租户编号来自登录态且客户容量由服务端套餐权益校验。
     */
    @Test
    void shouldCreateCustomerFromCurrentTenantAndPersistIt() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 20, 18L);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(702L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 902L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));

        mockMvc.perform(post("/api/tenant/crm/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"直增客户\",\"contactName\":\"李总\",\"ownerUserId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(902))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("直增客户"))
                .andExpect(jsonPath("$.data.contactName").value("李总"))
                .andExpect(jsonPath("$.data.ownerUserId").value(20))
                .andExpect(jsonPath("$.data.sourceLeadId").doesNotExist());

        org.mockito.ArgumentCaptor<Customer> customerCaptor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        Customer insertedCustomer = customerCaptor.getValue();
        Assertions.assertEquals(1L, insertedCustomer.getTenantId());
        Assertions.assertEquals("李总", insertedCustomer.getContactName());
    }

    /**
     * 验证客户新增成功后会写入审计日志，便于追踪客户池来源和负责人。
     */
    @Test
    void shouldWriteAuditLogAfterCreatingCustomer() throws Exception {
        String token = login("tenant-admin@example.com");
        stubCustomerCapacity(1L, 20, 18L);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(702L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 902L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));

        mockMvc.perform(post("/api/tenant/crm/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"直增客户\",\"contactName\":\"李总\",\"ownerUserId\":20}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("customer.created", auditLog.getAction());
        Assertions.assertEquals("新增客户 902，名称=直增客户，联系人=李总，负责人=20，优先级=normal", auditLog.getDetail());
    }

    /**
     * 验证租户可删除当前企业内的直接新增客户，删除范围必须由 JWT 租户限定。
     */
    @Test
    void shouldDeleteCustomerWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Customer customer = new Customer(902L, 1L, "直增客户", 20L, null, "李总");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(customerMapper.delete(any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(delete("/api/tenant/crm/customers/902")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.customerId").value(902))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.deleted").value(true));

        verify(customerMapper).delete(argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Customer>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
    }

    /**
     * 验证拒绝删除由线索转化来的客户，避免破坏线索到客户的来源追溯链路。
     */
    @Test
    void shouldRejectDeletingCustomerConvertedFromLead() throws Exception {
        String token = login("tenant-admin@example.com");
        Customer customer = new Customer(901L, 1L, "转化客户", 1L, 301L, "陈总");
        when(customerMapper.selectOne(any())).thenReturn(customer);

        mockMvc.perform(delete("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("来源线索客户不允许直接删除"));

        verify(customerMapper, never()).deleteById(org.mockito.ArgumentMatchers.any(java.io.Serializable.class));
    }

    /**
     * 验证客户删除成功后会写入审计日志，便于追踪客户池数据删除动作。
     */
    @Test
    void shouldWriteAuditLogAfterDeletingCustomer() throws Exception {
        String token = login("tenant-admin@example.com");
        Customer customer = new Customer(902L, 1L, "直增客户", 20L, null, "李总");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(customerMapper.delete(any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(delete("/api/tenant/crm/customers/902")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("customer.deleted", auditLog.getAction());
        Assertions.assertEquals("客户 902 已删除", auditLog.getDetail());
    }

    /**
     * 验证客户编辑会在当前租户边界内真实更新 crm_customer，并校验新负责人必须属于当前企业。
     */
    @Test
    void shouldUpdateCustomerWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        Customer customer = new Customer(901L, 1L, "旧客户", 1L, 301L, "旧联系人");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(702L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(customerMapper.update(any(Customer.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"name\":\"新客户\",\"contactName\":\"王总\",\"ownerUserId\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(901))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.name").value("新客户"))
                .andExpect(jsonPath("$.data.contactName").value("王总"))
                .andExpect(jsonPath("$.data.ownerUserId").value(20))
                .andExpect(jsonPath("$.data.sourceLeadId").value(301));

        org.mockito.ArgumentCaptor<Customer> customerCaptor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).update(customerCaptor.capture(), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Customer>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        Customer updatedCustomer = customerCaptor.getValue();
        Assertions.assertEquals(1L, updatedCustomer.getTenantId());
        Assertions.assertEquals("王总", updatedCustomer.getContactName());
    }

    /**
     * 验证客户编辑成功后会写入审计日志，便于追踪客户资料和负责人变更。
     */
    @Test
    void shouldWriteAuditLogAfterUpdatingCustomer() throws Exception {
        String token = login("tenant-admin@example.com");
        Customer customer = new Customer(901L, 1L, "旧客户", 1L, 301L, "旧联系人");
        when(customerMapper.selectOne(any())).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(702L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(customerMapper.update(any(Customer.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/customers/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"新客户\",\"contactName\":\"王总\",\"ownerUserId\":20}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("customer.updated", auditLog.getAction());
        Assertions.assertEquals("客户 901 更新为名称=新客户，联系人=王总，负责人=20，优先级=normal", auditLog.getDetail());
    }

    /**
     * 验证租户新增跟进任务时租户来自登录态，负责人必须属于当前企业。
     */
    @Test
    void shouldCreateFollowTaskWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(702L, 1L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "[REDACTED]"));
        doAnswer(invocation -> {
            FollowTask task = invocation.getArgument(0);
            ReflectionTestUtils.setField(task, "id", 801L);
            return 1;
        }).when(followTaskMapper).insert(any(FollowTask.class));

        mockMvc.perform(post("/api/tenant/crm/follow-tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":20,\"sourceType\":\"manual\",\"sourceId\":999,\"title\":\"联系采购负责人\",\"content\":\"确认预算\",\"dueAt\":\"2026-05-22T09:30:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(801))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.ownerUserId").value(20))
                .andExpect(jsonPath("$.data.sourceType").value("manual"))
                .andExpect(jsonPath("$.data.title").value("联系采购负责人"))
                .andExpect(jsonPath("$.data.status").value("pending"));

        org.mockito.ArgumentCaptor<FollowTask> taskCaptor = org.mockito.ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask insertedTask = taskCaptor.getValue();
        Assertions.assertEquals(1L, insertedTask.getTenantId());
        Assertions.assertEquals(20L, insertedTask.getOwnerUserId());
        Assertions.assertEquals("manual", insertedTask.getSourceType());
        Assertions.assertNull(insertedTask.getSourceId());
    }

    /**
     * 验证普通销售查询跟进任务时只能读取本人任务，前端伪造负责人筛选不会扩大范围。
     */
    @Test
    void shouldRestrictMemberFollowTasksToCurrentUserAndIgnoreForgedOwner() throws Exception {
        String token = tenantToken("member");
        FollowTask task = new FollowTask(801L, 1L, 10L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().plusHours(2));
        when(followTaskMapper.selectList(any())).thenReturn(Arrays.asList(task));

        mockMvc.perform(get("/api/tenant/crm/follow-tasks")
                        .header("Authorization", "Bearer " + token)
                        .param("scope", "today")
                        .param("ownerUserId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(801))
                .andExpect(jsonPath("$.data[0].ownerUserId").value(10))
                .andExpect(jsonPath("$.data[0].overdue").value(false));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).selectList(queryCaptor.capture());
        QueryWrapper<FollowTask> queryWrapper = queryCaptor.getValue();
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("tenant_id"));
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("owner_user_id"));
    }

    /**
     * 验证普通销售读取统一行动队列时只能看到本人当前租户的站内待处理活动。
     */
    @Test
    void shouldRestrictMemberActivityActionQueueToCurrentTenantAndOwner() throws Exception {
        String token = tenantToken("member");
        when(crmActivityMapper.selectList(any())).thenReturn(Arrays.asList(
                activity(901L, 1L, 10L, "pending", LocalDateTime.now().minusDays(1), null),
                activity(902L, 1L, 10L, "pending", LocalDateTime.now().plusHours(2), null),
                activity(903L, 1L, 20L, "pending", LocalDateTime.now().plusHours(2), null),
                activity(904L, 2L, 10L, "pending", LocalDateTime.now().plusHours(2), null)
        ));

        mockMvc.perform(get("/api/tenant/crm/activities/action-queue")
                        .header("Authorization", "Bearer " + token)
                        .param("tenantId", "999")
                        .param("ownerUserId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.overdueActions[0].id").value(901))
                .andExpect(jsonPath("$.data.todayActions[0].id").value(902))
                .andExpect(jsonPath("$.data.totalPendingCount").value(2));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(crmActivityMapper).selectList(queryCaptor.capture());
        QueryWrapper<CrmActivity> queryWrapper = queryCaptor.getValue();
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("tenant_id"));
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("owner_user_id"));
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("activity_status"));
    }

    /**
     * 验证站内日历接口忽略前端伪造租户，并按当前角色负责人范围和日期窗口返回活动。
     */
    @Test
    void shouldRestrictMemberActivityCalendarToDateWindowAndOwnerScope() throws Exception {
        String token = tenantToken("member");
        when(crmActivityMapper.selectList(any())).thenReturn(Arrays.asList(
                activity(901L, 1L, 10L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null),
                activity(902L, 1L, 10L, "completed", null, LocalDateTime.of(2026, 6, 11, 15, 0)),
                activity(903L, 1L, 10L, "pending", LocalDateTime.of(2026, 6, 20, 9, 0), null),
                activity(904L, 1L, 20L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null),
                activity(905L, 2L, 10L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null)
        ));

        mockMvc.perform(get("/api/tenant/crm/activities/calendar")
                        .header("Authorization", "Bearer " + token)
                        .param("tenantId", "999")
                        .param("ownerUserId", "20")
                        .param("startDate", "2026-06-09")
                        .param("endDate", "2026-06-16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(901))
                .andExpect(jsonPath("$.data[0].primaryObjectType").value("customer"))
                .andExpect(jsonPath("$.data[1].id").value(902));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(crmActivityMapper).selectList(queryCaptor.capture());
        QueryWrapper<CrmActivity> queryWrapper = queryCaptor.getValue();
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("tenant_id"));
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("owner_user_id"));
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("due_at"));
        Assertions.assertTrue(queryWrapper.getSqlSegment().contains("occurred_at"));
    }

    /**
     * 验证活动模板列表只要求登录态，并返回站内预置模板。
     */
    @Test
    void shouldListBuiltInActivityTemplatesForTenantUser() throws Exception {
        String token = tenantToken("member");

        mockMvc.perform(get("/api/tenant/crm/activities/templates")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].code").value("common_follow_up"))
                .andExpect(jsonPath("$.data[4].code").value("renewal_reminder"));
    }

    /**
     * 验证按活动模板创建待办时，租户来自登录态且关联对象必须在当前租户内可读。
     */
    @Test
    void shouldCreateActivityFromTemplateWithinCurrentTenant() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(501L, 1L,
                "未来科技", 20L, null, "陈总"));

        mockMvc.perform(post("/api/tenant/crm/activities/templates/meeting/create")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":20,\"objectType\":\"customer\",\"objectId\":501,\"dueAt\":\"2026-06-10T09:30:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(99001))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.ownerUserId").value(20))
                .andExpect(jsonPath("$.data.templateCode").value("meeting"))
                .andExpect(jsonPath("$.data.primaryObjectType").value("customer"));

        org.mockito.ArgumentCaptor<CrmActivity> activityCaptor = org.mockito.ArgumentCaptor.forClass(CrmActivity.class);
        verify(crmActivityMapper).insert(activityCaptor.capture());
        Assertions.assertEquals(1L, activityCaptor.getValue().getTenantId());
        Assertions.assertEquals("meeting", activityCaptor.getValue().getActivityType());
        Assertions.assertEquals(501L, activityCaptor.getValue().getCustomerId());
    }

    /**
     * 验证模板重复任务生成时使用服务端幂等键，同一周期已有活动则跳过。
     */
    @Test
    void shouldGenerateActivityTemplateRepeatTasksAndSkipDuplicates() throws Exception {
        String token = login("tenant-admin@example.com");
        when(customerMapper.selectOne(any())).thenReturn(new Customer(501L, 1L,
                "未来科技", 20L, null, "陈总"));
        CrmActivity existing = new CrmActivity(800L, 1L, "quote_confirmation", null,
                "确认报价", "确认报价有效期", null, "customer", 501L,
                501L, null, null, 20L, 1L, null,
                LocalDateTime.of(2026, 6, 9, 9, 30), "pending", "normal",
                "activity_template_repeat", null,
                "activity_template_repeat:quote_confirmation:customer:501:20:weekly:2026-W24", 1L, 1L);
        when(crmActivityMapper.selectOne(any())).thenReturn(existing, null);

        mockMvc.perform(post("/api/tenant/crm/activities/templates/quote_confirmation/repeat-generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"ownerUserId\":20,\"objectType\":\"customer\",\"objectId\":501,\"repeatType\":\"weekly\",\"startDate\":\"2026-06-09\",\"occurrences\":2,\"dueTime\":\"09:30\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.createdCount").value(1))
                .andExpect(jsonPath("$.data.skippedCount").value(1));

        verify(crmActivityMapper).insert(any(CrmActivity.class));
    }

    /**
     * 验证完成跟进任务只能在当前租户和当前数据权限范围内更新，并写入审计日志。
     */
    @Test
    void shouldCompleteFollowTaskWithinCurrentTenantAndWriteAuditLog() throws Exception {
        String token = tenantToken("member");
        FollowTask task = new FollowTask(801L, 1L, 10L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().minusHours(1));
        when(followTaskMapper.selectOne(any())).thenReturn(task);
        when(followTaskMapper.update(any(FollowTask.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/follow-tasks/801/complete")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"status\":\"pending\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(801))
                .andExpect(jsonPath("$.data.status").value("completed"))
                .andExpect(jsonPath("$.data.completedAt").exists());

        verify(followTaskMapper).update(any(FollowTask.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<FollowTask>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(10L, auditLog.getActorUserId());
        Assertions.assertEquals("follow_task.completed", auditLog.getAction());
    }

    /**
     * 验证租户跟进任务延期时只更新当前租户权限范围内的任务，并记录审计。
     */
    @Test
    void shouldPostponeFollowTaskWithinCurrentTenantAndWriteAuditLog() throws Exception {
        String token = tenantToken("member");
        FollowTask task = new FollowTask(801L, 1L, 10L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().minusHours(1));
        when(followTaskMapper.selectOne(any())).thenReturn(task);
        when(followTaskMapper.update(any(FollowTask.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/follow-tasks/801/postpone")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"dueAt\":\"2026-06-23T10:00:00\",\"tenantId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(801))
                .andExpect(jsonPath("$.data.status").value("pending"))
                .andExpect(jsonPath("$.data.overdue").value(false));

        org.mockito.ArgumentCaptor<FollowTask> taskCaptor = org.mockito.ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).update(taskCaptor.capture(), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<FollowTask>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        Assertions.assertEquals(LocalDateTime.parse("2026-06-23T10:00:00"), taskCaptor.getValue().getDueAt());
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        Assertions.assertEquals("follow_task.postponed", logs.get(logs.size() - 1).getAction());
    }

    /**
     * 验证租户跟进任务可关闭后重开，状态流转不接受前端伪造租户。
     */
    @Test
    void shouldCloseAndReopenFollowTaskWithinCurrentTenant() throws Exception {
        String token = tenantToken("member");
        FollowTask task = new FollowTask(801L, 1L, 10L, "manual", null,
                "今日联系客户", "确认需求", LocalDateTime.now().plusHours(2));
        when(followTaskMapper.selectOne(any())).thenReturn(task);
        when(followTaskMapper.update(any(FollowTask.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/follow-tasks/801/close")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("closed"));

        mockMvc.perform(patch("/api/tenant/crm/follow-tasks/801/reopen")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("pending"))
                .andExpect(jsonPath("$.data.completedAt").doesNotExist());

        verify(followTaskMapper, atLeast(2)).update(any(FollowTask.class), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<FollowTask>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeast(2)).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        Assertions.assertEquals("follow_task.closed", logs.get(logs.size() - 2).getAction());
        Assertions.assertEquals("follow_task.reopened", logs.get(logs.size() - 1).getAction());
    }

    /**
     * 验证商机高级筛选会绑定当前租户、负责人权限、金额区间和预计成交日期范围。
     */
    @Test
    void shouldFilterOpportunitiesByAdvancedCriteriaAndIgnoreForgedOwnerForMember() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                1200000, "proposal", LocalDate.parse("2026-06-20"), LocalDateTime.parse("2026-05-23T10:00:00"));
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList(opportunity));

        mockMvc.perform(get("/api/tenant/crm/opportunities")
                        .header("Authorization", "Bearer " + token)
                        .param("stage", "proposal")
                        .param("status", "open")
                        .param("ownerUserId", "20")
                        .param("minAmountCent", "1000000")
                        .param("maxAmountCent", "2000000")
                        .param("expectedCloseStart", "2026-06-01")
                        .param("expectedCloseEnd", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].id").value(901))
                .andExpect(jsonPath("$.data[0].ownerUserId").value(10));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        Assertions.assertTrue(sqlSegment.contains("tenant_id"));
        Assertions.assertTrue(sqlSegment.contains("owner_user_id"));
        Assertions.assertTrue(sqlSegment.contains("amount_cent"));
        Assertions.assertTrue(sqlSegment.contains("expected_close_date"));
    }

    /**
     * 验证商机看板接口和列表接口使用同一服务端数据范围，普通成员伪造负责人不能扩大全量看板。
     */
    @Test
    void shouldReturnOpportunityKanbanWithinMemberScopeAndIgnoreForgedOwner() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity ownOpportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                1200000, "proposal", LocalDate.parse("2026-06-20"), LocalDateTime.parse("2026-05-23T10:00:00"));
        Opportunity otherOwnerOpportunity = new Opportunity(902L, 1L, 702L, "其他负责人商机", 20L,
                1600000, "proposal", LocalDate.parse("2026-06-21"), LocalDateTime.parse("2026-05-24T10:00:00"));
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList(ownOpportunity, otherOwnerOpportunity));

        mockMvc.perform(get("/api/tenant/crm/opportunities/kanban")
                        .header("Authorization", "Bearer " + token)
                        .param("stage", "proposal")
                        .param("status", "open")
                        .param("ownerUserId", "20")
                        .param("minAmountCent", "1000000")
                        .param("maxAmountCent", "2000000")
                        .param("expectedCloseStart", "2026-06-01")
                        .param("expectedCloseEnd", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.pipelines[0].stages[0].cards[0].id").value("901"))
                .andExpect(jsonPath("$.data.pipelines[0].stages[0].cards[0].ownerUserId").value("10"))
                .andExpect(jsonPath("$.data.pipelines[0].stages[0].cards[0].stalledDays").value("0"));

        org.mockito.ArgumentCaptor<QueryWrapper> queryCaptor = org.mockito.ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        Assertions.assertTrue(sqlSegment.contains("tenant_id"));
        Assertions.assertTrue(sqlSegment.contains("owner_user_id"));
        Assertions.assertTrue(sqlSegment.contains("amount_cent"));
        Assertions.assertTrue(sqlSegment.contains("expected_close_date"));
    }

    /**
     * 验证批量阶段推进接口同样执行销售流程准入，伪造负责人或管道不能绕过目标阶段必填字段。
     */
    @Test
    void shouldRejectBulkOpportunityStageWhenRequiredFieldsMissingAndIgnoreForgedScope() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                1200000, "proposal", null, LocalDateTime.parse("2026-06-10T09:00:00"));
        when(opportunityMapper.selectList(any())).thenReturn(Arrays.asList(opportunity));
        when(salesStageMapper.selectList(any())).thenReturn(Arrays.asList(
                new SalesStage(null, 1L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 1L, "default", "contract", "合同确认", "open", 80, 21, "expectedCloseDate", 30, "active")
        ));

        mockMvc.perform(patch("/api/tenant/crm/opportunities/bulk/stage")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"ownerUserId\":20,\"pipelineCode\":\"forged\",\"opportunityIds\":[901],\"stage\":\"contract\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.successCount").value(0))
                .andExpect(jsonPath("$.data.failureCount").value(1))
                .andExpect(jsonPath("$.data.failures[0].reason").value("推进到该阶段必须填写预计成交日"));

        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
    }

    /**
     * 验证编辑商机只能修改当前租户权限范围内的基础销售字段，并写入租户审计。
     */
    @Test
    void shouldUpdateOpportunityBasicInfoWithinCurrentTenantAndWriteAuditLog() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "旧商机", 10L,
                800000, "qualified", LocalDate.parse("2026-06-10"), LocalDateTime.parse("2026-05-22T09:00:00"));
        when(opportunityMapper.selectOne(any())).thenReturn(opportunity);
        when(opportunityMapper.update(any(Opportunity.class), any(QueryWrapper.class))).thenReturn(1);

        mockMvc.perform(patch("/api/tenant/crm/opportunities/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"customerId\":999,\"ownerUserId\":20,\"name\":\"年度采购二期\",\"amountCent\":1500000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-24T15:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(901))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.customerId").value(701))
                .andExpect(jsonPath("$.data.ownerUserId").value(10))
                .andExpect(jsonPath("$.data.name").value("年度采购二期"))
                .andExpect(jsonPath("$.data.amountCent").value(1500000))
                .andExpect(jsonPath("$.data.stage").value("proposal"))
                .andExpect(jsonPath("$.data.status").value("open"));

        org.mockito.ArgumentCaptor<Opportunity> opportunityCaptor = org.mockito.ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).update(opportunityCaptor.capture(), argThat(wrapper -> {
            String sqlSegment = ((QueryWrapper<Opportunity>) wrapper).getSqlSegment();
            return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
        }));
        Opportunity updatedOpportunity = opportunityCaptor.getValue();
        Assertions.assertEquals(1L, updatedOpportunity.getTenantId());
        Assertions.assertEquals(701L, updatedOpportunity.getCustomerId());
        Assertions.assertEquals(10L, updatedOpportunity.getOwnerUserId());
        Assertions.assertEquals("年度采购二期", updatedOpportunity.getName());
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        Assertions.assertEquals("opportunity.updated", logs.get(logs.size() - 1).getAction());
    }

    /**
     * 验证商机创建时的下次跟进时间会沉淀为当前租户内的待办任务，租户和负责人都继承已校验商机。
     */
    @Test
    void shouldCreateOpportunityFollowTaskFromNextFollowAt() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectOne(any())).thenReturn(new Customer(701L, 1L, "年度客户", 10L, null, "李总"));
        when(tenantMemberMapper.selectOne(any())).thenReturn(new TenantMember(702L, 1L, 10L, "member"));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "销售A", "sales-a@example.com", "[REDACTED]"));
        doAnswer(invocation -> {
            Opportunity opportunity = invocation.getArgument(0);
            ReflectionTestUtils.setField(opportunity, "id", 901L);
            return 1;
        }).when(opportunityMapper).insert(any(Opportunity.class));

        mockMvc.perform(post("/api/tenant/crm/opportunities")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"customerId\":701,\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-24T15:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        org.mockito.ArgumentCaptor<FollowTask> taskCaptor = org.mockito.ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        Assertions.assertEquals(1L, task.getTenantId());
        Assertions.assertEquals(10L, task.getOwnerUserId());
        Assertions.assertEquals("opportunity", task.getSourceType());
        Assertions.assertEquals(901L, task.getSourceId());
        Assertions.assertEquals(LocalDateTime.parse("2026-05-24T15:00:00"), task.getDueAt());
        Assertions.assertEquals("pending", task.getStatus());
    }

    /**
     * 验证商机改期时会同步当前待完成任务，不让工作台继续展示旧截止时间。
     */
    @Test
    void shouldReschedulePendingOpportunityFollowTaskWhenOpportunityChanges() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                880000, "proposal", LocalDate.parse("2026-06-30"), LocalDateTime.parse("2026-05-24T15:00:00"));
        FollowTask task = new FollowTask(801L, 1L, 10L, "opportunity", 901L,
                "跟进商机：年度采购", "商机下次跟进时间自动生成", LocalDateTime.parse("2026-05-24T15:00:00"));
        when(opportunityMapper.selectOne(any())).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any())).thenReturn(task);

        mockMvc.perform(patch("/api/tenant/crm/opportunities/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-26T10:30:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(followTaskMapper).update(org.mockito.ArgumentMatchers.argThat(updated ->
                Long.valueOf(801L).equals(updated.getId())
                        && LocalDateTime.parse("2026-05-26T10:30:00").equals(updated.getDueAt())
                        && "pending".equals(updated.getStatus())),
                argThat(wrapper -> {
                    String sqlSegment = ((QueryWrapper<FollowTask>) wrapper).getSqlSegment();
                    return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
                }));
    }

    /**
     * 验证商机已有完成历史时，新的跟进计划补建待办而不是改写已完成任务。
     */
    @Test
    void shouldCreateNewOpportunityFollowTaskWhenOnlyCompletedHistoryExists() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                880000, "proposal", LocalDate.parse("2026-06-30"), LocalDateTime.parse("2026-05-24T15:00:00"));
        when(opportunityMapper.selectOne(any())).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any())).thenReturn(null);

        mockMvc.perform(patch("/api/tenant/crm/opportunities/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-27T09:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(followTaskMapper).insert(org.mockito.ArgumentMatchers.argThat(created ->
                "opportunity".equals(created.getSourceType())
                        && Long.valueOf(901L).equals(created.getSourceId())
                        && LocalDateTime.parse("2026-05-27T09:00:00").equals(created.getDueAt())));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
    }

    /**
     * 验证商机清空下次跟进时间后关闭当前待办，避免无效任务继续进入逾期列表。
     */
    @Test
    void shouldClosePendingOpportunityFollowTaskWhenNextFollowAtCleared() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                880000, "proposal", LocalDate.parse("2026-06-30"), LocalDateTime.parse("2026-05-24T15:00:00"));
        FollowTask task = new FollowTask(801L, 1L, 10L, "opportunity", 901L,
                "跟进商机：年度采购", "商机下次跟进时间自动生成", LocalDateTime.parse("2026-05-24T15:00:00"));
        when(opportunityMapper.selectOne(any())).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any())).thenReturn(task);

        mockMvc.perform(patch("/api/tenant/crm/opportunities/901")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(followTaskMapper).update(org.mockito.ArgumentMatchers.argThat(updated ->
                        Long.valueOf(801L).equals(updated.getId()) && "closed".equals(updated.getStatus())),
                argThat(wrapper -> {
                    String sqlSegment = ((QueryWrapper<FollowTask>) wrapper).getSqlSegment();
                    return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
                }));
    }

    /**
     * 验证商机赢单后关闭当前待办，销售工作台不再提示继续推进已成交商机。
     */
    @Test
    void shouldClosePendingOpportunityFollowTaskWhenOpportunityWon() throws Exception {
        String token = tenantToken("member");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "basic", "payment"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        Opportunity opportunity = new Opportunity(901L, 1L, 701L, "年度采购", 10L,
                880000, "proposal", LocalDate.parse("2026-06-30"), LocalDateTime.parse("2026-05-24T15:00:00"));
        FollowTask task = new FollowTask(801L, 1L, 10L, "opportunity", 901L,
                "跟进商机：年度采购", "商机下次跟进时间自动生成", LocalDateTime.parse("2026-05-24T15:00:00"));
        when(opportunityMapper.selectOne(any())).thenReturn(opportunity);
        when(followTaskMapper.selectOne(any())).thenReturn(task);

        mockMvc.perform(patch("/api/tenant/crm/opportunities/901/stage")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"stage\":\"won\",\"closeReason\":\"预算已确认\",\"closeCompetitor\":\"竞品A\","
                                + "\"closeReview\":\"赢在交付周期和权限模型\",\"closeNextStep\":\"生成合同并安排启动会\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(followTaskMapper).update(org.mockito.ArgumentMatchers.argThat(updated ->
                        Long.valueOf(801L).equals(updated.getId()) && "closed".equals(updated.getStatus())),
                argThat(wrapper -> {
                    String sqlSegment = ((QueryWrapper<FollowTask>) wrapper).getSqlSegment();
                    return sqlSegment.contains("tenant_id") && sqlSegment.contains("id");
                }));
    }

    /**
     * 验证租户创建套餐订单时会按 JWT 租户落库，并使用服务端套餐金额而不是前端传价。
     */
    @Test
    void shouldCreateBillingOrderFromCurrentTenantAndPersistIt() throws Exception {
        String token = login("tenant-admin@example.com");
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        doAnswer(invocation -> 1).when(orderMapper).insert(any(Order.class));

        mockMvc.perform(post("/api/tenant/billing/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"tenantId\":999,\"planCode\":\"basic\",\"channel\":\"wechat\",\"amountCent\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.planCode").value("basic"))
                .andExpect(jsonPath("$.data.channel").value("wechat"))
                .andExpect(jsonPath("$.data.amountCent").value(9900))
                .andExpect(jsonPath("$.data.orderType").value("purchase"))
                .andExpect(jsonPath("$.data.status").value("pending"))
                .andExpect(jsonPath("$.data.orderNo", not(blankOrNullString())));

        org.mockito.ArgumentCaptor<Order> orderCaptor = org.mockito.ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(orderCaptor.capture());
        Assertions.assertEquals("purchase", reflectedOrderType(orderCaptor.getValue()));
    }

    /**
     * 验证租户创建续费订单时由服务端当前订阅决定套餐，避免前端伪造 planCode 降级续费金额。
     */
    @Test
    void shouldCreateRenewalOrderFromCurrentSubscriptionPlan() throws Exception {
        String token = login("tenant-admin@example.com");
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "professional", "payment"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));
        doAnswer(invocation -> 1).when(orderMapper).insert(any(Order.class));

        mockMvc.perform(post("/api/tenant/billing/renewal-orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"planCode\":\"free\",\"channel\":\"wechat\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.planCode").value("professional"))
                .andExpect(jsonPath("$.data.channel").value("wechat"))
                .andExpect(jsonPath("$.data.amountCent").value(29900))
                .andExpect(jsonPath("$.data.orderType").value("renewal"))
                .andExpect(jsonPath("$.data.status").value("pending"))
                .andExpect(jsonPath("$.data.renewal").value(true))
                .andExpect(jsonPath("$.data.paymentExpiresAt", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.paymentMock.paymentNo", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.paymentMock.realCharge").value(false))
                .andExpect(jsonPath("$.data.renewalPreview.renewDays").value(30))
                .andExpect(jsonPath("$.data.callbackSignature").doesNotExist())
                .andExpect(jsonPath("$.data.paymentSecret").doesNotExist());

        org.mockito.ArgumentCaptor<Order> orderCaptor = org.mockito.ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(orderCaptor.capture());
        Order insertedOrder = orderCaptor.getValue();
        Assertions.assertEquals(1L, insertedOrder.getTenantId());
        Assertions.assertEquals("professional", insertedOrder.getPlanCode());
        Assertions.assertEquals(29900, insertedOrder.getAmountCent());
        Assertions.assertEquals("renewal", reflectedOrderType(insertedOrder));
    }

    /**
     * 验证租户只能读取当前企业的账单订单详情，并拿到 mock 支付页所需字段。
     */
    @Test
    void shouldAllowTenantUserToViewOwnBillingOrderDetail() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(501L, 1L, "SO-RENEW-DETAIL", "professional", "renewal", "wechat", 29900);
        when(orderMapper.selectOne(any())).thenReturn(order);
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, 1L, "professional", "payment"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900, 100, 5000, true, true));

        mockMvc.perform(get("/api/tenant/billing/orders/SO-RENEW-DETAIL")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.orderNo").value("SO-RENEW-DETAIL"))
                .andExpect(jsonPath("$.data.orderType").value("renewal"))
                .andExpect(jsonPath("$.data.status").value("pending"))
                .andExpect(jsonPath("$.data.paymentMock.realCharge").value(false))
                .andExpect(jsonPath("$.data.renewalPreview.expectedExpiresAt", not(blankOrNullString())))
                .andExpect(jsonPath("$.data.callbackSignature").doesNotExist())
                .andExpect(jsonPath("$.data.paymentSecret").doesNotExist());
    }

    /**
     * 验证租户模拟支付成功后会更新订单状态，并激活对应套餐订阅。
     */
    @Test
    void shouldMarkBillingOrderPaidAndActivateSubscription() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(501L, 1L, "SO-REAL-001", "professional", "wechat", 29900);
        when(orderMapper.selectOne(any())).thenReturn(order);
        when(subscriptionMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> 1).when(orderMapper).updateById(any(Order.class));
        doAnswer(invocation -> 1).when(subscriptionMapper).insert(any(Subscription.class));

        mockMvc.perform(post("/api/tenant/billing/orders/SO-REAL-001/pay-success")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"providerTradeNo\":\"wx-test-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderNo").value("SO-REAL-001"))
                .andExpect(jsonPath("$.data.status").value("paid"))
                .andExpect(jsonPath("$.data.providerTradeNo").value("wx-test-001"))
                .andExpect(jsonPath("$.data.subscription.planCode").value("professional"))
                .andExpect(jsonPath("$.data.subscription.status").value("active"));

        verify(orderMapper).updateById(any(Order.class));
        verify(subscriptionMapper).insert(any(Subscription.class));
    }

    /**
     * 验证租户模拟支付成功后会写入支付成功审计日志，便于平台追踪订单到账与订阅开通链路。
     */
    @Test
    void shouldWriteAuditLogAfterMarkingBillingOrderPaid() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(501L, 1L, "SO-REAL-001", "professional", "wechat", 29900);
        when(orderMapper.selectOne(any())).thenReturn(order);
        when(subscriptionMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> 1).when(orderMapper).updateById(any(Order.class));
        doAnswer(invocation -> 1).when(subscriptionMapper).insert(any(Subscription.class));

        mockMvc.perform(post("/api/tenant/billing/orders/SO-REAL-001/pay-success")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"providerTradeNo\":\"wx-test-001\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("payment.succeeded", auditLog.getAction());
        Assertions.assertEquals("订单 SO-REAL-001 支付成功，开通套餐 professional", auditLog.getDetail());
    }

    /**
     * 验证租户模拟支付失败后会更新订单状态，并返回失败原因摘要。
     */
    @Test
    void shouldMarkBillingOrderFailed() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(503L, 1L, "SO-FAIL-001", "basic", "wechat", 9900);
        when(orderMapper.selectOne(any())).thenReturn(order);
        doAnswer(invocation -> 1).when(orderMapper).updateById(any(Order.class));

        mockMvc.perform(post("/api/tenant/billing/orders/SO-FAIL-001/pay-failed")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"providerTradeNo\":\"wx-fail-001\",\"reason\":\"余额不足\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderNo").value("SO-FAIL-001"))
                .andExpect(jsonPath("$.data.status").value("failed"))
                .andExpect(jsonPath("$.data.providerTradeNo").value("wx-fail-001"))
                .andExpect(jsonPath("$.data.failureReason").value("余额不足"));

        verify(orderMapper).updateById(any(Order.class));
    }

    /**
     * 验证租户模拟支付失败后会写入失败支付审计日志，便于平台追踪异常订单。
     */
    @Test
    void shouldWriteAuditLogAfterMarkingBillingOrderFailed() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(503L, 1L, "SO-FAIL-001", "basic", "wechat", 9900);
        when(orderMapper.selectOne(any())).thenReturn(order);
        doAnswer(invocation -> 1).when(orderMapper).updateById(any(Order.class));

        mockMvc.perform(post("/api/tenant/billing/orders/SO-FAIL-001/pay-failed")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"providerTradeNo\":\"wx-fail-001\",\"reason\":\"余额不足\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeastOnce()).insert(auditLogCaptor.capture());
        List<AuditLog> logs = auditLogCaptor.getAllValues();
        AuditLog auditLog = logs.get(logs.size() - 1);
        Assertions.assertEquals(1L, auditLog.getTenantId());
        Assertions.assertEquals(1L, auditLog.getActorUserId());
        Assertions.assertEquals("payment.failed", auditLog.getAction());
        Assertions.assertEquals("订单 SO-FAIL-001 支付失败，原因=余额不足", auditLog.getDetail());
    }

    /**
     * 验证已支付订单后续收到失败回调时保持 paid 主状态，但会写入被拒绝的回调记录留痕。
     */
    @Test
    void shouldPreservePaidOrderWhenFailureCallbackArrivesLater() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(504L, 1L, "SO-PAID-FAIL", "professional", "wechat", 29900);
        order.markPaid("wx-paid-004");
        when(orderMapper.selectOne(any())).thenReturn(order);

        mockMvc.perform(post("/api/tenant/billing/orders/SO-PAID-FAIL/pay-failed")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"providerTradeNo\":\"wx-fail-late\",\"reason\":\"支付超时\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("paid"))
                .andExpect(jsonPath("$.data.providerTradeNo").value("wx-paid-004"))
                .andExpect(jsonPath("$.data.handledResult").value("rejected_paid_terminal"));

        verify(orderMapper, never()).updateById(any(Order.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
        org.mockito.ArgumentCaptor<PaymentCallbackRecord> callbackCaptor = org.mockito.ArgumentCaptor.forClass(PaymentCallbackRecord.class);
        verify(paymentCallbackRecordMapper).insert(callbackCaptor.capture());
        PaymentCallbackRecord callbackRecord = callbackCaptor.getValue();
        Assertions.assertEquals("failed", callbackRecord.getCallbackStatus());
        Assertions.assertEquals("rejected_paid_terminal", callbackRecord.getHandledResult());
    }

    /**
     * 验证重复支付成功回调具备幂等性，已支付订单不会重复更新订单或订阅。
     */
    @Test
    void shouldIgnoreDuplicatePaidOrderCallback() throws Exception {
        String token = login("tenant-admin@example.com");
        Order order = new Order(502L, 1L, "SO-PAID-001", "professional", "wechat", 29900);
        order.markPaid("wx-paid-001");
        Subscription subscription = new Subscription(601L, 1L, "professional", "payment");
        when(orderMapper.selectOne(any())).thenReturn(order);
        when(subscriptionMapper.selectOne(any())).thenReturn(subscription);

        mockMvc.perform(post("/api/tenant/billing/orders/SO-PAID-001/pay-success")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("{\"providerTradeNo\":\"wx-duplicate-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderNo").value("SO-PAID-001"))
                .andExpect(jsonPath("$.data.status").value("paid"))
                .andExpect(jsonPath("$.data.providerTradeNo").value("wx-paid-001"))
                .andExpect(jsonPath("$.data.subscription.planCode").value("professional"))
                .andExpect(jsonPath("$.data.subscription.status").value("active"));

        verify(orderMapper, never()).updateById(any(Order.class));
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
        verify(subscriptionMapper, never()).updateById(any(Subscription.class));
    }

    private String login(String email) throws Exception {
        boolean platform = email.startsWith("platform-");
        Long userId = platform ? 2L : 1L;
        Long tenantId = platform ? null : 1L;
        String userType = platform ? "platform" : "tenant";
        String roleCode = platform ? "platform_admin" : "owner";
        return jwtTokenService.createToken(new LoginUser(userId, tenantId, email, userType, roleCode));
    }

    /**
     * 先发起密码找回并提取一次性令牌，用于确认重置接口的端到端安全测试。
     */
    private String passwordResetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/password/forgot")
                        .header("X-Test-Expose-Reset-Token", "true")
                        .contentType("application/json")
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resetToken").isNotEmpty())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.resetToken");
    }

    /**
     * 准备套餐容量相关 Mapper 返回值，让 CRM 写入测试只关注权益校验结果。
     */
    /**
     * 构造指定租户角色的测试 Token，用于验证服务端权限断言不依赖前端菜单隐藏。
     */
    private String tenantToken(String roleCode) {
        return jwtTokenService.createToken(new LoginUser(10L, 1L, "tenant-member@example.com", "tenant", roleCode));
    }

    /**
     * 构造统一活动安全测试实体，用于验证接口层不会信任前端提交的租户和负责人范围。
     */
    private CrmActivity activity(Long id, Long tenantId, Long ownerUserId, String status,
                                 LocalDateTime dueAt, LocalDateTime occurredAt) {
        CrmActivity activity = new CrmActivity();
        ReflectionTestUtils.setField(activity, "id", id);
        ReflectionTestUtils.setField(activity, "tenantId", tenantId);
        ReflectionTestUtils.setField(activity, "activityType", "follow_task");
        ReflectionTestUtils.setField(activity, "title", "跟进客户");
        ReflectionTestUtils.setField(activity, "content", "确认需求");
        ReflectionTestUtils.setField(activity, "primaryObjectType", "customer");
        ReflectionTestUtils.setField(activity, "primaryObjectId", 501L);
        ReflectionTestUtils.setField(activity, "customerId", 501L);
        ReflectionTestUtils.setField(activity, "ownerUserId", ownerUserId);
        ReflectionTestUtils.setField(activity, "actorUserId", ownerUserId);
        ReflectionTestUtils.setField(activity, "dueAt", dueAt);
        ReflectionTestUtils.setField(activity, "occurredAt", occurredAt);
        ReflectionTestUtils.setField(activity, "activityStatus", status);
        ReflectionTestUtils.setField(activity, "priority", "normal");
        ReflectionTestUtils.setField(activity, "sourceObjectType", "follow_task");
        ReflectionTestUtils.setField(activity, "sourceObjectId", id);
        ReflectionTestUtils.setField(activity, "sourceEventKey", "follow_task:" + id);
        ReflectionTestUtils.setField(activity, "createdByUserId", ownerUserId);
        ReflectionTestUtils.setField(activity, "createdAt", LocalDateTime.now().minusDays(1));
        ReflectionTestUtils.setField(activity, "updatedAt", LocalDateTime.now().minusDays(1));
        return activity;
    }

    /**
     * 为 JWT 会话版本校验提供默认账号桩，避免 MockMvc 安全测试只签发 Token 却无法加载当前账号版本。
     */
    private UserAccount defaultTokenUserById(Object id) {
        Long userId = id instanceof Number ? ((Number) id).longValue() : null;
        if (Long.valueOf(2L).equals(userId)) {
            UserAccount platformAdmin = new UserAccount(2L, "平台管理员", "platform-admin@example.com", "[REDACTED]");
            platformAdmin.changeIdentity("platform", "platform_admin");
            return platformAdmin;
        }
        if (Long.valueOf(10L).equals(userId)) {
            return new UserAccount(10L, "租户成员", "tenant-member@example.com", "[REDACTED]");
        }
        if (Long.valueOf(1L).equals(userId)) {
            return new UserAccount(1L, "租户管理员", "tenant-admin@example.com", "[REDACTED]");
        }
        return null;
    }

    /**
     * 通过反射读取订单类型，让 RED 阶段能明确暴露模型尚未持久化 orderType 字段。
     */
    private String reflectedOrderType(Order order) {
        try {
            java.lang.reflect.Field field = Order.class.getDeclaredField("orderType");
            field.setAccessible(true);
            Object value = field.get(order);
            return value == null ? null : String.valueOf(value);
        } catch (NoSuchFieldException ex) {
            return "[missing]";
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("无法读取订单类型", ex);
        }
    }

    /**
     * 通过反射读取登录地区，让 RED 阶段能明确暴露模型尚未持久化 loginRegion 字段。
     */
    private String reflectedLoginRegion(LoginLog loginLog) {
        try {
            java.lang.reflect.Field field = LoginLog.class.getDeclaredField("loginRegion");
            field.setAccessible(true);
            Object value = field.get(loginLog);
            return value == null ? null : String.valueOf(value);
        } catch (NoSuchFieldException ex) {
            return "[missing]";
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("无法读取登录地区", ex);
        }
    }

    /**
     * 构造真实 RBAC 表返回值，用于验证按钮级权限直接驱动后端强拦截。
     */
    private void stubTenantRolePermissions(String roleCode, String permissionCode) {
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(1L, roleCode, "tenant", permissionCode)
        ));
        when(permissionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Permission(1L, permissionCode, permissionCode, "member")
        );
    }

    /**
     * 生成批量线索编号 JSON，便于边界测试稳定构造超过上限的请求体。
     */
    private String leadIdsJson(int count) {
        StringBuilder builder = new StringBuilder("[");
        for (int index = 1; index <= count; index++) {
            if (index > 1) {
                builder.append(',');
            }
            builder.append(index);
        }
        return builder.append(']').toString();
    }

    /**
     * 为导入成功路径打开正式商用数据导入权益，避免安全测试被套餐配置缺省值拦截。
     */
    private void stubDataImportEntitlementEnabled() {
        when(planEntitlementMapper.selectOne(any())).thenReturn(new PlanEntitlementDefinition(9001L, "free",
                CommercialFeatureEntitlements.DATA_IMPORT, "数据导入", "feature",
                true, null, null, false, 30));
    }

    private void stubCustomerCapacity(Long tenantId, int customerLimit, Long customerUsage) {
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, tenantId, "free", "register"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, customerLimit, false, false));
        when(customerMapper.selectCount(any())).thenReturn(customerUsage);
        when(tenantMemberMapper.selectCount(any())).thenReturn(1L);
    }

    /**
     * 准备成员容量相关 Mapper 返回值，让成员邀请测试只关注容量校验和成员写入行为。
     */
    private void stubMemberCapacity(Long tenantId, int memberLimit, Long memberUsage) {
        when(subscriptionMapper.selectOne(any())).thenReturn(new Subscription(601L, tenantId, "free", "register"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, memberLimit, 20, false, false));
        when(customerMapper.selectCount(any())).thenReturn(1L);
        when(tenantMemberMapper.selectCount(any())).thenReturn(memberUsage);
    }
}
