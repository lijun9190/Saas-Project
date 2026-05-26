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
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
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

/**
 * 平台租户详情查询服务，负责单租户资料、订阅权益、用量和近期订单聚合。
 */
@Service
public class PlatformTenantDetailQueryService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;

    /**
     * 注入平台租户详情所需 Mapper Provider，Mapper 不可用时对应统计按 0 或空列表兜底。
     */
    @Autowired
    public PlatformTenantDetailQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                            ObjectProvider<TenantMapper> tenantMapperProvider,
                                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                            ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<LeadMapper> leadMapperProvider,
                                            ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                            ObjectProvider<OrderMapper> orderMapperProvider) {
        this.planMapperProvider = planMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
    }

    /**
     * 查询平台租户详情，聚合企业资料、订阅权益、使用量和近期订单，支撑平台运营单租户排查。
     */
    public Map<String, Object> platformTenantDetail(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        Subscription subscription = loadActiveSubscription(tenantId);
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
     * 查询平台租户详情并写入查看审计，跨租户读取需要保留平台操作者和目标租户编号。
     */
    public Map<String, Object> platformTenantDetail(Long actorUserId, Long tenantId) {
        Map<String, Object> detail = platformTenantDetail(tenantId);
        writePlatformAuditLog(actorUserId, "tenant.detail_viewed", "平台查看租户 " + tenantId + " 详情");
        return detail;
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
     * 查询平台租户详情中的近期订单，只按目标租户读取，避免详情页泄露其他企业订单。
     */
    private List<Map<String, Object>> recentTenantOrders(Long tenantId) {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            return new ArrayList<>();
        }
        List<Order> orders = orderMapper.selectList(new QueryWrapper<Order>()
                .eq("tenant_id", tenantId)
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
                "tenantName", tenantName(order.getTenantId()),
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
                "handledByName", nullableActorName(order.getHandledBy()),
                "handledAt", order.getHandledAt(),
                "createdAt", order.getCreatedAt(),
                "paidAt", order.getPaidAt()
        );
    }

    /**
     * 查询当前租户的生效订阅，套餐摘要以这条记录为准。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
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
     * 按租户统计成员数量，Mapper 缺失时返回 0 以兼容单元测试和演示场景。
     */
    private Long countTenantMembers(Long tenantId) {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            return 0L;
        }
        return tenantMemberMapper.selectCount(new QueryWrapper<TenantMember>().eq("tenant_id", tenantId));
    }

    /**
     * 按租户统计客户数量，Mapper 缺失时返回 0 以兼容单元测试和演示场景。
     */
    private Long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            return 0L;
        }
        return customerMapper.selectCount(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
    }

    /**
     * 按租户统计线索数量，Mapper 缺失时返回 0 以兼容单元测试和演示场景。
     */
    private Long countLeads(Long tenantId) {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            return 0L;
        }
        return leadMapper.selectCount(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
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
     * 获取租户 Mapper，租户详情必须真实读取企业资料，不允许无 Mapper 时返回演示详情。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户数据源不可用");
        }
        return tenantMapper;
    }

    /**
     * 查询租户名称，历史订单关联租户缺失时返回占位名称供运营识别。
     */
    private String tenantName(Long tenantId) {
        if (tenantId == null) {
            return "未知企业";
        }
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            return "企业-" + tenantId;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? "企业-" + tenantId : tenant.getName();
    }

    /**
     * 查询套餐名称，套餐表缺失或历史套餐不存在时返回编码占位，避免近期订单展示空值。
     */
    private String planName(String planCode) {
        if (planCode == null) {
            return null;
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return "套餐-" + planCode;
        }
        Plan plan = planMapper.selectById(planCode);
        return plan == null ? "套餐-" + planCode : plan.getName();
    }

    /**
     * 查询平台操作者名称，历史处理人缺失时返回空值，不阻断租户详情展示。
     */
    private String nullableActorName(Long userId) {
        if (userId == null) {
            return null;
        }
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            return "用户-" + userId;
        }
        UserAccount user = userAccountMapper.selectById(userId);
        return user == null ? "用户-" + userId : user.getName();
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
