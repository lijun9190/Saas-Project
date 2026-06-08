package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.service.CommercialPlanService;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 正式商用套餐服务测试，验证平台侧套餐维护、租户只读边界和审计写入。
 */
class CommercialPlanServiceTest {

    /**
     * 验证平台运营创建套餐时会写入正式商用字段，并记录不绑定租户的平台审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCommercialPlanByPlatformAndWriteAuditLog() {
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        CommercialPlanService service = new CommercialPlanService(provider(planMapper), provider(auditLogMapper),
                rbacPermissionService);

        Map<String, Object> row = service.createPlan(7L, "platform", "platform_admin", map(
                "code", "growth",
                "name", "增长版",
                "description", "适合正式商用客户的增长套餐",
                "status", "active",
                "billingCycle", "yearly",
                "priceCent", 199900,
                "priceMode", "fixed",
                "sortOrder", 30
        ));

        assertEquals("growth", row.get("code"));
        assertEquals("增长版", row.get("name"));
        assertEquals("适合正式商用客户的增长套餐", row.get("description"));
        assertEquals("active", row.get("status"));
        assertEquals("yearly", row.get("billingCycle"));
        assertEquals(199900, row.get("priceCent"));
        assertEquals("fixed", row.get("priceMode"));
        assertEquals(30, row.get("sortOrder"));
        verify(rbacPermissionService).requirePermission("platform", "platform_admin", "platform.plan.manage");

        ArgumentCaptor<Plan> planCaptor = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).insert(planCaptor.capture());
        Plan insertedPlan = planCaptor.getValue();
        assertEquals("growth", insertedPlan.getCode());
        assertEquals("增长版", insertedPlan.getName());
        assertEquals("适合正式商用客户的增长套餐", insertedPlan.getDescription());
        assertEquals("active", insertedPlan.getStatus());
        assertEquals("yearly", insertedPlan.getBillingCycle());
        assertEquals(199900, insertedPlan.getPriceCent());
        assertEquals("fixed", insertedPlan.getPriceMode());
        assertEquals(30, insertedPlan.getSortOrder());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog auditLog = auditCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(7L, auditLog.getActorUserId());
        assertEquals("commercial_plan.created", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("growth"));
        assertTrue(auditLog.getDetail().contains("yearly"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().contains("密码"));
    }

    /**
     * 验证平台运营编辑套餐时可维护正式商用字段、容量限额和启停状态，并写入平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateCommercialPlanDefinitionAndStatusByPlatform() {
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        Plan plan = new Plan("growth", "增长版", "旧说明", "active", "monthly",
                9900, "fixed", 10, 10, 1000, 2000, true, false, 20, 3, "basic");
        when(planMapper.selectById("growth")).thenReturn(plan);
        CommercialPlanService service = new CommercialPlanService(provider(planMapper), provider(auditLogMapper),
                rbacPermissionService);

        Map<String, Object> row = service.updatePlan(7L, "platform", "platform_admin", "growth", map(
                "name", "增长版 Pro",
                "description", "适合年度正式客户的增长套餐",
                "status", "inactive",
                "billingCycle", "yearly",
                "priceCent", 199900,
                "priceMode", "negotiated",
                "sortOrder", 40,
                "memberLimit", 80,
                "customerLimit", 8000,
                "leadLimit", 30000,
                "exportEnabled", true,
                "analyticsEnabled", true,
                "monthlyExportLimit", 300,
                "automationRuleLimit", 30,
                "reportLevel", "advanced"
        ));

        assertEquals("growth", row.get("code"));
        assertEquals("增长版 Pro", row.get("name"));
        assertEquals("适合年度正式客户的增长套餐", row.get("description"));
        assertEquals("inactive", row.get("status"));
        assertEquals("yearly", row.get("billingCycle"));
        assertEquals(199900, row.get("priceCent"));
        assertEquals("negotiated", row.get("priceMode"));
        assertEquals(40, row.get("sortOrder"));
        assertEquals(80, row.get("memberLimit"));
        assertEquals(8000, row.get("customerLimit"));
        assertEquals(30000, row.get("leadLimit"));
        assertEquals(true, row.get("exportEnabled"));
        assertEquals(true, row.get("analyticsEnabled"));
        assertEquals(300, row.get("monthlyExportLimit"));
        assertEquals(30, row.get("automationRuleLimit"));
        assertEquals("advanced", row.get("reportLevel"));
        verify(rbacPermissionService).requirePermission("platform", "platform_admin", "platform.plan.manage");

        ArgumentCaptor<Plan> planCaptor = ArgumentCaptor.forClass(Plan.class);
        verify(planMapper).updateById(planCaptor.capture());
        Plan updatedPlan = planCaptor.getValue();
        assertEquals("inactive", updatedPlan.getStatus());
        assertEquals(30000, updatedPlan.getLeadLimit());
        assertEquals(30, updatedPlan.getAutomationRuleLimit());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("commercial_plan.updated", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("growth"));
        assertFalse(auditCaptor.getValue().getDetail().contains("Token"));
    }

    /**
     * 验证租户身份不能维护平台套餐，且拒绝发生在触碰套餐表和审计表之前。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTenantScopeWhenCreatingCommercialPlan() {
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        CommercialPlanService service = new CommercialPlanService(provider(planMapper), provider(auditLogMapper),
                rbacPermissionService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.createPlan(8L, "tenant", "owner", map(
                        "code", "tenant_edit",
                        "name", "租户自改套餐",
                        "priceCent", 1
                )));

        assertEquals("套餐只能由平台维护，租户只读", exception.getMessage());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
        verify(planMapper, never()).insert(any(Plan.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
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
     * 构造测试请求 Map，保持用例聚焦套餐字段语义。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
