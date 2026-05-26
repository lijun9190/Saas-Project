package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台试用运营检查清单服务，负责聚合订单、回调、退款和订阅到期风险。
 */
@Service
public class PlatformTrialOperationChecklistService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    private final RefundRecordMapper refundRecordMapper;

    /**
     * 注入订单、订阅、支付回调和退款 Mapper，Mapper 缺失时对应风险项按空数据处理。
     */
    @Autowired
    public PlatformTrialOperationChecklistService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                  ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                  PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                                  RefundRecordMapper refundRecordMapper) {
        this.orderMapperProvider = orderMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.paymentCallbackRecordMapper = paymentCallbackRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
    }

    /**
     * 汇总小范围付费试用运营检查项，帮助平台运营集中发现订阅、支付、退款和异常订单风险。
     */
    public Map<String, Object> platformTrialOperationChecklist() {
        List<Order> orders = loadRecentPlatformOrders();
        List<PaymentCallbackRecord> callbacks = loadPaymentCallbacksForChecklist();
        List<RefundRecord> refunds = loadRefundsForChecklist();
        List<Subscription> subscriptions = loadSubscriptionsForChecklist();

        int failedPendingOrderCount = countFailedPendingOrders(orders);
        int issueCallbackCount = countIssueCallbacks(callbacks);
        int pendingRefundReviewCount = countPendingRefundReviews(refunds);
        int needsInfoRefundCount = countRefundStatus(refunds, "needs_info");
        int expiringSubscriptionCount = countExpiringPaidSubscriptions(subscriptions, 7, false);
        int expiredSubscriptionCount = countExpiringPaidSubscriptions(subscriptions, 0, true);

        List<Map<String, Object>> riskItems = new ArrayList<>();
        riskItems.add(row("key", "failedPendingOrders", "label", "待处理失败订单", "count", failedPendingOrderCount));
        riskItems.add(row("key", "issueCallbacks", "label", "异常支付回调", "count", issueCallbackCount));
        riskItems.add(row("key", "pendingRefundReviews", "label", "待审核退款", "count", pendingRefundReviewCount));
        riskItems.add(row("key", "needsInfoRefunds", "label", "待补材料退款", "count", needsInfoRefundCount));
        riskItems.add(row("key", "expiringSubscriptions", "label", "7天内到期订阅", "count", expiringSubscriptionCount));
        riskItems.add(row("key", "expiredSubscriptions", "label", "已过期付费订阅", "count", expiredSubscriptionCount));

        return row(
                "failedPendingOrderCount", failedPendingOrderCount,
                "issueCallbackCount", issueCallbackCount,
                "pendingRefundReviewCount", pendingRefundReviewCount,
                "needsInfoRefundCount", needsInfoRefundCount,
                "expiringSubscriptionCount", expiringSubscriptionCount,
                "expiredSubscriptionCount", expiredSubscriptionCount,
                "riskItems", riskItems
        );
    }

    /**
     * 读取近期平台订单用于运营检查，Mapper 不可用时返回空列表，避免摘要接口阻断平台首页。
     */
    private List<Order> loadRecentPlatformOrders() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            return new ArrayList<>();
        }
        List<Order> orders = orderMapper.selectList(new QueryWrapper<Order>().orderByDesc("created_at").last("limit 200"));
        return orders == null ? new ArrayList<>() : orders;
    }

    /**
     * 读取支付回调用于检查异常对账状态，摘要只统计状态数量，不暴露原始回调。
     */
    private List<PaymentCallbackRecord> loadPaymentCallbacksForChecklist() {
        if (paymentCallbackRecordMapper == null) {
            return new ArrayList<>();
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(new QueryWrapper<PaymentCallbackRecord>());
        return callbacks == null ? new ArrayList<>() : callbacks;
    }

    /**
     * 读取退款记录用于检查待审核和待补材料状态，退款详情仍由订单详情接口展示。
     */
    private List<RefundRecord> loadRefundsForChecklist() {
        if (refundRecordMapper == null) {
            return new ArrayList<>();
        }
        List<RefundRecord> refunds = refundRecordMapper.selectList(new QueryWrapper<RefundRecord>());
        return refunds == null ? new ArrayList<>() : refunds;
    }

    /**
     * 读取订阅记录用于检查付费订阅到期风险，免费版不计入付费试用风险。
     */
    private List<Subscription> loadSubscriptionsForChecklist() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return new ArrayList<>();
        }
        List<Subscription> subscriptions = subscriptionMapper.selectList(new QueryWrapper<Subscription>());
        return subscriptions == null ? new ArrayList<>() : subscriptions;
    }

    /**
     * 统计仍未人工处理的失败订单，帮助平台运营优先处理支付失败或异常订单。
     */
    private int countFailedPendingOrders(List<Order> orders) {
        int count = 0;
        for (Order order : orders) {
            if ("failed".equals(order.getStatus()) && "pending".equals(order.getHandlingStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计非匹配支付回调，重复、冲突和待核对都需要平台运营关注。
     */
    private int countIssueCallbacks(List<PaymentCallbackRecord> callbacks) {
        int count = 0;
        for (PaymentCallbackRecord callback : callbacks) {
            if (!"matched".equals(PlatformPaymentReconciliationQueryService
                    .normalizedReconciliationStatus(callback.getReconciliationStatus()))) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计仍停留在渠道结果状态的退款记录，这类记录尚未形成平台审核结论。
     */
    private int countPendingRefundReviews(List<RefundRecord> refunds) {
        int count = 0;
        for (RefundRecord refund : refunds) {
            if ("succeeded".equals(refund.getRefundStatus()) || "failed".equals(refund.getRefundStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计指定退款状态数量，用于突出待补材料等需要继续跟进的审核结果。
     */
    private int countRefundStatus(List<RefundRecord> refunds, String status) {
        int count = 0;
        for (RefundRecord refund : refunds) {
            if (status.equals(refund.getRefundStatus())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计付费订阅到期风险，过期统计和即将到期统计分开，避免运营优先级混淆。
     */
    private int countExpiringPaidSubscriptions(List<Subscription> subscriptions, int days, boolean expiredOnly) {
        int count = 0;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime boundary = now.plusDays(days);
        for (Subscription subscription : subscriptions) {
            if (!"active".equals(subscription.getStatus()) || "free".equals(subscription.getPlanCode())
                    || subscription.getExpiresAt() == null) {
                continue;
            }
            if (expiredOnly && subscription.getExpiresAt().isBefore(now)) {
                count++;
            }
            if (!expiredOnly && !subscription.getExpiresAt().isBefore(now)
                    && !subscription.getExpiresAt().isAfter(boundary)) {
                count++;
            }
        }
        return count;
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
