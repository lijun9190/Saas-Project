package com.aicode.saas.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 账单订单过期调度器，定时触发 mock 支付阶段的过期待支付订单关单。
 */
@Service
public class BillingOrderExpiryScheduler {
    private final TenantBillingService tenantBillingService;

    /**
     * 注入租户计费服务，调度层只负责触发，不重复实现订单状态和审计规则。
     */
    public BillingOrderExpiryScheduler(TenantBillingService tenantBillingService) {
        this.tenantBillingService = tenantBillingService;
    }

    /**
     * 定时关闭过期待支付订单，默认启动后 2 分钟首次执行，之后每 30 分钟执行一次，可通过配置覆盖。
     */
    @Scheduled(
            initialDelayString = "${saas.billing.order-expiry-scheduler.initial-delay-ms:120000}",
            fixedDelayString = "${saas.billing.order-expiry-scheduler.fixed-delay-ms:1800000}"
    )
    public void closeExpiredPendingOrders() {
        tenantBillingService.closeExpiredPendingBillingOrders();
    }
}
