package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.TenantLeadFormMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.TenantLeadForm;
import com.aicode.saas.service.PublicLeadCaptureService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
        when(formMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantLeadForm(101L, 88L,
                "form-public-key", "官网表单", "load", null, "active"));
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
