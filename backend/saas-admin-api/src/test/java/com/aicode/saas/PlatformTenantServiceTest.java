package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.PlatformTenantCommandService;
import com.aicode.saas.service.PlatformTenantQueryService;
import com.aicode.saas.service.TenantInitializationTemplateService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户服务测试，验证新租户创建后会应用租户配置默认模板。
 */
class PlatformTenantServiceTest {

    /**
     * 验证平台创建新租户拿到租户 ID 后触发初始化模板，并把初始化状态带回响应。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyDefaultTemplateAfterPlatformTenantCreated() {
        ObjectProvider<TenantMapper> tenantMapperProvider = missingProvider();
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = missingProvider();
        ObjectProvider<PlanMapper> planMapperProvider = missingProvider();
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = missingProvider();
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = missingProvider();
        ObjectProvider<CustomerMapper> customerMapperProvider = missingProvider();
        ObjectProvider<LeadMapper> leadMapperProvider = missingProvider();
        ObjectProvider<OrderMapper> orderMapperProvider = missingProvider();
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = missingProvider();
        TenantInitializationTemplateService initializationTemplateService = mock(TenantInitializationTemplateService.class);
        when(initializationTemplateService.applyDefaultTemplate(3L, null, "平台新租户创建后自动初始化"))
                .thenReturn(map("status", "success", "createdCount", 12, "skippedCount", 0));
        PlatformTenantQueryService queryService = new PlatformTenantQueryService(planMapperProvider,
                tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider, orderMapperProvider,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider), new ArrayList<>());
        PlatformTenantCommandService commandService = new PlatformTenantCommandService(tenantMapperProvider,
                auditLogMapperProvider, queryService, new PlatformPlanQueryService(planMapperProvider),
                new ArrayList<>(), new AtomicLong(2L), provider(initializationTemplateService));

        Map<String, Object> tenant = commandService.createPlatformTenant("新企业", "basic");

        assertEquals(3L, tenant.get("tenantId"));
        assertEquals("success", tenant.get("initializationStatus"));
        assertEquals(12, tenant.get("initializationCreatedCount"));
        verify(initializationTemplateService).applyDefaultTemplate(3L, null, "平台新租户创建后自动初始化");
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
