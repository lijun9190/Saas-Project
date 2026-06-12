package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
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
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台租户查询服务，负责租户列表、租户详情和租户状态历史等平台运营读模型。
 */
@Service
public class PlatformTenantQueryService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ConsoleDisplayNameResolver displayNameResolver;
    private final PlatformAuditWriter platformAuditWriter;
    private final List<Map<String, Object>> fallbackTenants;
    private final PlatformTenantDemoDataService demoDataService;
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入平台租户查询所需 Mapper 和共享展示名称解析组件。
     */
    public PlatformTenantQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                      ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                      ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                      ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      ObjectProvider<OrderMapper> orderMapperProvider,
                                      ConsoleDisplayNameResolver displayNameResolver) {
        this(planMapperProvider, tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider,
                orderMapperProvider, displayNameResolver, defaultFallbackTenants(), null);
    }

    /**
     * 注入平台租户查询依赖，并复用共享演示租户状态，确保平台创建兜底租户后列表立即可见。
     */
    @Autowired
    public PlatformTenantQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                      ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                      ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                      ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      ObjectProvider<OrderMapper> orderMapperProvider,
                                      ConsoleDisplayNameResolver displayNameResolver,
                                      PlatformTenantDemoDataService demoDataService) {
        this(planMapperProvider, tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider, orderMapperProvider,
                displayNameResolver, demoDataService.snapshot(), demoDataService);
    }

    /**
     * 创建兼容旧控制台门面的查询服务，可复用旧服务维护的演示租户列表。
     */
    public PlatformTenantQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                      ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                      ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                      ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      ObjectProvider<OrderMapper> orderMapperProvider,
                                      ConsoleDisplayNameResolver displayNameResolver,
                                      List<Map<String, Object>> fallbackTenants) {
        this(planMapperProvider, tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider, orderMapperProvider,
                displayNameResolver, fallbackTenants, null);
    }

    /**
     * 初始化平台租户查询依赖，并按注入方式选择共享快照服务或旧版列表兼容路径。
     */
    private PlatformTenantQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                       ObjectProvider<TenantMapper> tenantMapperProvider,
                                       ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                       ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<LeadMapper> leadMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       ObjectProvider<OrderMapper> orderMapperProvider,
                                       ConsoleDisplayNameResolver displayNameResolver,
                                       List<Map<String, Object>> fallbackTenants,
                                       PlatformTenantDemoDataService demoDataService) {
        this.planMapperProvider = planMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
        this.displayNameResolver = displayNameResolver;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.fallbackTenants = fallbackTenants == null ? defaultFallbackTenants() : fallbackTenants;
        this.demoDataService = demoDataService;
    }

    /**
     * 查询平台租户列表，平台运营可跨租户查看但必须通过平台权限校验。
     */
    public List<Map<String, Object>> platformTenants() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(tenantMapper, "租户数据源不可用");
        }
        if (tenantMapper != null) {
            List<Tenant> persistedTenants = tenantMapper.selectList(new QueryWrapper<Tenant>().orderByDesc("created_at"));
            if (persistedTenants != null) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Tenant tenant : persistedTenants) {
                    rows.add(platformTenantRow(tenant));
                }
                return rows;
            }
        }
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDemoFallbackAllowed("真实运行模式禁止返回演示租户数据");
        }
        return fallbackTenantSnapshot();
    }

    /**
     * 注入统一运行模式守卫，Spring 运行路径按模式决定是否允许演示租户回落。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 读取演示租户安全快照，旧构造器继续复制调用方提供的兼容列表。
     */
    private List<Map<String, Object>> fallbackTenantSnapshot() {
        return demoDataService == null ? new ArrayList<>(fallbackTenants) : demoDataService.snapshot();
    }

    /**
     * 查询平台租户列表并写入脱敏查看审计，只记录数量和状态分布，避免租户名称进入审计详情。
     */
    public List<Map<String, Object>> platformTenants(Long actorUserId) {
        List<Map<String, Object>> rows = platformTenants();
        writePlatformAuditLog(actorUserId, "platform.tenant_list_viewed",
                "平台查看租户列表，" + platformTenantListAuditSummary(rows));
        return rows;
    }

    /**
     * 将真实租户记录转换为平台租户列表字段，并聚合当前订阅和客户用量。
     */
    public Map<String, Object> platformTenantRow(Tenant tenant) {
        Subscription subscription = loadCurrentSubscription(tenant.getId());
        Plan plan = loadPlan(subscription);
        String planCode = subscription == null ? "free" : subscription.getPlanCode();
        int customerLimit = plan == null ? 20 : plan.getCustomerLimit();
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "planCode", planCode,
                "planName", plan == null ? "免费版" : plan.getName(),
                "status", tenant.getStatus(),
                "statusReason", tenant.getStatusReason(),
                "usage", countCustomers(tenant.getId()) + "/" + customerLimit
        );
    }

    /**
     * 查询平台租户详情，聚合企业资料、订阅权益、使用量和近期订单，支撑平台运营单租户排查。
     */
    public Map<String, Object> platformTenantDetail(Long tenantId) {
        return platformTenantDetailRow(tenantId);
    }

    /**
     * 查询平台租户详情并写入查看审计，跨租户读取需要保留平台操作者和目标租户编号。
     */
    public Map<String, Object> platformTenantDetail(Long actorUserId, Long tenantId) {
        Map<String, Object> detail = platformTenantDetailRow(tenantId);
        writePlatformAuditLog(actorUserId, "tenant.detail_viewed", "平台查看租户 " + tenantId + " 详情");
        return detail;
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
     * 聚合平台租户详情数据，供详情查询和审计包装方法复用。
     */
    private Map<String, Object> platformTenantDetailRow(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        Subscription subscription = loadCurrentSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        int customerLimit = plan == null ? 20 : plan.getCustomerLimit();
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "status", tenant.getStatus(),
                "statusReason", tenant.getStatusReason(),
                "industry", tenant.getIndustry(),
                "companySize", tenant.getCompanySize(),
                "contactName", tenant.getContactName(),
                "contactPhone", tenant.getContactPhone(),
                "contactEmail", tenant.getContactEmail(),
                "address", tenant.getAddress(),
                "memberCount", countTenantMembers(tenantId),
                "customerUsage", countCustomers(tenantId),
                "customerLimit", customerLimit,
                "leadCount", countLeads(tenantId),
                "subscription", platformTenantSubscriptionRow(subscription, plan),
                "recentOrders", recentTenantOrders(tenantId)
        );
    }

    /**
     * 生成平台租户详情中的订阅摘要，套餐缺失时保留免费版兜底，避免详情页空指针。
     */
    private Map<String, Object> platformTenantSubscriptionRow(Subscription subscription, Plan plan) {
        if (subscription == null) {
            return row("subscriptionId", null, "planCode", "free", "planName", "免费版",
                    "status", "inactive", "source", "none", "expiresAt", null,
                    "expiryStatus", "unknown", "remainingDays", null);
        }
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "planName", plan == null ? "套餐-" + subscription.getPlanCode() : plan.getName(),
                "status", subscription.getStatus(),
                "source", subscription.getSource(),
                "expiresAt", subscription.getExpiresAt(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", subscriptionRemainingDays(subscription)
        );
    }

    /**
     * 汇总平台租户列表审计摘要，仅保留枚举和数量，避免跨租户列表中的企业名称、联系人或订单信息被写入审计。
     */
    private String platformTenantListAuditSummary(List<Map<String, Object>> rows) {
        int count = rows == null ? 0 : rows.size();
        long activeCount = 0;
        long inactiveCount = 0;
        long paidPlanCount = 0;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String status = optionalString(row.get("status"));
                if ("active".equals(status)) {
                    activeCount++;
                } else if ("inactive".equals(status)) {
                    inactiveCount++;
                }
                String planCode = optionalString(row.get("planCode"));
                if (planCode != null && !"free".equals(planCode)) {
                    paidPlanCount++;
                }
            }
        }
        return "count=" + count
                + "，activeCount=" + activeCount
                + "，inactiveCount=" + inactiveCount
                + "，paidPlanCount=" + paidPlanCount;
    }

    /**
     * 查询当前租户的商用订阅，套餐摘要以最新未归档订阅为准，兼容正式商用状态。
     */
    private Subscription loadCurrentSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery()
                .notIn("status", "canceled", "archived")
                .orderByDesc("started_at")
                .orderByDesc("id")
                .last("limit 1"));
    }

    /**
     * 根据订阅套餐编码查询套餐权益，用于展示客户容量等额度。
     */
    private Plan loadPlan(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return null;
        }
        return planMapper.selectById(subscription.getPlanCode());
    }

    /**
     * 按租户统计成员数量，Mapper 缺失时返回 0 以兼容演示和单元测试场景。
     */
    private Long countTenantMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            return 0L;
        }
        return tenantMemberMapper.selectCount(tenantScope(tenantId).tenantMemberQuery());
    }

    /**
     * 统计当前租户客户数量，用于展示套餐客户容量使用情况。
     */
    private Long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            return 0L;
        }
        return customerMapper.selectCount(tenantScope(tenantId).customerQuery());
    }

    /**
     * 统计当前租户线索数量，用于平台租户详情展示销售漏斗入口数据。
     */
    private Long countLeads(Long tenantId) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            return 0L;
        }
        return leadMapper.selectCount(tenantScope(tenantId).leadQuery());
    }

    /**
     * 查询平台租户详情中的近期订单，只按目标租户读取，避免详情页泄露其他企业订单。
     */
    private List<Map<String, Object>> recentTenantOrders(Long tenantId) {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            return new ArrayList<>();
        }
        List<Order> orders = orderMapper.selectList(tenantScope(tenantId).orderQuery()
                .orderByDesc("created_at")
                .last("limit 5"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (orders == null) {
            return rows;
        }
        for (Order order : orders) {
            rows.add(orderRow(order));
        }
        return rows;
    }

    /**
     * 将真实订单记录转换为平台运营列表字段，并补齐租户名称和套餐名称方便人工核对。
     */
    private Map<String, Object> orderRow(Order order) {
        return row(
                "orderId", order.getId(),
                "tenantId", order.getTenantId(),
                "orderNo", order.getOrderNo(),
                "tenantName", displayNameResolver.tenantName(order.getTenantId()),
                "planCode", order.getPlanCode(),
                "planName", planName(order.getPlanCode()),
                "orderType", normalizedOrderType(order),
                "channel", order.getChannel(),
                "amountCent", order.getAmountCent(),
                "status", order.getStatus(),
                "providerTradeNo", order.getProviderTradeNo(),
                "failureReason", order.getFailureReason(),
                "handlingStatus", order.getHandlingStatus(),
                "handlingNote", order.getHandlingNote(),
                "handledBy", order.getHandledBy(),
                "handledByName", displayNameResolver.nullableActorName(order.getHandledBy()),
                "handledAt", order.getHandledAt(),
                "createdAt", order.getCreatedAt(),
                "paidAt", order.getPaidAt()
        );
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
     * 规范化订单类型展示值，历史订单字段为空时按建表默认的新购订单处理。
     */
    private String normalizedOrderType(Order order) {
        if ("renewal".equals(order.getOrderType())) {
            return "renewal";
        }
        if ("upgrade".equals(order.getOrderType())) {
            return "upgrade";
        }
        return "purchase";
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
        if (status != null && (log.getDetail() == null || !log.getDetail().contains(tenantStatusHistoryStatusText(status)))) {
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
                "detail", ConsoleAuditDetailSanitizer.sanitize(log.getDetail()),
                "actorUserId", log.getActorUserId(),
                "actor", displayNameResolver.nullableActorName(log.getActorUserId()),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
    }

    /**
     * 获取租户 Mapper，平台租户详情必须真实读取租户主表。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 创建当前租户的查询工厂，平台按租户聚合用量时也必须追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 生成平台租户查询演示兜底数据，数据库未初始化时列表仍可展示基础租户样例。
     */
    private static List<Map<String, Object>> defaultFallbackTenants() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(staticRow("tenantId", 1L, "name", "星河科技", "planCode", "free", "planName", "免费版",
                "status", "active", "usage", "18/20"));
        rows.add(staticRow("tenantId", 2L, "name", "北辰咨询", "planCode", "professional", "planName", "专业版",
                "status", "active", "usage", "316/5000"));
        return rows;
    }

    /**
     * 将可选文本规整为空值或去除首尾空白后的字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 输出 CSV 单元格，统一处理逗号、换行和引号。
     */
    private String csvValue(Object value) {
        return ConsoleCsvExporter.csvValue(value);
    }

    /**
     * 构造保持插入顺序的展示行，便于导出或测试稳定读取字段。
     */
    private Map<String, Object> row(Object... keyValues) {
        return staticRow(keyValues);
    }

    /**
     * 构造静态兜底展示行，供默认演示数据初始化使用。
     */
    private static Map<String, Object> staticRow(Object... keyValues) {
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
