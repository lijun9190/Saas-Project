package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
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
 * 平台支付运营查询服务，负责支付对账摘要和试用运营风险检查读模型。
 */
@Service
public class PlatformPaymentOperationsQueryService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    private final RefundRecordMapper refundRecordMapper;

    /**
     * 注入平台支付运营查询所需 Mapper，可选 Mapper 缺失时返回空统计以兼容无数据库场景。
     */
    @Autowired
    public PlatformPaymentOperationsQueryService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                 ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                 ObjectProvider<PaymentCallbackRecordMapper> paymentCallbackRecordMapperProvider,
                                                 ObjectProvider<RefundRecordMapper> refundRecordMapperProvider) {
        this(orderMapperProvider, subscriptionMapperProvider, auditLogMapperProvider,
                paymentCallbackRecordMapperProvider == null ? null : paymentCallbackRecordMapperProvider.getIfAvailable(),
                refundRecordMapperProvider == null ? null : refundRecordMapperProvider.getIfAvailable());
    }

    /**
     * 创建兼容旧控制台门面的查询服务，可显式传入旧门面字段中的可选支付和退款 Mapper。
     */
    public PlatformPaymentOperationsQueryService(ObjectProvider<OrderMapper> orderMapperProvider,
                                                 ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                 PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                                 RefundRecordMapper refundRecordMapper) {
        this.orderMapperProvider = orderMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.paymentCallbackRecordMapper = paymentCallbackRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
    }

    /**
     * 汇总平台支付回调对账状态，先提供状态扫描和异常清单，后续可接入真实支付渠道账单文件。
     */
    public Map<String, Object> platformPaymentReconciliationSummary() {
        Map<String, Object> statusCounts = row("matched", 0, "duplicate", 0, "conflict", 0, "pending", 0);
        List<Map<String, Object>> issueCallbacks = new ArrayList<>();
        if (paymentCallbackRecordMapper == null) {
            return row("totalCallbackCount", 0,
                    "issueCallbackCount", 0,
                    "statusCounts", statusCounts,
                    "issueCallbacks", issueCallbacks);
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(
                new QueryWrapper<PaymentCallbackRecord>().orderByDesc("created_at"));
        if (callbacks == null) {
            callbacks = new ArrayList<>();
        }
        for (PaymentCallbackRecord callback : callbacks) {
            String status = normalizedReconciliationStatus(callback.getReconciliationStatus());
            statusCounts.put(status, ((Number) statusCounts.get(status)).intValue() + 1);
            if (!"matched".equals(status)) {
                issueCallbacks.add(paymentReconciliationIssueRow(callback, status));
            }
        }
        return row("totalCallbackCount", callbacks.size(),
                "issueCallbackCount", issueCallbacks.size(),
                "statusCounts", statusCounts,
                "issueCallbacks", issueCallbacks);
    }

    /**
     * 查询平台支付对账汇总并写入脱敏查看审计，只记录数量和状态分布。
     */
    public Map<String, Object> platformPaymentReconciliationSummary(Long actorUserId) {
        Map<String, Object> summary = platformPaymentReconciliationSummary();
        writePlatformAuditLog(actorUserId, "platform.payment_reconciliation_summary_viewed",
                "平台查看支付对账汇总，" + paymentReconciliationSummaryAuditDetail(summary));
        return summary;
    }

    /**
     * 汇总小范围付费试用运营检查项，帮助平台运营发现订阅、支付、退款和异常订单风险。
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
     * 生成支付对账汇总审计摘要，只保留聚合计数，不记录订单号、第三方流水或失败原因。
     */
    @SuppressWarnings("unchecked")
    private String paymentReconciliationSummaryAuditDetail(Map<String, Object> summary) {
        Map<String, Object> statusCounts = (Map<String, Object>) summary.get("statusCounts");
        return "totalCallbackCount=" + safeLong(summary.get("totalCallbackCount"))
                + "，issueCallbackCount=" + safeLong(summary.get("issueCallbackCount"))
                + "，matchedCount=" + safeLong(statusCounts == null ? null : statusCounts.get("matched"))
                + "，duplicateCount=" + safeLong(statusCounts == null ? null : statusCounts.get("duplicate"))
                + "，conflictCount=" + safeLong(statusCounts == null ? null : statusCounts.get("conflict"))
                + "，pendingCount=" + safeLong(statusCounts == null ? null : statusCounts.get("pending"));
    }

    /**
     * 将对账状态收敛到平台支持的四类，未知状态按待核对处理。
     */
    private String normalizedReconciliationStatus(String status) {
        if ("matched".equals(status) || "duplicate".equals(status) || "conflict".equals(status)
                || "pending".equals(status)) {
            return status;
        }
        return "pending";
    }

    /**
     * 构造需要运营关注的回调摘要，不返回支付流水和原始回调来源，避免摘要页暴露过多排障细节。
     */
    private Map<String, Object> paymentReconciliationIssueRow(PaymentCallbackRecord callback, String status) {
        return row(
                "id", callback.getId(),
                "tenantId", callback.getTenantId(),
                "orderNo", callback.getOrderNo(),
                "channel", callback.getChannel(),
                "callbackStatus", callback.getCallbackStatus(),
                "failureReason", callback.getFailureReason(),
                "handledResult", callback.getHandledResult(),
                "reconciliationStatus", status,
                "createdAt", callback.getCreatedAt()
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
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(
                new QueryWrapper<PaymentCallbackRecord>());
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
            if (!"matched".equals(normalizedReconciliationStatus(callback.getReconciliationStatus()))) {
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
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
        }
    }

    /**
     * 安全读取长整型统计值，缺失值按 0 处理，避免审计摘要出现 null。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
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
