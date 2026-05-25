package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 平台运营统计查询服务，集中计算运营概览和收入趋势，避免控制台服务直接散落列表聚合逻辑。
 */
@Service
public class PlatformMetricsQueryService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入平台统计所需 Mapper，Mapper 不可用时由调用方传入演示数据作为兜底。
     */
    public PlatformMetricsQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<LeadMapper> leadMapperProvider,
                                       ObjectProvider<OrderMapper> orderMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询平台概览指标，优先读取真实表，表或 Mapper 不可用时使用调用方传入的演示列表兜底。
     */
    public Map<String, Object> platformOverview(List<Map<String, Object>> fallbackTenants,
                                                List<Map<String, Object>> fallbackOrders,
                                                long fallbackLeadCount) {
        List<Tenant> tenants = loadTenants();
        List<Order> orders = loadOrders();
        List<Map<String, Object>> tenantRows = useFallbackRows(tenants, fallbackTenants)
                ? fallbackTenants : tenantMetricRows(tenants);
        List<Map<String, Object>> orderRows = useFallbackRows(orders, fallbackOrders)
                ? fallbackOrders : orderMetricRows(orders);
        long leadCount = countAllLeads(fallbackLeadCount);
        long recent7PaidTenantCount = recent7PaidTenantCount(orderRows);
        Map<String, Object> renewalMetrics = recent7RenewalMetrics(orderRows);
        Map<String, Object> reminderEffectMetrics = recent7ExpiryReminderEffectMetrics(orderRows);
        return row(
                "tenantCount", tenantRows.size(),
                "activeTenantCount", countTenantsByStatus(tenantRows, "active"),
                "inactiveTenantCount", countTenantsByStatus(tenantRows, "inactive"),
                "activeTenantRate", ratePercent(countTenantsByStatus(tenantRows, "active"), tenantRows.size()),
                "inactiveTenantRate", ratePercent(countTenantsByStatus(tenantRows, "inactive"), tenantRows.size()),
                "paidOrderCount", countOrdersByStatus(orderRows, "paid"),
                "pendingOrderCount", countOrdersByStatus(orderRows, "pending"),
                "failedOrderCount", countOrdersByStatus(orderRows, "failed"),
                "paidAmountCent", sumPaidAmountCent(orderRows),
                "paymentSuccessRate", ratePercent(countOrdersByStatus(orderRows, "paid"), orderRows.size()),
                "failedOrderRate", ratePercent(countOrdersByStatus(orderRows, "failed"), orderRows.size()),
                "averagePaidOrderAmountCent", averagePaidOrderAmountCent(orderRows),
                "recent7PaidTenantCount", recent7PaidTenantCount,
                "recent7PaidTenantRate", ratePercent(recent7PaidTenantCount, tenantRows.size()),
                "recent7RenewalOrderCount", renewalMetrics.get("orderCount"),
                "recent7RenewalAmountCent", renewalMetrics.get("amountCent"),
                "recent7RenewalTenantCount", renewalMetrics.get("tenantCount"),
                "recent7RenewalOrderRate", renewalMetrics.get("orderRate"),
                "recent7ExpiryReminderCount", reminderEffectMetrics.get("reminderCount"),
                "recent7ExpiryReminderTenantCount", reminderEffectMetrics.get("reminderTenantCount"),
                "recent7ExpiryReminderRenewalOrderCount", reminderEffectMetrics.get("renewalOrderCount"),
                "recent7ExpiryReminderRenewalAmountCent", reminderEffectMetrics.get("renewalAmountCent"),
                "recent7ExpiryReminderRenewalTenantCount", reminderEffectMetrics.get("renewalTenantCount"),
                "recent7ExpiryReminderRenewalRate", reminderEffectMetrics.get("renewalRate"),
                "customerUsage", sumCustomerUsage(tenantRows),
                "leadCount", leadCount,
                "revenueByChannel", revenueByDimension(orderRows, "channel"),
                "revenueByPlan", revenueByDimension(orderRows, "planCode"),
                "revenueTrend", revenueTrend(orderRows)
        );
    }

    /**
     * 查询平台租户健康度摘要，按租户状态和最近 7 天订单信号聚合，不返回企业名称、联系人或订单明细。
     */
    public Map<String, Object> platformTenantHealthSummary(List<Map<String, Object>> fallbackTenants,
                                                           List<Map<String, Object>> fallbackOrders) {
        List<Tenant> tenants = loadTenants();
        List<Order> orders = loadOrders();
        List<Map<String, Object>> tenantRows = useFallbackRows(tenants, fallbackTenants)
                ? fallbackTenants : tenantMetricRows(tenants);
        List<Map<String, Object>> orderRows = useFallbackRows(orders, fallbackOrders)
                ? fallbackOrders : orderMetricRows(orders);
        Set<Long> recentPaidTenantIds = recentTenantIdsByOrderStatus(orderRows, "paid");
        Set<Long> recentFailedTenantIds = recentTenantIdsByOrderStatus(orderRows, "failed");
        Set<Long> recentPendingTenantIds = recentTenantIdsByOrderStatus(orderRows, "pending");
        List<Map<String, Object>> buckets = tenantHealthBuckets(
                tenantRows, recentPaidTenantIds, recentFailedTenantIds, recentPendingTenantIds);
        return row(
                "tenantCount", tenantRows.size(),
                "recent7ActiveTenantCount", countHealthStatus(buckets, "healthy"),
                "riskTenantCount", countRiskTenants(buckets, recentFailedTenantIds),
                "followUpTenantCount", countHealthStatus(buckets, "follow_up"),
                "tenantHealthBuckets", buckets
        );
    }

    /**
     * 查询平台 CRM 使用趋势摘要，按最近 7 天线索和客户创建量聚合，只返回运营统计字段。
     */
    public Map<String, Object> platformUsageTrendSummary(List<Map<String, Object>> fallbackTenants) {
        List<Tenant> tenants = loadTenants();
        List<Map<String, Object>> tenantRows = useFallbackRows(tenants, fallbackTenants)
                ? fallbackTenants : tenantMetricRows(tenants);
        List<Lead> leads = loadLeads();
        List<Customer> customers = loadCustomers();
        List<Map<String, Object>> usageTrend = crmUsageTrend(leads, customers);
        List<Map<String, Object>> usageBuckets = tenantUsageBuckets(tenantRows, leads, customers);
        return row(
                "trendDays", 7,
                "recent7LeadCount", recent7LeadCount(leads),
                "recent7CustomerCount", recent7CustomerCount(customers),
                "growthTenantCount", countUsageStatus(usageBuckets, "growth"),
                "silentTenantCount", countUsageStatus(usageBuckets, "silent"),
                "usageTrend", usageTrend,
                "tenantUsageBuckets", usageBuckets
        );
    }

    /**
     * 查询平台 CRM 留存摘要，按最近 7 天和前 7 天活跃信号聚合连续活跃和回流风险租户。
     */
    public Map<String, Object> platformRetentionSummary(List<Map<String, Object>> fallbackTenants) {
        List<Tenant> tenants = loadTenants();
        List<Map<String, Object>> tenantRows = useFallbackRows(tenants, fallbackTenants)
                ? fallbackTenants : tenantMetricRows(tenants);
        List<Lead> leads = loadLeads();
        List<Customer> customers = loadCustomers();
        RetentionWindow window = retentionWindow();
        List<Map<String, Object>> retentionBuckets = tenantRetentionBuckets(tenantRows, leads, customers, window);
        return row(
                "recentWindowStart", window.recentStart.toString(),
                "recentWindowEnd", window.recentEnd.toString(),
                "previousWindowStart", window.previousStart.toString(),
                "previousWindowEnd", window.previousEnd.toString(),
                "recent7ActiveTenantCount", countRetentionRecentActive(retentionBuckets),
                "previous7ActiveTenantCount", countRetentionPreviousActive(retentionBuckets),
                "retainedTenantCount", countRetentionStatus(retentionBuckets, "retained"),
                "reactivationRiskTenantCount", countRetentionStatus(retentionBuckets, "reactivation_risk"),
                "tenantRetentionBuckets", retentionBuckets
        );
    }

    /**
     * 查询单租户留存钻取，复用留存摘要口径，只输出目标租户的聚合状态和日期区间。
     */
    public Map<String, Object> platformTenantRetentionDetail(Long tenantId,
                                                             String tenantStatus,
                                                             List<Lead> fallbackLeads,
                                                             List<Customer> fallbackCustomers) {
        List<Lead> leads = loadLeads();
        List<Customer> customers = loadCustomers();
        if (leads.isEmpty() && fallbackLeads != null && !fallbackLeads.isEmpty()) {
            leads = fallbackLeads;
        }
        if (customers.isEmpty() && fallbackCustomers != null && !fallbackCustomers.isEmpty()) {
            customers = fallbackCustomers;
        }
        RetentionWindow window = retentionWindow();
        RetentionSignal signal = retentionSignalsByTenant(leads, customers, window).get(tenantId);
        boolean recentActive = signal != null && signal.recentCount > 0;
        boolean previousActive = signal != null && signal.previousCount > 0;
        String retentionStatus;
        String reasonCode;
        if (!"active".equals(safeText(tenantStatus, "unknown"))) {
            retentionStatus = "inactive";
            reasonCode = "tenant_inactive";
        } else if (recentActive && previousActive) {
            retentionStatus = "retained";
            reasonCode = "active_in_both_windows";
        } else if (!recentActive && previousActive) {
            retentionStatus = "reactivation_risk";
            reasonCode = "previous_active_only";
        } else if (recentActive) {
            retentionStatus = "new_active";
            reasonCode = "recent_active_only";
        } else {
            retentionStatus = "dormant";
            reasonCode = "no_activity_in_both_windows";
        }
        return row(
                "tenantId", tenantId,
                "recentWindowStart", window.recentStart.toString(),
                "recentWindowEnd", window.recentEnd.toString(),
                "previousWindowStart", window.previousStart.toString(),
                "previousWindowEnd", window.previousEnd.toString(),
                "recent7ActivityCount", signal == null ? 0L : signal.recentCount,
                "previous7ActivityCount", signal == null ? 0L : signal.previousCount,
                "retentionStatus", retentionStatus,
                "reasonCode", reasonCode
        );
    }

    /**
     * Mapper 在测试或演示模式下可能返回空集合；若调用方提供了兜底数据，则沿用原平台概览演示语义。
     */
    private boolean useFallbackRows(List<?> persistedRows, List<Map<String, Object>> fallbackRows) {
        return (persistedRows == null || persistedRows.isEmpty()) && fallbackRows != null && !fallbackRows.isEmpty();
    }

    /**
     * 读取真实租户列表；返回 null 表示应使用演示兜底，而不是把空库误判为演示数据。
     */
    private List<Tenant> loadTenants() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return null;
        }
        return tenantMapper.selectList(new QueryWrapper<Tenant>().orderByDesc("id"));
    }

    /**
     * 读取真实订单列表；收入趋势只会使用订单状态、金额和时间，不暴露流水号或失败原因。
     */
    private List<Order> loadOrders() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            return null;
        }
        return orderMapper.selectList(new QueryWrapper<Order>().orderByDesc("created_at"));
    }

    /**
     * 读取线索列表用于平台使用趋势聚合，后续接口只输出日期和数量，不暴露线索名称或联系方式。
     */
    private List<Lead> loadLeads() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            return new ArrayList<>();
        }
        return leadMapper.selectList(new QueryWrapper<Lead>().orderByDesc("created_at"));
    }

    /**
     * 读取客户列表用于平台使用趋势聚合，后续接口只输出日期和数量，不暴露客户名称或联系人。
     */
    private List<Customer> loadCustomers() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            return new ArrayList<>();
        }
        return customerMapper.selectList(new QueryWrapper<Customer>().orderByDesc("created_at"));
    }

    /**
     * 读取最近 7 天订阅到期提醒审计，只取动作、详情和时间字段，避免概览接口暴露审计详情原文。
     */
    private List<AuditLog> loadRecentExpiryReminderLogs() {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        LocalDateTime startTime = LocalDate.now().minusDays(6).atStartOfDay();
        LocalDateTime endTime = LocalDate.now().plusDays(1).atStartOfDay().minusNanos(1);
        return auditLogMapper.selectList(new QueryWrapper<AuditLog>()
                .eq("action", "subscription.expiry_reminded")
                .ge("created_at", startTime)
                .le("created_at", endTime)
                .orderByDesc("created_at"));
    }

    /**
     * 将租户实体转换为统计行，并按租户编号统计客户用量。
     */
    private List<Map<String, Object>> tenantMetricRows(List<Tenant> tenants) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tenants == null) {
            return rows;
        }
        for (Tenant tenant : tenants) {
            rows.add(row(
                    "tenantId", tenant.getId(),
                    "status", tenant.getStatus(),
                    "usage", countCustomers(tenant.getId())
            ));
        }
        return rows;
    }

    /**
     * 将订单实体转换为统计行，刻意排除支付流水号、失败原因等排障字段，避免概览统计泄露敏感信息。
     */
    private List<Map<String, Object>> orderMetricRows(List<Order> orders) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (orders == null) {
            return rows;
        }
        for (Order order : orders) {
            rows.add(row(
                    "tenantId", order.getTenantId(),
                    "status", order.getStatus(),
                    "orderType", order.getOrderType(),
                    "channel", order.getChannel(),
                    "planCode", order.getPlanCode(),
                    "amountCent", order.getAmountCent(),
                    "paidAt", order.getPaidAt(),
                    "createdAt", order.getCreatedAt()
            ));
        }
        return rows;
    }

    /**
     * 统计单个租户客户用量，Mapper 不可用时返回 0，避免统计服务破坏演示模式。
     */
    private long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null || tenantId == null) {
            return 0L;
        }
        return customerMapper.selectCount(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
    }

    /**
     * 统计全平台线索数量，真实 Mapper 不可用时保留调用方传入的演示统计值。
     */
    private long countAllLeads(long fallbackLeadCount) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            return fallbackLeadCount;
        }
        return leadMapper.selectCount(new QueryWrapper<Lead>());
    }

    /**
     * 按最近 7 天聚合已支付收入，优先使用 paidAt，历史数据缺失时用 createdAt 兜底。
     */
    private List<Map<String, Object>> revenueTrend(List<Map<String, Object>> orders) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        Map<LocalDate, TrendBucket> buckets = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            buckets.put(startDate.plusDays(i), new TrendBucket());
        }
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status"))) {
                continue;
            }
            LocalDate orderDate = orderDate(order);
            if (orderDate == null || orderDate.isBefore(startDate) || orderDate.isAfter(today)) {
                continue;
            }
            TrendBucket bucket = buckets.get(orderDate);
            bucket.amountCent += safeLong(order.get("amountCent"));
            bucket.paidOrderCount += 1;
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        for (Map.Entry<LocalDate, TrendBucket> entry : buckets.entrySet()) {
            trend.add(row(
                    "date", entry.getKey().toString(),
                    "amountCent", entry.getValue().amountCent,
                    "paidOrderCount", entry.getValue().paidOrderCount
            ));
        }
        return trend;
    }

    /**
     * 按渠道或套餐聚合已支付订单收入，只输出金额和订单数，避免把支付流水等敏感排障字段带到概览接口。
     */
    private List<Map<String, Object>> revenueByDimension(List<Map<String, Object>> orders, String dimensionKey) {
        Map<String, TrendBucket> buckets = new LinkedHashMap<>();
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status"))) {
                continue;
            }
            String dimensionValue = safeText(order.get(dimensionKey), "unknown");
            TrendBucket bucket = buckets.computeIfAbsent(dimensionValue, key -> new TrendBucket());
            bucket.amountCent += safeLong(order.get("amountCent"));
            bucket.paidOrderCount += 1;
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, TrendBucket> entry : buckets.entrySet()) {
            rows.add(row(
                    dimensionKey, entry.getKey(),
                    "amountCent", entry.getValue().amountCent,
                    "paidOrderCount", entry.getValue().paidOrderCount
            ));
        }
        return rows;
    }

    /**
     * 解析订单收入归属日期，paidAt 优先用于真实收入口径，历史缺失时回退 createdAt。
     */
    private LocalDate orderDate(Map<String, Object> order) {
        Object paidAt = order.get("paidAt");
        if (paidAt instanceof LocalDateTime) {
            return ((LocalDateTime) paidAt).toLocalDate();
        }
        Object createdAt = order.get("createdAt");
        if (createdAt instanceof LocalDateTime) {
            return ((LocalDateTime) createdAt).toLocalDate();
        }
        return null;
    }

    /**
     * 按订单状态统计数量，平台概览和后续报表复用同一口径。
     */
    private long countOrdersByStatus(List<Map<String, Object>> orders, String status) {
        return orders.stream()
                .filter(order -> status.equals(order.get("status")))
                .count();
    }

    /**
     * 按租户状态统计数量，用于衡量平台企业客户健康度。
     */
    private long countTenantsByStatus(List<Map<String, Object>> tenants, String status) {
        return tenants.stream()
                .filter(tenant -> status.equals(tenant.get("status")))
                .count();
    }

    /**
     * 汇总已支付订单金额，避免待支付、失败或已忽略订单进入收入指标。
     */
    private long sumPaidAmountCent(List<Map<String, Object>> orders) {
        return orders.stream()
                .filter(order -> "paid".equals(order.get("status")))
                .mapToLong(order -> safeLong(order.get("amountCent")))
                .sum();
    }

    /**
     * 计算订单状态占比，按整数百分比返回，避免平台概览因小数格式在前后端之间产生展示歧义。
     */
    private long ratePercent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0L;
        }
        return Math.round(numerator * 100.0 / denominator);
    }

    /**
     * 计算已支付订单平均客单价，只统计真实收入订单，避免待支付和失败订单拉低商业口径。
     */
    private long averagePaidOrderAmountCent(List<Map<String, Object>> orders) {
        long paidOrderCount = countOrdersByStatus(orders, "paid");
        if (paidOrderCount <= 0) {
            return 0L;
        }
        return Math.round(sumPaidAmountCent(orders) * 1.0 / paidOrderCount);
    }

    /**
     * 统计最近 7 天内产生已支付订单的去重租户数，只使用订单状态、时间和租户编号，避免输出支付流水或失败排障字段。
     */
    private long recent7PaidTenantCount(List<Map<String, Object>> orders) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        Set<Long> tenantIds = new HashSet<>();
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status"))) {
                continue;
            }
            LocalDate orderDate = orderDate(order);
            Long tenantId = safeNullableLong(order.get("tenantId"));
            if (tenantId == null || orderDate == null || orderDate.isBefore(startDate) || orderDate.isAfter(today)) {
                continue;
            }
            tenantIds.add(tenantId);
        }
        return tenantIds.size();
    }

    /**
     * 按最近 7 天订单状态提取租户编号集合，供租户健康度分桶使用。
     */
    private Set<Long> recentTenantIdsByOrderStatus(List<Map<String, Object>> orders, String status) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        Set<Long> tenantIds = new HashSet<>();
        for (Map<String, Object> order : orders) {
            if (!status.equals(order.get("status"))) {
                continue;
            }
            LocalDate orderDate = orderDate(order);
            Long tenantId = safeNullableLong(order.get("tenantId"));
            if (tenantId == null || orderDate == null || orderDate.isBefore(startDate) || orderDate.isAfter(today)) {
                continue;
            }
            tenantIds.add(tenantId);
        }
        return tenantIds;
    }

    /**
     * 生成租户健康分桶，只输出脱敏租户编号、健康状态和枚举原因，不携带企业名称或订单号。
     */
    private List<Map<String, Object>> tenantHealthBuckets(List<Map<String, Object>> tenants,
                                                          Set<Long> recentPaidTenantIds,
                                                          Set<Long> recentFailedTenantIds,
                                                          Set<Long> recentPendingTenantIds) {
        List<Map<String, Object>> buckets = new ArrayList<>();
        for (Map<String, Object> tenant : tenants) {
            Long tenantId = safeNullableLong(tenant.get("tenantId"));
            String tenantStatus = safeText(tenant.get("status"), "unknown");
            String healthStatus;
            String reasonCode;
            if (!"active".equals(tenantStatus)) {
                healthStatus = "risk";
                reasonCode = "inactive";
            } else if (tenantId != null && recentFailedTenantIds.contains(tenantId)) {
                healthStatus = "follow_up";
                reasonCode = "payment_failed";
            } else if (tenantId != null && recentPendingTenantIds.contains(tenantId)) {
                healthStatus = "follow_up";
                reasonCode = "payment_pending";
            } else if (tenantId != null && recentPaidTenantIds.contains(tenantId)) {
                healthStatus = "healthy";
                reasonCode = "recent_paid";
            } else {
                healthStatus = "follow_up";
                reasonCode = "no_recent_paid";
            }
            buckets.add(row(
                    "tenantId", tenantId,
                    "healthStatus", healthStatus,
                    "reasonCode", reasonCode,
                    "recent7PaidOrderCount", tenantId == null ? 0L : recentOrderCount(tenantId, recentPaidTenantIds),
                    "failedOrderCount", tenantId != null && recentFailedTenantIds.contains(tenantId) ? 1L : 0L
            ));
        }
        return buckets;
    }

    /**
     * 统计健康分桶中的状态数量。
     */
    private long countHealthStatus(List<Map<String, Object>> buckets, String healthStatus) {
        return buckets.stream()
                .filter(bucket -> healthStatus.equals(bucket.get("healthStatus")))
                .count();
    }

    /**
     * 统计需要运营识别的风险租户，包含停用租户和最近 7 天存在失败订单的租户。
     */
    private long countRiskTenants(List<Map<String, Object>> buckets, Set<Long> recentFailedTenantIds) {
        return buckets.stream()
                .filter(bucket -> "risk".equals(bucket.get("healthStatus"))
                        || recentFailedTenantIds.contains(safeNullableLong(bucket.get("tenantId"))))
                .count();
    }

    /**
     * 当前健康摘要只需要判断租户是否有最近付费行为，按去重集合返回 0 或 1，后续明细报表再扩展订单数。
     */
    private long recentOrderCount(Long tenantId, Set<Long> tenantIds) {
        return tenantIds.contains(tenantId) ? 1L : 0L;
    }

    /**
     * 按最近 7 天自然日聚合 CRM 创建趋势，输出线索数和客户数两个非敏感指标。
     */
    private List<Map<String, Object>> crmUsageTrend(List<Lead> leads, List<Customer> customers) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        Map<LocalDate, CrmUsageBucket> buckets = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            buckets.put(startDate.plusDays(i), new CrmUsageBucket());
        }
        for (Lead lead : safeLeads(leads)) {
            LocalDate createdDate = createdDate(lead.getCreatedAt());
            if (createdDate == null || createdDate.isBefore(startDate) || createdDate.isAfter(today)) {
                continue;
            }
            buckets.get(createdDate).leadCount += 1;
        }
        for (Customer customer : safeCustomers(customers)) {
            LocalDate createdDate = createdDate(customer.getCreatedAt());
            if (createdDate == null || createdDate.isBefore(startDate) || createdDate.isAfter(today)) {
                continue;
            }
            buckets.get(createdDate).customerCount += 1;
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        for (Map.Entry<LocalDate, CrmUsageBucket> entry : buckets.entrySet()) {
            trend.add(row(
                    "date", entry.getKey().toString(),
                    "leadCount", entry.getValue().leadCount,
                    "customerCount", entry.getValue().customerCount
            ));
        }
        return trend;
    }

    /**
     * 按租户聚合最近 7 天 CRM 使用状态，只输出租户编号、枚举状态和数量，不携带客户或线索明细。
     */
    private List<Map<String, Object>> tenantUsageBuckets(List<Map<String, Object>> tenants,
                                                         List<Lead> leads,
                                                         List<Customer> customers) {
        Map<Long, CrmUsageBucket> usageByTenant = recent7UsageByTenant(leads, customers);
        List<Map<String, Object>> buckets = new ArrayList<>();
        for (Map<String, Object> tenant : tenants) {
            Long tenantId = safeNullableLong(tenant.get("tenantId"));
            String tenantStatus = safeText(tenant.get("status"), "unknown");
            CrmUsageBucket usage = tenantId == null ? null : usageByTenant.get(tenantId);
            long leadCount = usage == null ? 0L : usage.leadCount;
            long customerCount = usage == null ? 0L : usage.customerCount;
            String usageStatus;
            String reasonCode;
            if (!"active".equals(tenantStatus)) {
                usageStatus = "inactive";
                reasonCode = "tenant_inactive";
            } else if (leadCount + customerCount > 0) {
                usageStatus = "growth";
                reasonCode = "recent_crm_activity";
            } else {
                usageStatus = "silent";
                reasonCode = "no_recent_crm_activity";
            }
            buckets.add(row(
                    "tenantId", tenantId,
                    "usageStatus", usageStatus,
                    "reasonCode", reasonCode,
                    "recent7LeadCount", leadCount,
                    "recent7CustomerCount", customerCount
            ));
        }
        return buckets;
    }

    /**
     * 汇总最近 7 天各租户 CRM 创建数量，为增长和沉默租户分类提供服务端可信依据。
     */
    private Map<Long, CrmUsageBucket> recent7UsageByTenant(List<Lead> leads, List<Customer> customers) {
        Map<Long, CrmUsageBucket> usageByTenant = new LinkedHashMap<>();
        for (Lead lead : safeLeads(leads)) {
            if (!isInRecent7Days(createdDate(lead.getCreatedAt())) || lead.getTenantId() == null) {
                continue;
            }
            usageByTenant.computeIfAbsent(lead.getTenantId(), key -> new CrmUsageBucket()).leadCount += 1;
        }
        for (Customer customer : safeCustomers(customers)) {
            if (!isInRecent7Days(createdDate(customer.getCreatedAt())) || customer.getTenantId() == null) {
                continue;
            }
            usageByTenant.computeIfAbsent(customer.getTenantId(), key -> new CrmUsageBucket()).customerCount += 1;
        }
        return usageByTenant;
    }

    /**
     * 统计最近 7 天线索创建量，平台摘要只关心总量，不返回线索名称、来源或联系方式。
     */
    private long recent7LeadCount(List<Lead> leads) {
        return safeLeads(leads).stream()
                .filter(lead -> isInRecent7Days(createdDate(lead.getCreatedAt())))
                .count();
    }

    /**
     * 统计最近 7 天客户创建量，平台摘要只关心总量，不返回客户名称或联系人。
     */
    private long recent7CustomerCount(List<Customer> customers) {
        return safeCustomers(customers).stream()
                .filter(customer -> isInRecent7Days(createdDate(customer.getCreatedAt())))
                .count();
    }

    /**
     * 统计租户使用状态分桶数量，供摘要顶层指标和审计详情复用。
     */
    private long countUsageStatus(List<Map<String, Object>> buckets, String usageStatus) {
        return buckets.stream()
                .filter(bucket -> usageStatus.equals(bucket.get("usageStatus")))
                .count();
    }

    /**
     * 将创建时间规整为日期，空时间不进入最近 7 天运营趋势。
     */
    private LocalDate createdDate(LocalDateTime createdAt) {
        return createdAt == null ? null : createdAt.toLocalDate();
    }

    /**
     * 防御 Mapper 返回 null 的测试或兼容场景，避免聚合接口空指针。
     */
    private List<Lead> safeLeads(List<Lead> leads) {
        return leads == null ? new ArrayList<>() : leads;
    }

    /**
     * 防御 Mapper 返回 null 的测试或兼容场景，避免聚合接口空指针。
     */
    private List<Customer> safeCustomers(List<Customer> customers) {
        return customers == null ? new ArrayList<>() : customers;
    }

    /**
     * 按最近 7 天和前 7 天窗口给租户做留存分桶，输出编号、枚举状态和聚合计数。
     */
    private List<Map<String, Object>> tenantRetentionBuckets(List<Map<String, Object>> tenants,
                                                             List<Lead> leads,
                                                             List<Customer> customers,
                                                             RetentionWindow window) {
        Map<Long, RetentionSignal> signals = retentionSignalsByTenant(leads, customers, window);
        List<Map<String, Object>> buckets = new ArrayList<>();
        for (Map<String, Object> tenant : tenants) {
            Long tenantId = safeNullableLong(tenant.get("tenantId"));
            String tenantStatus = safeText(tenant.get("status"), "unknown");
            RetentionSignal signal = tenantId == null ? null : signals.get(tenantId);
            boolean recentActive = signal != null && signal.recentCount > 0;
            boolean previousActive = signal != null && signal.previousCount > 0;
            String retentionStatus;
            String reasonCode;
            if (!"active".equals(tenantStatus)) {
                retentionStatus = "inactive";
                reasonCode = "tenant_inactive";
            } else if (recentActive && previousActive) {
                retentionStatus = "retained";
                reasonCode = "active_in_both_windows";
            } else if (!recentActive && previousActive) {
                retentionStatus = "reactivation_risk";
                reasonCode = "previous_active_only";
            } else if (recentActive) {
                retentionStatus = "new_active";
                reasonCode = "recent_active_only";
            } else {
                retentionStatus = "dormant";
                reasonCode = "no_activity_in_both_windows";
            }
            buckets.add(row(
                    "tenantId", tenantId,
                    "retentionStatus", retentionStatus,
                    "reasonCode", reasonCode,
                    "recent7ActivityCount", signal == null ? 0L : signal.recentCount,
                    "previous7ActivityCount", signal == null ? 0L : signal.previousCount
            ));
        }
        return buckets;
    }

    /**
     * 汇总租户在最近 7 天和前 7 天的 CRM 创建信号，避免留存摘要读取客户或线索明细。
     */
    private Map<Long, RetentionSignal> retentionSignalsByTenant(List<Lead> leads,
                                                                List<Customer> customers,
                                                                RetentionWindow window) {
        Map<Long, RetentionSignal> signals = new LinkedHashMap<>();
        for (Lead lead : safeLeads(leads)) {
            addRetentionSignal(signals, lead.getTenantId(), createdDate(lead.getCreatedAt()), window);
        }
        for (Customer customer : safeCustomers(customers)) {
            addRetentionSignal(signals, customer.getTenantId(), createdDate(customer.getCreatedAt()), window);
        }
        return signals;
    }

    /**
     * 将单条 CRM 创建日期归入留存窗口，只保留租户聚合数量，不保存业务对象明细。
     */
    private void addRetentionSignal(Map<Long, RetentionSignal> signals,
                                    Long tenantId,
                                    LocalDate createdDate,
                                    RetentionWindow window) {
        if (tenantId == null || createdDate == null) {
            return;
        }
        RetentionSignal signal = signals.computeIfAbsent(tenantId, key -> new RetentionSignal());
        if (!createdDate.isBefore(window.recentStart) && !createdDate.isAfter(window.recentEnd)) {
            signal.recentCount += 1;
        } else if (!createdDate.isBefore(window.previousStart) && !createdDate.isAfter(window.previousEnd)) {
            signal.previousCount += 1;
        }
    }

    /**
     * 计算留存窗口，最近 7 天包含今天，前 7 天为再往前的连续自然日。
     */
    private RetentionWindow retentionWindow() {
        LocalDate today = LocalDate.now();
        RetentionWindow window = new RetentionWindow();
        window.recentEnd = today;
        window.recentStart = today.minusDays(6);
        window.previousEnd = today.minusDays(7);
        window.previousStart = today.minusDays(13);
        return window;
    }

    /**
     * 统计最近 7 天活跃租户数，只计算仍处于 active 状态的租户。
     */
    private long countRetentionRecentActive(List<Map<String, Object>> buckets) {
        return buckets.stream()
                .filter(bucket -> "retained".equals(bucket.get("retentionStatus"))
                        || "new_active".equals(bucket.get("retentionStatus")))
                .count();
    }

    /**
     * 统计前 7 天活跃租户数，只计算仍处于 active 状态的租户。
     */
    private long countRetentionPreviousActive(List<Map<String, Object>> buckets) {
        return buckets.stream()
                .filter(bucket -> "retained".equals(bucket.get("retentionStatus"))
                        || "reactivation_risk".equals(bucket.get("retentionStatus")))
                .count();
    }

    /**
     * 统计留存分桶中的枚举状态数量。
     */
    private long countRetentionStatus(List<Map<String, Object>> buckets, String retentionStatus) {
        return buckets.stream()
                .filter(bucket -> retentionStatus.equals(bucket.get("retentionStatus")))
                .count();
    }

    /**
     * 统计最近 7 天续费转化指标，只纳入 paid 且 orderType=renewal 的真实收入订单，时间按 paidAt 优先、createdAt 兜底。
     */
    private Map<String, Object> recent7RenewalMetrics(List<Map<String, Object>> orders) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        long recentPaidOrderCount = 0L;
        long renewalOrderCount = 0L;
        long renewalAmountCent = 0L;
        Set<Long> renewalTenantIds = new HashSet<>();
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status"))) {
                continue;
            }
            LocalDate orderDate = orderDate(order);
            if (orderDate == null || orderDate.isBefore(startDate) || orderDate.isAfter(today)) {
                continue;
            }
            recentPaidOrderCount += 1;
            if (!"renewal".equals(order.get("orderType"))) {
                continue;
            }
            renewalOrderCount += 1;
            renewalAmountCent += safeLong(order.get("amountCent"));
            Long tenantId = safeNullableLong(order.get("tenantId"));
            if (tenantId != null) {
                renewalTenantIds.add(tenantId);
            }
        }
        return row(
                "orderCount", renewalOrderCount,
                "amountCent", renewalAmountCent,
                "tenantCount", (long) renewalTenantIds.size(),
                "orderRate", ratePercent(renewalOrderCount, recentPaidOrderCount)
        );
    }

    /**
     * 统计最近 7 天订阅到期提醒后的续费效果，提醒租户来自审计详情中的精确 tenantId，避免字符串包含误匹配。
     */
    private Map<String, Object> recent7ExpiryReminderEffectMetrics(List<Map<String, Object>> orders) {
        List<AuditLog> reminderLogs = loadRecentExpiryReminderLogs();
        Map<Long, LocalDateTime> earliestReminderTimeByTenant = new LinkedHashMap<>();
        long reminderCount = 0L;
        for (AuditLog reminderLog : reminderLogs) {
            Long tenantId = tenantIdFromReminderDetail(reminderLog.getDetail());
            LocalDateTime remindedAt = reminderLog.getCreatedAt();
            if (tenantId == null || remindedAt == null || !isInRecent7Days(remindedAt.toLocalDate())) {
                continue;
            }
            reminderCount += 1;
            LocalDateTime existingTime = earliestReminderTimeByTenant.get(tenantId);
            if (existingTime == null || remindedAt.isBefore(existingTime)) {
                earliestReminderTimeByTenant.put(tenantId, remindedAt);
            }
        }
        long renewalOrderCount = 0L;
        long renewalAmountCent = 0L;
        Set<Long> renewalTenantIds = new HashSet<>();
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status")) || !"renewal".equals(order.get("orderType"))) {
                continue;
            }
            Long tenantId = safeNullableLong(order.get("tenantId"));
            LocalDateTime orderTime = orderTime(order);
            LocalDateTime remindedAt = tenantId == null ? null : earliestReminderTimeByTenant.get(tenantId);
            if (tenantId == null || orderTime == null || remindedAt == null || orderTime.isBefore(remindedAt)
                    || !isInRecent7Days(orderTime.toLocalDate())) {
                continue;
            }
            renewalOrderCount += 1;
            renewalAmountCent += safeLong(order.get("amountCent"));
            renewalTenantIds.add(tenantId);
        }
        long reminderTenantCount = earliestReminderTimeByTenant.size();
        return row(
                "reminderCount", reminderCount,
                "reminderTenantCount", reminderTenantCount,
                "renewalOrderCount", renewalOrderCount,
                "renewalAmountCent", renewalAmountCent,
                "renewalTenantCount", (long) renewalTenantIds.size(),
                "renewalRate", ratePercent(renewalTenantIds.size(), reminderTenantCount)
        );
    }

    /**
     * 从提醒审计详情中精确解析 tenantId= 后连续数字，避免使用 contains 导致 88 和 889 相互误命中。
     */
    private Long tenantIdFromReminderDetail(String detail) {
        if (detail == null) {
            return null;
        }
        String marker = "tenantId=";
        int markerIndex = detail.indexOf(marker);
        if (markerIndex < 0) {
            return null;
        }
        int startIndex = markerIndex + marker.length();
        int endIndex = startIndex;
        while (endIndex < detail.length() && Character.isDigit(detail.charAt(endIndex))) {
            endIndex += 1;
        }
        if (endIndex == startIndex) {
            return null;
        }
        return safeNullableLong(detail.substring(startIndex, endIndex));
    }

    /**
     * 判断日期是否落在最近 7 天自然日窗口内，和收入趋势、续费转化保持同一运营口径。
     */
    private boolean isInRecent7Days(LocalDate date) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        return date != null && !date.isBefore(startDate) && !date.isAfter(today);
    }

    /**
     * 解析订单支付时间，优先使用 paidAt，历史订单缺失时用 createdAt 作为续费发生时间兜底。
     */
    private LocalDateTime orderTime(Map<String, Object> order) {
        Object paidAt = order.get("paidAt");
        if (paidAt instanceof LocalDateTime) {
            return (LocalDateTime) paidAt;
        }
        Object createdAt = order.get("createdAt");
        if (createdAt instanceof LocalDateTime) {
            return (LocalDateTime) createdAt;
        }
        return null;
    }

    /**
     * 汇总平台客户用量，兼容数字和“已用/上限”两种历史展示格式。
     */
    private long sumCustomerUsage(List<Map<String, Object>> tenants) {
        return tenants.stream()
                .mapToLong(tenant -> usedCountFromUsage(tenant.get("usage")))
                .sum();
    }

    /**
     * 解析客户用量，异常展示值按 0 处理，避免单条脏数据影响平台首页。
     */
    private long usedCountFromUsage(Object usage) {
        if (usage instanceof Number) {
            return ((Number) usage).longValue();
        }
        if (usage == null) {
            return 0L;
        }
        String text = String.valueOf(usage).trim();
        int slashIndex = text.indexOf('/');
        String used = slashIndex >= 0 ? text.substring(0, slashIndex) : text;
        return safeLong(used);
    }

    /**
     * 将统计字段转换为长整型，异常数据按 0 处理。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 读取可为空的租户编号，无法解析时返回 null，避免脏数据进入最近付费租户去重集合。
     */
    private Long safeNullableLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 读取统计维度文本，空值归入 unknown，避免空渠道或空套餐拆散运营报表。
     */
    private String safeText(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? fallback : text;
    }

    /**
     * 构造有序 Map，保持接口字段输出顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 收入趋势单日桶，只保存金额和已支付订单数两个非敏感统计值。
     */
    private static class TrendBucket {
        private long amountCent;
        private long paidOrderCount;
    }

    /**
     * CRM 使用趋势单日或单租户桶，只保存线索数和客户数两个聚合值。
     */
    private static class CrmUsageBucket {
        private long leadCount;
        private long customerCount;
    }

    /**
     * 留存摘要的窗口定义，避免在多处重复计算日期边界。
     */
    private static class RetentionWindow {
        private LocalDate recentStart;
        private LocalDate recentEnd;
        private LocalDate previousStart;
        private LocalDate previousEnd;
    }

    /**
     * 租户留存信号桶，只保存两个窗口内的 CRM 聚合活跃次数。
     */
    private static class RetentionSignal {
        private long recentCount;
        private long previousCount;
    }
}
