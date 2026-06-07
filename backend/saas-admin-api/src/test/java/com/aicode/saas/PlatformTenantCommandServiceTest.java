package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantCommandService;
import com.aicode.saas.service.PlatformTenantDemoDataService;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.PlatformTenantQueryService;
import com.aicode.saas.service.TenantInitializationTemplateService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户命令服务测试，验证租户启停等写操作从控制台巨型服务中独立出来。
 */
class PlatformTenantCommandServiceTest {

    /**
     * 验证独立命令服务能更新租户状态、保留状态原因，并写入平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformTenantStatusAndWriteAuditLogFromDedicatedCommandService() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<TenantMapper> tenantMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(tenantMapperProvider.getIfAvailable()).thenReturn(tenantMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        Tenant tenant = new Tenant(88L, "真实企业");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        PlatformTenantCommandService service = commandService(tenantMapperProvider, auditLogMapperProvider);

        Map<String, Object> result = service.updatePlatformTenantStatus(2L, 88L, map(
                "status", "inactive",
                "statusReason", "客户长期欠费，暂停服务"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("真实企业", result.get("name"));
        assertEquals("inactive", result.get("status"));
        assertEquals("客户长期欠费，暂停服务", result.get("statusReason"));
        assertEquals("inactive", tenant.getStatus());
        assertEquals("客户长期欠费，暂停服务", tenant.getStatusReason());
        verify(tenantMapper).updateById(tenant);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("tenant.status_changed", auditLog.getAction());
        assertEquals("平台租户 88 状态更新为 inactive，原因=客户长期欠费，暂停服务", auditLog.getDetail());
    }

    /**
     * 验证平台演示租户创建也由租户命令服务承接，保持原有内存兜底响应结构。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateDemoPlatformTenantFromDedicatedCommandService() {
        ObjectProvider<TenantMapper> tenantMapperProvider = missingProvider();
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = missingProvider();
        java.util.List<Map<String, Object>> fallbackTenants = new java.util.ArrayList<>();
        PlatformTenantCommandService service = commandService(tenantMapperProvider, auditLogMapperProvider,
                fallbackTenants, new AtomicLong(2L));

        Map<String, Object> result = service.createPlatformTenant(" 新企业 ", "basic");

        assertEquals(3L, result.get("tenantId"));
        assertEquals("新企业", result.get("name"));
        assertEquals("basic", result.get("planCode"));
        assertEquals("基础版", result.get("planName"));
        assertEquals("active", result.get("status"));
        assertEquals("0/500", result.get("usage"));
        assertEquals(1, fallbackTenants.size());
        assertEquals(result, fallbackTenants.get(0));
    }

    /**
     * 验证 Spring 注入路径下查询服务和命令服务共享同一份演示租户兜底状态，避免创建后列表不可见。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldShareDemoTenantFallbackStateBetweenQueryAndCommandServices() {
        ObjectProvider<TenantMapper> tenantMapperProvider = missingProvider();
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = missingProvider();
        ObjectProvider<PlanMapper> planMapperProvider = missingProvider();
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = missingProvider();
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = missingProvider();
        ObjectProvider<CustomerMapper> customerMapperProvider = missingProvider();
        ObjectProvider<LeadMapper> leadMapperProvider = missingProvider();
        ObjectProvider<OrderMapper> orderMapperProvider = missingProvider();
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = missingProvider();
        PlatformTenantDemoDataService demoDataService = new PlatformTenantDemoDataService();
        PlatformTenantQueryService queryService = new PlatformTenantQueryService(planMapperProvider,
                tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider, orderMapperProvider,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider), demoDataService);
        PlatformTenantCommandService commandService = new PlatformTenantCommandService(tenantMapperProvider,
                auditLogMapperProvider, queryService, new PlatformPlanQueryService(planMapperProvider),
                demoDataService);

        Map<String, Object> created = commandService.createPlatformTenant("新企业", "basic");

        java.util.List<Map<String, Object>> tenants = queryService.platformTenants();
        assertEquals(3, tenants.size());
        assertEquals(created, tenants.get(2));
    }

    /**
     * 验证无真实初始化组件的 MockMvc 或演示环境中，平台创建租户仍保持原有成功语义。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipInitializationWhenInitializationComponentUnavailableForDemoTenant() {
        ObjectProvider<TenantMapper> tenantMapperProvider = missingProvider();
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = missingProvider();
        java.util.List<Map<String, Object>> fallbackTenants = new java.util.ArrayList<>();
        TenantInitializationTemplateService initializationTemplateService = mock(TenantInitializationTemplateService.class);
        when(initializationTemplateService.applyDefaultTemplate(3L, null, "平台新租户创建后自动初始化"))
                .thenThrow(new IllegalStateException("初始化状态组件不可用"));
        PlatformTenantCommandService service = commandService(tenantMapperProvider, auditLogMapperProvider,
                fallbackTenants, new AtomicLong(2L), provider(initializationTemplateService));

        Map<String, Object> result = service.createPlatformTenant("新企业", "basic");

        assertEquals(3L, result.get("tenantId"));
        assertEquals("skipped", result.get("initializationStatus"));
        assertEquals(1, fallbackTenants.size());
    }

    /**
     * 创建平台租户命令服务测试实例，复用独立查询服务生成原有响应结构。
     */
    private PlatformTenantCommandService commandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        return commandService(tenantMapperProvider, auditLogMapperProvider,
                new java.util.ArrayList<>(), new AtomicLong(2L));
    }

    /**
     * 创建可注入演示租户列表和编号生成器的命令服务测试实例。
     */
    private PlatformTenantCommandService commandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                       java.util.List<Map<String, Object>> fallbackTenants,
                                                       AtomicLong tenantIdGenerator) {
        ObjectProvider<PlanMapper> planMapperProvider = missingProvider();
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = missingProvider();
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = missingProvider();
        ObjectProvider<CustomerMapper> customerMapperProvider = missingProvider();
        ObjectProvider<LeadMapper> leadMapperProvider = missingProvider();
        ObjectProvider<OrderMapper> orderMapperProvider = missingProvider();
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = missingProvider();
        PlatformTenantQueryService queryService = new PlatformTenantQueryService(planMapperProvider,
                tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider, orderMapperProvider,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider), fallbackTenants);
        return new PlatformTenantCommandService(tenantMapperProvider, auditLogMapperProvider, queryService,
                new PlatformPlanQueryService(planMapperProvider), fallbackTenants, tenantIdGenerator);
    }

    /**
     * 创建带初始化服务 Provider 的命令服务测试实例。
     */
    private PlatformTenantCommandService commandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                       java.util.List<Map<String, Object>> fallbackTenants,
                                                       AtomicLong tenantIdGenerator,
                                                       ObjectProvider<TenantInitializationTemplateService> initializationProvider) {
        ObjectProvider<PlanMapper> planMapperProvider = missingProvider();
        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider = missingProvider();
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = missingProvider();
        ObjectProvider<CustomerMapper> customerMapperProvider = missingProvider();
        ObjectProvider<LeadMapper> leadMapperProvider = missingProvider();
        ObjectProvider<OrderMapper> orderMapperProvider = missingProvider();
        ObjectProvider<UserAccountMapper> userAccountMapperProvider = missingProvider();
        PlatformTenantQueryService queryService = new PlatformTenantQueryService(planMapperProvider,
                tenantMapperProvider, tenantMemberMapperProvider, subscriptionMapperProvider,
                customerMapperProvider, leadMapperProvider, auditLogMapperProvider, orderMapperProvider,
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider), fallbackTenants);
        return new PlatformTenantCommandService(tenantMapperProvider, auditLogMapperProvider, queryService,
                new PlatformPlanQueryService(planMapperProvider), fallbackTenants, tenantIdGenerator,
                initializationProvider);
    }

    /**
     * 构造测试用 Map，保持和控制台服务测试一致的请求体表达方式。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 构造返回空依赖的 Provider，用于无关 Mapper 的测试隔离。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    /**
     * 构造返回固定依赖的 Provider，用于可选初始化服务测试。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
