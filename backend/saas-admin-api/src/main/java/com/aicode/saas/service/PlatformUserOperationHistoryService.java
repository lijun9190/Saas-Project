package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.security.SecurityUsers;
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

/**
 * 平台用户操作历史服务，负责账号运营审计的查询、脱敏导出和访问审计。
 */
@Service
public class PlatformUserOperationHistoryService {
    private static final Logger log = LoggerFactory.getLogger(PlatformUserOperationHistoryService.class);

    private final SecurityUsers securityUsers;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入平台用户和审计日志 Mapper，用于从真实审计记录中构建平台账号操作历史。
     */
    @Autowired
    public PlatformUserOperationHistoryService(SecurityUsers securityUsers,
                                               ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                               ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.securityUsers = securityUsers;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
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
     * 获取用户账号 Mapper，缺失时返回清晰业务错误，避免空指针暴露实现细节。
     */
    private UserAccountMapper requireUserAccountMapper() {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            throw new IllegalStateException("用户账号存储不可用");
        }
        return userAccountMapper;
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
     * 将敏感筛选值压缩为是否填写，减少审计日志二次泄露风险。
     */
    private String filledLabel(String value) {
        return optionalString(value) == null ? "未填写" : "已填写";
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
}
