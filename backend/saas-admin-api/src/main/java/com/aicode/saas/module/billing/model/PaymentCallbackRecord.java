package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 支付回调记录模型，保存每次成功或失败回调的留痕结果，便于后续对账和异常订单排查。
 */
@TableName("billing_payment_callback")
public class PaymentCallbackRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private String orderNo;
    private String channel;
    private String callbackStatus;
    private String providerTradeNo;
    private String failureReason;
    private String rawSource;
    private String handledResult;
    private String callbackKey;
    private String reconciliationStatus;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询回调记录表时由框架填充字段。
     */
    public PaymentCallbackRecord() {
    }

    /**
     * 创建支付回调记录，统一留痕每次成功、失败、幂等忽略或终态拒绝的处理结果。
     */
    public PaymentCallbackRecord(Long id, Long tenantId, String orderNo, String channel,
                                 String callbackStatus, String providerTradeNo, String failureReason,
                                 String rawSource, String handledResult) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderNo = orderNo;
        this.channel = channel;
        this.callbackStatus = callbackStatus;
        this.providerTradeNo = providerTradeNo;
        this.failureReason = failureReason;
        this.rawSource = rawSource;
        this.handledResult = handledResult;
        this.callbackKey = buildCallbackKey(orderNo, callbackStatus, providerTradeNo);
        this.reconciliationStatus = reconciliationStatusForHandledResult(handledResult);
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 基于订单号、回调状态和支付流水生成稳定回调键，用于后续对账时识别同一支付事件。
     */
    private String buildCallbackKey(String orderNo, String callbackStatus, String providerTradeNo) {
        String tradeNo = providerTradeNo == null || providerTradeNo.trim().isEmpty() ? "NO_TRADE" : providerTradeNo.trim();
        return orderNo + "|" + callbackStatus + "|" + tradeNo;
    }

    /**
     * 根据服务端处理结果映射对账状态，保留正常匹配、重复回调和终态冲突的运营语义。
     */
    private String reconciliationStatusForHandledResult(String handledResult) {
        if ("idempotent_ignored".equals(handledResult)) {
            return "duplicate";
        }
        if ("rejected_paid_terminal".equals(handledResult)) {
            return "conflict";
        }
        if ("state_changed".equals(handledResult)) {
            return "matched";
        }
        return "pending";
    }

    /**
     * 完成可信回调处理并刷新对账状态，回调原始签名和载荷不进入数据库。
     */
    public void completeHandling(String handledResult) {
        this.handledResult = handledResult;
        this.reconciliationStatus = reconciliationStatusForHandledResult(handledResult);
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getOrderNo() { return orderNo; }
    public String getChannel() { return channel; }
    public String getCallbackStatus() { return callbackStatus; }
    public String getProviderTradeNo() { return providerTradeNo; }
    public String getFailureReason() { return failureReason; }
    public String getRawSource() { return rawSource; }
    public String getHandledResult() { return handledResult; }
    public String getCallbackKey() { return callbackKey; }
    public String getReconciliationStatus() { return reconciliationStatus; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
