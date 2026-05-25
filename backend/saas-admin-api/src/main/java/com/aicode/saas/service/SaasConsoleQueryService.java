package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerScoreHistoryMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.security.SecurityUserRecord;
import com.aicode.saas.security.SecurityUsers;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.dao.DataIntegrityViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 控制台查询服务，提供租户后台和平台后台首批可展示数据。
 */
@Service
public class SaasConsoleQueryService {
    private static final Logger log = LoggerFactory.getLogger(SaasConsoleQueryService.class);
    private static final int MOCK_PAYMENT_EXPIRE_MINUTES = 30;
    private static final int DEFAULT_STALE_CUSTOMER_DAYS = 30;
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;
    private static final int DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS = 7;
    private static final int DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT = 65;
    private static final int DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT = 20;
    private static final int DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT = 35;
    private static final int HEALTH_ERROR_SUMMARY_LIMIT = 160;
    private static final Pattern HEALTH_JDBC_URL_PATTERN = Pattern.compile("jdbc:[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEALTH_SQL_DETAIL_PATTERN = Pattern.compile(
            "\\b(select|insert|update|delete|drop|truncate)\\b\\s+[^\\r\\n;]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HEALTH_SENSITIVE_PAIR_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key)\\s*=\\s*[^\\s&;]+",
            Pattern.CASE_INSENSITIVE);

    private final SecurityUsers securityUsers;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    @Autowired(required = false)
    private PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    @Autowired(required = false)
    private RefundRecordMapper refundRecordMapper;
    @Autowired(required = false)
    private OrderHandlingRecordMapper orderHandlingRecordMapper;
    @Autowired(required = false)
    private LeadFollowRecordMapper leadFollowRecordMapper;
    @Autowired(required = false)
    private ContactMapper contactMapper;
    @Autowired(required = false)
    private OpportunityMapper opportunityMapper;
    @Autowired(required = false)
    private FollowTaskMapper followTaskMapper;
    @Autowired(required = false)
    private AutomationRuleMapper automationRuleMapper;
    @Autowired(required = false)
    private AutomationExecutionLogMapper automationExecutionLogMapper;
    @Autowired(required = false)
    private OpportunityStageHistoryMapper opportunityStageHistoryMapper;
    @Autowired(required = false)
    private LeadAssignmentHistoryMapper leadAssignmentHistoryMapper;
    @Autowired(required = false)
    private CustomerOwnerHistoryMapper customerOwnerHistoryMapper;
    @Autowired(required = false)
    private CustomerNoteMapper customerNoteMapper;
    @Autowired(required = false)
    private CustomerScoreHistoryMapper customerScoreHistoryMapper;
    @Autowired(required = false)
    private TenantCrmSettingMapper tenantCrmSettingMapper;
    @Autowired(required = false)
    private MemberSalesTargetMapper memberSalesTargetMapper;
    @Autowired(required = false)
    private LoginLogMapper loginLogMapper;
    @Autowired(required = false)
    private PlatformMetricsQueryService platformMetricsQueryService;
    @Autowired(required = false)
    private SubscriptionExpiryJobMonitor subscriptionExpiryJobMonitor;
    @Autowired(required = false)
    private ProductionHealthAlertService productionHealthAlertService = new ProductionHealthAlertService();
    private final AtomicLong tenantIdGenerator = new AtomicLong(2L);
    private final AtomicLong orderNoGenerator = new AtomicLong(1000L);
    private final List<Map<String, Object>> demoTenants = new ArrayList<>();

    /**
     * 注入安全用户服务和可选 Mapper，用于优先读取真实业务表并兼容无数据库测试场景。
     */
    public SaasConsoleQueryService(SecurityUsers securityUsers,
                                   ObjectProvider<PlanMapper> planMapperProvider,
                                   ObjectProvider<TenantMapper> tenantMapperProvider,
                                   ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                   ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                   ObjectProvider<CustomerMapper> customerMapperProvider,
                                   ObjectProvider<LeadMapper> leadMapperProvider,
                                   ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   ObjectProvider<OrderMapper> orderMapperProvider,
                                   ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.securityUsers = securityUsers;
        this.planMapperProvider = planMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
        demoTenants.add(row("tenantId", 1L, "name", "星河科技", "planCode", "free", "planName", "免费版", "status", "active", "usage", "18/20"));
        demoTenants.add(row("tenantId", 2L, "name", "北辰咨询", "planCode", "professional", "planName", "专业版", "status", "active", "usage", "316/5000"));
    }

    /**
     * 查询当前租户摘要，展示套餐、成员数和客户容量等关键运营指标。
     */
    public Map<String, Object> currentTenant(Long tenantId) {
        Map<String, Object> persistedTenant = null;
        try {
            persistedTenant = currentTenantFromMappers(tenantId);
        } catch (RuntimeException ex) {
            // 当前企业摘要是登录后的首屏接口，数据库未配置完成时回落演示数据，避免阻断前端进入系统。
            log.warn("当前租户摘要真实查询失败，已回落演示数据: tenantId={}, errorType={}, message={}",
                    tenantId, ex.getClass().getSimpleName(), ex.getMessage());
        }
        if (persistedTenant != null) {
            return persistedTenant;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("name", "星河科技");
        data.put("planName", "免费版");
        data.put("memberCount", 3);
        data.put("customerUsage", 18);
        data.put("customerLimit", 20);
        data.put("leadCount", 12);
        data.put("leadLimit", 50);
        data.put("industry", null);
        data.put("companySize", null);
        data.put("contactName", null);
        data.put("contactPhone", null);
        data.put("contactEmail", null);
        data.put("address", null);
        return data;
    }

    /**
     * 校验租户是否仍处于启用状态，租户后台所有入口都应在读取业务数据前调用该守卫。
     */
    public void ensureTenantActive(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return;
        }
        Tenant tenant;
        try {
            tenant = tenantMapper.selectById(tenantId);
        } catch (RuntimeException ex) {
            // 租户状态守卫不能破坏无数据库或表结构未初始化时的演示兜底路径。
            log.warn("租户状态校验失败，已跳过停用拦截: tenantId={}, errorType={}, message={}",
                    tenantId, ex.getClass().getSimpleName(), ex.getMessage());
            return;
        }
        if (tenant != null && !"active".equals(tenant.getStatus())) {
            throw new IllegalStateException("企业已停用，请联系平台运营");
        }
    }

    /**
     * 查询当前租户看板摘要，经营看板属于套餐功能，读取摘要前必须先校验功能开关。
     */
    public Map<String, Object> tenantDashboard(Long tenantId) {
        try {
            ensureAnalyticsFeatureEnabled(tenantId);
        } catch (IllegalStateException ex) {
            if (!isDemoTenant(tenantId) || !"当前租户未开通有效订阅".equals(ex.getMessage())) {
                throw ex;
            }
            // 演示账号依赖内存兜底租户，真实订阅表尚未初始化时允许进入首屏演示数据。
            log.warn("演示租户缺少有效订阅，已回落演示工作台: tenantId={}", tenantId);
        }
        return currentTenant(tenantId);
    }

    /**
     * 判断是否为内置演示租户，用于数据库未完整初始化时保护演示账号登录首屏。
     */
    private boolean isDemoTenant(Long tenantId) {
        for (Map<String, Object> demoTenant : demoTenants) {
            if (tenantId != null && tenantId.equals(demoTenant.get("tenantId"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 维护当前企业基础资料，租户编号只来自登录态，避免前端通过 tenantId 修改其他企业。
     */
    public Map<String, Object> updateCurrentTenantProfile(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "企业名称不能为空");
        String industry = optionalString(body.get("industry"));
        String companySize = optionalString(body.get("companySize"));
        String contactName = optionalString(body.get("contactName"));
        String contactPhone = optionalString(body.get("contactPhone"));
        String contactEmail = normalizeTenantContactEmail(body.get("contactEmail"));
        String address = optionalString(body.get("address"));
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        tenant.updateProfile(name, industry, companySize, contactName, contactPhone, contactEmail, address);
        tenantMapper.updateById(tenant);
        writeTenantAuditLog(tenantId, actorUserId, "tenant.profile_updated",
                tenantProfileAuditDetail(name, industry, contactName));
        return tenantProfileRow(tenant);
    }

    /**
     * 将租户资料维护结果转换为接口字段，只返回非敏感的企业基础信息。
     */
    private Map<String, Object> tenantProfileRow(Tenant tenant) {
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "status", tenant.getStatus(),
                "industry", tenant.getIndustry(),
                "companySize", tenant.getCompanySize(),
                "contactName", tenant.getContactName(),
                "contactPhone", tenant.getContactPhone(),
                "contactEmail", tenant.getContactEmail(),
                "address", tenant.getAddress()
        );
    }

    /**
     * 从真实租户、订阅、套餐和业务数据表聚合当前租户工作台摘要。
     */
    private Map<String, Object> currentTenantFromMappers(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return null;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            return null;
        }
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenant.getId());
        data.put("name", tenant.getName());
        data.put("planName", plan == null ? "免费版" : plan.getName());
        data.put("memberCount", countTenantMembers(tenantId));
        data.put("customerUsage", countCustomers(tenantId));
        data.put("customerLimit", plan == null ? 20 : plan.getCustomerLimit());
        data.put("leadCount", countLeads(tenantId));
        data.put("leadLimit", plan == null ? 50 : plan.getLeadLimit());
        data.put("industry", tenant.getIndustry());
        data.put("companySize", tenant.getCompanySize());
        data.put("contactName", tenant.getContactName());
        data.put("contactPhone", tenant.getContactPhone());
        data.put("contactEmail", tenant.getContactEmail());
        data.put("address", tenant.getAddress());
        return data;
    }

    /**
     * 查询当前租户的生效订阅，套餐摘要以这条记录为准。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery()
                .eq("status", "active"));
    }

    /**
     * 根据订阅套餐编码查询套餐权益，用于展示客户容量等额度。
     */
    private Plan loadPlan(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return null;
        }
        return planMapper.selectById(subscription.getPlanCode());
    }

    /**
     * 按租户统计业务数据数量，Mapper 缺失时返回 0 以兼容演示和单元测试场景。
     */
    private Long countTenantMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            return 0L;
        }
        return tenantMemberMapper.selectCount(tenantScope(tenantId).tenantMemberQuery());
    }

    /**
     * 统计当前租户客户数量，用于展示套餐客户容量使用情况。
     */
    private Long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            return 0L;
        }
        return customerMapper.selectCount(tenantScope(tenantId).customerQuery());
    }

    /**
     * 统计当前租户线索数量，用于租户工作台展示销售漏斗入口数据。
     */
    private Long countLeads(Long tenantId) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            return 0L;
        }
        return leadMapper.selectCount(tenantScope(tenantId).leadQuery());
    }

    /**
     * 查询租户成员列表，供租户后台成员管理页使用。
     */
    public List<Map<String, Object>> tenantMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper != null) {
            List<TenantMember> persistedMembers = tenantMemberMapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                    .orderByDesc("joined_at"));
            if (persistedMembers != null && !persistedMembers.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (TenantMember member : persistedMembers) {
                    rows.add(tenantMemberRow(member));
                }
                return rows;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantId", tenantId, "name", "林一", "email", "tenant-admin@example.com", "roleCode", "owner", "status", "active"));
        rows.add(row("tenantId", tenantId, "name", "销售A", "email", "sales-a@example.com", "roleCode", "member", "status", "active"));
        return rows;
    }

    /**
     * 将真实成员关系转换为租户后台成员列表字段，并只暴露账号基础信息。
     */
    private Map<String, Object> tenantMemberRow(TenantMember member) {
        UserAccount account = loadUserAccount(member.getUserId());
        return tenantMemberRow(member, account);
    }

    /**
     * 将成员关系和已查询到的账号信息合并为接口字段，避免成员邀请后再次查询账号。
     */
    private Map<String, Object> tenantMemberRow(TenantMember member, UserAccount account) {
        return row(
                "memberId", member.getId(),
                "tenantId", member.getTenantId(),
                "userId", member.getUserId(),
                "name", account == null ? "用户-" + member.getUserId() : account.getName(),
                "email", account == null ? "" : account.getEmail(),
                "roleCode", member.getRoleCode(),
                "status", member.getStatus()
        );
    }

    /**
     * 邀请已有用户加入当前租户，真实写入 tenant_member，并在写入前执行套餐成员容量校验。
     */
    public Map<String, Object> inviteTenantMember(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String email = stringValue(body.get("email"), "成员邮箱不能为空");
        String roleCode = normalizeTenantRole(body.get("roleCode"));
        ensureMemberCapacity(tenantId);
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>().eq("email", email));
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在，请先完成注册");
        }
        if (!"active".equals(account.getStatus())) {
            throw new IllegalStateException("用户账号不可用");
        }
        TenantMember existingMember = tenantMemberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", account.getId()));
        if (existingMember != null) {
            throw new IllegalStateException("成员已在当前企业");
        }
        TenantMember member = new TenantMember(null, tenantId, account.getId(), roleCode);
        tenantMemberMapper.insert(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.invited",
                "邀请成员 " + email + " 加入企业，角色为 " + roleCode);
        return tenantMemberRow(member, account);
    }

    /**
     * 更新当前租户内成员启停状态，查询条件同时包含成员编号和租户编号以避免跨租户修改。
     */
    public Map<String, Object> updateTenantMemberStatus(Long tenantId, Long actorUserId, Long memberId, Map<String, Object> body) {
        String status = normalizeMemberStatus(body.get("status"));
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        TenantMember member = loadTenantMemberForUpdate(tenantMemberMapper, tenantId, memberId);
        member.changeStatus(status);
        tenantMemberMapper.updateById(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.status_changed",
                "成员 " + memberId + " 状态更新为 " + status);
        return tenantMemberRow(member);
    }

    /**
     * 更新当前租户内成员角色，角色值先做白名单校验，避免写入未知权限编码。
     */
    public Map<String, Object> updateTenantMemberRole(Long tenantId, Long actorUserId, Long memberId, Map<String, Object> body) {
        String roleCode = normalizeTenantRole(body.get("roleCode"));
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        TenantMember member = loadTenantMemberForUpdate(tenantMemberMapper, tenantId, memberId);
        member.changeRole(roleCode);
        tenantMemberMapper.updateById(member);
        writeTenantAuditLog(tenantId, actorUserId, "member.role_changed",
                "成员 " + memberId + " 角色调整为 " + roleCode);
        return tenantMemberRow(member);
    }

    /**
     * 按当前租户和成员编号读取成员关系，确保租户后台不能修改其他企业成员。
     */
    private TenantMember loadTenantMemberForUpdate(TenantMemberMapper tenantMemberMapper, Long tenantId, Long memberId) {
        TenantMember member = tenantMemberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("id", memberId));
        if (member == null) {
            throw new IllegalArgumentException("成员不存在或不属于当前企业");
        }
        return member;
    }

    /**
     * 查询租户线索列表，优先从 crm_lead 表按当前租户读取，避免继续依赖固定演示数据。
     */
    public List<Map<String, Object>> tenantLeads(Long tenantId) {
        return tenantLeads(tenantId, null);
    }

    /**
     * 查询租户线索列表，可在当前租户范围内按线索名称或来源做关键字搜索。
     */
    public List<Map<String, Object>> tenantLeads(Long tenantId, String keyword) {
        return tenantLeads(tenantId, keyword, null, null);
    }

    /**
     * 查询租户线索列表，普通成员只能读取本人负责线索，owner/admin 保留当前租户全量视图。
     */
    public List<Map<String, Object>> tenantLeads(Long tenantId, String keyword, Long currentUserId, String roleCode) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper != null) {
            QueryWrapper<Lead> query = tenantLeadQuery(tenantId, keyword,
                    effectiveCrmOwnerScope(currentUserId, roleCode, null)).orderByDesc("created_at");
            List<Lead> persistedLeads = leadMapper.selectList(query);
            if (persistedLeads != null && !persistedLeads.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Lead lead : persistedLeads) {
                    rows.add(leadRow(lead));
                }
                return rows;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantId", tenantId, "id", 1L, "name", "海风制造", "source", "官网表单", "owner", "林一", "status", "new"));
        rows.add(row("tenantId", tenantId, "id", 2L, "name", "云杉贸易", "source", "展会", "owner", "销售A", "status", "following"));
        return rows;
    }

    /**
     * 分页查询当前租户线索列表，分页查询仍必须携带 tenant_id 条件，状态、来源和负责人筛选不得扩大数据范围。
     */
    public Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, long page, long pageSize) {
        return tenantLeadsPage(tenantId, keyword, status, source, ownerUserId, page, pageSize, null, null);
    }

    /**
     * 分页查询当前租户线索，普通成员忽略前端 ownerUserId 并强制使用当前用户作为负责人范围。
     */
    public Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, long page, long pageSize,
                                               Long currentUserId, String roleCode) {
        return tenantLeadsPage(tenantId, keyword, status, source, ownerUserId, null, null, null, null,
                page, pageSize, currentUserId, roleCode);
    }

    /**
     * 分页查询当前租户线索池，支持销售日常视图、未跟进风险和创建时间筛选。
     */
    public Map<String, Object> tenantLeadsPage(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, String viewScope, String followScope,
                                               String createdStart, String createdEnd, long page, long pageSize,
                                               Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        long normalizedPage = normalizePageNumber(page);
        long normalizedPageSize = normalizePageSize(pageSize);
        String normalizedViewScope = normalizeLeadViewScope(viewScope);
        Long ownerScope = effectiveLeadPoolOwnerScope(currentUserId, roleCode, ownerUserId, normalizedViewScope);
        boolean unassignedOnly = canReadAllCrm(roleCode) && "unassigned".equals(normalizedViewScope);
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, keyword, status, source,
                ownerScope, unassignedOnly, followScope, createdStart, createdEnd).orderByDesc("created_at");
        Page<Lead> pageResult = leadMapper.selectPage(new Page<Lead>(normalizedPage, normalizedPageSize), query);
        List<Map<String, Object>> records = new ArrayList<>();
        for (Lead lead : pageResult.getRecords()) {
            records.add(leadRow(lead));
        }
        return row(
                "records", records,
                "total", pageResult.getTotal(),
                "page", pageResult.getCurrent(),
                "pageSize", pageResult.getSize()
        );
    }

    /**
     * 汇总当前登录用户可见线索质量，来源聚合和重复名称都必须先限定在服务端租户与数据权限范围内。
     */
    public Map<String, Object> tenantLeadQualitySummary(Long tenantId, Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, null,
                effectiveCrmOwnerScope(currentUserId, roleCode, null)).orderByDesc("created_at");
        List<Lead> leads = leadMapper.selectList(query);
        List<Lead> safeLeads = leads == null ? new ArrayList<>() : leads;
        return row(
                "totalCount", safeLeads.size(),
                "sourceStats", leadSourceStats(safeLeads),
                "duplicateNameGroups", duplicateLeadNameGroups(safeLeads)
        );
    }

    /**
     * 检测当前登录用户可见范围内的重复线索，按名称、手机号和邮箱分别分组，租户和负责人范围只取服务端上下文。
     */
    public Map<String, Object> tenantLeadDuplicates(Long tenantId, Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        QueryWrapper<Lead> query = tenantLeadQuery(tenantId, null,
                effectiveCrmOwnerScope(currentUserId, roleCode, null)).orderByDesc("created_at");
        List<Lead> leads = leadMapper.selectList(query);
        List<Lead> safeLeads = leads == null ? new ArrayList<>() : leads;
        List<String> supportedTypes = new ArrayList<>();
        supportedTypes.add("name");
        supportedTypes.add("phone");
        supportedTypes.add("email");
        List<Map<String, Object>> duplicateGroups = new ArrayList<>();
        duplicateGroups.addAll(duplicateLeadGroupsByName(safeLeads));
        duplicateGroups.addAll(duplicateLeadGroupsByContact(safeLeads, "phone"));
        duplicateGroups.addAll(duplicateLeadGroupsByContact(safeLeads, "email"));
        return row(
                "supportedTypes", supportedTypes,
                "duplicateGroups", duplicateGroups
        );
    }

    /**
     * 合并当前租户可见范围内的重复线索，保留主线索并把被合并线索的跟进记录迁移到主线索。
     */
    @Transactional
    public Map<String, Object> mergeTenantLeads(Long tenantId, Long actorUserId, String roleCode,
                                                Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("合并参数不能为空");
        }
        Long masterLeadId = longValue(body.get("masterLeadId"), "主线索不能为空");
        List<Long> mergedLeadIds = mergeLeadIdsValue(body.get("mergedLeadIds"), masterLeadId);
        String duplicateType = normalizeLeadDuplicateType(body.get("duplicateType"));
        LeadMapper leadMapper = requireLeadMapper();
        Lead masterLead = loadTenantLeadForRead(leadMapper, tenantId, masterLeadId, actorUserId, roleCode);
        ensureMergeableLead(masterLead, "主线索已转化，不能合并");
        List<Lead> mergedLeads = new ArrayList<>();
        for (Long mergedLeadId : mergedLeadIds) {
            Lead mergedLead = loadTenantLeadForRead(leadMapper, tenantId, mergedLeadId, actorUserId, roleCode);
            ensureMergeableLead(mergedLead, "被合并线索已转化，不能合并");
            ensureDuplicateLeadValue(masterLead, mergedLead, duplicateType);
            mergedLeads.add(mergedLead);
        }
        fillMasterLeadFromMergedLeads(leadMapper, masterLead, mergedLeads);
        migrateMergedLeadFollowRecords(tenantId, masterLeadId, mergedLeadIds);
        leadMapper.delete(tenantScope(tenantId).leadQuery().in("id", mergedLeadIds));
        writeTenantAuditLog(tenantId, actorUserId, "lead.merged",
                "合并重复线索，主线索=" + masterLeadId + "，被合并线索=" + mergedLeadIds
                        + "，重复原因=" + duplicateType + "，操作人=" + actorUserId);
        return row(
                "tenantId", tenantId,
                "masterLeadId", masterLeadId,
                "mergedLeadIds", mergedLeadIds,
                "mergedCount", mergedLeadIds.size(),
                "duplicateReason", duplicateType
        );
    }

    /**
     * 汇总当前租户可分配成员的线索负载，并单独暴露未分配线索数量帮助主管分配线索。
     */
    public Map<String, Object> tenantLeadOwnerLoads(Long tenantId) {
        LeadMapper leadMapper = requireLeadMapper();
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        List<TenantMember> members = tenantMemberMapper.selectList(tenantScope(tenantId)
                .tenantMemberQuery()
                .orderByAsc("id"));
        List<Map<String, Object>> ownerLoads = new ArrayList<>();
        Map<Long, Map<String, Integer>> taskCountsByOwner = leadTaskPressureByOwner(tenantId);
        long assignedCount = 0L;
        for (TenantMember member : members) {
            if (!"active".equals(member.getStatus())) {
                continue;
            }
            UserAccount account = loadUserAccount(member.getUserId());
            if (account != null && !"active".equals(account.getStatus())) {
                continue;
            }
            Long leadCount = leadMapper.selectCount(tenantLeadQuery(tenantId, null, member.getUserId()));
            long safeLeadCount = leadCount == null ? 0L : leadCount;
            assignedCount += safeLeadCount;
            Map<String, Integer> taskCounts = taskCountsByOwner.getOrDefault(member.getUserId(),
                    emptyLeadTaskPressure());
            ownerLoads.add(row(
                    "ownerUserId", member.getUserId(),
                    "ownerName", account == null ? "用户-" + member.getUserId() : account.getName(),
                    "roleCode", member.getRoleCode(),
                    "leadCount", safeLeadCount,
                    "pendingLeadTaskCount", taskCounts.get("pendingLeadTaskCount"),
                    "overdueLeadTaskCount", taskCounts.get("overdueLeadTaskCount")
            ));
        }
        Long unassignedCount = leadMapper.selectCount(tenantScope(tenantId).leadQuery().isNull("owner_user_id"));
        return row(
                "assignedCount", assignedCount,
                "unassignedCount", unassignedCount == null ? 0L : unassignedCount,
                "ownerLoads", ownerLoads
        );
    }

    /**
     * 汇总成员当前线索待办压力，只统计当前租户 lead 来源 pending 任务，避免客户任务混入线索分配容量判断。
     */
    private Map<Long, Map<String, Integer>> leadTaskPressureByOwner(Long tenantId) {
        Map<Long, Map<String, Integer>> counts = new HashMap<>();
        if (followTaskMapper == null) {
            return counts;
        }
        List<FollowTask> tasks = followTaskMapper.selectList(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "lead")
                .eq("status", "pending"));
        if (tasks == null) {
            return counts;
        }
        LocalDateTime now = LocalDateTime.now();
        for (FollowTask task : tasks) {
            if (!isCurrentPendingLeadTask(task, tenantId, task.getSourceId()) || task.getOwnerUserId() == null) {
                continue;
            }
            Map<String, Integer> row = counts.computeIfAbsent(task.getOwnerUserId(),
                    key -> emptyLeadTaskPressure());
            row.put("pendingLeadTaskCount", row.get("pendingLeadTaskCount") + 1);
            if (task.getDueAt() != null && task.getDueAt().isBefore(now)) {
                row.put("overdueLeadTaskCount", row.get("overdueLeadTaskCount") + 1);
            }
        }
        return counts;
    }

    /**
     * 创建线索待办压力默认值，避免成员没有待办时前端出现空字段。
     */
    private Map<String, Integer> emptyLeadTaskPressure() {
        Map<String, Integer> data = new HashMap<>();
        data.put("pendingLeadTaskCount", 0);
        data.put("overdueLeadTaskCount", 0);
        return data;
    }

    /**
     * 导出当前租户线索列表，导出前复用套餐导出权益，查询条件只使用服务端登录态租户编号。
     */
    public Map<String, Object> exportTenantLeads(Long tenantId, Long actorUserId) {
        return exportTenantLeads(tenantId, actorUserId, null);
    }

    /**
     * 导出当前租户线索，非 owner/admin 的导出角色也只能导出本人负责线索。
     */
    public Map<String, Object> exportTenantLeads(Long tenantId, Long actorUserId, String roleCode) {
        ensureExportFeatureEnabled(tenantId);
        consumeMonthlyExportQuota(tenantId);
        LeadMapper leadMapper = requireLeadMapper();
        List<Lead> leads = leadMapper.selectList(tenantLeadQuery(tenantId, null,
                effectiveCrmOwnerScope(actorUserId, roleCode, null))
                .orderByDesc("created_at"));
        String content = leadExportCsv(leads);
        writeTenantAuditLog(tenantId, actorUserId, "lead.exported",
                "导出线索 " + leads.size() + " 条");
        return row(
                "filename", "leads-" + tenantId + ".csv",
                "content", content,
                "count", leads.size()
        );
    }

    /**
     * 导入当前租户线索 CSV，先完整校验所有行再写入，避免部分脏数据落库。
     */
    @Transactional
    public Map<String, Object> importTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        LeadMapper leadMapper = requireLeadMapper();
        LeadImportParseResult parseResult = parseLeadImportCsv(tenantId, actorUserId, content);
        List<Lead> leads = parseResult.getLeads();
        if (leads.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条线索数据");
        }
        List<Lead> existingLeads = leadMapper.selectList(tenantLeadQuery(tenantId, null));
        Map<String, Object> summary = leadImportSummary(leads, existingLeads, parseResult.getSkippedCount());
        boolean skipConflictRows = body.get("skipConflictRows") != null && booleanValue(body.get("skipConflictRows"));
        List<Lead> leadsToImport = skipConflictRows ? conflictFreeImportedLeads(leads, existingLeads) : leads;
        int skippedConflictCount = leads.size() - leadsToImport.size();
        summary.put("createdCount", leadsToImport.size());
        summary.put("skippedConflictCount", skippedConflictCount);
        if (!leadsToImport.isEmpty()) {
            ensureLeadCapacity(tenantId, leadsToImport.size());
        }
        try {
            for (Lead lead : leadsToImport) {
                leadMapper.insert(lead);
            }
        } catch (RuntimeException ex) {
            // 导入失败时只返回业务可理解的错误，避免把 SQL、表名或驱动堆栈暴露给前端。
            throw new IllegalStateException("线索导入失败，请稍后重试");
        }
        String auditDetail = "导入线索 " + leadsToImport.size() + " 条";
        if (skippedConflictCount > 0) {
            auditDetail += "，跳过冲突 " + skippedConflictCount + " 条";
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.imported", auditDetail);
        return row(
                "tenantId", tenantId,
                "count", leadsToImport.size(),
                "summary", summary
        );
    }

    /**
     * 预览当前租户线索 CSV 导入结果，只解析和读取冲突摘要，不执行容量占用、落库和导入审计。
     */
    public Map<String, Object> previewTenantLeadImport(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        LeadMapper leadMapper = requireLeadMapper();
        LeadImportParseResult parseResult = parseLeadImportCsv(tenantId, actorUserId, content);
        List<Lead> leads = parseResult.getLeads();
        if (leads.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条线索数据");
        }
        List<Lead> existingLeads = leadMapper.selectList(tenantLeadQuery(tenantId, null));
        Map<String, Object> summary = leadImportSummary(leads, existingLeads, parseResult.getSkippedCount());
        return row(
                "tenantId", tenantId,
                "previewCount", leads.size(),
                "imported", false,
                "summary", summary
        );
    }

    /**
     * 新增租户线索，真实 Mapper 可用时写入 crm_lead，租户与负责人都来自服务端登录态。
     */
    public Map<String, Object> createTenantLead(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "线索名称不能为空");
        String source = stringValue(body.get("source"), "线索来源不能为空");
        String phone = normalizeLeadPhone(body.get("phone"));
        String email = normalizeLeadEmail(body.get("email"));
        ensureLeadCapacity(tenantId, 1);
        Lead lead = new Lead(null, tenantId, name, source, actorUserId);
        lead.updateContactInfo(phone, email);
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper != null) {
            leadMapper.insert(lead);
        }
        return leadRow(lead);
    }

    /**
     * 创建租户自定义自动化规则，写入前按套餐限制可配置规则数量。
     */
    public Map<String, Object> createTenantAutomationRule(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "自动化规则名称不能为空");
        String triggerType = normalizeAutomationTriggerType(body.get("triggerType"));
        String actionType = normalizeAutomationActionType(body.get("actionType"));
        AutomationRuleMapper mapper = requireAutomationRuleMapper();
        ensureAutomationRuleCapacity(tenantId, mapper);
        AutomationRule rule = new AutomationRule(null, tenantId, name, triggerType, actionType, actorUserId);
        mapper.insert(rule);
        writeTenantAuditLog(tenantId, actorUserId, "automation_rule.created",
                "创建自动化规则 " + name + "，触发=" + triggerType + "，动作=" + actionType);
        return automationRuleRow(rule);
    }

    /**
     * 编辑当前租户线索基础信息，按租户与线索编号查询后真实更新 crm_lead。
     */
    public Map<String, Object> updateTenantLead(Long tenantId, Long actorUserId, Long leadId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "线索名称不能为空");
        String source = stringValue(body.get("source"), "线索来源不能为空");
        String phone = normalizeLeadPhone(body.get("phone"));
        String email = normalizeLeadEmail(body.get("email"));
        String status = normalizeEditableLeadStatus(body.get("status"));
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        String oldStatus = lead.getStatus();
        lead.updateBasicInfo(name, source);
        lead.updateContactInfo(phone, email);
        if (status != null && !status.equals(oldStatus)) {
            lead.changeStatus(status);
            createLeadStatusFollowTaskIfNeeded(lead, actorUserId, oldStatus, status);
        }
        updateTenantLeadWithinTenant(leadMapper, tenantId, lead);
        writeTenantAuditLog(tenantId, actorUserId, "lead.updated",
                "线索 " + leadId + " 更新为名称=" + name + "，来源=" + source);
        return leadRow(lead);
    }

    /**
     * 线索从新线索进入跟进中时自动生成待办，已有待办则跳过，避免状态筛选和待办提醒脱节。
     */
    private void createLeadStatusFollowTaskIfNeeded(Lead lead, Long actorUserId, String oldStatus, String newStatus) {
        if (!"new".equals(oldStatus) || !"following".equals(newStatus)) {
            return;
        }
        if (pendingLeadFollowTask(lead) != null) {
            return;
        }
        Long ownerUserId = lead.getOwnerUserId() == null ? actorUserId : lead.getOwnerUserId();
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, lead.getTenantId(), ownerUserId,
                "lead", lead.getId(), "跟进线索：" + lead.getName(),
                "线索状态变为跟进中后自动生成待办", LocalDateTime.now().plusDays(1));
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(lead.getTenantId(), actorUserId, "follow_task.created",
                "线索 " + lead.getId() + " 状态变为跟进中后自动生成待办，负责人=" + ownerUserId);
    }

    /**
     * 查询当前租户 CRM 设置，缺少配置表或配置行时返回兼容默认值，避免影响已有企业使用。
     */
    public Map<String, Object> tenantCrmSettings(Long tenantId) {
        return tenantCrmSettingRow(loadTenantCrmSetting(tenantId));
    }

    /**
     * 更新当前租户 CRM 设置，租户编号来自登录态，阈值和目标金额统一由服务端校验。
     */
    public Map<String, Object> updateTenantCrmSettings(Long tenantId, Long actorUserId, Map<String, Object> body) {
        TenantCrmSettingMapper mapper = requireTenantCrmSettingMapper();
        TenantCrmSetting setting = mapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
        int staleCustomerDays = normalizeStaleCustomerDays(body.get("staleCustomerDays"));
        Long monthlySalesGoalCent = normalizeMonthlySalesGoalCent(body.get("monthlySalesGoalCent"));
        int dueSoonTaskHours = normalizeDueSoonTaskHours(body.get("dueSoonTaskHours"));
        int opportunityCloseReminderDays = normalizeOpportunityCloseReminderDays(
                body.get("opportunityCloseReminderDays"));
        int customerPriorityScoreWeight = normalizeCustomerScoreWeight(
                body.get("customerPriorityScoreWeight"), DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT,
                "客户优先级评分权重");
        int customerUnfollowedScoreWeight = normalizeCustomerScoreWeight(
                body.get("customerUnfollowedScoreWeight"), DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                "客户未跟进评分权重");
        int customerOpportunityScoreWeight = normalizeCustomerScoreWeight(
                body.get("customerOpportunityScoreWeight"), DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT,
                "客户商机金额评分权重");
        if (setting == null) {
            setting = new TenantCrmSetting(null, tenantId, staleCustomerDays, monthlySalesGoalCent,
                    dueSoonTaskHours, opportunityCloseReminderDays, customerPriorityScoreWeight,
                    customerUnfollowedScoreWeight, customerOpportunityScoreWeight, actorUserId);
            mapper.insert(setting);
        } else {
            setting.updateSettings(staleCustomerDays, monthlySalesGoalCent, dueSoonTaskHours,
                    opportunityCloseReminderDays, customerPriorityScoreWeight, customerUnfollowedScoreWeight,
                    customerOpportunityScoreWeight, actorUserId);
            mapper.updateById(setting);
        }
        writeTenantAuditLog(tenantId, actorUserId, "crm_setting.updated",
                "更新CRM设置，长期未跟进阈值=" + staleCustomerDays + "天，临近任务提醒="
                        + dueSoonTaskHours + "小时，预计成交提醒=" + opportunityCloseReminderDays
                        + "天，客户评分权重=" + customerPriorityScoreWeight + "/"
                        + customerUnfollowedScoreWeight + "/" + customerOpportunityScoreWeight
                        + "，月销售目标=" + monthlySalesGoalCent);
        return tenantCrmSettingRow(setting);
    }

    /**
     * 查询当前租户成员月度销售目标，主管读取团队 active 成员，普通成员只读取本人目标。
     */
    public List<Map<String, Object>> tenantMemberSalesTargets(Long tenantId, Long currentUserId,
                                                              String roleCode, String targetMonth) {
        String normalizedMonth = normalizeTargetMonth(targetMonth);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        Map<Long, TenantMember> activeMembers = activeTenantMembersByUserId(tenantId, ownerScope);
        Map<Long, MemberSalesTarget> targets = memberSalesTargetsByOwner(tenantId, normalizedMonth, ownerScope);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long ownerUserId : activeMembers.keySet()) {
            MemberSalesTarget target = targets.get(ownerUserId);
            rows.add(memberSalesTargetRow(target == null
                    ? new MemberSalesTarget(null, tenantId, ownerUserId, normalizedMonth, 0L, null)
                    : target));
        }
        return rows;
    }

    /**
     * 保存当前租户成员月度销售目标，目标成员必须是当前租户 active 成员且普通成员只能保存本人。
     */
    public List<Map<String, Object>> saveTenantMemberSalesTargets(Long tenantId, Long actorUserId,
                                                                  String roleCode, String targetMonth,
                                                                  List<Map<String, Object>> targetRows) {
        MemberSalesTargetMapper mapper = requireMemberSalesTargetMapper();
        String normalizedMonth = normalizeTargetMonth(targetMonth);
        if (targetRows == null || targetRows.isEmpty()) {
            throw new IllegalArgumentException("成员销售目标不能为空");
        }
        Map<Long, TenantMember> activeMembers = activeTenantMembersByUserId(tenantId, null);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> targetRow : targetRows) {
            Long ownerUserId = optionalLongValue(targetRow == null ? null : targetRow.get("ownerUserId"), null);
            if (ownerUserId == null) {
                throw new IllegalArgumentException("目标成员不能为空");
            }
            if (!canReadAllCrm(roleCode) && !ownerUserId.equals(actorUserId)) {
                throw new IllegalArgumentException("普通成员只能配置自己的销售目标");
            }
            if (!activeMembers.containsKey(ownerUserId)) {
                throw new IllegalArgumentException("目标成员必须是当前企业可用成员");
            }
            Long targetAmountCent = normalizeMemberSalesTargetAmountCent(
                    targetRow == null ? null : targetRow.get("targetAmountCent"));
            MemberSalesTarget target = mapper.selectOne(memberSalesTargetQuery(tenantId, ownerUserId, normalizedMonth));
            if (target == null) {
                target = new MemberSalesTarget(null, tenantId, ownerUserId, normalizedMonth, targetAmountCent, actorUserId);
                mapper.insert(target);
            } else {
                target.updateTarget(targetAmountCent, actorUserId);
                updateTenantMemberSalesTargetWithinTenant(mapper, tenantId, target);
            }
            writeTenantAuditLog(tenantId, actorUserId, "member_sales_target.updated",
                    "更新成员销售目标，成员=" + ownerUserId + "，月份=" + normalizedMonth + "，目标=" + targetAmountCent);
            rows.add(memberSalesTargetRow(target));
        }
        return rows;
    }

    /**
     * 删除当前租户内未转化线索，避免破坏客户来源追溯链路。
     */
    public Map<String, Object> deleteTenantLead(Long tenantId, Long actorUserId, Long leadId) {
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        if ("converted".equals(lead.getStatus())) {
            throw new IllegalStateException("已转化线索不允许删除");
        }
        deleteTenantLeadWithinTenant(leadMapper, tenantId, leadId);
        writeTenantAuditLog(tenantId, actorUserId, "lead.deleted", "线索 " + leadId + " 已删除");
        return row("leadId", leadId, "tenantId", tenantId, "deleted", true);
    }

    /**
     * 查询当前租户线索跟进记录，先校验线索归属，再按租户和线索联合读取记录。
     */
    public List<Map<String, Object>> tenantLeadFollowRecords(Long tenantId, Long leadId) {
        return tenantLeadFollowRecords(tenantId, leadId, null, null);
    }

    /**
     * 查询当前租户线索跟进记录，普通成员只能读取本人负责线索下的跟进历史。
     */
    public List<Map<String, Object>> tenantLeadFollowRecords(Long tenantId, Long leadId,
                                                             Long currentUserId, String roleCode) {
        LeadMapper leadMapper = requireLeadMapper();
        loadTenantLeadForRead(leadMapper, tenantId, leadId, currentUserId, roleCode);
        List<LeadFollowRecord> records = requireLeadFollowRecordMapper().selectList(tenantScope(tenantId)
                .leadFollowRecordQuery(leadId)
                .orderByDesc("followed_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LeadFollowRecord record : records) {
            rows.add(leadFollowRecordRow(record));
        }
        return rows;
    }

    /**
     * 新增当前租户线索跟进记录，忽略前端伪造的租户、线索和操作者字段。
     */
    public Map<String, Object> createTenantLeadFollowRecord(Long tenantId, Long actorUserId, Long leadId, Map<String, Object> body) {
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        String followType = normalizeLeadFollowType(body.get("followType"));
        String content = stringValue(body.get("content"), "跟进内容不能为空");
        LeadFollowRecord record = new LeadFollowRecord(null, tenantId, leadId, actorUserId, followType, content);
        requireLeadFollowRecordMapper().insert(record);
        createLeadFollowTaskIfNeeded(lead, actorUserId, body);
        writeTenantAuditLog(tenantId, actorUserId, "lead.follow_record_created",
                "线索 " + leadId + " 新增跟进记录，类型=" + followType);
        return leadFollowRecordRow(record);
    }

    /**
     * 线索跟进可同步生成下一次沟通待办，任务负责人继承线索负责人，未分配线索回落为当前跟进人。
     */
    private void createLeadFollowTaskIfNeeded(Lead lead, Long actorUserId, Map<String, Object> body) {
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        if (nextFollowAt == null) {
            return;
        }
        FollowTask pendingTask = pendingLeadFollowTask(lead);
        if (pendingTask != null) {
            pendingTask.reschedule(nextFollowAt, LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), lead.getTenantId(), pendingTask);
            writeTenantAuditLog(lead.getTenantId(), actorUserId, "follow_task.rescheduled",
                    "线索 " + lead.getId() + " 跟进记录改期未完成任务 " + pendingTask.getId() + "，触发来源=lead.follow_record");
            return;
        }
        Long ownerUserId = lead.getOwnerUserId() == null ? actorUserId : lead.getOwnerUserId();
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, lead.getTenantId(), ownerUserId,
                "lead", lead.getId(), "跟进线索：" + lead.getName(),
                "线索跟进记录设置的下次沟通时间", nextFollowAt);
        requireFollowTaskMapper().insert(task);
    }

    /**
     * 查找同一线索当前仍未完成的自动任务，并对结果做字段防御校验，避免重复生成待办。
     */
    private FollowTask pendingLeadFollowTask(Lead lead) {
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(tenantScope(lead.getTenantId()).followTaskQuery()
                .eq("source_type", "lead")
                .eq("source_id", lead.getId())
                .eq("status", "pending"));
        for (FollowTask task : tasks) {
            if (isCurrentPendingLeadTask(task, lead.getTenantId(), lead.getId())) {
                return task;
            }
        }
        return null;
    }

    /**
     * 分配当前租户线索负责人，负责人必须是当前企业内可用成员。
     */
    public Map<String, Object> assignTenantLead(Long tenantId, Long actorUserId, Long leadId, Map<String, Object> body) {
        Long ownerUserId = longValue(body.get("ownerUserId"), "负责人不能为空");
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        ensureAssignableTenantMember(tenantId, ownerUserId);
        assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
        return leadRow(lead);
    }

    /**
     * 批量分配当前租户线索负责人，逐条按租户读取线索，避免前端伪造跨租户线索编号。
     */
    @Transactional
    public Map<String, Object> batchAssignTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Long ownerUserId = longValue(body.get("ownerUserId"), "负责人不能为空");
        List<Long> leadIds = leadIdsValue(body.get("leadIds"));
        ensureAssignableTenantMember(tenantId, ownerUserId);
        LeadMapper leadMapper = requireLeadMapper();
        for (Long leadId : leadIds) {
            Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
            assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.batch_assigned",
                "批量分配线索 " + leadIds.size() + " 条给成员 " + ownerUserId);
        return row(
                "tenantId", tenantId,
                "ownerUserId", ownerUserId,
                "assignedCount", leadIds.size(),
                "leadIds", leadIds
        );
    }

    /**
     * 自动分配当前租户线索，按可用成员已有线索数选择负载最低的负责人。
     */
    @Transactional
    public Map<String, Object> autoAssignTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        List<Long> leadIds = leadIdsValue(body.get("leadIds"));
        List<Long> memberUserIds = assignableTenantMemberUserIds(tenantId);
        if (memberUserIds.isEmpty()) {
            throw new IllegalStateException("当前企业没有可分配成员");
        }
        LeadMapper leadMapper = requireLeadMapper();
        Map<Long, Long> ownerLoads = currentLeadOwnerLoads(leadMapper, tenantId, memberUserIds);
        List<Map<String, Object>> assignments = new ArrayList<>();
        for (Long leadId : leadIds) {
            Long ownerUserId = lowestLoadOwnerUserId(ownerLoads, memberUserIds);
            Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
            assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
            ownerLoads.put(ownerUserId, ownerLoads.get(ownerUserId) + 1L);
            assignments.add(row("leadId", leadId, "ownerUserId", ownerUserId));
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.auto_assigned",
                "自动分配线索 " + leadIds.size() + " 条");
        return row(
                "tenantId", tenantId,
                "assignedCount", assignments.size(),
                "assignments", assignments
        );
    }

    /**
     * 查询当前租户内指定线索的负责人变更历史，普通成员只能查看本人可读线索。
     */
    public List<Map<String, Object>> tenantLeadAssignmentHistory(Long tenantId, Long leadId,
                                                                 Long currentUserId, String roleCode) {
        loadTenantLeadForRead(requireLeadMapper(), tenantId, leadId, currentUserId, roleCode);
        List<LeadAssignmentHistory> histories = requireLeadAssignmentHistoryMapper().selectList(tenantScope(tenantId)
                .leadAssignmentHistoryQuery(leadId)
                .orderByDesc("assigned_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LeadAssignmentHistory history : histories) {
            rows.add(leadAssignmentHistoryRow(history));
        }
        return rows;
    }

    /**
     * 将当前租户内的线索转化为客户，写入客户表后回写线索转化状态。
     */
    public Map<String, Object> convertTenantLead(Long tenantId, Long actorUserId, Long leadId, Map<String, Object> body) {
        ensureCustomerCapacity(tenantId);
        LeadMapper leadMapper = requireLeadMapper();
        CustomerMapper customerMapper = requireCustomerMapper();
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery()
                .eq("id", leadId));
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        if ("converted".equals(lead.getStatus())) {
            throw new IllegalStateException("线索已转化");
        }
        String contactName = optionalString(body.get("contactName"));
        // 客户继承线索的租户、负责人和来源线索，保证 CRM 流转链路可审计。
        Customer customer = new Customer(null, tenantId, lead.getName(), lead.getOwnerUserId(),
                lead.getId(), contactName);
        customerMapper.insert(customer);
        if (contactName != null) {
            // 转化时填写的联系人同步沉淀为客户主要联系人，避免销售转化后还要重复录入基础联系人。
            Contact contact = new Contact(null, tenantId, customer.getId(), contactName,
                    null, null, null, true);
            insertContactWithPrimaryConflictHandling(requireContactMapper(), contact);
            writeTenantAuditLog(tenantId, actorUserId, "contact.created",
                    "线索 " + leadId + " 转客户时新增主要联系人 " + contactName);
        }
        lead.markConverted(customer.getId());
        updateTenantLeadWithinTenant(leadMapper, tenantId, lead);
        closeConvertedLeadPendingTasks(tenantId, actorUserId, leadId);
        createConvertedCustomerFollowTaskIfNeeded(tenantId, actorUserId, lead, customer, body);
        Map<String, Object> data = customerRow(customer);
        data.put("customerId", customer.getId());
        data.put("status", lead.getStatus());
        data.put("actorUserId", actorUserId);
        return data;
    }

    /**
     * 线索转客户后关闭当前线索仍未完成的待办，避免销售工作台继续提示已完成转化的线索。
     */
    private void closeConvertedLeadPendingTasks(Long tenantId, Long actorUserId, Long leadId) {
        FollowTaskMapper mapper = requireFollowTaskMapper();
        List<FollowTask> tasks = mapper.selectList(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "lead")
                .eq("source_id", leadId)
                .eq("status", "pending"));
        int closedCount = 0;
        for (FollowTask task : tasks) {
            if (!isCurrentPendingLeadTask(task, tenantId, leadId)) {
                continue;
            }
            task.close(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(mapper, tenantId, task);
            closedCount++;
        }
        if (closedCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.closed",
                    "线索 " + leadId + " 转客户后关闭未完成跟进任务 " + closedCount + " 条，触发来源=lead.converted");
        }
    }

    /**
     * 线索转客户请求显式设置下次跟进时间时，在新客户上创建承接任务，避免关闭线索任务后销售动作断档。
     */
    private void createConvertedCustomerFollowTaskIfNeeded(Long tenantId, Long actorUserId,
                                                           Lead lead, Customer customer, Map<String, Object> body) {
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        if (nextFollowAt == null || customer.getId() == null) {
            return;
        }
        Long ownerUserId = lead.getOwnerUserId() == null ? actorUserId : lead.getOwnerUserId();
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, tenantId, ownerUserId, "customer", customer.getId(),
                "跟进客户：" + customer.getName(), "线索转客户后自动创建客户后续跟进任务", nextFollowAt);
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.created",
                "线索 " + lead.getId() + " 转客户 " + customer.getId() + " 后创建客户跟进任务，触发来源=lead.converted");
    }

    /**
     * 对 Mapper 返回结果再做业务字段防御校验，避免异常桩或脏数据导致关闭其他租户、其他来源或历史任务。
     */
    private boolean isCurrentPendingLeadTask(FollowTask task, Long tenantId, Long leadId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "lead".equals(task.getSourceType())
                && leadId.equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 在 CRM 写入客户相关数据前执行套餐容量校验，避免业务入口绕过套餐权益限制。
     */
    private void ensureCustomerCapacity(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureCustomerCapacity(tenantId);
        }
    }

    /**
     * 在邀请成员前执行套餐成员容量校验，避免成员管理入口绕过套餐权益限制。
     */
    private void ensureMemberCapacity(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureMemberCapacity(tenantId);
        }
    }

    /**
     * 在线索新增或导入前执行套餐线索容量校验，批量导入按本批数量一次性判断。
     */
    private void ensureLeadCapacity(Long tenantId, int requestedCount) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureLeadCapacity(tenantId, requestedCount);
        }
    }

    /**
     * 校验自定义自动化规则数量，系统内置跟进任务不通过该入口，因此不占用规则额度。
     */
    private void ensureAutomationRuleCapacity(Long tenantId, AutomationRuleMapper mapper) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService == null) {
            return;
        }
        PlanEntitlementService.PlanEntitlement entitlement = entitlementService.currentEntitlement(tenantId);
        Long currentCount = mapper.selectCount(tenantScope(tenantId).automationRuleQuery()
                .eq("status", "active"));
        if ((currentCount == null ? 0L : currentCount) >= entitlement.getAutomationRuleLimit()) {
            throw new IllegalStateException("自动化规则数量已达套餐上限");
        }
    }

    /**
     * 校验当前套餐是否允许导出，导出属于商业权益，不能在功能开关关闭时继续读取数据。
     */
    private void ensureExportFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, "export");
        }
    }

    /**
     * 消费月度导出额度，线索、客户和联系人导出共享同一套餐次数。
     */
    private void consumeMonthlyExportQuota(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.consumeMonthlyExportQuota(tenantId);
        }
    }

    /**
     * 校验当前套餐是否允许访问经营看板，避免未开通套餐继续读取看板数据。
     */
    private void ensureAnalyticsFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, "analytics");
        }
    }

    /**
     * 查询租户客户列表，优先从 crm_customer 表按当前租户读取。
     */
    public List<Map<String, Object>> tenantCustomers(Long tenantId) {
        return tenantCustomers(tenantId, null);
    }

    /**
     * 查询租户客户列表，可在当前租户范围内按客户名称或联系人做关键字搜索。
     */
    public List<Map<String, Object>> tenantCustomers(Long tenantId, String keyword) {
        return tenantCustomers(tenantId, keyword, null, null);
    }

    /**
     * 查询租户客户列表，普通成员只能读取本人负责客户，owner/admin 保留当前租户全量视图。
     */
    public List<Map<String, Object>> tenantCustomers(Long tenantId, String keyword, Long currentUserId, String roleCode) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper != null) {
            QueryWrapper<Customer> query = tenantCustomerQuery(tenantId, keyword,
                    effectiveCrmOwnerScope(currentUserId, roleCode, null)).orderByDesc("created_at");
            List<Customer> persistedCustomers = customerMapper.selectList(query);
            if (persistedCustomers != null && !persistedCustomers.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Customer customer : persistedCustomers) {
                    rows.add(customerRow(customer));
                }
                return rows;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantId", tenantId, "id", 1L, "name", "未来客户", "contactName", "陈总", "owner", "林一"));
        return rows;
    }

    /**
     * 分页查询当前租户客户列表，分页查询仍必须携带 tenant_id 条件，避免翻页时扩大数据范围。
     */
    public Map<String, Object> tenantCustomersPage(Long tenantId, String keyword, long page, long pageSize) {
        return tenantCustomersPage(tenantId, keyword, page, pageSize, null, null);
    }

    /**
     * 分页查询当前租户客户列表，可选优先级筛选只作为当前租户和负责人范围内的附加条件。
     */
    public Map<String, Object> tenantCustomersPage(Long tenantId, String keyword, String priority,
                                                   long page, long pageSize) {
        return tenantCustomersPage(tenantId, keyword, priority, page, pageSize, null, null);
    }

    /**
     * 分页查询当前租户客户，普通成员只能看到本人负责客户，避免通过分页接口扫到同租户他人客户。
     */
    public Map<String, Object> tenantCustomersPage(Long tenantId, String keyword, long page, long pageSize,
                                                   Long currentUserId, String roleCode) {
        return tenantCustomersPage(tenantId, keyword, null, page, pageSize, currentUserId, roleCode);
    }

    /**
     * 分页查询当前租户客户，优先级筛选不能覆盖登录态决定的租户和负责人边界。
     */
    public Map<String, Object> tenantCustomersPage(Long tenantId, String keyword, String priority, long page,
                                                   long pageSize, Long currentUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        long normalizedPage = normalizePageNumber(page);
        long normalizedPageSize = normalizePageSize(pageSize);
        QueryWrapper<Customer> query = tenantCustomerQuery(tenantId, keyword, priority,
                effectiveCrmOwnerScope(currentUserId, roleCode, null)).orderByDesc("created_at");
        Page<Customer> pageResult = customerMapper.selectPage(new Page<Customer>(normalizedPage, normalizedPageSize), query);
        List<Map<String, Object>> records = new ArrayList<>();
        for (Customer customer : pageResult.getRecords()) {
            records.add(customerRow(customer));
        }
        return row(
                "records", records,
                "total", pageResult.getTotal(),
                "page", pageResult.getCurrent(),
                "pageSize", pageResult.getSize()
        );
    }

    /**
     * 导出当前租户客户列表，先校验套餐导出权益，再按租户边界生成 CSV 内容并写入审计。
     */
    public Map<String, Object> exportTenantCustomers(Long tenantId, Long actorUserId) {
        return exportTenantCustomers(tenantId, actorUserId, null);
    }

    /**
     * 导出当前租户客户，非 owner/admin 的导出角色也只能导出本人负责客户。
     */
    public Map<String, Object> exportTenantCustomers(Long tenantId, Long actorUserId, String roleCode) {
        ensureExportFeatureEnabled(tenantId);
        consumeMonthlyExportQuota(tenantId);
        CustomerMapper customerMapper = requireCustomerMapper();
        List<Customer> customers = customerMapper.selectList(tenantCustomerQuery(tenantId, null,
                effectiveCrmOwnerScope(actorUserId, roleCode, null))
                .orderByDesc("created_at"));
        String content = customerExportCsv(customers);
        writeTenantAuditLog(tenantId, actorUserId, "customer.exported",
                "导出客户 " + customers.size() + " 条");
        return row(
                "filename", "customers-" + tenantId + ".csv",
                "content", content,
                "count", customers.size()
        );
    }

    /**
     * 导入当前租户客户 CSV，先完整校验所有行再写入，租户和负责人强制来自服务端登录态。
     */
    @Transactional
    public Map<String, Object> importTenantCustomers(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        CustomerMapper customerMapper = requireCustomerMapper();
        List<Customer> customers = parseCustomerImportCsv(tenantId, actorUserId, content);
        if (customers.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条客户数据");
        }
        try {
            for (Customer customer : customers) {
                customerMapper.insert(customer);
            }
        } catch (RuntimeException ex) {
            // 导入异常只返回业务可理解的通用提示，避免 SQL、驱动堆栈或表结构细节暴露给前端。
            throw new IllegalStateException("客户导入失败，请稍后重试");
        }
        writeTenantAuditLog(tenantId, actorUserId, "customer.imported",
                "导入客户 " + customers.size() + " 条");
        return row(
                "tenantId", tenantId,
                "count", customers.size()
        );
    }

    /**
     * 查询当前租户客户详情，按租户编号和客户编号联合过滤以防止跨企业读取客户资料。
     */
    public Map<String, Object> tenantCustomerDetail(Long tenantId, Long customerId) {
        return tenantCustomerDetail(tenantId, customerId, null, null);
    }

    /**
     * 查询当前租户客户详情，普通成员只能读取本人负责客户，owner/admin 可读取租户内全部客户。
     */
    public Map<String, Object> tenantCustomerDetail(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerForRead(customerMapper, tenantId, customerId, currentUserId, roleCode);
        return customerRow(customer);
    }

    /**
     * 查询客户时间线，先复用客户读取权限守卫，再在当前租户边界内聚合相关真实业务数据。
     */
    public List<Map<String, Object>> tenantCustomerTimeline(Long tenantId, Long customerId,
                                                            Long currentUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerForRead(customerMapper, tenantId, customerId, currentUserId, roleCode);
        List<Map<String, Object>> events = new ArrayList<>();
        addCustomerCreatedTimelineEvent(events, customer);
        addSourceLeadTimelineEvent(events, tenantId, customer);
        addContactTimelineEvents(events, tenantId, customerId);
        addOpportunityTimelineEvents(events, tenantId, customerId);
        addCustomerFollowTaskTimelineEvents(events, tenantId, customerId);
        addCustomerOwnerTimelineEvents(events, tenantId, customerId);
        addCustomerNoteTimelineEvents(events, tenantId, customerId);
        addCustomerScoreTimelineEvents(events, tenantId, customerId);
        addOpportunityStageTimelineEvents(events, tenantId, customerId);
        events.sort(Comparator.comparing(this::timelineOccurredAtForSort).reversed());
        return events;
    }

    /**
     * 查询当前租户客户下的联系人列表，先校验客户归属再读取联系人，避免跨租户串读。
     */
    public List<Map<String, Object>> tenantCustomerContacts(Long tenantId, Long customerId) {
        return tenantCustomerContacts(tenantId, customerId, null, null);
    }

    /**
     * 查询当前租户客户联系人，普通成员必须先通过客户负责人范围校验。
     */
    public List<Map<String, Object>> tenantCustomerContacts(Long tenantId, Long customerId,
                                                            Long currentUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, currentUserId, roleCode);
        List<Contact> contacts = requireContactMapper().selectList(tenantScope(tenantId)
                .contactQuery(customerId)
                .orderByDesc("is_primary")
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Contact contact : contacts) {
            rows.add(contactRow(contact));
        }
        return rows;
    }

    /**
     * 导出当前租户指定客户的联系人 CSV，导出前复用客户归属校验，避免按客户编号跨租户读取联系人。
     */
    public Map<String, Object> exportTenantCustomerContacts(Long tenantId, Long actorUserId, Long customerId) {
        return exportTenantCustomerContacts(tenantId, actorUserId, customerId, null);
    }

    /**
     * 导出客户联系人，非 owner/admin 的导出角色只能导出本人负责客户下的联系人。
     */
    public Map<String, Object> exportTenantCustomerContacts(Long tenantId, Long actorUserId,
                                                            Long customerId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        // 联系人导出先确认客户归属与负责人范围，避免套餐错误遮蔽跨负责人读取拦截结果。
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, actorUserId, roleCode);
        ensureExportFeatureEnabled(tenantId);
        consumeMonthlyExportQuota(tenantId);
        List<Contact> contacts = requireContactMapper().selectList(tenantScope(tenantId)
                .contactQuery(customerId)
                .orderByDesc("is_primary")
                .orderByDesc("created_at"));
        writeTenantAuditLog(tenantId, actorUserId, "contact.exported",
                "客户 " + customerId + " 导出联系人 " + contacts.size() + " 条");
        return row(
                "filename", "customer-" + customerId + "-contacts.csv",
                "content", contactExportCsv(contacts),
                "count", contacts.size()
        );
    }

    /**
     * 导入当前租户指定客户联系人 CSV，先完整校验行数据，再按服务端登录态租户和路径客户编号写入。
     */
    @Transactional
    public Map<String, Object> importTenantCustomerContacts(Long tenantId, Long actorUserId,
                                                            Long customerId, Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        List<Contact> contacts = parseContactImportCsv(tenantId, customerId, content);
        if (contacts.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条联系人数据");
        }
        ContactMapper contactMapper = requireContactMapper();
        try {
            for (Contact contact : contacts) {
                // 主联系人导入必须维持同一客户只有一个主联系人，避免 CSV 批量导入破坏业务展示口径。
                clearOtherPrimaryContactsWhenNeeded(contactMapper, tenantId, customerId, contact.getPrimaryContact());
                insertContactWithPrimaryConflictHandling(contactMapper, contact);
            }
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException(ex);
        } catch (IllegalStateException ex) {
            // 已转换过的业务异常必须原样返回，避免主联系人唯一冲突被通用导入失败覆盖。
            throw ex;
        } catch (RuntimeException ex) {
            // 导入异常只返回业务可理解的通用提示，避免 SQL、驱动堆栈或表结构细节暴露给前端。
            throw new IllegalStateException("联系人导入失败，请稍后重试");
        }
        writeTenantAuditLog(tenantId, actorUserId, "contact.imported",
                "客户 " + customerId + " 导入联系人 " + contacts.size() + " 条");
        return row(
                "tenantId", tenantId,
                "customerId", customerId,
                "count", contacts.size()
        );
    }

    /**
     * 新增当前租户客户联系人，客户归属必须在当前租户内校验通过，前端 tenantId 和 customerId 不参与归属判断。
     */
    @Transactional
    public Map<String, Object> createTenantCustomerContact(Long tenantId, Long actorUserId,
                                                           Long customerId, Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        String name = stringValue(body.get("name"), "联系人姓名不能为空");
        String title = optionalString(body.get("title"));
        String phone = optionalString(body.get("phone"));
        String email = optionalString(body.get("email"));
        Boolean primaryContact = optionalBooleanValue(body.get("primary"));
        ContactMapper contactMapper = requireContactMapper();
        clearOtherPrimaryContactsWhenNeeded(contactMapper, tenantId, customerId, primaryContact);
        Contact contact = new Contact(null, tenantId, customerId, name, title, phone, email, primaryContact);
        insertContactWithPrimaryConflictHandling(contactMapper, contact);
        writeTenantAuditLog(tenantId, actorUserId, "contact.created",
                "客户 " + customerId + " 新增联系人 " + name);
        return contactRow(contact);
    }

    /**
     * 编辑当前租户客户联系人，客户和联系人都必须先在当前租户边界内命中，避免前端伪造编号跨租户更新。
     */
    @Transactional
    public Map<String, Object> updateTenantCustomerContact(Long tenantId, Long actorUserId,
                                                           Long customerId, Long contactId,
                                                           Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        ContactMapper contactMapper = requireContactMapper();
        Contact contact = loadTenantCustomerContactWithinTenant(contactMapper, tenantId, customerId, contactId);
        String name = stringValue(body.get("name"), "联系人姓名不能为空");
        String title = optionalString(body.get("title"));
        String phone = optionalString(body.get("phone"));
        String email = optionalString(body.get("email"));
        Boolean primaryContact = optionalBooleanValue(body.get("primary"));
        clearOtherPrimaryContactsWhenNeeded(contactMapper, tenantId, customerId, primaryContact);
        contact.updateBasicInfo(name, title, phone, email, primaryContact);
        updateContactWithPrimaryConflictHandling(contactMapper, tenantId, customerId, contact);
        writeTenantAuditLog(tenantId, actorUserId, "contact.updated",
                "客户 " + customerId + " 更新联系人 " + contactId + " 为 " + name);
        return contactRow(contact);
    }

    /**
     * 删除当前租户客户联系人，删除条件同时包含租户、客户和联系人编号，避免只按全局 ID 误删。
     */
    @Transactional
    public Map<String, Object> deleteTenantCustomerContact(Long tenantId, Long actorUserId,
                                                           Long customerId, Long contactId) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        ContactMapper contactMapper = requireContactMapper();
        Contact contact = loadTenantCustomerContactWithinTenant(contactMapper, tenantId, customerId, contactId);
        int deleted = contactMapper.delete(contactIdentityQuery(tenantId, customerId, contactId));
        if (deleted <= 0) {
            throw new IllegalStateException("联系人删除失败，请稍后重试");
        }
        writeTenantAuditLog(tenantId, actorUserId, "contact.deleted",
                "客户 " + customerId + " 删除联系人 " + contact.getName());
        return row(
                "tenantId", tenantId,
                "customerId", customerId,
                "contactId", contactId,
                "deleted", true
        );
    }

    /**
     * 直接新增当前租户客户，写入前校验套餐客户容量和负责人归属，避免绕过线索转化流程造成越权数据。
     */
    public Map<String, Object> createTenantCustomer(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "客户名称不能为空");
        String contactName = optionalString(body.get("contactName"));
        String priority = normalizeCustomerPriority(body.get("priority"));
        Long ownerUserId = optionalLongValue(body.get("ownerUserId"), actorUserId);
        ensureCustomerCapacity(tenantId);
        ensureAssignableTenantMember(tenantId, ownerUserId);
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = new Customer(null, tenantId, name, ownerUserId, null, contactName);
        customer.updatePriority(priority);
        customerMapper.insert(customer);
        writeTenantAuditLog(tenantId, actorUserId, "customer.created",
                "新增客户 " + customer.getId() + "，名称=" + name + "，联系人=" + contactName
                        + "，负责人=" + ownerUserId + "，优先级=" + priority);
        return customerRow(customer);
    }

    /**
     * 编辑当前租户客户资料，按租户和客户编号查询后更新，负责人必须属于当前企业。
     */
    public Map<String, Object> updateTenantCustomer(Long tenantId, Long actorUserId, Long customerId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "客户名称不能为空");
        String contactName = optionalString(body.get("contactName"));
        String priority = normalizeCustomerPriority(body.get("priority"));
        Long ownerUserId = longValue(body.get("ownerUserId"), "负责人不能为空");
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        ensureAssignableTenantMember(tenantId, ownerUserId);
        Long previousOwnerUserId = customer.getOwnerUserId();
        int oldScore = currentCustomerScore(customer);
        String oldLevel = customerScoreLevel(oldScore);
        String previousPriority = customerPriority(customer);
        customer.updateBasicInfo(name, contactName);
        customer.updatePriority(priority);
        customer.assignOwner(ownerUserId);
        updateTenantCustomerWithinTenant(customerMapper, tenantId, customer);
        recordCustomerOwnerHistoryIfChanged(tenantId, actorUserId, customerId, previousOwnerUserId, ownerUserId);
        recordCustomerScoreHistoryIfChanged(tenantId, actorUserId, customer, oldScore, oldLevel,
                customerScoreChangeReason(previousPriority, customerPriority(customer)));
        writeTenantAuditLog(tenantId, actorUserId, "customer.updated",
                "客户 " + customerId + " 更新为名称=" + name + "，联系人=" + contactName
                        + "，负责人=" + ownerUserId + "，优先级=" + priority);
        return customerRow(customer);
    }

    /**
     * 新增客户内部备注，先复用客户读取权限守卫，确保只有 owner/admin 或客户负责人能沉淀协作内容。
     */
    public Map<String, Object> createTenantCustomerNote(Long tenantId, Long actorUserId,
                                                        String roleCode, Long customerId,
                                                        Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, actorUserId, roleCode);
        String content = stringValue(body.get("content"), "备注内容不能为空");
        CustomerNote note = new CustomerNote(null, tenantId, customerId, actorUserId, content);
        requireCustomerNoteMapper().insert(note);
        writeTenantAuditLog(tenantId, actorUserId, "customer.note_created",
                "客户 " + customerId + " 新增内部备注");
        return customerNoteRow(note);
    }

    /**
     * 删除当前租户内直接新增客户，来源线索客户保留以避免破坏线索转化追溯链路。
     */
    public Map<String, Object> deleteTenantCustomer(Long tenantId, Long actorUserId, Long customerId) {
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        if (customer.getSourceLeadId() != null) {
            throw new IllegalStateException("来源线索客户不允许直接删除");
        }
        deleteTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        writeTenantAuditLog(tenantId, actorUserId, "customer.deleted", "客户 " + customerId + " 已删除");
        return row("customerId", customerId, "tenantId", tenantId, "deleted", true);
    }

    /**
     * 查询当前租户销售商机列表，普通成员只能看到本人负责商机，owner/admin 可看当前租户全部商机。
     */
    public List<Map<String, Object>> tenantOpportunities(Long tenantId, String stage, String status,
                                                         Long requestedOwnerUserId, Integer minAmountCent,
                                                         Integer maxAmountCent, String expectedCloseStart,
                                                         String expectedCloseEnd, Long currentUserId, String roleCode) {
        ensurePaidCrmFeatureEnabled(tenantId);
        OpportunityMapper mapper = requireOpportunityMapper();
        QueryWrapper<Opportunity> query = tenantOpportunityQuery(tenantId, stage, status,
                effectiveCrmOwnerScope(currentUserId, roleCode, requestedOwnerUserId),
                minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd).orderByDesc("updated_at");
        List<Opportunity> opportunities = mapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            rows.add(opportunityRow(opportunity));
        }
        return rows;
    }

    /**
     * 创建当前租户销售商机，客户归属、负责人和套餐层级都由服务端校验。
     */
    public Map<String, Object> createTenantOpportunity(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        ensurePaidCrmFeatureEnabled(tenantId);
        CustomerMapper customerMapper = requireCustomerMapper();
        Long customerId = longValue(body.get("customerId"), "客户不能为空");
        Customer customer = loadTenantCustomerForRead(customerMapper, tenantId, customerId, actorUserId, roleCode);
        String name = stringValue(body.get("name"), "商机名称不能为空");
        Integer amountCent = nonNegativeIntValue(body.get("amountCent"), "预计金额不能为空", "预计金额不能小于 0");
        String stage = normalizeOpportunityStage(body.get("stage"));
        LocalDate expectedCloseDate = optionalLocalDate(body.get("expectedCloseDate"), "预计成交日期格式必须是 yyyy-MM-dd");
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        Long ownerUserId = optionalLongValue(body.get("ownerUserId"), customer.getOwnerUserId());
        if (!canReadAllCrm(roleCode)) {
            // 普通成员只能为自己负责的客户创建本人商机，避免通过 ownerUserId 把商机写给其他成员。
            ownerUserId = actorUserId;
        }
        ensureAssignableTenantMember(tenantId, ownerUserId);
        Opportunity opportunity = new Opportunity(null, tenantId, customerId, name, ownerUserId,
                amountCent, stage, expectedCloseDate, nextFollowAt);
        requireOpportunityMapper().insert(opportunity);
        createOpportunityFollowTaskIfNeeded(opportunity);
        writeTenantAuditLog(tenantId, actorUserId, "opportunity.created",
                "客户 " + customerId + " 新增商机 " + name + "，阶段=" + stage);
        return opportunityRow(opportunity);
    }

    /**
     * 为仍需跟进的商机创建自动待办，任务归属完全继承已校验的商机数据。
     */
    private void createOpportunityFollowTaskIfNeeded(Opportunity opportunity) {
        LocalDateTime dueAt = opportunityFollowTaskDueAt(opportunity);
        if (!"open".equals(opportunity.getStatus()) || dueAt == null) {
            return;
        }
        FollowTask task = new FollowTask(null, opportunity.getTenantId(), opportunity.getOwnerUserId(),
                "opportunity", opportunity.getId(), "跟进商机：" + opportunity.getName(),
                opportunityFollowTaskContent(opportunity), dueAt);
        requireFollowTaskMapper().insert(task);
    }

    /**
     * 同步商机当前待完成任务，避免改期后工作台继续展示旧计划。
     */
    private void syncOpportunityFollowTask(Opportunity opportunity) {
        FollowTask pendingTask = pendingOpportunityFollowTask(opportunity);
        LocalDateTime dueAt = opportunityFollowTaskDueAt(opportunity);
        if (!"open".equals(opportunity.getStatus()) || dueAt == null) {
            closePendingOpportunityFollowTask(pendingTask);
            return;
        }
        if (pendingTask == null) {
            createOpportunityFollowTaskIfNeeded(opportunity);
            return;
        }
        pendingTask.reschedule(dueAt, LocalDateTime.now());
        updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), opportunity.getTenantId(), pendingTask);
    }

    /**
     * 计算商机自动待办时间，优先使用显式下次跟进；近期预计成交但未填跟进计划时自动提前一天承接。
     */
    private LocalDateTime opportunityFollowTaskDueAt(Opportunity opportunity) {
        if (opportunity.getNextFollowAt() != null) {
            return opportunity.getNextFollowAt();
        }
        LocalDate expectedCloseDate = opportunity.getExpectedCloseDate();
        if (expectedCloseDate == null) {
            return null;
        }
        LocalDate today = LocalDate.now();
        if (expectedCloseDate.isBefore(today) || expectedCloseDate.isAfter(today.plusDays(7))) {
            return null;
        }
        LocalDate followDate = expectedCloseDate.minusDays(1);
        if (followDate.isBefore(today)) {
            followDate = today;
        }
        return followDate.atTime(18, 0);
    }

    /**
     * 生成商机自动待办说明，区分显式跟进计划和预计成交日期承接，便于销售理解任务来源。
     */
    private String opportunityFollowTaskContent(Opportunity opportunity) {
        if (opportunity.getNextFollowAt() != null) {
            return "商机下次跟进时间自动生成";
        }
        return "系统根据近期预计成交日期自动生成，请在成交日前确认推进状态。预计成交日期="
                + opportunity.getExpectedCloseDate();
    }

    /**
     * 读取当前租户商机关联的待完成任务，自动化同步不得触碰历史状态任务。
     */
    private FollowTask pendingOpportunityFollowTask(Opportunity opportunity) {
        FollowTask task = requireFollowTaskMapper().selectOne(tenantScope(opportunity.getTenantId()).followTaskQuery()
                .eq("source_type", "opportunity")
                .eq("source_id", opportunity.getId())
                .eq("status", "pending"));
        if (!isCurrentPendingOpportunityTask(task, opportunity)) {
            return null;
        }
        return task;
    }

    /**
     * 校验商机自动待办确实属于当前租户和当前商机，防止异常 Mapper 返回值被后续同步流程直接改写。
     */
    private boolean isCurrentPendingOpportunityTask(FollowTask task, Opportunity opportunity) {
        return task != null
                && opportunity != null
                && opportunity.getTenantId().equals(task.getTenantId())
                && "opportunity".equals(task.getSourceType())
                && opportunity.getId().equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 关闭商机当前待办，不影响已完成和已关闭的历史记录。
     */
    private void closePendingOpportunityFollowTask(FollowTask pendingTask) {
        if (pendingTask == null) {
            return;
        }
        pendingTask.close(LocalDateTime.now());
        updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), pendingTask.getTenantId(), pendingTask);
    }

    /**
     * 更新当前租户销售商机阶段，赢单和输单会进入关闭状态，其他阶段保持推进中。
     */
    public Map<String, Object> updateTenantOpportunityStage(Long tenantId, Long actorUserId,
                                                            String roleCode, Long opportunityId, Map<String, Object> body) {
        ensurePaidCrmFeatureEnabled(tenantId);
        Opportunity opportunity = loadTenantOpportunityForRead(requireOpportunityMapper(), tenantId,
                opportunityId, actorUserId, roleCode);
        String stage = normalizeOpportunityStage(body.get("stage"));
        String status = opportunityStatusForStage(stage);
        String lossReason = normalizeOpportunityLossReason(firstPresent(body, "lossReason", "reason"));
        String previousStage = opportunity.getStage();
        opportunity.changeStage(stage, status, lossReason);
        updateTenantOpportunityWithinTenant(requireOpportunityMapper(), tenantId, opportunity);
        recordOpportunityStageHistoryIfChanged(tenantId, actorUserId, opportunity, previousStage, stage);
        syncOpportunityFollowTask(opportunity);
        writeTenantAuditLog(tenantId, actorUserId, "opportunity.stage_changed",
                "商机 " + opportunityId + " 阶段更新为 " + stage);
        return opportunityRow(opportunity);
    }

    /**
     * 编辑当前租户商机基础字段，租户、客户和负责人沿用原商机记录，避免前端伪造归属。
     */
    public Map<String, Object> updateTenantOpportunity(Long tenantId, Long actorUserId,
                                                       String roleCode, Long opportunityId, Map<String, Object> body) {
        ensurePaidCrmFeatureEnabled(tenantId);
        Opportunity opportunity = loadTenantOpportunityForRead(requireOpportunityMapper(), tenantId,
                opportunityId, actorUserId, roleCode);
        String name = stringValue(body.get("name"), "商机名称不能为空");
        Integer amountCent = nonNegativeIntValue(body.get("amountCent"), "预计金额不能为空", "预计金额不能小于 0");
        String stage = normalizeOpportunityStage(body.get("stage"));
        String status = opportunityStatusForStage(stage);
        String lossReason = normalizeOpportunityLossReason(firstPresent(body, "lossReason", "reason"));
        LocalDate expectedCloseDate = optionalLocalDate(body.get("expectedCloseDate"), "预计成交日期格式必须是 yyyy-MM-dd");
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        String previousStage = opportunity.getStage();
        opportunity.updateBasicInfo(name, amountCent, stage, status, expectedCloseDate, nextFollowAt, lossReason);
        updateTenantOpportunityWithinTenant(requireOpportunityMapper(), tenantId, opportunity);
        recordOpportunityStageHistoryIfChanged(tenantId, actorUserId, opportunity, previousStage, stage);
        syncOpportunityFollowTask(opportunity);
        writeTenantAuditLog(tenantId, actorUserId, "opportunity.updated",
                "编辑商机 " + opportunityId + "，阶段=" + stage);
        return opportunityRow(opportunity);
    }

    /**
     * 创建独立跟进任务，租户来自登录态，普通销售只能给自己创建任务。
     */
    public Map<String, Object> createTenantFollowTask(Long tenantId, Long actorUserId,
                                                      String roleCode, Map<String, Object> body) {
        String sourceType = normalizeFollowTaskSourceType(body.get("sourceType"));
        Long sourceId = "manual".equals(sourceType) ? null : optionalLongValue(body.get("sourceId"), null);
        String title = stringValue(body.get("title"), "任务标题不能为空");
        String content = optionalString(body.get("content"));
        LocalDateTime dueAt = optionalLocalDateTime(body.get("dueAt"), "截止时间格式无效");
        if (dueAt == null) {
            throw new IllegalArgumentException("截止时间不能为空");
        }
        Long ownerUserId = optionalLongValue(body.get("ownerUserId"), actorUserId);
        if (!canReadAllCrm(roleCode)) {
            // 普通销售只能为自己创建跟进任务，避免通过 ownerUserId 伪造团队任务。
            ownerUserId = actorUserId;
        }
        ensureAssignableTenantMember(tenantId, ownerUserId);
        FollowTask task = new FollowTask(null, tenantId, ownerUserId, sourceType, sourceId, title, content, dueAt);
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.created",
                "新增跟进任务 " + title + "，负责人=" + ownerUserId);
        return followTaskRow(task);
    }

    /**
     * 为长期未跟进客户批量生成客户来源跟进任务，按当前角色可见范围处理并跳过已有待办的客户。
     */
    public Map<String, Object> createStaleCustomerFollowTasks(Long tenantId, Long actorUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        FollowTaskMapper followTaskMapper = requireFollowTaskMapper();
        Long ownerScope = effectiveCrmOwnerScope(actorUserId, roleCode, null);
        List<Customer> customers = filterCurrentOwnerCustomers(
                customerMapper.selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        TenantCrmSetting crmSetting = loadTenantCrmSetting(tenantId);
        int staleCustomerThresholdDays = crmSetting.getStaleCustomerDays() == null
                ? DEFAULT_STALE_CUSTOMER_DAYS
                : crmSetting.getStaleCustomerDays();
        int createdCount = 0;
        int skippedCount = 0;
        List<Long> createdCustomerIds = new ArrayList<>();
        for (Customer customer : customers) {
            Map<String, Object> activity = customerActivitySummary(customer, staleCustomerThresholdDays);
            if (!"stale".equals(activity.get("activityStatus"))) {
                continue;
            }
            if (customer.getOwnerUserId() == null || hasPendingCustomerFollowTask(tenantId, customer.getId())) {
                // 已有未完成客户任务时不再重复生成，避免销售工作台出现多条同客户待办。
                skippedCount++;
                continue;
            }
            FollowTask task = new FollowTask(null, tenantId, customer.getOwnerUserId(), "customer", customer.getId(),
                    "跟进长期未跟进客户：" + customer.getName(),
                    "系统根据长期未跟进客户提醒自动生成，请尽快重新推进客户关系。",
                    LocalDateTime.now().plusDays(1));
            followTaskMapper.insert(task);
            createdCount++;
            createdCustomerIds.add(customer.getId());
        }
        if (createdCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.stale_customer_created",
                    "为长期未跟进客户生成跟进任务 " + createdCount + " 条");
        }
        recordAutomationExecutionLog(tenantId, "stale_customer_follow_task", "长期未跟进客户跟进任务",
                "manual", "success", createdCount, skippedCount,
                "长期未跟进阈值=" + staleCustomerThresholdDays + "天");
        return row("createdCount", createdCount, "skippedCount", skippedCount,
                "staleCustomerThresholdDays", staleCustomerThresholdDays,
                "createdCustomerIds", createdCustomerIds);
    }

    /**
     * 查询当前租户重点客户视图，只返回当前角色可见范围内的 high/vip 客户，并补充推进中商机摘要。
     */
    public List<Map<String, Object>> tenantPriorityCustomers(Long tenantId, Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        List<Customer> customers = filterCurrentOwnerCustomers(
                requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper().selectList(
                tenantOpportunityQuery(tenantId, null, null, ownerScope, null, null, null, null)), tenantId, ownerScope);
        int staleCustomerThresholdDays = staleCustomerThresholdDays(tenantId);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            String priority = customerPriority(customer);
            if (!"vip".equals(priority) && !"high".equals(priority)) {
                continue;
            }
            Map<String, Object> opportunitySummary = priorityCustomerOpportunitySummary(customer, opportunities);
            Map<String, Object> row = customerRow(customer, staleCustomerThresholdDays,
                    safeLong(opportunitySummary.get("openOpportunityAmountCent")));
            row.putAll(opportunitySummary);
            rows.add(row);
        }
        rows.sort((left, right) -> priorityCustomerSortScore(right) - priorityCustomerSortScore(left));
        return rows;
    }

    /**
     * 为重点客户生成客户来源跟进任务，跳过已有待办客户，避免同一重点客户被重复提醒。
     */
    public Map<String, Object> createPriorityCustomerFollowTasks(Long tenantId, Long actorUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(actorUserId, roleCode, null);
        List<Customer> customers = filterCurrentOwnerCustomers(
                requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        int createdCount = 0;
        int skippedCount = 0;
        List<Long> createdCustomerIds = new ArrayList<>();
        for (Customer customer : customers) {
            String priority = customerPriority(customer);
            if (!"vip".equals(priority) && !"high".equals(priority)) {
                continue;
            }
            if (customer.getOwnerUserId() == null || hasPendingCustomerFollowTask(tenantId, customer.getId())) {
                // 重点客户已存在待办时只计入跳过，避免销售工作台出现重复客户任务。
                skippedCount++;
                continue;
            }
            Map<String, Object> activity = customerActivitySummary(customer);
            int score = customerScore(customer, safeLong(activity.get("unfollowedDays")),
                    customerOpenOpportunityAmountCent(customer));
            FollowTask task = new FollowTask(null, tenantId, customer.getOwnerUserId(), "customer", customer.getId(),
                    "跟进重点客户：" + customer.getName(),
                    "系统根据客户优先级和客户评分自动生成，客户评分=" + score + "（" + customerScoreLevel(score)
                            + "），请优先确认客户推进状态。",
                    LocalDateTime.now().plusDays(1).withHour(18).withMinute(0).withSecond(0).withNano(0));
            requireFollowTaskMapper().insert(task);
            createdCount++;
            createdCustomerIds.add(customer.getId());
        }
        if (createdCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.priority_customer_created",
                    "为重点客户生成跟进任务 " + createdCount + " 条");
        }
        recordAutomationExecutionLog(tenantId, "priority_customer_follow_task", "重点客户跟进任务",
                "manual", "success", createdCount, skippedCount, "重点客户任务生成");
        return row("createdCount", createdCount, "skippedCount", skippedCount,
                "createdCustomerIds", createdCustomerIds);
    }

    /**
     * 查询当前租户自动化执行记录，供销售工作台展示任务生成结果和跳过数量。
     */
    public List<Map<String, Object>> tenantAutomationExecutionLogs(Long tenantId, String ruleCode) {
        if (automationExecutionLogMapper == null) {
            return new ArrayList<>();
        }
        QueryWrapper<AutomationExecutionLog> query = tenantScope(tenantId).automationExecutionLogQuery()
                .orderByDesc("executed_at");
        String normalizedRuleCode = optionalString(ruleCode);
        if (normalizedRuleCode != null) {
            query.eq("rule_code", normalizedRuleCode);
        }
        List<AutomationExecutionLog> logs = automationExecutionLogMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (AutomationExecutionLog log : logs) {
            if (log != null && tenantId.equals(log.getTenantId())
                    && (normalizedRuleCode == null || normalizedRuleCode.equals(log.getRuleCode()))) {
                rows.add(automationExecutionLogRow(log));
            }
        }
        return rows;
    }

    /**
     * 查询当前租户跟进任务，普通销售只能读取本人任务，owner/admin 可按负责人筛选团队任务。
     */
    public List<Map<String, Object>> tenantFollowTasks(Long tenantId, Long currentUserId, String roleCode,
                                                       String scope, Long ownerUserId) {
        QueryWrapper<FollowTask> query = tenantFollowTaskQuery(tenantId, scope,
                effectiveCrmOwnerScope(currentUserId, roleCode, ownerUserId));
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FollowTask task : tasks) {
            rows.add(followTaskRow(task));
        }
        rows.sort(this::compareFollowTaskPriority);
        return rows;
    }

    /**
     * 完成当前租户内的跟进任务，完成范围同时受租户和负责人数据权限限制。
     */
    public Map<String, Object> completeTenantFollowTask(Long tenantId, Long actorUserId,
                                                        String roleCode, Long taskId) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        if (!"completed".equals(task.getStatus())) {
            task.complete(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.completed",
                    "完成跟进任务 " + taskId + "，标题=" + task.getTitle());
        }
        return followTaskRow(task);
    }

    /**
     * 延期当前租户跟进任务，延期只接受明确的新截止时间，并保持任务处于待完成状态。
     */
    public Map<String, Object> postponeTenantFollowTask(Long tenantId, Long actorUserId,
                                                        String roleCode, Long taskId, Map<String, Object> body) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        LocalDateTime dueAt = optionalLocalDateTime(body.get("dueAt"), "截止时间格式无效");
        if (dueAt == null) {
            throw new IllegalArgumentException("截止时间不能为空");
        }
        if (dueAt.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("延期时间不能早于当前时间");
        }
        task.postpone(dueAt, LocalDateTime.now());
        updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.postponed",
                "延期跟进任务 " + taskId + "，新截止时间=" + dueAt);
        return followTaskRow(task);
    }

    /**
     * 关闭当前租户跟进任务，关闭后不再计入今日待办和逾期风险。
     */
    public Map<String, Object> closeTenantFollowTask(Long tenantId, Long actorUserId,
                                                     String roleCode, Long taskId) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        if (!"closed".equals(task.getStatus())) {
            task.close(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.closed",
                    "关闭跟进任务 " + taskId + "，标题=" + task.getTitle());
        }
        return followTaskRow(task);
    }

    /**
     * 重开当前租户跟进任务，重新进入 pending 状态并清理完成时间。
     */
    public Map<String, Object> reopenTenantFollowTask(Long tenantId, Long actorUserId,
                                                      String roleCode, Long taskId) {
        FollowTask task = loadTenantFollowTaskForRead(requireFollowTaskMapper(), tenantId, taskId, actorUserId, roleCode);
        if (!"pending".equals(task.getStatus())) {
            task.reopen(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), tenantId, task);
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.reopened",
                    "重开跟进任务 " + taskId + "，标题=" + task.getTitle());
        }
        return followTaskRow(task);
    }

    /**
     * 查询销售工作台，按套餐返回基础漏斗或专业版分析指标，帮助企业判断销售推进质量。
     */
    public Map<String, Object> tenantSalesWorkbench(Long tenantId, Long currentUserId, String roleCode) {
        Plan plan = ensurePaidCrmFeatureEnabled(tenantId);
        OpportunityMapper mapper = requireOpportunityMapper();
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        List<Opportunity> opportunities = mapper.selectList(tenantOpportunityQuery(tenantId, null, null, ownerScope,
                null, null, null, null));
        TenantCrmSetting crmSetting = loadTenantCrmSetting(tenantId);
        int staleCustomerThresholdDays = crmSetting.getStaleCustomerDays() == null
                ? DEFAULT_STALE_CUSTOMER_DAYS
                : crmSetting.getStaleCustomerDays();
        List<Map<String, Object>> staleCustomers = workbenchStaleCustomerRows(tenantId, ownerScope, staleCustomerThresholdDays);
        List<Map<String, Object>> salesTrend = workbenchSalesTrendRows(tenantId, ownerScope);
        List<Map<String, Object>> stageRows = opportunityStageRows(opportunities);
        List<Map<String, Object>> followRows = workbenchFollowRows(tenantId, currentUserId, roleCode, opportunities);
        List<Map<String, Object>> memberGoalBreakdown = workbenchMemberGoalBreakdown(tenantId, opportunities, ownerScope);
        Map<String, Object> data = row(
                "planCode", plan.getCode(),
                "planName", plan.getName(),
                "professionalAnalytics", plan.isAnalyticsEnabled(),
                "stageStats", stageRows,
                "todayFollows", followRows,
                "staleCustomerCount", staleCustomers.size(),
                "staleCustomerThresholdDays", staleCustomerThresholdDays,
                "dueSoonTaskHours", safeDueSoonTaskHours(crmSetting),
                "opportunityCloseReminderDays", safeOpportunityCloseReminderDays(crmSetting),
                "customerPriorityScoreWeight", safeCustomerPriorityScoreWeight(crmSetting),
                "customerUnfollowedScoreWeight", safeCustomerUnfollowedScoreWeight(crmSetting),
                "customerOpportunityScoreWeight", safeCustomerOpportunityScoreWeight(crmSetting),
                "staleCustomers", staleCustomers,
                "salesTrend", salesTrend,
                "salesGoal", workbenchSalesGoalSummary(tenantId, opportunities, ownerScope),
                "memberGoalBreakdown", memberGoalBreakdown,
                "targetWarningSummary", workbenchTargetWarningSummary(memberGoalBreakdown),
                "priorityCustomerSummary", workbenchPriorityCustomerSummary(tenantId, ownerScope),
                "crmRiskSummary", workbenchCrmRiskSummary(tenantId, ownerScope, opportunities,
                        staleCustomers, staleCustomerThresholdDays),
                "expectedRevenue", workbenchExpectedRevenueSummary(opportunities, tenantId, ownerScope),
                "expectedRevenueTrend", workbenchExpectedRevenueTrendRows(opportunities, tenantId, ownerScope),
                "openAmountCent", sumOpenOpportunityAmount(opportunities),
                "openCount", countOpenOpportunities(opportunities)
        );
        if (plan.isAnalyticsEnabled()) {
            data.put("ownerStats", opportunityOwnerRows(opportunities));
            data.put("overdueCount", countOverdueOpportunities(opportunities));
            data.put("wonAmountCent", sumWonOpportunityAmount(opportunities));
        }
        return data;
    }

    /**
     * 查询专业版老板看板汇总，指标按当前登录态租户和最小负责人范围聚合，不接受前端传入租户编号。
     */
    public Map<String, Object> tenantBossDashboardSummary(Long tenantId, Long currentUserId, String roleCode) {
        Plan plan = ensureBossDashboardEnabled(tenantId);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        List<Lead> leads = requireLeadMapper().selectList(tenantLeadQuery(tenantId, null, ownerScope));
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(bossDashboardFollowTaskQuery(tenantId, ownerScope));
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(tenantOpportunityQuery(tenantId,
                null, null, ownerScope, null, null, null, null));
        return row(
                "planCode", plan.getCode(),
                "planName", plan.getName(),
                "todayNewLeadCount", countTodayNewLeads(leads, tenantId, ownerScope),
                "todayFollowedCount", countTodayCompletedFollowTasks(tasks, tenantId, ownerScope),
                "overdueFollowCount", countOverdueFollowTasks(tasks, tenantId, ownerScope),
                "monthWonAmountCent", sumMonthWonOpportunityAmount(opportunities, tenantId, ownerScope),
                "monthExpectedAmountCent", sumMonthExpectedOpportunityAmount(opportunities, tenantId, ownerScope),
                "highRiskOpportunityCount", countHighRiskOpportunities(opportunities, tenantId, ownerScope)
        );
    }

    /**
     * 查询专业版老板看板成员排行，owner/admin 看当前租户 active 成员，普通成员只看本人范围。
     */
    public List<Map<String, Object>> tenantBossDashboardMemberRanking(Long tenantId, Long currentUserId, String roleCode) {
        ensureBossDashboardEnabled(tenantId);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        Map<Long, Map<String, Object>> ownerRows = bossDashboardOwnerRows(tenantId, ownerScope);
        List<Lead> leads = requireLeadMapper().selectList(tenantLeadQuery(tenantId, null, ownerScope));
        List<Customer> customers = requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, null, ownerScope));
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(bossDashboardFollowTaskQuery(tenantId, ownerScope));
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(tenantOpportunityQuery(tenantId,
                null, null, ownerScope, null, null, null, null));
        fillBossDashboardLeadCounts(ownerRows, leads, tenantId, ownerScope);
        fillBossDashboardCustomerCounts(ownerRows, customers, tenantId, ownerScope);
        fillBossDashboardFollowCounts(ownerRows, tasks, tenantId, ownerScope);
        fillBossDashboardOpportunityAmounts(ownerRows, opportunities, tenantId, ownerScope);
        fillBossDashboardTargetStats(ownerRows, opportunities, tenantId, ownerScope);
        return new ArrayList<>(ownerRows.values());
    }

    /**
     * 查询专业版老板看板转化统计，按当前租户和可见负责人范围计算漏斗与来源渠道转化率。
     */
    public Map<String, Object> tenantBossDashboardConversionStats(Long tenantId, Long currentUserId, String roleCode) {
        ensureBossDashboardEnabled(tenantId);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        List<Lead> leads = filterCurrentOwnerLeads(requireLeadMapper().selectList(
                tenantLeadQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        List<Customer> customers = filterCurrentOwnerCustomers(requireCustomerMapper().selectList(
                tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper().selectList(
                tenantOpportunityQuery(tenantId, null, null, ownerScope, null, null, null, null)), tenantId, ownerScope);
        int leadCount = leads.size();
        int convertedLeadCount = countConvertedLeads(leads);
        int customerCount = customers.size();
        int opportunityCustomerCount = countOpportunityCustomers(opportunities);
        int opportunityCount = opportunities.size();
        int wonOpportunityCount = countWonOpportunities(opportunities);
        return row(
                "leadCount", leadCount,
                "convertedLeadCount", convertedLeadCount,
                "leadToCustomerRate", percent(convertedLeadCount, leadCount),
                "customerCount", customerCount,
                "opportunityCustomerCount", opportunityCustomerCount,
                "customerToOpportunityRate", percent(opportunityCustomerCount, customerCount),
                "opportunityCount", opportunityCount,
                "wonOpportunityCount", wonOpportunityCount,
                "winRate", percent(wonOpportunityCount, opportunityCount),
                "stageStats", opportunityStageRows(opportunities),
                "sourceStats", leadSourceConversionRows(leads)
        );
    }

    /**
     * 查询专业版老板看板输单原因统计，按当前租户和可见负责人范围聚合输单商机。
     */
    public List<Map<String, Object>> tenantBossDashboardLossReasonStats(Long tenantId, Long currentUserId, String roleCode) {
        ensureBossDashboardEnabled(tenantId);
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        List<Opportunity> opportunities = filterCurrentOwnerOpportunities(requireOpportunityMapper().selectList(
                tenantOpportunityQuery(tenantId, null, "lost", ownerScope, null, null, null, null)), tenantId, ownerScope);
        return lossReasonRows(opportunities);
    }

    /**
     * 将线索实体转换为租户 CRM 列表字段，保留负责人编号用于后续权限和分配展示。
     */
    private Map<String, Object> leadRow(Lead lead) {
        Map<String, Object> data = row(
                "id", lead.getId(),
                "tenantId", lead.getTenantId(),
                "name", lead.getName(),
                "source", lead.getSource(),
                "phone", lead.getPhone(),
                "email", lead.getEmail(),
                "ownerUserId", lead.getOwnerUserId(),
                "status", lead.getStatus(),
                "convertedCustomerId", lead.getConvertedCustomerId(),
                "createdAt", lead.getCreatedAt(),
                "unassigned", lead.getOwnerUserId() == null
        );
        data.putAll(leadFollowSummary(lead));
        return data;
    }

    /**
     * 将自定义自动化规则转换为接口字段，只返回规则配置和状态，不暴露内部执行细节。
     */
    private Map<String, Object> automationRuleRow(AutomationRule rule) {
        return row(
                "id", rule.getId(),
                "tenantId", rule.getTenantId(),
                "name", rule.getName(),
                "triggerType", rule.getTriggerType(),
                "actionType", rule.getActionType(),
                "status", rule.getStatus(),
                "createdBy", rule.getCreatedBy(),
                "createdAt", rule.getCreatedAt()
        );
    }

    /**
     * 将线索跟进记录转换为租户 CRM 展示字段，保留跟进人用于后续审计和协作查看。
     */
    private Map<String, Object> leadFollowRecordRow(LeadFollowRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "leadId", record.getLeadId(),
                "actorUserId", record.getActorUserId(),
                "followType", record.getFollowType(),
                "content", record.getContent(),
                "followedAt", record.getFollowedAt()
        );
    }

    /**
     * 将线索负责人变更历史转换为前端展示字段，并补充负责人和操作人姓名。
     */
    private Map<String, Object> leadAssignmentHistoryRow(LeadAssignmentHistory history) {
        return row(
                "id", history.getId(),
                "tenantId", history.getTenantId(),
                "leadId", history.getLeadId(),
                "fromOwnerUserId", history.getFromOwnerUserId(),
                "fromOwnerName", nullableActorName(history.getFromOwnerUserId()),
                "toOwnerUserId", history.getToOwnerUserId(),
                "toOwnerName", nullableActorName(history.getToOwnerUserId()),
                "actorUserId", history.getActorUserId(),
                "actorName", nullableActorName(history.getActorUserId()),
                "assignedAt", history.getAssignedAt()
        );
    }

    /**
     * 汇总线索最近跟进情况，供销售按未跟进天数判断优先级。
     */
    private Map<String, Object> leadFollowSummary(Lead lead) {
        LocalDateTime lastFollowAt = null;
        LeadFollowRecordMapper mapper = leadFollowRecordMapper;
        if (mapper != null && lead.getId() != null) {
            List<LeadFollowRecord> records = mapper.selectList(tenantScope(lead.getTenantId())
                    .leadFollowRecordQuery(lead.getId())
                    .orderByDesc("followed_at"));
            if (records != null && !records.isEmpty()) {
                lastFollowAt = records.get(0).getFollowedAt();
            }
        }
        LocalDateTime baseline = lastFollowAt == null ? lead.getCreatedAt() : lastFollowAt;
        Long unfollowedDays = baseline == null ? null : ChronoUnit.DAYS.between(baseline.toLocalDate(), LocalDate.now());
        boolean overdue = unfollowedDays != null && unfollowedDays >= 3 && !"converted".equals(lead.getStatus());
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", unfollowedDays,
                "overdue", overdue
        );
    }

    /**
     * 按来源统计线索数量，空来源归入未标注，便于销售主管发现导入或录入质量问题。
     */
    private List<Map<String, Object>> leadSourceStats(List<Lead> leads) {
        Map<String, Integer> sourceCounts = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String source = optionalString(lead.getSource());
            String sourceName = source == null ? "未标注" : source;
            sourceCounts.put(sourceName, sourceCounts.getOrDefault(sourceName, 0) + 1);
        }
        List<Map<String, Object>> stats = new ArrayList<>();
        sourceCounts.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> stats.add(row(
                        "source", entry.getKey(),
                        "count", entry.getValue()
                )));
        return stats;
    }

    /**
     * 按线索名称查找重复分组，只返回同名数量大于 1 的分组，供前端提示销售去重。
     */
    private List<Map<String, Object>> duplicateLeadNameGroups(List<Lead> leads) {
        Map<String, List<Long>> nameToLeadIds = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String name = optionalString(lead.getName());
            if (name == null) {
                continue;
            }
            nameToLeadIds.computeIfAbsent(name, key -> new ArrayList<>()).add(lead.getId());
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        nameToLeadIds.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Long>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "name", entry.getKey(),
                        "count", entry.getValue().size(),
                        "leadIds", entry.getValue()
                )));
        return groups;
    }

    /**
     * 按标准化后的线索名称构造重复检测结果，保留后续按手机号、邮箱等类型扩展的统一结构。
     */
    private List<Map<String, Object>> duplicateLeadGroupsByName(List<Lead> leads) {
        Map<String, List<Lead>> nameToLeads = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String name = optionalString(lead.getName());
            if (name == null) {
                continue;
            }
            nameToLeads.computeIfAbsent(name, key -> new ArrayList<>()).add(lead);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        nameToLeads.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Lead>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "duplicateKey", entry.getKey(),
                        "duplicateType", "name",
                        "count", entry.getValue().size(),
                        "leadIds", duplicateLeadIds(entry.getValue()),
                        "leads", duplicateLeadRows(entry.getValue())
                )));
        return groups;
    }

    /**
     * 按联系方式构造重复线索分组，忽略空值，邮箱统一小写后比较，避免大小写差异造成漏检。
     */
    private List<Map<String, Object>> duplicateLeadGroupsByContact(List<Lead> leads, String duplicateType) {
        Map<String, List<Lead>> contactToLeads = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String contact = duplicateLeadValue(lead, duplicateType);
            if (contact == null) {
                continue;
            }
            contactToLeads.computeIfAbsent(contact, key -> new ArrayList<>()).add(lead);
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        contactToLeads.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .sorted(Comparator.<Map.Entry<String, List<Lead>>>comparingInt(entry -> entry.getValue().size())
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(entry -> groups.add(row(
                        "duplicateKey", entry.getKey(),
                        "duplicateType", duplicateType,
                        "count", entry.getValue().size(),
                        "leadIds", duplicateLeadIds(entry.getValue()),
                        "leads", duplicateLeadRows(entry.getValue())
                )));
        return groups;
    }

    /**
     * 提取重复组内线索编号，供后续前端列表和合并接口直接定位候选线索。
     */
    private List<Long> duplicateLeadIds(List<Lead> leads) {
        List<Long> leadIds = new ArrayList<>();
        for (Lead lead : leads) {
            leadIds.add(lead.getId());
        }
        return leadIds;
    }

    /**
     * 返回重复检测所需的最小线索字段，避免把租户内部不需要展示的字段暴露给清洗入口。
     */
    private List<Map<String, Object>> duplicateLeadRows(List<Lead> leads) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Lead lead : leads) {
            rows.add(duplicateLeadRow(lead));
        }
        return rows;
    }

    /**
     * 构造线索导入清洗摘要，在正式写入前对比当前租户已有线索和本批线索，提示名称和联系方式冲突。
     */
    private Map<String, Object> leadImportSummary(List<Lead> importedLeads, List<Lead> existingLeads, int skippedCount) {
        List<Map<String, Object>> nameGroups = leadImportDuplicateGroupsByType(importedLeads, existingLeads, "name");
        List<Map<String, Object>> phoneGroups = leadImportDuplicateGroupsByType(importedLeads, existingLeads, "phone");
        List<Map<String, Object>> emailGroups = leadImportDuplicateGroupsByType(importedLeads, existingLeads, "email");
        List<Map<String, Object>> duplicateGroups = new ArrayList<>();
        duplicateGroups.addAll(nameGroups);
        duplicateGroups.addAll(phoneGroups);
        duplicateGroups.addAll(emailGroups);
        return row(
                "createdCount", importedLeads.size(),
                "duplicateNameCount", nameGroups.size(),
                "duplicatePhoneCount", phoneGroups.size(),
                "duplicateEmailCount", emailGroups.size(),
                "contactDuplicateCount", phoneGroups.size() + emailGroups.size(),
                "conflictCount", duplicateGroups.size(),
                "conflictGroups", duplicateGroups,
                "skippedCount", skippedCount,
                "skippedConflictCount", 0,
                "errorCount", 0,
                "duplicateGroups", duplicateGroups
        );
    }

    /**
     * 过滤导入中与历史线索或本批线索重复的行，重复维度由服务端按当前租户已有数据重新计算。
     */
    private List<Lead> conflictFreeImportedLeads(List<Lead> importedLeads, List<Lead> existingLeads) {
        List<Lead> rows = new ArrayList<>();
        Map<String, Integer> existingNameCounts = leadValueCounts(existingLeads, "name");
        Map<String, Integer> importedNameCounts = leadValueCounts(importedLeads, "name");
        Map<String, Integer> existingPhoneCounts = leadValueCounts(existingLeads, "phone");
        Map<String, Integer> importedPhoneCounts = leadValueCounts(importedLeads, "phone");
        Map<String, Integer> existingEmailCounts = leadValueCounts(existingLeads, "email");
        Map<String, Integer> importedEmailCounts = leadValueCounts(importedLeads, "email");
        for (Lead lead : importedLeads) {
            if (isLeadImportConflict(lead, "name", existingNameCounts, importedNameCounts)
                    || isLeadImportConflict(lead, "phone", existingPhoneCounts, importedPhoneCounts)
                    || isLeadImportConflict(lead, "email", existingEmailCounts, importedEmailCounts)) {
                continue;
            }
            rows.add(lead);
        }
        return rows;
    }

    /**
     * 判断单条导入线索在指定维度是否冲突，历史已有或本批超过一条都视为需要跳过。
     */
    private boolean isLeadImportConflict(Lead lead, String duplicateType,
                                         Map<String, Integer> existingCounts,
                                         Map<String, Integer> importedCounts) {
        String value = duplicateLeadValue(lead, duplicateType);
        if (value == null) {
            return false;
        }
        return existingCounts.getOrDefault(value, 0) > 0 || importedCounts.getOrDefault(value, 0) > 1;
    }

    /**
     * 按线索名称汇总导入重复风险，保持旧调用路径兼容名称维度摘要。
     */
    private List<Map<String, Object>> leadImportDuplicateGroupsByName(List<Lead> importedLeads, List<Lead> existingLeads) {
        return leadImportDuplicateGroupsByType(importedLeads, existingLeads, "name");
    }

    /**
     * 按指定维度汇总导入重复风险，分别标出历史存量和本批导入数量，便于前端展示冲突来源。
     */
    private List<Map<String, Object>> leadImportDuplicateGroupsByType(List<Lead> importedLeads,
                                                                      List<Lead> existingLeads,
                                                                      String duplicateType) {
        Map<String, Integer> existingCounts = leadValueCounts(existingLeads, duplicateType);
        Map<String, Integer> importedCounts = leadValueCounts(importedLeads, duplicateType);
        Map<String, Map<String, Object>> groupsByName = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : existingCounts.entrySet()) {
            appendLeadImportDuplicateGroup(groupsByName, duplicateType, entry.getKey(),
                    entry.getValue(), importedCounts.get(entry.getKey()));
        }
        for (Map.Entry<String, Integer> entry : importedCounts.entrySet()) {
            if (!groupsByName.containsKey(entry.getKey())) {
                appendLeadImportDuplicateGroup(groupsByName, duplicateType, entry.getKey(),
                        existingCounts.get(entry.getKey()), entry.getValue());
            }
        }
        List<Map<String, Object>> groups = new ArrayList<>(groupsByName.values());
        groups.sort(Comparator.<Map<String, Object>>comparingInt(group -> (Integer) group.get("count"))
                .reversed()
                .thenComparing(group -> String.valueOf(group.get("duplicateKey"))));
        return groups;
    }

    /**
     * 统计标准化后的线索名称数量，忽略空名称以避免把脏数据误报为重复候选。
     */
    private Map<String, Integer> leadNameCounts(List<Lead> leads) {
        return leadValueCounts(leads, "name");
    }

    /**
     * 统计指定重复维度的标准化值数量，手机号和邮箱使用与落库一致的清洗口径。
     */
    private Map<String, Integer> leadValueCounts(List<Lead> leads, String duplicateType) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (leads == null) {
            return counts;
        }
        for (Lead lead : leads) {
            String value = duplicateLeadValue(lead, duplicateType);
            if (value == null) {
                continue;
            }
            counts.put(value, counts.getOrDefault(value, 0) + 1);
        }
        return counts;
    }

    /**
     * 只保留总数大于 1 的名称分组，避免正常导入行被前端误判为重复提醒。
     */
    private void appendLeadImportDuplicateGroup(Map<String, Map<String, Object>> groupsByName, String duplicateType, String name,
                                                Integer existingCount, Integer importedCount) {
        int safeExistingCount = existingCount == null ? 0 : existingCount;
        int safeImportedCount = importedCount == null ? 0 : importedCount;
        int count = safeExistingCount + safeImportedCount;
        if (count <= 1) {
            return;
        }
        groupsByName.put(name, row(
                "duplicateKey", name,
                "duplicateType", duplicateType,
                "conflictType", duplicateType,
                "conflictLevel", safeExistingCount > 0 ? "existing" : "batch",
                "suggestedAction", safeExistingCount > 0 ? "manual_merge" : "skip_duplicate_import",
                "count", count,
                "existingCount", safeExistingCount,
                "importedCount", safeImportedCount
        ));
    }

    /**
     * 构造重复检测列表中的单条线索展示数据，并复用最近跟进摘要帮助销售判断保留哪条线索。
     */
    private Map<String, Object> duplicateLeadRow(Lead lead) {
        Map<String, Object> followSummary = leadFollowSummary(lead);
        return row(
                "id", lead.getId(),
                "name", lead.getName(),
                "source", lead.getSource(),
                "phone", lead.getPhone(),
                "email", lead.getEmail(),
                "ownerUserId", lead.getOwnerUserId(),
                "status", lead.getStatus(),
                "createdAt", lead.getCreatedAt(),
                "lastFollowAt", followSummary.get("lastFollowAt"),
                "unfollowedDays", followSummary.get("unfollowedDays")
        );
    }

    /**
     * 将客户实体转换为租户 CRM 列表字段，保留来源线索用于追溯销售转化链路。
     */
    private Map<String, Object> customerRow(Customer customer) {
        return customerRow(customer, staleCustomerThresholdDays(customer.getTenantId()));
    }

    /**
     * 将客户实体转换为租户 CRM 列表字段，使用传入阈值避免工作台批量读取时重复查询设置表。
     */
    private Map<String, Object> customerRow(Customer customer, int staleCustomerThresholdDays) {
        return customerRow(customer, staleCustomerThresholdDays, customerOpenOpportunityAmountCent(customer));
    }

    /**
     * 将客户实体转换为租户 CRM 列表字段，客户评分只作为派生指标返回，不改变客户优先级等持久化字段。
     */
    private Map<String, Object> customerRow(Customer customer, int staleCustomerThresholdDays, long openOpportunityAmountCent) {
        UserAccount ownerAccount = loadUserAccount(customer.getOwnerUserId());
        Map<String, Object> activity = customerActivitySummary(customer, staleCustomerThresholdDays);
        int customerScore = customerScore(customer, safeLong(activity.get("unfollowedDays")), openOpportunityAmountCent);
        return row(
                "id", customer.getId(),
                "tenantId", customer.getTenantId(),
                "name", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(),
                "owner", ownerAccount == null ? "用户-" + customer.getOwnerUserId() : ownerAccount.getName(),
                "sourceLeadId", customer.getSourceLeadId(),
                "contactName", customer.getContactName(),
                "priority", customerPriority(customer),
                "priorityName", customerPriorityName(customerPriority(customer)),
                "createdAt", customer.getCreatedAt(),
                "lastFollowAt", activity.get("lastFollowAt"),
                "unfollowedDays", activity.get("unfollowedDays"),
                "activityStatus", activity.get("activityStatus"),
                "activityStatusName", activity.get("activityStatusName"),
                "customerScore", customerScore,
                "customerScoreLevel", customerScoreLevel(customerScore),
                "customerScoreFactors", customerScoreFactors(customer, safeLong(activity.get("unfollowedDays")),
                        openOpportunityAmountCent)
        );
    }

    /**
     * 汇总客户当前推进中商机金额，客户列表评分使用当前租户和客户编号双重条件，避免跨客户金额混入评分。
     */
    private long customerOpenOpportunityAmountCent(Customer customer) {
        if (opportunityMapper == null || customer.getId() == null) {
            return 0L;
        }
        List<Opportunity> opportunities = opportunityMapper.selectList(tenantOpportunityQuery(
                customer.getTenantId(), null, null, null, null, null, null, null)
                .eq("customer_id", customer.getId())
                .eq("status", "open"));
        if (opportunities == null) {
            return 0L;
        }
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if (isCurrentCustomerOpportunity(opportunity, customer.getTenantId(), customer.getId())
                    && "open".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 计算客户评分，优先级决定基础分，未跟进天数和推进中商机金额用于上调处理优先级。
     */
    private int customerScore(Customer customer, long unfollowedDays, long openOpportunityAmountCent) {
        TenantCrmSetting setting = loadTenantCrmSetting(customer.getTenantId());
        int priorityWeight = safeCustomerPriorityScoreWeight(setting);
        int unfollowedWeight = safeCustomerUnfollowedScoreWeight(setting);
        int opportunityWeight = safeCustomerOpportunityScoreWeight(setting);
        int score;
        String priority = customerPriority(customer);
        if ("vip".equals(priority)) {
            score = priorityWeight;
        } else if ("high".equals(priority)) {
            score = Math.round(priorityWeight * 0.7f);
        } else {
            score = Math.round(priorityWeight * 0.3f);
        }
        score += (int) Math.min(Math.max(unfollowedDays, 0L), unfollowedWeight);
        score += (int) Math.min(openOpportunityAmountCent / 10000L, opportunityWeight);
        return Math.min(score, 100);
    }

    /**
     * 拆解客户评分构成，所有因素均来自服务端当前租户客户数据，前端只负责展示解释。
     */
    private List<Map<String, Object>> customerScoreFactors(Customer customer, long unfollowedDays,
                                                          long openOpportunityAmountCent) {
        TenantCrmSetting setting = loadTenantCrmSetting(customer.getTenantId());
        int priorityWeight = safeCustomerPriorityScoreWeight(setting);
        int unfollowedWeight = safeCustomerUnfollowedScoreWeight(setting);
        int opportunityWeight = safeCustomerOpportunityScoreWeight(setting);
        String priority = customerPriority(customer);
        int priorityScore;
        if ("vip".equals(priority)) {
            priorityScore = priorityWeight;
        } else if ("high".equals(priority)) {
            priorityScore = Math.round(priorityWeight * 0.7f);
        } else {
            priorityScore = Math.round(priorityWeight * 0.3f);
        }
        int unfollowedScore = (int) Math.min(Math.max(unfollowedDays, 0L), unfollowedWeight);
        int opportunityScore = (int) Math.min(openOpportunityAmountCent / 10000L, opportunityWeight);
        List<Map<String, Object>> factors = new ArrayList<>();
        factors.add(row("code", "priority", "label", customerPriorityName(priority),
                "score", priorityScore, "detail", "客户优先级权重贡献"));
        factors.add(row("code", "unfollowed_days", "label", "未跟进天数",
                "score", unfollowedScore, "detail", "已 " + Math.max(unfollowedDays, 0L) + " 天未跟进"));
        factors.add(row("code", "open_opportunity_amount", "label", "推进中商机金额",
                "score", opportunityScore, "detail", "推进中商机金额=" + openOpportunityAmountCent + "分"));
        return factors;
    }

    /**
     * 基于当前服务端可见数据计算客户当前评分，评分历史记录不接收前端传入的分数。
     */
    private int currentCustomerScore(Customer customer) {
        Map<String, Object> activity = customerActivitySummary(customer);
        return customerScore(customer, safeLong(activity.get("unfollowedDays")),
                customerOpenOpportunityAmountCent(customer));
    }

    /**
     * 将客户评分转换为销售可理解的处理等级，前端可直接展示而不重复实现评分规则。
     */
    private String customerScoreLevel(int score) {
        if (score >= 85) {
            return "高价值";
        }
        if (score >= 60) {
            return "重点关注";
        }
        if (score >= 30) {
            return "跟进培育";
        }
        return "普通维护";
    }

    /**
     * 汇总客户最近跟进状态，先复用已完成的客户来源跟进任务作为过程数据，后续可替换为独立客户跟进表。
     */
    private Map<String, Object> customerActivitySummary(Customer customer) {
        return customerActivitySummary(customer, staleCustomerThresholdDays(customer.getTenantId()));
    }

    /**
     * 汇总客户最近跟进状态，长期未跟进阈值由租户设置决定，避免所有企业固定 30 天口径。
     */
    private Map<String, Object> customerActivitySummary(Customer customer, int staleCustomerThresholdDays) {
        LocalDateTime lastFollowAt = latestCompletedCustomerFollowAt(customer);
        LocalDateTime baseline = lastFollowAt == null ? customer.getCreatedAt() : lastFollowAt;
        Long unfollowedDays = baseline == null ? null : ChronoUnit.DAYS.between(baseline.toLocalDate(), LocalDate.now());
        String status = customerActivityStatus(lastFollowAt, unfollowedDays, staleCustomerThresholdDays);
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", unfollowedDays,
                "activityStatus", status,
                "activityStatusName", customerActivityStatusName(status)
        );
    }

    /**
     * 查询当前客户最近一次已完成跟进，所有条件都绑定租户和客户编号，避免跨租户或跨客户数据混入列表。
     */
    private LocalDateTime latestCompletedCustomerFollowAt(Customer customer) {
        FollowTaskMapper mapper = followTaskMapper;
        if (mapper == null || customer.getId() == null) {
            return null;
        }
        List<FollowTask> tasks = mapper.selectList(tenantScope(customer.getTenantId())
                .followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customer.getId())
                .eq("status", "completed")
                .orderByDesc("completed_at"));
        if (tasks == null) {
            return null;
        }
        for (FollowTask task : tasks) {
            if (isCompletedCurrentCustomerFollowTask(task, customer.getTenantId(), customer.getId())) {
                return task.getCompletedAt();
            }
        }
        return null;
    }

    /**
     * 判断客户是否已经存在未完成跟进任务，自动生成提醒时必须去重避免重复待办打扰销售。
     */
    private boolean hasPendingCustomerFollowTask(Long tenantId, Long customerId) {
        if (customerId == null) {
            return false;
        }
        Long count = requireFollowTaskMapper().selectCount(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customerId)
                .eq("status", "pending"));
        return count != null && count > 0;
    }

    /**
     * 按最近跟进天数归类客户活跃度，阈值来自租户设置，无跟进记录单独暴露录入缺口。
     */
    private String customerActivityStatus(LocalDateTime lastFollowAt, Long unfollowedDays) {
        return customerActivityStatus(lastFollowAt, unfollowedDays, DEFAULT_STALE_CUSTOMER_DAYS);
    }

    /**
     * 按指定阈值判断长期未跟进，缺省仍保持 30 天以兼容历史客户列表。
     */
    private String customerActivityStatus(LocalDateTime lastFollowAt, Long unfollowedDays, int staleCustomerThresholdDays) {
        if (lastFollowAt == null) {
            return "none";
        }
        if (unfollowedDays != null && unfollowedDays >= staleCustomerThresholdDays) {
            return "stale";
        }
        return "recent";
    }

    /**
     * 将客户活跃度状态转换为前端可直接展示的中文文案。
     */
    private String customerActivityStatusName(String status) {
        if ("recent".equals(status)) {
            return "近期跟进";
        }
        if ("stale".equals(status)) {
            return "长期未跟进";
        }
        return "暂无跟进";
    }

    /**
     * 构造销售工作台长期未跟进客户提醒，按当前角色可见负责人范围过滤，避免普通销售看到他人客户。
     */
    private List<Map<String, Object>> workbenchStaleCustomerRows(Long tenantId, Long ownerScope) {
        return workbenchStaleCustomerRows(tenantId, ownerScope, staleCustomerThresholdDays(tenantId));
    }

    /**
     * 构造销售工作台长期未跟进客户提醒，阈值来自当前租户配置并按可见负责人范围过滤。
     */
    private List<Map<String, Object>> workbenchStaleCustomerRows(Long tenantId, Long ownerScope,
                                                                 int staleCustomerThresholdDays) {
        CustomerMapper mapper = customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Customer> customers = filterCurrentOwnerCustomers(
                mapper.selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            Map<String, Object> row = customerRow(customer, staleCustomerThresholdDays);
            if ("stale".equals(row.get("activityStatus"))) {
                rows.add(row);
            }
        }
        rows.sort((left, right) -> Long.compare(
                safeLong(right.get("unfollowedDays")),
                safeLong(left.get("unfollowedDays"))));
        if (rows.size() > 5) {
            return new ArrayList<>(rows.subList(0, 5));
        }
        return rows;
    }

    /**
     * 汇总最近 7 天销售过程趋势，按当前角色可见范围统计新增线索、完成跟进和新增客户。
     */
    private List<Map<String, Object>> workbenchSalesTrendRows(Long tenantId, Long ownerScope) {
        LocalDate start = LocalDate.now().minusDays(6);
        LocalDate end = LocalDate.now().plusDays(1);
        Map<LocalDate, Map<String, Object>> rowsByDate = emptyTrendRows(start);
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper != null) {
            List<Lead> leads = filterCurrentOwnerLeads(leadMapper.selectList(
                    tenantLeadQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
            for (Lead lead : leads) {
                incrementTrendCount(rowsByDate, lead.getCreatedAt(), start, end, "newLeadCount");
            }
        }
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper != null) {
            List<Customer> customers = filterCurrentOwnerCustomers(customerMapper.selectList(
                    tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
            for (Customer customer : customers) {
                incrementTrendCount(rowsByDate, customer.getCreatedAt(), start, end, "newCustomerCount");
            }
        }
        if (followTaskMapper != null) {
            List<FollowTask> tasks = followTaskMapper.selectList(tenantScope(tenantId).followTaskQuery());
            for (FollowTask task : tasks) {
                if (isCurrentOwnerFollowTask(task, tenantId, ownerScope) && "completed".equals(task.getStatus())) {
                    incrementTrendCount(rowsByDate, task.getCompletedAt(), start, end, "completedFollowCount");
                }
            }
        }
        return new ArrayList<>(rowsByDate.values());
    }

    /**
     * 汇总销售工作台预计收入，按当前租户和负责人范围统计本月预计、加权预计和逾期预计成交。
     */
    private Map<String, Object> workbenchExpectedRevenueSummary(List<Opportunity> opportunities,
                                                                Long tenantId, Long ownerScope) {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        long monthExpectedAmountCent = 0L;
        long weightedExpectedAmountCent = 0L;
        long overdueExpectedAmountCent = 0L;
        int monthExpectedCount = 0;
        int overdueExpectedCount = 0;
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    || !"open".equals(opportunity.getStatus())
                    || opportunity.getExpectedCloseDate() == null) {
                continue;
            }
            long amountCent = safeAmountCent(opportunity);
            weightedExpectedAmountCent += amountCent * opportunityExpectedProbability(opportunity.getStage()) / 100;
            if (!opportunity.getExpectedCloseDate().isBefore(monthStart)
                    && opportunity.getExpectedCloseDate().isBefore(nextMonthStart)) {
                monthExpectedAmountCent += amountCent;
                monthExpectedCount++;
            }
            if (opportunity.getExpectedCloseDate().isBefore(today)) {
                overdueExpectedAmountCent += amountCent;
                overdueExpectedCount++;
            }
        }
        return row(
                "monthExpectedAmountCent", monthExpectedAmountCent,
                "monthExpectedCount", monthExpectedCount,
                "weightedExpectedAmountCent", weightedExpectedAmountCent,
                "overdueExpectedAmountCent", overdueExpectedAmountCent,
                "overdueExpectedCount", overdueExpectedCount
        );
    }

    /**
     * 汇总未来 7 天预计成交趋势，按当前可见负责人范围过滤，帮助销售提前判断近期收入落点。
     */
    private List<Map<String, Object>> workbenchExpectedRevenueTrendRows(List<Opportunity> opportunities,
                                                                        Long tenantId, Long ownerScope) {
        LocalDate start = LocalDate.now();
        LocalDate end = start.plusDays(7);
        Map<LocalDate, Map<String, Object>> rowsByDate = new LinkedHashMap<>();
        for (int index = 0; index < 7; index++) {
            LocalDate date = start.plusDays(index);
            rowsByDate.put(date, row("date", date.toString(), "amountCent", 0L, "count", 0));
        }
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    || !"open".equals(opportunity.getStatus())
                    || opportunity.getExpectedCloseDate() == null
                    || opportunity.getExpectedCloseDate().isBefore(start)
                    || !opportunity.getExpectedCloseDate().isBefore(end)) {
                continue;
            }
            Map<String, Object> row = rowsByDate.get(opportunity.getExpectedCloseDate());
            row.put("amountCent", (Long) row.get("amountCent") + safeAmountCent(opportunity));
            row.put("count", (Integer) row.get("count") + 1);
        }
        return new ArrayList<>(rowsByDate.values());
    }

    /**
     * 汇总销售目标达成率，目标来自租户设置，赢单金额仍按当前登录用户可见负责人范围计算。
     */
    private Map<String, Object> workbenchSalesGoalSummary(Long tenantId, List<Opportunity> opportunities, Long ownerScope) {
        Long monthlyGoalAmountCent = monthlySalesGoalCent(tenantId);
        long monthWonAmountCent = sumMonthWonOpportunityAmount(opportunities, tenantId, ownerScope);
        long gapAmountCent = monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0
                ? 0L : Math.max(monthlyGoalAmountCent - monthWonAmountCent, 0L);
        int attainmentRate = monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0
                ? 0 : percent(monthWonAmountCent, monthlyGoalAmountCent);
        return row(
                "monthlyGoalAmountCent", monthlyGoalAmountCent,
                "monthWonAmountCent", monthWonAmountCent,
                "attainmentRate", attainmentRate,
                "gapAmountCent", gapAmountCent,
                "goalStatus", salesGoalStatus(monthlyGoalAmountCent, attainmentRate)
        );
    }

    /**
     * 判断销售目标状态，0 目标视为未配置，达到 100% 后才标记完成。
     */
    private String salesGoalStatus(Long monthlyGoalAmountCent, int attainmentRate) {
        if (monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0) {
            return "notConfigured";
        }
        if (attainmentRate >= 100) {
            return "achieved";
        }
        if (attainmentRate >= 80) {
            return "near";
        }
        return "behind";
    }

    /**
     * 按成员平均拆解租户月度销售目标，并统计各成员本月赢单金额和目标缺口。
     */
    private List<Map<String, Object>> workbenchMemberGoalBreakdown(Long tenantId, List<Opportunity> opportunities,
                                                                    Long ownerScope) {
        Long monthlyGoalAmountCent = monthlySalesGoalCent(tenantId);
        List<Long> ownerUserIds = activeGoalOwnerUserIds(tenantId, ownerScope);
        long perOwnerGoal = ownerUserIds.isEmpty() || monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0
                ? 0L : monthlyGoalAmountCent / ownerUserIds.size();
        Map<Long, MemberSalesTarget> personalTargets = memberSalesTargetsByOwner(
                tenantId, YearMonth.now().toString(), ownerScope);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long ownerUserId : ownerUserIds) {
            MemberSalesTarget personalTarget = personalTargets.get(ownerUserId);
            boolean personalTargetConfigured = personalTarget != null;
            long ownerGoal = personalTargetConfigured ? safeTargetAmountCent(personalTarget) : perOwnerGoal;
            long wonAmountCent = sumMonthWonOpportunityAmount(opportunities, tenantId, ownerUserId);
            int attainmentRate = ownerGoal <= 0 ? 0 : percent(wonAmountCent, ownerGoal);
            long gapAmountCent = ownerGoal <= 0 ? 0L : Math.max(ownerGoal - wonAmountCent, 0L);
            rows.add(row(
                    "ownerUserId", ownerUserId,
                    "ownerName", actorName(ownerUserId),
                    "monthlyGoalAmountCent", ownerGoal,
                    "personalTargetConfigured", personalTargetConfigured,
                    "monthWonAmountCent", wonAmountCent,
                    "attainmentRate", attainmentRate,
                    "gapAmountCent", gapAmountCent,
                    "goalStatus", salesGoalStatus(ownerGoal, attainmentRate)
            ));
        }
        return rows;
    }

    /**
     * 汇总成员目标预警，帮助主管快速识别低完成率和仍沿用平均拆解的成员。
     */
    private Map<String, Object> workbenchTargetWarningSummary(List<Map<String, Object>> memberGoalRows) {
        int memberCount = 0;
        int achievedCount = 0;
        int nearCount = 0;
        int behindCount = 0;
        int unconfiguredCount = 0;
        for (Map<String, Object> row : memberGoalRows) {
            if (row == null) {
                continue;
            }
            memberCount++;
            String status = String.valueOf(row.get("goalStatus"));
            boolean unconfigured = !Boolean.TRUE.equals(row.get("personalTargetConfigured"))
                    || "notConfigured".equals(status);
            if ("achieved".equals(status)) {
                achievedCount++;
            } else if ("near".equals(status)) {
                nearCount++;
            } else if ("behind".equals(status)) {
                behindCount++;
            }
            if (unconfigured) {
                unconfiguredCount++;
            }
        }
        String warningLevel = behindCount > 0 || unconfiguredCount > 0 ? "high" : (nearCount > 0 ? "medium" : "low");
        return row(
                "memberCount", memberCount,
                "achievedCount", achievedCount,
                "nearCount", nearCount,
                "behindCount", behindCount,
                "unconfiguredCount", unconfiguredCount,
                "warningLevel", warningLevel
        );
    }

    /**
     * 查询当前工作台可见成员，主管看当前企业 active 成员，普通成员只看本人目标拆解。
     */
    private List<Long> activeGoalOwnerUserIds(Long tenantId, Long ownerScope) {
        List<Long> userIds = new ArrayList<>();
        TenantMemberMapper mapper = tenantMemberMapperProvider.getIfAvailable();
        if (mapper != null) {
            List<TenantMember> members = mapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                    .eq("status", "active")
                    .orderByAsc("user_id"));
            for (TenantMember member : members) {
                if (member == null || !tenantId.equals(member.getTenantId()) || !"active".equals(member.getStatus())) {
                    continue;
                }
                if (ownerScope != null && !ownerScope.equals(member.getUserId())) {
                    continue;
                }
                userIds.add(member.getUserId());
            }
        }
        if (ownerScope != null && !userIds.contains(ownerScope)) {
            userIds.add(ownerScope);
        }
        return userIds;
    }

    /**
     * 汇总重点客户数量和样例列表，按当前租户和负责人范围二次过滤，避免异常 Mapper 数据越权进入工作台。
     */
    private Map<String, Object> workbenchPriorityCustomerSummary(Long tenantId, Long ownerScope) {
        CustomerMapper mapper = customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            return row("vipCount", 0, "highCount", 0, "priorityCount", 0, "vipCustomers", new ArrayList<>());
        }
        List<Customer> customers = filterCurrentOwnerCustomers(
                mapper.selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        int vipCount = 0;
        int highCount = 0;
        List<Map<String, Object>> vipCustomers = new ArrayList<>();
        for (Customer customer : customers) {
            String priority = customerPriority(customer);
            if ("vip".equals(priority)) {
                vipCount++;
                if (vipCustomers.size() < 5) {
                    vipCustomers.add(customerRow(customer));
                }
            } else if ("high".equals(priority)) {
                highCount++;
            }
        }
        return row(
                "vipCount", vipCount,
                "highCount", highCount,
                "priorityCount", vipCount + highCount,
                "vipCustomers", vipCustomers
        );
    }

    /**
     * 汇总单个重点客户的推进中商机数量、金额和最近预计成交日期。
     */
    private Map<String, Object> priorityCustomerOpportunitySummary(Customer customer, List<Opportunity> opportunities) {
        int openCount = 0;
        long openAmountCent = 0L;
        LocalDate nearestExpectedCloseDate = null;
        for (Opportunity opportunity : opportunities) {
            if (!customer.getId().equals(opportunity.getCustomerId()) || !"open".equals(opportunity.getStatus())) {
                continue;
            }
            openCount++;
            openAmountCent += safeAmountCent(opportunity);
            LocalDate expectedCloseDate = opportunity.getExpectedCloseDate();
            if (expectedCloseDate != null
                    && (nearestExpectedCloseDate == null || expectedCloseDate.isBefore(nearestExpectedCloseDate))) {
                nearestExpectedCloseDate = expectedCloseDate;
            }
        }
        return row(
                "openOpportunityCount", openCount,
                "openOpportunityAmountCent", openAmountCent,
                "nearestExpectedCloseDate", nearestExpectedCloseDate
        );
    }

    /**
     * 计算重点客户排序分值，先展示 vip，再按推进中商机金额和未跟进天数排序。
     */
    private int priorityCustomerSortScore(Map<String, Object> row) {
        int score = "vip".equals(row.get("priority")) ? 100000000 : 50000000;
        score += (int) Math.min(safeLong(row.get("openOpportunityAmountCent")) / 100, 40000000L);
        score += (int) Math.min(safeLong(row.get("unfollowedDays")), 1000L);
        return score;
    }

    /**
     * 汇总试用运营视角的 CRM 风险，帮助企业快速看到沉默客户、资料缺口和逾期预计成交。
     */
    private Map<String, Object> workbenchCrmRiskSummary(Long tenantId, Long ownerScope, List<Opportunity> opportunities,
                                                        List<Map<String, Object>> staleCustomers,
                                                        int staleCustomerThresholdDays) {
        int noContactCustomerCount = countNoContactCustomers(tenantId, ownerScope);
        Map<String, Object> scoreSummary = workbenchCustomerScoreSummary(tenantId, ownerScope);
        Map<String, Object> expectedRevenue = workbenchExpectedRevenueSummary(opportunities, tenantId, ownerScope);
        int overdueExpectedCount = (Integer) expectedRevenue.get("overdueExpectedCount");
        int staleCount = staleCustomers.size();
        String riskLevel = staleCount + noContactCustomerCount + overdueExpectedCount >= 3 ? "high"
                : staleCount + noContactCustomerCount + overdueExpectedCount > 0 ? "medium" : "low";
        return row(
                "riskLevel", riskLevel,
                "staleCustomerCount", staleCount,
                "staleCustomerThresholdDays", staleCustomerThresholdDays,
                "noContactCustomerCount", noContactCustomerCount,
                "overdueExpectedOpportunityCount", overdueExpectedCount,
                "overdueExpectedAmountCent", expectedRevenue.get("overdueExpectedAmountCent"),
                "highScoreCustomerCount", scoreSummary.get("highScoreCustomerCount"),
                "averageCustomerScore", scoreSummary.get("averageCustomerScore")
        );
    }

    /**
     * 汇总当前可见客户评分分布，高评分客户用于提示主管优先检查关键客户推进质量。
     */
    private Map<String, Object> workbenchCustomerScoreSummary(Long tenantId, Long ownerScope) {
        CustomerMapper mapper = customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            return row("highScoreCustomerCount", 0, "averageCustomerScore", 0);
        }
        List<Customer> customers = filterCurrentOwnerCustomers(
                mapper.selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        if (customers.isEmpty()) {
            return row("highScoreCustomerCount", 0, "averageCustomerScore", 0);
        }
        int highScoreCount = 0;
        int totalScore = 0;
        int staleCustomerThresholdDays = staleCustomerThresholdDays(tenantId);
        for (Customer customer : customers) {
            Map<String, Object> activity = customerActivitySummary(customer, staleCustomerThresholdDays);
            int score = customerScore(customer, safeLong(activity.get("unfollowedDays")),
                    customerOpenOpportunityAmountCent(customer));
            totalScore += score;
            if (score >= 85) {
                highScoreCount++;
            }
        }
        return row(
                "highScoreCustomerCount", highScoreCount,
                "averageCustomerScore", Math.round((float) totalScore / customers.size())
        );
    }

    /**
     * 统计缺少联系人姓名的客户，作为小团队试用时最容易阻断跟进的资料风险。
     */
    private int countNoContactCustomers(Long tenantId, Long ownerScope) {
        CustomerMapper mapper = customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 0;
        }
        int count = 0;
        List<Customer> customers = filterCurrentOwnerCustomers(
                mapper.selectList(tenantCustomerQuery(tenantId, null, ownerScope)), tenantId, ownerScope);
        for (Customer customer : customers) {
            if (optionalString(customer.getContactName()) == null) {
                count++;
            }
        }
        return count;
    }

    /**
     * 读取长期未跟进客户阈值，设置缺失或 Mapper 不可用时保持 30 天默认口径。
     */
    private int staleCustomerThresholdDays(Long tenantId) {
        TenantCrmSetting setting = loadTenantCrmSetting(tenantId);
        Integer staleCustomerDays = setting.getStaleCustomerDays();
        return staleCustomerDays == null ? DEFAULT_STALE_CUSTOMER_DAYS : staleCustomerDays;
    }

    /**
     * 读取月度销售目标金额，设置缺失时返回 0，表示暂未启用目标达成率。
     */
    private Long monthlySalesGoalCent(Long tenantId) {
        TenantCrmSetting setting = loadTenantCrmSetting(tenantId);
        return setting.getMonthlySalesGoalCent() == null ? 0L : setting.getMonthlySalesGoalCent();
    }

    /**
     * 读取租户 CRM 设置，数据库不可用时返回内存默认对象，避免工作台因配置表缺失中断。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        TenantCrmSettingMapper mapper = tenantCrmSettingMapper;
        if (mapper == null) {
            return defaultTenantCrmSetting(tenantId);
        }
        try {
            TenantCrmSetting setting = mapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
            return setting == null ? defaultTenantCrmSetting(tenantId) : setting;
        } catch (RuntimeException ex) {
            // CRM 设置不能阻断销售工作台主流程，异常时保留默认阈值并记录脱敏错误类型。
            log.warn("租户CRM设置读取失败，已回落默认配置: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
            return defaultTenantCrmSetting(tenantId);
        }
    }

    /**
     * 构造租户 CRM 设置默认值，长期未跟进阈值保持历史 30 天，销售目标默认为未配置。
     */
    private TenantCrmSetting defaultTenantCrmSetting(Long tenantId) {
        return new TenantCrmSetting(null, tenantId, DEFAULT_STALE_CUSTOMER_DAYS, 0L,
                DEFAULT_DUE_SOON_TASK_HOURS, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS,
                DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT, DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT, null);
    }

    /**
     * 将 CRM 设置转换为接口字段，前端只展示规则值和更新时间，不暴露内部 SQL 或环境信息。
     */
    private Map<String, Object> tenantCrmSettingRow(TenantCrmSetting setting) {
        return row(
                "tenantId", setting.getTenantId(),
                "staleCustomerDays", setting.getStaleCustomerDays(),
                "monthlySalesGoalCent", setting.getMonthlySalesGoalCent(),
                "dueSoonTaskHours", safeDueSoonTaskHours(setting),
                "opportunityCloseReminderDays", safeOpportunityCloseReminderDays(setting),
                "customerPriorityScoreWeight", safeCustomerPriorityScoreWeight(setting),
                "customerUnfollowedScoreWeight", safeCustomerUnfollowedScoreWeight(setting),
                "customerOpportunityScoreWeight", safeCustomerOpportunityScoreWeight(setting),
                "updatedBy", setting.getUpdatedBy(),
                "updatedAt", setting.getUpdatedAt()
        );
    }

    /**
     * 读取临近任务提醒小时数，兼容历史配置行缺少新字段的情况。
     */
    private int safeDueSoonTaskHours(TenantCrmSetting setting) {
        return setting.getDueSoonTaskHours() == null
                ? DEFAULT_DUE_SOON_TASK_HOURS
                : setting.getDueSoonTaskHours();
    }

    /**
     * 读取预计成交临近提醒天数，兼容历史配置行缺少新字段的情况。
     */
    private int safeOpportunityCloseReminderDays(TenantCrmSetting setting) {
        return setting.getOpportunityCloseReminderDays() == null
                ? DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS
                : setting.getOpportunityCloseReminderDays();
    }

    /**
     * 读取客户优先级评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerPriorityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerPriorityScoreWeight() == null
                ? DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT
                : setting.getCustomerPriorityScoreWeight();
    }

    /**
     * 读取客户未跟进评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerUnfollowedScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerUnfollowedScoreWeight() == null
                ? DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT
                : setting.getCustomerUnfollowedScoreWeight();
    }

    /**
     * 读取客户商机金额评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerOpportunityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerOpportunityScoreWeight() == null
                ? DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT
                : setting.getCustomerOpportunityScoreWeight();
    }

    /**
     * 查询指定月份的成员目标，按成员编号索引用于工作台统计和目标维护列表复用。
     */
    private Map<Long, MemberSalesTarget> memberSalesTargetsByOwner(Long tenantId, String targetMonth, Long ownerScope) {
        Map<Long, MemberSalesTarget> targets = new HashMap<>();
        MemberSalesTargetMapper mapper = memberSalesTargetMapper;
        if (mapper == null) {
            return targets;
        }
        QueryWrapper<MemberSalesTarget> query = tenantScope(tenantId).memberSalesTargetQuery()
                .eq("target_month", targetMonth);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        List<MemberSalesTarget> rows = mapper.selectList(query);
        if (rows == null) {
            return targets;
        }
        for (MemberSalesTarget target : rows) {
            if (target != null && tenantId.equals(target.getTenantId()) && targetMonth.equals(target.getTargetMonth())) {
                targets.put(target.getOwnerUserId(), target);
            }
        }
        return targets;
    }

    /**
     * 将成员目标转换为接口字段，避免前端接触内部唯一键和 SQL 细节。
     */
    private Map<String, Object> memberSalesTargetRow(MemberSalesTarget target) {
        return row(
                "tenantId", target.getTenantId(),
                "ownerUserId", target.getOwnerUserId(),
                "targetMonth", target.getTargetMonth(),
                "targetAmountCent", target.getTargetAmountCent(),
                "updatedBy", target.getUpdatedBy(),
                "updatedAt", target.getUpdatedAt()
        );
    }

    /**
     * 读取成员目标金额，历史空值按 0 处理，避免旧数据影响工作台加载。
     */
    private long safeTargetAmountCent(MemberSalesTarget target) {
        return target == null || target.getTargetAmountCent() == null ? 0L : target.getTargetAmountCent();
    }

    /**
     * 构造成员目标唯一查询条件，保存接口必须以租户、成员和月份定位单条目标。
     */
    private QueryWrapper<MemberSalesTarget> memberSalesTargetQuery(Long tenantId, Long ownerUserId, String targetMonth) {
        return tenantScope(tenantId).memberSalesTargetQuery()
                .eq("owner_user_id", ownerUserId)
                .eq("target_month", targetMonth);
    }

    /**
     * 查询当前租户 active 成员，ownerScope 非空时只保留指定成员以复用普通成员视图。
     */
    private Map<Long, TenantMember> activeTenantMembersByUserId(Long tenantId, Long ownerScope) {
        TenantMemberMapper mapper = requireTenantMemberMapper();
        List<TenantMember> members = mapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                .eq("status", "active")
                .orderByAsc("user_id"));
        Map<Long, TenantMember> rows = new LinkedHashMap<>();
        if (members == null) {
            return rows;
        }
        for (TenantMember member : members) {
            if (member == null || !tenantId.equals(member.getTenantId()) || !"active".equals(member.getStatus())) {
                continue;
            }
            if (ownerScope != null && !ownerScope.equals(member.getUserId())) {
                continue;
            }
            rows.put(member.getUserId(), member);
        }
        return rows;
    }

    /**
     * 按当前销售阶段给出最小加权概率，用于基础版工作台粗略判断预计收入质量。
     */
    private int opportunityExpectedProbability(String stage) {
        if ("negotiation".equals(stage)) {
            return 80;
        }
        if ("proposal".equals(stage)) {
            return 50;
        }
        if ("qualified".equals(stage)) {
            return 20;
        }
        return 0;
    }

    /**
     * 初始化 7 天趋势空行，保证前端无数据时仍能展示连续日期。
     */
    private Map<LocalDate, Map<String, Object>> emptyTrendRows(LocalDate start) {
        Map<LocalDate, Map<String, Object>> rows = new LinkedHashMap<>();
        for (int index = 0; index < 7; index++) {
            LocalDate date = start.plusDays(index);
            rows.put(date, row(
                    "date", date.toString(),
                    "newLeadCount", 0,
                    "completedFollowCount", 0,
                    "newCustomerCount", 0
            ));
        }
        return rows;
    }

    /**
     * 将指定日期时间归入趋势行，超出 7 天窗口的数据不参与当前工作台摘要。
     */
    private void incrementTrendCount(Map<LocalDate, Map<String, Object>> rowsByDate, LocalDateTime value,
                                     LocalDate startInclusive, LocalDate endExclusive, String key) {
        if (value == null) {
            return;
        }
        LocalDate date = value.toLocalDate();
        if (date.isBefore(startInclusive) || !date.isBefore(endExclusive)) {
            return;
        }
        Map<String, Object> row = rowsByDate.get(date);
        if (row != null) {
            row.put(key, (Integer) row.get(key) + 1);
        }
    }

    /**
     * 将销售商机转换为租户 CRM 展示字段，保留金额、阶段和下次跟进时间用于销售工作台统计。
     */
    private Map<String, Object> opportunityRow(Opportunity opportunity) {
        return row(
                "id", opportunity.getId(),
                "tenantId", opportunity.getTenantId(),
                "customerId", opportunity.getCustomerId(),
                "name", opportunity.getName(),
                "ownerUserId", opportunity.getOwnerUserId(),
                "ownerName", actorName(opportunity.getOwnerUserId()),
                "amountCent", opportunity.getAmountCent(),
                "stage", opportunity.getStage(),
                "stageName", opportunityStageName(opportunity.getStage()),
                "status", opportunity.getStatus(),
                "lossReason", opportunity.getLossReason(),
                "expectedCloseDate", opportunity.getExpectedCloseDate(),
                "nextFollowAt", opportunity.getNextFollowAt(),
                "createdAt", opportunity.getCreatedAt(),
                "updatedAt", opportunity.getUpdatedAt()
        );
    }

    /**
     * 将跟进任务转换为销售工作台展示字段，并计算是否已经逾期。
     */
    private Map<String, Object> followTaskRow(FollowTask task) {
        boolean overdue = "pending".equals(task.getStatus())
                && task.getDueAt() != null
                && task.getDueAt().isBefore(LocalDate.now().atStartOfDay());
        List<String> priorityReasons = followTaskPriorityReasons(task, overdue);
        int priorityScore = followTaskPriorityScore(task, overdue, priorityReasons);
        return row(
                "id", task.getId(),
                "tenantId", task.getTenantId(),
                "ownerUserId", task.getOwnerUserId(),
                "ownerName", actorName(task.getOwnerUserId()),
                "sourceType", task.getSourceType(),
                "sourceId", task.getSourceId(),
                "title", task.getTitle(),
                "name", task.getTitle(),
                "content", task.getContent(),
                "dueAt", task.getDueAt(),
                "status", task.getStatus(),
                "completedAt", task.getCompletedAt(),
                "overdue", overdue,
                "priorityScore", priorityScore,
                "priorityLevel", followTaskPriorityLevel(priorityScore),
                "priorityName", followTaskPriorityName(priorityScore),
                "priorityReasons", priorityReasons
        );
    }

    /**
     * 按服务端计算的任务优先级排序，分数越高越靠前，同级任务再按截止时间由近到远排列。
     */
    private int compareFollowTaskPriority(Map<String, Object> left, Map<String, Object> right) {
        int leftScore = intValue(left.get("priorityScore"), "任务优先级分数无效");
        int rightScore = intValue(right.get("priorityScore"), "任务优先级分数无效");
        if (leftScore != rightScore) {
            return Integer.compare(rightScore, leftScore);
        }
        LocalDateTime leftDueAt = (LocalDateTime) left.get("dueAt");
        LocalDateTime rightDueAt = (LocalDateTime) right.get("dueAt");
        if (leftDueAt == null && rightDueAt == null) {
            return 0;
        }
        if (leftDueAt == null) {
            return 1;
        }
        if (rightDueAt == null) {
            return -1;
        }
        return leftDueAt.compareTo(rightDueAt);
    }

    /**
     * 生成任务优先级原因，先使用已有任务字段识别逾期、高评分、重点客户和近期截止，不额外扩大数据读取范围。
     */
    private List<String> followTaskPriorityReasons(FollowTask task, boolean overdue) {
        List<String> reasons = new ArrayList<>();
        if (!"pending".equals(task.getStatus())) {
            return reasons;
        }
        if (overdue) {
            reasons.add("任务已逾期");
        }
        String text = ((task.getTitle() == null ? "" : task.getTitle()) + " "
                + (task.getContent() == null ? "" : task.getContent())).trim();
        if (text.contains("重点客户") || text.contains("高优先级") || text.contains("客户评分")) {
            reasons.add("高评分或重点客户");
        }
        if ("opportunity".equals(task.getSourceType())) {
            reasons.add("商机跟进");
        }
        if (isDueSoonTask(task)) {
            reasons.add("临近截止");
        }
        return reasons;
    }

    /**
     * 根据租户提醒规则判断未完成任务是否临近截止，配置来自服务端租户 CRM 设置。
     */
    private boolean isDueSoonTask(FollowTask task) {
        if (task.getDueAt() == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        int dueSoonTaskHours = safeDueSoonTaskHours(loadTenantCrmSetting(task.getTenantId()));
        return !task.getDueAt().isBefore(now) && !task.getDueAt().isAfter(now.plusHours(dueSoonTaskHours));
    }

    /**
     * 计算任务优先级分数，逾期最高，其次是高评分/重点客户、商机跟进和今日截止。
     */
    private int followTaskPriorityScore(FollowTask task, boolean overdue, List<String> priorityReasons) {
        if (!"pending".equals(task.getStatus())) {
            return 0;
        }
        int score = 10;
        if (overdue) {
            score = Math.max(score, 100);
        }
        if (priorityReasons.contains("高评分或重点客户")) {
            score = Math.max(score, 80);
        }
        if (priorityReasons.contains("商机跟进")) {
            score = Math.max(score, 60);
        }
        if (priorityReasons.contains("临近截止")) {
            score = Math.max(score, 50);
        }
        return score;
    }

    /**
     * 将优先级分数转换为稳定枚举，前端只负责展示，不重新判断业务规则。
     */
    private String followTaskPriorityLevel(int score) {
        if (score >= 100) {
            return "urgent";
        }
        if (score >= 70) {
            return "high";
        }
        if (score >= 40) {
            return "medium";
        }
        return "normal";
    }

    /**
     * 将任务优先级转换为中文展示名，避免各页面重复维护文案。
     */
    private String followTaskPriorityName(int score) {
        if (score >= 100) {
            return "最高";
        }
        if (score >= 70) {
            return "高";
        }
        if (score >= 40) {
            return "中";
        }
        return "普通";
    }

    /**
     * 将自动化执行日志转换为工作台展示字段，只返回规则、数量和脱敏说明。
     */
    private Map<String, Object> automationExecutionLogRow(AutomationExecutionLog log) {
        return row(
                "id", log.getId(),
                "tenantId", log.getTenantId(),
                "ruleCode", log.getRuleCode(),
                "ruleName", log.getRuleName(),
                "triggerType", log.getTriggerType(),
                "status", log.getStatus(),
                "createdCount", log.getCreatedCount(),
                "skippedCount", log.getSkippedCount(),
                "detail", log.getDetail(),
                "executedAt", log.getExecutedAt()
        );
    }

    /**
     * 将联系人实体转换为租户 CRM 展示字段，只返回业务联系方式，不携带任何账号凭证信息。
     */
    private Map<String, Object> contactRow(Contact contact) {
        return row(
                "id", contact.getId(),
                "tenantId", contact.getTenantId(),
                "customerId", contact.getCustomerId(),
                "name", contact.getName(),
                "title", contact.getTitle(),
                "phone", contact.getPhone(),
                "email", contact.getEmail(),
                "primary", contact.getPrimaryContact()
        );
    }

    /**
     * 将客户内部备注转换为接口字段，只返回协作内容和操作者编号，不暴露任何账号凭证信息。
     */
    private Map<String, Object> customerNoteRow(CustomerNote note) {
        return row(
                "id", note.getId(),
                "tenantId", note.getTenantId(),
                "customerId", note.getCustomerId(),
                "actorUserId", note.getActorUserId(),
                "content", note.getContent(),
                "createdAt", note.getCreatedAt()
        );
    }

    /**
     * 记录客户创建事件，作为时间线最基础的客户资产沉淀节点。
     */
    private void addCustomerCreatedTimelineEvent(List<Map<String, Object>> events, Customer customer) {
        events.add(timelineEvent("customer_created", "客户创建",
                "客户 " + customer.getName() + " 进入客户库",
                customer.getCreatedAt(), customer.getId(), "customer"));
    }

    /**
     * 记录来源线索转化事件，只有客户保留 sourceLeadId 时才回查线索来源信息。
     */
    private void addSourceLeadTimelineEvent(List<Map<String, Object>> events, Long tenantId, Customer customer) {
        if (customer.getSourceLeadId() == null) {
            return;
        }
        Lead lead = requireLeadMapper().selectOne(tenantScope(tenantId).leadQuery()
                .eq("id", customer.getSourceLeadId()));
        if (lead == null) {
            return;
        }
        events.add(timelineEvent("lead_converted", "来源线索转化",
                "由线索 " + lead.getName() + " 转化，来源=" + lead.getSource(),
                lead.getCreatedAt(), lead.getId(), "lead"));
    }

    /**
     * 记录客户联系人事件，联系人只从当前租户和当前客户编号范围读取。
     */
    private void addContactTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        List<Contact> contacts = requireContactMapper().selectList(tenantScope(tenantId)
                .contactQuery(customerId)
                .orderByDesc("is_primary")
                .orderByDesc("created_at"));
        for (Contact contact : contacts) {
            if (!isCurrentCustomerContact(contact, tenantId, customerId)) {
                continue;
            }
            String title = contact.getTitle() == null ? "" : "（" + contact.getTitle() + "）";
            events.add(timelineEvent("contact", "新增联系人",
                    "新增联系人 " + contact.getName() + title,
                    contact.getCreatedAt(), contact.getId(), "contact"));
        }
    }

    /**
     * 对联系人查询结果做租户和客户防御校验，避免异常 Mapper 返回导致客户时间线串数。
     */
    private boolean isCurrentCustomerContact(Contact contact, Long tenantId, Long customerId) {
        return contact != null
                && tenantId.equals(contact.getTenantId())
                && customerId.equals(contact.getCustomerId());
    }

    /**
     * 记录客户下商机事件，商机查询必须同时绑定租户和客户，避免同编号客户跨租户串读。
     */
    private void addOpportunityTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(tenantScope(tenantId)
                .opportunityQuery()
                .eq("customer_id", customerId)
                .orderByDesc("updated_at"));
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentCustomerOpportunity(opportunity, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("opportunity", "新增商机",
                    "商机 " + opportunity.getName() + "，阶段=" + opportunityStageName(opportunity.getStage()),
                    opportunity.getCreatedAt(), opportunity.getId(), "opportunity"));
        }
    }

    /**
     * 对商机查询结果做租户和客户防御校验，确保客户时间线只展示当前客户过程。
     */
    private boolean isCurrentCustomerOpportunity(Opportunity opportunity, Long tenantId, Long customerId) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && customerId.equals(opportunity.getCustomerId());
    }

    /**
     * 记录客户来源的已完成跟进任务，先复用现有任务表沉淀客户过程，不引入新的客户跟进记录表。
     */
    private void addCustomerFollowTaskTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(tenantScope(tenantId)
                .followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customerId)
                .eq("status", "completed")
                .orderByDesc("completed_at"));
        for (FollowTask task : tasks) {
            if (!isCompletedCurrentCustomerFollowTask(task, tenantId, customerId)) {
                continue;
            }
            String detail = "完成跟进任务：" + task.getTitle();
            if (task.getContent() != null && !task.getContent().trim().isEmpty()) {
                detail += "，结果=" + task.getContent();
            }
            events.add(timelineEvent("customer_follow", "客户跟进完成",
                    detail, task.getCompletedAt(), task.getId(), "follow_task"));
        }
    }

    /**
     * 对 Mapper 返回结果做防御校验，避免异常数据把其他租户、其他客户或未完成任务混入客户时间线。
     */
    private boolean isCompletedCurrentCustomerFollowTask(FollowTask task, Long tenantId, Long customerId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "customer".equals(task.getSourceType())
                && customerId.equals(task.getSourceId())
                && "completed".equals(task.getStatus())
                && task.getCompletedAt() != null;
    }

    /**
     * 记录客户负责人变更历史，只有负责人实际变化时才写入，避免普通资料编辑污染时间线。
     */
    private void recordCustomerOwnerHistoryIfChanged(Long tenantId, Long actorUserId, Long customerId,
                                                     Long fromOwnerUserId, Long toOwnerUserId) {
        if (fromOwnerUserId == null ? toOwnerUserId == null : fromOwnerUserId.equals(toOwnerUserId)) {
            return;
        }
        CustomerOwnerHistory history = new CustomerOwnerHistory(null, tenantId, customerId,
                fromOwnerUserId, toOwnerUserId, actorUserId);
        requireCustomerOwnerHistoryMapper().insert(history);
    }

    /**
     * 记录客户负责人交接事件，负责人历史只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerOwnerTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        List<CustomerOwnerHistory> histories = requireCustomerOwnerHistoryMapper().selectList(tenantScope(tenantId)
                .customerOwnerHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (CustomerOwnerHistory history : histories) {
            if (!isCurrentCustomerOwnerHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_owner_changed", "客户负责人变更",
                    "负责人由用户" + history.getFromOwnerUserId() + "变更为用户" + history.getToOwnerUserId()
                            + "，操作人=用户" + history.getActorUserId(),
                    history.getChangedAt(), history.getId(), "customer_owner_history"));
        }
    }

    /**
     * 对负责人历史查询结果做租户和客户防御校验，避免异常 Mapper 返回导致时间线串数。
     */
    private boolean isCurrentCustomerOwnerHistory(CustomerOwnerHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 记录客户内部备注事件，备注只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerNoteTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        List<CustomerNote> notes = requireCustomerNoteMapper().selectList(tenantScope(tenantId)
                .customerNoteQuery(customerId)
                .orderByDesc("created_at"));
        for (CustomerNote note : notes) {
            if (!isCurrentCustomerNote(note, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_note", "内部备注",
                    note.getContent() + "，操作人=用户" + note.getActorUserId(),
                    note.getCreatedAt(), note.getId(), "customer_note"));
        }
    }

    /**
     * 对客户备注查询结果做租户和客户防御校验，避免异常 Mapper 返回导致协作内容串数。
     */
    private boolean isCurrentCustomerNote(CustomerNote note, Long tenantId, Long customerId) {
        return note != null
                && tenantId.equals(note.getTenantId())
                && customerId.equals(note.getCustomerId());
    }

    /**
     * 记录客户评分变化历史，只有服务端重新计算后分数发生变化才写入，避免无效编辑污染时间线。
     */
    private void recordCustomerScoreHistoryIfChanged(Long tenantId, Long actorUserId, Customer customer,
                                                     int oldScore, String oldLevel, String changeReason) {
        if (customerScoreHistoryMapper == null) {
            return;
        }
        int newScore = currentCustomerScore(customer);
        if (oldScore == newScore) {
            return;
        }
        CustomerScoreHistory history = new CustomerScoreHistory(null, tenantId, customer.getId(),
                oldScore, newScore, oldLevel, customerScoreLevel(newScore), changeReason, actorUserId);
        customerScoreHistoryMapper.insert(history);
    }

    /**
     * 生成客户评分变化原因，当前最小闭环先记录优先级调整，后续可扩展为权重、商机和跟进触发。
     */
    private String customerScoreChangeReason(String previousPriority, String currentPriority) {
        if (previousPriority == null ? currentPriority != null : !previousPriority.equals(currentPriority)) {
            return "客户优先级调整";
        }
        return "客户过程数据变化";
    }

    /**
     * 记录客户评分变化事件，评分历史只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerScoreTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        if (customerScoreHistoryMapper == null) {
            return;
        }
        List<CustomerScoreHistory> histories = customerScoreHistoryMapper.selectList(tenantScope(tenantId)
                .customerScoreHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (CustomerScoreHistory history : histories) {
            if (!isCurrentCustomerScoreHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_score_changed", "客户评分变化",
                    "评分由" + history.getOldScore() + "（" + history.getOldLevel() + "）变为"
                            + history.getNewScore() + "（" + history.getNewLevel() + "），原因="
                            + history.getChangeReason() + "，操作人=用户" + history.getActorUserId(),
                    history.getChangedAt(), history.getId(), "customer_score_history"));
        }
    }

    /**
     * 对客户评分历史查询结果做租户和客户防御校验，避免异常 Mapper 返回导致评分过程串入其他客户。
     */
    private boolean isCurrentCustomerScoreHistory(CustomerScoreHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 记录商机阶段变化历史，只有阶段实际变化时才写入，避免重复保存污染客户时间线。
     */
    private void recordOpportunityStageHistoryIfChanged(Long tenantId, Long actorUserId,
                                                        Opportunity opportunity, String fromStage, String toStage) {
        if (fromStage == null ? toStage == null : fromStage.equals(toStage)) {
            return;
        }
        OpportunityStageHistory history = new OpportunityStageHistory(null, tenantId, opportunity.getCustomerId(),
                opportunity.getId(), fromStage, toStage, actorUserId);
        requireOpportunityStageHistoryMapper().insert(history);
    }

    /**
     * 记录客户下商机阶段变化事件，赢单和输单仍以阶段历史形式进入同一条客户时间线。
     */
    private void addOpportunityStageTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        List<OpportunityStageHistory> histories = requireOpportunityStageHistoryMapper().selectList(tenantScope(tenantId)
                .opportunityStageHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (OpportunityStageHistory history : histories) {
            if (!isCurrentOpportunityStageHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("opportunity_stage_changed", opportunityStageTimelineTitle(history.getToStage()),
                    "商机 " + history.getOpportunityId() + " 阶段由" + opportunityStageName(history.getFromStage())
                            + "变更为" + opportunityStageName(history.getToStage())
                            + "，操作人=用户" + history.getActorUserId(),
                    history.getChangedAt(), history.getId(), "opportunity_stage_history"));
        }
    }

    /**
     * 对商机阶段历史查询结果做租户和客户防御校验，避免异常 Mapper 返回导致客户过程串数。
     */
    private boolean isCurrentOpportunityStageHistory(OpportunityStageHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 根据目标阶段生成客户时间线标题，突出赢单和输单等关键销售结果。
     */
    private String opportunityStageTimelineTitle(String stage) {
        if ("won".equals(stage)) {
            return "商机赢单";
        }
        if ("lost".equals(stage)) {
            return "商机输单";
        }
        return "商机阶段变更";
    }

    /**
     * 组装统一时间线事件结构，字段名面向后续前端时间线组件稳定展示。
     */
    private Map<String, Object> timelineEvent(String type, String title, String detail,
                                              LocalDateTime occurredAt, Long sourceId, String sourceType) {
        return row(
                "type", type,
                "title", title,
                "detail", detail,
                "occurredAt", occurredAt,
                "sourceId", sourceId,
                "sourceType", sourceType
        );
    }

    /**
     * 时间线排序对历史脏数据做空时间兜底，保证接口不会因为缺少 created_at 中断。
     */
    private LocalDateTime timelineOccurredAtForSort(Map<String, Object> event) {
        Object occurredAt = event.get("occurredAt");
        if (occurredAt instanceof LocalDateTime) {
            return (LocalDateTime) occurredAt;
        }
        return LocalDateTime.MIN;
    }

    /**
     * 生成客户导出 CSV，字段限定为 CRM 基础信息，避免输出账号密码、Token 等敏感数据。
     */
    private String customerExportCsv(List<Customer> customers) {
        StringBuilder content = new StringBuilder("客户ID,客户名称,联系人,优先级,负责人ID,来源线索ID\n");
        for (Customer customer : customers) {
            content.append(csvValue(customer.getId())).append(',')
                    .append(csvValue(customer.getName())).append(',')
                    .append(csvValue(customer.getContactName())).append(',')
                    .append(csvValue(customerPriorityName(customerPriority(customer)))).append(',')
                    .append(csvValue(customer.getOwnerUserId())).append(',')
                    .append(csvValue(customer.getSourceLeadId())).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成线索导出 CSV，只包含 CRM 线索基础字段，避免输出账号、Token 等敏感信息。
     */
    private String leadExportCsv(List<Lead> leads) {
        StringBuilder content = new StringBuilder("线索ID,线索名称,来源,电话,邮箱,负责人ID,状态,转化客户ID\n");
        for (Lead lead : leads) {
            content.append(csvValue(lead.getId())).append(',')
                    .append(csvValue(lead.getName())).append(',')
                    .append(csvValue(lead.getSource())).append(',')
                    .append(csvValue(lead.getPhone())).append(',')
                    .append(csvValue(lead.getEmail())).append(',')
                    .append(csvValue(lead.getOwnerUserId())).append(',')
                    .append(csvValue(lead.getStatus())).append(',')
                    .append(csvValue(lead.getConvertedCustomerId())).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成联系人导出 CSV，仅包含 CRM 联系人基础资料，不输出账号、Token、证书等敏感信息。
     */
    private String contactExportCsv(List<Contact> contacts) {
        StringBuilder content = new StringBuilder("联系人ID,客户ID,姓名,职务,电话,邮箱,主要联系人\n");
        for (Contact contact : contacts) {
            content.append(csvValue(contact.getId())).append(',')
                    .append(csvValue(contact.getCustomerId())).append(',')
                    .append(csvValue(contact.getName())).append(',')
                    .append(csvValue(contact.getTitle())).append(',')
                    .append(csvValue(contact.getPhone())).append(',')
                    .append(csvValue(contact.getEmail())).append(',')
                    .append(csvValue(Boolean.TRUE.equals(contact.getPrimaryContact()))).append('\n');
        }
        return content.toString();
    }

    /**
     * 线索导入解析结果，保留可落库线索和被忽略空行数，供导入接口返回清洗摘要。
     */
    private static class LeadImportParseResult {
        private final List<Lead> leads;
        private final int skippedCount;

        /**
         * 保存解析后的有效线索和空行跳过数量，避免导入后重复解析 CSV。
         */
        private LeadImportParseResult(List<Lead> leads, int skippedCount) {
            this.leads = leads;
            this.skippedCount = skippedCount;
        }

        /**
         * 返回已通过必填校验、可写入当前租户的线索列表。
         */
        private List<Lead> getLeads() {
            return leads;
        }

        /**
         * 返回导入清洗阶段跳过的空白数据行数量。
         */
        private int getSkippedCount() {
            return skippedCount;
        }
    }

    /**
     * 解析线索导入 CSV，支持英文或中文表头，并把租户和负责人强制绑定为服务端登录态。
     */
    private LeadImportParseResult parseLeadImportCsv(Long tenantId, Long actorUserId, String content) {
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        Map<String, Integer> headerIndexes = leadImportHeaderIndexes(csvColumns(lines.get(0), 1));
        List<Lead> leads = new ArrayList<>();
        int skippedCount = 0;
        for (int i = 1; i < lines.size(); i++) {
            int lineNumber = i + 1;
            List<String> columns = csvColumns(lines.get(i), lineNumber);
            if (isBlankCsvRow(columns)) {
                skippedCount++;
                continue;
            }
            String name = requiredCsvColumn(columns, headerIndexes.get("name"), lineNumber, "线索名称不能为空");
            String source = requiredCsvColumn(columns, headerIndexes.get("source"), lineNumber, "线索来源不能为空");
            String phone = normalizeLeadPhone(optionalCsvColumn(columns, headerIndexes.get("phone")));
            String email = normalizeLeadEmail(optionalCsvColumn(columns, headerIndexes.get("email")));
            Lead lead = new Lead(null, tenantId, name, source, actorUserId);
            lead.updateContactInfo(phone, email);
            leads.add(lead);
        }
        return new LeadImportParseResult(leads, skippedCount);
    }

    /**
     * 解析客户导入 CSV，支持英文或中文表头，并忽略前端伪造的租户和负责人字段。
     */
    private List<Customer> parseCustomerImportCsv(Long tenantId, Long actorUserId, String content) {
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        Map<String, Integer> headerIndexes = customerImportHeaderIndexes(csvColumns(lines.get(0), 1));
        List<Customer> customers = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int lineNumber = i + 1;
            List<String> columns = csvColumns(lines.get(i), lineNumber);
            if (isBlankCsvRow(columns)) {
                continue;
            }
            String name = requiredCsvColumn(columns, headerIndexes.get("name"), lineNumber, "客户名称不能为空");
            String contactName = requiredCsvColumn(columns, headerIndexes.get("contactName"), lineNumber,
                    "联系人姓名不能为空");
            customers.add(new Customer(null, tenantId, name, actorUserId, null, contactName));
        }
        return customers;
    }

    /**
     * 解析客户联系人导入 CSV，支持英文或中文表头，租户和客户编号一律来自服务端可信上下文。
     */
    private List<Contact> parseContactImportCsv(Long tenantId, Long customerId, String content) {
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        Map<String, Integer> headerIndexes = contactImportHeaderIndexes(csvColumns(lines.get(0), 1));
        List<Contact> contacts = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int lineNumber = i + 1;
            List<String> columns = csvColumns(lines.get(i), lineNumber);
            if (isBlankCsvRow(columns)) {
                continue;
            }
            String name = requiredCsvColumn(columns, headerIndexes.get("name"), lineNumber, "联系人姓名不能为空");
            String title = optionalCsvColumn(columns, headerIndexes.get("title"));
            String phone = optionalCsvColumn(columns, headerIndexes.get("phone"));
            String email = optionalCsvColumn(columns, headerIndexes.get("email"));
            Boolean primaryContact = optionalCsvBooleanColumn(columns, headerIndexes.get("primary"), lineNumber);
            contacts.add(new Contact(null, tenantId, customerId, name, title, phone, email, primaryContact));
        }
        return contacts;
    }

    /**
     * 读取线索导入表头位置，缺少必填列时提前返回清晰错误。
     */
    private Map<String, Integer> leadImportHeaderIndexes(List<String> headers) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String header = optionalString(headers.get(i));
            if ("name".equalsIgnoreCase(header) || "线索名称".equals(header)) {
                indexes.put("name", i);
            }
            if ("source".equalsIgnoreCase(header) || "来源".equals(header) || "线索来源".equals(header)) {
                indexes.put("source", i);
            }
            if ("phone".equalsIgnoreCase(header) || "电话".equals(header) || "手机号".equals(header)) {
                indexes.put("phone", i);
            }
            if ("email".equalsIgnoreCase(header) || "邮箱".equals(header) || "联系邮箱".equals(header)) {
                indexes.put("email", i);
            }
        }
        if (!indexes.containsKey("name")) {
            throw new IllegalArgumentException("导入 CSV 缺少线索名称列");
        }
        if (!indexes.containsKey("source")) {
            throw new IllegalArgumentException("导入 CSV 缺少线索来源列");
        }
        return indexes;
    }

    /**
     * 读取联系人导入表头位置，除姓名必填外，其余字段按可选字段处理，便于客户先导入最小资料。
     */
    private Map<String, Integer> contactImportHeaderIndexes(List<String> headers) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String header = optionalString(headers.get(i));
            if ("name".equalsIgnoreCase(header) || "姓名".equals(header) || "联系人姓名".equals(header)) {
                indexes.put("name", i);
            }
            if ("title".equalsIgnoreCase(header) || "职务".equals(header)) {
                indexes.put("title", i);
            }
            if ("phone".equalsIgnoreCase(header) || "电话".equals(header) || "手机号".equals(header)) {
                indexes.put("phone", i);
            }
            if ("email".equalsIgnoreCase(header) || "邮箱".equals(header)) {
                indexes.put("email", i);
            }
            if ("primary".equalsIgnoreCase(header) || "isPrimary".equalsIgnoreCase(header)
                    || "主要联系人".equals(header)) {
                indexes.put("primary", i);
            }
        }
        if (!indexes.containsKey("name")) {
            throw new IllegalArgumentException("导入 CSV 缺少联系人姓名列");
        }
        return indexes;
    }

    /**
     * 读取客户导入表头位置，缺少客户名称或联系人姓名时提前返回中文错误。
     */
    private Map<String, Integer> customerImportHeaderIndexes(List<String> headers) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String header = optionalString(headers.get(i));
            if ("name".equalsIgnoreCase(header) || "客户名称".equals(header)) {
                indexes.put("name", i);
            }
            if ("contactName".equalsIgnoreCase(header) || "联系人".equals(header) || "联系人姓名".equals(header)) {
                indexes.put("contactName", i);
            }
        }
        if (!indexes.containsKey("name")) {
            throw new IllegalArgumentException("导入 CSV 缺少客户名称列");
        }
        if (!indexes.containsKey("contactName")) {
            throw new IllegalArgumentException("导入 CSV 缺少联系人姓名列");
        }
        return indexes;
    }

    /**
     * 将 CSV 文本按记录拆分，识别引号内换行，避免备注类字段导致行号错乱。
     */
    private List<String> csvLines(String content) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < content.length() && content.charAt(i + 1) == '"') {
                    current.append(ch).append(content.charAt(i + 1));
                    i++;
                    continue;
                }
                quoted = !quoted;
            }
            if (!quoted && (ch == '\n' || ch == '\r')) {
                lines.add(current.toString());
                current.setLength(0);
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                continue;
            }
            current.append(ch);
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV 格式不正确：引号未闭合");
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * 解析单行 CSV 字段，处理逗号、双引号转义，并在格式错误时返回具体行号。
     */
    private List<String> csvColumns(String line, int lineNumber) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                    continue;
                }
                quoted = !quoted;
                continue;
            }
            if (!quoted && ch == ',') {
                columns.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(ch);
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV 格式不正确：第 " + lineNumber + " 行引号未闭合");
        }
        columns.add(current.toString());
        return columns;
    }

    /**
     * 判断 CSV 数据行是否为空行，空行跳过不参与导入计数。
     */
    private boolean isBlankCsvRow(List<String> columns) {
        for (String column : columns) {
            if (optionalString(column) != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 读取 CSV 必填字段，错误信息包含行号，便于运营人员快速修正源文件。
     */
    private String requiredCsvColumn(List<String> columns, int index, int lineNumber, String message) {
        String value = index < columns.size() ? optionalString(columns.get(index)) : null;
        if (value == null) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行" + message);
        }
        return value;
    }

    /**
     * 读取 CSV 可选字段，缺列或空白都按 null 处理，避免导入模板列不足时抛出下标异常。
     */
    private String optionalCsvColumn(List<String> columns, Integer index) {
        if (index == null || index >= columns.size()) {
            return null;
        }
        return optionalString(columns.get(index));
    }

    /**
     * 读取 CSV 可选布尔字段，主要联系人只接受 true/false 或中文是否，错误时返回具体行号。
     */
    private Boolean optionalCsvBooleanColumn(List<String> columns, Integer index, int lineNumber) {
        String value = optionalCsvColumn(columns, index);
        if (value == null) {
            return false;
        }
        if ("true".equalsIgnoreCase(value) || "是".equals(value) || "1".equals(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value) || "否".equals(value) || "0".equals(value)) {
            return false;
        }
        throw new IllegalArgumentException("第 " + lineNumber + " 行主要联系人必须是 true 或 false");
    }

    /**
     * 转义 CSV 字段，处理逗号、引号和换行，避免导出内容破坏表格结构。
     */
    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /**
     * 构造线索查询条件，列表、分页等入口共用同一套租户隔离和关键字搜索语义。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword) {
        return tenantLeadQuery(tenantId, keyword, null, null, null);
    }

    /**
     * 构造线索列表查询条件，并按调用方传入的负责人范围追加最小数据权限过滤。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, Long ownerUserId) {
        return tenantLeadQuery(tenantId, keyword, null, null, ownerUserId);
    }

    /**
     * 构造线索查询条件，状态筛选只能在当前租户边界内追加，避免筛选参数扩大数据范围。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, String status) {
        return tenantLeadQuery(tenantId, keyword, status, null, null);
    }

    /**
     * 构造线索查询条件，来源精确筛选与关键字模糊搜索分离，保证分页筛选语义可预期。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, String status, String source) {
        return tenantLeadQuery(tenantId, keyword, status, source, null);
    }

    /**
     * 构造线索查询条件，负责人筛选只接受后端解析后的成员编号并继续服从当前租户边界。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, String status, String source, Long ownerUserId) {
        return tenantLeadQuery(tenantId, keyword, status, source, ownerUserId, false, null, null, null);
    }

    /**
     * 构造线索池查询条件，销售视图、未跟进风险和创建时间都必须叠加在当前租户范围内。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, String keyword, String status, String source,
                                               Long ownerUserId, boolean unassignedOnly, String followScope,
                                               String createdStart, String createdEnd) {
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery();
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (!normalizedKeyword.isEmpty()) {
            // 搜索条件必须附着在当前租户条件之后，避免关键字查询扩大到其他企业线索。
            query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("source", normalizedKeyword));
        }
        String normalizedStatus = normalizeLeadStatus(status);
        if (normalizedStatus != null) {
            query.eq("status", normalizedStatus);
        }
        String normalizedSource = optionalString(source);
        if (normalizedSource != null) {
            // 来源筛选用于列表下拉的精确匹配，必须继续追加在 tenant_id 条件之后，不能信任前端提供租户范围。
            query.eq("source", normalizedSource);
        }
        if (ownerUserId != null) {
            // 负责人筛选用于销售人员视角定位线索，必须与 tenant_id 组合，避免跨企业读取相同用户编号的数据。
            query.eq("owner_user_id", ownerUserId);
        }
        if (unassignedOnly) {
            query.isNull("owner_user_id");
        }
        LocalDate parsedCreatedStart = optionalLocalDate(createdStart, "线索创建开始日期格式必须是 yyyy-MM-dd");
        LocalDate parsedCreatedEnd = optionalLocalDate(createdEnd, "线索创建结束日期格式必须是 yyyy-MM-dd");
        if (parsedCreatedStart != null && parsedCreatedEnd != null && parsedCreatedStart.isAfter(parsedCreatedEnd)) {
            throw new IllegalArgumentException("线索创建开始日期不能晚于结束日期");
        }
        if (parsedCreatedStart != null) {
            query.ge("created_at", parsedCreatedStart.atStartOfDay());
        }
        if (parsedCreatedEnd != null) {
            query.lt("created_at", parsedCreatedEnd.plusDays(1).atStartOfDay());
        }
        applyLeadFollowScope(query, followScope);
        return query;
    }

    /**
     * 构造客户查询条件，列表、分页等入口共用同一套租户隔离和关键字搜索语义。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, String keyword) {
        return tenantCustomerQuery(tenantId, keyword, null);
    }

    /**
     * 构造客户查询条件，普通成员读取路径会传入 ownerUserId 以限制到本人负责客户。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, String keyword, Long ownerUserId) {
        return tenantCustomerQuery(tenantId, keyword, null, ownerUserId);
    }

    /**
     * 构造客户查询条件，优先级筛选只追加合法枚举值，不能改变租户和负责人限制。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, String keyword, String priority, Long ownerUserId) {
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery();
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (!normalizedKeyword.isEmpty()) {
            // 搜索条件必须附着在当前租户条件之后，避免关键字查询扩大到其他企业客户。
            query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("contact_name", normalizedKeyword));
        }
        String normalizedPriority = normalizeCustomerPriorityFilter(priority);
        if (normalizedPriority != null) {
            query.eq("priority", normalizedPriority);
        }
        if (ownerUserId != null) {
            query.eq("owner_user_id", ownerUserId);
        }
        return query;
    }

    /**
     * 按线索跟进状态追加风险筛选，未跟进和逾期都在当前线索租户范围内用子查询判断。
     */
    private void applyLeadFollowScope(QueryWrapper<Lead> query, String followScope) {
        String normalizedScope = normalizeLeadFollowScope(followScope);
        if (normalizedScope == null) {
            return;
        }
        if ("unfollowed".equals(normalizedScope)) {
            query.apply("NOT EXISTS (SELECT 1 FROM crm_lead_follow_record lfr WHERE lfr.tenant_id = crm_lead.tenant_id AND lfr.lead_id = crm_lead.id)");
            return;
        }
        if ("overdue".equals(normalizedScope)) {
            LocalDateTime threshold = LocalDate.now().minusDays(3).plusDays(1).atStartOfDay();
            query.ne("status", "converted")
                    .apply("(NOT EXISTS (SELECT 1 FROM crm_lead_follow_record lfr WHERE lfr.tenant_id = crm_lead.tenant_id AND lfr.lead_id = crm_lead.id) OR NOT EXISTS (SELECT 1 FROM crm_lead_follow_record recent_lfr WHERE recent_lfr.tenant_id = crm_lead.tenant_id AND recent_lfr.lead_id = crm_lead.id AND recent_lfr.followed_at >= {0}))", threshold);
        }
    }

    /**
     * 构造商机查询条件，销售漏斗、列表和工作台统计都必须从当前租户范围继续追加筛选。
     */
    private QueryWrapper<Opportunity> tenantOpportunityQuery(Long tenantId, String stage, String status,
                                                             Long ownerUserId, Integer minAmountCent,
                                                             Integer maxAmountCent, String expectedCloseStart,
                                                             String expectedCloseEnd) {
        QueryWrapper<Opportunity> query = tenantScope(tenantId).opportunityQuery();
        String normalizedStage = normalizeOptionalOpportunityStage(stage);
        if (normalizedStage != null) {
            query.eq("stage", normalizedStage);
        }
        String normalizedStatus = normalizeOpportunityStatus(status);
        if (normalizedStatus != null) {
            query.eq("status", normalizedStatus);
        }
        if (ownerUserId != null) {
            // 商机负责人范围继续叠加在 tenant_id 上，避免同一用户编号跨企业串读商机。
            query.eq("owner_user_id", ownerUserId);
        }
        Integer normalizedMinAmount = optionalNonNegativeInteger(minAmountCent, "最小金额不能小于 0");
        Integer normalizedMaxAmount = optionalNonNegativeInteger(maxAmountCent, "最大金额不能小于 0");
        if (normalizedMinAmount != null && normalizedMaxAmount != null && normalizedMinAmount > normalizedMaxAmount) {
            throw new IllegalArgumentException("最小金额不能大于最大金额");
        }
        if (normalizedMinAmount != null) {
            query.ge("amount_cent", normalizedMinAmount);
        }
        if (normalizedMaxAmount != null) {
            query.le("amount_cent", normalizedMaxAmount);
        }
        LocalDate parsedExpectedCloseStart = optionalLocalDate(expectedCloseStart, "预计成交开始日期格式必须是 yyyy-MM-dd");
        LocalDate parsedExpectedCloseEnd = optionalLocalDate(expectedCloseEnd, "预计成交结束日期格式必须是 yyyy-MM-dd");
        if (parsedExpectedCloseStart != null && parsedExpectedCloseEnd != null
                && parsedExpectedCloseStart.isAfter(parsedExpectedCloseEnd)) {
            throw new IllegalArgumentException("预计成交开始日期不能晚于结束日期");
        }
        if (parsedExpectedCloseStart != null) {
            query.ge("expected_close_date", parsedExpectedCloseStart);
        }
        if (parsedExpectedCloseEnd != null) {
            query.le("expected_close_date", parsedExpectedCloseEnd);
        }
        return query;
    }

    /**
     * 构造跟进任务查询条件，任务列表必须始终绑定租户、状态范围和最小负责人数据权限。
     */
    private QueryWrapper<FollowTask> tenantFollowTaskQuery(Long tenantId, String scope, Long ownerUserId) {
        QueryWrapper<FollowTask> query = tenantScope(tenantId).followTaskQuery();
        String normalizedScope = normalizeFollowTaskScope(scope);
        LocalDate today = LocalDate.now();
        if ("completed".equals(normalizedScope)) {
            query.eq("status", "completed");
        } else if ("closed".equals(normalizedScope)) {
            query.eq("status", "closed");
        } else {
            query.eq("status", "pending");
            if ("today".equals(normalizedScope)) {
                query.le("due_at", today.plusDays(1).atStartOfDay());
            }
            if ("overdue".equals(normalizedScope)) {
                query.lt("due_at", today.atStartOfDay());
            }
        }
        if (ownerUserId != null) {
            query.eq("owner_user_id", ownerUserId);
        }
        query.orderByAsc("due_at");
        return query;
    }

    /**
     * 构造老板看板任务查询条件，保留 completed 与 pending 任务用于同时统计今日完成和逾期风险。
     */
    private QueryWrapper<FollowTask> bossDashboardFollowTaskQuery(Long tenantId, Long ownerUserId) {
        QueryWrapper<FollowTask> query = tenantScope(tenantId).followTaskQuery();
        if (ownerUserId != null) {
            query.eq("owner_user_id", ownerUserId);
        }
        return query;
    }

    /**
     * 规范化分页页码，避免前端传入 0 或负数导致分页插件行为不可控。
     */
    private long normalizePageNumber(long page) {
        return page < 1 ? 1 : page;
    }

    /**
     * 规范化分页大小，限制最大 100 条，避免单次请求拉取过多租户业务数据。
     */
    private long normalizePageSize(long pageSize) {
        if (pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 100);
    }

    /**
     * 获取线索 Mapper，转客户必须真实读取和更新线索状态。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 获取线索跟进记录 Mapper，跟进记录必须真实落库，不再回落演示数据。
     */
    private LeadFollowRecordMapper requireLeadFollowRecordMapper() {
        if (leadFollowRecordMapper == null) {
            throw new IllegalStateException("线索跟进记录组件不可用");
        }
        return leadFollowRecordMapper;
    }

    /**
     * 获取线索负责人历史 Mapper，负责人变更必须独立留痕，便于销售主管追溯分配过程。
     */
    private LeadAssignmentHistoryMapper requireLeadAssignmentHistoryMapper() {
        if (leadAssignmentHistoryMapper == null) {
            throw new IllegalStateException("线索负责人历史组件不可用");
        }
        return leadAssignmentHistoryMapper;
    }

    /**
     * 获取商机 Mapper，销售漏斗必须基于真实商机表聚合，不能只返回前端静态数据。
     */
    private OpportunityMapper requireOpportunityMapper() {
        if (opportunityMapper == null) {
            throw new IllegalStateException("商机查询组件不可用");
        }
        return opportunityMapper;
    }

    /**
     * 获取跟进任务 Mapper，今日待办必须基于独立任务表读写。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        if (followTaskMapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return followTaskMapper;
    }

    /**
     * 获取自动化规则 Mapper，自定义规则必须真实落库并接受套餐数量限制。
     */
    private AutomationRuleMapper requireAutomationRuleMapper() {
        if (automationRuleMapper == null) {
            throw new IllegalStateException("自动化规则组件不可用");
        }
        return automationRuleMapper;
    }

    /**
     * 获取租户 CRM 设置 Mapper，提醒规则和销售目标必须真实落库后才能被工作台复用。
     */
    private TenantCrmSettingMapper requireTenantCrmSettingMapper() {
        if (tenantCrmSettingMapper == null) {
            throw new IllegalStateException("CRM设置组件不可用");
        }
        return tenantCrmSettingMapper;
    }

    /**
     * 获取成员销售目标 Mapper，个人目标必须真实落库后才能进入工作台达成率统计。
     */
    private MemberSalesTargetMapper requireMemberSalesTargetMapper() {
        if (memberSalesTargetMapper == null) {
            throw new IllegalStateException("成员销售目标组件不可用");
        }
        return memberSalesTargetMapper;
    }

    /**
     * 获取客户负责人历史 Mapper，客户负责人变更必须结构化留痕以支撑客户时间线。
     */
    private CustomerOwnerHistoryMapper requireCustomerOwnerHistoryMapper() {
        if (customerOwnerHistoryMapper == null) {
            throw new IllegalStateException("客户负责人历史组件不可用");
        }
        return customerOwnerHistoryMapper;
    }

    /**
     * 获取客户内部备注 Mapper，客户协作备注必须真实落库并进入时间线。
     */
    private CustomerNoteMapper requireCustomerNoteMapper() {
        if (customerNoteMapper == null) {
            throw new IllegalStateException("客户备注组件不可用");
        }
        return customerNoteMapper;
    }

    /**
     * 获取商机阶段历史 Mapper，商机推进过程必须结构化留痕以支撑客户时间线。
     */
    private OpportunityStageHistoryMapper requireOpportunityStageHistoryMapper() {
        if (opportunityStageHistoryMapper == null) {
            throw new IllegalStateException("商机阶段历史组件不可用");
        }
        return opportunityStageHistoryMapper;
    }

    /**
     * 按当前租户和线索编号读取线索，确保租户后台不能修改其他企业销售数据。
     */
    private Lead loadTenantLeadForUpdate(LeadMapper leadMapper, Long tenantId, Long leadId) {
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery()
                .eq("id", leadId));
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        return lead;
    }

    /**
     * 按当前租户和线索编号执行线索更新，避免前置读取之后又退化为只按主键写入。
     */
    private void updateTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Lead lead) {
        leadMapper.update(lead, tenantScope(tenantId).leadQuery().eq("id", lead.getId()));
    }

    /**
     * 按当前租户和线索编号执行线索删除，确保删除动作和读取动作使用同一个租户边界。
     */
    private void deleteTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Long leadId) {
        leadMapper.delete(tenantScope(tenantId).leadQuery().eq("id", leadId));
    }

    /**
     * 按最小 CRM 数据权限读取线索，普通成员必须同时命中本人负责人条件，owner/admin 可读租户内全部线索。
     */
    private Lead loadTenantLeadForRead(LeadMapper leadMapper, Long tenantId, Long leadId,
                                       Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery().eq("id", leadId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Lead lead = leadMapper.selectOne(query);
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(lead.getOwnerUserId(), currentUserId, roleCode);
        return lead;
    }

    /**
     * 校验线索可参与合并，已转化线索已有客户追溯关系，本轮不通过删除方式处理。
     */
    private void ensureMergeableLead(Lead lead, String message) {
        if ("converted".equals(lead.getStatus()) || lead.getConvertedCustomerId() != null) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 按指定重复维度校验两条线索确实可合并，避免前端伪造类型导致误删非重复线索。
     */
    private void ensureDuplicateLeadValue(Lead masterLead, Lead mergedLead, String duplicateType) {
        String masterValue = duplicateLeadValue(masterLead, duplicateType);
        String mergedValue = duplicateLeadValue(mergedLead, duplicateType);
        if (masterValue == null || mergedValue == null || !masterValue.equals(mergedValue)) {
            throw new IllegalArgumentException("只能合并相同重复维度的线索");
        }
    }

    /**
     * 读取线索重复维度值，邮箱统一小写比较，名称和电话复用去空白后的展示值。
     */
    private String duplicateLeadValue(Lead lead, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return normalizeLeadPhoneForCompare(lead.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return normalizeLeadEmailForCompare(lead.getEmail());
        }
        return optionalString(lead.getName());
    }

    /**
     * 主线索缺少来源、负责人或联系方式时，从被合并线索继承已有信息；状态字段当前不伪造迁移。
     */
    private void fillMasterLeadFromMergedLeads(LeadMapper leadMapper, Lead masterLead, List<Lead> mergedLeads) {
        boolean changed = false;
        String source = optionalString(masterLead.getSource());
        String phone = optionalString(masterLead.getPhone());
        String email = optionalString(masterLead.getEmail());
        Long ownerUserId = masterLead.getOwnerUserId();
        for (Lead mergedLead : mergedLeads) {
            if (source == null) {
                String mergedSource = optionalString(mergedLead.getSource());
                if (mergedSource != null) {
                    source = mergedSource;
                    changed = true;
                }
            }
            if (ownerUserId == null && mergedLead.getOwnerUserId() != null) {
                ownerUserId = mergedLead.getOwnerUserId();
                changed = true;
            }
            if (phone == null) {
                String mergedPhone = optionalString(mergedLead.getPhone());
                if (mergedPhone != null) {
                    phone = mergedPhone;
                    changed = true;
                }
            }
            if (email == null) {
                String mergedEmail = optionalString(mergedLead.getEmail());
                if (mergedEmail != null) {
                    email = mergedEmail;
                    changed = true;
                }
            }
        }
        if (changed) {
            masterLead.updateBasicInfo(masterLead.getName(), source);
            masterLead.updateContactInfo(phone, email);
            if (masterLead.getOwnerUserId() == null && ownerUserId != null) {
                masterLead.assignOwner(ownerUserId);
            }
            updateTenantLeadWithinTenant(leadMapper, masterLead.getTenantId(), masterLead);
        }
    }

    /**
     * 将被合并线索的跟进记录迁移到主线索，保留销售沟通过程并限定当前租户范围。
     */
    private void migrateMergedLeadFollowRecords(Long tenantId, Long masterLeadId, List<Long> mergedLeadIds) {
        requireLeadFollowRecordMapper().update(null, new UpdateWrapper<LeadFollowRecord>()
                .eq("tenant_id", tenantId)
                .in("lead_id", mergedLeadIds)
                .set("lead_id", masterLeadId));
    }

    /**
     * 更新线索负责人并写入独立历史，批量和单条分配复用同一逻辑保证审计口径一致。
     */
    private void assignTenantLeadOwner(LeadMapper leadMapper, Long tenantId, Long actorUserId,
                                       Lead lead, Long ownerUserId) {
        Long fromOwnerUserId = lead.getOwnerUserId();
        lead.assignOwner(ownerUserId);
        updateTenantLeadWithinTenant(leadMapper, tenantId, lead);
        requireLeadAssignmentHistoryMapper().insert(new LeadAssignmentHistory(null, tenantId, lead.getId(),
                fromOwnerUserId, ownerUserId, actorUserId));
        writeTenantAuditLog(tenantId, actorUserId, "lead.assigned",
                "线索 " + lead.getId() + " 分配给成员 " + ownerUserId);
        createAssignedLeadFirstFollowTask(tenantId, actorUserId, lead, ownerUserId);
    }

    /**
     * 线索分配成功后生成首次跟进任务，确保新负责人接手后能在待办中看到下一步行动。
     */
    private void createAssignedLeadFirstFollowTask(Long tenantId, Long actorUserId, Lead lead, Long ownerUserId) {
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, tenantId, ownerUserId,
                "lead", lead.getId(), "跟进线索：" + lead.getName(),
                "线索分配后自动生成首次跟进任务", LocalDateTime.now().plusDays(1));
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.created",
                "线索 " + lead.getId() + " 分配后自动生成首次跟进任务，负责人=" + ownerUserId);
    }

    /**
     * 查询当前租户可参与自动分配的 active 成员，账号不可用的成员不会进入候选池。
     */
    private List<Long> assignableTenantMemberUserIds(Long tenantId) {
        List<TenantMember> members = requireTenantMemberMapper().selectList(tenantScope(tenantId)
                .tenantMemberQuery()
                .eq("status", "active")
                .orderByAsc("user_id"));
        List<Long> userIds = new ArrayList<>();
        for (TenantMember member : members) {
            UserAccount account = loadUserAccount(member.getUserId());
            if (account != null && "active".equals(account.getStatus())) {
                userIds.add(member.getUserId());
            }
        }
        return userIds;
    }

    /**
     * 统计候选成员当前负责线索数，作为自动分配的负载基线。
     */
    private Map<Long, Long> currentLeadOwnerLoads(LeadMapper leadMapper, Long tenantId, List<Long> memberUserIds) {
        Map<Long, Long> loads = new LinkedHashMap<>();
        for (Long userId : memberUserIds) {
            Long count = leadMapper.selectCount(tenantLeadQuery(tenantId, null, userId));
            loads.put(userId, count == null ? 0L : count);
        }
        return loads;
    }

    /**
     * 从候选成员中选择当前负载最低的负责人，负载相同时按成员列表顺序稳定选择。
     */
    private Long lowestLoadOwnerUserId(Map<Long, Long> ownerLoads, List<Long> memberUserIds) {
        Long selectedUserId = memberUserIds.get(0);
        Long selectedLoad = ownerLoads.get(selectedUserId);
        for (Long userId : memberUserIds) {
            Long load = ownerLoads.get(userId);
            if (load < selectedLoad) {
                selectedUserId = userId;
                selectedLoad = load;
            }
        }
        return selectedUserId;
    }

    /**
     * 获取客户 Mapper，转客户必须真实写入客户表。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
    }

    /**
     * 获取联系人 Mapper，联系人独立维护必须真实读写联系人表。
     */
    private ContactMapper requireContactMapper() {
        if (contactMapper == null) {
            throw new IllegalStateException("联系人查询组件不可用");
        }
        return contactMapper;
    }

    /**
     * 按当前租户、客户和联系人编号读取联系人，所有编辑删除动作必须先通过该租户边界校验。
     */
    private Contact loadTenantCustomerContactWithinTenant(ContactMapper contactMapper,
                                                          Long tenantId,
                                                          Long customerId,
                                                          Long contactId) {
        Contact contact = contactMapper.selectOne(contactIdentityQuery(tenantId, customerId, contactId));
        if (contact == null) {
            throw new IllegalArgumentException("联系人不存在或不属于当前客户");
        }
        return contact;
    }

    /**
     * 构造联系人身份查询条件，统一绑定 tenant_id、customer_id 和联系人 id，避免不同入口条件漂移。
     */
    private QueryWrapper<Contact> contactIdentityQuery(Long tenantId, Long customerId, Long contactId) {
        return tenantScope(tenantId).contactQuery(customerId)
                .eq("id", contactId);
    }

    /**
     * 当新建或编辑联系人被设为主要联系人时，先取消同一客户下其他联系人主标记，保证单客户只有一个主联系人。
     */
    private void clearOtherPrimaryContactsWhenNeeded(ContactMapper contactMapper,
                                                     Long tenantId,
                                                     Long customerId,
                                                     Boolean primaryContact) {
        if (!Boolean.TRUE.equals(primaryContact)) {
            return;
        }
        contactMapper.update(null, new UpdateWrapper<Contact>()
                .set("is_primary", false)
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("is_primary", true));
    }

    /**
     * 新增联系人时将数据库主联系人唯一约束冲突转换为稳定业务错误，避免 SQL 或索引名暴露给前端。
     */
    private void insertContactWithPrimaryConflictHandling(ContactMapper contactMapper, Contact contact) {
        try {
            contactMapper.insert(contact);
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException(ex);
        }
    }

    /**
     * 更新联系人时按当前租户、客户和联系人编号执行最终写入，并统一处理主联系人唯一约束冲突。
     */
    private void updateContactWithPrimaryConflictHandling(ContactMapper contactMapper,
                                                          Long tenantId,
                                                          Long customerId,
                                                          Contact contact) {
        try {
            int updated = contactMapper.update(contact, contactIdentityQuery(tenantId, customerId, contact.getId()));
            if (updated <= 0) {
                throw new IllegalStateException("联系人更新失败，请稍后重试");
            }
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException(ex);
        }
    }

    /**
     * 将底层唯一索引冲突降级为中文业务提示，不把驱动异常、SQL 片段或表结构传给调用方。
     */
    private IllegalStateException contactPrimaryConflictException(DataIntegrityViolationException ex) {
        log.warn("主联系人唯一约束冲突，已转换为业务错误: errorType={}", ex.getClass().getSimpleName());
        return new IllegalStateException("当前客户已存在主要联系人，请刷新后重试");
    }

    /**
     * 按当前租户和客户编号读取客户，确保租户后台不能读取或修改其他企业客户资料。
     */
    private Customer loadTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(tenantScope(tenantId).customerQuery()
                .eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 按当前租户和客户编号执行客户更新，避免前置读取后最终写入退化为只按主键更新。
     */
    private void updateTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Customer customer) {
        customerMapper.update(customer, tenantScope(tenantId).customerQuery().eq("id", customer.getId()));
    }

    /**
     * 按当前租户和客户编号执行客户删除，确保删除动作与读取动作使用同一个租户边界。
     */
    private void deleteTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        customerMapper.delete(tenantScope(tenantId).customerQuery().eq("id", customerId));
    }

    /**
     * 按最小 CRM 数据权限读取客户，普通成员必须同时命中本人负责人条件，owner/admin 可读租户内全部客户。
     */
    private Customer loadTenantCustomerForRead(CustomerMapper customerMapper, Long tenantId, Long customerId,
                                               Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Customer customer = customerMapper.selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(customer.getOwnerUserId(), currentUserId, roleCode);
        return customer;
    }

    /**
     * 按最小 CRM 数据权限读取商机，普通成员必须同时命中本人负责范围。
     */
    private Opportunity loadTenantOpportunityForRead(OpportunityMapper mapper, Long tenantId, Long opportunityId,
                                                     Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Opportunity> query = tenantScope(tenantId).opportunityQuery().eq("id", opportunityId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Opportunity opportunity = mapper.selectOne(query);
        if (opportunity == null) {
            throw new IllegalArgumentException("商机不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(opportunity.getOwnerUserId(), currentUserId, roleCode);
        return opportunity;
    }

    /**
     * 按当前租户和商机编号执行商机更新，避免阶段推进或资料编辑最终退化为只按主键更新。
     */
    private void updateTenantOpportunityWithinTenant(OpportunityMapper mapper, Long tenantId, Opportunity opportunity) {
        mapper.update(opportunity, tenantScope(tenantId).opportunityQuery().eq("id", opportunity.getId()));
    }

    /**
     * 按当前租户和跟进任务编号执行任务更新，避免状态变更最终退化为只按主键更新。
     */
    private void updateTenantFollowTaskWithinTenant(FollowTaskMapper mapper, Long tenantId, FollowTask task) {
        mapper.update(task, tenantScope(tenantId).followTaskQuery().eq("id", task.getId()));
    }

    /**
     * 按当前租户、成员和月份更新成员销售目标，避免目标保存退化为只按主键写入。
     */
    private void updateTenantMemberSalesTargetWithinTenant(MemberSalesTargetMapper mapper,
                                                           Long tenantId,
                                                           MemberSalesTarget target) {
        mapper.update(target, memberSalesTargetQuery(tenantId, target.getOwnerUserId(), target.getTargetMonth()));
    }

    /**
     * 按最小 CRM 数据权限读取跟进任务，普通销售只能完成本人任务。
     */
    private FollowTask loadTenantFollowTaskForRead(FollowTaskMapper mapper, Long tenantId, Long taskId,
                                                   Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<FollowTask> query = tenantScope(tenantId).followTaskQuery().eq("id", taskId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        FollowTask task = mapper.selectOne(query);
        if (task == null) {
            throw new IllegalArgumentException("跟进任务不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(task.getOwnerUserId(), currentUserId, roleCode);
        return task;
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 根据线索池视图计算负责人范围，普通销售无论选择何种视图都只能回到本人线索范围。
     */
    private Long effectiveLeadPoolOwnerScope(Long currentUserId, String roleCode,
                                             Long requestedOwnerUserId, String viewScope) {
        if (!canReadAllCrm(roleCode)) {
            return currentUserId;
        }
        if ("mine".equals(viewScope)) {
            return currentUserId;
        }
        if ("unassigned".equals(viewScope)) {
            return null;
        }
        return requestedOwnerUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 获取成员 Mapper，成员邀请必须真实写入租户成员关系。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        return tenantMemberMapper;
    }

    /**
     * 获取租户 Mapper，企业资料维护必须真实更新租户主表。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 获取用户账号 Mapper，成员邀请只允许把已注册账号加入企业。
     */
    private UserAccountMapper requireUserAccountMapper() {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalStateException("用户查询组件不可用");
        }
        return userAccountMapper;
    }

    /**
     * 规范化租户成员角色，避免前端传入未定义角色破坏后续 RBAC 规则。
     */
    private String normalizeTenantRole(Object value) {
        String roleCode = optionalString(value);
        if (roleCode == null) {
            return "member";
        }
        if ("admin".equals(roleCode) || "member".equals(roleCode) || "owner".equals(roleCode)) {
            return roleCode;
        }
        throw new IllegalArgumentException("成员角色无效");
    }

    /**
     * 规范化成员状态，只允许写入启用和停用两种业务状态。
     */
    private String normalizeMemberStatus(Object value) {
        String status = optionalString(value);
        if ("active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("成员状态无效");
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空名称写入 CRM 核心表。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选布尔字段，联系人主标记未传入时按 false 处理，避免前端旧版本提交被误拒。
     */
    private Boolean optionalBooleanValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return false;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException("布尔字段格式不正确");
    }

    /**
     * 按顺序读取请求体中的候选字段，用于兼容前端新旧参数名但仍保持服务端统一语义。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 规范化企业联系邮箱，未填写时允许为空，填写时至少满足基础邮箱格式要求。
     */
    private String normalizeTenantContactEmail(Object value) {
        String email = optionalString(value);
        if (email == null) {
            return null;
        }
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("联系邮箱格式不正确");
        }
        return email;
    }

    /**
     * 生成企业资料更新审计摘要，只记录非敏感基础资料，避免把联系方式之外的敏感内容写入审计。
     */
    private String tenantProfileAuditDetail(String name, String industry, String contactName) {
        StringBuilder detail = new StringBuilder("企业资料更新为名称=").append(name);
        if (industry != null) {
            detail.append("，行业=").append(industry);
        }
        if (contactName != null) {
            detail.append("，联系人=").append(contactName);
        }
        return detail.toString();
    }

    /**
     * 读取必填数字参数，供负责人分配等需要服务端可信编号的业务动作使用。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取批量线索编号，去除重复编号并限制单次处理量，避免一次请求锁定过多销售数据。
     */
    private List<Long> leadIdsValue(Object value) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("请选择要分配的线索");
        }
        List<?> rawIds = (List<?>) value;
        if (rawIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要分配的线索");
        }
        List<Long> leadIds = new ArrayList<>();
        for (Object rawId : rawIds) {
            Long leadId = longValue(rawId, "线索编号格式无效");
            if (!leadIds.contains(leadId)) {
                leadIds.add(leadId);
            }
        }
        if (leadIds.size() > 100) {
            throw new IllegalArgumentException("单次最多分配 100 条线索");
        }
        return leadIds;
    }

    /**
     * 读取重复合并线索编号，保留重复编号错误而不是静默去重，防止前端误提交造成误判。
     */
    private List<Long> mergeLeadIdsValue(Object value, Long masterLeadId) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("请选择要合并的线索");
        }
        List<?> rawIds = (List<?>) value;
        if (rawIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要合并的线索");
        }
        List<Long> leadIds = new ArrayList<>();
        for (Object rawId : rawIds) {
            Long leadId = longValue(rawId, "线索编号格式无效");
            if (masterLeadId.equals(leadId)) {
                throw new IllegalArgumentException("主线索不能同时作为被合并线索");
            }
            if (leadIds.contains(leadId)) {
                throw new IllegalArgumentException("被合并线索编号不能重复");
            }
            leadIds.add(leadId);
        }
        if (leadIds.size() > 100) {
            throw new IllegalArgumentException("单次最多合并 100 条线索");
        }
        return leadIds;
    }

    /**
     * 读取非负整数参数，平台套餐价格允许为 0 以支持免费版，但不允许负数破坏订单金额。
     */
    private int nonNegativeIntValue(Object value, String missingMessage, String negativeMessage) {
        int parsedValue = intValue(value, missingMessage);
        if (parsedValue < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return parsedValue;
    }

    /**
     * 读取可选非负整数筛选值，空值代表不追加筛选条件，负数直接作为业务参数错误返回。
     */
    private Integer optionalNonNegativeInteger(Integer value, String negativeMessage) {
        if (value == null) {
            return null;
        }
        if (value < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return value;
    }

    /**
     * 读取正整数参数，套餐成员和客户容量必须大于 0 才能参与权益校验。
     */
    private int positiveIntValue(Object value, String missingMessage, String invalidMessage) {
        int parsedValue = intValue(value, missingMessage);
        if (parsedValue <= 0) {
            throw new IllegalArgumentException(invalidMessage);
        }
        return parsedValue;
    }

    /**
     * 读取整数参数，兼容 JSON 数字和字符串数字，错误时返回清晰业务提示。
     */
    private int intValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选整数参数，未传值时使用服务端默认值，避免旧前端必须立即补齐新配置字段。
     */
    private Integer optionalIntValue(Object value, Integer defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return intValue(value, "数字格式无效");
    }

    /**
     * 读取布尔开关参数，平台功能权益只接受明确的 true 或 false。
     */
    private boolean booleanValue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException("功能开关必须是布尔值");
    }

    /**
     * 读取可选数字参数，未传值时使用服务端默认编号，避免前端必须传入当前操作者编号。
     */
    private Long optionalLongValue(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return longValue(value, "编号格式无效");
    }

    /**
     * 校验线索负责人必须是当前租户内 active 成员，避免把业务数据分配给停用或外部账号。
     */
    private void ensureAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        TenantMember member = tenantMemberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", ownerUserId));
        if (member == null) {
            throw new IllegalArgumentException("负责人不存在或不属于当前企业");
        }
        if (!"active".equals(member.getStatus())) {
            throw new IllegalStateException("负责人不可用");
        }
        UserAccount account = loadUserAccount(ownerUserId);
        if (account == null || !"active".equals(account.getStatus())) {
            throw new IllegalStateException("负责人账号不可用");
        }
    }

    /**
     * 查询套餐列表，供租户订阅页和平台套餐配置页复用。
     */
    public List<Map<String, Object>> plans() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper != null) {
            List<Plan> persistedPlans = planMapper.selectList(null);
            if (persistedPlans != null && !persistedPlans.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Plan plan : persistedPlans) {
                    rows.add(planRow(plan));
                }
                return rows;
            }
        }
        return demoPlans();
    }

    /**
     * 平台编辑套餐配置，真实更新 billing_plan，后续订单金额和套餐权益都会以更新后的服务端定义为准。
     */
    public Map<String, Object> updatePlatformPlan(Long actorUserId, String planCode, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "套餐名称不能为空");
        int priceCent = nonNegativeIntValue(body.get("priceCent"), "套餐价格不能为空", "套餐价格不能小于 0");
        int memberLimit = positiveIntValue(body.get("memberLimit"), "成员上限不能为空", "成员上限必须大于 0");
        int customerLimit = positiveIntValue(body.get("customerLimit"), "客户上限不能为空", "客户上限必须大于 0");
        boolean exportEnabled = booleanValue(body.get("exportEnabled"));
        boolean analyticsEnabled = booleanValue(body.get("analyticsEnabled"));
        PlanMapper planMapper = requirePlanMapper();
        Plan plan = planMapper.selectById(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        plan.updateDefinition(name, priceCent, memberLimit, customerLimit, exportEnabled, analyticsEnabled);
        planMapper.updateById(plan);
        writePlatformAuditLog(actorUserId, "plan.updated", planUpdateAuditDetail(plan));
        return planRow(plan);
    }

    /**
     * 平台手动调整租户订阅，真实写入订阅表并记录租户审计，便于运营处理线下续费或补偿开通。
     */
    public Map<String, Object> manualAdjustTenantSubscription(Long actorUserId, Long tenantId, Map<String, Object> body) {
        String planCode = stringValue(body.get("planCode"), "套餐编码不能为空");
        String reason = stringValue(body.get("reason"), "手动调整原因不能为空");
        TenantMapper tenantMapper = requireTenantMapper();
        if (tenantMapper.selectById(tenantId) == null) {
            throw new IllegalArgumentException("租户不存在");
        }
        PlanMapper planMapper = requirePlanMapper();
        if (planMapper.selectById(planCode) == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            subscription = new Subscription(null, tenantId, planCode, "manual");
            subscriptionMapper.insert(subscription);
        } else {
            subscription.activate(planCode, "manual");
            subscriptionMapper.updateById(subscription);
        }
        writeTenantAuditLog(tenantId, actorUserId, "subscription.manual_adjusted",
                "平台手动调整租户 " + tenantId + " 套餐为 " + planCode + "，原因=" + reason);
        return subscriptionRow(subscription);
    }

    /**
     * 预览租户套餐升级或降级的最小差价规则，金额只来自服务端套餐和订阅，不接受前端报价。
     */
    public Map<String, Object> previewPlatformTenantPlanChange(Long tenantId, Map<String, Object> body) {
        String targetPlanCode = stringValue(body.get("targetPlanCode"), "目标套餐不能为空");
        Subscription subscription = requireSubscriptionMapper().selectOne(tenantScope(tenantId).subscriptionQuery()
                .eq("status", "active"));
        if (subscription == null) {
            throw new IllegalStateException("当前租户暂无有效订阅");
        }
        PlanMapper planMapper = requirePlanMapper();
        Plan currentPlan = planMapper.selectById(subscription.getPlanCode());
        Plan targetPlan = planMapper.selectById(targetPlanCode);
        if (currentPlan == null) {
            throw new IllegalStateException("当前套餐不存在");
        }
        if (targetPlan == null) {
            throw new IllegalArgumentException("目标套餐不存在");
        }
        int remainingDays = remainingSubscriptionDays(subscription, currentPlan);
        String changeType = planChangeType(currentPlan, targetPlan);
        int dueAmountCent = planChangeDueAmountCent(currentPlan, targetPlan, remainingDays, changeType);
        String effectivePolicy = planChangeEffectivePolicy(changeType);
        return row(
                "tenantId", tenantId,
                "currentPlanCode", currentPlan.getCode(),
                "currentPlanName", currentPlan.getName(),
                "currentPriceCent", currentPlan.getPriceCent(),
                "targetPlanCode", targetPlan.getCode(),
                "targetPlanName", targetPlan.getName(),
                "targetPriceCent", targetPlan.getPriceCent(),
                "remainingDays", remainingDays,
                "changeType", changeType,
                "dueAmountCent", dueAmountCent,
                "refundAmountCent", 0,
                "effectivePolicy", effectivePolicy,
                "billingNote", planChangeBillingNote(changeType)
        );
    }

    /**
     * 计算当前订阅剩余天数，免费版无到期时间时按一个完整试用周期估算差价。
     */
    private int remainingSubscriptionDays(Subscription subscription, Plan currentPlan) {
        if (subscription.getExpiresAt() == null) {
            return "free".equals(currentPlan.getCode()) ? 30 : 0;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return (int) Math.max(0, Math.min(30, days));
    }

    /**
     * 根据服务端套餐价格判断套餐变更方向，用于决定补款、降级或无变化策略。
     */
    private String planChangeType(Plan currentPlan, Plan targetPlan) {
        if (currentPlan.getCode().equals(targetPlan.getCode()) || currentPlan.getPriceCent() == targetPlan.getPriceCent()) {
            return "no_change";
        }
        return targetPlan.getPriceCent() > currentPlan.getPriceCent() ? "upgrade" : "downgrade";
    }

    /**
     * 计算升级应补金额，降级不自动退款，避免小范围人工运营阶段出现无审核退款。
     */
    private int planChangeDueAmountCent(Plan currentPlan, Plan targetPlan, int remainingDays, String changeType) {
        if (!"upgrade".equals(changeType)) {
            return 0;
        }
        if (remainingDays <= 0 || "free".equals(currentPlan.getCode())) {
            return targetPlan.getPriceCent();
        }
        int priceDiff = targetPlan.getPriceCent() - currentPlan.getPriceCent();
        return (int) Math.ceil(priceDiff * remainingDays / 30.0d);
    }

    /**
     * 返回套餐变更生效策略，升级需支付后立即生效，降级只做到期后生效提示。
     */
    private String planChangeEffectivePolicy(String changeType) {
        if ("upgrade".equals(changeType)) {
            return "immediate_after_payment";
        }
        if ("downgrade".equals(changeType)) {
            return "after_current_period";
        }
        return "unchanged";
    }

    /**
     * 生成平台可读的账务说明，帮助运营在人工沟通时解释金额来源。
     */
    private String planChangeBillingNote(String changeType) {
        if ("upgrade".equals(changeType)) {
            return "升级按当前订阅剩余天数补差价";
        }
        if ("downgrade".equals(changeType)) {
            return "降级不自动退款，如需退款必须走人工退款记录";
        }
        return "套餐未变化，无需补差价";
    }

    /**
     * 创建平台升级差价订单，订单金额复用服务端差价预览结果，避免前端传价影响真实账务。
     */
    public Map<String, Object> createPlatformTenantUpgradeOrder(Long actorUserId, Long tenantId, Map<String, Object> body) {
        Map<String, Object> preview = previewPlatformTenantPlanChange(tenantId, body);
        if (!"upgrade".equals(preview.get("changeType")) || ((Number) preview.get("dueAmountCent")).intValue() <= 0) {
            throw new IllegalStateException("只有升级补差价允许创建支付订单");
        }
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        String targetPlanCode = String.valueOf(preview.get("targetPlanCode"));
        int dueAmountCent = ((Number) preview.get("dueAmountCent")).intValue();
        Order order = new Order(null, tenantId, nextOrderNo(), targetPlanCode, "upgrade", channel, dueAmountCent);
        requireOrderMapper().insert(order);
        writePlatformAuditLog(actorUserId, "order.upgrade_created",
                "租户 " + tenantId + " 创建升级差价订单 " + order.getOrderNo()
                        + "，目标套餐=" + targetPlanCode + "，金额=" + dueAmountCent);
        return orderRow(order);
    }

    /**
     * 创建租户套餐订单，真实 Mapper 可用时写入 billing_order，金额始终来自服务端套餐配置。
     */
    public Map<String, Object> createTenantOrder(Long tenantId, Map<String, Object> body) {
        String planCode = String.valueOf(body.getOrDefault("planCode", "free"));
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        Plan plan = findPlan(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        Order order = new Order(null, tenantId, nextOrderNo(), plan.getCode(), "purchase", channel, plan.getPriceCent());
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            orderMapper.insert(order);
        }
        return orderRow(order);
    }

    /**
     * 创建租户续费订单，续费套餐只能来自当前订阅，避免前端伪造 planCode 造成续费金额被篡改。
     */
    public Map<String, Object> createTenantRenewalOrder(Long tenantId, Map<String, Object> body) {
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            throw new IllegalStateException("当前租户暂无可续费订阅");
        }
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        Plan plan = findPlan(subscription.getPlanCode());
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        Order order = new Order(null, tenantId, nextOrderNo(), plan.getCode(), "renewal", channel, plan.getPriceCent());
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            orderMapper.insert(order);
        }
        Map<String, Object> data = orderRow(order);
        data.put("renewal", true);
        enrichTenantPaymentOrder(data, order, subscription, plan);
        return data;
    }

    /**
     * 查询当前租户内指定账单订单，订单号和租户编号联合限定，避免租户通过订单号读取其他企业订单。
     */
    public Map<String, Object> tenantBillingOrderDetail(Long tenantId, String orderNo) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        Order order = requireOrderMapper().selectOne(tenantScope(tenantId).orderQuery()
                .eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = findPlan(order.getPlanCode());
        Map<String, Object> data = orderRow(order);
        enrichTenantPaymentOrder(data, order, subscription, plan);
        return data;
    }

    /**
     * 为租户支付页补充支付有效期、mock 支付单和续费预览；这些字段不落库，真实状态仍以订单和订阅表为准。
     */
    private void enrichTenantPaymentOrder(Map<String, Object> data, Order order, Subscription subscription, Plan plan) {
        data.put("paymentExpiresAt", paymentExpiresAt(order));
        data.put("paymentMock", paymentMock(order));
        data.put("subscription", subscriptionRow(subscription));
        if ("renewal".equals(normalizedOrderType(order))) {
            data.put("renewal", true);
            data.put("renewalPreview", renewalPreview(order, subscription, plan));
        }
    }

    /**
     * 计算 mock 支付有效期，当前阶段只展示过期时间，真正自动关单后续单独迭代。
     */
    private LocalDateTime paymentExpiresAt(Order order) {
        LocalDateTime createdAt = order.getCreatedAt() == null ? LocalDateTime.now() : order.getCreatedAt();
        return createdAt.plusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
    }

    /**
     * 构造支付页展示用的 mock 支付信息，不包含真实网关密钥、签名或 Token。
     */
    private Map<String, Object> paymentMock(Order order) {
        String paymentNo = "MOCK-PAY-" + order.getOrderNo();
        return row(
                "provider", order.getChannel() + "_mock",
                "channel", order.getChannel(),
                "paymentNo", paymentNo,
                "payeeName", "CRM SaaS 模拟收款方",
                "paymentRemark", "续费订单 " + order.getOrderNo(),
                "mockQrText", "MOCK_QR|" + order.getOrderNo() + "|" + order.getChannel() + "|" + order.getAmountCent(),
                "realCharge", false,
                "nextAction", "确认支付会走 mock 成功回调，不会真实扣款"
        );
    }

    /**
     * 计算续费支付完成后的预计到期时间，未过期订阅顺延，过期或历史空字段从当前时间重算。
     */
    private Map<String, Object> renewalPreview(Order order, Subscription subscription, Plan plan) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime currentExpiresAt = subscription == null ? null : subscription.getExpiresAt();
        LocalDateTime baseTime = currentExpiresAt != null && currentExpiresAt.isAfter(now) ? currentExpiresAt : now;
        return row(
                "planCode", order.getPlanCode(),
                "planName", plan == null ? planName(order.getPlanCode()) : plan.getName(),
                "currentExpiresAt", currentExpiresAt,
                "renewDays", 30,
                "expectedExpiresAt", baseTime.plusDays(30),
                "billingNote", "支付完成后订阅将顺延 30 天"
        );
    }

    /**
     * 扫描并关闭超过 mock 支付有效期的待支付订单，供定时任务和后续平台手动入口复用。
     */
    public Map<String, Object> closeExpiredPendingBillingOrders() {
        return closeExpiredPendingBillingOrders(LocalDateTime.now());
    }

    /**
     * 按指定时间关闭过期待支付订单；仅处理 pending 订单，避免已支付或失败订单被自动流程回退。
     */
    public Map<String, Object> closeExpiredPendingBillingOrders(LocalDateTime now) {
        LocalDateTime effectiveNow = now == null ? LocalDateTime.now() : now;
        OrderMapper orderMapper = requireOrderMapper();
        List<Order> orders = orderMapper.selectList(new QueryWrapper<Order>().eq("status", "pending"));
        if (orders == null) {
            orders = new ArrayList<>();
        }
        List<String> closedOrderNos = new ArrayList<>();
        for (Order order : orders) {
            if (!isExpiredPendingBillingOrder(order, effectiveNow)) {
                continue;
            }
            order.markClosed("支付超时自动关单");
            orderMapper.updateById(order);
            closedOrderNos.add(order.getOrderNo());
        }
        if (!closedOrderNos.isEmpty()) {
            writePlatformAuditLog(null, "order.auto_closed",
                    "自动关闭过期待支付订单 " + closedOrderNos.size() + " 笔，订单=" + String.join(",", closedOrderNos));
        }
        return row(
                "checkedCount", orders.size(),
                "closedCount", closedOrderNos.size(),
                "paymentExpireMinutes", MOCK_PAYMENT_EXPIRE_MINUTES,
                "closedOrderNos", closedOrderNos
        );
    }

    /**
     * 判断订单是否超过 mock 支付有效期，缺少创建时间的历史脏数据先跳过，避免误关单。
     */
    private boolean isExpiredPendingBillingOrder(Order order, LocalDateTime now) {
        if (order == null || !"pending".equals(order.getStatus()) || order.getCreatedAt() == null) {
            return false;
        }
        LocalDateTime expiresAt = order.getCreatedAt().plusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
        return !expiresAt.isAfter(now);
    }

    /**
     * 模拟订单支付成功，更新订单状态并激活当前租户订阅，作为接入真实支付前的业务闭环。
     */
    public Map<String, Object> markTenantOrderPaid(Long tenantId, Long actorUserId, String orderNo, Map<String, Object> body) {
        OrderMapper orderMapper = requireOrderMapper();
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Order order = orderMapper.selectOne(tenantScope(tenantId).orderQuery()
                .eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        String providerTradeNo = String.valueOf(body.getOrDefault("providerTradeNo", "manual-" + orderNo));
        String handledResult = resolvePaymentCallbackHandledResult(order.getStatus(), "paid");
        writePaymentCallbackRecord(order, "paid", providerTradeNo, null,
                "tenant_mock_success", handledResult);
        if ("paid".equals(order.getStatus())) {
            // 支付平台可能重复回调，已支付订单只返回当前订阅，避免重复写账务状态。
            Subscription subscription = loadSubscriptionForPaymentResult(subscriptionMapper, order.getTenantId());
            Map<String, Object> data = orderRow(order);
            data.put("providerTradeNo", order.getProviderTradeNo());
            data.put("subscription", subscriptionRow(subscription));
            data.put("handledResult", handledResult);
            return data;
        }
        order.markPaid(providerTradeNo);
        orderMapper.updateById(order);
        Subscription subscription = activateSubscription(subscriptionMapper, order.getTenantId(), order.getPlanCode());
        writeTenantAuditLog(tenantId, actorUserId, "payment.succeeded",
                "订单 " + orderNo + " 支付成功，开通套餐 " + order.getPlanCode());
        Map<String, Object> data = orderRow(order);
        data.put("providerTradeNo", order.getProviderTradeNo());
        data.put("subscription", subscriptionRow(subscription));
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 模拟订单支付失败，更新订单失败状态并写入失败支付审计，作为异常订单处理的轻量闭环。
     */
    public Map<String, Object> markTenantOrderFailed(Long tenantId, Long actorUserId, String orderNo, Map<String, Object> body) {
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(tenantScope(tenantId).orderQuery()
                .eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        String providerTradeNo = String.valueOf(body.getOrDefault("providerTradeNo", "failed-" + orderNo));
        String failureReason = optionalString(body.get("reason"));
        if (failureReason == null) {
            failureReason = "支付失败";
        }
        String handledResult = resolvePaymentCallbackHandledResult(order.getStatus(), "failed");
        writePaymentCallbackRecord(order, "failed", providerTradeNo, failureReason,
                "tenant_mock_failed", handledResult);
        if ("paid".equals(order.getStatus()) || "failed".equals(order.getStatus())) {
            // 已支付订单不能被失败回调回滚；已失败订单重复失败回调保持幂等。
            Map<String, Object> data = orderRow(order);
            data.put("handledResult", handledResult);
            return data;
        }
        order.markFailed(providerTradeNo, failureReason);
        orderMapper.updateById(order);
        writeTenantAuditLog(tenantId, actorUserId, "payment.failed",
                "订单 " + orderNo + " 支付失败，原因=" + failureReason);
        Map<String, Object> data = orderRow(order);
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 支付成功后续费租户订阅，已有订阅按当前到期时间或当前时间延长 30 天，暂无订阅则创建新记录。
     */
    private Subscription activateSubscription(SubscriptionMapper subscriptionMapper, Long tenantId, String planCode) {
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            subscription = new Subscription(null, tenantId, planCode, "payment");
            subscriptionMapper.insert(subscription);
            return subscription;
        }
        // 支付成功只在订单首次进入 paid 时调用；重复 paid 回调会走只读路径，避免幂等场景重复续期。
        subscription.renewByPayment(planCode);
        subscriptionMapper.updateById(subscription);
        return subscription;
    }

    /**
     * 读取支付结果对应订阅，重复回调只查询不写入，避免破坏支付幂等性。
     */
    private Subscription loadSubscriptionForPaymentResult(SubscriptionMapper subscriptionMapper, Long tenantId) {
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            throw new IllegalStateException("已支付订单缺少订阅记录");
        }
        return subscription;
    }

    /**
     * 将订阅实体转换为接口返回字段，便于前端支付后刷新当前套餐状态。
     */
    private Map<String, Object> subscriptionRow(Subscription subscription) {
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "status", subscription.getStatus(),
                "source", subscription.getSource(),
                "expiresAt", subscription.getExpiresAt(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", subscriptionRemainingDays(subscription)
        );
    }

    /**
     * 获取订单 Mapper，支付成功必须真实更新订单，避免只返回前端假状态。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
    }

    /**
     * 获取订阅 Mapper，支付成功必须真实激活订阅权益。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return subscriptionMapper;
    }

    /**
     * 获取套餐 Mapper，平台编辑套餐必须真实落库，不能只返回前端临时状态。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
    }

    /**
     * 按套餐编码查询服务端套餐定义，优先读取真实套餐表，缺失时使用演示套餐兜底。
     */
    private Plan findPlan(String planCode) {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper != null) {
            Plan plan = planMapper.selectById(planCode);
            if (plan != null) {
                return plan;
            }
        }
        for (Map<String, Object> demoPlan : demoPlans()) {
            if (planCode.equals(demoPlan.get("code"))) {
                return new Plan(
                        String.valueOf(demoPlan.get("code")),
                        String.valueOf(demoPlan.get("name")),
                        (Integer) demoPlan.get("priceCent"),
                        (Integer) demoPlan.get("memberLimit"),
                        (Integer) demoPlan.get("customerLimit"),
                        (Integer) demoPlan.get("leadLimit"),
                        Boolean.TRUE.equals(demoPlan.get("exportEnabled")),
                        Boolean.TRUE.equals(demoPlan.get("analyticsEnabled")),
                        (Integer) demoPlan.get("monthlyExportLimit"),
                        (Integer) demoPlan.get("automationRuleLimit"),
                        String.valueOf(demoPlan.get("reportLevel"))
                );
            }
        }
        return null;
    }

    /**
     * 生成业务订单号，先保证本地唯一性，后续接入数据库唯一约束冲突重试。
     */
    private String nextOrderNo() {
        return "SO" + System.currentTimeMillis() + orderNoGenerator.incrementAndGet();
    }

    /**
     * 返回演示套餐数据，作为数据库未启用或套餐表尚未初始化时的页面兜底。
     */
    private List<Map<String, Object>> demoPlans() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("code", "free", "name", "免费版", "priceCent", 0, "memberLimit", 3, "customerLimit", 20,
                "leadLimit", 50, "exportEnabled", false, "analyticsEnabled", false,
                "monthlyExportLimit", 0, "automationRuleLimit", 0, "reportLevel", "none"));
        rows.add(row("code", "basic", "name", "基础版", "priceCent", 9900, "memberLimit", 20, "customerLimit", 500,
                "leadLimit", 2000, "exportEnabled", true, "analyticsEnabled", false,
                "monthlyExportLimit", 20, "automationRuleLimit", 3, "reportLevel", "basic"));
        rows.add(row("code", "professional", "name", "专业版", "priceCent", 29900, "memberLimit", 100, "customerLimit", 5000,
                "leadLimit", 20000, "exportEnabled", true, "analyticsEnabled", true,
                "monthlyExportLimit", 200, "automationRuleLimit", 20, "reportLevel", "advanced"));
        return rows;
    }

    /**
     * 将套餐实体转换为前端页面需要的统一字段结构。
     */
    private Map<String, Object> planRow(Plan plan) {
        return row(
                "code", plan.getCode(),
                "name", plan.getName(),
                "priceCent", plan.getPriceCent(),
                "memberLimit", plan.getMemberLimit(),
                "customerLimit", plan.getCustomerLimit(),
                "leadLimit", plan.getLeadLimit(),
                "exportEnabled", plan.isExportEnabled(),
                "analyticsEnabled", plan.isAnalyticsEnabled(),
                "monthlyExportLimit", plan.getMonthlyExportLimit(),
                "automationRuleLimit", plan.getAutomationRuleLimit(),
                "reportLevel", plan.getReportLevel()
        );
    }

    /**
     * 生成套餐编辑审计摘要，只记录运营配置字段，避免写入无关或敏感信息。
     */
    private String planUpdateAuditDetail(Plan plan) {
        return "套餐 " + plan.getCode()
                + " 更新为名称=" + plan.getName()
                + "，价格=" + plan.getPriceCent()
                + "，成员上限=" + plan.getMemberLimit()
                + "，客户上限=" + plan.getCustomerLimit()
                + "，线索上限=" + plan.getLeadLimit()
                + "，导出=" + plan.isExportEnabled()
                + "，看板=" + plan.isAnalyticsEnabled()
                + "，月导出上限=" + plan.getMonthlyExportLimit()
                + "，自动化规则上限=" + plan.getAutomationRuleLimit()
                + "，报表等级=" + plan.getReportLevel();
    }

    /**
     * 查询平台租户列表，平台运营可跨租户查看但必须通过平台权限校验。
     */
    public List<Map<String, Object>> platformTenants() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper != null) {
            List<Tenant> persistedTenants = tenantMapper.selectList(new QueryWrapper<Tenant>().orderByDesc("created_at"));
            if (persistedTenants != null && !persistedTenants.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Tenant tenant : persistedTenants) {
                    rows.add(platformTenantRow(tenant));
                }
                return rows;
            }
        }
        return new ArrayList<>(demoTenants);
    }

    /**
     * 查询平台租户列表并写入脱敏查看审计，只记录数量和状态分布，避免租户名称进入审计详情。
     */
    public List<Map<String, Object>> platformTenants(Long actorUserId) {
        List<Map<String, Object>> rows = platformTenants();
        writePlatformAuditLog(actorUserId, "platform.tenant_list_viewed",
                "平台查看租户列表，" + platformTenantListAuditSummary(rows));
        return rows;
    }

    /**
     * 汇总平台租户列表审计摘要，仅保留枚举和数量，避免跨租户列表中的企业名称、联系人或订单信息被写入审计。
     */
    private String platformTenantListAuditSummary(List<Map<String, Object>> rows) {
        int count = rows == null ? 0 : rows.size();
        long activeCount = 0;
        long inactiveCount = 0;
        long paidPlanCount = 0;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String status = optionalString(row.get("status"));
                if ("active".equals(status)) {
                    activeCount++;
                } else if ("inactive".equals(status)) {
                    inactiveCount++;
                }
                String planCode = optionalString(row.get("planCode"));
                if (planCode != null && !"free".equals(planCode)) {
                    paidPlanCount++;
                }
            }
        }
        return "count=" + count
                + "，activeCount=" + activeCount
                + "，inactiveCount=" + inactiveCount
                + "，paidPlanCount=" + paidPlanCount;
    }

    /**
     * 将真实租户记录转换为平台租户列表字段，并聚合当前订阅和客户用量。
     */
    private Map<String, Object> platformTenantRow(Tenant tenant) {
        Subscription subscription = loadActiveSubscription(tenant.getId());
        Plan plan = loadPlan(subscription);
        String planCode = subscription == null ? "free" : subscription.getPlanCode();
        int customerLimit = plan == null ? 20 : plan.getCustomerLimit();
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "planCode", planCode,
                "planName", plan == null ? "免费版" : plan.getName(),
                "status", tenant.getStatus(),
                "statusReason", tenant.getStatusReason(),
                "usage", countCustomers(tenant.getId()) + "/" + customerLimit
        );
    }

    /**
     * 查询平台租户详情，聚合企业资料、订阅权益、使用量和近期订单，支撑平台运营单租户排查。
     */
    public Map<String, Object> platformTenantDetail(Long tenantId) {
        return platformTenantDetailRow(tenantId);
    }

    /**
     * 查询平台租户详情并写入查看审计，跨租户读取需要保留平台操作者和目标租户编号。
     */
    public Map<String, Object> platformTenantDetail(Long actorUserId, Long tenantId) {
        Map<String, Object> detail = platformTenantDetailRow(tenantId);
        writePlatformAuditLog(actorUserId, "tenant.detail_viewed", "平台查看租户 " + tenantId + " 详情");
        return detail;
    }

    /**
     * 聚合平台租户详情数据，供详情查询和审计包装方法复用。
     */
    private Map<String, Object> platformTenantDetailRow(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        int customerLimit = plan == null ? 20 : plan.getCustomerLimit();
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "status", tenant.getStatus(),
                "statusReason", tenant.getStatusReason(),
                "industry", tenant.getIndustry(),
                "companySize", tenant.getCompanySize(),
                "contactName", tenant.getContactName(),
                "contactPhone", tenant.getContactPhone(),
                "contactEmail", tenant.getContactEmail(),
                "address", tenant.getAddress(),
                "memberCount", countTenantMembers(tenantId),
                "customerUsage", countCustomers(tenantId),
                "customerLimit", customerLimit,
                "leadCount", countLeads(tenantId),
                "subscription", platformTenantSubscriptionRow(subscription, plan),
                "recentOrders", recentTenantOrders(tenantId)
        );
    }

    /**
     * 生成平台租户详情中的订阅摘要，套餐缺失时保留免费版兜底，避免详情页空指针。
     */
    private Map<String, Object> platformTenantSubscriptionRow(Subscription subscription, Plan plan) {
        if (subscription == null) {
            return row("subscriptionId", null, "planCode", "free", "planName", "免费版",
                    "status", "inactive", "source", "none", "expiresAt", null,
                    "expiryStatus", "unknown", "remainingDays", null);
        }
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "planName", plan == null ? "套餐-" + subscription.getPlanCode() : plan.getName(),
                "status", subscription.getStatus(),
                "source", subscription.getSource(),
                "expiresAt", subscription.getExpiresAt(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", subscriptionRemainingDays(subscription)
        );
    }

    /**
     * 查询平台订阅到期运营队列，默认只返回已到期、即将到期和待核对订阅，便于运营集中处理续费风险。
     */
    public List<Map<String, Object>> platformSubscriptionExpiries(String expiryStatus, String planCode, String keyword) {
        String normalizedExpiryStatus = normalizeSubscriptionExpiryFilter(expiryStatus);
        String normalizedPlanCode = optionalString(planCode);
        String normalizedKeyword = optionalString(keyword);
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return filterPlatformSubscriptionExpiryRows(demoPlatformSubscriptionExpiries(),
                    normalizedExpiryStatus, normalizedPlanCode, normalizedKeyword);
        }
        QueryWrapper<Subscription> query = new QueryWrapper<Subscription>()
                .eq("status", "active")
                .orderByAsc("expires_at");
        if (normalizedPlanCode != null) {
            query.eq("plan_code", normalizedPlanCode);
        }
        List<Subscription> subscriptions = subscriptionMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (subscriptions != null) {
            for (Subscription subscription : subscriptions) {
                rows.add(platformSubscriptionExpiryRow(subscription));
            }
        }
        return filterPlatformSubscriptionExpiryRows(rows, normalizedExpiryStatus, normalizedPlanCode, normalizedKeyword);
    }

    /**
     * 查询平台订阅到期运营队列并写入脱敏查看审计，只记录筛选摘要和状态数量，不记录租户名称。
     */
    public List<Map<String, Object>> platformSubscriptionExpiries(Long actorUserId, String expiryStatus,
                                                                  String planCode, String keyword) {
        List<Map<String, Object>> rows = platformSubscriptionExpiries(expiryStatus, planCode, keyword);
        writePlatformAuditLog(actorUserId, "platform.subscription_expiry_list_viewed",
                "平台查看订阅到期列表，筛选=" + subscriptionExpiryFilterSummary(expiryStatus, planCode, keyword)
                        + "，" + subscriptionExpiryListAuditSummary(rows));
        return rows;
    }

    /**
     * 导出平台订阅到期运营队列，CSV 只包含续费排查字段，不输出支付流水、失败原因或任何凭证信息。
     */
    public Map<String, Object> exportPlatformSubscriptionExpiries(String expiryStatus, String planCode, String keyword) {
        return exportPlatformSubscriptionExpiries(null, expiryStatus, planCode, keyword);
    }

    /**
     * 导出平台订阅到期运营队列并写入平台审计，审计只记录脱敏筛选摘要和导出数量。
     */
    public Map<String, Object> exportPlatformSubscriptionExpiries(Long actorUserId, String expiryStatus,
                                                                  String planCode, String keyword) {
        List<Map<String, Object>> rows = platformSubscriptionExpiries(expiryStatus, planCode, keyword);
        Map<String, Object> result = row(
                "filename", "platform-subscription-expiries.csv",
                "content", platformSubscriptionExpiryExportCsv(rows),
                "count", rows.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.subscription_expiry_list_exported",
                    "平台导出订阅到期列表，筛选=" + subscriptionExpiryFilterSummary(expiryStatus, planCode, keyword)
                            + "，数量=" + rows.size());
        }
        return result;
    }

    /**
     * 触发订阅到期自动降级批处理，入口不接收租户编号，统一由服务端扫描过期订阅供运营或调度任务调用。
     */
    public Map<String, Object> downgradeExpiredSubscriptionsForPlatform(Long actorUserId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService == null) {
            throw new IllegalStateException("套餐权益服务不可用");
        }
        PlanEntitlementService.SubscriptionDowngradeSummary summary;
        if (subscriptionExpiryJobMonitor == null) {
            summary = entitlementService.downgradeExpiredSubscriptionsWithSummary();
        } else {
            // 平台手动触发也复用调度观测组件，确保执行失败时至少留下最近一次脱敏失败快照。
            summary = subscriptionExpiryJobMonitor.observeDowngradeRun(
                    entitlementService::downgradeExpiredSubscriptionsWithSummary);
        }
        // 平台触发日志只记录批处理统计，不输出订阅明细、支付流水、Token 或其他敏感信息。
        writePlatformAuditLog(actorUserId, "subscription.expired_downgrade_triggered",
                "平台触发订阅到期降级，候选=" + summary.getCandidateCount()
                        + "，处理=" + summary.getProcessedCount()
                        + "，降级=" + summary.getDowngradedCount()
                        + "，修复=" + summary.getRepairedCount()
                        + "，跳过=" + summary.getSkippedCount());
        return row(
                "candidateCount", summary.getCandidateCount(),
                "processedCount", summary.getProcessedCount(),
                "downgradedCount", summary.getDowngradedCount(),
                "repairedCount", summary.getRepairedCount(),
                "skippedCount", summary.getSkippedCount()
        );
    }

    /**
     * 记录平台订阅到期提醒动作，仅写入平台审计日志，不触发短信、邮件或其他外部通知。
     */
    public Map<String, Object> recordSubscriptionExpiryReminder(Long actorUserId, Long tenantId, Map<String, Object> body) {
        Tenant tenant = requireTenantForPlatformAction(tenantId);
        String remindChannel = normalizeSubscriptionReminderChannel(body.get("remindChannel"));
        String note = stringValue(body.get("note"), "提醒备注不能为空");
        // 审计摘要只记录运营动作本身，提醒渠道和备注不得包含手机号、邮箱原文之外的敏感凭证。
        writePlatformAuditLog(actorUserId, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=" + tenant.getId()
                        + "，tenantName=" + tenant.getName()
                        + "，channel=" + remindChannel
                        + "，note=" + note);
        return row(
                "tenantId", tenant.getId(),
                "tenantName", tenant.getName(),
                "remindChannel", remindChannel,
                "note", note
        );
    }

    /**
     * 批量记录平台订阅到期提醒，每个目标租户都先校验存在再写独立审计，避免一个汇总日志掩盖具体处置对象。
     */
    public Map<String, Object> recordSubscriptionExpiryBatchReminder(Long actorUserId, Map<String, Object> body) {
        List<Long> tenantIds = normalizeSubscriptionReminderTenantIds(body.get("tenantIds"));
        String remindChannel = normalizeSubscriptionReminderChannel(body.get("remindChannel"));
        String note = stringValue(body.get("note"), "提醒备注不能为空");
        List<Long> recordedTenantIds = new ArrayList<>();
        for (Long tenantId : tenantIds) {
            Tenant tenant = requireTenantForPlatformAction(tenantId);
            // 批量提醒仍逐租户审计，便于后续按企业追踪续费运营动作。
            writePlatformAuditLog(actorUserId, "subscription.expiry_reminded",
                    "订阅到期批量提醒 tenantId=" + tenant.getId()
                            + "，tenantName=" + tenant.getName()
                            + "，channel=" + remindChannel
                            + "，note=" + note);
            recordedTenantIds.add(tenant.getId());
        }
        return row(
                "tenantIds", recordedTenantIds,
                "count", recordedTenantIds.size(),
                "remindChannel", remindChannel,
                "note", note
        );
    }

    /**
     * 查询指定租户最近订阅到期提醒历史，复用平台审计日志，不新增提醒历史表。
     */
    public List<Map<String, Object>> platformSubscriptionExpiryReminderHistory(Long tenantId) {
        Tenant tenant = requireTenantForPlatformAction(tenantId);
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        String singlePrefix = subscriptionReminderDetailPrefix(tenant.getId(), false);
        String batchPrefix = subscriptionReminderDetailPrefix(tenant.getId(), true);
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                .eq("action", "subscription.expiry_reminded")
                // tenantId 后跟中文逗号，避免 tenantId=88 误匹配 tenantId=889。
                .and(wrapper -> wrapper.likeRight("detail", singlePrefix).or().likeRight("detail", batchPrefix))
                .orderByDesc("created_at")
                .last("limit 100");
        List<AuditLog> logs = auditLogMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            if (!isSubscriptionReminderHistoryLog(log, singlePrefix, batchPrefix)) {
                continue;
            }
            rows.add(platformSubscriptionExpiryReminderHistoryRow(tenant.getId(), log));
            if (rows.size() >= 20) {
                break;
            }
        }
        return rows;
    }

    /**
     * 将订阅记录转换为平台到期运营字段，只包含租户、套餐和到期状态等安全排查信息。
     */
    private Map<String, Object> platformSubscriptionExpiryRow(Subscription subscription) {
        Tenant tenant = loadTenantForDisplay(subscription.getTenantId());
        String expiryStatus = subscriptionExpiryStatus(subscription);
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "tenantName", tenant == null ? "租户-" + subscription.getTenantId() : tenant.getName(),
                "tenantStatus", tenant == null ? "unknown" : tenant.getStatus(),
                "planCode", subscription.getPlanCode(),
                "planName", planName(subscription.getPlanCode()),
                "subscriptionStatus", subscription.getStatus(),
                "expiryStatus", expiryStatus,
                "remainingDays", subscriptionRemainingDays(subscription),
                "expiresAt", subscription.getExpiresAt()
        );
    }

    /**
     * 统一过滤订阅到期行，默认隐藏正常订阅，只保留需要运营处理的续费风险。
     */
    private List<Map<String, Object>> filterPlatformSubscriptionExpiryRows(List<Map<String, Object>> rows,
                                                                           String expiryStatus,
                                                                           String planCode,
                                                                           String keyword) {
        return rows.stream()
                .filter(row -> expiryStatus == null
                        ? !"active".equals(row.get("expiryStatus"))
                        : expiryStatus.equals(row.get("expiryStatus")))
                .filter(row -> planCode == null || planCode.equals(row.get("planCode")))
                .filter(row -> keyword == null
                        || containsKeyword(row.get("tenantName"), keyword.toLowerCase())
                        || containsKeyword(row.get("tenantId"), keyword.toLowerCase()))
                .collect(Collectors.toList());
    }

    /**
     * 生成订阅到期队列导出 CSV，字段限定在运营可见范围内。
     */
    private String platformSubscriptionExpiryExportCsv(List<Map<String, Object>> rows) {
        StringBuilder content = new StringBuilder("租户ID,租户名称,租户状态,套餐编码,套餐名称,订阅状态,到期状态,剩余天数,到期时间\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("tenantId"))).append(',')
                    .append(csvValue(row.get("tenantName"))).append(',')
                    .append(csvValue(row.get("tenantStatus"))).append(',')
                    .append(csvValue(row.get("planCode"))).append(',')
                    .append(csvValue(row.get("planName"))).append(',')
                    .append(csvValue(row.get("subscriptionStatus"))).append(',')
                    .append(csvValue(row.get("expiryStatus"))).append(',')
                    .append(csvValue(row.get("remainingDays"))).append(',')
                    .append(csvValue(row.get("expiresAt"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成订阅到期导出的脱敏筛选摘要，关键字只记录是否填写，避免把租户名称或业务线索写入审计详情。
     */
    private String subscriptionExpiryFilterSummary(String expiryStatus, String planCode, String keyword) {
        String normalizedExpiryStatus = normalizeSubscriptionExpiryFilter(expiryStatus);
        String normalizedPlanCode = optionalString(planCode);
        String normalizedKeyword = optionalString(keyword);
        return "expiryStatus=" + (normalizedExpiryStatus == null ? "全部" : normalizedExpiryStatus)
                + "，planCode=" + (normalizedPlanCode == null ? "全部" : normalizedPlanCode)
                + "，keyword=" + (normalizedKeyword == null ? "未填写" : "已填写");
    }

    /**
     * 汇总订阅到期列表查看审计摘要，只记录返回数量和到期状态分布，避免把企业名称或支付排障字段写入审计。
     */
    private String subscriptionExpiryListAuditSummary(List<Map<String, Object>> rows) {
        int count = rows == null ? 0 : rows.size();
        long expiredCount = 0;
        long expiringSoonCount = 0;
        long unknownCount = 0;
        long activeCount = 0;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String expiryStatus = optionalString(row.get("expiryStatus"));
                if ("expired".equals(expiryStatus)) {
                    expiredCount++;
                } else if ("expiringSoon".equals(expiryStatus)) {
                    expiringSoonCount++;
                } else if ("unknown".equals(expiryStatus)) {
                    unknownCount++;
                } else if ("active".equals(expiryStatus)) {
                    activeCount++;
                }
            }
        }
        return "count=" + count
                + "，expiredCount=" + expiredCount
                + "，expiringSoonCount=" + expiringSoonCount
                + "，unknownCount=" + unknownCount
                + "，activeCount=" + activeCount;
    }

    /**
     * 数据库不可用时返回少量演示订阅到期行，保证平台菜单在演示环境仍可打开。
     */
    private List<Map<String, Object>> demoPlatformSubscriptionExpiries() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("subscriptionId", 601L, "tenantId", 1L, "tenantName", "星河科技", "tenantStatus", "active",
                "planCode", "free", "planName", "免费版", "subscriptionStatus", "active",
                "expiryStatus", "expiringSoon", "remainingDays", 3L, "expiresAt", LocalDateTime.now().plusDays(3)));
        rows.add(row("subscriptionId", 602L, "tenantId", 2L, "tenantName", "北辰咨询", "tenantStatus", "active",
                "planCode", "professional", "planName", "专业版", "subscriptionStatus", "active",
                "expiryStatus", "unknown", "remainingDays", null, "expiresAt", null));
        return rows;
    }

    /**
     * 规范化订阅到期状态筛选，只接受平台工作台已定义的状态枚举。
     */
    private String normalizeSubscriptionExpiryFilter(String value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("active".equals(status) || "expiringSoon".equals(status)
                || "expired".equals(status) || "unknown".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("订阅到期状态无效");
    }

    /**
     * 规范化提醒方式，提醒记录只表达运营动作，不实际调用外部通知渠道。
     */
    private String normalizeSubscriptionReminderChannel(Object value) {
        String channel = optionalString(value);
        if (channel == null) {
            return "manual";
        }
        if ("manual".equals(channel) || "phone".equals(channel)
                || "wechat".equals(channel) || "email".equals(channel)) {
            return channel;
        }
        throw new IllegalArgumentException("提醒方式无效");
    }

    /**
     * 生成订阅到期提醒审计详情前缀，tenantId 后固定接中文逗号，保证按租户精确匹配。
     */
    private String subscriptionReminderDetailPrefix(Long tenantId, boolean batch) {
        return (batch ? "订阅到期批量提醒 tenantId=" : "订阅到期提醒 tenantId=") + tenantId + "，";
    }

    /**
     * 对 Mapper 查询结果做内存兜底过滤，避免测试桩、历史脏数据或数据库 LIKE 差异放宽租户边界。
     */
    private boolean isSubscriptionReminderHistoryLog(AuditLog log, String singlePrefix, String batchPrefix) {
        return log != null
                && "subscription.expiry_reminded".equals(log.getAction())
                && log.getDetail() != null
                && (log.getDetail().startsWith(singlePrefix) || log.getDetail().startsWith(batchPrefix));
    }

    /**
     * 将提醒审计转换为平台弹窗展示字段，只返回时间、渠道、备注摘要和操作者等脱敏运营信息。
     */
    private Map<String, Object> platformSubscriptionExpiryReminderHistoryRow(Long tenantId, AuditLog log) {
        String detail = sanitizedAuditDetail(log.getDetail());
        return row(
                "id", log.getId(),
                "tenantId", tenantId,
                "channel", extractAuditDetailValue(detail, "channel="),
                "noteSummary", summarizeReminderNote(extractAuditDetailValue(detail, "note=")),
                "actorUserId", log.getActorUserId(),
                "actor", nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 从结构化审计摘要中提取指定字段值，字段之间使用中文逗号分隔。
     */
    private String extractAuditDetailValue(String detail, String key) {
        if (detail == null) {
            return null;
        }
        int start = detail.indexOf(key);
        if (start < 0) {
            return null;
        }
        int valueStart = start + key.length();
        int valueEnd = detail.indexOf("，", valueStart);
        if (valueEnd < 0) {
            valueEnd = detail.length();
        }
        String value = detail.substring(valueStart, valueEnd).trim();
        return value.isEmpty() ? null : value;
    }

    /**
     * 截断提醒备注摘要，避免运营输入的长文本撑爆列表，同时复用敏感审计兜底脱敏。
     */
    private String summarizeReminderNote(String note) {
        String sanitizedNote = sanitizedAuditDetail(note);
        if (sanitizedNote == null) {
            return null;
        }
        return sanitizedNote.length() > 80 ? sanitizedNote.substring(0, 80) + "..." : sanitizedNote;
    }

    /**
     * 规范化批量提醒租户编号，过滤重复编号并拒绝空列表，避免平台误提交空处置记录。
     */
    private List<Long> normalizeSubscriptionReminderTenantIds(Object value) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("提醒租户不能为空");
        }
        List<Long> tenantIds = new ArrayList<>();
        for (Object item : (List<?>) value) {
            Long tenantId = longValue(item, "提醒租户不能为空");
            if (!tenantIds.contains(tenantId)) {
                tenantIds.add(tenantId);
            }
        }
        if (tenantIds.isEmpty()) {
            throw new IllegalArgumentException("提醒租户不能为空");
        }
        return tenantIds;
    }

    /**
     * 平台操作指定租户前先确认租户存在，避免对脏编号写入误导性审计。
     */
    private Tenant requireTenantForPlatformAction(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 查询租户展示信息，订阅队列允许历史脏数据以占位形式展示，方便平台后续清理。
     */
    private Tenant loadTenantForDisplay(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null || tenantId == null) {
            return null;
        }
        return tenantMapper.selectById(tenantId);
    }

    /**
     * 计算订阅到期运营状态，平台只需要状态枚举和剩余天数，不暴露支付流水或其他敏感排障字段。
     */
    private String subscriptionExpiryStatus(Subscription subscription) {
        Long remainingDays = subscriptionRemainingDays(subscription);
        if (remainingDays == null) {
            return "unknown";
        }
        if (subscription.getExpiresAt().isBefore(LocalDateTime.now())) {
            return "expired";
        }
        if (remainingDays <= 7L) {
            return "expiringSoon";
        }
        return "active";
    }

    /**
     * 按日期粒度计算订阅剩余天数，已过期统一归零，避免前端展示负数造成运营误判。
     */
    private Long subscriptionRemainingDays(Subscription subscription) {
        if (subscription == null || subscription.getExpiresAt() == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return Math.max(0L, days);
    }

    /**
     * 查询平台租户详情中的近期订单，只按目标租户读取，避免详情页泄露其他企业订单。
     */
    private List<Map<String, Object>> recentTenantOrders(Long tenantId) {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            return new ArrayList<>();
        }
        List<Order> orders = orderMapper.selectList(tenantScope(tenantId).orderQuery()
                .orderByDesc("created_at")
                .last("limit 5"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (orders == null) {
            return rows;
        }
        for (Order order : orders) {
            rows.add(orderRow(order));
        }
        return rows;
    }

    /**
     * 平台启用或停用企业租户，跨租户运营动作必须记录平台审计，便于追踪封禁和恢复来源。
     */
    public Map<String, Object> updatePlatformTenantStatus(Long actorUserId, Long tenantId, Map<String, Object> body) {
        String status = normalizePlatformTenantStatus(body.get("status"));
        String statusReason = stringValue(firstPresent(body, "statusReason", "reason"), "状态变更原因不能为空");
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        tenant.changeStatus(status, statusReason);
        tenantMapper.updateById(tenant);
        writePlatformAuditLog(actorUserId, "tenant.status_changed",
                "平台租户 " + tenantId + " 状态更新为 " + status + statusReasonAuditSuffix(statusReason));
        return platformTenantRow(tenant);
    }

    /**
     * 查询平台租户状态变更历史，先确认企业存在，再从平台级审计日志中按动作和详情前缀读取最近记录。
     */
    public List<Map<String, Object>> platformTenantStatusHistory(Long tenantId) {
        return platformTenantStatusHistory(tenantId, null, null, null);
    }

    /**
     * 查询平台租户状态变更历史，支持按目标状态和时间范围筛选，筛选前仍先校验企业存在。
     */
    public List<Map<String, Object>> platformTenantStatusHistory(Long tenantId, String status,
                                                                String startTime, String endTime) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        String normalizedStatus = normalizeTenantStatusHistoryStatus(status);
        LocalDateTime parsedStartTime = parseTenantStatusHistoryTime(startTime, false);
        LocalDateTime parsedEndTime = parseTenantStatusHistoryTime(endTime, true);
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        String detailPrefix = tenantStatusHistoryDetailPrefix(tenantId);
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                .eq("action", "tenant.status_changed")
                // 历史平台审计 tenant_id 为空，只能依赖稳定详情前缀定位目标租户，避免改变既有写入语义。
                .likeRight("detail", detailPrefix);
        if (normalizedStatus != null) {
            query.like("detail", tenantStatusHistoryStatusText(normalizedStatus));
        }
        if (parsedStartTime != null) {
            query.ge("created_at", parsedStartTime);
        }
        if (parsedEndTime != null) {
            query.le("created_at", parsedEndTime);
        }
        List<AuditLog> logs = auditLogMapper.selectList(query
                .orderByDesc("created_at")
                .last("limit 200"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            if (!isTenantStatusHistoryLog(log, detailPrefix)) {
                continue;
            }
            if (!isTenantStatusHistoryLogInRange(log, normalizedStatus, parsedStartTime, parsedEndTime)) {
                continue;
            }
            rows.add(platformTenantStatusHistoryRow(tenantId, log));
            if (rows.size() >= 20) {
                break;
            }
        }
        return rows;
    }

    /**
     * 导出平台租户状态变更历史，复用列表筛选结果和脱敏详情，避免导出绕过敏感信息保护。
     */
    public Map<String, Object> exportPlatformTenantStatusHistory(Long tenantId, String status,
                                                                 String startTime, String endTime) {
        List<Map<String, Object>> rows = platformTenantStatusHistory(tenantId, status, startTime, endTime);
        return row(
                "filename", "platform-tenant-" + tenantId + "-status-history.csv",
                "content", platformTenantStatusHistoryExportCsv(rows),
                "count", rows.size()
        );
    }

    /**
     * 校验租户状态历史的状态筛选值，空值表示不筛选，非空只允许系统状态枚举。
     */
    private String normalizeTenantStatusHistoryStatus(String status) {
        String normalizedStatus = optionalString(status);
        if (normalizedStatus == null) {
            return null;
        }
        if ("active".equals(normalizedStatus) || "inactive".equals(normalizedStatus)) {
            return normalizedStatus;
        }
        throw new IllegalArgumentException("租户状态历史状态只能是 active 或 inactive");
    }

    /**
     * 解析租户状态历史时间筛选参数，兼容日期和 ISO LocalDateTime 字符串。
     */
    private LocalDateTime parseTenantStatusHistoryTime(String value, boolean endOfDay) {
        String normalizedValue = optionalString(value);
        if (normalizedValue == null) {
            return null;
        }
        try {
            if (normalizedValue.length() == 10) {
                LocalDate date = LocalDate.parse(normalizedValue);
                return endOfDay ? date.atTime(23, 59, 59) : date.atStartOfDay();
            }
            return LocalDateTime.parse(normalizedValue.replace(" ", "T"));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("租户状态历史时间格式不正确");
        }
    }

    /**
     * 生成详情中的状态筛选片段，复用既有审计详情格式而不改变历史写入语义。
     */
    private String tenantStatusHistoryStatusText(String status) {
        return "状态更新为 " + status;
    }

    /**
     * 在内存中再次应用状态和时间筛选，保证测试桩或数据库方言差异不会放宽响应边界。
     */
    private boolean isTenantStatusHistoryLogInRange(AuditLog log, String status,
                                                   LocalDateTime startTime, LocalDateTime endTime) {
        if (log == null) {
            return false;
        }
        if (status != null && (log.getDetail() == null || !log.getDetail().contains(tenantStatusHistoryStatusText(status)))) {
            return false;
        }
        LocalDateTime createdAt = log.getCreatedAt();
        if (startTime != null && (createdAt == null || createdAt.isBefore(startTime))) {
            return false;
        }
        return endTime == null || (createdAt != null && !createdAt.isAfter(endTime));
    }

    /**
     * 生成平台租户状态历史 CSV，详情字段来自展示行，确保导出内容复用统一脱敏结果。
     */
    private String platformTenantStatusHistoryExportCsv(List<Map<String, Object>> rows) {
        StringBuilder content = new StringBuilder("时间,动作,详情,操作者\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("createdAt"))).append(',')
                    .append(csvValue(row.get("action"))).append(',')
                    .append(csvValue(row.get("detail"))).append(',')
                    .append(csvValue(row.get("actor"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成租户状态历史审计详情前缀，末尾空格用于避免租户 88 误匹配 889。
     */
    private String tenantStatusHistoryDetailPrefix(Long tenantId) {
        return "平台租户 " + tenantId + " ";
    }

    /**
     * 对 Mapper 返回的审计日志做兜底过滤，防止测试桩或历史脏数据绕过 SQL 条件进入响应。
     */
    private boolean isTenantStatusHistoryLog(AuditLog log, String detailPrefix) {
        return log != null
                && "tenant.status_changed".equals(log.getAction())
                && log.getDetail() != null
                && log.getDetail().startsWith(detailPrefix);
    }

    /**
     * 将租户状态变更审计转换为接口展示字段，只返回非敏感的动作、详情、操作者和时间。
     */
    private Map<String, Object> platformTenantStatusHistoryRow(Long tenantId, AuditLog log) {
        return row(
                "id", log.getId(),
                "tenantId", tenantId,
                "action", log.getAction(),
                "actionLabel", "状态变更",
                "detail", sanitizedAuditDetail(log.getDetail()),
                "actorUserId", log.getActorUserId(),
                "actor", nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 生成租户状态变更审计中的原因摘要，让审计列表直接展示本次处置依据。
     */
    private String statusReasonAuditSuffix(String statusReason) {
        return "，原因=" + statusReason;
    }

    /**
     * 创建平台演示租户，模拟 SaaS 厂商后台新增企业客户的运营动作。
     */
    public Map<String, Object> createPlatformTenant(String name, String planCode) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("租户名称不能为空");
        }
        String normalizedPlanCode = planCode == null || planCode.trim().isEmpty() ? "free" : planCode;
        Map<String, Object> plan = plans().stream()
                .filter(item -> normalizedPlanCode.equals(item.get("code")))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("套餐不存在"));
        Map<String, Object> tenant = row(
                "tenantId", tenantIdGenerator.incrementAndGet(),
                "name", name.trim(),
                "planCode", normalizedPlanCode,
                "planName", plan.get("name"),
                "status", "active",
                "usage", "0/" + plan.get("customerLimit")
        );
        demoTenants.add(tenant);
        return tenant;
    }

    /**
     * 查询平台运营概览，聚合租户状态、订单收入和业务使用量，支撑运营首页判断商业健康度。
     */
    public Map<String, Object> platformOverview() {
        PlatformMetricsQueryService metricsQueryService = platformMetricsQueryService;
        if (metricsQueryService == null) {
            // 单元测试直接 new 控制台服务时没有 Spring 注入，这里按同一组 Mapper 构造统计服务保持测试路径一致。
            metricsQueryService = new PlatformMetricsQueryService(tenantMapperProvider, customerMapperProvider,
                    leadMapperProvider, orderMapperProvider, auditLogMapperProvider);
        }
        // 统计服务负责真实 Mapper 单次查询；这里仅提供演示兜底，避免重复查询消耗测试桩或放大数据库开销。
        List<Map<String, Object>> fallbackTenants = new ArrayList<>(demoTenants);
        List<Map<String, Object>> fallbackOrders = demoPlatformOrders(null, null);
        long fallbackLeadCount = 0L;
        return metricsQueryService.platformOverview(fallbackTenants, fallbackOrders, fallbackLeadCount);
    }

    /**
     * 查询平台租户健康度摘要，聚合活跃、风险和待跟进租户，用于公开商用后的运营分析入口。
     */
    public Map<String, Object> platformTenantHealthSummary() {
        PlatformMetricsQueryService metricsQueryService = platformMetricsQueryService;
        if (metricsQueryService == null) {
            // 单元测试直接 new 控制台服务时没有 Spring 注入，这里按同一组 Mapper 构造统计服务保持测试路径一致。
            metricsQueryService = new PlatformMetricsQueryService(tenantMapperProvider, customerMapperProvider,
                    leadMapperProvider, orderMapperProvider, auditLogMapperProvider);
        }
        List<Map<String, Object>> fallbackTenants = new ArrayList<>(demoTenants);
        List<Map<String, Object>> fallbackOrders = demoPlatformOrders(null, null);
        return metricsQueryService.platformTenantHealthSummary(fallbackTenants, fallbackOrders);
    }

    /**
     * 查询平台租户健康度摘要并记录查看审计，审计只保存聚合数量，不记录企业名称或订单明细。
     */
    public Map<String, Object> platformTenantHealthSummary(Long actorUserId) {
        Map<String, Object> summary = platformTenantHealthSummary();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.tenant_health_summary_viewed",
                    "平台查看租户健康度摘要，" + platformTenantHealthSummaryAuditDetail(summary));
        }
        return summary;
    }

    /**
     * 生成租户健康度摘要审计详情，仅记录聚合数量和分桶数量，不记录租户名称、订单号或客户资料。
     */
    private String platformTenantHealthSummaryAuditDetail(Map<String, Object> summary) {
        return "tenantCount=" + summary.get("tenantCount")
                + "，recent7ActiveTenantCount=" + summary.get("recent7ActiveTenantCount")
                + "，riskTenantCount=" + summary.get("riskTenantCount")
                + "，followUpTenantCount=" + summary.get("followUpTenantCount")
                + "，bucketCount=" + listSize(summary.get("tenantHealthBuckets"));
    }

    /**
     * 导出平台租户健康度摘要，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformTenantHealthSummary(Long actorUserId) {
        Map<String, Object> summary = platformTenantHealthSummary();
        Object bucketsValue = summary.get("tenantHealthBuckets");
        List<Map<String, Object>> buckets = bucketsValue instanceof List
                ? (List<Map<String, Object>>) bucketsValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-tenant-health-summary.csv",
                "content", platformTenantHealthSummaryExportCsv(buckets),
                "count", buckets.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.tenant_health_summary_exported",
                    "平台导出租户健康度摘要，" + platformTenantHealthSummaryExportAuditDetail(summary));
        }
        return result;
    }

    /**
     * 生成平台租户健康度 CSV，只包含健康分桶枚举和聚合订单数量，不携带订单号或支付流水。
     */
    private String platformTenantHealthSummaryExportCsv(List<Map<String, Object>> buckets) {
        StringBuilder content = new StringBuilder("租户编号,健康状态,原因,最近7天付费订单数,失败订单数\n");
        for (Map<String, Object> bucket : buckets) {
            content.append(csvValue(bucket.get("tenantId"))).append(',')
                    .append(csvValue(bucket.get("healthStatus"))).append(',')
                    .append(csvValue(bucket.get("reasonCode"))).append(',')
                    .append(csvValue(bucket.get("recent7PaidOrderCount"))).append(',')
                    .append(csvValue(bucket.get("failedOrderCount"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成平台租户健康度导出审计详情，只记录聚合数量，不写租户名称、订单号或支付凭证。
     */
    private String platformTenantHealthSummaryExportAuditDetail(Map<String, Object> summary) {
        return "tenantCount=" + summary.get("tenantCount")
                + "，recent7ActiveTenantCount=" + summary.get("recent7ActiveTenantCount")
                + "，riskTenantCount=" + summary.get("riskTenantCount")
                + "，followUpTenantCount=" + summary.get("followUpTenantCount")
                + "，bucketCount=" + listSize(summary.get("tenantHealthBuckets"));
    }

    /**
     * 查询平台使用趋势摘要，聚合最近 7 天 CRM 使用量和租户活跃分桶，避免平台运营直接读取客户明细。
     */
    public Map<String, Object> platformUsageTrendSummary() {
        PlatformMetricsQueryService metricsQueryService = platformMetricsQueryService;
        if (metricsQueryService == null) {
            // 单元测试直接 new 控制台服务时没有 Spring 注入，这里按同一组 Mapper 构造统计服务保持测试路径一致。
            metricsQueryService = new PlatformMetricsQueryService(tenantMapperProvider, customerMapperProvider,
                    leadMapperProvider, orderMapperProvider, auditLogMapperProvider);
        }
        List<Map<String, Object>> fallbackTenants = new ArrayList<>(demoTenants);
        return metricsQueryService.platformUsageTrendSummary(fallbackTenants);
    }

    /**
     * 查询平台使用趋势摘要并记录查看审计，审计只保存聚合数量和列表长度，不记录线索、客户或联系人明细。
     */
    public Map<String, Object> platformUsageTrendSummary(Long actorUserId) {
        Map<String, Object> summary = platformUsageTrendSummary();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.usage_trend_summary_viewed",
                    "平台查看使用趋势摘要，" + platformUsageTrendSummaryAuditDetail(summary));
        }
        return summary;
    }

    /**
     * 生成使用趋势摘要审计详情，仅记录趋势天数、聚合数量和分桶数量，不记录客户资料或线索明细。
     */
    private String platformUsageTrendSummaryAuditDetail(Map<String, Object> summary) {
        return "trendDays=" + summary.get("trendDays")
                + "，recent7LeadCount=" + summary.get("recent7LeadCount")
                + "，recent7CustomerCount=" + summary.get("recent7CustomerCount")
                + "，growthTenantCount=" + summary.get("growthTenantCount")
                + "，silentTenantCount=" + summary.get("silentTenantCount")
                + "，trendBucketCount=" + listSize(summary.get("usageTrend"))
                + "，tenantBucketCount=" + listSize(summary.get("tenantUsageBuckets"));
    }

    /**
     * 导出平台使用趋势摘要，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformUsageTrendSummary(Long actorUserId) {
        Map<String, Object> summary = platformUsageTrendSummary();
        Object trendValue = summary.get("usageTrend");
        Object bucketsValue = summary.get("tenantUsageBuckets");
        List<Map<String, Object>> trend = trendValue instanceof List
                ? (List<Map<String, Object>>) trendValue : Collections.emptyList();
        List<Map<String, Object>> buckets = bucketsValue instanceof List
                ? (List<Map<String, Object>>) bucketsValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-usage-trend-summary.csv",
                "content", platformUsageTrendSummaryExportCsv(trend, buckets),
                "count", buckets.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.usage_trend_summary_exported",
                    "平台导出使用趋势摘要，" + platformUsageTrendSummaryExportAuditDetail(summary));
        }
        return result;
    }

    /**
     * 生成平台使用趋势 CSV，只包含日期聚合和租户使用分桶，不携带客户、线索或联系人明细。
     */
    private String platformUsageTrendSummaryExportCsv(List<Map<String, Object>> trend,
                                                      List<Map<String, Object>> buckets) {
        StringBuilder content = new StringBuilder("日期,线索数,客户数\n");
        for (Map<String, Object> day : trend) {
            content.append(csvValue(day.get("date"))).append(',')
                    .append(csvValue(day.get("leadCount"))).append(',')
                    .append(csvValue(day.get("customerCount"))).append('\n');
        }
        content.append("租户编号,使用状态,原因,最近7天线索数,最近7天客户数\n");
        for (Map<String, Object> bucket : buckets) {
            content.append(csvValue(bucket.get("tenantId"))).append(',')
                    .append(csvValue(bucket.get("usageStatus"))).append(',')
                    .append(csvValue(bucket.get("reasonCode"))).append(',')
                    .append(csvValue(bucket.get("recent7LeadCount"))).append(',')
                    .append(csvValue(bucket.get("recent7CustomerCount"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成平台使用趋势导出审计详情，只记录趋势天数和聚合数量，不写业务对象明细或底层查询信息。
     */
    private String platformUsageTrendSummaryExportAuditDetail(Map<String, Object> summary) {
        return "trendDays=" + summary.get("trendDays")
                + "，recent7LeadCount=" + summary.get("recent7LeadCount")
                + "，recent7CustomerCount=" + summary.get("recent7CustomerCount")
                + "，growthTenantCount=" + summary.get("growthTenantCount")
                + "，silentTenantCount=" + summary.get("silentTenantCount")
                + "，trendBucketCount=" + listSize(summary.get("usageTrend"))
                + "，tenantBucketCount=" + listSize(summary.get("tenantUsageBuckets"));
    }

    /**
     * 查询平台留存摘要，聚合最近 7 天和前 7 天 CRM 活跃租户，帮助运营识别连续使用和回流风险。
     */
    public Map<String, Object> platformRetentionSummary() {
        PlatformMetricsQueryService metricsQueryService = platformMetricsQueryService;
        if (metricsQueryService == null) {
            // 单元测试直接 new 控制台服务时没有 Spring 注入，这里按同一组 Mapper 构造统计服务保持测试路径一致。
            metricsQueryService = new PlatformMetricsQueryService(tenantMapperProvider, customerMapperProvider,
                    leadMapperProvider, orderMapperProvider, auditLogMapperProvider);
        }
        List<Map<String, Object>> fallbackTenants = new ArrayList<>(demoTenants);
        return metricsQueryService.platformRetentionSummary(fallbackTenants);
    }

    /**
     * 查询平台留存摘要并记录查看审计，审计只保存区间、聚合数量和分桶数量。
     */
    public Map<String, Object> platformRetentionSummary(Long actorUserId) {
        Map<String, Object> summary = platformRetentionSummary();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.retention_summary_viewed",
                    "平台查看留存摘要，" + platformRetentionSummaryAuditDetail(summary));
        }
        return summary;
    }

    /**
     * 生成留存摘要审计详情，仅记录日期区间和聚合数量，不记录线索、客户或联系人明细。
     */
    private String platformRetentionSummaryAuditDetail(Map<String, Object> summary) {
        return "recentWindow=" + summary.get("recentWindowStart") + "~" + summary.get("recentWindowEnd")
                + "，previousWindow=" + summary.get("previousWindowStart") + "~" + summary.get("previousWindowEnd")
                + "，recent7ActiveTenantCount=" + summary.get("recent7ActiveTenantCount")
                + "，previous7ActiveTenantCount=" + summary.get("previous7ActiveTenantCount")
                + "，retainedTenantCount=" + summary.get("retainedTenantCount")
                + "，reactivationRiskTenantCount=" + summary.get("reactivationRiskTenantCount")
                + "，bucketCount=" + listSize(summary.get("tenantRetentionBuckets"));
    }

    /**
     * 导出平台留存摘要，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformRetentionSummary(Long actorUserId) {
        Map<String, Object> summary = platformRetentionSummary();
        Object bucketsValue = summary.get("tenantRetentionBuckets");
        List<Map<String, Object>> buckets = bucketsValue instanceof List
                ? (List<Map<String, Object>>) bucketsValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-retention-summary.csv",
                "content", platformRetentionSummaryExportCsv(summary, buckets),
                "count", buckets.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.retention_summary_exported",
                    "平台导出留存摘要，" + platformRetentionSummaryExportAuditDetail(summary, buckets.size()));
        }
        return result;
    }

    /**
     * 生成平台留存摘要 CSV，只包含租户编号、枚举状态、原因和聚合数量，避免导出客户或联系人明细。
     */
    private String platformRetentionSummaryExportCsv(Map<String, Object> summary, List<Map<String, Object>> buckets) {
        String recentWindow = summary.get("recentWindowStart") + "~" + summary.get("recentWindowEnd");
        String previousWindow = summary.get("previousWindowStart") + "~" + summary.get("previousWindowEnd");
        StringBuilder content = new StringBuilder("租户编号,留存状态,原因,最近7天活跃数,前7天活跃数,最近窗口,前期窗口\n");
        for (Map<String, Object> bucket : buckets) {
            content.append(csvValue(bucket.get("tenantId"))).append(',')
                    .append(csvValue(bucket.get("retentionStatus"))).append(',')
                    .append(csvValue(bucket.get("reasonCode"))).append(',')
                    .append(csvValue(bucket.get("recent7ActivityCount"))).append(',')
                    .append(csvValue(bucket.get("previous7ActivityCount"))).append(',')
                    .append(csvValue(recentWindow)).append(',')
                    .append(csvValue(previousWindow)).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成平台留存摘要导出审计详情，只记录区间和导出数量，不写租户名称、客户资料或底层查询信息。
     */
    private String platformRetentionSummaryExportAuditDetail(Map<String, Object> summary, int count) {
        return "recentWindow=" + summary.get("recentWindowStart") + "~" + summary.get("recentWindowEnd")
                + "，previousWindow=" + summary.get("previousWindowStart") + "~" + summary.get("previousWindowEnd")
                + "，count=" + count
                + "，retainedTenantCount=" + summary.get("retainedTenantCount")
                + "，reactivationRiskTenantCount=" + summary.get("reactivationRiskTenantCount");
    }

    /**
     * 查询单租户留存钻取，返回目标租户的留存区间、聚合数量和枚举原因，不返回客户或线索明细。
     */
    public Map<String, Object> platformTenantRetentionDetail(Long tenantId) {
        Tenant tenant = loadTenantForRetentionDetail(tenantId);
        PlatformMetricsQueryService metricsQueryService = platformMetricsQueryService;
        if (metricsQueryService == null) {
            // 单元测试直接 new 控制台服务时没有 Spring 注入，这里按同一组 Mapper 构造统计服务保持测试路径一致。
            metricsQueryService = new PlatformMetricsQueryService(tenantMapperProvider, customerMapperProvider,
                    leadMapperProvider, orderMapperProvider, auditLogMapperProvider);
        }
        return metricsQueryService.platformTenantRetentionDetail(tenantId, tenant.getStatus(), null, null);
    }

    /**
     * 查询单租户留存钻取并记录查看审计，审计只保存目标租户编号、留存状态和聚合数量。
     */
    public Map<String, Object> platformTenantRetentionDetail(Long actorUserId, Long tenantId) {
        Map<String, Object> detail = platformTenantRetentionDetail(tenantId);
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.tenant_retention_detail_viewed",
                    "平台查看租户留存钻取，" + platformTenantRetentionDetailAuditDetail(detail));
        }
        return detail;
    }

    /**
     * 生成单租户留存钻取审计详情，仅记录编号、区间、聚合数量和枚举状态。
     */
    private String platformTenantRetentionDetailAuditDetail(Map<String, Object> detail) {
        return "tenantId=" + detail.get("tenantId")
                + "，recentWindow=" + detail.get("recentWindowStart") + "~" + detail.get("recentWindowEnd")
                + "，previousWindow=" + detail.get("previousWindowStart") + "~" + detail.get("previousWindowEnd")
                + "，retentionStatus=" + detail.get("retentionStatus")
                + "，reasonCode=" + detail.get("reasonCode")
                + "，recent7ActivityCount=" + detail.get("recent7ActivityCount")
                + "，previous7ActivityCount=" + detail.get("previous7ActivityCount");
    }

    /**
     * 加载留存钻取目标租户，只使用状态参与计算，避免把租户名称或联系人带入钻取结果。
     */
    private Tenant loadTenantForRetentionDetail(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 查询平台运营概览并记录查看审计，审计只保存聚合数量摘要，避免将租户、订单或客户明细二次写入日志。
     */
    public Map<String, Object> platformOverview(Long actorUserId) {
        Map<String, Object> overview = platformOverview();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.overview_viewed",
                    "平台查看概览统计，" + platformOverviewAuditSummary(overview));
        }
        return overview;
    }

    /**
     * 生成平台概览查看审计摘要，仅记录数量和列表长度，不记录租户名称、订单号、客户资料或支付流水。
     */
    private String platformOverviewAuditSummary(Map<String, Object> overview) {
        return "tenantCount=" + overview.get("tenantCount")
                + "，paidOrderCount=" + overview.get("paidOrderCount")
                + "，pendingOrderCount=" + overview.get("pendingOrderCount")
                + "，failedOrderCount=" + overview.get("failedOrderCount")
                + "，leadCount=" + overview.get("leadCount")
                + "，revenueByChannelCount=" + listSize(overview.get("revenueByChannel"))
                + "，revenueByPlanCount=" + listSize(overview.get("revenueByPlan"))
                + "，revenueTrendDays=" + listSize(overview.get("revenueTrend"));
    }

    /**
     * 导出平台概览统计，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformOverview(Long actorUserId) {
        Map<String, Object> overview = platformOverview();
        Object channelValue = overview.get("revenueByChannel");
        Object planValue = overview.get("revenueByPlan");
        Object trendValue = overview.get("revenueTrend");
        List<Map<String, Object>> revenueByChannel = channelValue instanceof List
                ? (List<Map<String, Object>>) channelValue : Collections.emptyList();
        List<Map<String, Object>> revenueByPlan = planValue instanceof List
                ? (List<Map<String, Object>>) planValue : Collections.emptyList();
        List<Map<String, Object>> revenueTrend = trendValue instanceof List
                ? (List<Map<String, Object>>) trendValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-overview.csv",
                "content", platformOverviewExportCsv(overview, revenueByChannel, revenueByPlan, revenueTrend),
                "count", revenueTrend.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.overview_exported",
                    "平台导出概览统计，" + platformOverviewAuditSummary(overview));
        }
        return result;
    }

    /**
     * 生成平台概览 CSV，只输出聚合指标、收入维度和趋势分桶，避免导出租户名称或订单明细。
     */
    private String platformOverviewExportCsv(Map<String, Object> overview,
                                             List<Map<String, Object>> revenueByChannel,
                                             List<Map<String, Object>> revenueByPlan,
                                             List<Map<String, Object>> revenueTrend) {
        StringBuilder content = new StringBuilder("指标,数值\n");
        content.append("租户数,").append(csvValue(overview.get("tenantCount"))).append('\n')
                .append("活跃租户数,").append(csvValue(overview.get("activeTenantCount"))).append('\n')
                .append("已支付订单数,").append(csvValue(overview.get("paidOrderCount"))).append('\n')
                .append("待支付订单数,").append(csvValue(overview.get("pendingOrderCount"))).append('\n')
                .append("失败订单数,").append(csvValue(overview.get("failedOrderCount"))).append('\n')
                .append("收入金额分,").append(csvValue(overview.get("revenueCent"))).append('\n')
                .append("线索数,").append(csvValue(overview.get("leadCount"))).append('\n');
        content.append("收入渠道,金额分,已支付订单数\n");
        for (Map<String, Object> row : revenueByChannel) {
            content.append(csvValue(row.get("channel"))).append(',')
                    .append(csvValue(row.get("amountCent"))).append(',')
                    .append(csvValue(row.get("paidOrderCount"))).append('\n');
        }
        content.append("收入套餐,金额分,已支付订单数\n");
        for (Map<String, Object> row : revenueByPlan) {
            content.append(csvValue(row.get("planCode"))).append(',')
                    .append(csvValue(row.get("amountCent"))).append(',')
                    .append(csvValue(row.get("paidOrderCount"))).append('\n');
        }
        content.append("收入趋势日期,金额分,已支付订单数\n");
        for (Map<String, Object> row : revenueTrend) {
            content.append(csvValue(row.get("date"))).append(',')
                    .append(csvValue(row.get("amountCent"))).append(',')
                    .append(csvValue(row.get("paidOrderCount"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 查询平台生产健康快照，只返回应用、数据库依赖和订阅到期任务的非敏感状态，供运营排障入口只读展示。
     */
    public Map<String, Object> platformProductionHealth() {
        Map<String, Object> application = row(
                "status", "UP",
                "checkedAt", LocalDateTime.now().toString()
        );
        Map<String, Object> database = databaseHealth();
        Map<String, Object> subscriptionExpiryJob = subscriptionExpiryJobHealth();
        String status = "DOWN".equals(database.get("status")) || "UNKNOWN".equals(database.get("status"))
                || "FAILED".equals(subscriptionExpiryJob.get("status")) ? "DEGRADED" : "UP";
        List<Map<String, Object>> healthAlerts = productionHealthAlertService == null
                ? new ArrayList<>() : productionHealthAlertService.recordSnapshot(database, subscriptionExpiryJob);
        return row(
                "status", status,
                "application", application,
                "database", database,
                "subscriptionExpiryJob", subscriptionExpiryJob,
                "healthAlerts", healthAlerts
        );
    }

    /**
     * 查询平台生产健康快照并记录查看审计，审计只保留聚合状态，避免把底层异常或连接信息二次写入日志。
     */
    public Map<String, Object> platformProductionHealth(Long actorUserId) {
        Map<String, Object> health = platformProductionHealth();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.health_viewed",
                    "平台查看生产健康检查，" + platformHealthAuditSummary(health));
        }
        return health;
    }

    /**
     * 处理生产健康告警确认或关闭操作，并写入平台级脱敏操作审计，避免告警处置缺少持久追踪。
     */
    public Map<String, Object> platformHandleProductionHealthAlert(Long alertId, String operation, Long actorUserId) {
        if (productionHealthAlertService == null) {
            throw new IllegalStateException("生产健康告警服务不可用");
        }
        String normalizedOperation = normalizeHealthAlertOperation(operation);
        Map<String, Object> alert = productionHealthAlertService.handleAlert(alertId, normalizedOperation);
        writePlatformAuditLog(actorUserId, healthAlertAuditAction(normalizedOperation),
                healthAlertAuditDetail(alert, normalizedOperation));
        return row(
                "alertId", alert.get("id"),
                "operation", normalizedOperation,
                "source", alert.get("source"),
                "status", alert.get("status"),
                "severity", alert.get("severity")
        );
    }

    /**
     * 规范化健康告警操作类型，只允许确认和关闭，避免任意前端字符串进入审计动作。
     */
    private String normalizeHealthAlertOperation(String operation) {
        String normalized = operation == null ? "" : operation.trim().toLowerCase();
        if ("acknowledge".equals(normalized) || "close".equals(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("生产健康告警操作类型不支持");
    }

    /**
     * 将健康告警操作映射为稳定审计动作，便于平台操作历史检索。
     */
    private String healthAlertAuditAction(String operation) {
        return "close".equals(operation) ? "platform.health_alert_closed" : "platform.health_alert_acknowledged";
    }

    /**
     * 生成生产健康告警操作审计摘要，只记录编号、来源、级别、操作和已脱敏摘要。
     */
    private String healthAlertAuditDetail(Map<String, Object> alert, String operation) {
        String actionName = "close".equals(operation) ? "关闭" : "确认";
        return "平台" + actionName + "生产健康告警，alertId=" + alert.get("id")
                + "，source=" + alert.get("source")
                + "，severity=" + alert.get("severity")
                + "，operation=" + operation
                + "，summary=" + alert.get("errorSummary");
    }

    /**
     * 生成生产健康检查审计摘要，仅记录状态枚举和告警数量，不包含 errorSummary、SQL、连接串或业务数据。
     */
    private String platformHealthAuditSummary(Map<String, Object> health) {
        Map<String, Object> database = mapValue(health.get("database"));
        Map<String, Object> subscriptionExpiryJob = mapValue(health.get("subscriptionExpiryJob"));
        return "status=" + health.get("status")
                + "，databaseStatus=" + database.get("status")
                + "，subscriptionExpiryJobStatus=" + subscriptionExpiryJob.get("status")
                + "，alertCount=" + listSize(health.get("healthAlerts"));
    }

    /**
     * 将健康快照中的嵌套对象安全转换为 Map，异常结构按空对象处理，避免审计拼接抛出二次异常。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> mapValue(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<>();
    }

    /**
     * 统计健康告警列表数量，非列表结构按 0 处理，避免异常数据影响只读健康检查返回。
     */
    private int listSize(Object value) {
        return value instanceof List ? ((List<?>) value).size() : 0;
    }

    /**
     * 执行数据库最小只读探针，只验证 Mapper 与数据库链路可用，不返回连接串、SQL 或业务数据。
     */
    private Map<String, Object> databaseHealth() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return row(
                    "status", "UNKNOWN",
                    "checkedAt", LocalDateTime.now().toString(),
                    "errorSummary", "TenantMapper unavailable"
            );
        }
        try {
            tenantMapper.selectCount(new QueryWrapper<Tenant>().last("LIMIT 1"));
            return row(
                    "status", "UP",
                    "checkedAt", LocalDateTime.now().toString(),
                    "errorSummary", null
            );
        } catch (RuntimeException ex) {
            return row(
                    "status", "DOWN",
                    "checkedAt", LocalDateTime.now().toString(),
                    "errorSummary", sanitizeHealthErrorSummary(ex)
            );
        }
    }

    /**
     * 转换订阅到期任务最近运行快照，只暴露批处理统计和脱敏错误摘要，不返回租户或订阅明细。
     */
    private Map<String, Object> subscriptionExpiryJobHealth() {
        if (subscriptionExpiryJobMonitor == null || subscriptionExpiryJobMonitor.getLastRun() == null) {
            return row(
                    "status", "UNKNOWN",
                    "startedAt", null,
                    "finishedAt", null,
                    "candidateCount", 0,
                    "processedCount", 0,
                    "downgradedCount", 0,
                    "repairedCount", 0,
                    "skippedCount", 0,
                    "errorType", null,
                    "errorSummary", null
            );
        }
        SubscriptionExpiryJobRun lastRun = subscriptionExpiryJobMonitor.getLastRun();
        return row(
                "status", lastRun.getStatus(),
                "startedAt", lastRun.getStartedAt() == null ? null : lastRun.getStartedAt().toString(),
                "finishedAt", lastRun.getFinishedAt() == null ? null : lastRun.getFinishedAt().toString(),
                "candidateCount", lastRun.getCandidateCount(),
                "processedCount", lastRun.getProcessedCount(),
                "downgradedCount", lastRun.getDowngradedCount(),
                "repairedCount", lastRun.getRepairedCount(),
                "skippedCount", lastRun.getSkippedCount(),
                "errorType", lastRun.getErrorType(),
                "errorSummary", lastRun.getErrorSummary()
        );
    }

    /**
     * 脱敏健康检查错误摘要，避免生产排障入口泄露数据库地址、密码、Token、密钥或 SQL 明细。
     */
    private String sanitizeHealthErrorSummary(Throwable error) {
        if (error == null) {
            return null;
        }
        String message = error.getMessage();
        String summary = error.getClass().getSimpleName() + ": " + (message == null ? "" : message);
        summary = summary.replaceAll("[\\r\\n\\t]+", " ");
        summary = HEALTH_JDBC_URL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = HEALTH_SQL_DETAIL_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = HEALTH_SENSITIVE_PAIR_PATTERN.matcher(summary).replaceAll("[REDACTED]");
        summary = summary.trim();
        if (summary.length() <= HEALTH_ERROR_SUMMARY_LIMIT) {
            return summary;
        }
        return summary.substring(0, HEALTH_ERROR_SUMMARY_LIMIT - 3) + "...";
    }

    /**
     * 将概览统计字段转换为长整型，异常数据按 0 处理，避免单条脏数据导致平台首页不可用。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 汇总平台租户客户用量，租户列表当前以“已用/上限”形式展示，这里只取已用数量。
     */
    private long sumCustomerUsage(List<Map<String, Object>> tenants) {
        return tenants.stream()
                .mapToLong(tenant -> usedCountFromUsage(tenant.get("usage")))
                .sum();
    }

    /**
     * 解析客户用量展示值，兼容数字和“已用/上限”两种格式，避免概览被单条异常数据拖垮。
     */
    private long usedCountFromUsage(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        String text = String.valueOf(value);
        String used = text.contains("/") ? text.substring(0, text.indexOf('/')) : text;
        try {
            return Long.parseLong(used.trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 统计平台全部线索数量，Mapper 不可用时返回 0，避免无数据库测试场景概览接口失败。
     */
    private Long countAllLeads() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            return 0L;
        }
        Long count = leadMapper.selectCount(new QueryWrapper<Lead>());
        return count == null ? 0L : count;
    }

    /**
     * 查询平台用户列表，隐藏密码摘要等敏感字段。
     */
    public List<Map<String, Object>> platformUsers() {
        return platformUsers(null, null);
    }

    /**
     * 查询平台用户列表，支持按状态筛选和按姓名、邮箱关键字搜索。
     */
    public List<Map<String, Object>> platformUsers(String status, String keyword) {
        String normalizedStatus = optionalString(status);
        String normalizedKeyword = optionalString(keyword);
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper != null) {
            QueryWrapper<UserAccount> query = new QueryWrapper<UserAccount>().orderByDesc("created_at");
            if (normalizedStatus != null) {
                query.eq("status", normalizedStatus);
            }
            if (normalizedKeyword != null) {
                // 搜索只在平台用户基础字段内展开，避免本轮把查询语义扩散到更多关联表。
                query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("email", normalizedKeyword));
            }
            List<UserAccount> persistedUsers = userAccountMapper.selectList(query);
            if (persistedUsers != null && !persistedUsers.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (UserAccount account : persistedUsers) {
                    rows.add(userAccountRow(account));
                }
                return filterPlatformUsers(rows, normalizedStatus, normalizedKeyword);
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SecurityUserRecord record : securityUsers.listUsers()) {
            rows.add(row("userId", record.getUserId(), "email", record.getEmail(), "name", record.getName(),
                    "userType", record.getUserType(), "roleCode", record.getRoleCode(), "status", "active"));
        }
        return filterPlatformUsers(rows, normalizedStatus, normalizedKeyword);
    }

    /**
     * 平台创建可登录账号，当前先补齐平台运营账号创建闭环，避免生成未绑定企业的租户空账号。
     */
    public Map<String, Object> createPlatformUser(Long actorUserId, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "用户姓名不能为空");
        String email = normalizePlatformUserEmail(body.get("email"));
        String password = normalizePlatformUserPassword(body.get("password"));
        String roleCode = normalizePlatformRole(body.get("roleCode"));
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        UserAccount existingAccount = userAccountMapper.selectOne(new QueryWrapper<UserAccount>().eq("email", email));
        if (existingAccount != null) {
            throw new IllegalStateException("邮箱已注册");
        }
        UserAccount account = new UserAccount(null, name, email, new BCryptPasswordEncoder().encode(password));
        account.changeIdentity("platform", roleCode);
        userAccountMapper.insert(account);
        writePlatformAuditLog(actorUserId, "user.created",
                "平台用户 " + account.getId() + " 已创建，邮箱=" + email + "，角色=" + roleCode);
        return userAccountRow(account);
    }

    /**
     * 平台重置用户密码，只保存 BCrypt 摘要并记录脱敏审计，结果不返回密码或密码摘要。
     */
    public Map<String, Object> resetPlatformUserPassword(Long actorUserId, Long userId, Map<String, Object> body) {
        String password = normalizePlatformUserPassword(body.get("password"));
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        // 平台改密只落库加密摘要，审计日志只记录动作和目标用户，避免明文密码或摘要外泄。
        account.resetPasswordHash(new BCryptPasswordEncoder().encode(password));
        userAccountMapper.updateById(account);
        writePlatformAuditLog(actorUserId, "user.password_reset",
                "平台用户 " + userId + " 密码已重置");
        return userAccountRow(account);
    }

    /**
     * 平台变更运营账号角色，只允许真实平台账号在平台角色白名单内切换。
     */
    public Map<String, Object> updatePlatformUserRole(Long actorUserId, Long userId, Map<String, Object> body) {
        String roleCode = normalizeRequiredPlatformRole(body.get("roleCode"));
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        if (!"platform".equals(account.getUserType())) {
            throw new IllegalArgumentException("只能修改平台用户角色");
        }
        String oldRoleCode = account.getRoleCode();
        account.changeRole(roleCode);
        userAccountMapper.updateById(account);
        writePlatformAuditLog(actorUserId, "user.role_changed",
                "平台用户 " + userId + " 角色由 " + oldRoleCode + " 更新为 " + roleCode);
        return userAccountRow(account);
    }

    /**
     * 统一过滤平台用户列表，保证真实查询和演示兜底路径拥有一致的筛选与搜索语义。
     */
    private List<Map<String, Object>> filterPlatformUsers(List<Map<String, Object>> rows,
                                                          String normalizedStatus,
                                                          String normalizedKeyword) {
        if (normalizedStatus != null) {
            rows = rows.stream()
                    .filter(item -> normalizedStatus.equals(item.get("status")))
                    .collect(Collectors.toList());
        }
        if (normalizedKeyword != null) {
            String loweredKeyword = normalizedKeyword.toLowerCase();
            rows = rows.stream()
                    .filter(item -> containsKeyword(item.get("name"), loweredKeyword)
                            || containsKeyword(item.get("email"), loweredKeyword))
                    .collect(Collectors.toList());
        }
        return rows;
    }

    /**
     * 将真实用户账号转换为平台用户列表字段，明确排除 password_hash 等敏感字段。
     */
    private Map<String, Object> userAccountRow(UserAccount account) {
        return row(
                "userId", account.getId(),
                "email", account.getEmail(),
                "name", account.getName(),
                "userType", account.getUserType(),
                "roleCode", account.getRoleCode(),
                "status", account.getStatus()
        );
    }

    /**
     * 平台启用或停用用户账号，状态变更后登录服务会按 sys_user.status 拦截禁用账号。
     */
    public Map<String, Object> updatePlatformUserStatus(Long actorUserId, Long userId, Map<String, Object> body) {
        String status = normalizePlatformUserStatus(body.get("status"));
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        account.changeStatus(status);
        userAccountMapper.updateById(account);
        writePlatformAuditLog(actorUserId, "user.status_changed",
                "平台用户 " + userId + " 状态更新为 " + status);
        return userAccountRow(account);
    }

    /**
     * 平台批量启用或停用用户账号，批量动作统一记录一条平台审计日志。
     */
    public Map<String, Object> updatePlatformUsersStatus(Long actorUserId, Map<String, Object> body) {
        List<Long> userIds = longListValue(body.get("userIds"), "用户列表不能为空");
        String status = normalizePlatformUserStatus(body.get("status"));
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        for (Long userId : userIds) {
            UserAccount account = userAccountMapper.selectById(userId);
            if (account == null) {
                throw new IllegalArgumentException("用户账号不存在");
            }
            account.changeStatus(status);
            userAccountMapper.updateById(account);
        }
        writePlatformAuditLog(actorUserId, "user.status_changed_batch",
                "批量更新平台用户状态为 " + status + "，用户=" + joinUserIds(userIds));
        return row(
                "updatedCount", userIds.size(),
                "status", status,
                "userIds", userIds
        );
    }

    /**
     * 查询平台账号操作历史，先校验目标账号真实存在且属于平台用户，再按审计日志聚合最近操作。
     */
    public List<Map<String, Object>> platformUserOperationHistory(Long userId) {
        return platformUserOperationHistory(userId, null, null, null);
    }

    /**
     * 查询平台账号操作历史并写入平台审计，用于追踪 P1 高敏只读入口的访问行为。
     */
    public List<Map<String, Object>> platformUserOperationHistory(Long actorUserId, Long userId, String action,
                                                                  String startTime, String endTime) {
        List<Map<String, Object>> rows = platformUserOperationHistory(userId, action, startTime, endTime);
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.user_operation_history_viewed",
                    "平台查看用户操作历史，筛选=" + platformUserOperationHistoryFilterSummary(
                            userId, action, startTime, endTime) + "，数量=" + rows.size());
        }
        return rows;
    }

    /**
     * 查询平台账号操作历史，支持按动作和时间筛选，筛选前仍校验目标账号属于平台账号。
     */
    public List<Map<String, Object>> platformUserOperationHistory(Long userId, String action,
                                                                  String startTime, String endTime) {
        UserAccountMapper userAccountMapper = requireUserAccountMapper();
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        if (!"platform".equals(account.getUserType())) {
            throw new IllegalArgumentException("只能查看平台用户操作历史");
        }
        String normalizedAction = normalizePlatformUserOperationAction(action);
        LocalDateTime parsedStartTime = parsePlatformUserOperationHistoryTime(startTime, false);
        LocalDateTime parsedEndTime = parsePlatformUserOperationHistoryTime(endTime, true);
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        List<AuditLog> logs;
        try {
            QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                    .in("action", "user.created", "user.password_reset", "user.role_changed",
                            "user.status_changed", "user.status_changed_batch");
            if (normalizedAction != null) {
                query.eq("action", normalizedAction);
            }
            if (parsedStartTime != null) {
                query.ge("created_at", parsedStartTime);
            }
            if (parsedEndTime != null) {
                query.le("created_at", parsedEndTime);
            }
            logs = auditLogMapper.selectList(query
                    .orderByDesc("created_at")
                    .last("limit 200"));
        } catch (RuntimeException ex) {
            // 操作历史是平台用户详情的辅助信息，真实审计表异常时降级为空列表，避免把 SQL 或堆栈暴露给前端。
            log.warn("平台用户操作历史查询失败，已返回空列表: userId={}, errorType={}",
                    userId, ex.getClass().getSimpleName());
            return new ArrayList<>();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            if (!isPlatformUserOperationLogForTarget(log, userId)) {
                continue;
            }
            if (!isPlatformUserOperationLogInRange(log, normalizedAction, parsedStartTime, parsedEndTime)) {
                continue;
            }
            rows.add(platformUserOperationHistoryRow(log));
            if (rows.size() >= 50) {
                break;
            }
        }
        return rows;
    }

    /**
     * 导出平台账号操作历史，CSV 字段只包含脱敏详情和运营排查所需的基础信息。
     */
    public Map<String, Object> exportPlatformUserOperationHistory(Long userId, String action,
                                                                  String startTime, String endTime) {
        return exportPlatformUserOperationHistory(null, userId, action, startTime, endTime);
    }

    /**
     * 导出平台账号操作历史并写入平台审计，审计只记录目标用户、脱敏筛选摘要和导出数量。
     */
    public Map<String, Object> exportPlatformUserOperationHistory(Long actorUserId, Long userId, String action,
                                                                  String startTime, String endTime) {
        List<Map<String, Object>> rows = platformUserOperationHistory(userId, action, startTime, endTime);
        Map<String, Object> result = row(
                "filename", "platform-user-" + userId + "-operation-history.csv",
                "content", platformUserOperationHistoryExportCsv(rows),
                "count", rows.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.user_operation_history_exported",
                    "平台导出用户操作历史，筛选=" + platformUserOperationHistoryFilterSummary(
                            userId, action, startTime, endTime) + "，数量=" + rows.size());
        }
        return result;
    }

    /**
     * 校验平台账号操作历史动作参数，只允许账号运营相关审计动作进入该查询入口。
     */
    private String normalizePlatformUserOperationAction(String action) {
        String normalizedAction = optionalString(action);
        if (normalizedAction == null) {
            return null;
        }
        if ("user.created".equals(normalizedAction)
                || "user.password_reset".equals(normalizedAction)
                || "user.role_changed".equals(normalizedAction)
                || "user.status_changed".equals(normalizedAction)
                || "user.status_changed_batch".equals(normalizedAction)) {
            return normalizedAction;
        }
        throw new IllegalArgumentException("平台用户操作类型不正确");
    }

    /**
     * 解析平台账号操作历史时间参数，沿用项目日期或日期时间字符串的解析方式。
     */
    private LocalDateTime parsePlatformUserOperationHistoryTime(String value, boolean endOfDay) {
        String normalizedValue = optionalString(value);
        if (normalizedValue == null) {
            return null;
        }
        try {
            if (normalizedValue.length() == 10) {
                LocalDate date = LocalDate.parse(normalizedValue);
                return endOfDay ? date.atTime(23, 59, 59) : date.atStartOfDay();
            }
            return LocalDateTime.parse(normalizedValue.replace(" ", "T"));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("平台用户操作历史时间格式不正确");
        }
    }

    /**
     * 在内存中再次应用筛选条件，保证单元测试和数据库方言差异下的结果边界一致。
     */
    private boolean isPlatformUserOperationLogInRange(AuditLog log, String action,
                                                      LocalDateTime startTime, LocalDateTime endTime) {
        if (log == null) {
            return false;
        }
        if (action != null && !action.equals(log.getAction())) {
            return false;
        }
        LocalDateTime createdAt = log.getCreatedAt();
        if (startTime != null && (createdAt == null || createdAt.isBefore(startTime))) {
            return false;
        }
        return endTime == null || (createdAt != null && !createdAt.isAfter(endTime));
    }

    /**
     * 生成平台账号操作历史 CSV，详情字段来自统一脱敏后的展示行，避免导出绕过敏感信息保护。
     */
    private String platformUserOperationHistoryExportCsv(List<Map<String, Object>> rows) {
        StringBuilder content = new StringBuilder("时间,动作,动作标签,详情,操作者\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("createdAt"))).append(',')
                    .append(csvValue(row.get("action"))).append(',')
                    .append(csvValue(row.get("actionLabel"))).append(',')
                    .append(csvValue(row.get("detail"))).append(',')
                    .append(csvValue(row.get("actor"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成用户操作历史导出的脱敏筛选摘要，只记录目标编号、动作枚举和时间是否填写。
     */
    private String platformUserOperationHistoryFilterSummary(Long userId, String action,
                                                             String startTime, String endTime) {
        String normalizedAction = optionalString(action);
        return "targetUserId=" + userId
                + "，action=" + (normalizedAction == null ? "全部" : normalizedAction)
                + "，startTime=" + filledLabel(startTime)
                + "，endTime=" + filledLabel(endTime);
    }

    /**
     * 判断平台用户操作审计是否指向目标用户，单人操作匹配“平台用户 {id}”，批量操作匹配“用户=1,2,3”。
     */
    private boolean isPlatformUserOperationLogForTarget(AuditLog log, Long userId) {
        if (log == null || log.getAction() == null || log.getDetail() == null) {
            return false;
        }
        if ("user.status_changed_batch".equals(log.getAction())) {
            return batchUserOperationContains(log.getDetail(), userId);
        }
        return log.getDetail().contains("平台用户 " + userId + " ");
    }

    /**
     * 从批量状态变更审计摘要中解析用户编号列表，避免用户 1 误匹配用户 10。
     */
    private boolean batchUserOperationContains(String detail, Long userId) {
        int start = detail.indexOf("用户=");
        if (start < 0) {
            return false;
        }
        String userIdsText = detail.substring(start + "用户=".length());
        for (String value : userIdsText.split(",")) {
            if (String.valueOf(userId).equals(value.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 将平台用户操作审计转换为前端展示字段，只返回动作、操作者和脱敏后的审计摘要。
     */
    private Map<String, Object> platformUserOperationHistoryRow(AuditLog log) {
        return row(
                "id", log.getId(),
                "action", log.getAction(),
                "actionLabel", platformUserOperationActionLabel(log.getAction()),
                "detail", sanitizedAuditDetail(log.getDetail()),
                "actorUserId", log.getActorUserId(),
                "actor", nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 将平台用户审计动作转换为运营可读文案，减少前端重复维护动作字典。
     */
    private String platformUserOperationActionLabel(String action) {
        if ("user.created".equals(action)) {
            return "创建账号";
        }
        if ("user.password_reset".equals(action)) {
            return "重置密码";
        }
        if ("user.role_changed".equals(action)) {
            return "调整角色";
        }
        if ("user.status_changed".equals(action)) {
            return "启停用";
        }
        if ("user.status_changed_batch".equals(action)) {
            return "批量启停用";
        }
        return action;
    }

    /**
     * 对异常审计摘要做兜底脱敏，避免历史脏日志中的密码摘要、Token 或密钥出现在接口响应。
     */
    private String sanitizedAuditDetail(String detail) {
        if (detail == null) {
            return null;
        }
        String loweredDetail = detail.toLowerCase();
        if (loweredDetail.contains("passwordhash")
                || loweredDetail.contains("token")
                || loweredDetail.contains("secret")
                || loweredDetail.contains("api key")
                || detail.contains("密码摘要")
                || detail.contains("密钥")) {
            return "[敏感审计详情已脱敏]";
        }
        return detail;
    }

    /**
     * 查询平台订单列表，展示支付和订阅运营状态。
     */
    public List<Map<String, Object>> platformOrders() {
        return platformOrders(null, null);
    }

    /**
     * 查询平台订单列表，支持按交易状态和处理状态筛选，便于运营聚焦异常订单。
     */
    public List<Map<String, Object>> platformOrders(String status, String handlingStatus) {
        String normalizedStatus = optionalString(status);
        String normalizedHandlingStatus = optionalString(handlingStatus);
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            QueryWrapper<Order> query = new QueryWrapper<Order>().orderByDesc("created_at");
            if (normalizedStatus != null) {
                query.eq("status", normalizedStatus);
            }
            if (normalizedHandlingStatus != null) {
                query.eq("handling_status", normalizedHandlingStatus);
            }
            List<Order> persistedOrders = orderMapper.selectList(query);
            if (persistedOrders != null && !persistedOrders.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Order order : persistedOrders) {
                    rows.add(orderRow(order));
                }
                return filterPlatformOrders(rows, normalizedStatus, normalizedHandlingStatus);
            }
        }
        return demoPlatformOrders(normalizedStatus, normalizedHandlingStatus);
    }

    /**
     * 返回平台订单演示兜底数据，供订单列表和概览统计在无真实订单表时保持一致口径。
     */
    private List<Map<String, Object>> demoPlatformOrders(String status, String handlingStatus) {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("orderNo", "SO-DEMO-001", "tenantName", "星河科技", "planName", "基础版",
                "status", "pending", "handlingStatus", "pending", "handlingNote", null));
        rows.add(row("orderNo", "SO-DEMO-002", "tenantName", "北辰咨询", "planName", "专业版",
                "status", "paid", "handlingStatus", "pending", "handlingNote", null));
        return filterPlatformOrders(rows, status, handlingStatus);
    }

    /**
     * 统一过滤平台订单列表，保证真实查询和演示兜底路径拥有一致的筛选语义。
     */
    private List<Map<String, Object>> filterPlatformOrders(List<Map<String, Object>> rows,
                                                           String normalizedStatus,
                                                           String normalizedHandlingStatus) {
        if (normalizedStatus != null) {
            rows = rows.stream()
                    .filter(item -> normalizedStatus.equals(item.get("status")))
                    .collect(Collectors.toList());
        }
        if (normalizedHandlingStatus != null) {
            rows = rows.stream()
                    .filter(item -> normalizedHandlingStatus.equals(item.get("handlingStatus")))
                    .collect(Collectors.toList());
        }
        return rows;
    }

    /**
     * 将真实订单记录转换为平台运营列表字段，并补齐租户名称和套餐名称方便人工核对。
     */
    private Map<String, Object> orderRow(Order order) {
        return row(
                "orderId", order.getId(),
                "tenantId", order.getTenantId(),
                "orderNo", order.getOrderNo(),
                "tenantName", tenantName(order.getTenantId()),
                "planCode", order.getPlanCode(),
                "planName", planName(order.getPlanCode()),
                "orderType", normalizedOrderType(order),
                "channel", order.getChannel(),
                "amountCent", order.getAmountCent(),
                "status", order.getStatus(),
                "providerTradeNo", order.getProviderTradeNo(),
                "failureReason", order.getFailureReason(),
                "handlingStatus", order.getHandlingStatus(),
                "handlingNote", order.getHandlingNote(),
                "handledBy", order.getHandledBy(),
                "handledByName", nullableActorName(order.getHandledBy()),
                "handledAt", order.getHandledAt(),
                "createdAt", order.getCreatedAt(),
                "paidAt", order.getPaidAt()
        );
    }

    /**
     * 规范化订单类型展示值，历史订单字段为空时按建表默认的新购订单处理。
     */
    private String normalizedOrderType(Order order) {
        if ("renewal".equals(order.getOrderType())) {
            return "renewal";
        }
        if ("upgrade".equals(order.getOrderType())) {
            return "upgrade";
        }
        return "purchase";
    }

    /**
     * 查询平台订单详情，聚合订单主信息、支付回调轨迹和退款记录，支撑异常订单排查和人工处理。
     */
    public Map<String, Object> platformOrderDetail(String orderNo) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(new QueryWrapper<Order>().eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        Map<String, Object> detail = orderRow(order);
        detail.put("paymentCallbacks", paymentCallbackRows(normalizedOrderNo));
        detail.put("handlingTimeline", orderHandlingTimeline(normalizedOrderNo));
        detail.put("refundRecords", refundRecordRows(normalizedOrderNo));
        return detail;
    }

    /**
     * 查询平台订单详情并写入查看审计，审计详情只记录操作者和订单号，避免支付流水、失败原因等敏感排障字段进入审计摘要。
     */
    public Map<String, Object> platformOrderDetail(Long actorUserId, String orderNo) {
        Map<String, Object> detail = platformOrderDetail(orderNo);
        String normalizedOrderNo = String.valueOf(detail.get("orderNo"));
        writePlatformAuditLog(actorUserId, "order.detail_viewed", "平台查看订单 " + normalizedOrderNo + " 详情");
        return detail;
    }

    /**
     * 查询异常订单人工处理时间线，复用平台审计日志避免在订单表中堆叠非结构化历史。
     */
    private List<Map<String, Object>> orderHandlingTimeline(String orderNo) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (orderHandlingRecordMapper != null) {
            List<OrderHandlingRecord> records = orderHandlingRecordMapper.selectList(
                    new QueryWrapper<OrderHandlingRecord>()
                            .eq("order_no", orderNo)
                            .orderByDesc("created_at"));
            if (records != null) {
                for (OrderHandlingRecord record : records) {
                    rows.add(orderHandlingRecordRow(record));
                }
            }
            return rows;
        }
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return rows;
        }
        List<AuditLog> logs = auditLogMapper.selectList(new QueryWrapper<AuditLog>()
                .eq("action", "order.handling_updated")
                .like("detail", orderNo)
                .orderByDesc("created_at"));
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            rows.add(orderHandlingTimelineRow(log));
        }
        return rows;
    }

    /**
     * 将订单处理审计转换为详情时间线字段，前端只展示排障所需的处理人、动作和说明。
     */
    private Map<String, Object> orderHandlingTimelineRow(AuditLog log) {
        return row(
                "id", log.getId(),
                "actorUserId", log.getActorUserId(),
                "actor", nullableActorName(log.getActorUserId()),
                "action", log.getAction(),
                "detail", log.getDetail(),
                "handlingStatus", null,
                "handlingNote", log.getDetail(),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 读取订单支付回调轨迹，回调表不可用时返回空列表，不影响订单主详情展示。
     */
    private List<Map<String, Object>> paymentCallbackRows(String orderNo) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (paymentCallbackRecordMapper == null) {
            return rows;
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(
                new QueryWrapper<PaymentCallbackRecord>()
                        .eq("order_no", orderNo)
                        .orderByDesc("created_at"));
        if (callbacks == null) {
            return rows;
        }
        for (PaymentCallbackRecord callback : callbacks) {
            rows.add(paymentCallbackRow(callback));
        }
        return rows;
    }

    /**
     * 将支付回调记录转换为平台详情字段，只展示排障所需的交易元数据和处理结果。
     */
    private Map<String, Object> paymentCallbackRow(PaymentCallbackRecord callback) {
        return row(
                "id", callback.getId(),
                "tenantId", callback.getTenantId(),
                "orderNo", callback.getOrderNo(),
                "channel", callback.getChannel(),
                "callbackStatus", callback.getCallbackStatus(),
                "providerTradeNo", callback.getProviderTradeNo(),
                "failureReason", callback.getFailureReason(),
                "rawSource", callback.getRawSource(),
                "handledResult", callback.getHandledResult(),
                "callbackKey", callback.getCallbackKey(),
                "reconciliationStatus", callback.getReconciliationStatus()
        );
    }

    /**
     * 汇总平台支付回调对账状态，先提供状态扫描和异常清单，后续再接入真实支付渠道账单文件。
     */
    public Map<String, Object> platformPaymentReconciliationSummary() {
        Map<String, Object> statusCounts = row("matched", 0, "duplicate", 0, "conflict", 0, "pending", 0);
        List<Map<String, Object>> issueCallbacks = new ArrayList<>();
        if (paymentCallbackRecordMapper == null) {
            return row("totalCallbackCount", 0,
                    "issueCallbackCount", 0,
                    "statusCounts", statusCounts,
                    "issueCallbacks", issueCallbacks);
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(
                new QueryWrapper<PaymentCallbackRecord>().orderByDesc("created_at"));
        if (callbacks == null) {
            callbacks = new ArrayList<>();
        }
        for (PaymentCallbackRecord callback : callbacks) {
            String status = normalizedReconciliationStatus(callback.getReconciliationStatus());
            statusCounts.put(status, ((Number) statusCounts.get(status)).intValue() + 1);
            if (!"matched".equals(status)) {
                issueCallbacks.add(paymentReconciliationIssueRow(callback, status));
            }
        }
        return row("totalCallbackCount", callbacks.size(),
                "issueCallbackCount", issueCallbacks.size(),
                "statusCounts", statusCounts,
                "issueCallbacks", issueCallbacks);
    }

    /**
     * 查询平台支付对账汇总并写入脱敏查看审计，只记录数量和状态分布，避免支付流水和订单明细进入审计。
     */
    public Map<String, Object> platformPaymentReconciliationSummary(Long actorUserId) {
        Map<String, Object> summary = platformPaymentReconciliationSummary();
        writePlatformAuditLog(actorUserId, "platform.payment_reconciliation_summary_viewed",
                "平台查看支付对账汇总，" + paymentReconciliationSummaryAuditDetail(summary));
        return summary;
    }

    /**
     * 生成支付对账汇总审计摘要，只保留聚合计数，不记录订单号、第三方流水、失败原因或原始回调来源。
     */
    @SuppressWarnings("unchecked")
    private String paymentReconciliationSummaryAuditDetail(Map<String, Object> summary) {
        Map<String, Object> statusCounts = (Map<String, Object>) summary.get("statusCounts");
        return "totalCallbackCount=" + safeLong(summary.get("totalCallbackCount"))
                + "，issueCallbackCount=" + safeLong(summary.get("issueCallbackCount"))
                + "，matchedCount=" + safeLong(statusCounts == null ? null : statusCounts.get("matched"))
                + "，duplicateCount=" + safeLong(statusCounts == null ? null : statusCounts.get("duplicate"))
                + "，conflictCount=" + safeLong(statusCounts == null ? null : statusCounts.get("conflict"))
                + "，pendingCount=" + safeLong(statusCounts == null ? null : statusCounts.get("pending"));
    }

    /**
     * 汇总小范围付费试用运营检查项，帮助平台运营集中发现订阅、支付、退款和异常订单风险。
     */
    public Map<String, Object> platformTrialOperationChecklist() {
        List<Order> orders = loadRecentPlatformOrders();
        List<PaymentCallbackRecord> callbacks = loadPaymentCallbacksForChecklist();
        List<RefundRecord> refunds = loadRefundsForChecklist();
        List<Subscription> subscriptions = loadSubscriptionsForChecklist();

        int failedPendingOrderCount = countFailedPendingOrders(orders);
        int issueCallbackCount = countIssueCallbacks(callbacks);
        int pendingRefundReviewCount = countPendingRefundReviews(refunds);
        int needsInfoRefundCount = countRefundStatus(refunds, "needs_info");
        int expiringSubscriptionCount = countExpiringPaidSubscriptions(subscriptions, 7, false);
        int expiredSubscriptionCount = countExpiringPaidSubscriptions(subscriptions, 0, true);

        List<Map<String, Object>> riskItems = new ArrayList<>();
        riskItems.add(row("key", "failedPendingOrders", "label", "待处理失败订单", "count", failedPendingOrderCount));
        riskItems.add(row("key", "issueCallbacks", "label", "异常支付回调", "count", issueCallbackCount));
        riskItems.add(row("key", "pendingRefundReviews", "label", "待审核退款", "count", pendingRefundReviewCount));
        riskItems.add(row("key", "needsInfoRefunds", "label", "待补材料退款", "count", needsInfoRefundCount));
        riskItems.add(row("key", "expiringSubscriptions", "label", "7天内到期订阅", "count", expiringSubscriptionCount));
        riskItems.add(row("key", "expiredSubscriptions", "label", "已过期付费订阅", "count", expiredSubscriptionCount));

        return row(
                "failedPendingOrderCount", failedPendingOrderCount,
                "issueCallbackCount", issueCallbackCount,
                "pendingRefundReviewCount", pendingRefundReviewCount,
                "needsInfoRefundCount", needsInfoRefundCount,
                "expiringSubscriptionCount", expiringSubscriptionCount,
                "expiredSubscriptionCount", expiredSubscriptionCount,
                "riskItems", riskItems
        );
    }

    /**
     * 将对账状态收敛到平台支持的四类，未知状态按待核对处理。
     */
    private String normalizedReconciliationStatus(String status) {
        if ("matched".equals(status) || "duplicate".equals(status) || "conflict".equals(status) || "pending".equals(status)) {
            return status;
        }
        return "pending";
    }

    /**
     * 构造需要运营关注的回调摘要，不返回支付流水和原始回调来源，避免摘要页暴露过多排障细节。
     */
    private Map<String, Object> paymentReconciliationIssueRow(PaymentCallbackRecord callback, String status) {
        return row(
                "id", callback.getId(),
                "tenantId", callback.getTenantId(),
                "orderNo", callback.getOrderNo(),
                "channel", callback.getChannel(),
                "callbackStatus", callback.getCallbackStatus(),
                "failureReason", callback.getFailureReason(),
                "handledResult", callback.getHandledResult(),
                "reconciliationStatus", status,
                "createdAt", callback.getCreatedAt()
        );
    }

    /**
     * 读取近期平台订单用于运营检查，Mapper 不可用时返回空列表，避免摘要接口阻断平台首页。
     */
    private List<Order> loadRecentPlatformOrders() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            return new ArrayList<>();
        }
        List<Order> orders = orderMapper.selectList(new QueryWrapper<Order>().orderByDesc("created_at").last("limit 200"));
        return orders == null ? new ArrayList<>() : orders;
    }

    /**
     * 读取支付回调用于检查异常对账状态，摘要只统计状态数量，不暴露原始回调。
     */
    private List<PaymentCallbackRecord> loadPaymentCallbacksForChecklist() {
        if (paymentCallbackRecordMapper == null) {
            return new ArrayList<>();
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(new QueryWrapper<PaymentCallbackRecord>());
        return callbacks == null ? new ArrayList<>() : callbacks;
    }

    /**
     * 读取退款记录用于检查待审核和待补材料状态，退款详情仍由订单详情接口展示。
     */
    private List<RefundRecord> loadRefundsForChecklist() {
        if (refundRecordMapper == null) {
            return new ArrayList<>();
        }
        List<RefundRecord> refunds = refundRecordMapper.selectList(new QueryWrapper<RefundRecord>());
        return refunds == null ? new ArrayList<>() : refunds;
    }

    /**
     * 读取订阅记录用于检查付费订阅到期风险，免费版不计入付费试用风险。
     */
    private List<Subscription> loadSubscriptionsForChecklist() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return new ArrayList<>();
        }
        List<Subscription> subscriptions = subscriptionMapper.selectList(new QueryWrapper<Subscription>());
        return subscriptions == null ? new ArrayList<>() : subscriptions;
    }

    /**
     * 统计仍未人工处理的失败订单，帮助平台运营优先处理支付失败或异常订单。
     */
    private int countFailedPendingOrders(List<Order> orders) {
        int count = 0;
        for (Order order : orders) {
            if ("failed".equals(order.getStatus()) && "pending".equals(order.getHandlingStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计非匹配支付回调，重复、冲突和待核对都需要平台运营关注。
     */
    private int countIssueCallbacks(List<PaymentCallbackRecord> callbacks) {
        int count = 0;
        for (PaymentCallbackRecord callback : callbacks) {
            if (!"matched".equals(normalizedReconciliationStatus(callback.getReconciliationStatus()))) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计仍停留在渠道结果状态的退款记录，这类记录尚未形成平台审核结论。
     */
    private int countPendingRefundReviews(List<RefundRecord> refunds) {
        int count = 0;
        for (RefundRecord refund : refunds) {
            if ("succeeded".equals(refund.getRefundStatus()) || "failed".equals(refund.getRefundStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计指定退款状态数量，用于突出待补材料等需要继续跟进的审核结果。
     */
    private int countRefundStatus(List<RefundRecord> refunds, String status) {
        int count = 0;
        for (RefundRecord refund : refunds) {
            if (status.equals(refund.getRefundStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计付费订阅到期风险，过期统计和即将到期统计分开，避免运营优先级混淆。
     */
    private int countExpiringPaidSubscriptions(List<Subscription> subscriptions, int days, boolean expiredOnly) {
        int count = 0;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime boundary = now.plusDays(days);
        for (Subscription subscription : subscriptions) {
            if (!"active".equals(subscription.getStatus()) || "free".equals(subscription.getPlanCode())
                    || subscription.getExpiresAt() == null) {
                continue;
            }
            if (expiredOnly && subscription.getExpiresAt().isBefore(now)) {
                count++;
            }
            if (!expiredOnly && !subscription.getExpiresAt().isBefore(now)
                    && !subscription.getExpiresAt().isAfter(boundary)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 读取订单退款轨迹，退款表不可用时返回空列表，避免影响订单详情主信息和支付回调排查。
     */
    private List<Map<String, Object>> refundRecordRows(String orderNo) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (refundRecordMapper == null) {
            return rows;
        }
        List<RefundRecord> records = refundRecordMapper.selectList(new QueryWrapper<RefundRecord>()
                .eq("order_no", orderNo)
                .orderByDesc("created_at"));
        if (records == null) {
            return rows;
        }
        for (RefundRecord record : records) {
            rows.add(refundRecordRow(record));
        }
        return rows;
    }

    /**
     * 将结构化订单处理历史转换为前端详情时间线字段，保留处理结果、说明和操作人。
     */
    private Map<String, Object> orderHandlingRecordRow(OrderHandlingRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "handlingStatus", record.getHandlingStatus(),
                "handlingNote", record.getHandlingNote(),
                "operatorUserId", record.getOperatorUserId(),
                "actor", nullableActorName(record.getOperatorUserId()),
                "createdAt", record.getCreatedAt()
        );
    }

    /**
     * 平台标记失败订单为已处理或忽略，记录人工处理结果并写入平台审计日志。
     */
    public Map<String, Object> updatePlatformOrderHandlingStatus(Long actorUserId, String orderNo, Map<String, Object> body) {
        String handlingStatus = normalizeOrderHandlingStatus(body.get("handlingStatus"));
        String handlingNote = stringValue(body.get("handlingNote"), "处理备注不能为空");
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(new QueryWrapper<Order>().eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!"failed".equals(order.getStatus())) {
            throw new IllegalStateException("只有失败订单允许进入处理流程");
        }
        order.updateHandling(handlingStatus, handlingNote, actorUserId);
        orderMapper.updateById(order);
        insertOrderHandlingRecord(order, handlingStatus, handlingNote, actorUserId);
        writePlatformAuditLog(actorUserId, "order.handling_updated",
                "订单 " + orderNo + " 处理状态更新为 " + handlingStatus + "，备注=" + handlingNote);
        return orderRow(order);
    }

    /**
     * 写入结构化订单处理历史；Mapper 不可用时保留订单主表和审计日志路径，兼容无数据库测试场景。
     */
    private void insertOrderHandlingRecord(Order order, String handlingStatus, String handlingNote, Long actorUserId) {
        if (orderHandlingRecordMapper == null) {
            return;
        }
        orderHandlingRecordMapper.insert(new OrderHandlingRecord(null, order.getTenantId(), order.getOrderNo(),
                handlingStatus, handlingNote, actorUserId));
    }

    /**
     * 平台记录人工退款结果，退款不直连支付渠道但必须结构化落库并写入平台审计。
     */
    public Map<String, Object> recordPlatformOrderRefund(Long actorUserId, String orderNo, Map<String, Object> body) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        int refundAmountCent = positiveIntValue(body.get("refundAmountCent"), "退款金额不能为空", "退款金额必须大于 0");
        String refundStatus = normalizeRefundStatus(body.get("refundStatus"));
        String reason = stringValue(body.get("reason"), "退款原因不能为空");
        Order order = requireOrderMapper().selectOne(new QueryWrapper<Order>().eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!"paid".equals(order.getStatus())) {
            throw new IllegalStateException("只有已支付订单允许记录退款");
        }
        if (refundAmountCent > order.getAmountCent()) {
            throw new IllegalArgumentException("退款金额不能超过订单金额");
        }
        RefundRecord record = new RefundRecord(null, order.getTenantId(), order.getOrderNo(),
                refundAmountCent, refundStatus, reason, actorUserId);
        requireRefundRecordMapper().insert(record);
        // 退款审计只记录业务必要信息，不写入支付平台流水号或其他凭证，避免运营日志泄露敏感信息。
        writePlatformAuditLog(actorUserId, "order.refund_recorded",
                "订单 " + order.getOrderNo() + " 记录退款，金额=" + refundAmountCent
                        + "，状态=" + refundStatus + "，原因=" + reason);
        return refundRecordRow(record);
    }

    /**
     * 平台审核退款记录，复用退款状态承载最小审核流转，并写入审计避免人工退款过程失去追踪。
     */
    public Map<String, Object> reviewPlatformRefund(Long actorUserId, Long refundId, Map<String, Object> body) {
        if (refundId == null) {
            throw new IllegalArgumentException("退款记录编号不能为空");
        }
        String reviewStatus = normalizeRefundReviewStatus(body.get("reviewStatus"));
        String reviewNote = stringValue(body.get("reviewNote"), "审核说明不能为空");
        RefundRecordMapper mapper = requireRefundRecordMapper();
        RefundRecord record = mapper.selectById(refundId);
        if (record == null) {
            throw new IllegalArgumentException("退款记录不存在");
        }
        String updatedReason = refundReviewReason(record.getReason(), reviewNote);
        // 审核流转只更新退款状态和说明，不改订单金额或支付流水，避免人工审核影响资金对账口径。
        mapper.update(null, new UpdateWrapper<RefundRecord>()
                .eq("id", refundId)
                .set("refund_status", reviewStatus)
                .set("reason", updatedReason));
        writePlatformAuditLog(actorUserId, "order.refund_reviewed",
                "退款记录 " + refundId + " 审核为 " + reviewStatus
                        + "，订单=" + record.getOrderNo() + "，说明=" + reviewNote);
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "refundAmountCent", record.getRefundAmountCent(),
                "refundStatus", reviewStatus,
                "reason", updatedReason,
                "operatorUserId", record.getOperatorUserId(),
                "reviewerUserId", actorUserId,
                "createdAt", record.getCreatedAt()
        );
    }

    /**
     * 获取退款记录 Mapper，人工退款必须真实落库，不能只写入订单备注。
     */
    private RefundRecordMapper requireRefundRecordMapper() {
        if (refundRecordMapper == null) {
            throw new IllegalStateException("退款记录组件不可用");
        }
        return refundRecordMapper;
    }

    /**
     * 将退款记录转换为平台订单详情可复用字段。
     */
    private Map<String, Object> refundRecordRow(RefundRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "refundAmountCent", record.getRefundAmountCent(),
                "refundStatus", record.getRefundStatus(),
                "reason", record.getReason(),
                "operatorUserId", record.getOperatorUserId(),
                "createdAt", record.getCreatedAt()
        );
    }

    /**
     * 合并原始退款原因和审核说明，避免最小闭环阶段新增字段，同时让订单详情能追踪最新审核结论。
     */
    private String refundReviewReason(String originalReason, String reviewNote) {
        String reason = originalReason == null ? "" : originalReason.trim();
        if (reason.isEmpty()) {
            return "审核说明：" + reviewNote;
        }
        return reason + "；审核说明：" + reviewNote;
    }

    /**
     * 统一判定本次支付回调对订单主状态的处理结果，便于成功和失败回调共用同一套状态机规则。
     */
    private String resolvePaymentCallbackHandledResult(String currentStatus, String callbackStatus) {
        if ("paid".equals(callbackStatus)) {
            return "paid".equals(currentStatus) ? "idempotent_ignored" : "state_changed";
        }
        if ("paid".equals(currentStatus)) {
            return "rejected_paid_terminal";
        }
        if ("failed".equals(currentStatus)) {
            return "idempotent_ignored";
        }
        return "state_changed";
    }

    /**
     * 写入支付回调记录，保留每次成功、失败、幂等忽略和终态拒绝的处理留痕。
     */
    private void writePaymentCallbackRecord(Order order, String callbackStatus, String providerTradeNo,
                                            String failureReason, String rawSource, String handledResult) {
        if (paymentCallbackRecordMapper == null) {
            return;
        }
        paymentCallbackRecordMapper.insert(new PaymentCallbackRecord(null, order.getTenantId(), order.getOrderNo(),
                order.getChannel(), callbackStatus, providerTradeNo, failureReason, rawSource, handledResult));
    }

    /**
     * 查询套餐名称，真实套餐缺失时保留套餐编码方便平台发现历史订单脏数据。
     */
    private String planName(String planCode) {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null || planCode == null) {
            return "套餐-" + planCode;
        }
        Plan plan = planMapper.selectById(planCode);
        return plan == null ? "套餐-" + planCode : plan.getName();
    }

    /**
     * 查询审计日志列表，平台可按租户和动作追踪关键变更。
     */
    public List<Map<String, Object>> auditLogs() {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            List<AuditLog> persistedLogs = auditLogMapper.selectList(new QueryWrapper<AuditLog>()
                    .orderByDesc("created_at")
                    .last("limit 50"));
            if (persistedLogs != null && !persistedLogs.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (AuditLog auditLog : persistedLogs) {
                    rows.add(auditLogRow(auditLog));
                }
                return rows;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantName", "星河科技", "actor", "林一", "action", "tenant.created", "detail", "创建企业空间"));
        rows.add(row("tenantName", "北辰咨询", "actor", "平台管理员", "action", "subscription.manual_adjusted", "detail", "手动开通专业版"));
        return rows;
    }

    /**
     * 查询平台登录日志列表，结构化展示登录结果、来源和失败原因，便于安全排查。
     */
    public List<Map<String, Object>> loginLogs(String loginResult, String userType, String startTime, String endTime) {
        return loginLogs(loginResult, userType, startTime, endTime, null);
    }

    /**
     * 查询平台登录日志列表，支持用安全关键字匹配 IP、脱敏账号、设备短指纹和粗粒度登录地区。
     */
    public List<Map<String, Object>> loginLogs(String loginResult, String userType, String startTime, String endTime,
                                               String keyword) {
        String normalizedResult = optionalString(loginResult);
        String normalizedUserType = optionalString(userType);
        String normalizedKeyword = optionalString(keyword);
        LocalDateTime normalizedStartTime = parseLoginLogTime(startTime, false);
        LocalDateTime normalizedEndTime = parseLoginLogTime(endTime, true);
        if (loginLogMapper != null) {
            QueryWrapper<LoginLog> query = new QueryWrapper<LoginLog>().orderByDesc("created_at").last("limit 100");
            if (normalizedResult != null) {
                query.eq("login_result", normalizedResult);
            }
            if (normalizedUserType != null) {
                query.eq("user_type", normalizedUserType);
            }
            if (normalizedStartTime != null) {
                query.ge("created_at", normalizedStartTime);
            }
            if (normalizedEndTime != null) {
                query.le("created_at", normalizedEndTime);
            }
            if (normalizedKeyword != null) {
                // 关键字只匹配登录日志中的安全字段，避免引入原始账号、密码或 Token 查询面。
                query.and(wrapper -> wrapper.like("ip_address", normalizedKeyword)
                        .or()
                        .like("login_account", normalizedKeyword)
                        .or()
                        .like("device_fingerprint", normalizedKeyword)
                        .or()
                        .like("login_region", normalizedKeyword));
            }
            List<LoginLog> persistedLogs = loginLogMapper.selectList(query);
            if (persistedLogs != null && !persistedLogs.isEmpty()) {
                LoginFailureFrequency currentFailureFrequency = LoginFailureFrequency.from(persistedLogs);
                LoginFailureFrequency recent24HourFailureFrequency = recentLoginFailureFrequency(normalizedEndTime, 24);
                LoginFailureFrequency sevenDayFailureFrequency = recentLoginFailureFrequency(normalizedEndTime, 24 * 7);
                List<Map<String, Object>> rows = new ArrayList<>();
                for (LoginLog loginLog : persistedLogs) {
                    rows.add(loginLogRow(loginLog, currentFailureFrequency,
                            recent24HourFailureFrequency, sevenDayFailureFrequency));
                }
                return rows;
            }
        }
        return demoLoginLogs(normalizedResult, normalizedUserType, normalizedKeyword);
    }

    /**
     * 导出平台登录日志，复用列表筛选和风险识别结果，字段只包含脱敏账号与审计排查信息。
     */
    public Map<String, Object> exportPlatformLoginLogs(String loginResult, String userType,
                                                       String startTime, String endTime) {
        return exportPlatformLoginLogs(null, loginResult, userType, startTime, endTime, null);
    }

    /**
     * 导出平台登录日志，复用包含安全关键字在内的筛选条件并保持导出字段脱敏。
     */
    public Map<String, Object> exportPlatformLoginLogs(String loginResult, String userType,
                                                       String startTime, String endTime, String keyword) {
        return exportPlatformLoginLogs(null, loginResult, userType, startTime, endTime, keyword);
    }

    /**
     * 导出平台登录日志并写入平台审计，审计只记录脱敏筛选摘要和导出数量。
     */
    public Map<String, Object> exportPlatformLoginLogs(Long actorUserId, String loginResult, String userType,
                                                       String startTime, String endTime, String keyword) {
        List<Map<String, Object>> rows = loginLogs(loginResult, userType, startTime, endTime, keyword);
        Map<String, Object> result = row(
                "filename", "platform-login-logs.csv",
                "content", loginLogExportCsv(rows),
                "count", rows.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.login_logs_exported",
                    "平台导出登录日志，筛选=" + loginLogExportFilterSummary(loginResult, userType,
                            startTime, endTime, keyword) + "，数量=" + rows.size());
        }
        return result;
    }

    /**
     * 解析登录日志时间筛选参数，兼容日期和日期时间输入，结束日期默认扩展到当天最后一秒。
     */
    private LocalDateTime parseLoginLogTime(String value, boolean endOfDay) {
        String normalizedValue = optionalString(value);
        if (normalizedValue == null) {
            return null;
        }
        try {
            if (normalizedValue.length() == 10) {
                LocalDate date = LocalDate.parse(normalizedValue);
                return endOfDay ? date.atTime(23, 59, 59) : date.atStartOfDay();
            }
            return LocalDateTime.parse(normalizedValue.replace(" ", "T"));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("登录日志时间格式不正确");
        }
    }

    /**
     * 生成演示登录日志，数据库未初始化时仍可让平台页面保持可用。
     */
    private List<Map<String, Object>> demoLoginLogs(String loginResult, String userType) {
        return demoLoginLogs(loginResult, userType, null);
    }

    /**
     * 生成演示登录日志并应用安全关键字筛选，保证数据库不可用时页面行为仍与真实查询一致。
     */
    private List<Map<String, Object>> demoLoginLogs(String loginResult, String userType, String keyword) {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantName", "星河科技", "actor", "租户管理员", "loginAccount", "t***@example.com",
                "userType", "tenant", "loginResult", "success", "failureReason", null,
                "riskLevel", "low", "riskLabel", "正常", "riskReason", null, "ipFailureCount", 0,
                "loginRegion", "本机地址", "ipAddress", "127.0.0.1", "userAgent", "Demo Browser",
                "deviceFingerprint", "0000000000000001"));
        rows.add(row("tenantName", "平台", "actor", "平台管理员", "loginAccount", "p***@example.com",
                "userType", "platform", "loginResult", "success", "failureReason", null,
                "riskLevel", "low", "riskLabel", "正常", "riskReason", null, "ipFailureCount", 0,
                "loginRegion", "本机地址", "ipAddress", "127.0.0.1", "userAgent", "Demo Browser",
                "deviceFingerprint", "0000000000000002"));
        rows.add(row("tenantName", "平台", "actor", "-", "loginAccount", "w***@example.com",
                "userType", "unknown", "loginResult", "failed", "failureReason", "账号或密码错误",
                "riskLevel", "high", "riskLabel", "高风险", "riskReason", "未知账号登录失败", "ipFailureCount", 1,
                "loginRegion", "本机地址", "ipAddress", "127.0.0.1", "userAgent", "Demo Browser",
                "deviceFingerprint", "0000000000000003"));
        return rows.stream()
                .filter(row -> loginResult == null || loginResult.equals(row.get("loginResult")))
                .filter(row -> userType == null || userType.equals(row.get("userType")))
                .filter(row -> loginLogMatchesKeyword(row, keyword))
                .collect(Collectors.toList());
    }

    /**
     * 判断登录日志展示行是否命中安全关键字，仅比较 IP、脱敏账号、设备短指纹和粗粒度地区。
     */
    private boolean loginLogMatchesKeyword(Map<String, Object> row, String keyword) {
        String normalizedKeyword = optionalString(keyword);
        if (normalizedKeyword == null) {
            return true;
        }
        return containsIgnoreCase(row.get("ipAddress"), normalizedKeyword)
                || containsIgnoreCase(row.get("loginAccount"), normalizedKeyword)
                || containsIgnoreCase(row.get("deviceFingerprint"), normalizedKeyword)
                || containsIgnoreCase(row.get("loginRegion"), normalizedKeyword);
    }

    /**
     * 执行大小写不敏感的包含判断，用于演示数据兜底筛选。
     */
    private boolean containsIgnoreCase(Object value, String keyword) {
        if (value == null) {
            return false;
        }
        return String.valueOf(value).toLowerCase().contains(keyword.toLowerCase());
    }

    /**
     * 生成平台登录日志 CSV，刻意不包含密码、Token、证书等敏感字段。
     */
    private String loginLogExportCsv(List<Map<String, Object>> rows) {
        StringBuilder content = new StringBuilder("时间,企业,用户,登录账号,用户类型,结果,风险,失败次数,风险原因,失败原因,登录地区,IP,UA,设备指纹\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("createdAt"))).append(',')
                    .append(csvValue(row.get("tenantName"))).append(',')
                    .append(csvValue(row.get("actor"))).append(',')
                    .append(csvValue(row.get("loginAccount"))).append(',')
                    .append(csvValue(row.get("userType"))).append(',')
                    .append(csvValue(row.get("loginResult"))).append(',')
                    .append(csvValue(row.get("riskLabel"))).append(',')
                    .append(csvValue(row.get("ipFailureCount"))).append(',')
                    .append(csvValue(row.get("riskReason"))).append(',')
                    .append(csvValue(row.get("failureReason"))).append(',')
                    .append(csvValue(row.get("loginRegion"))).append(',')
                    .append(csvValue(row.get("ipAddress"))).append(',')
                    .append(csvValue(row.get("userAgent"))).append(',')
                    .append(csvValue(row.get("deviceFingerprint"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成登录日志导出的脱敏筛选摘要，时间和关键字只记录是否填写，避免把 IP、账号或设备指纹写入审计详情。
     */
    private String loginLogExportFilterSummary(String loginResult, String userType, String startTime,
                                               String endTime, String keyword) {
        String normalizedResult = optionalString(loginResult);
        String normalizedUserType = optionalString(userType);
        return "loginResult=" + (normalizedResult == null ? "全部" : normalizedResult)
                + "，userType=" + (normalizedUserType == null ? "全部" : normalizedUserType)
                + "，startTime=" + filledLabel(startTime)
                + "，endTime=" + filledLabel(endTime)
                + "，keyword=" + filledLabel(keyword);
    }

    /**
     * 将敏感筛选值压缩为是否填写，减少审计日志二次泄露风险。
     */
    private String filledLabel(String value) {
        return optionalString(value) == null ? "未填写" : "已填写";
    }

    /**
     * 将登录日志转换为平台展示字段，并补齐企业和用户名称方便运营排查。
     */
    private Map<String, Object> loginLogRow(LoginLog loginLog, LoginFailureFrequency currentFailureFrequency,
                                            LoginFailureFrequency recent24HourFailureFrequency,
                                            LoginFailureFrequency sevenDayFailureFrequency) {
        int ipFailureCount = currentFailureFrequency.ipFailureCount(loginLog.getIpAddress());
        int accountFailureCount = currentFailureFrequency.accountFailureCount(loginLog.getLoginAccount());
        int deviceFailureCount = currentFailureFrequency.deviceFailureCount(loginLog.getDeviceFingerprint());
        int recent24HourIpFailureCount = recent24HourFailureFrequency.ipFailureCount(loginLog.getIpAddress());
        int recent24HourAccountFailureCount = recent24HourFailureFrequency.accountFailureCount(loginLog.getLoginAccount());
        int recent24HourDeviceFailureCount = recent24HourFailureFrequency.deviceFailureCount(loginLog.getDeviceFingerprint());
        int sevenDayIpFailureCount = sevenDayFailureFrequency.ipFailureCount(loginLog.getIpAddress());
        int sevenDayAccountFailureCount = sevenDayFailureFrequency.accountFailureCount(loginLog.getLoginAccount());
        int sevenDayDeviceFailureCount = sevenDayFailureFrequency.deviceFailureCount(loginLog.getDeviceFingerprint());
        return row(
                "id", loginLog.getId(),
                "tenantId", loginLog.getTenantId(),
                "tenantName", loginLog.getTenantId() == null ? "平台" : tenantName(loginLog.getTenantId()),
                "actorUserId", loginLog.getActorUserId(),
                "actor", nullableActorName(loginLog.getActorUserId()),
                "loginAccount", loginLog.getLoginAccount(),
                "userType", loginLog.getUserType(),
                "loginResult", loginLog.getLoginResult(),
                "failureReason", loginLog.getFailureReason(),
                "riskLevel", loginRiskLevel(loginLog, ipFailureCount, recent24HourIpFailureCount,
                        accountFailureCount, recent24HourAccountFailureCount, sevenDayAccountFailureCount,
                        deviceFailureCount, recent24HourDeviceFailureCount, sevenDayDeviceFailureCount,
                        sevenDayIpFailureCount),
                "riskLabel", loginRiskLabel(loginLog, ipFailureCount, recent24HourIpFailureCount,
                        accountFailureCount, recent24HourAccountFailureCount, sevenDayAccountFailureCount,
                        deviceFailureCount, recent24HourDeviceFailureCount, sevenDayDeviceFailureCount,
                        sevenDayIpFailureCount),
                "riskReason", loginRiskReason(loginLog, ipFailureCount, recent24HourIpFailureCount,
                        accountFailureCount, recent24HourAccountFailureCount, sevenDayAccountFailureCount,
                        deviceFailureCount, recent24HourDeviceFailureCount, sevenDayDeviceFailureCount,
                        sevenDayIpFailureCount),
                "ipFailureCount", Math.max(Math.max(ipFailureCount, recent24HourIpFailureCount), sevenDayIpFailureCount),
                "accountFailureCount", Math.max(Math.max(accountFailureCount, recent24HourAccountFailureCount), sevenDayAccountFailureCount),
                "deviceFailureCount", Math.max(Math.max(deviceFailureCount, recent24HourDeviceFailureCount), sevenDayDeviceFailureCount),
                "loginRegion", displayLoginRegion(loginLog),
                "ipAddress", loginLog.getIpAddress(),
                "userAgent", loginLog.getUserAgent(),
                "deviceFingerprint", loginLog.getDeviceFingerprint(),
                "createdAt", loginLog.getCreatedAt()
        );
    }

    /**
     * 兼容历史登录日志缺少地区字段的情况，避免平台审计列表出现空白值。
     */
    private String displayLoginRegion(LoginLog loginLog) {
        String normalizedRegion = optionalString(loginLog.getLoginRegion());
        if (normalizedRegion == null) {
            normalizedRegion = coarseLoginRegion(loginLog.getIpAddress());
        }
        return normalizedRegion == null ? "未知地区" : normalizedRegion;
    }

    /**
     * 历史登录日志缺少 login_region 时，按已保存 IP 生成同样的粗粒度地区兜底。
     */
    private String coarseLoginRegion(String ipAddress) {
        String normalizedIp = optionalString(ipAddress);
        if (normalizedIp == null) {
            return null;
        }
        if ("127.0.0.1".equals(normalizedIp) || "::1".equals(normalizedIp) || "0:0:0:0:0:0:0:1".equals(normalizedIp)) {
            return "本机地址";
        }
        if (normalizedIp.startsWith("10.") || normalizedIp.startsWith("192.168.")
                || normalizedIp.startsWith("fc") || normalizedIp.startsWith("fd")
                || normalizedIp.startsWith("fe80:")) {
            return "内网地址";
        }
        if (normalizedIp.startsWith("172.")) {
            String[] segments = normalizedIp.split("\\.");
            if (segments.length > 1) {
                try {
                    int secondSegment = Integer.parseInt(segments[1]);
                    if (secondSegment >= 16 && secondSegment <= 31) {
                        return "内网地址";
                    }
                } catch (NumberFormatException ignored) {
                    // 非标准 IPv4 文本不做精确解析，继续按公网地址兜底。
                }
            }
        }
        return "公网地址";
    }

    /**
     * 查询指定观察窗口内的失败登录频率，避免平台筛选窗口过窄时漏掉同 IP 或同脱敏账号的异常频率。
     */
    private LoginFailureFrequency recentLoginFailureFrequency(LocalDateTime endTime, int observationHours) {
        LocalDateTime observationEnd = endTime == null ? LocalDateTime.now() : endTime;
        LocalDateTime observationStart = observationEnd.minusHours(observationHours);
        QueryWrapper<LoginLog> query = new QueryWrapper<LoginLog>()
                .eq("login_result", "failed")
                .ge("created_at", observationStart)
                .le("created_at", observationEnd)
                .orderByDesc("created_at")
                .last("limit 500");
        List<LoginLog> recentFailures = loginLogMapper.selectList(query);
        return LoginFailureFrequency.from(recentFailures);
    }

    /**
     * 计算登录日志风险等级，先用登录结果和账号类型给运营后台提供可排序的排查优先级。
     */
    private String loginRiskLevel(LoginLog loginLog, int ipFailureCount, int recent24HourIpFailureCount,
                                  int accountFailureCount, int recent24HourAccountFailureCount,
                                  int sevenDayAccountFailureCount, int deviceFailureCount,
                                  int recent24HourDeviceFailureCount, int sevenDayDeviceFailureCount,
                                  int sevenDayIpFailureCount) {
        if ("failed".equals(loginLog.getLoginResult())
                && (ipFailureCount >= 3
                || accountFailureCount >= 3
                || deviceFailureCount >= 3
                || recent24HourIpFailureCount >= 3
                || recent24HourAccountFailureCount >= 3
                || recent24HourDeviceFailureCount >= 3
                || sevenDayIpFailureCount >= 3
                || sevenDayAccountFailureCount >= 3
                || sevenDayDeviceFailureCount >= 3)) {
            return "high";
        }
        if ("failed".equals(loginLog.getLoginResult()) && "unknown".equals(loginLog.getUserType())) {
            return "high";
        }
        if ("failed".equals(loginLog.getLoginResult())) {
            return "medium";
        }
        return "low";
    }

    /**
     * 将风险等级转换为平台运营可读标签，避免前端重复维护安全判断规则。
     */
    private String loginRiskLabel(LoginLog loginLog, int ipFailureCount, int recent24HourIpFailureCount,
                                  int accountFailureCount, int recent24HourAccountFailureCount,
                                  int sevenDayAccountFailureCount, int deviceFailureCount,
                                  int recent24HourDeviceFailureCount, int sevenDayDeviceFailureCount,
                                  int sevenDayIpFailureCount) {
        String riskLevel = loginRiskLevel(loginLog, ipFailureCount, recent24HourIpFailureCount,
                accountFailureCount, recent24HourAccountFailureCount, sevenDayAccountFailureCount,
                deviceFailureCount, recent24HourDeviceFailureCount, sevenDayDeviceFailureCount, sevenDayIpFailureCount);
        if ("high".equals(riskLevel)) {
            return "高风险";
        }
        if ("medium".equals(riskLevel)) {
            return "中风险";
        }
        return "正常";
    }

    /**
     * 返回风险判断原因，帮助平台运营快速理解高风险标签来自未知账号还是异常频率。
     */
    private String loginRiskReason(LoginLog loginLog, int ipFailureCount, int recent24HourIpFailureCount,
                                   int accountFailureCount, int recent24HourAccountFailureCount,
                                   int sevenDayAccountFailureCount, int deviceFailureCount,
                                   int recent24HourDeviceFailureCount, int sevenDayDeviceFailureCount,
                                   int sevenDayIpFailureCount) {
        if ("failed".equals(loginLog.getLoginResult()) && ipFailureCount >= 3) {
            return "同一 IP 失败 " + ipFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && deviceFailureCount >= 3) {
            return "同一设备指纹失败 " + deviceFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && accountFailureCount >= 3) {
            return "同一脱敏账号失败 " + accountFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && recent24HourIpFailureCount >= 3) {
            return "同一 IP 24 小时高频失败 " + recent24HourIpFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && recent24HourDeviceFailureCount >= 3) {
            return "同一设备指纹 24 小时高频失败 " + recent24HourDeviceFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && recent24HourAccountFailureCount >= 3) {
            return "同一脱敏账号 24 小时高频失败 " + recent24HourAccountFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && sevenDayIpFailureCount >= 3) {
            return "同一 IP 7 天持续失败 " + sevenDayIpFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && sevenDayDeviceFailureCount >= 3) {
            return "同一设备指纹 7 天持续失败 " + sevenDayDeviceFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && sevenDayAccountFailureCount >= 3) {
            return "同一脱敏账号 7 天持续失败 " + sevenDayAccountFailureCount + " 次";
        }
        if ("failed".equals(loginLog.getLoginResult()) && "unknown".equals(loginLog.getUserType())) {
            return "未知账号登录失败";
        }
        if ("failed".equals(loginLog.getLoginResult())) {
            return "登录失败";
        }
        return null;
    }

    /**
     * 登录失败频率统计结果，分别保存观察窗口内同 IP、同脱敏账号和同设备指纹的失败次数。
     */
    private static class LoginFailureFrequency {
        private final Map<String, Integer> ipFailureCounts;
        private final Map<String, Integer> accountFailureCounts;
        private final Map<String, Integer> deviceFailureCounts;

        /**
         * 保存观察窗口内的失败次数索引，后续按当前行的 IP、脱敏账号和设备指纹读取。
         */
        private LoginFailureFrequency(Map<String, Integer> ipFailureCounts, Map<String, Integer> accountFailureCounts,
                                      Map<String, Integer> deviceFailureCounts) {
            this.ipFailureCounts = ipFailureCounts;
            this.accountFailureCounts = accountFailureCounts;
            this.deviceFailureCounts = deviceFailureCounts;
        }

        /**
         * 根据登录日志构建失败频率统计，只使用脱敏账号和不可逆设备短指纹，避免引入原始账号隐私风险。
         */
        private static LoginFailureFrequency from(List<LoginLog> loginLogs) {
            Map<String, Integer> ipCounts = new LinkedHashMap<>();
            Map<String, Integer> accountCounts = new LinkedHashMap<>();
            Map<String, Integer> deviceCounts = new LinkedHashMap<>();
            if (loginLogs == null) {
                return new LoginFailureFrequency(ipCounts, accountCounts, deviceCounts);
            }
            for (LoginLog loginLog : loginLogs) {
                if (!"failed".equals(loginLog.getLoginResult())) {
                    continue;
                }
                String ipAddress = normalizedKey(loginLog.getIpAddress());
                if (ipAddress != null) {
                    ipCounts.put(ipAddress, ipCounts.getOrDefault(ipAddress, 0) + 1);
                }
                String loginAccount = normalizedKey(loginLog.getLoginAccount());
                if (loginAccount != null) {
                    accountCounts.put(loginAccount, accountCounts.getOrDefault(loginAccount, 0) + 1);
                }
                String deviceFingerprint = normalizedKey(loginLog.getDeviceFingerprint());
                if (deviceFingerprint != null) {
                    deviceCounts.put(deviceFingerprint, deviceCounts.getOrDefault(deviceFingerprint, 0) + 1);
                }
            }
            return new LoginFailureFrequency(ipCounts, accountCounts, deviceCounts);
        }

        /**
         * 规范化统计键，避免空白 IP 或空白脱敏账号进入失败频率统计。
         */
        private static String normalizedKey(String value) {
            if (value == null || value.trim().isEmpty()) {
                return null;
            }
            return value.trim();
        }

        /**
         * 返回指定 IP 在最近观察窗口内的失败次数。
         */
        private int ipFailureCount(String ipAddress) {
            return ipFailureCounts.getOrDefault(normalizedKey(ipAddress), 0);
        }

        /**
         * 返回指定脱敏账号在最近观察窗口内的失败次数。
         */
        private int accountFailureCount(String loginAccount) {
            return accountFailureCounts.getOrDefault(normalizedKey(loginAccount), 0);
        }

        /**
         * 返回指定设备指纹在观察窗口内的失败次数。
         */
        private int deviceFailureCount(String deviceFingerprint) {
            return deviceFailureCounts.getOrDefault(normalizedKey(deviceFingerprint), 0);
        }
    }

    /**
     * 将真实审计日志转换为平台后台展示字段，并用租户和用户表补齐可读名称。
     */
    private Map<String, Object> auditLogRow(AuditLog auditLog) {
        return row(
                "id", auditLog.getId(),
                "tenantId", auditLog.getTenantId(),
                "tenantName", tenantName(auditLog.getTenantId()),
                "actorUserId", auditLog.getActorUserId(),
                "actor", actorName(auditLog.getActorUserId()),
                "action", auditLog.getAction(),
                "detail", auditLog.getDetail()
        );
    }

    /**
     * 查询租户名称，真实记录缺失时保留 ID 文案方便平台排查脏数据。
     */
    private String tenantName(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null || tenantId == null) {
            return "租户-" + tenantId;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? "租户-" + tenantId : tenant.getName();
    }

    /**
     * 查询操作者姓名，避免平台页面展示密码摘要或其他敏感账号字段。
     */
    private String actorName(Long userId) {
        UserAccount account = loadUserAccount(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 查询可为空的操作者姓名，订单尚未处理时不展示“用户-null”这类占位文本。
     */
    private String nullableActorName(Long userId) {
        return userId == null ? null : actorName(userId);
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名和邮箱等非敏感展示字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 写入自动化执行日志，执行日志失败不阻断已生成的业务任务，避免监控表异常影响销售待办。
     */
    private void recordAutomationExecutionLog(Long tenantId, String ruleCode, String ruleName, String triggerType,
                                              String status, int createdCount, int skippedCount, String detail) {
        if (automationExecutionLogMapper == null) {
            return;
        }
        try {
            automationExecutionLogMapper.insert(new AutomationExecutionLog(null, tenantId, ruleCode, ruleName,
                    triggerType, status, createdCount, skippedCount, detail, LocalDateTime.now()));
        } catch (RuntimeException ex) {
            log.warn("自动化执行日志写入失败，已跳过: tenantId={}, ruleCode={}, errorType={}",
                    tenantId, ruleCode, ex.getClass().getSimpleName());
        }
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 规范化平台用户启停状态，只允许写入登录服务可识别的账号状态。
     */
    private String normalizePlatformUserStatus(Object value) {
        String status = optionalString(value);
        if ("active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("用户状态只能是 active 或 inactive");
    }

    /**
     * 规范化平台租户启停状态，只允许运营写入系统识别的企业状态。
     */
    private String normalizePlatformTenantStatus(Object value) {
        String status = optionalString(value);
        if ("active".equals(status) || "inactive".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("租户状态只能是 active 或 inactive");
    }

    /**
     * 规范化平台用户邮箱，统一转为小写并要求满足基础邮箱格式，避免平台侧录入重复或脏账号。
     */
    private String normalizePlatformUserEmail(Object value) {
        String email = stringValue(value, "邮箱不能为空").toLowerCase();
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("邮箱格式不正确");
        }
        return email;
    }

    /**
     * 校验平台创建账号的初始密码长度，避免平台后台直接生成明显不安全的默认密码。
     */
    private String normalizePlatformUserPassword(Object value) {
        String password = stringValue(value, "密码不能为空");
        if (password.length() < 6) {
            throw new IllegalArgumentException("密码长度不能少于 6 位");
        }
        return password;
    }

    /**
     * 规范化平台账号角色，当前只开放平台管理员和平台运营两个运营后台身份。
     */
    private String normalizePlatformRole(Object value) {
        String roleCode = optionalString(value);
        if (roleCode == null) {
            return "platform_operator";
        }
        if ("platform_admin".equals(roleCode) || "platform_operator".equals(roleCode)) {
            return roleCode;
        }
        throw new IllegalArgumentException("平台角色无效");
    }

    /**
     * 规范化平台角色变更请求，角色变更必须显式提交目标角色，避免空请求产生默认降级。
     */
    private String normalizeRequiredPlatformRole(Object value) {
        String roleCode = optionalString(value);
        if (roleCode == null) {
            throw new IllegalArgumentException("平台角色不能为空");
        }
        return normalizePlatformRole(roleCode);
    }

    /**
     * 规范化异常订单处理状态，只允许平台记录已处理或忽略两种结果。
     */
    private String normalizeOrderHandlingStatus(Object value) {
        String handlingStatus = optionalString(value);
        if ("resolved".equals(handlingStatus) || "ignored".equals(handlingStatus)) {
            return handlingStatus;
        }
        throw new IllegalArgumentException("处理状态只能是 resolved 或 ignored");
    }

    /**
     * 规范化人工退款结果，记录渠道结果和平台审核流转状态，支撑小范围付费试用人工运营。
     */
    private String normalizeRefundStatus(Object value) {
        String refundStatus = optionalString(value);
        if ("succeeded".equals(refundStatus) || "failed".equals(refundStatus)
                || "approved".equals(refundStatus) || "rejected".equals(refundStatus)
                || "needs_info".equals(refundStatus)) {
            return refundStatus;
        }
        throw new IllegalArgumentException("退款状态只能是 succeeded、failed、approved、rejected 或 needs_info");
    }

    /**
     * 规范化平台退款审核状态，审核入口只允许写入三类人工决策状态。
     */
    private String normalizeRefundReviewStatus(Object value) {
        String reviewStatus = optionalString(value);
        if ("approved".equals(reviewStatus) || "rejected".equals(reviewStatus) || "needs_info".equals(reviewStatus)) {
            return reviewStatus;
        }
        throw new IllegalArgumentException("退款审核状态只能是 approved、rejected 或 needs_info");
    }

    /**
     * 读取批量用户编号列表，平台批量操作必须明确目标用户集合。
     */
    private List<Long> longListValue(Object value, String message) {
        if (!(value instanceof List) || ((List<?>) value).isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        List<?> rawValues = (List<?>) value;
        List<Long> userIds = new ArrayList<>();
        for (Object rawValue : rawValues) {
            userIds.add(longValue(rawValue, message));
        }
        return userIds;
    }

    /**
     * 判断文本是否包含关键字，统一做小写比较以兼容演示数据过滤。
     */
    private boolean containsKeyword(Object value, String loweredKeyword) {
        if (value == null) {
            return false;
        }
        return String.valueOf(value).toLowerCase().contains(loweredKeyword);
    }

    /**
     * 校验付费 CRM 能力，免费版只保留基础客户和线索管理，不开放商机和销售漏斗。
     */
    private Plan ensurePaidCrmFeatureEnabled(Long tenantId) {
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        if (subscription == null || plan == null || "free".equals(plan.getCode())) {
            throw new IllegalStateException("当前套餐未开通销售工作台");
        }
        return plan;
    }

    /**
     * 校验专业版老板看板权益，敏感团队统计必须由服务端套餐定义强制拦截。
     */
    private Plan ensureBossDashboardEnabled(Long tenantId) {
        Plan plan = ensurePaidCrmFeatureEnabled(tenantId);
        if (!plan.isAnalyticsEnabled() || !"advanced".equals(plan.getReportLevel())) {
            throw new IllegalStateException("当前套餐未开通老板看板");
        }
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureReportAccess(tenantId, "advanced");
        }
        return plan;
    }

    /**
     * 按销售阶段聚合商机数量和金额，基础版和专业版都复用同一漏斗口径。
     */
    private List<Map<String, Object>> opportunityStageRows(List<Opportunity> opportunities) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String[] stages = new String[] {"qualified", "proposal", "negotiation", "won", "lost"};
        for (String stage : stages) {
            int count = 0;
            long amountCent = 0L;
            for (Opportunity opportunity : opportunities) {
                if (stage.equals(opportunity.getStage())) {
                    count++;
                    amountCent += safeAmountCent(opportunity);
                }
            }
            rows.add(row("stage", stage, "stageName", opportunityStageName(stage),
                    "count", count, "amountCent", amountCent));
        }
        return rows;
    }

    /**
     * 返回今日应跟进和已逾期商机，帮助销售登录后直接看到要处理的客户机会。
     */
    private List<Map<String, Object>> opportunityFollowRows(List<Opportunity> opportunities) {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if (!"open".equals(opportunity.getStatus()) || opportunity.getNextFollowAt() == null) {
                continue;
            }
            LocalDate followDate = opportunity.getNextFollowAt().toLocalDate();
            if (!followDate.isAfter(today)) {
                Map<String, Object> row = opportunityRow(opportunity);
                row.put("overdue", followDate.isBefore(today));
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 销售工作台优先读取独立跟进任务，任务组件不可用时回落到商机下次跟进日期。
     */
    private List<Map<String, Object>> workbenchFollowRows(Long tenantId, Long currentUserId,
                                                          String roleCode, List<Opportunity> opportunities) {
        if (followTaskMapper == null) {
            return opportunityFollowRows(opportunities);
        }
        return tenantFollowTasks(tenantId, currentUserId, roleCode, "today", null);
    }

    /**
     * 按负责人聚合专业版团队业绩，主管可快速判断谁在推进高价值商机。
     */
    private List<Map<String, Object>> opportunityOwnerRows(List<Opportunity> opportunities) {
        Map<Long, Map<String, Object>> ownerRows = new LinkedHashMap<>();
        for (Opportunity opportunity : opportunities) {
            Long ownerUserId = opportunity.getOwnerUserId();
            Map<String, Object> ownerRow = ownerRows.get(ownerUserId);
            if (ownerRow == null) {
                ownerRow = row("ownerUserId", ownerUserId, "ownerName", actorName(ownerUserId),
                        "openCount", 0, "openAmountCent", 0L, "wonAmountCent", 0L);
                ownerRows.put(ownerUserId, ownerRow);
            }
            if ("open".equals(opportunity.getStatus())) {
                ownerRow.put("openCount", (Integer) ownerRow.get("openCount") + 1);
                ownerRow.put("openAmountCent", (Long) ownerRow.get("openAmountCent") + safeAmountCent(opportunity));
            }
            if ("won".equals(opportunity.getStatus())) {
                ownerRow.put("wonAmountCent", (Long) ownerRow.get("wonAmountCent") + safeAmountCent(opportunity));
            }
        }
        return new ArrayList<>(ownerRows.values());
    }

    /**
     * 统计推进中商机金额，用于销售预测的基础指标。
     */
    private long sumOpenOpportunityAmount(List<Opportunity> opportunities) {
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 统计推进中商机数量，用于工作台摘要。
     */
    private int countOpenOpportunities(List<Opportunity> opportunities) {
        int count = 0;
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计逾期跟进商机数量，专业版用该指标暴露销售过程风险。
     */
    private int countOverdueOpportunities(List<Opportunity> opportunities) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus()) && opportunity.getNextFollowAt() != null
                    && opportunity.getNextFollowAt().toLocalDate().isBefore(today)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计已赢单金额，用于专业版团队业绩分析。
     */
    private long sumWonOpportunityAmount(List<Opportunity> opportunities) {
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if ("won".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 金额字段兜底为 0，避免历史脏数据导致工作台聚合异常。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 统计今日新增线索，异常返回的其他租户或其他负责人线索会被二次过滤。
     */
    private int countTodayNewLeads(List<Lead> leads, Long tenantId, Long ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (Lead lead : leads) {
            if (isCurrentOwnerLead(lead, tenantId, ownerScope)
                    && lead.getCreatedAt() != null
                    && today.equals(lead.getCreatedAt().toLocalDate())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计今日已完成跟进任务，作为老板看板观察团队过程动作的基础口径。
     */
    private int countTodayCompletedFollowTasks(List<FollowTask> tasks, Long tenantId, Long ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (FollowTask task : tasks) {
            if (isCurrentOwnerFollowTask(task, tenantId, ownerScope)
                    && "completed".equals(task.getStatus())
                    && task.getCompletedAt() != null
                    && today.equals(task.getCompletedAt().toLocalDate())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计逾期未跟进任务，pending 且截止时间早于今天才计入风险。
     */
    private int countOverdueFollowTasks(List<FollowTask> tasks, Long tenantId, Long ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (FollowTask task : tasks) {
            if (isCurrentOwnerFollowTask(task, tenantId, ownerScope)
                    && "pending".equals(task.getStatus())
                    && task.getDueAt() != null
                    && task.getDueAt().toLocalDate().isBefore(today)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 汇总本月赢单金额，当前没有独立赢单时间字段，先使用商机 updatedAt 作为阶段进入赢单的统计时间。
     */
    private long sumMonthWonOpportunityAmount(List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        long amountCent = 0L;
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "won".equals(opportunity.getStatus())
                    && isDateTimeInRange(opportunity.getUpdatedAt(), monthStart, nextMonthStart)) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 汇总本月预计成交金额，只统计仍在推进中且预计成交日落在本月的商机。
     */
    private long sumMonthExpectedOpportunityAmount(List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        long amountCent = 0L;
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "open".equals(opportunity.getStatus())
                    && opportunity.getExpectedCloseDate() != null
                    && !opportunity.getExpectedCloseDate().isBefore(monthStart)
                    && opportunity.getExpectedCloseDate().isBefore(nextMonthStart)) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 统计高风险商机，当前以推进中且下次跟进已逾期作为最小风险口径。
     */
    private int countHighRiskOpportunities(List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        int count = 0;
        LocalDate today = LocalDate.now();
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)
                    && "open".equals(opportunity.getStatus())
                    && opportunity.getNextFollowAt() != null
                    && opportunity.getNextFollowAt().toLocalDate().isBefore(today)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断线索是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerLead(Lead lead, Long tenantId, Long ownerScope) {
        return lead != null
                && tenantId.equals(lead.getTenantId())
                && (ownerScope == null || ownerScope.equals(lead.getOwnerUserId()));
    }

    /**
     * 判断跟进任务是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerFollowTask(FollowTask task, Long tenantId, Long ownerScope) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && (ownerScope == null || ownerScope.equals(task.getOwnerUserId()));
    }

    /**
     * 判断商机是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerOpportunity(Opportunity opportunity, Long tenantId, Long ownerScope) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && (ownerScope == null || ownerScope.equals(opportunity.getOwnerUserId()));
    }

    /**
     * 判断日期时间是否落在左闭右开的日期区间内。
     */
    private boolean isDateTimeInRange(LocalDateTime value, LocalDate startInclusive, LocalDate endExclusive) {
        if (value == null) {
            return false;
        }
        LocalDate date = value.toLocalDate();
        return !date.isBefore(startInclusive) && date.isBefore(endExclusive);
    }

    /**
     * 初始化老板看板成员排行行，普通成员只保留本人，避免通过排行接口扩大团队视图。
     */
    private Map<Long, Map<String, Object>> bossDashboardOwnerRows(Long tenantId, Long ownerScope) {
        Map<Long, Map<String, Object>> rows = new LinkedHashMap<>();
        List<TenantMember> members = requireTenantMemberMapper().selectList(tenantScope(tenantId).tenantMemberQuery()
                .eq("status", "active"));
        for (TenantMember member : members) {
            if (member == null || !tenantId.equals(member.getTenantId()) || !"active".equals(member.getStatus())) {
                continue;
            }
            Long userId = member.getUserId();
            if (ownerScope != null && !ownerScope.equals(userId)) {
                continue;
            }
            rows.put(userId, row(
                    "ownerUserId", userId,
                    "ownerName", actorName(userId),
                    "roleCode", member.getRoleCode(),
                    "leadCount", 0,
                    "sevenDayLeadCount", 0,
                    "followCount", 0,
                    "sevenDayFollowCount", 0,
                    "customerNewCount", 0,
                    "sevenDayCustomerCount", 0,
                    "opportunityAmountCent", 0L,
                    "wonAmountCent", 0L,
                    "monthlyGoalAmountCent", 0L,
                    "personalTargetConfigured", false,
                    "targetAttainmentRate", 0,
                    "targetGapAmountCent", 0L,
                    "targetStatus", "notConfigured",
                    "overdueTaskCount", 0
            ));
        }
        if (ownerScope != null && !rows.containsKey(ownerScope)) {
            rows.put(ownerScope, row(
                    "ownerUserId", ownerScope,
                    "ownerName", actorName(ownerScope),
                    "roleCode", "member",
                    "leadCount", 0,
                    "sevenDayLeadCount", 0,
                    "followCount", 0,
                    "sevenDayFollowCount", 0,
                    "customerNewCount", 0,
                    "sevenDayCustomerCount", 0,
                    "opportunityAmountCent", 0L,
                    "wonAmountCent", 0L,
                    "overdueTaskCount", 0
            ));
        }
        return rows;
    }

    /**
     * 汇总成员负责线索数，异常 Mapper 返回的其他租户线索会被过滤。
     */
    private void fillBossDashboardLeadCounts(Map<Long, Map<String, Object>> ownerRows,
                                             List<Lead> leads, Long tenantId, Long ownerScope) {
        LocalDate sevenDayStart = LocalDate.now().minusDays(6);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (Lead lead : leads) {
            if (!isCurrentOwnerLead(lead, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(lead.getOwnerUserId());
            if (row != null) {
                row.put("leadCount", (Integer) row.get("leadCount") + 1);
                if (isDateTimeInRange(lead.getCreatedAt(), sevenDayStart, tomorrow)) {
                    row.put("sevenDayLeadCount", (Integer) row.get("sevenDayLeadCount") + 1);
                }
            }
        }
    }

    /**
     * 汇总本月新增客户数，暂以客户创建时间作为成员新增客户口径。
     */
    private void fillBossDashboardCustomerCounts(Map<Long, Map<String, Object>> ownerRows,
                                                 List<Customer> customers, Long tenantId, Long ownerScope) {
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        LocalDate sevenDayStart = LocalDate.now().minusDays(6);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (Customer customer : customers) {
            if (!isCurrentOwnerCustomer(customer, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(customer.getOwnerUserId());
            if (row == null) {
                continue;
            }
            if (isDateTimeInRange(customer.getCreatedAt(), monthStart, nextMonthStart)) {
                row.put("customerNewCount", (Integer) row.get("customerNewCount") + 1);
            }
            if (isDateTimeInRange(customer.getCreatedAt(), sevenDayStart, tomorrow)) {
                row.put("sevenDayCustomerCount", (Integer) row.get("sevenDayCustomerCount") + 1);
            }
        }
    }

    /**
     * 汇总成员已完成跟进次数和逾期未完成任务数。
     */
    private void fillBossDashboardFollowCounts(Map<Long, Map<String, Object>> ownerRows,
                                               List<FollowTask> tasks, Long tenantId, Long ownerScope) {
        LocalDate today = LocalDate.now();
        LocalDate sevenDayStart = today.minusDays(6);
        LocalDate tomorrow = today.plusDays(1);
        for (FollowTask task : tasks) {
            if (!isCurrentOwnerFollowTask(task, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(task.getOwnerUserId());
            if (row == null) {
                continue;
            }
            if ("completed".equals(task.getStatus())) {
                row.put("followCount", (Integer) row.get("followCount") + 1);
                if (isDateTimeInRange(task.getCompletedAt(), sevenDayStart, tomorrow)) {
                    row.put("sevenDayFollowCount", (Integer) row.get("sevenDayFollowCount") + 1);
                }
            }
            if ("pending".equals(task.getStatus()) && task.getDueAt() != null
                    && task.getDueAt().toLocalDate().isBefore(today)) {
                row.put("overdueTaskCount", (Integer) row.get("overdueTaskCount") + 1);
            }
        }
    }

    /**
     * 汇总成员商机总金额和赢单金额，当前按商机负责人归属。
     */
    private void fillBossDashboardOpportunityAmounts(Map<Long, Map<String, Object>> ownerRows,
                                                     List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = ownerRows.get(opportunity.getOwnerUserId());
            if (row == null) {
                continue;
            }
            row.put("opportunityAmountCent", (Long) row.get("opportunityAmountCent") + safeAmountCent(opportunity));
            if ("won".equals(opportunity.getStatus())) {
                row.put("wonAmountCent", (Long) row.get("wonAmountCent") + safeAmountCent(opportunity));
            }
        }
    }

    /**
     * 为老板看板成员排行补充个人目标完成度，未配置个人目标时继续使用租户月目标平均拆解兜底。
     */
    private void fillBossDashboardTargetStats(Map<Long, Map<String, Object>> ownerRows,
                                              List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        if (ownerRows.isEmpty()) {
            return;
        }
        Long monthlyGoalAmountCent = monthlySalesGoalCent(tenantId);
        long fallbackGoal = monthlyGoalAmountCent == null || monthlyGoalAmountCent <= 0
                ? 0L : monthlyGoalAmountCent / ownerRows.size();
        Map<Long, MemberSalesTarget> personalTargets = memberSalesTargetsByOwner(
                tenantId, YearMonth.now().toString(), ownerScope);
        for (Map.Entry<Long, Map<String, Object>> entry : ownerRows.entrySet()) {
            Long ownerUserId = entry.getKey();
            Map<String, Object> row = entry.getValue();
            MemberSalesTarget personalTarget = personalTargets.get(ownerUserId);
            boolean personalTargetConfigured = personalTarget != null;
            long ownerGoal = personalTargetConfigured ? safeTargetAmountCent(personalTarget) : fallbackGoal;
            long monthWonAmountCent = sumMonthWonOpportunityAmount(opportunities, tenantId, ownerUserId);
            int attainmentRate = ownerGoal <= 0 ? 0 : percent(monthWonAmountCent, ownerGoal);
            row.put("monthlyGoalAmountCent", ownerGoal);
            row.put("personalTargetConfigured", personalTargetConfigured);
            row.put("targetAttainmentRate", attainmentRate);
            row.put("targetGapAmountCent", ownerGoal <= 0 ? 0L : Math.max(ownerGoal - monthWonAmountCent, 0L));
            row.put("targetStatus", salesGoalStatus(ownerGoal, attainmentRate));
        }
    }

    /**
     * 判断客户是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerCustomer(Customer customer, Long tenantId, Long ownerScope) {
        return customer != null
                && tenantId.equals(customer.getTenantId())
                && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()));
    }

    /**
     * 过滤当前租户和当前可见负责人范围内的线索，作为转化率统计的可信输入。
     */
    private List<Lead> filterCurrentOwnerLeads(List<Lead> leads, Long tenantId, Long ownerScope) {
        List<Lead> rows = new ArrayList<>();
        for (Lead lead : leads) {
            if (isCurrentOwnerLead(lead, tenantId, ownerScope)) {
                rows.add(lead);
            }
        }
        return rows;
    }

    /**
     * 过滤当前租户和当前可见负责人范围内的客户。
     */
    private List<Customer> filterCurrentOwnerCustomers(List<Customer> customers, Long tenantId, Long ownerScope) {
        List<Customer> rows = new ArrayList<>();
        for (Customer customer : customers) {
            if (isCurrentOwnerCustomer(customer, tenantId, ownerScope)) {
                rows.add(customer);
            }
        }
        return rows;
    }

    /**
     * 过滤当前租户和当前可见负责人范围内的商机。
     */
    private List<Opportunity> filterCurrentOwnerOpportunities(List<Opportunity> opportunities, Long tenantId, Long ownerScope) {
        List<Opportunity> rows = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)) {
                rows.add(opportunity);
            }
        }
        return rows;
    }

    /**
     * 统计已转化线索数量，已转化必须有客户编号，避免仅状态异常导致虚高。
     */
    private int countConvertedLeads(List<Lead> leads) {
        int count = 0;
        for (Lead lead : leads) {
            if ("converted".equals(lead.getStatus()) && lead.getConvertedCustomerId() != null) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计已产生商机的客户数量，同一客户多个商机只计一次。
     */
    private int countOpportunityCustomers(List<Opportunity> opportunities) {
        Set<Long> customerIds = new LinkedHashSet<>();
        for (Opportunity opportunity : opportunities) {
            if (opportunity.getCustomerId() != null) {
                customerIds.add(opportunity.getCustomerId());
            }
        }
        return customerIds.size();
    }

    /**
     * 统计赢单商机数量。
     */
    private int countWonOpportunities(List<Opportunity> opportunities) {
        int count = 0;
        for (Opportunity opportunity : opportunities) {
            if ("won".equals(opportunity.getStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 计算百分比，使用四舍五入整数，避免前端重复处理小数精度。
     */
    private int percent(int numerator, int denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 100.0f / denominator);
    }

    /**
     * 计算金额类百分比，使用 long 口径避免销售目标金额超过 int 范围时被截断。
     */
    private int percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 100.0f / denominator);
    }

    /**
     * 按线索来源聚合转化率，空来源统一归为未标注。
     */
    private List<Map<String, Object>> leadSourceConversionRows(List<Lead> leads) {
        Map<String, int[]> sourceStats = new LinkedHashMap<>();
        for (Lead lead : leads) {
            String source = optionalString(lead.getSource());
            String sourceName = source == null ? "未标注" : source;
            int[] counters = sourceStats.computeIfAbsent(sourceName, key -> new int[] {0, 0});
            counters[0]++;
            if ("converted".equals(lead.getStatus()) && lead.getConvertedCustomerId() != null) {
                counters[1]++;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : sourceStats.entrySet()) {
            int leadCount = entry.getValue()[0];
            int convertedCount = entry.getValue()[1];
            rows.add(row(
                    "source", entry.getKey(),
                    "leadCount", leadCount,
                    "convertedLeadCount", convertedCount,
                    "conversionRate", percent(convertedCount, leadCount)
            ));
        }
        return rows;
    }

    /**
     * 按输单原因聚合商机数量和金额，空原因统一归为未标注，便于老板看板暴露数据质量缺口。
     */
    private List<Map<String, Object>> lossReasonRows(List<Opportunity> opportunities) {
        Map<String, long[]> reasonStats = new LinkedHashMap<>();
        for (Opportunity opportunity : opportunities) {
            if (!"lost".equals(opportunity.getStatus())) {
                continue;
            }
            String reason = normalizeOpportunityLossReason(opportunity.getLossReason());
            String reasonName = reason == null ? "未标注" : reason;
            long[] counters = reasonStats.computeIfAbsent(reasonName, key -> new long[] {0L, 0L});
            counters[0]++;
            counters[1] += safeAmountCent(opportunity);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : reasonStats.entrySet()) {
            rows.add(row(
                    "reason", entry.getKey(),
                    "lostCount", (int) entry.getValue()[0],
                    "amountCent", entry.getValue()[1]
            ));
        }
        return rows;
    }

    /**
     * 规范化线索手机号，去掉常见分隔符后只接受 6 到 20 位数字或前导加号，避免重复检测口径漂移。
     */
    private String normalizeLeadPhone(Object value) {
        String phone = normalizeLeadPhoneForCompare(value);
        if (phone == null) {
            return null;
        }
        if (!phone.matches("^\\+?\\d{6,20}$")) {
            throw new IllegalArgumentException("线索电话格式不正确");
        }
        return phone;
    }

    /**
     * 按重复比较口径清洗手机号，历史脏数据只做分隔符归一，不在读取路径抛出异常。
     */
    private String normalizeLeadPhoneForCompare(Object value) {
        String phone = optionalString(value);
        if (phone == null) {
            return null;
        }
        String normalized = phone.replaceAll("[\\s\\-()]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * 规范化线索邮箱，统一小写并做基础格式校验，避免同一邮箱因大小写被拆成多条线索。
     */
    private String normalizeLeadEmail(Object value) {
        String email = normalizeLeadEmailForCompare(value);
        if (email == null) {
            return null;
        }
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("线索邮箱格式不正确");
        }
        return email;
    }

    /**
     * 按重复比较口径清洗邮箱，读取历史数据时只做小写归一，避免脏数据影响整个列表。
     */
    private String normalizeLeadEmailForCompare(Object value) {
        String email = optionalString(value);
        return email == null ? null : email.toLowerCase();
    }

    /**
     * 规范化客户优先级，空值默认普通，避免旧前端未传字段导致客户创建失败。
     */
    private String normalizeCustomerPriority(Object value) {
        String priority = optionalString(value);
        if (priority == null) {
            return "normal";
        }
        if ("normal".equals(priority) || "high".equals(priority) || "vip".equals(priority)) {
            return priority;
        }
        throw new IllegalArgumentException("客户优先级只能是 normal、high 或 vip");
    }

    /**
     * 规范化客户优先级筛选条件，空筛选不追加 priority 条件，避免默认只查普通客户。
     */
    private String normalizeCustomerPriorityFilter(Object value) {
        String priority = optionalString(value);
        if (priority == null) {
            return null;
        }
        return normalizeCustomerPriority(priority);
    }

    /**
     * 返回客户当前优先级，历史数据为空时按普通客户处理。
     */
    private String customerPriority(Customer customer) {
        String priority = optionalString(customer.getPriority());
        return priority == null ? "normal" : priority;
    }

    /**
     * 将客户优先级转换为中文展示名，列表和详情复用同一口径。
     */
    private String customerPriorityName(String priority) {
        if ("vip".equals(priority)) {
            return "重点客户";
        }
        if ("high".equals(priority)) {
            return "高优先级";
        }
        return "普通客户";
    }

    /**
     * 规范化长期未跟进阈值，限制在 7 到 180 天，防止过小或过大配置让提醒失真。
     */
    private int normalizeStaleCustomerDays(Object value) {
        Integer days = optionalIntValue(value, DEFAULT_STALE_CUSTOMER_DAYS);
        if (days < 7 || days > 180) {
            throw new IllegalArgumentException("长期未跟进阈值必须在 7 到 180 天之间");
        }
        return days;
    }

    /**
     * 规范化月度销售目标金额，0 表示暂不启用目标达成率。
     */
    /**
     * 规范化任务临近截止提醒小时数，避免配置过小或过大导致待办优先级失真。
     */
    private int normalizeDueSoonTaskHours(Object value) {
        Integer hours = optionalIntValue(value, DEFAULT_DUE_SOON_TASK_HOURS);
        if (hours < 1 || hours > 168) {
            throw new IllegalArgumentException("临近任务提醒小时数必须在 1 到 168 之间");
        }
        return hours;
    }

    /**
     * 规范化预计成交临近提醒天数，先作为租户级配置沉淀，后续商机提醒统一复用。
     */
    private int normalizeOpportunityCloseReminderDays(Object value) {
        Integer days = optionalIntValue(value, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS);
        if (days < 1 || days > 60) {
            throw new IllegalArgumentException("预计成交提醒天数必须在 1 到 60 之间");
        }
        return days;
    }

    /**
     * 规范化客户评分权重，单项允许为 0，但三项上限由服务端控制，避免评分被异常配置放大。
     */
    private int normalizeCustomerScoreWeight(Object value, int defaultValue, String fieldName) {
        Integer weight = optionalIntValue(value, defaultValue);
        if (weight < 0 || weight > 100) {
            throw new IllegalArgumentException(fieldName + "必须在 0 到 100 之间");
        }
        return weight;
    }

    private Long normalizeMonthlySalesGoalCent(Object value) {
        Long amount = optionalLongValue(value, 0L);
        if (amount < 0) {
            throw new IllegalArgumentException("月度销售目标不能小于 0");
        }
        return amount;
    }

    /**
     * 规范化成员销售目标金额，0 表示该成员当月暂不启用个人目标。
     */
    private Long normalizeMemberSalesTargetAmountCent(Object value) {
        Long amount = optionalLongValue(value, 0L);
        if (amount < 0) {
            throw new IllegalArgumentException("成员销售目标不能小于 0");
        }
        return amount;
    }

    /**
     * 规范化目标月份，空值默认当前月，显式值必须使用 yyyy-MM 以便唯一键稳定。
     */
    private String normalizeTargetMonth(Object value) {
        String month = optionalString(value);
        if (month == null) {
            return YearMonth.now().toString();
        }
        try {
            return YearMonth.parse(month).toString();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("目标月份格式必须是 yyyy-MM");
        }
    }

    /**
     * 规范化线索状态筛选值，只允许查询系统已知状态，避免任意字段值污染查询语义。
     */
    private String normalizeLeadStatus(String value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("new".equals(status) || "following".equals(status) || "converted".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("线索状态只能是 new、following 或 converted");
    }

    /**
     * 规范化线索编辑状态，转客户必须走独立接口，避免普通编辑绕过联系人沉淀、任务关闭和审计流程。
     */
    private String normalizeEditableLeadStatus(Object value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("new".equals(status) || "following".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("线索编辑状态只能是 new 或 following，转客户请使用转化接口");
    }

    /**
     * 规范化线索池视图，避免前端传入任意视图值影响负责人范围计算。
     */
    private String normalizeLeadViewScope(String value) {
        String scope = optionalString(value);
        if (scope == null) {
            return "team";
        }
        if ("team".equals(scope) || "mine".equals(scope) || "unassigned".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("线索视图只能是 team、mine 或 unassigned");
    }

    /**
     * 规范化重复线索合并维度，缺省保持名称维度兼容旧前端。
     */
    private String normalizeLeadDuplicateType(Object value) {
        String duplicateType = optionalString(value);
        if (duplicateType == null) {
            return "name";
        }
        if ("name".equals(duplicateType) || "phone".equals(duplicateType) || "email".equals(duplicateType)) {
            return duplicateType;
        }
        throw new IllegalArgumentException("重复线索合并维度只能是 name、phone 或 email");
    }

    /**
     * 规范化跟进风险筛选，当前只开放未跟进和逾期未跟进两个销售常用范围。
     */
    private String normalizeLeadFollowScope(String value) {
        String scope = optionalString(value);
        if (scope == null) {
            return null;
        }
        if ("unfollowed".equals(scope) || "overdue".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("线索跟进筛选只能是 unfollowed 或 overdue");
    }

    /**
     * 规范化商机阶段，阶段直接影响销售漏斗统计和赢单金额口径。
     */
    private String normalizeOpportunityStage(Object value) {
        String stage = optionalString(value);
        if (stage == null) {
            return "qualified";
        }
        if ("qualified".equals(stage) || "proposal".equals(stage) || "negotiation".equals(stage)
                || "won".equals(stage) || "lost".equals(stage)) {
            return stage;
        }
        throw new IllegalArgumentException("商机阶段只能是 qualified、proposal、negotiation、won 或 lost");
    }

    /**
     * 规范化可选商机阶段筛选，空值代表查询全部阶段。
     */
    private String normalizeOptionalOpportunityStage(String value) {
        if (optionalString(value) == null) {
            return null;
        }
        return normalizeOpportunityStage(value);
    }

    /**
     * 规范化商机状态筛选，避免任意状态值污染销售预测统计。
     */
    private String normalizeOpportunityStatus(String value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("open".equals(status) || "won".equals(status) || "lost".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("商机状态只能是 open、won 或 lost");
    }

    /**
     * 规范化输单原因，当前允许为空以兼容旧数据，统计时会归入未标注。
     */
    private String normalizeOpportunityLossReason(Object value) {
        String reason = optionalString(value);
        if (reason == null) {
            return null;
        }
        if (reason.length() > 255) {
            throw new IllegalArgumentException("输单原因不能超过 255 个字符");
        }
        return reason;
    }

    /**
     * 规范化跟进任务列表范围，今日任务包含今天及以前未完成任务，逾期和已完成可单独查看。
     */
    private String normalizeFollowTaskScope(String value) {
        String scope = optionalString(value);
        if (scope == null) {
            return "today";
        }
        if ("today".equals(scope) || "overdue".equals(scope) || "completed".equals(scope)
                || "pending".equals(scope) || "closed".equals(scope)) {
            return scope;
        }
        throw new IllegalArgumentException("跟进任务范围只能是 today、overdue、completed、closed 或 pending");
    }

    /**
     * 规范化跟进任务来源对象，manual 任务不接受前端 sourceId 作为业务归属。
     */
    private String normalizeFollowTaskSourceType(Object value) {
        String sourceType = optionalString(value);
        if (sourceType == null) {
            return "manual";
        }
        if ("lead".equals(sourceType) || "customer".equals(sourceType)
                || "opportunity".equals(sourceType) || "manual".equals(sourceType)) {
            return sourceType;
        }
        throw new IllegalArgumentException("跟进任务来源只能是 lead、customer、opportunity 或 manual");
    }

    /**
     * 规范化自定义自动化触发类型，当前只开放可明确映射到销售流程的规则。
     */
    private String normalizeAutomationTriggerType(Object value) {
        String triggerType = stringValue(value, "自动化触发类型不能为空");
        if ("lead_overdue".equals(triggerType) || "customer_inactive".equals(triggerType)
                || "opportunity_stage_changed".equals(triggerType)) {
            return triggerType;
        }
        throw new IllegalArgumentException("自动化触发类型无效");
    }

    /**
     * 规范化自定义自动化动作类型，避免前端传入未实现动作导致后台执行不可控。
     */
    private String normalizeAutomationActionType(Object value) {
        String actionType = stringValue(value, "自动化动作类型不能为空");
        if ("create_follow_task".equals(actionType) || "notify_owner".equals(actionType)) {
            return actionType;
        }
        throw new IllegalArgumentException("自动化动作类型无效");
    }

    /**
     * 根据商机阶段推导商机状态，赢单和输单视为关闭，其余阶段仍在推进中。
     */
    private String opportunityStatusForStage(String stage) {
        if ("won".equals(stage)) {
            return "won";
        }
        if ("lost".equals(stage)) {
            return "lost";
        }
        return "open";
    }

    /**
     * 将商机阶段转换为中文名称，前端和导出展示统一复用该口径。
     */
    private String opportunityStageName(String stage) {
        if ("qualified".equals(stage)) {
            return "需求确认";
        }
        if ("proposal".equals(stage)) {
            return "报价方案";
        }
        if ("negotiation".equals(stage)) {
            return "谈判推进";
        }
        if ("won".equals(stage)) {
            return "赢单";
        }
        if ("lost".equals(stage)) {
            return "输单";
        }
        return "未知阶段";
    }

    /**
     * 读取可选日期，商机预计成交日期允许为空但格式必须稳定。
     */
    private LocalDate optionalLocalDate(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选日期时间，下次跟进时间用于今日待办和逾期统计。
     */
    private LocalDateTime optionalLocalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 规范化线索跟进类型，只允许写入系统可识别的沟通方式，避免列表筛选和统计口径失真。
     */
    private String normalizeLeadFollowType(Object value) {
        String followType = optionalString(value);
        if (followType == null) {
            return "note";
        }
        if ("note".equals(followType) || "phone".equals(followType)
                || "wechat".equals(followType) || "meeting".equals(followType)) {
            return followType;
        }
        throw new IllegalArgumentException("跟进类型只能是 note、phone、wechat 或 meeting");
    }

    /**
     * 拼接批量状态变更用户编号，便于平台审计追踪本次影响范围。
     */
    private String joinUserIds(List<Long> userIds) {
        return userIds.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
