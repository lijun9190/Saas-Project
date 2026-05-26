package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 租户账单订单创建服务，负责新购、续费订单写入以及支付页 mock 信息组装。
 */
@Service
public class TenantBillingOrderCreationService {
    private static final long MOCK_PAYMENT_EXPIRE_MINUTES = 30L;

    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final AtomicLong orderNoGenerator;

    /**
     * Spring 注入构造方法，订单号生成器独立初始化，控制台服务直接构造时会传入共享生成器。
     */
    @Autowired
    public TenantBillingOrderCreationService(ObjectProvider<OrderMapper> orderMapperProvider,
                                             ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                             ObjectProvider<TenantMapper> tenantMapperProvider,
                                             ObjectProvider<PlanMapper> planMapperProvider,
                                             ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                             PlatformPlanQueryService platformPlanQueryService) {
        this(orderMapperProvider, subscriptionMapperProvider, tenantMapperProvider, planMapperProvider,
                userAccountMapperProvider, platformPlanQueryService, new AtomicLong(1000L));
    }

    /**
     * 直接构造时注入共享订单号生成器，兼容控制台服务单元测试直接 new 的场景。
     */
    public TenantBillingOrderCreationService(ObjectProvider<OrderMapper> orderMapperProvider,
                                             ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                             ObjectProvider<TenantMapper> tenantMapperProvider,
                                             ObjectProvider<PlanMapper> planMapperProvider,
                                             ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                             PlatformPlanQueryService platformPlanQueryService,
                                             AtomicLong orderNoGenerator) {
        this.orderMapperProvider = orderMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.platformPlanQueryService = platformPlanQueryService;
        this.orderNoGenerator = orderNoGenerator;
    }

    /**
     * 创建租户套餐订单，真实 Mapper 可用时写入 billing_order，金额始终来自服务端套餐配置。
     */
    public Map<String, Object> createTenantOrder(Long tenantId, Map<String, Object> body) {
        String planCode = String.valueOf(body.getOrDefault("planCode", "free"));
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        Plan plan = findPlan(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        Order order = new Order(null, tenantId, nextOrderNo(), plan.getCode(), "purchase", channel, plan.getPriceCent());
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            orderMapper.insert(order);
        }
        return orderRow(order);
    }

    /**
     * 创建租户续费订单，续费套餐只能来自当前订阅，避免前端伪造 planCode 造成续费金额被篡改。
     */
    public Map<String, Object> createTenantRenewalOrder(Long tenantId, Map<String, Object> body) {
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).subscriptionQuery());
        if (subscription == null) {
            throw new IllegalStateException("当前租户暂无可续费订阅");
        }
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        Plan plan = findPlan(subscription.getPlanCode());
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        Order order = new Order(null, tenantId, nextOrderNo(), plan.getCode(), "renewal", channel, plan.getPriceCent());
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            orderMapper.insert(order);
        }
        Map<String, Object> data = orderRow(order);
        data.put("renewal", true);
        enrichTenantPaymentOrder(data, order, subscription, plan);
        return data;
    }

    /**
     * 为租户支付页补充支付有效期、mock 支付单和续费预览；这些字段不落库，真实状态仍以订单和订阅表为准。
     */
    public void enrichTenantPaymentOrder(Map<String, Object> data, Order order, Subscription subscription, Plan plan) {
        data.put("paymentExpiresAt", paymentExpiresAt(order));
        data.put("paymentMock", paymentMock(order));
        data.put("subscription", subscriptionRow(subscription));
        if ("renewal".equals(normalizedOrderType(order))) {
            data.put("renewal", true);
            data.put("renewalPreview", renewalPreview(order, subscription, plan));
        }
    }

    /**
     * 构造支付页展示用的 mock 支付信息，不包含真实网关密钥、签名或 Token。
     */
    public Map<String, Object> paymentMock(Order order) {
        String paymentNo = "MOCK-PAY-" + order.getOrderNo();
        return row(
                "provider", order.getChannel() + "_mock",
                "channel", order.getChannel(),
                "paymentNo", paymentNo,
                "payeeName", "CRM SaaS 模拟收款方",
                "paymentRemark", "续费订单 " + order.getOrderNo(),
                "mockQrText", "MOCK_QR|" + order.getOrderNo() + "|" + order.getChannel() + "|" + order.getAmountCent(),
                "realCharge", false,
                "nextAction", "确认支付会走 mock 成功回调，不会真实扣款"
        );
    }

    /**
     * 计算续费支付完成后的预计到期时间，未过期订阅顺延，过期或历史空字段从当前时间重算。
     */
    public Map<String, Object> renewalPreview(Order order, Subscription subscription, Plan plan) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime currentExpiresAt = subscription == null ? null : subscription.getExpiresAt();
        LocalDateTime baseTime = currentExpiresAt != null && currentExpiresAt.isAfter(now) ? currentExpiresAt : now;
        return row(
                "planCode", order.getPlanCode(),
                "planName", plan == null ? planName(order.getPlanCode()) : plan.getName(),
                "currentExpiresAt", currentExpiresAt,
                "renewDays", 30,
                "expectedExpiresAt", baseTime.plusDays(30),
                "billingNote", "支付完成后订阅将顺延 30 天"
        );
    }

    /**
     * 生成业务订单号，先保证本地唯一性，后续接入数据库唯一约束冲突重试。
     */
    private String nextOrderNo() {
        return "SO" + System.currentTimeMillis() + orderNoGenerator.incrementAndGet();
    }

    /**
     * 按套餐编码查询服务端套餐定义，优先复用平台套餐服务的真实表和演示兜底口径。
     */
    private Plan findPlan(String planCode) {
        return platformPlanQueryService.findPlan(planCode);
    }

    /**
     * 计算 mock 支付有效期，当前阶段只展示过期时间，真正自动关单后续单独迭代。
     */
    private LocalDateTime paymentExpiresAt(Order order) {
        LocalDateTime createdAt = order.getCreatedAt() == null ? LocalDateTime.now() : order.getCreatedAt();
        return createdAt.plusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
    }

    /**
     * 获取订阅 Mapper，续费订单必须基于真实当前订阅生成。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return subscriptionMapper;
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
     * 将订阅实体转换为接口返回字段，便于前端支付后刷新当前套餐状态。
     */
    private Map<String, Object> subscriptionRow(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "status", subscription.getStatus(),
                "source", subscription.getSource(),
                "expiresAt", subscription.getExpiresAt(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", subscriptionRemainingDays(subscription)
        );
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
     * 查询可为空的操作者姓名，订单尚未处理时不展示“用户-null”这类占位文本。
     */
    private String nullableActorName(Long userId) {
        if (userId == null) {
            return null;
        }
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null) {
            return "用户-" + userId;
        }
        UserAccount account = userAccountMapper.selectById(userId);
        return account == null ? "用户-" + userId : account.getName();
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
