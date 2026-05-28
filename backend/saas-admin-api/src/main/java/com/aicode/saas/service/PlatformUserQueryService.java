package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.security.SecurityUserRecord;
import com.aicode.saas.security.SecurityUsers;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import com.aicode.saas.service.support.ConsoleCsvExporter;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * 平台用户查询服务，负责平台用户列表、用户操作历史和导出等平台账号读模型。
 */
@Service
public class PlatformUserQueryService {
    private static final Logger log = LoggerFactory.getLogger(PlatformUserQueryService.class);
    private static final int MAX_OPERATION_LOG_SCAN_SIZE = 200;
    private static final int MAX_OPERATION_HISTORY_ROWS = 50;

    private final SecurityUsers securityUsers;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ConsoleDisplayNameResolver displayNameResolver;
    private final PlatformAuditWriter platformAuditWriter;

    /**
     * 注入平台用户查询所需服务和 Mapper，Mapper 不可用时保留安全用户演示兜底路径。
     */
    @Autowired
    public PlatformUserQueryService(SecurityUsers securityUsers,
                                    ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                    ConsoleDisplayNameResolver displayNameResolver) {
        this.securityUsers = securityUsers;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.displayNameResolver = displayNameResolver;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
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
                // 搜索只在平台用户基础字段内展开，避免把查询语义扩散到关联业务表。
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
        return fallbackPlatformUsers(normalizedStatus, normalizedKeyword);
    }

    /**
     * 将真实用户账号转换为平台用户列表字段，明确排除 password_hash 等敏感字段。
     */
    public Map<String, Object> userAccountRow(UserAccount account) {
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
        List<AuditLog> logs = queryPlatformUserOperationLogs(auditLogMapper,
                normalizedAction, parsedStartTime, parsedEndTime, userId);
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
            if (rows.size() >= MAX_OPERATION_HISTORY_ROWS) {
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
     * 查询平台用户操作相关审计日志，查询失败时降级为空列表避免暴露 SQL 或堆栈。
     */
    private List<AuditLog> queryPlatformUserOperationLogs(AuditLogMapper auditLogMapper, String normalizedAction,
                                                          LocalDateTime startTime, LocalDateTime endTime,
                                                          Long userId) {
        try {
            QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                    .in("action", "user.created", "user.password_reset", "user.role_changed",
                            "user.status_changed", "user.status_changed_batch");
            if (normalizedAction != null) {
                query.eq("action", normalizedAction);
            }
            if (startTime != null) {
                query.ge("created_at", startTime);
            }
            if (endTime != null) {
                query.le("created_at", endTime);
            }
            return auditLogMapper.selectList(query
                    .orderByDesc("created_at")
                    .last("limit " + MAX_OPERATION_LOG_SCAN_SIZE));
        } catch (RuntimeException ex) {
            log.warn("平台用户操作历史查询失败，已返回空列表: userId={}, errorType={}",
                    userId, ex.getClass().getSimpleName());
            return new ArrayList<>();
        }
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
     * 从安全用户服务生成演示兜底行，仍然排除登录密码摘要字段。
     */
    private List<Map<String, Object>> fallbackPlatformUsers(String normalizedStatus, String normalizedKeyword) {
        List<Map<String, Object>> rows = new ArrayList<>();
        Iterable<SecurityUserRecord> users = securityUsers == null ? null : securityUsers.listUsers();
        if (users != null) {
            for (SecurityUserRecord record : users) {
                rows.add(row("userId", record.getUserId(), "email", record.getEmail(), "name", record.getName(),
                        "userType", record.getUserType(), "roleCode", record.getRoleCode(), "status", "active"));
            }
        }
        return filterPlatformUsers(rows, normalizedStatus, normalizedKeyword);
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
                "detail", ConsoleAuditDetailSanitizer.sanitize(log.getDetail()),
                "actorUserId", log.getActorUserId(),
                "actor", displayNameResolver.nullableActorName(log.getActorUserId()),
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
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
    }

    /**
     * 获取用户 Mapper，平台用户历史必须基于真实账号校验，不允许从演示数据推断权限边界。
     */
    private UserAccountMapper requireUserAccountMapper() {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalStateException("用户数据服务不可用");
        }
        return userAccountMapper;
    }

    /**
     * 执行大小写不敏感的包含判断，用于演示数据兜底筛选。
     */
    private boolean containsKeyword(Object value, String loweredKeyword) {
        return value != null && String.valueOf(value).toLowerCase().contains(loweredKeyword);
    }

    /**
     * 将可选字符串统一去空白，空字符串按 null 处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 将筛选输入转换为审计中的填写状态，避免把账号、IP 或业务明细写入审计摘要。
     */
    private String filledLabel(String value) {
        return optionalString(value) == null ? "未填写" : "已填写";
    }

    /**
     * 转义 CSV 字段，避免逗号、换行或引号破坏导出结构。
     */
    private String csvValue(Object value) {
        return ConsoleCsvExporter.csvValue(value);
    }

    /**
     * 构造保持插入顺序的展示行，便于导出或测试稳定读取字段。
     */
    private Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        if (keyValues == null) {
            return row;
        }
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
