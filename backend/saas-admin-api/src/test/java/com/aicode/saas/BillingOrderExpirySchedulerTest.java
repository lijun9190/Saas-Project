package com.aicode.saas;

import com.aicode.saas.service.BillingOrderExpiryScheduler;
import com.aicode.saas.service.SaasConsoleQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 账单订单过期调度测试，验证定时任务只触发订单关单服务，不在调度层重复实现账务规则。
 */
class BillingOrderExpirySchedulerTest {

    /**
     * 验证过期待支付订单调度挂接 Spring Scheduling，并使用可配置周期和安全默认值。
     */
    @Test
    void shouldScheduleExpiredPendingOrderCloseWithConfigurableDelay() throws Exception {
        Method method = BillingOrderExpiryScheduler.class.getMethod("closeExpiredPendingOrders");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertTrue(scheduled != null);
        assertTrue(scheduled.initialDelayString().contains("saas.billing.order-expiry-scheduler.initial-delay-ms"));
        assertTrue(scheduled.fixedDelayString().contains("saas.billing.order-expiry-scheduler.fixed-delay-ms"));
    }

    /**
     * 验证调度层复用控制台查询服务的关单能力，避免定时任务绕过统一审计和状态规则。
     */
    @Test
    void shouldDelegateExpiredPendingOrderCloseToQueryService() {
        SaasConsoleQueryService queryService = mock(SaasConsoleQueryService.class);
        BillingOrderExpiryScheduler scheduler = new BillingOrderExpiryScheduler(queryService);

        scheduler.closeExpiredPendingOrders();

        verify(queryService).closeExpiredPendingBillingOrders();
    }
}
