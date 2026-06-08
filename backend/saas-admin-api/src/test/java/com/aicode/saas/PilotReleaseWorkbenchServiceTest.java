package com.aicode.saas;

import com.aicode.saas.service.PilotReleaseGateService;
import com.aicode.saas.service.PilotReleaseVersionService;
import com.aicode.saas.service.PilotReleaseWorkbenchService;
import com.aicode.saas.service.PlatformTenantDeliveryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点发布工作台服务测试，验证试点租户、发布门禁、当前版本和最近升级记录的聚合展示边界。
 */
class PilotReleaseWorkbenchServiceTest {

    /**
     * 验证工作台会合并交付队列、准入摘要和版本摘要，并按门禁状态与版本过滤。
     */
    @Test
    void shouldAggregatePilotReleaseWorkbenchRowsWithFilters() {
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        PilotReleaseGateService gateService = mock(PilotReleaseGateService.class);
        PilotReleaseVersionService versionService = mock(PilotReleaseVersionService.class);
        when(deliveryService.deliveryWorkbenchRows("platform", "platform_operator",
                null, null, null, null, 5L)).thenReturn(Arrays.asList(
                        map("tenantId", 88L, "tenantName", "真实企业A", "deliveryStatus", "trial",
                                "operatorUserId", 5L),
                        map("tenantId", 99L, "tenantName", "真实企业B", "deliveryStatus", "pending_training",
                                "operatorUserId", 5L)
                ));
        when(gateService.releaseReadinessSummary("platform", "platform_operator", 88L))
                .thenReturn(map("tenantId", 88L, "readinessStatus", "blocked",
                        "blockingItems", Collections.singletonList(map("item", "data_import")),
                        "warningItems", Collections.emptyList()));
        when(gateService.releaseReadinessSummary("platform", "platform_operator", 99L))
                .thenReturn(map("tenantId", 99L, "readinessStatus", "ready",
                        "blockingItems", Collections.emptyList(), "warningItems", Collections.emptyList()));
        when(versionService.tenantVersionSummary("platform", "platform_operator", 88L))
                .thenReturn(map("tenantId", 88L, "currentVersionNo", "1.2.0",
                        "recentUpgrades", Collections.singletonList(map("versionNo", "1.2.0"))));
        when(versionService.tenantVersionSummary("platform", "platform_operator", 99L))
                .thenReturn(map("tenantId", 99L, "currentVersionNo", "1.1.0",
                        "recentUpgrades", Collections.emptyList()));
        PilotReleaseWorkbenchService service = workbenchService(deliveryService, gateService, versionService);

        List<Map<String, Object>> rows = service.workbenchRows("platform", "platform_operator",
                "blocked", "1.2.0", 5L, "blocked");

        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertEquals(88L, row.get("tenantId"));
        assertEquals("真实企业A", row.get("tenantName"));
        assertEquals("blocked", row.get("readinessStatus"));
        assertEquals("blocked", row.get("pilotStatus"));
        assertEquals("1.2.0", row.get("currentVersionNo"));
        assertTrue(String.valueOf(row.get("blockingItems")).contains("data_import"));
        assertTrue(String.valueOf(row.get("recentUpgrades")).contains("1.2.0"));
        assertTrue(!String.valueOf(row).contains("customerName"));
        assertTrue(!String.valueOf(row).contains("contractNo"));
    }

    /**
     * 验证租户侧角色不能读取平台试点发布工作台，避免跨租户查看版本和准入状态。
     */
    @Test
    void shouldRejectTenantScopeBeforeLoadingWorkbenchRows() {
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        PilotReleaseWorkbenchService service = workbenchService(deliveryService,
                mock(PilotReleaseGateService.class), mock(PilotReleaseVersionService.class));

        assertThrows(AccessDeniedException.class,
                () -> service.workbenchRows("tenant", "tenant_admin", null, null, null, null));

        verify(deliveryService, never()).deliveryWorkbenchRows(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), anyLong());
    }

    /**
     * 创建试点发布工作台服务测试实例，注入可控依赖。
     */
    private PilotReleaseWorkbenchService workbenchService(PlatformTenantDeliveryService deliveryService,
                                                          PilotReleaseGateService gateService,
                                                          PilotReleaseVersionService versionService) {
        return new PilotReleaseWorkbenchService(provider(deliveryService), provider(gateService),
                provider(versionService));
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造测试用 Map，保持请求体表达简洁稳定。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
