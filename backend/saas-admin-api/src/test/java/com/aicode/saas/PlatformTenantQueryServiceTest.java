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

import java.time.LocalDateTime;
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

    /**
     * 验证平台租户详情能展示正式商用订阅状态，避免只按旧 active 状态读取导致正式订阅为空。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadCommercialSubscriptionStatusInTenantDetail() {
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
        LocalDateTime endedAt = LocalDateTime.of(2027, 5, 31, 23, 59);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(tenantMemberMapperProvider.getIfAvailable()).thenReturn(tenantMemberMapper);
        when(subscriptionMapperProvider.getIfAvailable()).thenReturn(subscriptionMapper);
        when(customerMapperProvider.getIfAvailable()).thenReturn(customerMapper);
        when(leadMapperProvider.getIfAvailable()).thenReturn(leadMapper);
        when(userAccountMapperProvider.getIfAvailable()).thenReturn(userAccountMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(orderMapperProvider.getIfAvailable()).thenReturn(orderMapper);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "正式企业"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(31L, 88L,
                "growth", "formal", LocalDateTime.of(2026, 6, 1, 0, 0), endedAt,
                false, LocalDateTime.of(2027, 5, 1, 9, 0), "正式订阅", "pilot_conversion"));
        when(planMapper.selectById("growth")).thenReturn(new Plan("growth", "增长版", 19900,
                30, 3000, true, true));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(360L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(800L);
        PlatformTenantQueryService service = new PlatformTenantQueryService(planMapperProvider, tenantMapperProvider,
                tenantMemberMapperProvider, subscriptionMapperProvider, customerMapperProvider, leadMapperProvider,
                auditLogMapperProvider, orderMapperProvider,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));

        Map<String, Object> detail = service.platformTenantDetail(88L);

        Map<String, Object> subscription = (Map<String, Object>) detail.get("subscription");
        assertEquals("growth", subscription.get("planCode"));
        assertEquals("增长版", subscription.get("planName"));
        assertEquals("formal", subscription.get("status"));
        assertEquals(endedAt, subscription.get("expiresAt"));
        assertEquals(360L, detail.get("customerUsage"));
        assertEquals(800L, detail.get("leadCount"));
    }
}
