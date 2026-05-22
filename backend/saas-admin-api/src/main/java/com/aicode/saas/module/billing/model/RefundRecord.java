package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 订单退款记录模型，保存平台人工退款结果，支撑后续退款审核、对账和订单详情轨迹。
 */
@TableName("billing_refund_record")
public class RefundRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private String orderNo;
    private int refundAmountCent;
    private String refundStatus;
    private String reason;
    private Long operatorUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询退款记录表时由框架填充字段。
     */
    public RefundRecord() {
    }

    /**
     * 创建人工退款记录，租户、订单、金额和操作人均来自服务端已校验上下文。
     */
    public RefundRecord(Long id, Long tenantId, String orderNo, int refundAmountCent,
                        String refundStatus, String reason, Long operatorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderNo = orderNo;
        this.refundAmountCent = refundAmountCent;
        this.refundStatus = refundStatus;
        this.reason = reason;
        this.operatorUserId = operatorUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getOrderNo() { return orderNo; }
    public int getRefundAmountCent() { return refundAmountCent; }
    public String getRefundStatus() { return refundStatus; }
    public String getReason() { return reason; }
    public Long getOperatorUserId() { return operatorUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
