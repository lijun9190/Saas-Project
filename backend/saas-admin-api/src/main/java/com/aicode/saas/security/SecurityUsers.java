package com.aicode.saas.security;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示用户服务，先提供可运行的租户用户和平台用户，后续替换为 MySQL 用户表。
 */
@Service
public class SecurityUsers {
    private static final Logger log = LoggerFactory.getLogger(SecurityUsers.class);

    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final Map<String, SecurityUserRecord> users = new LinkedHashMap<>();

    /**
     * 注入密码编码器和可选 Mapper，优先支持真实用户表登录，并兼容无数据库演示环境。
     */
    public SecurityUsers(PasswordEncoder passwordEncoder,
                         ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                         ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.passwordEncoder = passwordEncoder;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 初始化两个准商业场景账号：租户管理员和平台运营管理员。
     */
    @PostConstruct
    public void init() {
        register(1L, 1L, "tenant-admin@example.com", "租户管理员", "tenant", "owner", "12345678");
        register(2L, null, "platform-admin@example.com", "平台管理员", "platform", "platform_admin", "12345678");
    }

    /**
     * 注册安全用户，密码只保存 BCrypt 摘要，不保留明文。
     */
    public SecurityUserRecord register(Long userId, Long tenantId, String email, String name,
                                       String userType, String roleCode, String rawPassword) {
        SecurityUserRecord record = new SecurityUserRecord(
                userId, tenantId, email, name, userType, roleCode, passwordEncoder.encode(rawPassword));
        users.put(email, record);
        return record;
    }

    /**
     * 校验登录账号和密码，失败时抛出业务异常。
     */
    public SecurityUserRecord login(String email, String password) {
        SecurityUserRecord persistedRecord = loginWithPersistedUser(email, password);
        if (persistedRecord != null) {
            return persistedRecord;
        }
        SecurityUserRecord record = users.get(email);
        if (record == null || !passwordEncoder.matches(password, record.getPasswordHash())) {
            writeLoginFailedAudit(email);
            throw new IllegalArgumentException("账号或密码错误");
        }
        return record;
    }

    /**
     * 获取所有演示用户，平台用户列表接口可直接复用。
     */
    public Collection<SecurityUserRecord> listUsers() {
        return users.values();
    }

    /**
     * 优先从 sys_user 和 tenant_member 表解析登录身份，逐步替代演示内存账号。
     */
    private SecurityUserRecord loginWithPersistedUser(String email, String password) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            return null;
        }
        UserAccount account;
        try {
            account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>().eq("email", email));
        } catch (RuntimeException ex) {
            // 真实用户表尚未初始化或数据库临时不可用时，回落演示账号，避免登录入口直接 500。
            log.warn("真实用户登录查询失败，已回落演示账号: errorType={}, message={}",
                    ex.getClass().getSimpleName(), ex.getMessage());
            return null;
        }
        if (account == null) {
            return null;
        }
        if (!"active".equals(account.getStatus()) || !passwordEncoder.matches(password, account.getPasswordHash())) {
            writeLoginFailedAudit(email);
            throw new IllegalArgumentException("账号或密码错误");
        }
        if ("platform".equals(account.getUserType())) {
            writePlatformLoginAudit(account.getId());
            return new SecurityUserRecord(account.getId(), null, account.getEmail(), account.getName(),
                    account.getUserType(), account.getRoleCode(), account.getPasswordHash());
        }
        TenantMember member;
        try {
            member = loadActiveTenantMember(account.getId());
        } catch (RuntimeException ex) {
            // 成员关系表异常属于持久化能力降级，不应阻断演示账号兜底登录。
            log.warn("租户成员登录查询失败，已回落演示账号: userId={}, errorType={}, message={}",
                    account.getId(), ex.getClass().getSimpleName(), ex.getMessage());
            return null;
        }
        if (member == null) {
            throw new IllegalArgumentException("账号未加入任何可用企业");
        }
        writeTenantLoginAudit(member.getTenantId(), account.getId());
        return new SecurityUserRecord(account.getId(), member.getTenantId(), account.getEmail(), account.getName(),
                "tenant", member.getRoleCode(), account.getPasswordHash());
    }

    /**
     * 记录租户用户登录成功事件，审计日志只保存账号行为元数据，不写入密码或 Token。
     */
    private void writeTenantLoginAudit(Long tenantId, Long userId) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, tenantId, userId, "auth.login", "用户登录成功"));
        } catch (RuntimeException ex) {
            // 审计能力异常时不能阻断登录主链路，告警中只保留定位所需的非敏感元数据。
            log.warn("租户登录审计写入失败，已降级为仅登录成功返回: tenantId={}, userId={}, errorType={}, message={}",
                    tenantId, userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录平台账号登录成功事件，平台操作没有租户边界但仍需要按操作者追踪。
     */
    private void writePlatformLoginAudit(Long userId) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, null, userId, "auth.platform_login", "平台账号登录成功"));
        } catch (RuntimeException ex) {
            // 平台审计能力异常时不能阻断运营登录，告警中不包含密码、Token 或其他敏感凭证。
            log.warn("平台登录审计写入失败，已降级为仅登录成功返回: userId={}, errorType={}, message={}",
                    userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录登录失败事件，详情中只保存脱敏账号，避免密码或 Token 等敏感信息进入审计日志。
     */
    private void writeLoginFailedAudit(String email) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, null, null, "auth.login_failed",
                    "登录失败，账号=" + maskEmail(email)));
        } catch (RuntimeException ex) {
            // 失败登录审计异常不能覆盖原认证错误，告警中也不输出原始账号、密码或 Token。
            log.warn("失败登录审计写入失败，已保留原认证错误: errorType={}, message={}",
                    ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 脱敏登录账号，只保留首字符和邮箱域名，兼顾审计定位与隐私保护。
     */
    private String maskEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            return "未提供账号";
        }
        String trimmed = email.trim();
        int atIndex = trimmed.indexOf('@');
        if (atIndex <= 0) {
            return trimmed.substring(0, 1) + "***";
        }
        return trimmed.substring(0, 1) + "***" + trimmed.substring(atIndex);
    }

    /**
     * 查询用户有效租户成员关系，登录态中的 tenantId 和租户角色必须来自服务端可信数据。
     */
    private TenantMember loadActiveTenantMember(Long userId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            return null;
        }
        return tenantMemberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("user_id", userId)
                .eq("status", "active")
                .last("limit 1"));
    }
}
