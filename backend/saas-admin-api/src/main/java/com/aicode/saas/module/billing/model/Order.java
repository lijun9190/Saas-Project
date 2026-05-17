package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 套餐订单模型，保存购买套餐、支付渠道和支付状态。
 */
@TableName("billing_order")
public class Order {
    @TableId
    private Long id;
    private Long tenantId;
    private String orderNo;
    private String planCode;
    private String channel;
    private int amountCent;
    private String status;
    private String providerTradeNo;
    private String failureReason;
    private LocalDateTime createdAt;
    private LocalDateTime paidAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 billing_order 表时由框架填充字段。
     */
    public Order() {
    }

    /**
     * 创建待支付订单，金额来自服务端套餐配置，避免前端传价造成账务风险。
     */
    public Order(Long id, Long tenantId, String orderNo, String planCode, String channel, int amountCent) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderNo = orderNo;
        this.planCode = planCode;
        this.channel = channel;
        this.amountCent = amountCent;
        this.status = "pending";
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 标记订单支付成功，并记录支付平台流水号以便对账。
     */
    public void markPaid(String providerTradeNo) {
        this.status = "paid";
        this.providerTradeNo = providerTradeNo;
        this.failureReason = null;
        this.paidAt = LocalDateTime.now();
    }

    /**
     * 标记订单支付失败，并记录支付平台流水号和失败原因摘要以便运营排查。
     */
    public void markFailed(String providerTradeNo, String failureReason) {
        this.status = "failed";
        this.providerTradeNo = providerTradeNo;
        this.failureReason = failureReason;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getOrderNo() { return orderNo; }
    public String getPlanCode() { return planCode; }
    public String getChannel() { return channel; }
    public int getAmountCent() { return amountCent; }
    public String getStatus() { return status; }
    public String getProviderTradeNo() { return providerTradeNo; }
    public String getFailureReason() { return failureReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getPaidAt() { return paidAt; }
}
