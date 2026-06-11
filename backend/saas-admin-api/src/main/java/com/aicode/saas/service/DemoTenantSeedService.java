package com.aicode.saas.service;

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
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * 演示租户种子服务，将前端企业后台演示账号初始化到真实用户、租户、成员和订阅表。
 */
@Component
public class DemoTenantSeedService implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoTenantSeedService.class);
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key)\\s*=\\s*[^\\s&;]+",
            Pattern.CASE_INSENSITIVE);
    private final PasswordEncoder passwordEncoder;
    private final UserAccountMapper userAccountMapper;
    private final TenantMapper tenantMapper;
    private final TenantMemberMapper tenantMemberMapper;
    private final SubscriptionMapper subscriptionMapper;
    private final LeadMapper leadMapper;
    private final CustomerMapper customerMapper;
    private final ContactMapper contactMapper;
    private final OpportunityMapper opportunityMapper;
    private final FollowTaskMapper followTaskMapper;
    @Autowired(required = false)
    private OrderMapper orderMapper;
    @Autowired(required = false)
    private PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    @Autowired(required = false)
    private RefundRecordMapper refundRecordMapper;
    @Autowired(required = false)
    private ProductMapper productMapper;
    @Autowired(required = false)
    private QuoteMapper quoteMapper;
    @Autowired(required = false)
    private ContractMapper contractMapper;
    @Autowired(required = false)
    private ApprovalDefinitionMapper approvalDefinitionMapper;
    @Autowired(required = false)
    private CustomerLifecycleHistoryMapper customerLifecycleHistoryMapper;
    @Autowired(required = false)
    private ImportMappingTemplateMapper importMappingTemplateMapper;
    @Autowired(required = false)
    private MemberSalesTargetMapper memberSalesTargetMapper;
    @Autowired(required = false)
    private NotificationMapper notificationMapper;
    @Autowired(required = false)
    private DataSourceProperties dataSourceProperties;
    private final AtomicBoolean seedCompleted = new AtomicBoolean(false);
    private final AtomicBoolean seedRunning = new AtomicBoolean(false);
    private final AtomicReference<String> seedHealthStatus = new AtomicReference<>("UNKNOWN");
    private final AtomicReference<String> lastFailureType = new AtomicReference<>("UNKNOWN");
    private final AtomicReference<String> lastFailureAt = new AtomicReference<>("UNKNOWN");
    private final TenantSqlScopeExecutor tenantSqlScopeExecutor = new TenantSqlScopeExecutor();
    private final boolean seedEnabled;
    private final String defaultPassword;
    private final String platformAdminEmail = "platform-admin@example.com";
    private final List<DemoTenantSpec> demoTenants = Arrays.asList(
            new DemoTenantSpec("星河科技", "SaaS 软件", "1-10人", "林一", "tenant-free@example.com", "free"),
            new DemoTenantSpec("北辰咨询", "企业咨询", "11-50人", "周航", "tenant-basic@example.com", "basic"),
            new DemoTenantSpec("云帆贸易", "进出口贸易", "51-200人", "陈舟", "tenant-pro@example.com", "professional")
    );

    /**
     * 注入演示种子所需 Mapper 和密码编码器，开关与默认密码由本地演示配置控制。
     */
    public DemoTenantSeedService(PasswordEncoder passwordEncoder,
                                 UserAccountMapper userAccountMapper,
                                 TenantMapper tenantMapper,
                                 TenantMemberMapper tenantMemberMapper,
                                 SubscriptionMapper subscriptionMapper,
                                 LeadMapper leadMapper,
                                 CustomerMapper customerMapper,
                                 ContactMapper contactMapper,
                                 OpportunityMapper opportunityMapper,
                                 FollowTaskMapper followTaskMapper,
                                 @Value("${saas.demo.seed.enabled:false}") boolean seedEnabled,
                                 @Value("${saas.demo.seed.default-password:}") String defaultPassword) {
        this.passwordEncoder = passwordEncoder;
        this.userAccountMapper = userAccountMapper;
        this.tenantMapper = tenantMapper;
        this.tenantMemberMapper = tenantMemberMapper;
        this.subscriptionMapper = subscriptionMapper;
        this.leadMapper = leadMapper;
        this.customerMapper = customerMapper;
        this.contactMapper = contactMapper;
        this.opportunityMapper = opportunityMapper;
        this.followTaskMapper = followTaskMapper;
        this.seedEnabled = seedEnabled;
        this.defaultPassword = defaultPassword;
        this.seedHealthStatus.set(seedEnabled ? "PENDING" : "DISABLED");
    }

    /**
     * 应用启动后按配置初始化演示企业；初始化失败只记录类型和摘要，避免影响真实环境排障。
     */
    @Override
    public void run(ApplicationArguments args) {
        seedDemoTenantsIfNecessary();
    }

    /**
     * 数据库可能晚于后端启动完成，本地演示种子会短周期重试直到成功写入一次。
     */
    @Scheduled(fixedDelayString = "${saas.demo.seed.retry-delay-ms:30000}",
            initialDelayString = "${saas.demo.seed.retry-initial-delay-ms:30000}")
    public void retryDemoSeed() {
        seedDemoTenantsIfNecessary();
    }

    /**
     * 按配置和运行状态保护演示种子初始化，保证并发调度不会重复执行。
     */
    private void seedDemoTenantsIfNecessary() {
        if (!seedEnabled) {
            return;
        }
        if (seedCompleted.get() || !seedRunning.compareAndSet(false, true)) {
            return;
        }
        try {
            seedHealthStatus.set("RUNNING");
            seedDemoTenantsWhenDatabaseReady();
        } finally {
            seedRunning.set(false);
        }
    }

    /**
     * 数据库连通后才执行真实种子写入，成功后停止后续重试。
     */
    private void seedDemoTenantsWhenDatabaseReady() {
        if (!isDemoSeedDatabaseReachable()) {
            seedHealthStatus.set("WAITING_DATABASE");
            return;
        }
        try {
            // 演示种子需要创建多个固定租户，必须通过统一执行器声明跨租户原因。
            tenantSqlScopeExecutor.withBypass("demo-seed", this::seedDemoTenants);
            seedCompleted.set(true);
            seedHealthStatus.set("UP");
            lastFailureType.set("UNKNOWN");
            lastFailureAt.set("UNKNOWN");
        } catch (RuntimeException ex) {
            recordSeedFailure(ex);
        }
    }

    /**
     * 返回演示种子非敏感健康快照，供生产健康接口识别可选初始化失败而不暴露配置或异常详情。
     */
    public Map<String, Object> healthSnapshot() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("enabled", seedEnabled);
        snapshot.put("status", seedHealthStatus.get());
        snapshot.put("completed", seedCompleted.get());
        snapshot.put("running", seedRunning.get());
        snapshot.put("lastFailureType", lastFailureType.get());
        snapshot.put("lastFailureAt", lastFailureAt.get());
        return snapshot;
    }

    /**
     * 记录演示种子失败状态和脱敏堆栈，保留代码位置但移除原异常消息及原因链。
     */
    private void recordSeedFailure(Throwable error) {
        String errorType = error == null ? "UnknownFailure" : error.getClass().getSimpleName();
        seedHealthStatus.set("FAILED");
        lastFailureType.set(errorType);
        lastFailureAt.set(LocalDateTime.now().toString());
        RuntimeException sanitizedError = new RuntimeException("演示租户种子初始化失败: errorType=" + errorType);
        if (error != null) {
            sanitizedError.setStackTrace(error.getStackTrace());
        }
        log.warn("演示租户种子初始化失败: errorType={}, message={}",
                errorType, sanitizeErrorMessage(error == null ? null : error.getMessage()), sanitizedError);
    }

    /**
     * 种子数据只服务本地演示，数据库不可用时提前跳过，避免启动阶段输出 Hikari/MyBatis 整段连接栈。
     */
    private boolean isDemoSeedDatabaseReachable() {
        if (dataSourceProperties == null || dataSourceProperties.getUrl() == null
                || dataSourceProperties.getUrl().trim().isEmpty()) {
            return true;
        }
        Properties properties = new Properties();
        if (dataSourceProperties.getUsername() != null) {
            properties.setProperty("user", dataSourceProperties.getUsername());
        }
        if (dataSourceProperties.getPassword() != null) {
            properties.setProperty("password", dataSourceProperties.getPassword());
        }
        DriverManager.setLoginTimeout(2);
        try (Connection ignored = DriverManager.getConnection(dataSourceProperties.getUrl(), properties)) {
            return true;
        } catch (SQLException ex) {
            recordSeedFailure(ex);
            seedHealthStatus.set("WAITING_DATABASE");
            return false;
        }
    }

    /**
     * 幂等初始化三组演示企业账号，每组写入 owner 用户、企业、成员关系和不同套餐订阅。
     */
    @Transactional
    public void seedDemoTenants() {
        if (defaultPassword == null || defaultPassword.trim().isEmpty()) {
            throw new IllegalStateException("演示账号默认密码未配置");
        }
        ensurePlatformAdmin();
        for (DemoTenantSpec spec : demoTenants) {
            UserAccount owner = ensureOwnerAccount(spec);
            Tenant tenant = ensureTenant(spec);
            ensureOwnerMember(tenant.getId(), owner.getId());
            ensureDemoTeamMembers(spec, tenant.getId());
            ensureSubscription(tenant.getId(), spec.planCode);
            ensureProfessionalLeads(spec, tenant.getId(), owner.getId());
            ensureDemoProducts(spec, tenant.getId());
            ensureDemoImportTemplates(tenant.getId(), owner.getId());
            ensureDemoSalesTargets(spec, tenant.getId(), owner.getId());
            ensureDemoApprovalDefinitions(tenant.getId(), owner.getId());
            ensureDemoCrmSamples(spec, tenant.getId(), owner.getId());
            ensureDemoBillingSamples(spec, tenant.getId());
        }
    }

    /**
     * 确保平台演示管理员也来自真实用户表，登录链路不再依赖内存兜底账号。
     */
    private void ensurePlatformAdmin() {
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>()
                .eq("email", platformAdminEmail));
        if (account != null) {
            repairDemoAccount(account, "platform", "platform_admin");
            return;
        }
        UserAccount created = new UserAccount(null, "平台管理员", platformAdminEmail, passwordEncoder.encode(defaultPassword));
        created.changeIdentity("platform", "platform_admin");
        userAccountMapper.insert(created);
        requireGeneratedId(created.getId(), "平台演示用户账号ID未回填");
    }

    /**
     * 按邮箱查找或创建租户 owner 账号，密码只写入 BCrypt 摘要。
     */
    private UserAccount ensureOwnerAccount(DemoTenantSpec spec) {
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>()
                .eq("email", spec.email));
        if (account != null) {
            repairDemoAccount(account, "tenant", "owner");
            return account;
        }
        UserAccount created = new UserAccount(null, spec.ownerName, spec.email, passwordEncoder.encode(defaultPassword));
        created.changeIdentity("tenant", "owner");
        userAccountMapper.insert(created);
        requireGeneratedId(created.getId(), "演示用户账号ID未回填");
        return created;
    }

    /**
     * 按企业名称查找或创建演示租户，并补充行业、规模和联系人等前端展示资料。
     */
    private Tenant ensureTenant(DemoTenantSpec spec) {
        Tenant tenant = tenantMapper.selectOne(new QueryWrapper<Tenant>()
                .eq("name", spec.tenantName));
        if (tenant != null) {
            repairDemoTenant(tenant);
            return tenant;
        }
        Tenant created = new Tenant(null, spec.tenantName);
        created.updateProfile(spec.tenantName, spec.industry, spec.companySize, spec.ownerName,
                null, spec.email, null);
        tenantMapper.insert(created);
        requireGeneratedId(created.getId(), "演示企业租户ID未回填");
        return created;
    }

    /**
     * 确保演示账号与企业存在 owner 成员关系，避免登录后无法进入企业后台。
     */
    private void ensureOwnerMember(Long tenantId, Long userId) {
        TenantMember member = tenantMemberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId));
        if (member != null) {
            repairOwnerMember(member);
            return;
        }
        tenantMemberMapper.insert(new TenantMember(null, tenantId, userId, "owner"));
    }

    /**
     * 按套餐初始化演示团队成员，成员管理页面必须来自 sys_user 和 tenant_member 的真实记录。
     */
    private void ensureDemoTeamMembers(DemoTenantSpec spec, Long tenantId) {
        for (DemoTeamMemberSpec memberSpec : demoTeamMemberSpecs(spec.planCode)) {
            UserAccount account = ensureDemoMemberAccount(memberSpec);
            ensureDemoMemberRelation(tenantId, account.getId(), memberSpec.roleCode);
        }
    }

    /**
     * 按邮箱幂等创建演示成员账号，账号身份和密码摘要统一修复到可登录的租户用户。
     */
    private UserAccount ensureDemoMemberAccount(DemoTeamMemberSpec spec) {
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>()
                .eq("email", spec.email));
        if (account != null) {
            repairDemoAccount(account, "tenant", spec.roleCode);
            return account;
        }
        UserAccount created = new UserAccount(null, spec.name, spec.email, passwordEncoder.encode(defaultPassword));
        created.changeIdentity("tenant", spec.roleCode);
        userAccountMapper.insert(created);
        requireGeneratedId(created.getId(), "演示团队成员账号ID未回填");
        return created;
    }

    /**
     * 按租户和用户幂等创建成员关系，保证重复启动不会制造重复团队成员。
     */
    private void ensureDemoMemberRelation(Long tenantId, Long userId, String roleCode) {
        TenantMember member = tenantMemberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId));
        if (member != null) {
            repairDemoMember(member, roleCode);
            return;
        }
        tenantMemberMapper.insert(new TenantMember(null, tenantId, userId, roleCode));
    }

    /**
     * 修复旧库中已存在的演示账号关键登录字段，避免 DB-only 认证被旧密码、停用状态或旧身份阻断。
     */
    private void repairDemoAccount(UserAccount account, String userType, String roleCode) {
        boolean changed = false;
        if (!passwordEncoder.matches(defaultPassword, account.getPasswordHash())) {
            account.resetPasswordHash(passwordEncoder.encode(defaultPassword));
            changed = true;
        }
        if (!Objects.equals(userType, account.getUserType()) || !Objects.equals(roleCode, account.getRoleCode())) {
            account.changeIdentity(userType, roleCode);
            changed = true;
        }
        if (!"active".equals(account.getStatus())) {
            account.changeStatus("active");
            changed = true;
        }
        if (changed) {
            userAccountMapper.updateById(account);
        }
    }

    /**
     * 修复演示租户状态，确保演示账号所在企业不会因旧数据停用而无法进入租户后台。
     */
    private void repairDemoTenant(Tenant tenant) {
        if (!"active".equals(tenant.getStatus())) {
            tenant.changeStatus("active", null);
            tenantMapper.updateById(tenant);
        }
    }

    /**
     * 修复演示 owner 成员关系，登录态中的租户角色必须来自 active 成员记录。
     */
    private void repairOwnerMember(TenantMember member) {
        boolean changed = false;
        if (!"owner".equals(member.getRoleCode())) {
            member.changeRole("owner");
            changed = true;
        }
        if (!"active".equals(member.getStatus())) {
            member.changeStatus("active");
            changed = true;
        }
        if (changed) {
            tenantMemberMapper.updateById(member);
        }
    }

    /**
     * 修复演示普通成员关系，保留其业务角色并恢复 active 状态，避免成员管理页缺少可操作样例。
     */
    private void repairDemoMember(TenantMember member, String roleCode) {
        boolean changed = false;
        if (!Objects.equals(roleCode, member.getRoleCode())) {
            member.changeRole(roleCode);
            changed = true;
        }
        if (!"active".equals(member.getStatus())) {
            member.changeStatus("active");
            changed = true;
        }
        if (changed) {
            tenantMemberMapper.updateById(member);
        }
    }

    /**
     * 确保演示企业拥有当前订阅；已有订阅不覆盖，避免启动时改写人工演示状态。
     */
    private void ensureSubscription(Long tenantId, String planCode) {
        Subscription subscription = subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId));
        if (subscription != null) {
            return;
        }
        subscriptionMapper.insert(new Subscription(null, tenantId, planCode, "demo_seed"));
    }

    /**
     * 根据套餐返回演示团队成员组合，免费版控制在 owner 加两名成员的容量范围内。
     */
    private List<DemoTeamMemberSpec> demoTeamMemberSpecs(String planCode) {
        if ("professional".equals(planCode)) {
            return Arrays.asList(
                    new DemoTeamMemberSpec("云帆销售主管", "demo-pro-admin@example.com", "admin"),
                    new DemoTeamMemberSpec("云帆华东销售", "demo-pro-east@example.com", "member"),
                    new DemoTeamMemberSpec("云帆华南销售", "demo-pro-south@example.com", "member"),
                    new DemoTeamMemberSpec("云帆售前顾问", "demo-pro-presales@example.com", "member")
            );
        }
        if ("basic".equals(planCode)) {
            return Arrays.asList(
                    new DemoTeamMemberSpec("北辰销售主管", "demo-basic-admin@example.com", "admin"),
                    new DemoTeamMemberSpec("北辰客户经理", "demo-basic-sales@example.com", "member"),
                    new DemoTeamMemberSpec("北辰交付顾问", "demo-basic-consultant@example.com", "member")
            );
        }
        return Arrays.asList(
                new DemoTeamMemberSpec("星河销售主管", "demo-free-admin@example.com", "admin"),
                new DemoTeamMemberSpec("星河客户经理", "demo-free-sales@example.com", "member")
        );
    }

    /**
     * 为专业版演示企业写入真实线索表数据，保证线索管理页面展示来自数据库而不是前端或内存模拟。
     */
    private void ensureProfessionalLeads(DemoTenantSpec spec, Long tenantId, Long ownerUserId) {
        if (!"professional".equals(spec.planCode)) {
            return;
        }
        for (DemoLeadSpec leadSpec : professionalLeadSpecs()) {
            ensureLead(tenantId, ownerUserId, leadSpec);
        }
    }

    /**
     * 按租户和线索名称做幂等检查，避免应用多次启动后重复污染专业版线索池。
     */
    private void ensureLead(Long tenantId, Long ownerUserId, DemoLeadSpec spec) {
        Long existingCount = leadMapper.selectCount(new QueryWrapper<Lead>()
                .eq("tenant_id", tenantId)
                .eq("name", spec.name));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        leadMapper.insert(new Lead(null, tenantId, spec.name, spec.source, ownerUserId));
    }

    /**
     * 集中维护专业版线索样例，覆盖官网、展会、广告、转介绍等真实销售来源。
     */
    private List<DemoLeadSpec> professionalLeadSpecs() {
        return Arrays.asList(
                new DemoLeadSpec("上海海越进出口有限公司", "官网表单"),
                new DemoLeadSpec("杭州启明供应链管理有限公司", "展会名片"),
                new DemoLeadSpec("深圳远帆电子商务有限公司", "广告投放"),
                new DemoLeadSpec("苏州德润精密制造有限公司", "老客户推荐"),
                new DemoLeadSpec("宁波港联物流有限公司", "电话咨询"),
                new DemoLeadSpec("广州华贸食品有限公司", "官网表单"),
                new DemoLeadSpec("青岛远洋设备有限公司", "行业活动"),
                new DemoLeadSpec("厦门森合家居有限公司", "转介绍"),
                new DemoLeadSpec("成都锦程商贸有限公司", "广告投放"),
                new DemoLeadSpec("天津北方化工设备有限公司", "展会名片"),
                new DemoLeadSpec("武汉云启软件有限公司", "内容获客"),
                new DemoLeadSpec("佛山南粤建材有限公司", "电话咨询"),
                new DemoLeadSpec("南京科达医疗器械有限公司", "官网表单"),
                new DemoLeadSpec("郑州中原农产品有限公司", "行业活动"),
                new DemoLeadSpec("重庆山城机电有限公司", "老客户推荐")
        );
    }

    /**
     * 为每个演示企业写入客户、联系人、商机和跟进任务样例，确保不同套餐登录后不是空业务页面。
     */
    private void ensureDemoCrmSamples(DemoTenantSpec spec, Long tenantId, Long ownerUserId) {
        boolean commercialAnchorCreated = false;
        for (DemoCustomerSpec customerSpec : demoCustomerSpecs(spec.planCode)) {
            Customer customer = ensureCustomer(tenantId, ownerUserId, customerSpec);
            if (customer.getId() == null) {
                continue;
            }
            ensureContact(tenantId, customer.getId(), customerSpec);
            Opportunity opportunity = ensureOpportunity(tenantId, customer.getId(), ownerUserId, customerSpec);
            FollowTask followTask = ensureFollowTask(tenantId, customer.getId(), ownerUserId, customerSpec);
            ensureDemoNotifications(tenantId, ownerUserId, customer, opportunity, followTask, customerSpec);
            ensureCustomerLifecycleHistory(tenantId, ownerUserId, customer, customerSpec);
            if (!commercialAnchorCreated && opportunity != null && opportunity.getId() != null) {
                ensureDemoQuoteAndContract(tenantId, customer.getId(), opportunity.getId(), ownerUserId,
                        customerSpec);
                commercialAnchorCreated = true;
            }
        }
    }

    /**
     * 按租户和客户名称幂等写入演示客户，客户编号用于后续联系人、商机和任务绑定。
     */
    private Customer ensureCustomer(Long tenantId, Long ownerUserId, DemoCustomerSpec spec) {
        Customer existing = customerMapper.selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("name", spec.customerName));
        if (existing != null) {
            repairDemoCustomerPriority(existing, spec.priority);
            return existing;
        }
        Customer created = new Customer(null, tenantId, spec.customerName, ownerUserId, null, spec.contactName);
        created.updatePriority(spec.priority);
        customerMapper.insert(created);
        return created;
    }

    /**
     * 幂等修复演示客户优先级，保证销售工作台重点客户摘要始终能读取真实落库样例。
     */
    private void repairDemoCustomerPriority(Customer customer, String priority) {
        if (!Objects.equals(customer.getPriority(), priority)) {
            customer.updatePriority(priority);
            customerMapper.updateById(customer);
        }
    }

    /**
     * 为演示客户写入主要联系人，幂等条件绑定租户、客户和联系人姓名。
     */
    private void ensureContact(Long tenantId, Long customerId, DemoCustomerSpec spec) {
        Long existingCount = contactMapper.selectCount(new QueryWrapper<Contact>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("name", spec.contactName));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        contactMapper.insert(new Contact(null, tenantId, customerId, spec.contactName,
                spec.contactTitle, spec.contactPhone, spec.contactEmail, true));
    }

    /**
     * 为演示客户写入销售商机，专业版包含赢单和输单以支撑老板看板统计。
     */
    private Opportunity ensureOpportunity(Long tenantId, Long customerId, Long ownerUserId, DemoCustomerSpec spec) {
        Opportunity existing = opportunityMapper.selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("name", spec.opportunityName));
        if (existing != null) {
            return existing;
        }
        Opportunity opportunity = new Opportunity(null, tenantId, customerId, spec.opportunityName, ownerUserId,
                spec.amountCent, spec.stage, LocalDate.now().plusDays(spec.expectedCloseDays),
                LocalDateTime.now().plusDays(spec.followDueDays));
        if ("won".equals(spec.status)) {
            opportunity.changeStage("won", "won");
        } else if ("lost".equals(spec.status)) {
            opportunity.changeStage("lost", "lost", spec.lossReason);
        }
        opportunityMapper.insert(opportunity);
        return opportunity;
    }

    /**
     * 为演示客户写入跟进任务，包含待处理和已完成任务以支撑今日待办与老板看板过程指标。
     */
    private FollowTask ensureFollowTask(Long tenantId, Long customerId, Long ownerUserId, DemoCustomerSpec spec) {
        FollowTask existing = followTaskMapper.selectOne(new QueryWrapper<FollowTask>()
                .eq("tenant_id", tenantId)
                .eq("source_type", "customer")
                .eq("source_id", customerId)
                .eq("title", spec.taskTitle));
        if (existing != null) {
            return existing;
        }
        FollowTask task = new FollowTask(null, tenantId, ownerUserId, "customer", customerId,
                spec.taskTitle, spec.taskContent, LocalDateTime.now().plusDays(spec.followDueDays));
        applyDemoFollowTaskStatus(task, spec);
        followTaskMapper.insert(task);
        return task;
    }

    /**
     * 为演示 CRM 样例写入站内通知，通知来源必须指向已落库的客户、商机或跟进任务。
     */
    private void ensureDemoNotifications(Long tenantId, Long ownerUserId, Customer customer,
                                         Opportunity opportunity, FollowTask followTask,
                                         DemoCustomerSpec spec) {
        if (notificationMapper == null) {
            return;
        }
        if (customer != null && customer.getId() != null
                && ("vip".equals(spec.priority) || "high".equals(spec.priority))) {
            ensureDemoNotification(tenantId, ownerUserId, "priority_customer",
                    "重点客户需要关注", "客户 " + spec.customerName + " 已进入重点客户池",
                    "customer", customer.getId(), false);
        }
        if (followTask != null && followTask.getId() != null && "pending".equals(followTask.getStatus())) {
            boolean overdue = followTask.getDueAt() != null && followTask.getDueAt().isBefore(LocalDateTime.now());
            ensureDemoNotification(tenantId, ownerUserId, overdue ? "task_overdue" : "task_due_soon",
                    overdue ? "跟进任务已逾期" : "跟进任务即将到期",
                    (overdue ? "逾期任务：" : "即将到期任务：") + followTask.getTitle(),
                    "follow_task", followTask.getId(), false);
        }
        if (opportunity != null && opportunity.getId() != null
                && ("won".equals(spec.status) || "lost".equals(spec.status))) {
            ensureDemoNotification(tenantId, ownerUserId, "opportunity_stage_changed",
                    "商机阶段已更新", "商机 " + spec.opportunityName + " 已更新为 " + spec.stage,
                    "opportunity", opportunity.getId(), "won".equals(spec.status));
        }
    }

    /**
     * 按租户、接收人、通知类型和来源对象幂等写入演示通知，避免重复启动污染通知中心。
     */
    private void ensureDemoNotification(Long tenantId, Long recipientUserId, String notificationType,
                                        String title, String content, String sourceType, Long sourceId,
                                        boolean read) {
        Long existingCount = notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("tenant_id", tenantId)
                .eq("recipient_user_id", recipientUserId)
                .eq("notification_type", notificationType)
                .eq("source_type", sourceType)
                .eq("source_id", sourceId));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        Notification notification = new Notification(null, tenantId, recipientUserId,
                notificationType, title, content, sourceType, sourceId);
        if (read) {
            notification.markRead(LocalDateTime.now().minusDays(1));
        }
        notificationMapper.insert(notification);
    }

    /**
     * 根据演示场景设置任务状态和时间，覆盖今日、逾期、待办、已完成和已关闭分类。
     */
    private void applyDemoFollowTaskStatus(FollowTask task, DemoCustomerSpec spec) {
        if ("completed".equals(spec.taskStatus)) {
            task.complete(LocalDateTime.now().minusDays(spec.completedDaysAgo));
            return;
        }
        if ("closed".equals(spec.taskStatus)) {
            task.close(LocalDateTime.now().minusDays(1));
        }
    }

    /**
     * 为每个演示企业写入产品目录样例，报价和合同演示不依赖真实支付或外部系统。
     */
    private void ensureDemoProducts(DemoTenantSpec spec, Long tenantId) {
        if (productMapper == null) {
            return;
        }
        ensureDemoProduct(tenantId, spec.planCode + "-crm-suite", "CRM 标准实施包", "service", 680000L,
                "套", "演示用服务目录，支撑报价和商机明细配置");
        ensureDemoProduct(tenantId, spec.planCode + "-success-retainer", "客户成功顾问包", "service", 180000L,
                "月", "演示用续约和增购服务，不承诺真实外部沟通集成");
    }

    /**
     * 按租户和产品编码幂等写入产品样例，避免重复启动造成产品目录污染。
     */
    private void ensureDemoProduct(Long tenantId, String productCode, String name, String productType,
                                   Long priceCent, String unit, String description) {
        Long existingCount = productMapper.selectCount(new QueryWrapper<Product>()
                .eq("tenant_id", tenantId)
                .eq("product_code", productCode));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        productMapper.insert(new Product(null, tenantId, name, productCode, productType,
                priceCent, unit, "active", description));
    }

    /**
     * 为演示企业写入导入字段映射模板，支撑数据迁移治理页面的真实样例。
     */
    private void ensureDemoImportTemplates(Long tenantId, Long ownerUserId) {
        if (importMappingTemplateMapper == null) {
            return;
        }
        ensureDemoImportTemplate(tenantId, ownerUserId, "customer", "客户迁移标准模板",
                "{\"客户名称\":\"name\",\"联系人\":\"contactName\",\"行业\":\"industry\",\"地区\":\"region\"}");
        ensureDemoImportTemplate(tenantId, ownerUserId, "opportunity", "商机迁移标准模板",
                "{\"商机名称\":\"name\",\"预计金额\":\"amountCent\",\"阶段\":\"stage\",\"预计成交\":\"expectedCloseDate\"}");
    }

    /**
     * 按租户、对象类型和模板名称幂等写入导入模板样例。
     */
    private void ensureDemoImportTemplate(Long tenantId, Long ownerUserId, String objectType,
                                          String templateName, String mappingJson) {
        Long existingCount = importMappingTemplateMapper.selectCount(new QueryWrapper<ImportMappingTemplate>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("template_name", templateName));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        importMappingTemplateMapper.insert(new ImportMappingTemplate(null, tenantId, objectType,
                templateName, mappingJson, ownerUserId));
    }

    /**
     * 为演示企业写入月、季、年销售目标样例，支撑工作台和报表目标达成演示。
     */
    private void ensureDemoSalesTargets(DemoTenantSpec spec, Long tenantId, Long ownerUserId) {
        if (memberSalesTargetMapper == null) {
            return;
        }
        String year = String.valueOf(LocalDate.now().getYear());
        int quarter = (LocalDate.now().getMonthValue() - 1) / 3 + 1;
        long baseAmount = "professional".equals(spec.planCode) ? 9000000L : ("basic".equals(spec.planCode) ? 1800000L : 200000L);
        ensureDemoSalesTarget(tenantId, ownerUserId, "month", java.time.YearMonth.now().toString(), baseAmount);
        ensureDemoSalesTarget(tenantId, ownerUserId, "quarter", year + "-Q" + quarter, baseAmount * 3);
        ensureDemoSalesTarget(tenantId, ownerUserId, "year", year, baseAmount * 12);
    }

    /**
     * 按租户、成员和周期幂等写入目标样例，保留人工维护过的目标。
     */
    private void ensureDemoSalesTarget(Long tenantId, Long ownerUserId, String periodType,
                                       String periodKey, long amountCent) {
        Long existingCount = memberSalesTargetMapper.selectCount(new QueryWrapper<MemberSalesTarget>()
                .eq("tenant_id", tenantId)
                .eq("owner_user_id", ownerUserId)
                .eq("target_period_type", periodType)
                .eq("target_period_key", periodKey));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        memberSalesTargetMapper.insert(new MemberSalesTarget(null, tenantId, ownerUserId,
                periodType, periodKey, amountCent, ownerUserId));
    }

    /**
     * 为演示企业写入审批定义样例，支撑报价、合同、客户转移和批量操作的管控演示。
     */
    private void ensureDemoApprovalDefinitions(Long tenantId, Long ownerUserId) {
        if (approvalDefinitionMapper == null) {
            return;
        }
        ensureDemoApprovalDefinition(tenantId, ownerUserId, "quote", "报价审批", "sales_manager");
        ensureDemoApprovalDefinition(tenantId, ownerUserId, "contract", "合同审批", "sales_manager");
        ensureDemoApprovalDefinition(tenantId, ownerUserId, "customer_transfer", "客户转移审批", "tenant_admin");
        ensureDemoApprovalDefinition(tenantId, ownerUserId, "bulk_operation", "批量操作审批", "tenant_admin");
    }

    /**
     * 按租户、对象类型和定义名称幂等写入审批定义，避免演示环境重复启动生成重复规则。
     */
    private void ensureDemoApprovalDefinition(Long tenantId, Long ownerUserId, String objectType,
                                              String definitionName, String approverRoleCode) {
        Long existingCount = approvalDefinitionMapper.selectCount(new QueryWrapper<ApprovalDefinition>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("definition_name", definitionName));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        approvalDefinitionMapper.insert(new ApprovalDefinition(null, tenantId, objectType,
                definitionName, approverRoleCode, true, ownerUserId));
    }

    /**
     * 为演示客户写入生命周期历史，客户 360 页面可以展示真实阶段流转轨迹。
     */
    private void ensureCustomerLifecycleHistory(Long tenantId, Long actorUserId, Customer customer,
                                                DemoCustomerSpec spec) {
        if (customerLifecycleHistoryMapper == null) {
            return;
        }
        customer.updateProfile("SaaS 软件", "华东", "51-200人", "direct",
                lifecycleStageForSpec(spec), "demo_seed", LocalDateTime.now().minusDays(30),
                "lost".equals(spec.status) ? "risk" : "healthy");
        customerMapper.updateById(customer);
        Long existingCount = customerLifecycleHistoryMapper.selectCount(new QueryWrapper<CustomerLifecycleHistory>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customer.getId())
                .eq("to_stage", customer.getLifecycleStage()));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        customerLifecycleHistoryMapper.insert(new CustomerLifecycleHistory(null, tenantId, customer.getId(),
                "new", customer.getLifecycleStage(), actorUserId, "演示数据初始化生命周期"));
    }

    /**
     * 根据演示商机状态派生客户生命周期阶段，支撑客户 360 和报表筛选样例。
     */
    private String lifecycleStageForSpec(DemoCustomerSpec spec) {
        if ("won".equals(spec.status)) {
            return "active";
        }
        if ("lost".equals(spec.status)) {
            return "at_risk";
        }
        return "prospect";
    }

    /**
     * 为每个演示租户生成一组报价和合同样例，合同记录只作为 CRM 对象，不接真实收款。
     */
    private void ensureDemoQuoteAndContract(Long tenantId, Long customerId, Long opportunityId,
                                            Long ownerUserId, DemoCustomerSpec spec) {
        if (quoteMapper == null || contractMapper == null) {
            return;
        }
        String suffix = String.valueOf(tenantId);
        Quote quote = ensureDemoQuote(tenantId, opportunityId, ownerUserId, spec, suffix);
        ensureDemoContract(tenantId, customerId, opportunityId, quote == null ? null : quote.getId(),
                ownerUserId, spec, suffix);
    }

    /**
     * 幂等写入演示报价单，报价编号稳定便于重复启动识别。
     */
    private Quote ensureDemoQuote(Long tenantId, Long opportunityId, Long ownerUserId,
                                  DemoCustomerSpec spec, String suffix) {
        String quoteNo = "DEMO-CRM-Q-" + suffix;
        Quote existing = quoteMapper.selectOne(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .eq("quote_no", quoteNo));
        if (existing != null) {
            return existing;
        }
        Quote quote = new Quote(null, tenantId, opportunityId, quoteNo,
                spec.opportunityName + "报价单", "submitted", Long.valueOf(spec.amountCent), ownerUserId);
        quoteMapper.insert(quote);
        return quote;
    }

    /**
     * 幂等写入演示合同，合同到期时间用于续约和合同提醒演示。
     */
    private void ensureDemoContract(Long tenantId, Long customerId, Long opportunityId, Long quoteId,
                                    Long ownerUserId, DemoCustomerSpec spec, String suffix) {
        String contractNo = "DEMO-CRM-C-" + suffix;
        Long existingCount = contractMapper.selectCount(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("contract_no", contractNo));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        LocalDate signedDate = LocalDate.now().minusDays(20);
        contractMapper.insert(new Contract(null, tenantId, customerId, opportunityId, quoteId,
                contractNo, spec.opportunityName + "合同", Long.valueOf(spec.amountCent), signedDate,
                signedDate, signedDate.plusMonths(12), "active", ownerUserId));
    }

    /**
     * 为演示企业写入订单、支付回调和退款样例，平台运营试用时可直接查看商业闭环轨迹。
     */
    private void ensureDemoBillingSamples(DemoTenantSpec spec, Long tenantId) {
        if (orderMapper == null || paymentCallbackRecordMapper == null) {
            return;
        }
        int amountCent = demoPlanAmountCent(spec.planCode);
        String planKey = spec.planCode;
        ensureDemoOrderWithCallback(tenantId, planKey, spec.planCode, "purchase", amountCent, "paid", null);
        ensureDemoOrderWithCallback(tenantId, planKey, spec.planCode, "purchase", amountCent, "failed", "客户取消支付");
        if (!"free".equals(spec.planCode)) {
            ensureDemoOrderWithCallback(tenantId, planKey, spec.planCode, "renewal", amountCent, "paid", null);
        }
        if ("professional".equals(spec.planCode) && refundRecordMapper != null) {
            ensureDemoRefund(tenantId, "DEMO-professional-PURCHASE", 9900);
        }
    }

    /**
     * 幂等写入演示订单并补充对应支付回调，订单号固定便于重复启动时识别已有样例。
     */
    private void ensureDemoOrderWithCallback(Long tenantId, String planKey, String planCode, String orderType,
                                             int amountCent, String status, String failureReason) {
        String orderNo = "DEMO-" + planKey + "-" + ("renewal".equals(orderType) ? "RENEWAL" : statusOrderSuffix(status));
        Long existingCount = orderMapper.selectCount(new QueryWrapper<Order>().eq("order_no", orderNo));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        Order order = new Order(null, tenantId, orderNo, planCode, orderType, "demo", amountCent);
        String providerTradeNo = "demo-" + planKey + "-" + status + "-" + orderType;
        if ("paid".equals(status)) {
            order.markPaid(providerTradeNo);
        } else {
            order.markFailed(providerTradeNo, failureReason);
            order.updateHandling("pending", "演示失败支付，待平台运营跟进", null);
        }
        orderMapper.insert(order);
        ensureDemoPaymentCallback(order, status, providerTradeNo, failureReason);
    }

    /**
     * 根据订单状态生成固定订单号后缀，避免随机值破坏种子幂等性。
     */
    private String statusOrderSuffix(String status) {
        return "paid".equals(status) ? "PURCHASE" : "FAILED";
    }

    /**
     * 写入演示支付回调，回调状态和对账状态由 PaymentCallbackRecord 统一推导。
     */
    private void ensureDemoPaymentCallback(Order order, String callbackStatus, String providerTradeNo, String failureReason) {
        String handledResult = "state_changed";
        Long existingCount = paymentCallbackRecordMapper.selectCount(new QueryWrapper<PaymentCallbackRecord>()
                .eq("order_no", order.getOrderNo())
                .eq("handled_result", handledResult));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        paymentCallbackRecordMapper.insert(new PaymentCallbackRecord(null, order.getTenantId(), order.getOrderNo(),
                order.getChannel(), callbackStatus, providerTradeNo, failureReason, "demo_seed", handledResult));
    }

    /**
     * 为专业版演示订单写入人工退款样例，退款记录独立于订单备注，便于后续平台订单详情展示。
     */
    private void ensureDemoRefund(Long tenantId, String orderNo, int refundAmountCent) {
        Long existingCount = refundRecordMapper.selectCount(new QueryWrapper<RefundRecord>()
                .eq("order_no", orderNo));
        if (existingCount != null && existingCount > 0) {
            return;
        }
        refundRecordMapper.insert(new RefundRecord(null, tenantId, orderNo, refundAmountCent,
                "succeeded", "演示客户线下协商退款", 0L));
    }

    /**
     * 返回演示套餐金额，和当前产品套餐价格口径保持一致。
     */
    private int demoPlanAmountCent(String planCode) {
        if ("professional".equals(planCode)) {
            return 29900;
        }
        if ("basic".equals(planCode)) {
            return 9900;
        }
        return 0;
    }

    /**
     * 根据套餐返回演示客户组合，专业版样例覆盖赢单、输单和逾期风险场景。
     */
    private List<DemoCustomerSpec> demoCustomerSpecs(String planCode) {
        if ("professional".equals(planCode)) {
            return Arrays.asList(
                    new DemoCustomerSpec("云帆贸易年度大客户", "许晴", "采购总监", "13800000001",
                            "xuqing@example.com", "年度跨境采购续约", 8600000, "proposal", "open",
                            null, "vip", 18, 0, "今日确认年度框架报价", "确认关税和交付周期", "pending", 0),
                    new DemoCustomerSpec("云帆贸易沉默大客户", "梁辰", "供应链负责人", "13800000003",
                            "liangchen@example.com", "海外仓年度补货", 5400000, "negotiation", "open",
                            null, "vip", 12, -45, "完成上季度续约复盘", "记录客户沉默前的历史沟通结论", "completed", 45),
                    new DemoCustomerSpec("云帆贸易华东渠道客户", "沈露", "渠道经理", "13800000004",
                            "shenlu@example.com", "华东渠道补货项目", 2600000, "qualified", "open",
                            null, "high", 20, 3, "准备华东渠道补货方案", "整理报价范围和交付排期", "pending", 0),
                    new DemoCustomerSpec("云帆贸易逾期报价客户", "吴越", "采购经理", "13800000005",
                            "wuyue@example.com", "华南渠道补货项目", 1800000, "proposal", "open",
                            null, "normal", 9, -2, "补发逾期报价确认", "跟进客户是否接受上周报价", "pending", 0),
                    new DemoCustomerSpec("云帆贸易已关闭线索客户", "周宁", "总经理", "13800000006",
                            "zhouning@example.com", "低意向试采项目", 600000, "lost", "lost",
                            "预算冻结", "normal", 7, 5, "关闭低意向跟进", "客户预算冻结，暂不继续推进", "closed", 0),
                    new DemoCustomerSpec("云帆贸易已赢单客户", "唐越", "总经理", "13800000002",
                            "tangyue@example.com", "华南渠道年度框架", 3200000, "won", "won",
                            null, "normal", 7, -40, "完成赢单交付回访", "确认首批订单交付满意度", "completed", 40)
            );
        }
        if ("basic".equals(planCode)) {
            return Arrays.asList(
                    new DemoCustomerSpec("北辰咨询长期服务客户", "陆晨", "运营负责人", "13800000011",
                            "luchen@example.com", "季度顾问服务续约", 1200000, "qualified", "open",
                            null, "normal", 14, 0, "确认续约范围", "整理本季度服务清单", "pending", 0),
                    new DemoCustomerSpec("北辰咨询培训客户", "何佳", "人力总监", "13800000012",
                            "hejia@example.com", "销售培训二期", 680000, "won", "won",
                            null, "normal", 3, -1, "回访培训满意度", "收集课程反馈和转介绍线索", "completed", 1)
            );
        }
        return Arrays.asList(
                new DemoCustomerSpec("星河科技试用客户", "马宁", "创始人", "13800000021",
                        "maning@example.com", "轻量 CRM 试用", 98000, "new", "open",
                        null, "normal", 21, 1, "提醒完成试用配置", "协助客户导入第一批联系人", "pending", 0),
                new DemoCustomerSpec("星河科技潜在客户", "赵琳", "销售经理", "13800000022",
                        "zhaolin@example.com", "小团队协作试点", 128000, "qualified", "open",
                        null, "normal", 10, 2, "确认试点成员名单", "跟进成员容量和升级意向", "pending", 0)
        );
    }

    /**
     * 校验 MyBatis-Plus 已回填自增主键，后续成员和订阅关系依赖该编号绑定租户边界。
     */
    private void requireGeneratedId(Long id, String message) {
        if (id == null) {
            throw new IllegalStateException(message);
        }
    }

    /**
     * 对初始化失败摘要做兜底脱敏和截断，避免连接串、密码或 Token 被写入应用日志。
     */
    private String sanitizeErrorMessage(String message) {
        if (message == null || message.trim().isEmpty()) {
            return "无错误摘要";
        }
        String singleLineMessage = message.replaceAll("\\s+", " ").trim();
        String sanitized = SENSITIVE_PATTERN.matcher(singleLineMessage).replaceAll("$1=[REDACTED]");
        return sanitized.length() > 200 ? sanitized.substring(0, 200) + "..." : sanitized;
    }

    /**
     * 演示企业种子定义，集中描述账号、企业资料和套餐级别。
     */
    private static class DemoTenantSpec {
        private final String tenantName;
        private final String industry;
        private final String companySize;
        private final String ownerName;
        private final String email;
        private final String planCode;

        /**
         * 创建单个演示企业定义，用于保证三组账号和套餐配置清晰可维护。
         */
        private DemoTenantSpec(String tenantName, String industry, String companySize,
                               String ownerName, String email, String planCode) {
            this.tenantName = tenantName;
            this.industry = industry;
            this.companySize = companySize;
            this.ownerName = ownerName;
            this.email = email;
            this.planCode = planCode;
        }
    }

    /**
     * 演示团队成员定义，用于真实写入 sys_user 和 tenant_member 供成员管理页面展示。
     */
    private static class DemoTeamMemberSpec {
        private final String name;
        private final String email;
        private final String roleCode;

        /**
         * 创建演示成员定义，邮箱用于账号幂等判断，角色用于企业内权限展示。
         */
        private DemoTeamMemberSpec(String name, String email, String roleCode) {
            this.name = name;
            this.email = email;
            this.roleCode = roleCode;
        }
    }

    /**
     * 专业版演示线索定义，用于初始化真实 crm_lead 表中的业务样例数据。
     */
    private static class DemoLeadSpec {
        private final String name;
        private final String source;

        /**
         * 创建单条演示线索定义，名称用于幂等判断，来源用于线索筛选和来源统计展示。
         */
        private DemoLeadSpec(String name, String source) {
            this.name = name;
            this.source = source;
        }
    }

    /**
     * 演示客户样例定义，集中维护客户、联系人、商机和跟进任务所需字段。
     */
    private static class DemoCustomerSpec {
        private final String customerName;
        private final String contactName;
        private final String contactTitle;
        private final String contactPhone;
        private final String contactEmail;
        private final String opportunityName;
        private final Integer amountCent;
        private final String stage;
        private final String status;
        private final String lossReason;
        private final String priority;
        private final int expectedCloseDays;
        private final int followDueDays;
        private final String taskTitle;
        private final String taskContent;
        private final String taskStatus;
        private final int completedDaysAgo;

        /**
         * 创建演示客户样例，商机和任务字段用于支撑销售工作台与老板看板展示。
         */
        private DemoCustomerSpec(String customerName, String contactName, String contactTitle, String contactPhone,
                                 String contactEmail, String opportunityName, Integer amountCent, String stage,
                                 String status, String lossReason, String priority, int expectedCloseDays,
                                 int followDueDays, String taskTitle, String taskContent, String taskStatus,
                                 int completedDaysAgo) {
            this.customerName = customerName;
            this.contactName = contactName;
            this.contactTitle = contactTitle;
            this.contactPhone = contactPhone;
            this.contactEmail = contactEmail;
            this.opportunityName = opportunityName;
            this.amountCent = amountCent;
            this.stage = stage;
            this.status = status;
            this.lossReason = lossReason;
            this.priority = priority;
            this.expectedCloseDays = expectedCloseDays;
            this.followDueDays = followDueDays;
            this.taskTitle = taskTitle;
            this.taskContent = taskContent;
            this.taskStatus = taskStatus;
            this.completedDaysAgo = completedDaysAgo;
        }
    }
}
