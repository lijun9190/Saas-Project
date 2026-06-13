package com.aicode.saas;

import com.aicode.saas.common.GlobalExceptionHandler;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.PlatformOrderCommandService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBillingService;
import com.aicode.saas.service.TrustedPaymentResult;
import com.aicode.saas.service.TrustedPaymentResultService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantContractService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantOpportunityCommandService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产级评审回归测试，锁定事务和异常兜底等跨模块稳定性要求。
 */
class ProductionReviewRegressionTest {

    /**
     * 验证账务、授权和退款等多表写方法声明事务，避免部分写入成功后状态不一致。
     */
    @Test
    void shouldMarkCoreMultiTableWritesTransactional() throws Exception {
        List<Method> methods = Arrays.asList(
                TrustedPaymentResultService.class.getMethod("process", TrustedPaymentResult.class),
                TenantBillingService.class.getMethod("manualAdjustTenantSubscription", Long.class, Long.class, java.util.Map.class),
                TenantBillingService.class.getMethod("createPlatformTenantUpgradeOrder", Long.class, Long.class, java.util.Map.class),
                RbacPermissionService.class.getMethod("updateRolePermissions", Long.class, String.class, String.class, List.class),
                PlanEntitlementService.class.getMethod("downgradeExpiredSubscriptionsWithSummary"),
                PlatformOrderCommandService.class.getMethod("updatePlatformOrderHandlingStatus", Long.class, String.class, java.util.Map.class),
                PlatformOrderCommandService.class.getMethod("reviewPlatformRefund", Long.class, Long.class, java.util.Map.class)
                ,
                TenantApprovalService.class.getMethod("approve", Long.class, Long.class, String.class, Long.class, String.class),
                TenantApprovalService.class.getMethod("reject", Long.class, Long.class, String.class, Long.class, String.class),
                TenantApprovalService.class.getMethod("withdraw", Long.class, Long.class, Long.class, String.class),
                TenantCustomerCommandService.class.getMethod("updateTenantCustomer", Long.class, Long.class, Long.class, java.util.Map.class),
                TenantCustomerCommandService.class.getMethod("transferTenantCustomer", Long.class, Long.class, String.class, Long.class, java.util.Map.class),
                TenantCustomerCommandService.class.getMethod("claimUnassignedTenantCustomer", Long.class, Long.class, Long.class),
                TenantOpportunityCommandService.class.getMethod("createTenantOpportunity", Long.class, Long.class, String.class, java.util.Map.class),
                TenantOpportunityCommandService.class.getMethod("updateTenantOpportunityStage", Long.class, Long.class, String.class, Long.class, java.util.Map.class),
                TenantOpportunityCommandService.class.getMethod("updateTenantOpportunity", Long.class, Long.class, String.class, Long.class, java.util.Map.class),
                TenantContractService.class.getMethod("createContractFromOpportunity", Long.class, Long.class, String.class, Long.class, java.util.Map.class),
                TenantContractService.class.getMethod("createContractVersion", Long.class, Long.class, String.class, Long.class, java.util.Map.class),
                TenantContractService.class.getMethod("updateContractStatus", Long.class, Long.class, String.class, Long.class, java.util.Map.class)
        );

        for (Method method : methods) {
            Transactional transactional = method.getAnnotation(Transactional.class);
            assertTrue(transactional != null, method.getName() + " 必须声明事务");
            assertTrue(Arrays.asList(transactional.rollbackFor()).contains(Exception.class),
                    method.getName() + " 必须对 Exception 回滚");
        }
    }

    /**
     * 验证全局异常处理器有 Exception 兜底，避免未预期异常返回非统一结构。
     */
    @Test
    void shouldHandleUnexpectedExceptionsWithFallbackJsonResponse() {
        boolean hasFallback = Arrays.stream(GlobalExceptionHandler.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(ExceptionHandler.class))
                .map(method -> method.getAnnotation(ExceptionHandler.class))
                .anyMatch(annotation -> Arrays.asList(annotation.value()).contains(Exception.class));

        assertTrue(hasFallback, "GlobalExceptionHandler 必须声明 Exception 兜底处理");
    }
}
