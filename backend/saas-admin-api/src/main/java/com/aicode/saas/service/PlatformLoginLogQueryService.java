package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.security.SecurityUsers;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 平台登录日志查询服务，承接登录日志列表、风险识别、脱敏导出和导出审计能力。
 */
@Service
public class PlatformLoginLogQueryService {
    private final SecurityUsers securityUsers;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final LoginLogMapper loginLogMapper;

    /**
     * 注入登录日志查询依赖，Mapper 不可用时保留演示数据兜底，兼容本地无数据库场景。
     */
    @Autowired
    public PlatformLoginLogQueryService(SecurityUsers securityUsers,
                                        ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        ObjectProvider<LoginLogMapper> loginLogMapperProvider) {
        this(securityUsers, tenantMapperProvider, userAccountMapperProvider, auditLogMapperProvider,
                loginLogMapperProvider == null ? null : loginLogMapperProvider.getIfAvailable());
    }

    /**
     * 允许旧控制台服务在单元测试中传入反射设置后的 Mapper，保持渐进拆分期间的测试兼容。
     */
    PlatformLoginLogQueryService(SecurityUsers securityUsers,
                                 ObjectProvider<TenantMapper> tenantMapperProvider,
                                 ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                 LoginLogMapper loginLogMapper) {
        this.securityUsers = securityUsers;
        this.tenantMapperProvider = tenantMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.loginLogMapper = loginLogMapper;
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
     * 查询可为空的操作者姓名，未知用户不展示敏感账号字段。
     */
    private String nullableActorName(Long userId) {
        if (userId == null) {
            return null;
        }
        UserAccount account = loadUserAccount(userId);
        return account == null ? "用户-" + userId : account.getName();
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
     * 写入平台级关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 读取可选字符串并去除空白，空字符串统一视为未填写。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 转义 CSV 单元格，避免逗号、换行或引号破坏导出结构。
     */
    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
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
}
