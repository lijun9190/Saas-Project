package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 平台用户命令服务，负责平台账号创建、密码重置、角色变更和启停用等写操作。
 */
@Service
public class PlatformUserCommandService {
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final PlatformUserQueryService platformUserQueryService;
    private final PlatformAuditWriter platformAuditWriter;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * 注入平台用户写操作所需 Mapper 和查询服务，写操作完成后复用查询服务生成安全返回行。
     */
    @Autowired
    public PlatformUserCommandService(ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      PlatformUserQueryService platformUserQueryService) {
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.platformUserQueryService = platformUserQueryService;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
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
        UserAccount account = new UserAccount(null, name, email, passwordEncoder.encode(password));
        account.changeIdentity("platform", roleCode);
        userAccountMapper.insert(account);
        writePlatformAuditLog(actorUserId, "user.created",
                "平台用户 " + account.getId() + " 已创建，邮箱=" + email + "，角色=" + roleCode);
        return platformUserQueryService.userAccountRow(account);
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
        account.resetPasswordHash(passwordEncoder.encode(password));
        account.bumpSessionVersion();
        userAccountMapper.updateById(account);
        writePlatformAuditLog(actorUserId, "user.password_reset",
                "平台用户 " + userId + " 密码已重置");
        return platformUserQueryService.userAccountRow(account);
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
        account.bumpSessionVersion();
        userAccountMapper.updateById(account);
        writePlatformAuditLog(actorUserId, "user.role_changed",
                "平台用户 " + userId + " 角色由 " + oldRoleCode + " 更新为 " + roleCode);
        return platformUserQueryService.userAccountRow(account);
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
        account.bumpSessionVersion();
        userAccountMapper.updateById(account);
        writePlatformAuditLog(actorUserId, "user.status_changed",
                "平台用户 " + userId + " 状态更新为 " + status);
        return platformUserQueryService.userAccountRow(account);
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
            account.bumpSessionVersion();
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
     * 获取用户 Mapper，平台账号写操作必须落到真实用户表。
     */
    private UserAccountMapper requireUserAccountMapper() {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalStateException("用户数据服务不可用");
        }
        return userAccountMapper;
    }

    /**
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空值写入平台账号。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于默认角色等逻辑判断。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取必填数字参数，供批量用户状态变更解析用户编号。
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
     * 拼接批量状态变更用户编号，便于平台审计追踪本次影响范围。
     */
    private String joinUserIds(List<Long> userIds) {
        return userIds.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    /**
     * 构造保持插入顺序的展示行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
