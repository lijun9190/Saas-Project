package com.aicode.saas.security;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<LoginLogMapper> loginLogMapperProvider;
    private final Map<String, SecurityUserRecord> users = new LinkedHashMap<>();

    /**
     * 注入密码编码器和可选 Mapper，优先支持真实用户表登录，并兼容无数据库演示环境。
     */
    public SecurityUsers(PasswordEncoder passwordEncoder,
                         ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                         ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(passwordEncoder, userAccountMapperProvider, tenantMemberMapperProvider, auditLogMapperProvider, null, null);
    }

    /**
     * 注入密码编码器、账号 Mapper、成员 Mapper、审计 Mapper 和租户 Mapper，用于真实账号登录与租户状态拦截。
     */
    public SecurityUsers(PasswordEncoder passwordEncoder,
                         ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                         ObjectProvider<TenantMapper> tenantMapperProvider) {
        this(passwordEncoder, userAccountMapperProvider, tenantMemberMapperProvider, auditLogMapperProvider,
                tenantMapperProvider, null);
    }

    /**
     * 注入密码编码器、账号 Mapper、成员 Mapper、审计 Mapper、租户 Mapper 和登录日志 Mapper。
     */
    @Autowired
    public SecurityUsers(PasswordEncoder passwordEncoder,
                         ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                         ObjectProvider<TenantMapper> tenantMapperProvider,
                         ObjectProvider<LoginLogMapper> loginLogMapperProvider) {
        this.passwordEncoder = passwordEncoder;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.loginLogMapperProvider = loginLogMapperProvider;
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
        return login(email, password, null, null);
    }

    /**
     * 校验登录账号和密码，并将请求 IP、UA 写入审计详情用于安全追踪。
     */
    public SecurityUserRecord login(String email, String password, String ip, String userAgent) {
        SecurityUserRecord persistedRecord = loginWithPersistedUser(email, password, ip, userAgent);
        if (persistedRecord != null) {
            return persistedRecord;
        }
        SecurityUserRecord record = users.get(email);
        if (record == null || !passwordEncoder.matches(password, record.getPasswordHash())) {
            writeLoginFailed(email, ip, userAgent, "账号或密码错误");
            throw new IllegalArgumentException("账号或密码错误");
        }
        writeLoginSuccess(record.getTenantId(), record.getUserId(), record.getEmail(), record.getUserType(), ip, userAgent);
        return record;
    }

    /**
     * 获取所有演示用户，平台用户列表接口可直接复用。
     */
    public Collection<SecurityUserRecord> listUsers() {
        return users.values();
    }

    /**
     * 租户用户自助修改自己的密码，旧密码必须匹配当前摘要，新密码只以 BCrypt 摘要形式落库。
     */
    public void changeTenantPassword(Long userId, Object oldPasswordValue, Object newPasswordValue) {
        String oldPassword = normalizePassword(oldPasswordValue, "旧密码不能为空");
        String newPassword = normalizePassword(newPasswordValue, "新密码不能为空");
        if (newPassword.length() < 6) {
            throw new IllegalArgumentException("密码长度不能少于 6 位");
        }
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        if (!passwordEncoder.matches(oldPassword, account.getPasswordHash())) {
            throw new IllegalArgumentException("旧密码不正确");
        }
        // 只写入新密码摘要，不记录明文密码、摘要或 Token，避免敏感凭证进入响应和日志。
        account.resetPasswordHash(passwordEncoder.encode(newPassword));
        userAccountMapper.updateById(account);
    }

    /**
     * 租户用户找回密码，按邮箱定位真实账号并校验租户成员、账号状态和企业状态后写入新密码摘要。
     */
    public Map<String, Object> recoverTenantPassword(Object emailValue, Object newPasswordValue,
                                                     String ip, String userAgent) {
        String email = normalizeEmail(emailValue);
        String newPassword = normalizePassword(newPasswordValue, "新密码不能为空");
        if (newPassword.length() < 6) {
            throw new IllegalArgumentException("密码长度不能少于 6 位");
        }
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        UserAccount account = userAccountMapper.selectOne(new QueryWrapper<UserAccount>().eq("email", email));
        if (account == null) {
            throw new IllegalArgumentException("用户账号不存在");
        }
        if ("platform".equals(account.getUserType())) {
            throw new IllegalArgumentException("平台账号不允许通过租户找回密码重置");
        }
        if (!"active".equals(account.getStatus())) {
            throw new IllegalArgumentException("账号已停用，请联系管理员");
        }
        TenantMember member = loadActiveTenantMember(account.getId());
        if (member == null) {
            throw new IllegalArgumentException("账号未加入任何可用企业");
        }
        ensureTenantActive(member.getTenantId(), email, ip, userAgent);
        // 找回密码只写入 BCrypt 摘要，响应、审计和告警都不能包含明文密码或摘要。
        account.resetPasswordHash(passwordEncoder.encode(newPassword));
        userAccountMapper.updateById(account);
        writeTenantPasswordRecoveredAudit(member.getTenantId(), account.getId(), email, ip, userAgent);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reset", true);
        data.put("email", maskEmail(email));
        return data;
    }

    /**
     * 记录服务端退出登录事件；本轮不维护 JWT 黑名单，只写入可审计的退出行为。
     */
    public void logout(LoginUser loginUser, String ip, String userAgent) {
        if (loginUser == null) {
            return;
        }
        if ("platform".equals(loginUser.getUserType())) {
            writePlatformLogoutAudit(loginUser.getUserId(), ip, userAgent);
            return;
        }
        writeTenantLogoutAudit(loginUser.getTenantId(), loginUser.getUserId(), ip, userAgent);
    }

    /**
     * 优先从 sys_user 和 tenant_member 表解析登录身份，逐步替代演示内存账号。
     */
    private SecurityUserRecord loginWithPersistedUser(String email, String password, String ip, String userAgent) {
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
            writeLoginFailed(email, ip, userAgent, "账号或密码错误");
            throw new IllegalArgumentException("账号或密码错误");
        }
        if ("platform".equals(account.getUserType())) {
            writePlatformLoginAudit(account.getId(), ip, userAgent);
            writeLoginSuccess(null, account.getId(), account.getEmail(), account.getUserType(), ip, userAgent);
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
            writeLoginFailed(email, ip, userAgent, "账号未加入任何可用企业");
            throw new IllegalArgumentException("账号未加入任何可用企业");
        }
        ensureTenantActive(member.getTenantId(), email, ip, userAgent);
        writeTenantLoginAudit(member.getTenantId(), account.getId(), ip, userAgent);
        writeLoginSuccess(member.getTenantId(), account.getId(), account.getEmail(), "tenant", ip, userAgent);
        return new SecurityUserRecord(account.getId(), member.getTenantId(), account.getEmail(), account.getName(),
                "tenant", member.getRoleCode(), account.getPasswordHash());
    }

    /**
     * 校验租户启停状态，平台停用企业后必须阻止该企业成员继续登录。
     */
    private void ensureTenantActive(Long tenantId, String email, String ip, String userAgent) {
        if (tenantMapperProvider == null) {
            return;
        }
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return;
        }
        Tenant tenant;
        try {
            tenant = tenantMapper.selectById(tenantId);
        } catch (RuntimeException ex) {
            // 租户状态表缺失或数据库未初始化时保持演示账号兜底，真实停用状态只在成功查到租户后拦截。
            log.warn("租户登录状态校验失败，已跳过停用拦截: tenantId={}, errorType={}, message={}",
                    tenantId, ex.getClass().getSimpleName(), ex.getMessage());
            return;
        }
        if (tenant != null && !"active".equals(tenant.getStatus())) {
            writeLoginFailed(email, ip, userAgent, "企业已停用");
            throw new IllegalStateException("企业已停用，请联系平台运营");
        }
    }

    /**
     * 统一记录登录失败审计和结构化登录日志，两类日志互相独立，任一写入失败都不覆盖原认证错误。
     */
    private void writeLoginFailed(String email, String ip, String userAgent, String failureReason) {
        writeLoginFailedAudit(email, ip, userAgent);
        writeLoginLog(null, null, email, "unknown", "failed", failureReason, ip, userAgent);
    }

    /**
     * 统一记录登录成功审计之外的结构化登录日志，便于平台按结果、租户和用户追踪登录行为。
     */
    private void writeLoginSuccess(Long tenantId, Long userId, String email, String userType, String ip, String userAgent) {
        writeLoginLog(tenantId, userId, email, userType, "success", null, ip, userAgent);
    }

    /**
     * 记录租户用户登录成功事件，审计日志只保存账号行为元数据，不写入密码或 Token。
     */
    private void writeTenantLoginAudit(Long tenantId, Long userId, String ip, String userAgent) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, tenantId, userId, "auth.login",
                    "用户登录成功" + requestSourceDetail(ip, userAgent)));
        } catch (RuntimeException ex) {
            // 审计能力异常时不能阻断登录主链路，告警中只保留定位所需的非敏感元数据。
            log.warn("租户登录审计写入失败，已降级为仅登录成功返回: tenantId={}, userId={}, errorType={}, message={}",
                    tenantId, userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录平台账号登录成功事件，平台操作没有租户边界但仍需要按操作者追踪。
     */
    private void writePlatformLoginAudit(Long userId, String ip, String userAgent) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, null, userId, "auth.platform_login",
                    "平台账号登录成功" + requestSourceDetail(ip, userAgent)));
        } catch (RuntimeException ex) {
            // 平台审计能力异常时不能阻断运营登录，告警中不包含密码、Token 或其他敏感凭证。
            log.warn("平台登录审计写入失败，已降级为仅登录成功返回: userId={}, errorType={}, message={}",
                    userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录租户用户退出登录事件，详情只保留来源元数据，不写入凭证内容。
     */
    private void writeTenantLogoutAudit(Long tenantId, Long userId, String ip, String userAgent) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, tenantId, userId, "auth.logout",
                    "用户退出登录" + requestSourceDetail(ip, userAgent)));
        } catch (RuntimeException ex) {
            // 退出审计异常不应阻塞前端清理本地会话，告警中不包含任何认证凭证。
            log.warn("租户退出审计写入失败，已允许客户端继续清理会话: tenantId={}, userId={}, errorType={}, message={}",
                    tenantId, userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录租户找回密码成功事件，审计只保留脱敏邮箱和请求来源，不写入任何凭证材料。
     */
    private void writeTenantPasswordRecoveredAudit(Long tenantId, Long userId, String email, String ip, String userAgent) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, tenantId, userId, "auth.password_recovered",
                    "租户用户找回密码成功，账号=" + maskEmail(email) + requestSourceDetail(ip, userAgent)));
        } catch (RuntimeException ex) {
            // 找回密码审计异常不能导致用户反复提交新密码，告警中不包含明文密码、密码摘要或 Token。
            log.warn("租户找回密码审计写入失败，已保留密码重置结果: tenantId={}, userId={}, errorType={}, message={}",
                    tenantId, userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录平台账号退出登录事件，平台后台没有租户边界但必须保留操作者审计。
     */
    private void writePlatformLogoutAudit(Long userId, String ip, String userAgent) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, null, userId, "auth.platform_logout",
                    "平台账号退出登录" + requestSourceDetail(ip, userAgent)));
        } catch (RuntimeException ex) {
            // 平台退出审计异常只降级告警，避免审计系统故障导致用户无法退出前端会话。
            log.warn("平台退出审计写入失败，已允许客户端继续清理会话: userId={}, errorType={}, message={}",
                    userId, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 记录登录失败事件，详情中只保存脱敏账号，避免密码或 Token 等敏感信息进入审计日志。
     */
    private void writeLoginFailedAudit(String email, String ip, String userAgent) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        try {
            auditLogMapper.insert(new AuditLog(null, null, null, "auth.login_failed",
                    "登录失败，账号=" + maskEmail(email) + requestSourceDetail(ip, userAgent)));
        } catch (RuntimeException ex) {
            // 失败登录审计异常不能覆盖原认证错误，告警中也不输出原始账号、密码或 Token。
            log.warn("失败登录审计写入失败，已保留原认证错误: errorType={}, message={}",
                    ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 写入结构化登录日志，账号只保存脱敏值，避免未知账号原文进入日志表。
     */
    private void writeLoginLog(Long tenantId, Long userId, String email, String userType, String loginResult,
                               String failureReason, String ip, String userAgent) {
        if (loginLogMapperProvider == null) {
            return;
        }
        LoginLogMapper loginLogMapper = loginLogMapperProvider.getIfAvailable();
        if (loginLogMapper == null) {
            return;
        }
        try {
            String normalizedIp = normalizeAuditText(ip);
            String normalizedUserAgent = limitLengthNullable(normalizeAuditText(userAgent), 255);
            loginLogMapper.insert(new LoginLog(tenantId, userId, maskEmail(email), normalizeUserType(userType),
                    loginResult, failureReason, normalizedIp, normalizedUserAgent,
                    deviceFingerprint(normalizedIp, normalizedUserAgent), coarseLoginRegion(normalizedIp)));
        } catch (RuntimeException ex) {
            // 登录日志是安全追踪增强能力，写入失败不能阻断用户登录或覆盖原认证错误。
            log.warn("登录日志写入失败，已保留原登录流程: userId={}, tenantId={}, result={}, errorType={}, message={}",
                    userId, tenantId, loginResult, ex.getClass().getSimpleName(), ex.getMessage());
        }
    }

    /**
     * 按 IP 生成非精确登录地区，只区分本机、内网、公网和未知，避免引入精确定位隐私。
     */
    private String coarseLoginRegion(String normalizedIp) {
        if (normalizedIp == null) {
            return "未知地区";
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
     * 根据规范化后的 IP 和 UA 生成不可逆短设备指纹，平台只展示摘要标识，不保存原始组合明文。
     */
    private String deviceFingerprint(String normalizedIp, String normalizedUserAgent) {
        if (normalizedIp == null && normalizedUserAgent == null) {
            return null;
        }
        String source = (normalizedIp == null ? "" : normalizedIp) + "|" +
                (normalizedUserAgent == null ? "" : normalizedUserAgent);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(source.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                builder.append(String.format("%02x", hash[i] & 0xff));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            // JDK 必须提供 SHA-256；若运行环境异常，直接暴露配置问题而不是降级写入可逆信息。
            throw new IllegalStateException("设备指纹算法不可用", ex);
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
     * 生成审计请求来源描述，只写入必要定位信息并限制 UA 长度，避免日志字段被异常请求撑大。
     */
    private String requestSourceDetail(String ip, String userAgent) {
        String normalizedIp = normalizeAuditText(ip);
        String normalizedUserAgent = normalizeAuditText(userAgent);
        if (normalizedIp == null && normalizedUserAgent == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        if (normalizedIp != null) {
            builder.append("，IP=").append(normalizedIp);
        }
        if (normalizedUserAgent != null) {
            builder.append("，UA=").append(limitLength(normalizedUserAgent, 120));
        }
        return builder.toString();
    }

    /**
     * 清理审计文本中的首尾空白和换行符，避免请求头内容破坏日志可读性。
     */
    private String normalizeAuditText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().replace('\r', ' ').replace('\n', ' ').replaceAll("\\s+", " ");
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * 规范化登录日志中的用户类型，避免空值进入结构化统计字段。
     */
    private String normalizeUserType(String userType) {
        String normalized = normalizeAuditText(userType);
        return normalized == null ? "unknown" : normalized;
    }

    /**
     * 规范化找回密码邮箱，后续数据库查询只使用清理后的邮箱文本。
     */
    private String normalizeEmail(Object value) {
        if (value == null) {
            throw new IllegalArgumentException("邮箱不能为空");
        }
        String email = String.valueOf(value).trim();
        if (email.isEmpty()) {
            throw new IllegalArgumentException("邮箱不能为空");
        }
        if (!email.contains("@")) {
            throw new IllegalArgumentException("邮箱格式不正确");
        }
        return email;
    }

    /**
     * 限制可为空文本长度，用于写入独立登录日志中的 UA 字段。
     */
    private String limitLengthNullable(String value, int maxLength) {
        return value == null ? null : limitLength(value, maxLength);
    }

    /**
     * 限制审计文本长度，保留足够定位信息并避免超长请求头进入数据库。
     */
    private String limitLength(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    /**
     * 规范化改密输入，只做空值和空白校验，不把原始密码写入异常或日志。
     */
    private String normalizePassword(Object value, String emptyMessage) {
        if (value == null) {
            throw new IllegalArgumentException(emptyMessage);
        }
        String password = String.valueOf(value);
        if (password.trim().isEmpty()) {
            throw new IllegalArgumentException(emptyMessage);
        }
        return password;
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
