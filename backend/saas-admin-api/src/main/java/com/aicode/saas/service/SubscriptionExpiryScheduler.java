package com.aicode.saas.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订阅到期自动调度任务，按配置周期触发现有套餐权益服务完成过期降级处理。
 */
@Component
public class SubscriptionExpiryScheduler {
    private final PlanEntitlementService entitlementService;
    private final SubscriptionExpiryJobMonitor jobMonitor;

    /**
     * 注入套餐权益服务和任务观测服务，调度层只负责任务触发、失败观测和复用现有降级逻辑。
     */
    public SubscriptionExpiryScheduler(PlanEntitlementService entitlementService,
                                       SubscriptionExpiryJobMonitor jobMonitor) {
        this.entitlementService = entitlementService;
        this.jobMonitor = jobMonitor;
    }

    /**
     * 定时处理已过期订阅，默认启动后 1 分钟首次执行，之后每小时执行一次，可通过配置覆盖。
     */
    @Scheduled(
            initialDelayString = "${saas.subscription.expiry-scheduler.initial-delay-ms:60000}",
            fixedDelayString = "${saas.subscription.expiry-scheduler.fixed-delay-ms:3600000}"
    )
    public void downgradeExpiredSubscriptions() {
        // 复用统一降级服务并记录最近一次运行快照，保证自动调度失败能被内测排查。
        jobMonitor.observeDowngradeRun(entitlementService::downgradeExpiredSubscriptionsWithSummary);
    }
}
