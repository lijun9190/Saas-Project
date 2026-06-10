package com.aicode.saas.service;

/**
 * 支付结果验证器，真实渠道接入时负责校验签名、来源和渠道侧回调真实性。
 */
public interface PaymentResultVerifier {

    /**
     * 验证支付结果是否来自已启用的可信渠道，未接入真实渠道时必须返回 false。
     */
    boolean verify(TrustedPaymentResult result);
}
