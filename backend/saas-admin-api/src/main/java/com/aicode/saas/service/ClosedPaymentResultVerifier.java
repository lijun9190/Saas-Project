package com.aicode.saas.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 默认关闭的支付结果验证器，真实支付渠道接入前阻止正式订单状态被外部结果修改。
 */
@Component
@ConditionalOnProperty(prefix = "saas.payment", name = "trusted-result-enabled",
        havingValue = "false", matchIfMissing = true)
public class ClosedPaymentResultVerifier implements PaymentResultVerifier {

    /**
     * 默认拒绝全部支付结果，避免未配置签名协议时误开放正式支付状态机。
     */
    @Override
    public boolean verify(TrustedPaymentResult result) {
        return false;
    }
}
