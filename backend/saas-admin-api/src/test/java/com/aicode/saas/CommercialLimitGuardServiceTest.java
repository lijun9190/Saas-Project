package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
