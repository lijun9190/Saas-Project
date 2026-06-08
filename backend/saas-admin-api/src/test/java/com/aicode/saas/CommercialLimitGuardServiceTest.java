package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.CommercialLimitExemptionMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.CommercialLimitExemption;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.service.CommercialLimitExceededException;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.CommercialUsageMeterService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 正式商用限额守卫测试，验证到期和暂停订阅只限制新增高消耗资源，不影响只读访问。
 */
class CommercialLimitGuardServiceTest {

    /**
     * 验证到期订阅会阻止新增高消耗资源，但只读访问仍可继续。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockHighConsumptionMutationWhenSubscriptionExpiredButAllowReadOnlyAction() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        Subscription expired = new Subscription(1L, 88L, "growth", "formal",
                LocalDateTime.now().minusDays(40), LocalDateTime.now().minusDays(1),
                false, LocalDateTime.now().minusDays(10), "已到期", "pilot_conversion");
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(expired);
        CommercialLimitGuardService service = new CommercialLimitGuardService(provider(subscriptionMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.assertHighConsumptionActionAllowed(88L, "customer.create"));

        assertEquals("订阅已到期，暂不能新增高消耗资源", error.getMessage());
        assertDoesNotThrow(() -> service.assertHighConsumptionActionAllowed(88L, "customer.view"));
    }

    /**
     * 验证暂停订阅只允许登录和只读访问，高消耗新增动作必须被拦截。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockHighConsumptionMutationWhenSubscriptionSuspendedWithReadablePolicy() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        Subscription suspended = new Subscription(2L, 88L, "growth", "suspended",
                LocalDateTime.now().minusDays(10), LocalDateTime.now().plusDays(20),
                false, LocalDateTime.now().plusDays(10), "暂停服务", "platform_manual");
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(suspended);
        CommercialLimitGuardService service = new CommercialLimitGuardService(provider(subscriptionMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.assertHighConsumptionActionAllowed(88L, "attachment.upload"));
        Map<String, Object> policy = service.subscriptionAccessPolicy(88L);

        assertEquals("订阅已暂停，仅允许登录和只读访问", error.getMessage());
        assertEquals("login_allowed_readonly", policy.get("accessPolicy"));
        assertEquals(true, policy.get("loginAllowed"));
        assertEquals(true, policy.get("readOnly"));
    }

    /**
     * 验证正常正式订阅允许新增高消耗资源，不触发到期或暂停限制。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowHighConsumptionMutationWhenSubscriptionFormalAndNotExpired() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        Subscription formal = new Subscription(3L, 88L, "growth", "formal",
                LocalDateTime.now().minusDays(10), LocalDateTime.now().plusDays(30),
                false, LocalDateTime.now().plusDays(20), "正式订阅", "pilot_conversion");
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(formal);
        CommercialLimitGuardService service = new CommercialLimitGuardService(provider(subscriptionMapper));

        assertDoesNotThrow(() -> service.assertHighConsumptionActionAllowed(88L, "customer.create"));
        assertDoesNotThrow(() -> service.assertHighConsumptionActionAllowed(88L, "attachment.upload"));
    }

    /**
     * 验证商业用量超限会返回结构化模块、当前用量、限制值和升级建议，便于前端展示明确处理方案。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnStructuredQuotaErrorWhenCommercialUsageLimitExceeded() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CommercialUsageMeterService usageMeterService = mock(CommercialUsageMeterService.class);
        CommercialLimitExemptionMapper exemptionMapper = mock(CommercialLimitExemptionMapper.class);
        Subscription formal = new Subscription(4L, 88L, "growth", "formal",
                LocalDateTime.now().minusDays(10), LocalDateTime.now().plusDays(30),
                false, LocalDateTime.now().plusDays(20), "正式订阅", "pilot_conversion");
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(formal);
        when(exemptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(usageMeterService.tenantUsageSummary(88L)).thenReturn(row("rows", Arrays.asList(
                row("entitlementCode", "customer.limit", "entitlementName", "客户数",
                        "limitValue", 100L, "usedValue", 100L, "allowOverage", false, "unit", "个")
        )));
        CommercialLimitGuardService service = new CommercialLimitGuardService(provider(subscriptionMapper),
                provider(usageMeterService), provider(exemptionMapper), missingProvider(), null);

        CommercialLimitExceededException exception = assertThrows(CommercialLimitExceededException.class,
                () -> service.assertQuotaAvailable(88L, "customer.create", 1L));
        Map<String, Object> data = exception.toResponseData();

        assertEquals("客户数已达套餐限制（当前 100，限制 100），请升级套餐或联系平台临时扩容。", exception.getMessage());
        assertEquals("COMMERCIAL_LIMIT_EXCEEDED", data.get("errorCode"));
        assertEquals("customer.create", data.get("actionCode"));
        assertEquals("customer.limit", data.get("entitlementCode"));
        assertEquals("客户数", data.get("moduleName"));
        assertEquals(100L, data.get("currentUsage"));
        assertEquals(100L, data.get("limitValue"));
        assertEquals(1L, data.get("requestedDelta"));
        assertEquals("请升级套餐或联系平台设置短期豁免后再新增客户。", data.get("upgradeSuggestion"));
    }

    /**
     * 验证平台管理员可设置短期限额豁免，并记录原因、有效期和平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateShortTermLimitExemptionWithReasonValidUntilAndAudit() {
        CommercialLimitExemptionMapper exemptionMapper = mock(CommercialLimitExemptionMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        CommercialLimitGuardService service = new CommercialLimitGuardService(missingProvider(), missingProvider(),
                provider(exemptionMapper), provider(auditLogMapper), rbacPermissionService);
        LocalDateTime validUntil = LocalDateTime.now().plusDays(7);

        Map<String, Object> row = service.createLimitExemption(7L, "platform", "platform_admin", row(
                "tenantId", 88L,
                "actionCode", "customer.create",
                "reason", "年度合同升级流程中，临时允许新增客户",
                "validUntil", validUntil.toString()
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("customer.create", row.get("actionCode"));
        assertEquals("customer.limit", row.get("entitlementCode"));
        assertEquals("年度合同升级流程中，临时允许新增客户", row.get("reason"));
        assertEquals(validUntil, row.get("validUntil"));
        verify(rbacPermissionService).requirePermission("platform", "platform_admin", "platform.tenant.manage");
        ArgumentCaptor<CommercialLimitExemption> exemptionCaptor =
                ArgumentCaptor.forClass(CommercialLimitExemption.class);
        verify(exemptionMapper).insert(exemptionCaptor.capture());
        assertEquals(88L, exemptionCaptor.getValue().getTenantId());
        assertEquals("customer.create", exemptionCaptor.getValue().getActionCode());
        assertEquals("customer.limit", exemptionCaptor.getValue().getEntitlementCode());
        assertEquals("年度合同升级流程中，临时允许新增客户", exemptionCaptor.getValue().getReason());
        assertEquals(validUntil, exemptionCaptor.getValue().getValidUntil());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("commercial_limit_exemption.created", auditCaptor.getValue().getAction());
        assertEquals("commercial_limit_exemption", auditCaptor.getValue().getObjectType());
        assertEquals("high", auditCaptor.getValue().getRiskLevel());
    }

    /**
     * 验证有效豁免只放行对应租户和动作的新增超限，不改变用量读取口径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowOverLimitActionWhenActiveExemptionExists() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CommercialUsageMeterService usageMeterService = mock(CommercialUsageMeterService.class);
        CommercialLimitExemptionMapper exemptionMapper = mock(CommercialLimitExemptionMapper.class);
        Subscription formal = new Subscription(5L, 88L, "growth", "formal",
                LocalDateTime.now().minusDays(10), LocalDateTime.now().plusDays(30),
                false, LocalDateTime.now().plusDays(20), "正式订阅", "pilot_conversion");
        CommercialLimitExemption exemption = new CommercialLimitExemption(null, 88L, "customer.create",
                "customer.limit", "客户数", "合同升级中临时放行", LocalDateTime.now().plusDays(3), 7L);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(formal);
        when(exemptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(exemption));
        when(usageMeterService.tenantUsageSummary(88L)).thenReturn(row("rows", Arrays.asList(
                row("entitlementCode", "customer.limit", "entitlementName", "客户数",
                        "limitValue", 100L, "usedValue", 100L, "allowOverage", false, "unit", "个")
        )));
        CommercialLimitGuardService service = new CommercialLimitGuardService(provider(subscriptionMapper),
                provider(usageMeterService), provider(exemptionMapper), missingProvider(), null);

        assertDoesNotThrow(() -> service.assertQuotaAvailable(88L, "customer.create", 1L));
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
