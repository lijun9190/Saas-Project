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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台订阅到期提醒历史服务，负责从审计日志中读取续费提醒记录并生成脱敏展示行。
 */
@Service
public class PlatformSubscriptionExpiryReminderHistoryService {
    private final SecurityUsers securityUsers;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入租户、用户和审计 Mapper，用于按企业精确追踪订阅到期提醒历史。
     */
    @Autowired
    public PlatformSubscriptionExpiryReminderHistoryService(SecurityUsers securityUsers,
                                                            ObjectProvider<TenantMapper> tenantMapperProvider,
                                                            ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.securityUsers = securityUsers;
        this.tenantMapperProvider = tenantMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询指定租户最近订阅到期提醒历史，复用平台审计日志，不新增提醒历史表。
     */
    public List<Map<String, Object>> platformSubscriptionExpiryReminderHistory(Long tenantId) {
        Tenant tenant = requireTenantForPlatformAction(tenantId);
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        String singlePrefix = subscriptionReminderDetailPrefix(tenant.getId(), false);
        String batchPrefix = subscriptionReminderDetailPrefix(tenant.getId(), true);
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>()
                .eq("action", "subscription.expiry_reminded")
                // tenantId 后跟中文逗号，避免 tenantId=88 误匹配 tenantId=889。
                .and(wrapper -> wrapper.likeRight("detail", singlePrefix).or().likeRight("detail", batchPrefix))
                .orderByDesc("created_at")
                .last("limit 100");
        List<AuditLog> logs = auditLogMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            if (!isSubscriptionReminderHistoryLog(log, singlePrefix, batchPrefix)) {
                continue;
            }
            rows.add(platformSubscriptionExpiryReminderHistoryRow(tenant.getId(), log));
            if (rows.size() >= 20) {
                break;
            }
        }
        return rows;
    }

    /**
     * 生成订阅到期提醒审计详情前缀，tenantId 后固定接中文逗号，保证按租户精确匹配。
     */
    private String subscriptionReminderDetailPrefix(Long tenantId, boolean batch) {
        return (batch ? "订阅到期批量提醒 tenantId=" : "订阅到期提醒 tenantId=") + tenantId + "，";
    }

    /**
     * 对 Mapper 查询结果做内存兜底过滤，避免测试桩、历史脏数据或数据库 LIKE 差异放宽租户边界。
     */
    private boolean isSubscriptionReminderHistoryLog(AuditLog log, String singlePrefix, String batchPrefix) {
        return log != null
                && "subscription.expiry_reminded".equals(log.getAction())
                && log.getDetail() != null
                && (log.getDetail().startsWith(singlePrefix) || log.getDetail().startsWith(batchPrefix));
    }

    /**
     * 将提醒审计转换为平台弹窗展示字段，只返回时间、渠道、备注摘要和操作者等脱敏运营信息。
     */
    private Map<String, Object> platformSubscriptionExpiryReminderHistoryRow(Long tenantId, AuditLog log) {
        String detail = sanitizedAuditDetail(log.getDetail());
        return row(
                "id", log.getId(),
                "tenantId", tenantId,
                "channel", extractAuditDetailValue(detail, "channel="),
                "noteSummary", summarizeReminderNote(extractAuditDetailValue(detail, "note=")),
                "actorUserId", log.getActorUserId(),
                "actor", nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 平台操作指定租户前先确认租户存在，避免对脏编号返回误导性历史。
     */
    private Tenant requireTenantForPlatformAction(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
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
     * 从结构化审计摘要中提取指定字段值，字段之间使用中文逗号分隔。
     */
    private String extractAuditDetailValue(String detail, String key) {
        if (detail == null) {
            return null;
        }
        int start = detail.indexOf(key);
        if (start < 0) {
            return null;
        }
        int valueStart = start + key.length();
        int valueEnd = detail.indexOf("，", valueStart);
        if (valueEnd < 0) {
            valueEnd = detail.length();
        }
        String value = detail.substring(valueStart, valueEnd).trim();
        return value.isEmpty() ? null : value;
    }

    /**
     * 截断提醒备注摘要，避免运营输入的长文本撑爆列表，同时复用敏感审计兜底脱敏。
     */
    private String summarizeReminderNote(String note) {
        String sanitizedNote = sanitizedAuditDetail(note);
        if (sanitizedNote == null) {
            return null;
        }
        return sanitizedNote.length() > 80 ? sanitizedNote.substring(0, 80) + "..." : sanitizedNote;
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
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
