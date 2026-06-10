package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Subscription;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 可信支付结果服务，集中执行渠道验证、账务核对、回调去重和订单状态条件抢占。
 */
@Service
public class TrustedPaymentResultService {
    private static final String SUPPORTED_CURRENCY = "CNY";

    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<PaymentCallbackRecordMapper> paymentCallbackRecordMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PaymentResultVerifier paymentResultVerifier;

    /**
     * 注入支付状态机所需依赖，验证器默认关闭，真实渠道接入后再替换为签名验证实现。
     */
    public TrustedPaymentResultService(ObjectProvider<OrderMapper> orderMapperProvider,
                                       ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                       ObjectProvider<PaymentCallbackRecordMapper> paymentCallbackRecordMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       PaymentResultVerifier paymentResultVerifier) {
        this.orderMapperProvider = orderMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.paymentCallbackRecordMapperProvider = paymentCallbackRecordMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.paymentResultVerifier = paymentResultVerifier;
    }

    /**
     * 处理已验证支付结果，只有回调唯一键和订单 pending 状态都抢占成功时才改变订阅。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> process(TrustedPaymentResult result) {
        validateRequiredFields(result);
        if (paymentResultVerifier == null || !paymentResultVerifier.verify(result)) {
            throw new IllegalStateException("可信支付结果处理未启用或验证失败");
        }
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(new QueryWrapper<Order>().eq("order_no", result.getOrderNo()));
        if (order == null) {
            throw new IllegalArgumentException("商户订单不存在");
        }
        validateOrder(result, order);

        PaymentCallbackRecord callback = new PaymentCallbackRecord(null, order.getTenantId(), order.getOrderNo(),
                result.getChannel(), result.getStatus(), result.getProviderTradeNo(),
                normalizedFailureReason(result), result.getSource(), "processing");
        PaymentCallbackRecordMapper callbackMapper = requirePaymentCallbackRecordMapper();
        if (callbackMapper.insertTrustedCallbackIfAbsent(callback) != 1) {
            return resultRow(order, "idempotent_ignored");
        }

        String handledResult = claimOrderState(orderMapper, order, result);
        callback.completeHandling(handledResult);
        callbackMapper.updateHandlingResult(callback);
        if ("state_changed".equals(handledResult) && "paid".equals(result.getStatus())) {
            renewSubscription(order);
        }
        if ("state_changed".equals(handledResult)) {
            writeAudit(order, result);
        }
        return resultRow(order, handledResult);
    }

    /**
     * 校验命令必填字段和受控枚举，避免空流水或未知状态进入数据库唯一约束。
     */
    private void validateRequiredFields(TrustedPaymentResult result) {
        if (result == null || blank(result.getOrderNo()) || blank(result.getChannel())
                || blank(result.getProviderTradeNo()) || blank(result.getSource())) {
            throw new IllegalArgumentException("支付结果字段不完整");
        }
        if (!"paid".equals(result.getStatus()) && !"failed".equals(result.getStatus())) {
            throw new IllegalArgumentException("支付结果状态不支持");
        }
    }

    /**
     * 使用服务端订单核对渠道、金额和币种，前端或回调载荷不能覆盖正式账务字段。
     */
    private void validateOrder(TrustedPaymentResult result, Order order) {
        if (!order.getChannel().equals(result.getChannel())) {
            throw new IllegalArgumentException("支付渠道与订单不一致");
        }
        if (order.getAmountCent() != result.getAmountCent()) {
            throw new IllegalArgumentException("支付金额与订单不一致");
        }
        if (!SUPPORTED_CURRENCY.equalsIgnoreCase(result.getCurrency())) {
            throw new IllegalArgumentException("支付币种与订单不一致");
        }
    }

    /**
     * 使用订单 pending 条件更新抢占处理权，失败回调不能覆盖已支付终态。
     */
    private String claimOrderState(OrderMapper orderMapper, Order order, TrustedPaymentResult result) {
        UpdateWrapper<Order> update = new UpdateWrapper<Order>()
                .eq("id", order.getId())
                .eq("status", "pending")
                .set("status", result.getStatus())
                .set("provider_trade_no", result.getProviderTradeNo());
        if ("paid".equals(result.getStatus())) {
            update.set("failure_reason", null).set("paid_at", LocalDateTime.now());
        } else {
            update.set("failure_reason", normalizedFailureReason(result));
        }
        if (orderMapper.update(null, update) == 1) {
            if ("paid".equals(result.getStatus())) {
                order.markPaid(result.getProviderTradeNo());
            } else {
                order.markFailed(result.getProviderTradeNo(), normalizedFailureReason(result));
            }
            return "state_changed";
        }
        Order current = orderMapper.selectOne(new QueryWrapper<Order>().eq("id", order.getId()));
        if (current != null && "paid".equals(current.getStatus()) && "failed".equals(result.getStatus())) {
            return "rejected_paid_terminal";
        }
        return "idempotent_ignored";
    }

    /**
     * 首次成功支付后创建或顺延订阅，该方法只会由订单条件抢占成功的事务调用。
     */
    private void renewSubscription(Order order) {
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", order.getTenantId()));
        if (subscription == null) {
            subscriptionMapper.insert(new Subscription(null, order.getTenantId(), order.getPlanCode(), "payment"));
            return;
        }
        subscription.renewByPayment(order.getPlanCode());
        subscriptionMapper.updateById(subscription);
    }

    /**
     * 写入不含签名和凭据的支付审计摘要，避免敏感回调内容进入日志。
     */
    private void writeAudit(Order order, TrustedPaymentResult result) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        String action = "paid".equals(result.getStatus()) ? "payment.succeeded" : "payment.failed";
        auditLogMapper.insert(new AuditLog(null, order.getTenantId(), null, action,
                "可信支付结果处理订单 " + order.getOrderNo() + "，渠道=" + order.getChannel()));
    }

    /**
     * 返回状态机最小结果，不回传签名、原始载荷或其他支付凭据。
     */
    private Map<String, Object> resultRow(Order order, String handledResult) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", order.getOrderNo());
        data.put("tenantId", order.getTenantId());
        data.put("status", order.getStatus());
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 规范化失败原因，避免空值污染失败订单和回调记录。
     */
    private String normalizedFailureReason(TrustedPaymentResult result) {
        return blank(result.getFailureReason()) ? "支付失败" : result.getFailureReason().trim();
    }

    /**
     * 判断文本是否为空，支付状态机不接受空白关键字段。
     */
    private boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * 获取订单 Mapper，可信支付处理必须真实落库。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper mapper = orderMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订单组件不可用");
        }
        return mapper;
    }

    /**
     * 获取订阅 Mapper，支付成功必须在同一事务中更新正式权益。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅组件不可用");
        }
        return mapper;
    }

    /**
     * 获取回调 Mapper，支付结果必须先取得数据库唯一处理权。
     */
    private PaymentCallbackRecordMapper requirePaymentCallbackRecordMapper() {
        PaymentCallbackRecordMapper mapper = paymentCallbackRecordMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("支付回调组件不可用");
        }
        return mapper;
    }
}
