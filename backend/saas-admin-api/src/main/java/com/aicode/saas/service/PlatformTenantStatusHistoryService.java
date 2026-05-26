package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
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

/**
 * 平台租户状态历史服务，负责企业启停用审计的查询、筛选和脱敏导出。
 */
@Service
public class PlatformTenantStatusHistoryService {
    private final SecurityUsers securityUsers;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入租户、用户和审计 Mapper，用于从真实审计记录中构建企业状态变更历史。
     */
    @Autowired
    public PlatformTenantStatusHistoryService(SecurityUsers securityUsers,
                                              ObjectProvider<TenantMapper> tenantMapperProvider,
                                              ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                              ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.securityUsers = securityUsers;
        this.tenantMapperProvider = tenantMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询平台租户状态变更历史，先确认企业存在，再从平台级审计日志中按动作和详情前缀读取最近记录。
     */
    public List<Map<String, Object>> platformTenantStatusHistory(Long tenantId) {
        return platformTenantStatusHistory(tenantId, null, null, null);
    }

    /**
     * 查询平台租户状态变更历史，支持按目标状态和时间范围筛选，筛选前仍先校验企业存在。
     */
    public List<Map<String, Object>> platformTenantStatusHistory(Long tenantId, String status,
                                                                 String startTime, String endTime) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        String normalizedStatus = normalizeTenantStatusHistoryStatus(status);
        LocalDateTime parsedStartTime = parseTenantStatusHistoryTime(startTime, false);
        LocalDateTime parsedEndTime = parseTenantStatusHistoryTime(endTime, true);
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        String detailPrefix = tenantStatusHistoryDetailPrefix(tenantId);
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                .eq("action", "tenant.status_changed")
                // 历史平台审计 tenant_id 为空，只能依赖稳定详情前缀定位目标租户，避免改变既有写入语义。
                .likeRight("detail", detailPrefix);
        if (normalizedStatus != null) {
            query.like("detail", tenantStatusHistoryStatusText(normalizedStatus));
        }
        if (parsedStartTime != null) {
            query.ge("created_at", parsedStartTime);
        }
        if (parsedEndTime != null) {
            query.le("created_at", parsedEndTime);
        }
        List<AuditLog> logs = auditLogMapper.selectList(query
                .orderByDesc("created_at")
                .last("limit 200"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            if (!isTenantStatusHistoryLog(log, detailPrefix)) {
                continue;
            }
            if (!isTenantStatusHistoryLogInRange(log, normalizedStatus, parsedStartTime, parsedEndTime)) {
                continue;
            }
            rows.add(platformTenantStatusHistoryRow(tenantId, log));
            if (rows.size() >= 20) {
                break;
            }
        }
        return rows;
    }

    /**
     * 导出平台租户状态变更历史，复用列表筛选结果和脱敏详情，避免导出绕过敏感信息保护。
     */
    public Map<String, Object> exportPlatformTenantStatusHistory(Long tenantId, String status,
                                                                 String startTime, String endTime) {
        List<Map<String, Object>> rows = platformTenantStatusHistory(tenantId, status, startTime, endTime);
        return row(
                "filename", "platform-tenant-" + tenantId + "-status-history.csv",
                "content", platformTenantStatusHistoryExportCsv(rows),
                "count", rows.size()
        );
    }

    /**
     * 校验租户状态历史的状态筛选值，空值表示不筛选，非空只允许系统状态枚举。
     */
    private String normalizeTenantStatusHistoryStatus(String status) {
        String normalizedStatus = optionalString(status);
        if (normalizedStatus == null) {
            return null;
        }
        if ("active".equals(normalizedStatus) || "inactive".equals(normalizedStatus)) {
            return normalizedStatus;
        }
        throw new IllegalArgumentException("租户状态历史状态只能是 active 或 inactive");
    }

    /**
     * 解析租户状态历史时间筛选参数，兼容日期和 ISO LocalDateTime 字符串。
     */
    private LocalDateTime parseTenantStatusHistoryTime(String value, boolean endOfDay) {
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
            throw new IllegalArgumentException("租户状态历史时间格式不正确");
        }
    }

    /**
     * 生成详情中的状态筛选片段，复用既有审计详情格式而不改变历史写入语义。
     */
    private String tenantStatusHistoryStatusText(String status) {
        return "状态更新为 " + status;
    }

    /**
     * 在内存中再次应用状态和时间筛选，保证测试桩或数据库方言差异不会放宽响应边界。
     */
    private boolean isTenantStatusHistoryLogInRange(AuditLog log, String status,
                                                   LocalDateTime startTime, LocalDateTime endTime) {
        if (log == null) {
            return false;
        }
        if (status != null && (log.getDetail() == null
                || !log.getDetail().contains(tenantStatusHistoryStatusText(status)))) {
            return false;
        }
        LocalDateTime createdAt = log.getCreatedAt();
        if (startTime != null && (createdAt == null || createdAt.isBefore(startTime))) {
            return false;
        }
        return endTime == null || (createdAt != null && !createdAt.isAfter(endTime));
    }

    /**
     * 生成平台租户状态历史 CSV，详情字段来自展示行，确保导出内容复用统一脱敏结果。
     */
    private String platformTenantStatusHistoryExportCsv(List<Map<String, Object>> rows) {
        StringBuilder content = new StringBuilder("时间,动作,详情,操作者\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("createdAt"))).append(',')
                    .append(csvValue(row.get("action"))).append(',')
                    .append(csvValue(row.get("detail"))).append(',')
                    .append(csvValue(row.get("actor"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成租户状态历史审计详情前缀，末尾空格用于避免租户 88 误匹配 889。
     */
    private String tenantStatusHistoryDetailPrefix(Long tenantId) {
        return "平台租户 " + tenantId + " ";
    }

    /**
     * 对 Mapper 返回的审计日志做兜底过滤，防止测试桩或历史脏数据绕过 SQL 条件进入响应。
     */
    private boolean isTenantStatusHistoryLog(AuditLog log, String detailPrefix) {
        return log != null
                && "tenant.status_changed".equals(log.getAction())
                && log.getDetail() != null
                && log.getDetail().startsWith(detailPrefix);
    }

    /**
     * 将租户状态变更审计转换为接口展示字段，只返回非敏感的动作、详情、操作者和时间。
     */
    private Map<String, Object> platformTenantStatusHistoryRow(Long tenantId, AuditLog log) {
        return row(
                "id", log.getId(),
                "tenantId", tenantId,
                "action", log.getAction(),
                "actionLabel", "状态变更",
                "detail", sanitizedAuditDetail(log.getDetail()),
                "actorUserId", log.getActorUserId(),
                "actor", nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 获取租户 Mapper，缺失时返回清晰业务错误，避免空指针暴露实现细节。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户存储不可用");
        }
        return tenantMapper;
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
     * 查询用户账号基础信息，调用方只使用姓名等非敏感展示字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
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
}
