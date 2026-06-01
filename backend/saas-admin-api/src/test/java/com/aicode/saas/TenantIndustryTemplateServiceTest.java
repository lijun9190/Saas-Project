package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.IndustryTemplateMapper;
import com.aicode.saas.module.crm.model.IndustryTemplate;
import com.aicode.saas.service.TenantIndustryTemplateService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 行业模板服务测试，验证预置模板列表和租户套用动作。
 */
class TenantIndustryTemplateServiceTest {

    /**
     * 验证预置模板包含通用销售、B2B 服务、渠道销售和售后服务四类。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListPresetIndustryTemplates() {
        IndustryTemplateMapper mapper = mock(IndustryTemplateMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new IndustryTemplate(1L, "general_sales", "通用销售", "sales", "{}", "{}", "{}", "{}"),
                new IndustryTemplate(2L, "b2b_service", "B2B 服务", "service", "{}", "{}", "{}", "{}"),
                new IndustryTemplate(3L, "channel_sales", "渠道销售", "channel", "{}", "{}", "{}", "{}"),
                new IndustryTemplate(4L, "after_sales", "售后服务", "support", "{}", "{}", "{}", "{}")
        ));
        TenantIndustryTemplateService service = new TenantIndustryTemplateService(provider(mapper), missingProvider());

        List<Map<String, Object>> rows = service.templates();

        assertEquals(4, rows.size());
        assertEquals("general_sales", rows.get(0).get("templateCode"));
        assertEquals("after_sales", rows.get(3).get("templateCode"));
    }

    /**
     * 验证套用模板会按模板编码读取并写入租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyTemplateAndWriteAudit() {
        IndustryTemplateMapper mapper = mock(IndustryTemplateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(mapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new IndustryTemplate(1L, "b2b_service", "B2B 服务", "service",
                        "{\"fields\":[\"industry\"]}", "{\"layouts\":[]}", "{\"stages\":[]}", "{\"rules\":[]}"));
        TenantIndustryTemplateService service = new TenantIndustryTemplateService(provider(mapper), provider(auditLogMapper));

        Map<String, Object> row = service.applyTemplate(88L, 10L, map("templateCode", "b2b_service"));

        assertEquals("b2b_service", row.get("templateCode"));
        assertEquals(Boolean.TRUE, row.get("applied"));
        verify(auditLogMapper).insert(any());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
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
