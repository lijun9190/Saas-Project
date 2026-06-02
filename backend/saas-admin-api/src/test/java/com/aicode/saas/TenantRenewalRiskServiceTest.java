package com.aicode.saas;

import com.aicode.saas.service.TenantCustomerHealthService;
import com.aicode.saas.service.TenantRenewalRiskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 续约风险服务测试，验证风险识别入口复用客户健康度统一读模型。
 */
class TenantRenewalRiskServiceTest {

    /**
     * 验证续约风险服务透传租户、当前用户、角色和筛选条件，避免风险口径另起一套。
     */
    @Test
    void shouldReuseCustomerHealthRenewalRiskModel() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        Map<String, Object> filters = Collections.singletonMap("riskLevel", "high");
        when(healthService.renewalRisks(88L, 10L, "member", filters)).thenReturn(Collections.singletonList(
                Collections.singletonMap("riskLevel", "high")
        ));
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));

        List<Map<String, Object>> risks = service.renewalRisks(88L, 10L, "member", filters);

        assertEquals(1, risks.size());
        assertEquals("high", risks.get(0).get("riskLevel"));
        verify(healthService).renewalRisks(eq(88L), eq(10L), eq("member"), eq(filters));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
