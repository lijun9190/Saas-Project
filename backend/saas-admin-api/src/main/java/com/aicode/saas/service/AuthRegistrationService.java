package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.security.SecurityUserRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

/**
 * 认证注册服务，负责把租户注册从演示账号升级为真实用户、租户、成员和订阅落库流程。
 */
@Service
public class AuthRegistrationService {
    private static final int MAX_PASSWORD_LENGTH = 128;
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final TenantSqlScopeExecutor tenantSqlScopeExecutor = new TenantSqlScopeExecutor();

    /**
     * 注入注册所需依赖，注册必须走真实落库，不再创建内存账号。
     */
    public AuthRegistrationService(PasswordEncoder passwordEncoder,
                                   ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                   ObjectProvider<TenantMapper> tenantMapperProvider,
                                   ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                   ObjectProvider<SubscriptionMapper> subscriptionMapperProvider) {
        this.passwordEncoder = passwordEncoder;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
    }

    /**
     * 注册租户管理员，并在真实数据库中一次性创建账号、企业、owner 成员关系和免费订阅。
     */
    @Transactional
    public SecurityUserRecord registerTenantOwner(String name, String email, String password, String tenantName) {
        String normalizedName = requireText(name, "用户姓名不能为空");
        String normalizedEmail = requireEmail(email);
        requirePassword(password);
        String normalizedTenantName = requireText(tenantName, "企业名称不能为空");

        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (userAccountMapper == null || tenantMapper == null || tenantMemberMapper == null || subscriptionMapper == null) {
            throw new IllegalStateException("注册服务需要真实数据库支持");
        }

        UserAccount existingAccount = userAccountMapper.selectOne(new QueryWrapper<UserAccount>().eq("email", normalizedEmail));
        if (existingAccount != null) {
            throw new IllegalStateException("邮箱已注册");
        }

        UserAccount account = new UserAccount(null, normalizedName, normalizedEmail, passwordEncoder.encode(password));
        userAccountMapper.insert(account);

        Tenant tenant = new Tenant(null, normalizedTenantName);
        tenantMapper.insert(tenant);

        TenantMember ownerMember = new TenantMember(null, tenant.getId(), account.getId(), "owner");
        tenantMemberMapper.insert(ownerMember);

        Subscription subscription = new Subscription(null, tenant.getId(), "free", "system_default");
        // 注册请求尚未建立 JWT 上下文，订阅写入必须使用刚创建的可信租户编号建立 SQL 作用域。
        tenantSqlScopeExecutor.withTenant(tenant.getId(), () -> subscriptionMapper.insert(subscription));

        return new SecurityUserRecord(account.getId(), tenant.getId(), account.getEmail(), account.getName(),
                "tenant", "owner", account.getPasswordHash());
    }

    /**
     * 校验并清洗通用文本输入，避免把空白字符串写入真实业务表。
     */
    private String requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    /**
     * 校验注册邮箱并统一转为小写，避免因为大小写差异造成重复账号。
     */
    private String requireEmail(String email) {
        String normalizedEmail = requireText(email, "邮箱不能为空").toLowerCase();
        if (!normalizedEmail.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new IllegalArgumentException("邮箱格式不正确");
        }
        return normalizedEmail;
    }

    /**
     * 校验注册密码长度，避免创建明显不安全的初始账号。
     */
    private void requirePassword(String password) {
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("密码长度不能少于 6 位");
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("密码长度不能超过 128 位");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new IllegalArgumentException("密码长度不能超过 72 字节");
        }
    }
}
