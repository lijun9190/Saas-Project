package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import com.aicode.saas.service.support.ConsoleCsvExporter;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 平台订阅到期查询服务，负责到期运营队列、导出和提醒历史等平台读模型。
 */
@Service
public class PlatformSubscriptionExpiryQueryService {
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final ConsoleDisplayNameResolver displayNameResolver;
    private final PlatformAuditWriter platformAuditWriter;

    /**
     * 注入订阅到期查询所需 Mapper 和展示组件，Mapper 缺失时保留演示兜底以兼容无数据库环境。
     */
    @Autowired
    public PlatformSubscriptionExpiryQueryService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                  ObjectProvider<TenantMapper> tenantMapperProvider,
                                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                  PlatformPlanQueryService platformPlanQueryService,
                                                  ConsoleDisplayNameResolver displayNameResolver) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.platformPlanQueryService = platformPlanQueryService;
        this.displayNameResolver = displayNameResolver;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
    }

    /**
     * 查询平台订阅到期运营队列，默认只返回已到期、即将到期和待核对订阅。
     */
    public List<Map<String, Object>> platformSubscriptionExpiries(String expiryStatus, String planCode,
                                                                  String keyword) {
        String normalizedExpiryStatus = normalizeSubscriptionExpiryFilter(expiryStatus);
        String normalizedPlanCode = optionalString(planCode);
        String normalizedKeyword = optionalString(keyword);
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return filterPlatformSubscriptionExpiryRows(demoPlatformSubscriptionExpiries(),
                    normalizedExpiryStatus, normalizedPlanCode, normalizedKeyword);
        }
        QueryWrapper<Subscription> query = new QueryWrapper<Subscription>()
                .eq("status", "active")
                .orderByAsc("expires_at");
        if (normalizedPlanCode != null) {
            query.eq("plan_code", normalizedPlanCode);
        }
        List<Subscription> subscriptions = subscriptionMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (subscriptions != null) {
            for (Subscription subscription : subscriptions) {
                rows.add(platformSubscriptionExpiryRow(subscription));
            }
        }
        return filterPlatformSubscriptionExpiryRows(rows, normalizedExpiryStatus, normalizedPlanCode, normalizedKeyword);
    }

    /**
     * 查询平台订阅到期运营队列并写入脱敏查看审计，只记录筛选摘要和状态数量。
     */
    public List<Map<String, Object>> platformSubscriptionExpiries(Long actorUserId, String expiryStatus,
                                                                  String planCode, String keyword) {
        List<Map<String, Object>> rows = platformSubscriptionExpiries(expiryStatus, planCode, keyword);
        writePlatformAuditLog(actorUserId, "platform.subscription_expiry_list_viewed",
                "平台查看订阅到期列表，筛选=" + subscriptionExpiryFilterSummary(expiryStatus, planCode, keyword)
                        + "，" + subscriptionExpiryListAuditSummary(rows));
        return rows;
    }

    /**
     * 导出平台订阅到期运营队列，CSV 字段限定为续费排查所需的安全字段。
     */
    public Map<String, Object> exportPlatformSubscriptionExpiries(String expiryStatus, String planCode, String keyword) {
        return exportPlatformSubscriptionExpiries(null, expiryStatus, planCode, keyword);
    }

    /**
     * 导出平台订阅到期运营队列并写入平台审计，审计只记录脱敏筛选摘要和导出数量。
     */
    public Map<String, Object> exportPlatformSubscriptionExpiries(Long actorUserId, String expiryStatus,
                                                                  String planCode, String keyword) {
        List<Map<String, Object>> rows = platformSubscriptionExpiries(expiryStatus, planCode, keyword);
        Map<String, Object> result = row(
                "filename", "platform-subscription-expiries.csv",
                "content", platformSubscriptionExpiryExportCsv(rows),
                "count", rows.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.subscription_expiry_list_exported",
                    "平台导出订阅到期列表，筛选=" + subscriptionExpiryFilterSummary(expiryStatus, planCode, keyword)
                            + "，数量=" + rows.size());
        }
        return result;
    }

    /**
     * 查询指定租户最近订阅到期提醒历史，复用平台审计日志并按 tenantId 前缀精确匹配。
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
     * 将订阅记录转换为平台到期运营字段，只包含租户、套餐和到期状态等安全排查信息。
     */
    private Map<String, Object> platformSubscriptionExpiryRow(Subscription subscription) {
        Tenant tenant = loadTenantForDisplay(subscription.getTenantId());
        String expiryStatus = subscriptionExpiryStatus(subscription);
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "tenantName", tenant == null
                        ? displayNameResolver.tenantName(subscription.getTenantId()) : tenant.getName(),
                "tenantStatus", tenant == null ? "unknown" : tenant.getStatus(),
                "planCode", subscription.getPlanCode(),
                "planName", platformPlanQueryService.planName(subscription.getPlanCode()),
                "subscriptionStatus", subscription.getStatus(),
                "expiryStatus", expiryStatus,
                "remainingDays", subscriptionRemainingDays(subscription),
                "expiresAt", subscription.getExpiresAt()
        );
    }

    /**
     * 统一过滤订阅到期行，默认隐藏正常订阅，只保留需要运营处理的续费风险。
     */
    private List<Map<String, Object>> filterPlatformSubscriptionExpiryRows(List<Map<String, Object>> rows,
                                                                           String expiryStatus,
                                                                           String planCode,
                                                                           String keyword) {
        return rows.stream()
                .filter(row -> expiryStatus == null
                        ? !"active".equals(row.get("expiryStatus"))
                        : expiryStatus.equals(row.get("expiryStatus")))
                .filter(row -> planCode == null || planCode.equals(row.get("planCode")))
                .filter(row -> keyword == null
                        || containsKeyword(row.get("tenantName"), keyword.toLowerCase())
                        || containsKeyword(row.get("tenantId"), keyword.toLowerCase()))
                .collect(Collectors.toList());
    }

    /**
     * 生成订阅到期队列导出 CSV，字段限定在运营可见范围内。
     */
    private String platformSubscriptionExpiryExportCsv(List<Map<String, Object>> rows) {
        StringBuilder content = new StringBuilder("租户ID,租户名称,租户状态,套餐编码,套餐名称,订阅状态,到期状态,剩余天数,到期时间\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("tenantId"))).append(',')
                    .append(csvValue(row.get("tenantName"))).append(',')
                    .append(csvValue(row.get("tenantStatus"))).append(',')
                    .append(csvValue(row.get("planCode"))).append(',')
                    .append(csvValue(row.get("planName"))).append(',')
                    .append(csvValue(row.get("subscriptionStatus"))).append(',')
                    .append(csvValue(row.get("expiryStatus"))).append(',')
                    .append(csvValue(row.get("remainingDays"))).append(',')
                    .append(csvValue(row.get("expiresAt"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成订阅到期导出的脱敏筛选摘要，关键字只记录是否填写。
     */
    private String subscriptionExpiryFilterSummary(String expiryStatus, String planCode, String keyword) {
        String normalizedExpiryStatus = normalizeSubscriptionExpiryFilter(expiryStatus);
        String normalizedPlanCode = optionalString(planCode);
        String normalizedKeyword = optionalString(keyword);
        return "expiryStatus=" + (normalizedExpiryStatus == null ? "全部" : normalizedExpiryStatus)
                + "，planCode=" + (normalizedPlanCode == null ? "全部" : normalizedPlanCode)
                + "，keyword=" + (normalizedKeyword == null ? "未填写" : "已填写");
    }

    /**
     * 汇总订阅到期列表查看审计摘要，只记录返回数量和到期状态分布。
     */
    private String subscriptionExpiryListAuditSummary(List<Map<String, Object>> rows) {
        int count = rows == null ? 0 : rows.size();
        long expiredCount = 0;
        long expiringSoonCount = 0;
        long unknownCount = 0;
        long activeCount = 0;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String expiryStatus = optionalString(row.get("expiryStatus"));
                if ("expired".equals(expiryStatus)) {
                    expiredCount++;
                } else if ("expiringSoon".equals(expiryStatus)) {
                    expiringSoonCount++;
                } else if ("unknown".equals(expiryStatus)) {
                    unknownCount++;
                } else if ("active".equals(expiryStatus)) {
                    activeCount++;
                }
            }
        }
        return "count=" + count
                + "，expiredCount=" + expiredCount
                + "，expiringSoonCount=" + expiringSoonCount
                + "，unknownCount=" + unknownCount
                + "，activeCount=" + activeCount;
    }

    /**
     * 数据库不可用时返回少量演示订阅到期行，保证平台菜单在演示环境仍可打开。
     */
    private List<Map<String, Object>> demoPlatformSubscriptionExpiries() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("subscriptionId", 601L, "tenantId", 1L, "tenantName", "星河科技", "tenantStatus", "active",
                "planCode", "free", "planName", "免费版", "subscriptionStatus", "active",
                "expiryStatus", "expiringSoon", "remainingDays", 3L, "expiresAt", LocalDateTime.now().plusDays(3)));
        rows.add(row("subscriptionId", 602L, "tenantId", 2L, "tenantName", "北辰咨询", "tenantStatus", "active",
                "planCode", "professional", "planName", "专业版", "subscriptionStatus", "active",
                "expiryStatus", "unknown", "remainingDays", null, "expiresAt", null));
        return rows;
    }

    /**
     * 规范化订阅到期状态筛选，只接受平台工作台已定义的状态枚举。
     */
    private String normalizeSubscriptionExpiryFilter(String value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("active".equals(status) || "expiringSoon".equals(status)
                || "expired".equals(status) || "unknown".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("订阅到期状态无效");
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
        String detail = log.getDetail();
        return row(
                "id", log.getId(),
                "tenantId", tenantId,
                "channel", extractAuditDetailValue(detail, "channel="),
                "noteSummary", summarizeReminderNote(extractAuditDetailValue(detail, "note=")),
                "actorUserId", log.getActorUserId(),
                "actor", displayNameResolver.nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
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
        String sanitizedNote = ConsoleAuditDetailSanitizer.sanitize(note);
        if (sanitizedNote == null) {
            return null;
        }
        return sanitizedNote.length() > 80 ? sanitizedNote.substring(0, 80) + "..." : sanitizedNote;
    }

    /**
     * 平台查询指定租户前先确认租户存在，避免对脏编号返回误导性历史。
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
     * 查询租户展示信息，订阅队列允许历史脏数据以占位形式展示，方便平台后续清理。
     */
    private Tenant loadTenantForDisplay(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null || tenantId == null) {
            return null;
        }
        return tenantMapper.selectById(tenantId);
    }

    /**
     * 计算订阅到期运营状态，平台只需要状态枚举和剩余天数。
     */
    private String subscriptionExpiryStatus(Subscription subscription) {
        Long remainingDays = subscriptionRemainingDays(subscription);
        if (remainingDays == null) {
            return "unknown";
        }
        if (subscription.getExpiresAt().isBefore(LocalDateTime.now())) {
            return "expired";
        }
        if (remainingDays <= 7L) {
            return "expiringSoon";
        }
        return "active";
    }

    /**
     * 按日期粒度计算订阅剩余天数，已过期统一归零，避免前端展示负数造成运营误判。
     */
    private Long subscriptionRemainingDays(Subscription subscription) {
        if (subscription == null || subscription.getExpiresAt() == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return Math.max(0L, days);
    }

    /**
     * 获取租户 Mapper，提醒历史必须基于真实租户编号查询。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于筛选逻辑表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 判断文本是否包含关键字，统一做小写比较以兼容演示数据过滤。
     */
    private boolean containsKeyword(Object value, String loweredKeyword) {
        if (value == null) {
            return false;
        }
        return String.valueOf(value).toLowerCase().contains(loweredKeyword);
    }

    /**
     * 转义 CSV 字段，处理逗号、引号和换行，避免导出内容破坏表格结构。
     */
    private String csvValue(Object value) {
        return ConsoleCsvExporter.csvValue(value);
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
