package com.aicode.saas.service;

/**
 * 可信支付结果命令，承载渠道验证和正式订单状态机所需的最小账务字段。
 */
public class TrustedPaymentResult {
    private final String orderNo;
    private final String channel;
    private final String providerTradeNo;
    private final int amountCent;
    private final String currency;
    private final String status;
    private final String source;
    private final String signature;
    private final String failureReason;

    /**
     * 创建待验证支付结果，调用方不得省略订单号、渠道流水、金额、币种和来源信息。
     */
    public TrustedPaymentResult(String orderNo, String channel, String providerTradeNo,
                                int amountCent, String currency, String status,
                                String source, String signature, String failureReason) {
        this.orderNo = orderNo;
        this.channel = channel;
        this.providerTradeNo = providerTradeNo;
        this.amountCent = amountCent;
        this.currency = currency;
        this.status = status;
        this.source = source;
        this.signature = signature;
        this.failureReason = failureReason;
    }

    public String getOrderNo() { return orderNo; }
    public String getChannel() { return channel; }
    public String getProviderTradeNo() { return providerTradeNo; }
    public int getAmountCent() { return amountCent; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public String getSource() { return source; }
    public String getSignature() { return signature; }
    public String getFailureReason() { return failureReason; }
}
