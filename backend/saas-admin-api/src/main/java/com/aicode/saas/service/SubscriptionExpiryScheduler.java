package com.aicode.saas.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订阅到期自动调度任务，按配置周期触发现有套餐权益服务完成过期降级处理。
 */
@Component
public class SubscriptionExpiryScheduler {
    private final PlanEntitlementService entitlementService;

    /**
     * 注入套餐权益服务，调度层只负责任务触发，不重复实现订阅降级业务逻辑。
     */
    public SubscriptionExpiryScheduler(PlanEntitlementService entitlementService) {
        this.entitlementService = entitlementService;
    }

    /**
     * 定时处理已过期订阅，默认启动后 1 分钟首次执行，之后每小时执行一次，可通过配置覆盖。
     */
    @Scheduled(
            initialDelayString = "${saas.subscription.expiry-scheduler.initial-delay-ms:60000}",
            fixedDelayString = "${saas.subscription.expiry-scheduler.fixed-delay-ms:3600000}"
    )
    public void downgradeExpiredSubscriptions() {
        // 复用统一降级服务，保证平台手动触发和定时任务具备同一套幂等语义。
        entitlementService.downgradeExpiredSubscriptionsWithSummary();
    }
}
