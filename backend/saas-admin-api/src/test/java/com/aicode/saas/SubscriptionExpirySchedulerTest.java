package com.aicode.saas;

import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.SubscriptionExpiryJobMonitor;
import com.aicode.saas.service.SubscriptionExpiryScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

/**
 * 订阅到期调度测试，验证 Spring 定时任务只负责触发现有降级服务。
 */
class SubscriptionExpirySchedulerTest {

    /**
     * 验证启动类开启 Spring Scheduling，确保 @Scheduled 调度方法能被容器识别。
     */
    @Test
    void shouldEnableSchedulingOnApplication() {
        assertTrue(SaasAdminApplication.class.isAnnotationPresent(EnableScheduling.class));
    }

    /**
     * 验证调度方法挂接 @Scheduled，并使用可配置周期和安全默认值。
     */
    @Test
    void shouldScheduleExpiredSubscriptionDowngradeWithConfigurableDelay() throws Exception {
        Method method = SubscriptionExpiryScheduler.class.getMethod("downgradeExpiredSubscriptions");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertTrue(scheduled != null);
        assertTrue(scheduled.initialDelayString().contains("saas.subscription.expiry-scheduler.initial-delay-ms"));
        assertTrue(scheduled.fixedDelayString().contains("saas.subscription.expiry-scheduler.fixed-delay-ms"));
    }

    /**
     * 验证定时任务复用套餐权益服务，不在调度层重复实现订阅降级业务逻辑。
     */
    @Test
    void shouldDelegateExpiredSubscriptionDowngradeToEntitlementService() {
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        SubscriptionExpiryJobMonitor jobMonitor = new SubscriptionExpiryJobMonitor();
        when(entitlementService.downgradeExpiredSubscriptionsWithSummary())
                .thenReturn(new PlanEntitlementService.SubscriptionDowngradeSummary(2, 2, 1, 0, 1));
        SubscriptionExpiryScheduler scheduler = new SubscriptionExpiryScheduler(entitlementService, jobMonitor);

        scheduler.downgradeExpiredSubscriptions();

        verify(entitlementService).downgradeExpiredSubscriptionsWithSummary();
        assertTrue("SUCCESS".equals(jobMonitor.getLastRun().getStatus()));
    }

    /**
     * 验证自动调度失败会进入观测快照，避免真实定时任务失败后只能依赖日志排查。
     */
    @Test
    void shouldRecordFailureSnapshotWhenScheduledDowngradeFails() {
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        SubscriptionExpiryJobMonitor jobMonitor = new SubscriptionExpiryJobMonitor();
        when(entitlementService.downgradeExpiredSubscriptionsWithSummary())
                .thenThrow(new IllegalStateException("database unavailable password=secret"));
        SubscriptionExpiryScheduler scheduler = new SubscriptionExpiryScheduler(entitlementService, jobMonitor);

        try {
            scheduler.downgradeExpiredSubscriptions();
        } catch (IllegalStateException ignored) {
            // 调度层记录失败快照后继续抛出异常，便于外层调度日志保留失败信号。
        }

        assertTrue("FAILED".equals(jobMonitor.getLastRun().getStatus()));
        assertTrue(!jobMonitor.getLastRun().getErrorSummary().contains("secret"));
    }
}
