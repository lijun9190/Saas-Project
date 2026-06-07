package com.aicode.saas;

import com.aicode.saas.api.PlatformOpsHealthController;
import com.aicode.saas.common.ApiResponse;
import com.aicode.saas.security.LoginUser;
import com.aicode.saas.service.PlatformOpsCapacityService;
import com.aicode.saas.service.PlatformOpsEventService;
import com.aicode.saas.service.PlatformSecurityOpsSummaryService;
import com.aicode.saas.service.PlatformSystemHealthService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 平台运维只读 API 测试，验证安全运维入口只允许平台身份读取脱敏摘要。
 */
class PlatformOpsReadApiTest {

    /**
     * 验证平台用户可以读取健康摘要，控制器不向响应追加路径、连接串、密钥或异常堆栈。
     */
    @Test
    void shouldAllowPlatformUserToReadSanitizedHealthSummary() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        Map<String, Object> health = map(
                "overallLevel", "正常",
                "items", Collections.singletonList(map(
                        "module", "database",
                        "level", "正常",
                        "summary", "数据库连接正常",
                        "checkedAt", "2026-06-07T10:00:00",
                        "lastSeenAt", null,
                        "suggestedAction", "无需处理"
                ))
        );
        when(healthService.systemHealth(2L)).thenReturn(health);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService);

        ApiResponse<Map<String, Object>> response = controller.health(platformAuthentication());

        assertEquals(0, response.getCode());
        assertEquals(health, response.getData());
        String serialized = String.valueOf(response.getData()).toLowerCase();
        assertFalse(serialized.contains("jdbc:mysql"));
        assertFalse(serialized.contains("d:\\"));
        assertFalse(serialized.contains("password"));
        assertFalse(serialized.contains("token"));
        assertFalse(serialized.contains("exception"));
        verify(healthService).systemHealth(2L);
    }

    /**
     * 验证租户用户直接调用平台运维健康 API 会被拒绝，不能触发健康服务读取。
     */
    @Test
    void shouldRejectTenantUserBeforeReadingPlatformHealth() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> controller.health(tenantAuthentication()));

        assertEquals("当前角色无权访问平台安全运维健康摘要", exception.getMessage());
        verifyNoInteractions(healthService);
    }

    /**
     * 验证缺失认证上下文时直接拒绝访问，避免匿名调用绕过平台身份边界。
     */
    @Test
    void shouldRejectMissingAuthenticationBeforeReadingPlatformHealth() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> controller.health(null));

        assertEquals("当前角色无权访问平台安全运维健康摘要", exception.getMessage());
        verifyNoInteractions(healthService);
    }

    /**
     * 验证平台用户可以读取运维汇总，响应聚合健康、异常、容量和安全摘要且不追加敏感字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowPlatformUserToReadSanitizedOpsSummary() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        PlatformOpsEventService eventService = mock(PlatformOpsEventService.class);
        PlatformOpsCapacityService capacityService = mock(PlatformOpsCapacityService.class);
        PlatformSecurityOpsSummaryService securityService = mock(PlatformSecurityOpsSummaryService.class);
        Map<String, Object> health = map("overallLevel", "正常",
                "items", Collections.singletonList(map("module", "database", "level", "正常")));
        List<Map<String, Object>> events = Collections.singletonList(map(
                "tenantId", 88L,
                "module", "automation",
                "severity", "critical",
                "status", "pending",
                "eventCount", 2L,
                "latestAt", "2026-06-08T09:00:00"
        ));
        List<Map<String, Object>> capacity = Collections.singletonList(map(
                "tenantId", 88L,
                "capacityLevel", "attention",
                "attachmentStorageBytes", 1024L
        ));
        List<Map<String, Object>> security = Collections.singletonList(map(
                "module", "high_risk_login",
                "tenantId", 88L,
                "riskLevel", "high",
                "eventCount", 3L,
                "latestAt", "2026-06-08T09:10:00"
        ));
        when(securityService.securityOpsRows("platform", "platform_admin", null, null, null, null, null))
                .thenReturn(security);
        when(capacityService.capacityRows("platform", "platform_admin")).thenReturn(capacity);
        when(eventService.eventSummaryRows("platform", "platform_admin")).thenReturn(events);
        when(healthService.systemHealth(2L)).thenReturn(health);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService, eventService,
                capacityService, securityService);

        ApiResponse<Map<String, Object>> response = controller.summary(platformAuthentication());

        assertEquals(0, response.getCode());
        Map<String, Object> data = response.getData();
        assertEquals(health, data.get("health"));
        assertEquals(events, data.get("events"));
        assertEquals(capacity, data.get("capacity"));
        assertEquals(security, data.get("security"));
        assertEquals(4, data.size());
        String serialized = String.valueOf(data).toLowerCase();
        for (String forbidden : Arrays.asList("jdbc:mysql", "d:\\", "password", "token", "secret",
                "exception", "stacktrace", "storagekey", "13812345678", "sales@example.com")) {
            assertFalse(serialized.contains(forbidden));
        }
        verify(securityService).securityOpsRows("platform", "platform_admin", null, null, null, null, null);
        verify(capacityService).capacityRows("platform", "platform_admin");
        verify(eventService).eventSummaryRows("platform", "platform_admin");
        verify(healthService).systemHealth(2L);
    }

    /**
     * 验证租户用户不能读取平台运维汇总，控制器必须在触发任何服务前拒绝。
     */
    @Test
    void shouldRejectTenantUserBeforeReadingOpsSummary() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        PlatformOpsEventService eventService = mock(PlatformOpsEventService.class);
        PlatformOpsCapacityService capacityService = mock(PlatformOpsCapacityService.class);
        PlatformSecurityOpsSummaryService securityService = mock(PlatformSecurityOpsSummaryService.class);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService, eventService,
                capacityService, securityService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> controller.summary(tenantAuthentication()));

        assertEquals("当前角色无权访问平台运维汇总", exception.getMessage());
        verifyNoInteractions(healthService, eventService, capacityService, securityService);
    }

    /**
     * 验证平台用户可通过运维 API 处理异常事件，控制器只传递登录态和受控请求字段。
     */
    @Test
    void shouldAllowPlatformUserToHandleOpsEventStatus() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        PlatformOpsEventService eventService = mock(PlatformOpsEventService.class);
        Map<String, Object> result = map(
                "eventId", 701L,
                "status", "processing",
                "handledByUserId", 2L,
                "handlingRemark", "处理中"
        );
        when(eventService.handleEvent(2L, "platform", "platform_admin", 701L, "processing", "处理中"))
                .thenReturn(result);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService, eventService);

        ApiResponse<Map<String, Object>> response = controller.handleEventStatus(701L,
                map("status", "processing", "remark", "处理中"), platformAuthentication());

        assertEquals(0, response.getCode());
        assertEquals(result, response.getData());
        verify(eventService).handleEvent(2L, "platform", "platform_admin", 701L, "processing", "处理中");
        verifyNoInteractions(healthService);
    }

    /**
     * 验证租户用户不能通过平台运维 API 处理异常事件，控制器在服务调用前拒绝。
     */
    @Test
    void shouldRejectTenantUserBeforeHandlingOpsEventStatus() {
        PlatformSystemHealthService healthService = mock(PlatformSystemHealthService.class);
        PlatformOpsEventService eventService = mock(PlatformOpsEventService.class);
        PlatformOpsHealthController controller = new PlatformOpsHealthController(healthService, eventService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> controller.handleEventStatus(701L, map("status", "ignored", "remark", "误报"),
                        tenantAuthentication()));

        assertEquals("当前角色无权处理平台异常事件", exception.getMessage());
        verifyNoInteractions(eventService);
        verifyNoInteractions(healthService);
    }

    /**
     * 构造平台用户认证对象，平台 API 必须基于服务端登录态识别身份。
     */
    private Authentication platformAuthentication() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(2L, null, "platform@example.com", "platform", "platform_admin"), "N/A");
    }

    /**
     * 构造租户用户认证对象，用于验证平台只读接口拒绝租户后台身份。
     */
    private Authentication tenantAuthentication() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(10L, 88L, "tenant@example.com", "tenant", "tenant_admin"), "N/A");
    }

    /**
     * 构造测试 Map，保持响应断言清晰。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
