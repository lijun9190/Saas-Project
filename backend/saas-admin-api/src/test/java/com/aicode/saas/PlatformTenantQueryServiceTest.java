package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.service.PlatformTenantQueryService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台租户查询服务测试，验证租户运营读模型从控制台巨型服务中独立出来。
 */
class PlatformTenantQueryServiceTest {

    /**
     * 验证独立服务能读取真实租户、订阅套餐和客户用量，生成平台租户列表读模型。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryPlatformTenantsWithSubscriptionAndUsageFromDedicatedService() {
        PlanMapper planMapper = mock(PlanMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        OrderMapper orderMapper = mock(OrderMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<CustomerMapper> customerMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<LeadMapper> leadMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<OrderMapper> orderMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "真实企业")));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        PlatformTenantQueryService service = new PlatformTenantQueryService(planMapperProvider, tenantMapperProvider,
                tenantMemberMapperProvider, subscriptionMapperProvider, customerMapperProvider, leadMapperProvider,
                auditLogMapperProvider, orderMapperProvider,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));

        List<Map<String, Object>> tenants = service.platformTenants();

        assertEquals(1, tenants.size());
        Map<String, Object> first = tenants.get(0);
        assertEquals(88L, first.get("tenantId"));
        assertEquals("真实企业", first.get("name"));
        assertEquals("basic", first.get("planCode"));
        assertEquals("基础版", first.get("planName"));
        assertEquals("active", first.get("status"));
        assertEquals("12/500", first.get("usage"));
    }
}
