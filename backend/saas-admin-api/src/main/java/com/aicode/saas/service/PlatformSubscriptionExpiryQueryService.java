package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.security.SecurityUsers;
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
 * 平台订阅到期查询服务，负责续费风险队列的筛选、脱敏审计和安全 CSV 导出。
 */
@Service
public class PlatformSubscriptionExpiryQueryService {
    private final SecurityUsers securityUsers;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入套餐、租户、订阅和审计 Mapper，用于构建平台订阅到期运营队列。
     */
    @Autowired
    public PlatformSubscriptionExpiryQueryService(SecurityUsers securityUsers,
                                                  ObjectProvider<PlanMapper> planMapperProvider,
                                                  ObjectProvider<TenantMapper> tenantMapperProvider,
                                                  ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.securityUsers = securityUsers;
        this.planMapperProvider = planMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询平台订阅到期运营队列，默认只返回已到期、即将到期和待核对订阅，便于运营集中处理续费风险。
     */
    public List<Map<String, Object>> platformSubscriptionExpiries(String expiryStatus, String planCode, String keyword) {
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
     * 查询平台订阅到期运营队列并写入脱敏查看审计，只记录筛选摘要和状态数量，不记录租户名称。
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
     * 导出平台订阅到期运营队列，CSV 只包含续费排查字段，不输出支付流水、失败原因或任何凭证信息。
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
     * 将订阅记录转换为平台到期运营字段，只包含租户、套餐和到期状态等安全排查信息。
     */
    private Map<String, Object> platformSubscriptionExpiryRow(Subscription subscription) {
        Tenant tenant = loadTenantForDisplay(subscription.getTenantId());
        String expiryStatus = subscriptionExpiryStatus(subscription);
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "tenantName", tenant == null ? "租户-" + subscription.getTenantId() : tenant.getName(),
                "tenantStatus", tenant == null ? "unknown" : tenant.getStatus(),
                "planCode", subscription.getPlanCode(),
                "planName", planName(subscription.getPlanCode()),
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
     * 生成订阅到期导出的脱敏筛选摘要，关键字只记录是否填写，避免把租户名称或业务线索写入审计详情。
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
     * 汇总订阅到期列表查看审计摘要，只记录返回数量和到期状态分布，避免把企业名称或支付排障字段写入审计。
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
     * 查询套餐名称，真实套餐缺失时保留套餐编码方便平台发现历史订单脏数据。
     */
    private String planName(String planCode) {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null || planCode == null) {
            return "套餐-" + planCode;
        }
        Plan plan = planMapper.selectById(planCode);
        return plan == null ? "套餐-" + planCode : plan.getName();
    }

    /**
     * 计算订阅到期运营状态，平台只需要状态枚举和剩余天数，不暴露支付流水或其他敏感排障字段。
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
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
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
     * 判断文本是否包含关键字，统一做小写比较以兼容演示数据过滤。
     */
    private boolean containsKeyword(Object value, String loweredKeyword) {
        if (value == null) {
            return false;
        }
        return String.valueOf(value).toLowerCase().contains(loweredKeyword);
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
