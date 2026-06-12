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
import com.aicode.saas.security.LocalRateLimitStore;
import com.aicode.saas.security.UnifiedRateLimitService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;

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
     * 验证公开入口使用统一有界存储，伪造大量来源时计数器不会无限增长。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepPublicLeadRateLimitCapacityBounded() {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        UnifiedRateLimitService rateLimitService = new UnifiedRateLimitService(new LocalRateLimitStore(16));
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper),
                new TenantSqlScopeExecutor(), ExternalTenantStatusGuard.testBypass(), rateLimitService);

        for (int i = 0; i < 40; i++) {
            service.submitPublicLead("form-public-key", "198.51.100." + i, map("name", "公开线索" + i));
        }

        assertEquals(16, rateLimitService.counterCount());
    }

    /**
     * 验证表单启用但所属租户停用时拒绝写入，并且不会占用公开入口限流窗口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInactiveTenantBeforeRateLimitAndInsert() {
        TenantLeadFormMapper formMapper = mock(TenantLeadFormMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ExternalTenantStatusGuard tenantStatusGuard = mock(ExternalTenantStatusGuard.class);
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
        org.mockito.Mockito.doThrow(new IllegalStateException("企业已停用，请联系平台运营"))
                .when(tenantStatusGuard).requireActive(88L);
        UnifiedRateLimitService rateLimitService = new UnifiedRateLimitService(new LocalRateLimitStore());
        PublicLeadCaptureService service = new PublicLeadCaptureService(provider(formMapper), provider(leadMapper),
                new TenantSqlScopeExecutor(), tenantStatusGuard, rateLimitService);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.submitPublicLead("form-public-key", "203.0.113.10", map("name", "公开线索")));

        assertEquals("企业已停用，请联系平台运营", error.getMessage());
        assertEquals(0, rateLimitService.counterCount());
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

}
