package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.RefundRecordMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.RefundRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台退款操作服务，负责人工退款记录、退款审核流转和对应平台审计。
 */
@Service
public class PlatformRefundOperationService {
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RefundRecordMapper refundRecordMapper;

    /**
     * 注入订单、退款和审计组件，确保人工退款必须基于已支付订单并结构化落库。
     */
    @Autowired
    public PlatformRefundOperationService(ObjectProvider<OrderMapper> orderMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                          RefundRecordMapper refundRecordMapper) {
        this.orderMapperProvider = orderMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.refundRecordMapper = refundRecordMapper;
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
        return refundRecordRow(record);
    }

    /**
     * 平台审核退款记录，复用退款状态承载最小审核流转，并写入审计避免人工退款过程失去追踪。
     */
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
     * 获取订单 Mapper，人工退款必须先校验订单终态，避免绕过支付结果直接退款。
     */
    private OrderMapper requireOrderMapper() {
        OrderMapper orderMapper = orderMapperProvider.getIfAvailable();
        if (orderMapper == null) {
            throw new IllegalStateException("订单查询组件不可用");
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
     * 将退款记录转换为平台订单详情可复用字段。
     */
    private Map<String, Object> refundRecordRow(RefundRecord record) {
        return row(
                "id", record.getId(),
                "tenantId", record.getTenantId(),
                "orderNo", record.getOrderNo(),
                "refundAmountCent", record.getRefundAmountCent(),
                "refundStatus", record.getRefundStatus(),
                "reason", record.getReason(),
                "operatorUserId", record.getOperatorUserId(),
                "createdAt", record.getCreatedAt()
        );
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
     * 读取必填字符串并去除首尾空白，避免空内容进入人工退款原因或审核说明。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 解析必须大于零的整数，金额字段只接受正数避免产生无效退款记录。
     */
    private int positiveIntValue(Object value, String nullMessage, String invalidMessage) {
        if (value == null) {
            throw new IllegalArgumentException(nullMessage);
        }
        int number = intValue(value, invalidMessage);
        if (number <= 0) {
            throw new IllegalArgumentException(invalidMessage);
        }
        return number;
    }

    /**
     * 将常见数值类型解析为整数，格式错误时返回调用方指定的业务错误。
     */
    private int intValue(Object value, String message) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选字符串，空白内容视为缺失。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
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
