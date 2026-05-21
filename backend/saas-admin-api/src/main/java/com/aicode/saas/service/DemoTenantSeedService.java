package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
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
    private final boolean seedEnabled;
    private final String defaultPassword;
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
                                 @Value("${saas.demo.seed.enabled:false}") boolean seedEnabled,
                                 @Value("${saas.demo.seed.default-password:Demo@123456}") String defaultPassword) {
        this.passwordEncoder = passwordEncoder;
        this.userAccountMapper = userAccountMapper;
        this.tenantMapper = tenantMapper;
        this.tenantMemberMapper = tenantMemberMapper;
        this.subscriptionMapper = subscriptionMapper;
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
        for (DemoTenantSpec spec : demoTenants) {
            UserAccount owner = ensureOwnerAccount(spec);
            Tenant tenant = ensureTenant(spec);
            ensureOwnerMember(tenant.getId(), owner.getId());
            ensureSubscription(tenant.getId(), spec.planCode);
        }
    }

    /**
     * 按邮箱查找或创建租户 owner 账号，密码只写入 BCrypt 摘要。
     */
    private UserAccount ensureOwnerAccount(DemoTenantSpec spec) {
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>()
                .eq("email", spec.email));
        if (account != null) {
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
            return;
        }
        tenantMemberMapper.insert(new TenantMember(null, tenantId, userId, "owner"));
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
}
