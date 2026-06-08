package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.TenantProfileService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户资料服务测试，验证租户摘要、资料维护和状态守卫从旧控制台门面迁入独立领域服务。
 */
class TenantProfileServiceTest {

    /**
     * 验证当前租户摘要从真实租户、订阅、套餐和业务表聚合。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadCurrentTenantSummaryFromMappersWhenAvailable() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(tenantMapper.selectById(99L)).thenReturn(new Tenant(99L, "真实企业"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 99L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(18L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(7L);
        TenantProfileService service = new TenantProfileService(provider(tenantMapper), provider(planMapper),
                provider(tenantMemberMapper), provider(subscriptionMapper), provider(customerMapper),
                provider(leadMapper), missingProvider(), missingProvider());

        Map<String, Object> summary = service.currentTenant(99L);

        assertEquals(99L, summary.get("tenantId"));
        assertEquals("真实企业", summary.get("name"));
        assertEquals("基础版", summary.get("planName"));
        assertEquals(4L, summary.get("memberCount"));
        assertEquals(18L, summary.get("customerUsage"));
        assertEquals(500, summary.get("customerLimit"));
        assertEquals(7L, summary.get("leadCount"));
    }

    /**
     * 验证维护当前企业资料会真实更新 tenant 表，并写入租户审计日志。
     */
    @Test
    void shouldUpdateCurrentTenantProfileAndWriteAuditLog() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Tenant tenant = new Tenant(88L, "旧企业");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        TenantProfileService service = new TenantProfileService(provider(tenantMapper), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                provider(auditLogMapper), missingProvider());

        Map<String, Object> updatedTenant = service.updateCurrentTenantProfile(88L, 10L, map(
                "name", "新企业",
                "industry", "企业服务",
                "contactName", "王经理"
        ));

        assertEquals(88L, updatedTenant.get("tenantId"));
        assertEquals("新企业", updatedTenant.get("name"));
        assertEquals("企业服务", updatedTenant.get("industry"));
        verify(tenantMapper).updateById(tenant);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("tenant.profile_updated", auditLogCaptor.getValue().getAction());
        assertEquals("企业资料更新为名称=新企业，行业=企业服务，联系人=王经理",
                auditLogCaptor.getValue().getDetail());
    }

    /**
     * 验证租户订阅摘要按正式商用状态展示套餐、到期提醒、权益摘要和用量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCommercialSubscriptionSummaryForTenantSettings() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        LocalDateTime startedAt = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime endedAt = LocalDateTime.of(2027, 5, 31, 23, 59);
        LocalDateTime renewalReminderAt = LocalDateTime.of(2027, 5, 1, 9, 0);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(31L, 88L,
                "growth", "formal", startedAt, endedAt, false, renewalReminderAt, "正式订阅", "pilot_conversion"));
        when(planMapper.selectById("growth")).thenReturn(new Plan("growth", "增长版", "正式套餐",
                "active", "yearly", 199000, "fixed", 20, 30, 3000, 10000,
                true, true, 100, 10, "advanced"));
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(360L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(800L);
        TenantProfileService service = new TenantProfileService(provider(tenantMapper), provider(planMapper),
                provider(tenantMemberMapper), provider(subscriptionMapper), provider(customerMapper),
                provider(leadMapper), missingProvider(), missingProvider());

        Map<String, Object> summary = service.commercialSubscriptionSummary(88L);

        Map<String, Object> subscription = (Map<String, Object>) summary.get("subscription");
        assertEquals("growth", summary.get("planCode"));
        assertEquals("增长版", summary.get("planName"));
        assertEquals("formal", subscription.get("status"));
        assertEquals(endedAt, subscription.get("endedAt"));
        assertEquals(renewalReminderAt, subscription.get("renewalReminderAt"));
        List<Map<String, Object>> usageRows = (List<Map<String, Object>>) summary.get("usageRows");
        assertEquals("成员数", usageRows.get(0).get("label"));
        assertEquals(12L, usageRows.get(0).get("used"));
        assertEquals(30, usageRows.get(0).get("limit"));
        List<Map<String, Object>> entitlementSummary = (List<Map<String, Object>>) summary.get("entitlementSummary");
        assertEquals("允许导出", entitlementSummary.get(0).get("label"));
        assertEquals(true, entitlementSummary.get(0).get("enabled"));
        assertEquals(false, summary.get("onlinePaymentSupported"));
    }

    /**
     * 验证租户停用守卫会拒绝 inactive 企业继续访问租户后台。
     */
    @Test
    void shouldRejectInactiveTenant() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        Tenant tenant = new Tenant(88L, "停用企业");
        tenant.changeStatus("inactive");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        TenantProfileService service = new TenantProfileService(provider(tenantMapper), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.ensureTenantActive(88L));

        assertEquals("企业已停用，请联系平台运营", exception.getMessage());
    }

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

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
