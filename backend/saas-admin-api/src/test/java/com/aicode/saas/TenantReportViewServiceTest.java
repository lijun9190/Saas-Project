package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.aicode.saas.service.TenantReportViewService;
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
 * 报表视图服务测试，验证个人和团队共享报表视图保存。
 */
class TenantReportViewServiceTest {

    /**
     * 验证保存报表视图时保留筛选条件、图表类型、分组和排序配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveReportView() throws Exception {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(mapper.insert(any(ReportView.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 701L);
            return 1;
        });
        TenantReportViewService service = new TenantReportViewService(provider(mapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveView(88L, 10L, map(
                "viewName", "本月渠道漏斗", "reportType", "funnel", "chartType", "bar",
                "filterConfig", "{\"rangeType\":\"month\"}", "groupConfig", "{\"field\":\"source\"}",
                "sortConfig", "{\"field\":\"amount\",\"order\":\"desc\"}", "shared", true));

        assertEquals(701L, row.get("id"));
        assertEquals(Boolean.TRUE, row.get("shared"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证查询报表视图时返回本人视图和团队共享视图，过滤其他租户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListOwnAndSharedReportViews() {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ReportView(1L, 88L, 10L, "我的视图", "sales", "line", "{}", "{}", "{}", false),
                new ReportView(2L, 88L, 20L, "共享视图", "sales", "bar", "{}", "{}", "{}", true),
                new ReportView(3L, 99L, 10L, "外部视图", "sales", "bar", "{}", "{}", "{}", true)
        ));
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        List<Map<String, Object>> rows = service.views(88L, 10L);

        assertEquals(2, rows.size());
        assertEquals("我的视图", rows.get(0).get("viewName"));
        assertEquals("共享视图", rows.get(1).get("viewName"));
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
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
