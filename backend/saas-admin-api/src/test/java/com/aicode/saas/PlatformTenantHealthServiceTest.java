package com.aicode.saas;

import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantHealthService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台租户健康度服务测试，验证健康度只输出非敏感运营指标。
 */
class PlatformTenantHealthServiceTest {

    /**
     * 验证平台健康度按登录和 CRM 用量识别风险，并排除租户名称、联系人等敏感字段。
     */
    @Test
    void shouldBuildTenantHealthRowsWithoutSensitiveFields() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Tenant(88L, "敏感企业名"),
                new Tenant(89L, "另一个企业")
        ));
        when(loginLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 4L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 3L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 4L);
        PlatformTenantHealthService service = new PlatformTenantHealthService(
                provider(tenantMapper), provider(loginLogMapper), provider(leadMapper), provider(customerMapper));

        List<Map<String, Object>> rows = service.tenantHealthRows();

        assertEquals(2, rows.size());
        assertEquals("high", rows.get(0).get("riskLevel"));
        assertEquals("low", rows.get(1).get("riskLevel"));
        assertFalse(rows.get(0).containsKey("name"));
        assertFalse(rows.get(0).containsKey("contactEmail"));
        assertFalse(rows.get(0).containsKey("contactPhone"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
