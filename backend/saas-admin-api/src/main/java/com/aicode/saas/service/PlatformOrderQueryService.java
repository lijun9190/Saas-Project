package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PaymentCallbackRecordMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.PaymentCallbackRecord;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 平台订单查询服务，负责订单列表、订单详情和支付退款轨迹等平台订单读模型。
 */
@Service
public class PlatformOrderQueryService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PaymentCallbackRecordMapper paymentCallbackRecordMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final OrderHandlingRecordMapper orderHandlingRecordMapper;
    private final ConsoleDisplayNameResolver displayNameResolver;
    private RuntimeModeGuard runtimeModeGuard = new RuntimeModeGuard(RuntimeModeGuard.REAL);

    /**
     * 注入平台订单查询所需 Mapper，详情轨迹 Mapper 可缺省以兼容无数据库或旧测试场景。
     */
    @Autowired
    public PlatformOrderQueryService(ObjectProvider<OrderMapper> orderMapperProvider,
                                     ObjectProvider<PlanMapper> planMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                     ObjectProvider<PaymentCallbackRecordMapper> paymentCallbackRecordMapperProvider,
                                     ObjectProvider<RefundRecordMapper> refundRecordMapperProvider,
                                     ObjectProvider<OrderHandlingRecordMapper> orderHandlingRecordMapperProvider,
                                     ConsoleDisplayNameResolver displayNameResolver) {
        this(orderMapperProvider, planMapperProvider, auditLogMapperProvider,
                paymentCallbackRecordMapperProvider == null ? null : paymentCallbackRecordMapperProvider.getIfAvailable(),
                refundRecordMapperProvider == null ? null : refundRecordMapperProvider.getIfAvailable(),
                orderHandlingRecordMapperProvider == null ? null : orderHandlingRecordMapperProvider.getIfAvailable(),
                displayNameResolver);
    }

    /**
     * 创建兼容旧控制台门面的查询服务，可显式传入旧门面字段中的可选轨迹 Mapper。
     */
    public PlatformOrderQueryService(ObjectProvider<OrderMapper> orderMapperProvider,
                                     ObjectProvider<PlanMapper> planMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                     PaymentCallbackRecordMapper paymentCallbackRecordMapper,
                                     RefundRecordMapper refundRecordMapper,
                                     OrderHandlingRecordMapper orderHandlingRecordMapper,
                                     ConsoleDisplayNameResolver displayNameResolver) {
        this.orderMapperProvider = orderMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.paymentCallbackRecordMapper = paymentCallbackRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.orderHandlingRecordMapper = orderHandlingRecordMapper;
        this.displayNameResolver = displayNameResolver;
    }

    /**
     * 注入统一运行模式守卫，固定订单只允许显式演示模式使用。
     */
    @Autowired
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 查询平台订单列表，展示支付和订阅运营状态。
     */
    public List<Map<String, Object>> platformOrders() {
        return platformOrders(null, null);
    }

    /**
     * 查询平台订单列表，支持按交易状态和处理状态筛选，便于运营聚焦异常订单。
     */
    public List<Map<String, Object>> platformOrders(String status, String handlingStatus) {
        String normalizedStatus = optionalString(status);
        String normalizedHandlingStatus = optionalString(handlingStatus);
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            requireRealDependency(orderMapper, "订单数据服务不可用");
            return demoPlatformOrders(normalizedStatus, normalizedHandlingStatus);
        }
        QueryWrapper<Order> query = new QueryWrapper<Order>().orderByDesc("created_at");
        if (normalizedStatus != null) {
            query.eq("status", normalizedStatus);
        }
        if (normalizedHandlingStatus != null) {
            query.eq("handling_status", normalizedHandlingStatus);
        }
        List<Order> persistedOrders = orderMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (persistedOrders == null) {
            return rows;
        }
        for (Order order : persistedOrders) {
            rows.add(orderRow(order));
        }
        return filterPlatformOrders(rows, normalizedStatus, normalizedHandlingStatus);
    }

    /**
     * 返回平台统计使用的订单兜底数据，非 demo 模式一律返回空集合。
     */
    public List<Map<String, Object>> fallbackPlatformOrders() {
        if (!runtimeModeGuard.isDemoMode()) {
            return new ArrayList<>();
        }
        return demoPlatformOrders(null, null);
    }

    /**
     * 将真实订单记录转换为平台运营列表字段，并补齐租户名称和套餐名称方便人工核对。
     */
    public Map<String, Object> orderRow(Order order) {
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
     * 查询平台订单详情，聚合订单主信息、支付回调轨迹和退款记录，支撑异常订单排查和人工处理。
     */
    public Map<String, Object> platformOrderDetail(String orderNo) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(new QueryWrapper<Order>().eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        Map<String, Object> detail = orderRow(order);
        detail.put("paymentCallbacks", paymentCallbackRows(normalizedOrderNo));
        detail.put("handlingTimeline", orderHandlingTimeline(normalizedOrderNo));
        detail.put("refundRecords", refundRecordRows(normalizedOrderNo));
        return detail;
    }

    /**
     * 查询平台订单详情并写入查看审计，审计详情只记录操作者和订单号，避免支付流水、失败原因等敏感排障字段进入审计摘要。
     */
    public Map<String, Object> platformOrderDetail(Long actorUserId, String orderNo) {
        Map<String, Object> detail = platformOrderDetail(orderNo);
        String normalizedOrderNo = String.valueOf(detail.get("orderNo"));
        writePlatformAuditLog(actorUserId, "order.detail_viewed", "平台查看订单 " + normalizedOrderNo + " 详情");
        return detail;
    }

    /**
     * 将退款记录转换为平台详情字段，不返回支付渠道凭证或第三方退款流水。
     */
    public Map<String, Object> refundRecordRow(RefundRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "refundAmountCent", record.getRefundAmountCent(),
                "refundStatus", record.getRefundStatus(),
                "reason", record.getReason(),
                "operatorUserId", record.getOperatorUserId(),
                "actor", displayNameResolver.nullableActorName(record.getOperatorUserId()),
                "createdAt", record.getCreatedAt()
        );
    }

    /**
     * 返回平台订单演示兜底数据，供订单列表和概览统计在无真实订单表时保持一致口径。
     */
    private List<Map<String, Object>> demoPlatformOrders(String status, String handlingStatus) {
        requireDemoFallbackAllowed("真实运行模式禁止返回演示订单");
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("orderNo", "SO-DEMO-001", "tenantName", "星河科技", "planName", "基础版",
                "status", "pending", "handlingStatus", "pending", "handlingNote", null));
        rows.add(row("orderNo", "SO-DEMO-002", "tenantName", "北辰咨询", "planName", "专业版",
                "status", "paid", "handlingStatus", "pending", "handlingNote", null));
        return filterPlatformOrders(rows, status, handlingStatus);
    }

    /**
     * 真实模式校验订单 Mapper，依赖缺失时明确失败而不是伪造业务订单。
     */
    private void requireRealDependency(Object dependency, String message) {
        runtimeModeGuard.requireDependency(dependency, message);
    }

    /**
     * 仅允许显式 demo 模式生成固定订单。
     */
    private void requireDemoFallbackAllowed(String message) {
        runtimeModeGuard.requireDemoFallbackAllowed(message);
    }

    /**
     * 统一过滤平台订单列表，保证真实查询和演示兜底路径拥有一致的筛选语义。
     */
    private List<Map<String, Object>> filterPlatformOrders(List<Map<String, Object>> rows,
                                                           String normalizedStatus,
                                                           String normalizedHandlingStatus) {
        if (normalizedStatus != null) {
            rows = rows.stream()
                    .filter(item -> normalizedStatus.equals(item.get("status")))
                    .collect(Collectors.toList());
        }
        if (normalizedHandlingStatus != null) {
            rows = rows.stream()
                    .filter(item -> normalizedHandlingStatus.equals(item.get("handlingStatus")))
                    .collect(Collectors.toList());
        }
        return rows;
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
     * 查询异常订单人工处理时间线，复用平台审计日志避免在订单表中堆叠非结构化历史。
     */
    private List<Map<String, Object>> orderHandlingTimeline(String orderNo) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (orderHandlingRecordMapper != null) {
            List<OrderHandlingRecord> records = orderHandlingRecordMapper.selectList(
                    new QueryWrapper<OrderHandlingRecord>()
                            .eq("order_no", orderNo)
                            .orderByDesc("created_at"));
            if (records != null) {
                for (OrderHandlingRecord record : records) {
                    rows.add(orderHandlingRecordRow(record));
                }
            }
            return rows;
        }
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return rows;
        }
        List<AuditLog> logs = auditLogMapper.selectList(new QueryWrapper<AuditLog>()
                .eq("action", "order.handling_updated")
                .like("detail", orderNo)
                .orderByDesc("created_at"));
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            rows.add(orderHandlingTimelineRow(log));
        }
        return rows;
    }

    /**
     * 将订单处理审计转换为详情时间线字段，前端只展示排障所需的处理人、动作和说明。
     */
    private Map<String, Object> orderHandlingTimelineRow(AuditLog log) {
        return row(
                "id", log.getId(),
                "actorUserId", log.getActorUserId(),
                "actor", displayNameResolver.nullableActorName(log.getActorUserId()),
                "action", log.getAction(),
                "detail", log.getDetail(),
                "handlingStatus", null,
                "handlingNote", log.getDetail(),
                "createdAt", log.getCreatedAt()
        );
    }

    /**
     * 读取订单支付回调轨迹，回调表不可用时返回空列表，不影响订单主详情展示。
     */
    private List<Map<String, Object>> paymentCallbackRows(String orderNo) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (paymentCallbackRecordMapper == null) {
            return rows;
        }
        List<PaymentCallbackRecord> callbacks = paymentCallbackRecordMapper.selectList(
                new QueryWrapper<PaymentCallbackRecord>()
                        .eq("order_no", orderNo)
                        .orderByDesc("created_at"));
        if (callbacks == null) {
            return rows;
        }
        for (PaymentCallbackRecord callback : callbacks) {
            rows.add(paymentCallbackRow(callback));
        }
        return rows;
    }

    /**
     * 将支付回调记录转换为平台详情字段，只展示排障所需的交易元数据和处理结果。
     */
    private Map<String, Object> paymentCallbackRow(PaymentCallbackRecord callback) {
        return row(
                "id", callback.getId(),
                "tenantId", callback.getTenantId(),
                "orderNo", callback.getOrderNo(),
                "channel", callback.getChannel(),
                "callbackStatus", callback.getCallbackStatus(),
                "providerTradeNo", callback.getProviderTradeNo(),
                "failureReason", callback.getFailureReason(),
                "rawSource", callback.getRawSource(),
                "handledResult", callback.getHandledResult(),
                "callbackKey", callback.getCallbackKey(),
                "reconciliationStatus", callback.getReconciliationStatus()
        );
    }

    /**
     * 读取订单退款轨迹，退款表不可用时返回空列表，避免影响订单详情主信息和支付回调排查。
     */
    private List<Map<String, Object>> refundRecordRows(String orderNo) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (refundRecordMapper == null) {
            return rows;
        }
        List<RefundRecord> records = refundRecordMapper.selectList(new QueryWrapper<RefundRecord>()
                .eq("order_no", orderNo)
                .orderByDesc("created_at"));
        if (records == null) {
            return rows;
        }
        for (RefundRecord record : records) {
            rows.add(refundRecordRow(record));
        }
        return rows;
    }

    /**
     * 将结构化订单处理历史转换为前端详情时间线字段，保留处理结果、说明和操作人。
     */
    private Map<String, Object> orderHandlingRecordRow(OrderHandlingRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "handlingStatus", record.getHandlingStatus(),
                "handlingNote", record.getHandlingNote(),
                "operatorUserId", record.getOperatorUserId(),
                "actor", displayNameResolver.nullableActorName(record.getOperatorUserId()),
                "createdAt", record.getCreatedAt()
        );
    }

    /**
     * 查询套餐名称，真实套餐缺失时保留套餐编码方便平台发现历史订单脏数据。
     */
    private String planName(String planCode) {
        if (planCode == null) {
            return "未知套餐";
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return "套餐-" + planCode;
        }
        Plan plan = planMapper.selectById(planCode);
        return plan == null ? "套餐-" + planCode : plan.getName();
    }

    /**
     * 获取订单 Mapper，平台订单详情必须基于真实订单表查询。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单数据服务不可用");
        }
        return orderMapper;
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
     * 读取必填文本参数并做基础清洗，避免空订单号进入真实查询。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于筛选条件判断。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 构造保持插入顺序的展示行，便于导出或测试稳定读取字段。
     */
    private Map<String, Object> row(Object... keyValues) {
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
