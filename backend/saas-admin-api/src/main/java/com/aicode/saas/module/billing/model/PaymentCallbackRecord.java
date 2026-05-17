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
        this.createdAt = LocalDateTime.now();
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
    public LocalDateTime getCreatedAt() { return createdAt; }
}
