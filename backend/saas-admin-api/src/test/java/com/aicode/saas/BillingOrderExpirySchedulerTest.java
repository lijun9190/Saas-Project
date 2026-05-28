package com.aicode.saas;

import com.aicode.saas.service.BillingOrderExpiryScheduler;
import com.aicode.saas.service.TenantBillingService;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 账单订单过期调度测试，验证定时任务只触发订单关单服务，不在调度层重复实现账务规则。
 */
class BillingOrderExpirySchedulerTest {

    /**
     * 验证账单订单过期调度器不再声明旧控制台巨型门面依赖，避免定时任务继续绕过计费领域服务边界。
     */
    @Test
    void shouldNotInjectLegacyConsoleQueryService() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/service/BillingOrderExpiryScheduler.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("SaasConsoleQueryService"));
    }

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
     * 验证调度层复用租户计费服务的关单能力，避免定时任务绕过统一审计和状态规则。
     */
    @Test
    void shouldDelegateExpiredPendingOrderCloseToTenantBillingService() {
        TenantBillingService tenantBillingService = mock(TenantBillingService.class);
        BillingOrderExpiryScheduler scheduler = new BillingOrderExpiryScheduler(tenantBillingService);

        scheduler.closeExpiredPendingOrders();

        verify(tenantBillingService).closeExpiredPendingBillingOrders();
    }
}
