package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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
                                 @Value("${saas.demo.seed.enabled:false}") boolean seedEnabled,
                                 @Value("${saas.demo.seed.default-password:Demo@123456}") String defaultPassword) {
        this.passwordEncoder = passwordEncoder;
        this.userAccountMapper = userAccountMapper;
        this.tenantMapper = tenantMapper;
        this.tenantMemberMapper = tenantMemberMapper;
        this.subscriptionMapper = subscriptionMapper;
        this.leadMapper = leadMapper;
        this.seedEnabled = seedEnabled;
        this.defaultPassword = defaultPassword;
    }

    /**
     * 应用启动后按配置初始化演示企业；初始化失败只记录类型和摘要，避免影响真实环境排障。
     */
    @Override
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            return;
        }
        try {
            seedDemoTenants();
        } catch (RuntimeException ex) {
            log.warn("演示租户种子初始化失败: errorType={}, message={}",
                    ex.getClass().getSimpleName(), sanitizeErrorMessage(ex.getMessage()));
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
            ensureSubscription(tenant.getId(), spec.planCode);
            ensureProfessionalLeads(spec, tenant.getId(), owner.getId());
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
        String sanitized = SENSITIVE_PATTERN.matcher(message).replaceAll("$1=[REDACTED]");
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
}
