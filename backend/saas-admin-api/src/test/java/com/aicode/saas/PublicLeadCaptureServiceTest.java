package com.aicode.saas;

import com.aicode.saas.api.PublicLeadController;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.TenantLeadFormMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.TenantLeadForm;
import com.aicode.saas.service.PublicLeadCaptureService;
import com.aicode.saas.service.ExternalTenantStatusGuard;
import com.aicode.saas.service.TenantSqlScopeExecutor;
import com.aicode.saas.security.TenantSqlContext;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 公开线索提交服务测试，验证公开表单 key 校验、限流和归因字段保存。
 */
class PublicLeadCaptureServiceTest {
    private static final int TEST_RATE_WINDOW_CAPACITY = 10000;

    /**
     * 验证有效公开表单 key 可创建线索，并保存默认来源和 UTM 归因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateLeadWithValidFormKeyAndAttribution() {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            assertEquals("public-lead-form-key-bootstrap", TenantSqlContext.currentBypassReason());
            return new TenantLeadForm(101L, 88L, "form-public-key", "官网表单", "load", null, "active");
        });
        when(leadMapper.insert(any(Lead.class))).thenAnswer(invocation -> {
            assertEquals(88L, TenantSqlContext.requireTenantId());
            return 1;
        });
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper));

        Map<String, Object> result = service.submitPublicLead("form-public-key", "198.51.100.1", map(
                "name", "公开线索",
                "phone", "138-0000-0001",
                "utmSource", "baidu",
                "utmMedium", "cpc",
                "utmCampaign", "spring"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("公开线索", result.get("name"));
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals(88L, leadCaptor.getValue().getTenantId());
        assertEquals("官网表单", leadCaptor.getValue().getSource());
        assertEquals("13800000001", leadCaptor.getValue().getPhone());
        assertEquals("baidu", leadCaptor.getValue().getUtmSource());
        assertEquals("cpc", leadCaptor.getValue().getUtmMedium());
        assertEquals("spring", leadCaptor.getValue().getUtmCampaign());
    }

    /**
     * 验证无效或停用表单 key 会拒绝提交，避免公开入口写入未知租户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPublicLeadFormKey() {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.submitPublicLead("bad-key", "198.51.100.1", map("name", "公开线索")));

        assertEquals("公开表单不可用", error.getMessage());
        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证同一来源短时间提交过多会被限流，防止公开接口被刷入垃圾线索。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectPublicLeadWhenRateLimitExceeded() {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper));

        for (int i = 0; i < 5; i++) {
            service.submitPublicLead("form-public-key", "198.51.100.9", map("name", "公开线索" + i));
        }

        com.aicode.saas.security.RateLimitExceededException error = assertThrows(
                com.aicode.saas.security.RateLimitExceededException.class,
                () -> service.submitPublicLead("form-public-key", "198.51.100.9", map("name", "公开线索X")));
        assertEquals("公开线索提交过于频繁", error.getMessage());
    }

    /**
     * 验证公开入口默认不信任可伪造代理头，限流来源必须来自 Servlet 远端地址。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUseRemoteAddrWhenForwardedForHeaderIsSpoofed() {
        PublicLeadCaptureService service = mock(PublicLeadCaptureService.class);
        Map<String, Object> body = map("name", "公开线索");
        when(service.submitPublicLead(anyString(), anyString(), any(Map.class))).thenReturn(map(
                "tenantId", 88L,
                "name", "公开线索"
        ));
        PublicLeadController controller = new PublicLeadController(service);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.10");
        request.addHeader("X-Forwarded-For", "198.51.100.1, 198.51.100.2");

        controller.submitLead("form-public-key", body, request);

        verify(service).submitPublicLead(eq("form-public-key"), eq("203.0.113.10"), eq(body));
    }

    /**
     * 验证活跃限流来源达到上限后拒绝新增来源，避免公开入口内存无限增长。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectNewSourceWhenRateWindowCapacityIsFull() throws Exception {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper));
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < TEST_RATE_WINDOW_CAPACITY; i++) {
            putRateWindow(service, "form-public-key:198.51.100." + i, now, 1);
        }

        com.aicode.saas.security.RateLimitExceededException error = assertThrows(
                com.aicode.saas.security.RateLimitExceededException.class,
                () -> service.submitPublicLead("form-public-key", "203.0.113.10", map("name", "公开线索")));

        assertEquals("公开线索来源过多，请稍后再试", error.getMessage());
        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证新增来源前会主动清理过期限流窗口，避免过期 key 长期滞留。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCleanupExpiredRateWindowsBeforeAddingNewSource() throws Exception {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper));
        LocalDateTime expiredAt = LocalDateTime.now().minusSeconds(301);
        for (int i = 0; i < TEST_RATE_WINDOW_CAPACITY; i++) {
            putRateWindow(service, "form-public-key:198.51.100." + i, expiredAt, 1);
        }

        service.submitPublicLead("form-public-key", "203.0.113.10", map("name", "公开线索"));

        assertEquals(1, rateWindowSize(service));
        verify(leadMapper).insert(any(Lead.class));
    }

    /**
     * 验证表单启用但所属租户停用时拒绝写入，并且不会占用公开入口限流窗口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInactiveTenantBeforeRateLimitAndInsert() throws Exception {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ExternalTenantStatusGuard tenantStatusGuard = mock(ExternalTenantStatusGuard.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        org.mockito.Mockito.doThrow(new IllegalStateException("企业已停用，请联系平台运营"))
                .when(tenantStatusGuard).requireActive(88L);
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper),
                new TenantSqlScopeExecutor(), tenantStatusGuard);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.submitPublicLead("form-public-key", "203.0.113.10", map("name", "公开线索")));

        assertEquals("企业已停用，请联系平台运营", error.getMessage());
        assertEquals(0, rateWindowSize(service));
        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证底层写入异常不会向匿名调用方暴露 SQL 或内部组件路径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldHidePersistenceDiagnosticsFromPublicCaller() {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        when(leadMapper.insert(any(Lead.class)))
                .thenThrow(new IllegalStateException("INSERT INTO crm_lead failed at com.aicode.Mapper"));
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.submitPublicLead("form-public-key", "203.0.113.10", map("name", "公开线索")));

        assertEquals("公开线索提交失败", error.getMessage());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 直接写入限流窗口状态，用于构造容量边界场景而不产生大量业务落库调用。
     */
    @SuppressWarnings("unchecked")
    private void putRateWindow(PublicLeadCaptureService service, String key, LocalDateTime startedAt, int count)
            throws Exception {
        Map<String, Object> windows = (Map<String, Object>) rateWindowField().get(service);
        Class<?> windowClass = Class.forName("com.aicode.saas.service.PublicLeadCaptureService$RateWindow");
        Constructor<?> constructor = windowClass.getDeclaredConstructor(LocalDateTime.class, int.class);
        constructor.setAccessible(true);
        windows.put(key, constructor.newInstance(startedAt, count));
    }

    /**
     * 读取限流窗口数量，用于验证过期窗口已经从内存状态中移除。
     */
    @SuppressWarnings("unchecked")
    private int rateWindowSize(PublicLeadCaptureService service) throws Exception {
        Map<String, Object> windows = (Map<String, Object>) rateWindowField().get(service);
        return windows.size();
    }

    /**
     * 获取限流窗口字段，测试只读取内存状态，不修改生产可见接口。
     */
    private Field rateWindowField() throws Exception {
        Field field = PublicLeadCaptureService.class.getDeclaredField("rateWindows");
        field.setAccessible(true);
        return field;
    }
}
