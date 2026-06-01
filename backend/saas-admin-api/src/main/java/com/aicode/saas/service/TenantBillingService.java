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
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 租户账单服务，负责订阅调整、套餐订单、模拟支付回调和待支付订单自动关单。
 */
@Service
public class TenantBillingService {
    private static final int MOCK_PAYMENT_EXPIRE_MINUTES = 30;

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    private final PlatformPlanQueryService platformPlanQueryService;
    private final PlatformOrderQueryService platformOrderQueryService;
    private final AtomicLong orderNoGenerator = new AtomicLong(1000L);

    /**
     * 注入租户账单服务所需 Mapper 和平台展示服务，支付回调 Mapper 可缺省以兼容无数据库测试场景。
     */
    @Autowired
    public TenantBillingService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                ObjectProvider<PlanMapper> planMapperProvider,
                                ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                ObjectProvider<OrderMapper> orderMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                ObjectProvider<PaymentCallbackRecordMapper> paymentCallbackRecordMapperProvider,
                                PlatformPlanQueryService platformPlanQueryService,
                                PlatformOrderQueryService platformOrderQueryService) {
        this(tenantMapperProvider, planMapperProvider, subscriptionMapperProvider, orderMapperProvider,
                auditLogMapperProvider,
                paymentCallbackRecordMapperProvider == null ? null : paymentCallbackRecordMapperProvider.getIfAvailable(),
                platformPlanQueryService, platformOrderQueryService);
    }

    /**
     * 创建兼容旧控制台门面的账单服务，可显式传入旧门面字段中的支付回调 Mapper。
     */
    public TenantBillingService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                ObjectProvider<PlanMapper> planMapperProvider,
                                ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                ObjectProvider<OrderMapper> orderMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                PlatformPlanQueryService platformPlanQueryService,
                                PlatformOrderQueryService platformOrderQueryService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.paymentCallbackRecordMapper = paymentCallbackRecordMapper;
        this.platformPlanQueryService = platformPlanQueryService;
        this.platformOrderQueryService = platformOrderQueryService;
    }

    /**
     * 平台手动调整租户订阅，真实写入订阅表并记录租户审计，便于运营处理线下续费或补偿开通。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> manualAdjustTenantSubscription(Long actorUserId, Long tenantId, Map<String, Object> body) {
        String planCode = stringValue(body.get("planCode"), "套餐编码不能为空");
        String reason = stringValue(body.get("reason"), "手动调整原因不能为空");
        TenantMapper tenantMapper = requireTenantMapper();
        if (tenantMapper.selectById(tenantId) == null) {
            throw new IllegalArgumentException("租户不存在");
        }
        PlanMapper planMapper = requirePlanMapper();
        if (planMapper.selectById(planCode) == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            subscription = new Subscription(null, tenantId, planCode, "manual");
            subscriptionMapper.insert(subscription);
        } else {
            subscription.activate(planCode, "manual");
            subscriptionMapper.updateById(subscription);
        }
        writeTenantAuditLog(tenantId, actorUserId, "subscription.manual_adjusted",
                "平台手动调整租户 " + tenantId + " 套餐为 " + planCode + "，原因=" + reason);
        return subscriptionRow(subscription);
    }

    /**
     * 预览租户套餐升级或降级的最小差价规则，金额只来自服务端套餐和订阅，不接受前端报价。
     */
    public Map<String, Object> previewPlatformTenantPlanChange(Long tenantId, Map<String, Object> body) {
        String targetPlanCode = stringValue(body.get("targetPlanCode"), "目标套餐不能为空");
        Subscription subscription = requireSubscriptionMapper().selectOne(tenantScope(tenantId).subscriptionQuery()
                .eq("status", "active"));
        if (subscription == null) {
            throw new IllegalStateException("当前租户暂无有效订阅");
        }
        PlanMapper planMapper = requirePlanMapper();
        Plan currentPlan = planMapper.selectById(subscription.getPlanCode());
        Plan targetPlan = planMapper.selectById(targetPlanCode);
        if (currentPlan == null) {
            throw new IllegalStateException("当前套餐不存在");
        }
        if (targetPlan == null) {
            throw new IllegalArgumentException("目标套餐不存在");
        }
        int remainingDays = remainingSubscriptionDays(subscription, currentPlan);
        String changeType = planChangeType(currentPlan, targetPlan);
        int dueAmountCent = planChangeDueAmountCent(currentPlan, targetPlan, remainingDays, changeType);
        String effectivePolicy = planChangeEffectivePolicy(changeType);
        return row(
                "tenantId", tenantId,
                "currentPlanCode", currentPlan.getCode(),
                "currentPlanName", currentPlan.getName(),
                "currentPriceCent", currentPlan.getPriceCent(),
                "targetPlanCode", targetPlan.getCode(),
                "targetPlanName", targetPlan.getName(),
                "targetPriceCent", targetPlan.getPriceCent(),
                "remainingDays", remainingDays,
                "changeType", changeType,
                "dueAmountCent", dueAmountCent,
                "refundAmountCent", 0,
                "effectivePolicy", effectivePolicy,
                "billingNote", planChangeBillingNote(changeType)
        );
    }

    /**
     * 创建平台升级差价订单，订单金额复用服务端差价预览结果，避免前端传价影响真实账务。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createPlatformTenantUpgradeOrder(Long actorUserId, Long tenantId, Map<String, Object> body) {
        Map<String, Object> preview = previewPlatformTenantPlanChange(tenantId, body);
        if (!"upgrade".equals(preview.get("changeType")) || ((Number) preview.get("dueAmountCent")).intValue() <= 0) {
            throw new IllegalStateException("只有升级补差价允许创建支付订单");
        }
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        String targetPlanCode = String.valueOf(preview.get("targetPlanCode"));
        int dueAmountCent = ((Number) preview.get("dueAmountCent")).intValue();
        Order order = new Order(null, tenantId, nextOrderNo(), targetPlanCode, "upgrade", channel, dueAmountCent);
        requireOrderMapper().insert(order);
        writePlatformAuditLog(actorUserId, "order.upgrade_created",
                "租户 " + tenantId + " 创建升级差价订单 " + order.getOrderNo()
                        + "，目标套餐=" + targetPlanCode + "，金额=" + dueAmountCent);
        return platformOrderQueryService.orderRow(order);
    }

    /**
     * 创建租户套餐订单，真实 Mapper 可用时写入 billing_order，金额始终来自服务端套餐配置。
     */
    public Map<String, Object> createTenantOrder(Long tenantId, Map<String, Object> body) {
        String planCode = String.valueOf(body.getOrDefault("planCode", "free"));
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        Plan plan = platformPlanQueryService.findPlan(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        Order order = new Order(null, tenantId, nextOrderNo(), plan.getCode(), "purchase", channel, plan.getPriceCent());
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            orderMapper.insert(order);
        }
        return platformOrderQueryService.orderRow(order);
    }

    /**
     * 创建租户续费订单，续费套餐只能来自当前订阅，避免前端伪造 planCode 造成续费金额被篡改。
     */
    public Map<String, Object> createTenantRenewalOrder(Long tenantId, Map<String, Object> body) {
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            throw new IllegalStateException("当前租户暂无可续费订阅");
        }
        String channel = String.valueOf(body.getOrDefault("channel", "manual"));
        Plan plan = platformPlanQueryService.findPlan(subscription.getPlanCode());
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        Order order = new Order(null, tenantId, nextOrderNo(), plan.getCode(), "renewal", channel, plan.getPriceCent());
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper != null) {
            orderMapper.insert(order);
        }
        Map<String, Object> data = platformOrderQueryService.orderRow(order);
        data.put("renewal", true);
        enrichTenantPaymentOrder(data, order, subscription, plan);
        return data;
    }

    /**
     * 查询当前租户内指定账单订单，订单号和租户编号联合限定，避免租户通过订单号读取其他企业订单。
     */
    public Map<String, Object> tenantBillingOrderDetail(Long tenantId, String orderNo) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        Order order = requireOrderMapper().selectOne(tenantScope(tenantId).orderQuery()
                .eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = platformPlanQueryService.findPlan(order.getPlanCode());
        Map<String, Object> data = platformOrderQueryService.orderRow(order);
        enrichTenantPaymentOrder(data, order, subscription, plan);
        return data;
    }

    /**
     * 扫描并关闭超过 mock 支付有效期的待支付订单，供定时任务和后续平台手动入口复用。
     */
    public Map<String, Object> closeExpiredPendingBillingOrders() {
        return closeExpiredPendingBillingOrders(LocalDateTime.now());
    }

    /**
     * 按指定时间关闭过期待支付订单；仅处理 pending 订单，避免已支付或失败订单被自动流程回退。
     */
    public Map<String, Object> closeExpiredPendingBillingOrders(LocalDateTime now) {
        LocalDateTime effectiveNow = now == null ? LocalDateTime.now() : now;
        OrderMapper orderMapper = requireOrderMapper();
        LocalDateTime expiredBefore = effectiveNow.minusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
        List<Order> orders = orderMapper.selectList(new QueryWrapper<Order>()
                .eq("status", "pending")
                .le("created_at", expiredBefore));
        if (orders == null) {
            orders = new ArrayList<>();
        }
        List<String> closedOrderNos = new ArrayList<>();
        for (Order order : orders) {
            if (!isExpiredPendingBillingOrder(order, effectiveNow)) {
                continue;
            }
            order.markClosed("支付超时自动关单");
            // 条件更新确保并发手动关单或支付回调已改状态时，不重复覆盖终态或写审计。
            int updated = orderMapper.update(order, new UpdateWrapper<Order>()
                    .eq("id", order.getId())
                    .eq("status", "pending"));
            if (updated > 0) {
                closedOrderNos.add(order.getOrderNo());
            }
        }
        if (!closedOrderNos.isEmpty()) {
            writePlatformAuditLog(null, "order.auto_closed",
                    "自动关闭过期待支付订单 " + closedOrderNos.size() + " 笔，订单=" + String.join(",", closedOrderNos));
        }
        return row(
                "checkedCount", orders.size(),
                "closedCount", closedOrderNos.size(),
                "paymentExpireMinutes", MOCK_PAYMENT_EXPIRE_MINUTES,
                "closedOrderNos", closedOrderNos
        );
    }

    /**
     * 模拟订单支付成功，更新订单状态并激活当前租户订阅，作为接入真实支付前的业务闭环。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> markTenantOrderPaid(Long tenantId, Long actorUserId, String orderNo, Map<String, Object> body) {
        OrderMapper orderMapper = requireOrderMapper();
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Order order = orderMapper.selectOne(tenantScope(tenantId).orderQuery()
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
            Map<String, Object> data = platformOrderQueryService.orderRow(order);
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
        Map<String, Object> data = platformOrderQueryService.orderRow(order);
        data.put("providerTradeNo", order.getProviderTradeNo());
        data.put("subscription", subscriptionRow(subscription));
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 模拟订单支付失败，更新订单失败状态并写入失败支付审计，作为异常订单处理的轻量闭环。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> markTenantOrderFailed(Long tenantId, Long actorUserId, String orderNo, Map<String, Object> body) {
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(tenantScope(tenantId).orderQuery()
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
            Map<String, Object> data = platformOrderQueryService.orderRow(order);
            data.put("handledResult", handledResult);
            return data;
        }
        order.markFailed(providerTradeNo, failureReason);
        orderMapper.updateById(order);
        writeTenantAuditLog(tenantId, actorUserId, "payment.failed",
                "订单 " + orderNo + " 支付失败，原因=" + failureReason);
        Map<String, Object> data = platformOrderQueryService.orderRow(order);
        data.put("handledResult", handledResult);
        return data;
    }

    /**
     * 为租户支付页补充支付有效期、mock 支付单和续费预览；这些字段不落库，真实状态仍以订单和订阅表为准。
     */
    private void enrichTenantPaymentOrder(Map<String, Object> data, Order order, Subscription subscription, Plan plan) {
        data.put("paymentExpiresAt", paymentExpiresAt(order));
        data.put("paymentMock", paymentMock(order));
        data.put("subscription", subscriptionRow(subscription));
        if ("renewal".equals(order.getOrderType())) {
            data.put("renewal", true);
            data.put("renewalPreview", renewalPreview(order, subscription, plan));
        }
    }

    /**
     * 支付成功后续费租户订阅，已有订阅按当前到期时间或当前时间延长 30 天，暂无订阅则创建新记录。
     */
    private Subscription activateSubscription(SubscriptionMapper subscriptionMapper, Long tenantId, String planCode) {
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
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
        Subscription subscription = subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery());
        if (subscription == null) {
            throw new IllegalStateException("已支付订单缺少订阅记录");
        }
        return subscription;
    }

    /**
     * 读取当前有效订阅，订单详情允许订阅为空以便排查历史订单。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery()
                .eq("status", "active"));
    }

    /**
     * 计算当前订阅剩余天数，免费版无到期时间时按一个完整试用周期估算差价。
     */
    private int remainingSubscriptionDays(Subscription subscription, Plan currentPlan) {
        if (subscription.getExpiresAt() == null) {
            return "free".equals(currentPlan.getCode()) ? 30 : 0;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return (int) Math.max(0, Math.min(30, days));
    }

    /**
     * 根据服务端套餐价格判断套餐变更方向，用于决定补款、降级或无变化策略。
     */
    private String planChangeType(Plan currentPlan, Plan targetPlan) {
        if (currentPlan.getCode().equals(targetPlan.getCode()) || currentPlan.getPriceCent() == targetPlan.getPriceCent()) {
            return "no_change";
        }
        return targetPlan.getPriceCent() > currentPlan.getPriceCent() ? "upgrade" : "downgrade";
    }

    /**
     * 计算升级应补金额，降级不自动退款，避免小范围人工运营阶段出现无审核退款。
     */
    private int planChangeDueAmountCent(Plan currentPlan, Plan targetPlan, int remainingDays, String changeType) {
        if (!"upgrade".equals(changeType)) {
            return 0;
        }
        if (remainingDays <= 0 || "free".equals(currentPlan.getCode())) {
            return targetPlan.getPriceCent();
        }
        int priceDiff = targetPlan.getPriceCent() - currentPlan.getPriceCent();
        return (int) Math.ceil(priceDiff * remainingDays / 30.0d);
    }

    /**
     * 返回套餐变更生效策略，升级需支付后立即生效，降级只做到期后生效提示。
     */
    private String planChangeEffectivePolicy(String changeType) {
        if ("upgrade".equals(changeType)) {
            return "immediate_after_payment";
        }
        if ("downgrade".equals(changeType)) {
            return "after_current_period";
        }
        return "unchanged";
    }

    /**
     * 生成平台可读的账务说明，帮助运营在人工沟通时解释金额来源。
     */
    private String planChangeBillingNote(String changeType) {
        if ("upgrade".equals(changeType)) {
            return "升级按当前订阅剩余天数补差价";
        }
        if ("downgrade".equals(changeType)) {
            return "降级不自动退款，如需退款必须走人工退款记录";
        }
        return "套餐未变化，无需补差价";
    }

    /**
     * 计算 mock 支付有效期，当前阶段只展示过期时间，自动关单由独立批处理负责。
     */
    private LocalDateTime paymentExpiresAt(Order order) {
        LocalDateTime createdAt = order.getCreatedAt() == null ? LocalDateTime.now() : order.getCreatedAt();
        return createdAt.plusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
    }

    /**
     * 构造支付页展示用的 mock 支付信息，不包含真实网关密钥、签名或 Token。
     */
    private Map<String, Object> paymentMock(Order order) {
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
    private Map<String, Object> renewalPreview(Order order, Subscription subscription, Plan plan) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime currentExpiresAt = subscription == null ? null : subscription.getExpiresAt();
        LocalDateTime baseTime = currentExpiresAt != null && currentExpiresAt.isAfter(now) ? currentExpiresAt : now;
        return row(
                "planCode", order.getPlanCode(),
                "planName", plan == null ? platformPlanQueryService.planName(order.getPlanCode()) : plan.getName(),
                "currentExpiresAt", currentExpiresAt,
                "renewDays", 30,
                "expectedExpiresAt", baseTime.plusDays(30),
                "billingNote", "支付完成后订阅将顺延 30 天"
        );
    }

    /**
     * 判断订单是否超过 mock 支付有效期，缺少创建时间的历史脏数据先跳过，避免误关单。
     */
    private boolean isExpiredPendingBillingOrder(Order order, LocalDateTime now) {
        if (order == null || !"pending".equals(order.getStatus()) || order.getCreatedAt() == null) {
            return false;
        }
        LocalDateTime expiresAt = order.getCreatedAt().plusMinutes(MOCK_PAYMENT_EXPIRE_MINUTES);
        return !expiresAt.isAfter(now);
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
                "expiryStatus", billingSubscriptionExpiryStatus(subscription),
                "remainingDays", billingSubscriptionRemainingDays(subscription)
        );
    }

    /**
     * 计算租户账单页订阅到期状态，保留给支付结果和续费详情返回当前套餐状态。
     */
    private String billingSubscriptionExpiryStatus(Subscription subscription) {
        Long remainingDays = billingSubscriptionRemainingDays(subscription);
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
     * 按日期粒度计算租户账单页订阅剩余天数，已过期统一归零。
     */
    private Long billingSubscriptionRemainingDays(Subscription subscription) {
        if (subscription == null || subscription.getExpiresAt() == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return Math.max(0L, days);
    }

    /**
     * 获取订单 Mapper，支付成功必须真实更新订单，避免只返回前端假状态。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
        }
        return orderMapper;
    }

    /**
     * 获取订阅 Mapper，订阅调整和支付开通必须真实落库。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return subscriptionMapper;
    }

    /**
     * 获取套餐 Mapper，平台套餐预览和手动调整必须基于真实套餐定义。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
    }

    /**
     * 获取租户 Mapper，平台手动调整订阅前必须确认租户真实存在。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 创建当前租户的查询工厂，账单读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 生成业务订单号，先保证本地唯一性，后续接入数据库唯一约束冲突重试。
     */
    private String nextOrderNo() {
        return "SO" + System.currentTimeMillis() + orderNoGenerator.incrementAndGet();
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
        }
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空参数写入账单核心表。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于支付失败原因默认处理。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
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
