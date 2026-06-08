package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.service.CommercialEntitlementService;
import com.aicode.saas.service.CommercialEntitlementDeniedException;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 正式商用权益服务测试，验证套餐权益由平台维护并向租户只读展示。
 */
class CommercialEntitlementServiceTest {

    /**
     * 验证平台运营可为套餐维护功能、数量和用量权益，且每次变更都写入平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMaintainFeatureQuantityAndUsageEntitlementsByPlatform() {
        PlanMapper planMapper = mock(PlanMapper.class);
        PlanEntitlementMapper entitlementMapper = mock(PlanEntitlementMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版", 29900,
                100, 5000, true, true));
        when(entitlementMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        CommercialEntitlementService service = service(planMapper, entitlementMapper, auditLogMapper,
                rbacPermissionService);

        service.savePlanEntitlement(3L, "platform", "platform_admin", "professional", map(
                "entitlementCode", "automation.enabled",
                "entitlementName", "自动化",
                "entitlementType", "feature",
                "enabled", true,
                "allowOverage", false,
                "displayOrder", 10
        ));
        service.savePlanEntitlement(3L, "platform", "platform_admin", "professional", map(
                "entitlementCode", "member.limit",
                "entitlementName", "成员数",
                "entitlementType", "quantity",
                "enabled", true,
                "limitValue", 100,
                "unit", "人",
                "allowOverage", false,
                "displayOrder", 20
        ));
        service.savePlanEntitlement(3L, "platform", "platform_admin", "professional", map(
                "entitlementCode", "export.monthly",
                "entitlementName", "月导出次数",
                "entitlementType", "usage",
                "enabled", true,
                "limitValue", 200,
                "unit", "次/月",
                "allowOverage", true,
                "displayOrder", 30
        ));

        verify(rbacPermissionService, org.mockito.Mockito.times(3))
                .requirePermission("platform", "platform_admin", "platform.plan.manage");
        ArgumentCaptor<PlanEntitlementDefinition> entitlementCaptor =
                ArgumentCaptor.forClass(PlanEntitlementDefinition.class);
        verify(entitlementMapper, org.mockito.Mockito.times(3)).insert(entitlementCaptor.capture());
        List<PlanEntitlementDefinition> inserted = entitlementCaptor.getAllValues();
        assertEquals(Arrays.asList("feature", "quantity", "usage"),
                Arrays.asList(inserted.get(0).getEntitlementType(), inserted.get(1).getEntitlementType(),
                        inserted.get(2).getEntitlementType()));
        assertEquals("automation.enabled", inserted.get(0).getEntitlementCode());
        assertEquals(null, inserted.get(0).getLimitValue());
        assertFalse(inserted.get(0).isAllowOverage());
        assertEquals(100, inserted.get(1).getLimitValue());
        assertFalse(inserted.get(1).isAllowOverage());
        assertEquals(200, inserted.get(2).getLimitValue());
        assertTrue(inserted.get(2).isAllowOverage());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.times(3)).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .allMatch(log -> log.getTenantId() == null
                        && "commercial_entitlement.saved".equals(log.getAction())
                        && log.getDetail().contains("professional")));
    }

    /**
     * 验证租户侧只能读取权益摘要，不能提交任何套餐权益维护动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowTenantReadOnlyEntitlementSummaryAndRejectMutation() {
        PlanMapper planMapper = mock(PlanMapper.class);
        PlanEntitlementMapper entitlementMapper = mock(PlanEntitlementMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(entitlementMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PlanEntitlementDefinition(1L, "basic", "export.monthly", "月导出次数",
                        "usage", true, 20, "次/月", false, 10),
                new PlanEntitlementDefinition(2L, "basic", "automation.enabled", "自动化",
                        "feature", false, null, "开关", false, 20)
        ));
        CommercialEntitlementService service = service(planMapper, entitlementMapper, auditLogMapper,
                rbacPermissionService);

        List<Map<String, Object>> rows = service.tenantEntitlements(88L, "basic");

        assertEquals(2, rows.size());
        assertEquals("export.monthly", rows.get(0).get("entitlementCode"));
        assertEquals(20, rows.get(0).get("limitValue"));
        assertEquals(false, rows.get(1).get("enabled"));
        verify(entitlementMapper).selectList(any(QueryWrapper.class));
        verify(entitlementMapper, never()).insert(any(PlanEntitlementDefinition.class));
        verify(entitlementMapper, never()).updateById(any(PlanEntitlementDefinition.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.savePlanEntitlement(9L, "tenant", "owner", "basic", map(
                        "entitlementCode", "member.limit",
                        "entitlementName", "成员数",
                        "entitlementType", "quantity",
                        "limitValue", 999
                )));
        assertEquals("套餐权益只能由平台维护，租户只读", exception.getMessage());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 验证正式商用 CRM 功能权益编码稳定覆盖关键模块，前后端都依赖这些编码做体验过滤和后端拦截。
     */
    @Test
    void shouldReturnStableCrmFeatureEntitlementCatalog() {
        CommercialEntitlementService service = service(mock(PlanMapper.class), mock(PlanEntitlementMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        List<Map<String, Object>> catalog = service.crmFeatureCatalog();

        assertEquals(Arrays.asList(
                "automation.enabled",
                "files.enabled",
                "report.export",
                "data.import",
                "customer.success",
                "approval.enabled",
                "customer.pool",
                "security.ops"
        ), Arrays.asList(
                catalog.get(0).get("featureCode"),
                catalog.get(1).get("featureCode"),
                catalog.get(2).get("featureCode"),
                catalog.get(3).get("featureCode"),
                catalog.get(4).get("featureCode"),
                catalog.get(5).get("featureCode"),
                catalog.get(6).get("featureCode"),
                catalog.get(7).get("featureCode")
        ));
        assertEquals("自动化", catalog.get(0).get("moduleName"));
        assertEquals("安全运维", catalog.get(7).get("moduleName"));
        assertTrue(String.valueOf(catalog.get(2).get("upgradeSuggestion")).contains("升级套餐"));
    }

    /**
     * 验证租户当前订阅套餐会从正式权益表读取功能开关，关闭的权益返回稳定错误码和升级建议。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCheckCurrentTenantPlanFeatureEntitlementAndExposeUpgradeSuggestion() {
        PlanMapper planMapper = mock(PlanMapper.class);
        PlanEntitlementMapper entitlementMapper = mock(PlanEntitlementMapper.class);
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(9L, 88L, "basic", "manual"));
        when(entitlementMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PlanEntitlementDefinition(1L, "basic", "automation.enabled", "自动化",
                        "feature", true, null, "开关", false, 10),
                new PlanEntitlementDefinition(2L, "basic", "report.export", "报表导出",
                        "feature", false, null, "开关", false, 20)
        ));
        CommercialEntitlementService service = service(planMapper, entitlementMapper, mock(AuditLogMapper.class),
                mock(RbacPermissionService.class), subscriptionMapper);

        Map<String, Object> summary = service.tenantFeatureEntitlements(88L);

        assertEquals("basic", summary.get("planCode"));
        assertTrue(((List<String>) summary.get("enabledFeatureCodes")).contains("automation.enabled"));
        assertFalse(((List<String>) summary.get("enabledFeatureCodes")).contains("report.export"));
        assertNotNull(((Map<String, Object>) summary.get("features")).get("customer.success"));

        CommercialEntitlementDeniedException error = assertThrows(CommercialEntitlementDeniedException.class,
                () -> service.ensureTenantFeatureEnabled(88L, "report.export"));
        assertEquals("COMMERCIAL_FEATURE_DISABLED", error.getErrorCode());
        assertEquals("report.export", error.getFeatureCode());
        assertEquals("报表导出", error.getModuleName());
        assertEquals("报表导出未在当前套餐开通，请升级套餐后使用。", error.getMessage());
        assertTrue(error.getUpgradeSuggestion().contains("升级套餐"));
    }

    /**
     * 创建权益服务测试实例，统一注入可控 Mapper 和平台权限服务。
     */
    private CommercialEntitlementService service(PlanMapper planMapper,
                                                 PlanEntitlementMapper entitlementMapper,
                                                 AuditLogMapper auditLogMapper,
                                                 RbacPermissionService rbacPermissionService) {
        return new CommercialEntitlementService(provider(planMapper), provider(entitlementMapper),
                provider(auditLogMapper), rbacPermissionService);
    }

    /**
     * 创建带订阅 Mapper 的权益服务测试实例，用于验证租户当前套餐下的功能权益判断。
     */
    private CommercialEntitlementService service(PlanMapper planMapper,
                                                 PlanEntitlementMapper entitlementMapper,
                                                 AuditLogMapper auditLogMapper,
                                                 RbacPermissionService rbacPermissionService,
                                                 SubscriptionMapper subscriptionMapper) {
        return new CommercialEntitlementService(provider(planMapper), provider(entitlementMapper),
                provider(auditLogMapper), rbacPermissionService, provider(subscriptionMapper));
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(bean);
        return provider;
    }

    /**
     * 构造测试请求 Map，保持权益字段表达稳定。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
