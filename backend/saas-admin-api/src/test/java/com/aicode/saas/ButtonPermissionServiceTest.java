package com.aicode.saas;

import com.aicode.saas.service.ButtonPermissionService;
import com.aicode.saas.service.CommercialEntitlementService;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 按钮权限组合服务测试，验证 RBAC 动作权限会继续叠加正式商用功能权益。
 */
class ButtonPermissionServiceTest {

    /**
     * 验证商业权益关闭时只过滤对应按钮，不影响同一角色仍具备的其他 CRM 操作按钮。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterCommercialButtonsByTenantFeatureEntitlements() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        CommercialEntitlementService entitlementService = mock(CommercialEntitlementService.class);
        when(rbacPermissionService.currentPermissions("tenant", "owner")).thenReturn(map(
                "roleScope", "tenant",
                "roleCode", "owner",
                "permissions", Arrays.asList("crm.manage", "customer.export"),
                "buttonPermissions", map("crm", Arrays.asList(
                        "crm.customer.create",
                        "crm.customer.export",
                        "crm.import.upload",
                        "crm.approval.approve",
                        "crm.attachment.delete"
                ))
        ));
        Map<String, Object> commercialSummary = map(
                "enabledFeatureCodes", Arrays.asList("data.import", "files.enabled"),
                "features", map(
                        "report.export", map("enabled", false),
                        "data.import", map("enabled", true),
                        "files.enabled", map("enabled", true),
                        "approval.enabled", map("enabled", false)
                )
        );
        when(entitlementService.tenantFeatureEntitlements(88L)).thenReturn(commercialSummary);
        ButtonPermissionService service = new ButtonPermissionService(rbacPermissionService, entitlementService);

        Map<String, Object> summary = service.currentTenantPermissions(88L, "owner");

        List<String> crmButtons = (List<String>) ((Map<String, Object>) summary.get("buttonPermissions")).get("crm");
        assertTrue(crmButtons.contains("crm.customer.create"));
        assertTrue(crmButtons.contains("crm.import.upload"));
        assertTrue(crmButtons.contains("crm.attachment.delete"));
        assertFalse(crmButtons.contains("crm.customer.export"));
        assertFalse(crmButtons.contains("crm.approval.approve"));
        assertSame(commercialSummary, summary.get("commercialEntitlements"));
    }

    /**
     * 构造测试 Map，保持嵌套权限摘要表达简洁。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
