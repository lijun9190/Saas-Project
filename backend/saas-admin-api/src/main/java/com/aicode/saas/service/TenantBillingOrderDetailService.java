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
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户账单订单详情查询服务，负责按当前租户边界读取订单并组装支付页展示信息。
 */
@Service
public class TenantBillingOrderDetailService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final TenantBillingOrderCreationService tenantBillingOrderCreationService;

    /**
     * 注入订单详情查询所需组件，复用订单创建服务中的支付页 mock 信息组装口径。
     */
    public TenantBillingOrderDetailService(ObjectProvider<OrderMapper> orderMapperProvider,
                                           ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                           ObjectProvider<TenantMapper> tenantMapperProvider,
                                           ObjectProvider<PlanMapper> planMapperProvider,
                                           ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                           PlatformPlanQueryService platformPlanQueryService,
                                           TenantBillingOrderCreationService tenantBillingOrderCreationService) {
        this.orderMapperProvider = orderMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.platformPlanQueryService = platformPlanQueryService;
        this.tenantBillingOrderCreationService = tenantBillingOrderCreationService;
    }

    /**
     * 查询当前租户内指定账单订单，订单号和租户编号联合限定，避免租户通过订单号读取其他企业订单。
     */
    public Map<String, Object> tenantBillingOrderDetail(Long tenantId, String orderNo) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        Order order = requireOrderMapper().selectOne(TenantScopedQueryFactory.forTenant(tenantId).orderQuery()
                .eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = platformPlanQueryService.findPlan(order.getPlanCode());
        Map<String, Object> data = orderRow(order);
        tenantBillingOrderCreationService.enrichTenantPaymentOrder(data, order, subscription, plan);
        return data;
    }

    /**
     * 获取订单 Mapper，租户账单详情必须读取真实订单记录并强制带租户边界。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
    }

    /**
     * 查询当前租户的生效订阅，支付页续费预览以这条记录为准。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).subscriptionQuery()
                .eq("status", "active"));
    }

    /**
     * 将订单记录转换为账单详情字段，并补齐租户、套餐和处理人展示名称。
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
     * 读取必填文本参数并做基础清洗，避免空订单号进入数据库查询。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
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
