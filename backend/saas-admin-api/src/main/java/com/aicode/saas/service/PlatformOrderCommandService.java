package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.OrderHandlingRecordMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.OrderHandlingRecord;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台订单命令服务，负责异常订单处理、人工退款记录和退款审核等平台订单写操作。
 */
@Service
public class PlatformOrderCommandService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final RefundRecordMapper refundRecordMapper;
    private final OrderHandlingRecordMapper orderHandlingRecordMapper;
    private final PlatformOrderQueryService platformOrderQueryService;
    private final PlatformAuditWriter platformAuditWriter;

    /**
     * 注入平台订单写操作所需 Mapper 和查询服务，写操作完成后复用查询服务生成安全返回行。
     */
    @Autowired
    public PlatformOrderCommandService(ObjectProvider<OrderMapper> orderMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       ObjectProvider<RefundRecordMapper> refundRecordMapperProvider,
                                       ObjectProvider<OrderHandlingRecordMapper> orderHandlingRecordMapperProvider,
                                       PlatformOrderQueryService platformOrderQueryService) {
        this(orderMapperProvider, auditLogMapperProvider,
                refundRecordMapperProvider == null ? null : refundRecordMapperProvider.getIfAvailable(),
                orderHandlingRecordMapperProvider == null ? null : orderHandlingRecordMapperProvider.getIfAvailable(),
                platformOrderQueryService);
    }

    /**
     * 创建兼容旧控制台门面的命令服务，可显式传入旧门面字段中的可选退款和处理历史 Mapper。
     */
    public PlatformOrderCommandService(ObjectProvider<OrderMapper> orderMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                       RefundRecordMapper refundRecordMapper,
                                       OrderHandlingRecordMapper orderHandlingRecordMapper,
                                       PlatformOrderQueryService platformOrderQueryService) {
        this.orderMapperProvider = orderMapperProvider;
        this.refundRecordMapper = refundRecordMapper;
        this.orderHandlingRecordMapper = orderHandlingRecordMapper;
        this.platformOrderQueryService = platformOrderQueryService;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
    }

    /**
     * 平台标记失败订单为已处理或忽略，记录人工处理结果并写入平台审计日志。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updatePlatformOrderHandlingStatus(Long actorUserId, String orderNo, Map<String, Object> body) {
        String handlingStatus = normalizeOrderHandlingStatus(body.get("handlingStatus"));
        String handlingNote = stringValue(body.get("handlingNote"), "处理备注不能为空");
        OrderMapper orderMapper = requireOrderMapper();
        Order order = orderMapper.selectOne(new QueryWrapper<Order>().eq("order_no", orderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!"failed".equals(order.getStatus())) {
            throw new IllegalStateException("只有失败订单允许进入处理流程");
        }
        order.updateHandling(handlingStatus, handlingNote, actorUserId);
        orderMapper.updateById(order);
        insertOrderHandlingRecord(order, handlingStatus, handlingNote, actorUserId);
        writePlatformAuditLog(actorUserId, "order.handling_updated",
                "订单 " + orderNo + " 处理状态更新为 " + handlingStatus + "，备注=" + handlingNote);
        return platformOrderQueryService.orderRow(order);
    }

    /**
     * 平台记录人工退款结果，退款不直连支付渠道但必须结构化落库并写入平台审计。
     */
    public Map<String, Object> recordPlatformOrderRefund(Long actorUserId, String orderNo, Map<String, Object> body) {
        String normalizedOrderNo = stringValue(orderNo, "订单号不能为空");
        int refundAmountCent = positiveIntValue(body.get("refundAmountCent"), "退款金额不能为空", "退款金额必须大于 0");
        String refundStatus = normalizeRefundStatus(body.get("refundStatus"));
        String reason = stringValue(body.get("reason"), "退款原因不能为空");
        Order order = requireOrderMapper().selectOne(new QueryWrapper<Order>().eq("order_no", normalizedOrderNo));
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!"paid".equals(order.getStatus())) {
            throw new IllegalStateException("只有已支付订单允许记录退款");
        }
        if (refundAmountCent > order.getAmountCent()) {
            throw new IllegalArgumentException("退款金额不能超过订单金额");
        }
        RefundRecord record = new RefundRecord(null, order.getTenantId(), order.getOrderNo(),
                refundAmountCent, refundStatus, reason, actorUserId);
        requireRefundRecordMapper().insert(record);
        // 退款审计只记录业务必要信息，不写入支付平台流水号或其他凭证，避免运营日志泄露敏感信息。
        writePlatformAuditLog(actorUserId, "order.refund_recorded",
                "订单 " + order.getOrderNo() + " 记录退款，金额=" + refundAmountCent
                        + "，状态=" + refundStatus + "，原因=" + reason);
        return platformOrderQueryService.refundRecordRow(record);
    }

    /**
     * 平台审核退款记录，复用退款状态承载最小审核流转，并写入审计避免人工退款过程失去追踪。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reviewPlatformRefund(Long actorUserId, Long refundId, Map<String, Object> body) {
        if (refundId == null) {
            throw new IllegalArgumentException("退款记录编号不能为空");
        }
        String reviewStatus = normalizeRefundReviewStatus(body.get("reviewStatus"));
        String reviewNote = stringValue(body.get("reviewNote"), "审核说明不能为空");
        RefundRecordMapper mapper = requireRefundRecordMapper();
        RefundRecord record = mapper.selectById(refundId);
        if (record == null) {
            throw new IllegalArgumentException("退款记录不存在");
        }
        String updatedReason = refundReviewReason(record.getReason(), reviewNote);
        // 审核流转只更新退款状态和说明，不改订单金额或支付流水，避免人工审核影响资金对账口径。
        mapper.update(null, new UpdateWrapper<RefundRecord>()
                .eq("id", refundId)
                .set("refund_status", reviewStatus)
                .set("reason", updatedReason));
        writePlatformAuditLog(actorUserId, "order.refund_reviewed",
                "退款记录 " + refundId + " 审核为 " + reviewStatus
                        + "，订单=" + record.getOrderNo() + "，说明=" + reviewNote);
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "refundAmountCent", record.getRefundAmountCent(),
                "refundStatus", reviewStatus,
                "reason", updatedReason,
                "operatorUserId", record.getOperatorUserId(),
                "reviewerUserId", actorUserId,
                "createdAt", record.getCreatedAt()
        );
    }

    /**
     * 写入结构化订单处理历史；Mapper 不可用时保留订单主表和审计日志路径，兼容无数据库测试场景。
     */
    private void insertOrderHandlingRecord(Order order, String handlingStatus, String handlingNote, Long actorUserId) {
        if (orderHandlingRecordMapper == null) {
            return;
        }
        orderHandlingRecordMapper.insert(new OrderHandlingRecord(null, order.getTenantId(), order.getOrderNo(),
                handlingStatus, handlingNote, actorUserId));
    }

    /**
     * 获取订单 Mapper，平台订单写操作必须真实落库。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单数据服务不可用");
        }
        return orderMapper;
    }

    /**
     * 获取退款记录 Mapper，人工退款必须真实落库，不能只写入订单备注。
     */
    private RefundRecordMapper requireRefundRecordMapper() {
        if (refundRecordMapper == null) {
            throw new IllegalStateException("退款记录组件不可用");
        }
        return refundRecordMapper;
    }

    /**
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        platformAuditWriter.write(actorUserId, action, detail);
    }

    /**
     * 规范化异常订单处理状态，只允许平台记录已处理或忽略两种结果。
     */
    private String normalizeOrderHandlingStatus(Object value) {
        String handlingStatus = optionalString(value);
        if ("resolved".equals(handlingStatus) || "ignored".equals(handlingStatus)) {
            return handlingStatus;
        }
        throw new IllegalArgumentException("处理状态只能是 resolved 或 ignored");
    }

    /**
     * 规范化人工退款结果，记录渠道结果和平台审核流转状态，支撑小范围付费试用人工运营。
     */
    private String normalizeRefundStatus(Object value) {
        String refundStatus = optionalString(value);
        if ("succeeded".equals(refundStatus) || "failed".equals(refundStatus)
                || "approved".equals(refundStatus) || "rejected".equals(refundStatus)
                || "needs_info".equals(refundStatus)) {
            return refundStatus;
        }
        throw new IllegalArgumentException("退款状态只能是 succeeded、failed、approved、rejected 或 needs_info");
    }

    /**
     * 规范化平台退款审核状态，审核入口只允许写入三类人工决策状态。
     */
    private String normalizeRefundReviewStatus(Object value) {
        String reviewStatus = optionalString(value);
        if ("approved".equals(reviewStatus) || "rejected".equals(reviewStatus) || "needs_info".equals(reviewStatus)) {
            return reviewStatus;
        }
        throw new IllegalArgumentException("退款审核状态只能是 approved、rejected 或 needs_info");
    }

    /**
     * 合并原始退款原因和审核说明，避免最小闭环阶段新增字段，同时让订单详情能追踪最新审核结论。
     */
    private String refundReviewReason(String originalReason, String reviewNote) {
        String reason = originalReason == null ? "" : originalReason.trim();
        if (reason.isEmpty()) {
            return "审核说明：" + reviewNote;
        }
        return reason + "；审核说明：" + reviewNote;
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空订单号或空处理说明进入写操作。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于枚举参数判断。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取正整数参数，人工退款金额必须大于 0 才能进入退款记录。
     */
    private int positiveIntValue(Object value, String missingMessage, String invalidMessage) {
        int parsedValue = intValue(value, missingMessage);
        if (parsedValue <= 0) {
            throw new IllegalArgumentException(invalidMessage);
        }
        return parsedValue;
    }

    /**
     * 读取整数参数，兼容 JSON 数字和字符串数字，错误时返回清晰业务提示。
     */
    private int intValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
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
