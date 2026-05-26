package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户支付结果处理服务，负责 mock 支付成功、失败回调的订单状态、订阅和审计闭环。
 */
@Service
public class TenantPaymentResultService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PaymentCallbackRecordMapper paymentCallbackRecordMapper;

    /**
     * 注入支付结果处理所需 Mapper，回调记录 Mapper 缺失时保持原有无数据库测试兼容。
     */
    public TenantPaymentResultService(ObjectProvider<OrderMapper> orderMapperProvider,
                                      ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                      ObjectProvider<TenantMapper> tenantMapperProvider,
                                      ObjectProvider<PlanMapper> planMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      PaymentCallbackRecordMapper paymentCallbackRecordMapper) {
        this.orderMapperProvider = orderMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.paymentCallbackRecordMapper = paymentCallbackRecordMapper;
    }

    /**
     * 模拟订单支付成功，更新订单状态并激活当前租户订阅，作为接入真实支付前的业务闭环。
     */
    public Map<String, Object> markTenantOrderPaid(Long tenantId, Long actorUserId, String orderNo, Map<String, Object> body) {
        OrderMapper orderMapper = requireOrderMapper();
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Order order = orderMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).orderQuery()
                .eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        String providerTradeNo = String.valueOf(body.getOrDefault("providerTradeNo", "manual-" + orderNo));
        String handledResult = resolvePaymentCallbackHandledResult(order.getStatus(), "paid");
        writePaymentCallbackRecord(order, "paid", providerTradeNo, null,
                "tenant_mock_success", handledResult);
        if ("paid".equals(order.getStatus())) {
            // 支付平台可能重复回调，已支付订单只返回当前订阅，避免重复写账务状态。
            Subscription subscription = loadSubscriptionForPaymentResult(subscriptionMapper, order.getTenantId());
            Map<String, Object> data = orderRow(order);
            data.put("providerTradeNo", order.getProviderTradeNo());
            data.put("subscription", subscriptionRow(subscription));
            data.put("handledResult", handledResult);
            return data;
        }
        order.markPaid(providerTradeNo);
        orderMapper.updateById(order);
        Subscription subscription = activateSubscription(subscriptionMapper, order.getTenantId(), order.getPlanCode());
        writeTenantAuditLog(tenantId, actorUserId, "payment.succeeded",
                "订单 " + orderNo + " 支付成功，开通套餐 " + order.getPlanCode());
        Map<String, Object> data = orderRow(order);
        data.put("providerTradeNo", order.getProviderTradeNo());
        data.put("subscription", subscriptionRow(subscription));
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 模拟订单支付失败，更新订单失败状态并写入失败支付审计，作为异常订单处理的轻量闭环。
     */
    public Map<String, Object> markTenantOrderFailed(Long tenantId, Long actorUserId, String orderNo, Map<String, Object> body) {
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).orderQuery()
                .eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        String providerTradeNo = String.valueOf(body.getOrDefault("providerTradeNo", "failed-" + orderNo));
        String failureReason = optionalString(body.get("reason"));
        if (failureReason == null) {
            failureReason = "支付失败";
        }
        String handledResult = resolvePaymentCallbackHandledResult(order.getStatus(), "failed");
        writePaymentCallbackRecord(order, "failed", providerTradeNo, failureReason,
                "tenant_mock_failed", handledResult);
        if ("paid".equals(order.getStatus()) || "failed".equals(order.getStatus())) {
            // 已支付订单不能被失败回调回滚；已失败订单重复失败回调保持幂等。
            Map<String, Object> data = orderRow(order);
            data.put("handledResult", handledResult);
            return data;
        }
        order.markFailed(providerTradeNo, failureReason);
        orderMapper.updateById(order);
        writeTenantAuditLog(tenantId, actorUserId, "payment.failed",
                "订单 " + orderNo + " 支付失败，原因=" + failureReason);
        Map<String, Object> data = orderRow(order);
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 获取订单 Mapper，支付结果处理必须真实更新订单，避免只返回前端假状态。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
    }

    /**
     * 获取订阅 Mapper，支付成功必须真实激活订阅权益。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return subscriptionMapper;
    }

    /**
     * 支付成功后续费租户订阅，已有订阅按当前到期时间或当前时间延长 30 天，暂无订阅则创建新记录。
     */
    private Subscription activateSubscription(SubscriptionMapper subscriptionMapper, Long tenantId, String planCode) {
        Subscription subscription = subscriptionMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).subscriptionQuery());
        if (subscription == null) {
            subscription = new Subscription(null, tenantId, planCode, "payment");
            subscriptionMapper.insert(subscription);
            return subscription;
        }
        // 支付成功只在订单首次进入 paid 时调用；重复 paid 回调会走只读路径，避免幂等场景重复续期。
        subscription.renewByPayment(planCode);
        subscriptionMapper.updateById(subscription);
        return subscription;
    }

    /**
     * 读取支付结果对应订阅，重复回调只查询不写入，避免破坏支付幂等性。
     */
    private Subscription loadSubscriptionForPaymentResult(SubscriptionMapper subscriptionMapper, Long tenantId) {
        Subscription subscription = subscriptionMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).subscriptionQuery());
        if (subscription == null) {
            throw new IllegalStateException("已支付订单缺少订阅记录");
        }
        return subscription;
    }

    /**
     * 统一判定本次支付回调对订单主状态的处理结果，便于成功和失败回调共用同一套状态机规则。
     */
    private String resolvePaymentCallbackHandledResult(String currentStatus, String callbackStatus) {
        if ("paid".equals(callbackStatus)) {
            return "paid".equals(currentStatus) ? "idempotent_ignored" : "state_changed";
        }
        if ("paid".equals(currentStatus)) {
            return "rejected_paid_terminal";
        }
        if ("failed".equals(currentStatus)) {
            return "idempotent_ignored";
        }
        return "state_changed";
    }

    /**
     * 写入支付回调记录，保留每次成功、失败、幂等忽略和终态拒绝的处理留痕。
     */
    private void writePaymentCallbackRecord(Order order, String callbackStatus, String providerTradeNo,
                                            String failureReason, String rawSource, String handledResult) {
        if (paymentCallbackRecordMapper == null) {
            return;
        }
        paymentCallbackRecordMapper.insert(new PaymentCallbackRecord(null, order.getTenantId(), order.getOrderNo(),
                order.getChannel(), callbackStatus, providerTradeNo, failureReason, rawSource, handledResult));
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于使用默认失败原因。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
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
