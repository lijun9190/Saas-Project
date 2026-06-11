package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.aicode.saas.service.TenantReportViewService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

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
     * 验证 P2 报表视图保存完整分析配置，并在设为默认时清理同用户同报表类型旧默认。
     */
    @Test
    void shouldSaveReportViewWithAnalysisModelFieldsAndClearPreviousDefault() throws Exception {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        when(mapper.insert(any(ReportView.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 704L);
            return 1;
        });
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        Map<String, Object> row = service.saveView(88L, 10L, map(
                "viewName", "区域经营复盘",
                "reportType", "pipeline",
                "chartType", "pivot",
                "filterConfig", map("rangeType", "quarter"),
                "dimensionConfig", map("fields", Arrays.asList("region"), "detailRows", Arrays.asList("不应保存")),
                "metricConfig", map("metrics", Arrays.asList("amountCent", "dealCount"), "metricCards", Arrays.asList("不应保存")),
                "sortConfig", map("sortField", "amountCent"),
                "columnConfig", map("columns", Arrays.asList("customerName", "amountCent"), "storageKey", "不应保存"),
                "fieldConfig", map("visibleFields", Arrays.asList("customerName", "amountCent")),
                "shareScope", "team",
                "shared", true,
                "defaultView", true,
                "copiedFromViewId", 601L));

        assertEquals(704L, row.get("id"));
        assertEquals("team", row.get("shareScope"));
        assertEquals(Boolean.TRUE, row.get("defaultView"));
        assertEquals(601L, row.get("copiedFromViewId"));

        ArgumentCaptor<ReportView> clearCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).update(clearCaptor.capture(), any());
        assertEquals(Boolean.FALSE, clearCaptor.getValue().getDefaultView());

        ArgumentCaptor<ReportView> insertCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).insert(insertCaptor.capture());
        ReportView saved = insertCaptor.getValue();
        assertEquals("{fields=[region]}", saved.getDimensionConfig());
        assertEquals("{metrics=[amountCent, dealCount]}", saved.getMetricConfig());
        assertEquals("{columns=[customerName, amountCent]}", saved.getColumnConfig());
        assertEquals("team", saved.getShareScope());
        assertEquals(Boolean.TRUE, saved.getDefaultView());
        assertEquals(601L, saved.getCopiedFromViewId());
        assertFalse(saved.getDimensionConfig().contains("detailRows"));
        assertFalse(saved.getMetricConfig().contains("metricCards"));
        assertFalse(saved.getColumnConfig().contains("storageKey"));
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
                new ReportView(3L, 99L, 10L, "外部视图", "sales", "bar", "{}", "{}", "{}", true),
                new ReportView(4L, 88L, 30L, "他人私有视图", "sales", "bar", "{}", "{}", "{}", false)
        ));
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        List<Map<String, Object>> rows = service.views(88L, 10L);

        assertEquals(2, rows.size());
        assertEquals("我的视图", rows.get(0).get("viewName"));
        assertEquals("共享视图", rows.get(1).get("viewName"));
    }

    /**
     * 验证视图详情加载必须先校验租户和可见范围，不能读取他人的私有视图。
     */
    @Test
    void shouldLoadReportViewDetailOnlyWhenVisible() {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        when(mapper.selectById(706L)).thenReturn(new ReportView(706L, 88L, 20L, "共享视图",
                "sales", "bar", "{\"rangeType\":\"month\"}", "{}", "{}", "{}", true));
        when(mapper.selectById(707L)).thenReturn(new ReportView(707L, 88L, 20L, "私有视图",
                "sales", "bar", "{}", "{}", "{}", "{}", false));
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        Map<String, Object> row = service.viewDetail(88L, 10L, "member", 706L);

        assertEquals("共享视图", row.get("viewName"));
        assertEquals("{\"rangeType\":\"month\"}", row.get("filterConfig"));
        assertThrows(AccessDeniedException.class,
                () -> service.viewDetail(88L, 10L, "member", 707L));
    }

    /**
     * 验证设为默认视图复用同一用户同一报表类型唯一默认规则。
     */
    @Test
    void shouldSetReportViewAsDefault() throws Exception {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        ReportView existing = new ReportView(708L, 88L, 10L, "我的视图",
                "sales", "bar", "{}", "{}", "{}", "{}", false);
        setField(existing, "shareScope", "private");
        when(mapper.selectById(708L)).thenReturn(existing);
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        Map<String, Object> row = service.setDefaultView(88L, 10L, "member", 708L);

        ArgumentCaptor<ReportView> clearCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).update(clearCaptor.capture(), any());
        assertEquals(Boolean.FALSE, clearCaptor.getValue().getDefaultView());
        ArgumentCaptor<ReportView> updateCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).updateById(updateCaptor.capture());
        assertEquals(Boolean.TRUE, updateCaptor.getValue().getDefaultView());
        assertEquals(Boolean.TRUE, row.get("defaultView"));
    }

    /**
     * 验证复制视图只复制配置不复制报表结果，并将新视图归属当前用户。
     */
    @Test
    void shouldCopyVisibleReportViewForCurrentUser() throws Exception {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        ReportView source = new ReportView(709L, 88L, 20L, "团队视图",
                "pipeline", "center", "{rangeType=month}", "{}", "{sortField=amountCent}",
                "{visibleFields=[customerName]}", true);
        setField(source, "dimensionConfig", "{fields=[region]}");
        setField(source, "metricConfig", "{metrics=[amountCent]}");
        setField(source, "columnConfig", "{columns=[customerName, amountCent]}");
        setField(source, "shareScope", "team");
        when(mapper.selectById(709L)).thenReturn(source);
        when(mapper.insert(any(ReportView.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 710L);
            return 1;
        });
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        Map<String, Object> row = service.copyView(88L, 10L, "member", 709L,
                map("viewName", "团队视图 副本", "shareScope", "private"));

        assertEquals(710L, row.get("id"));
        assertEquals(10L, row.get("userId"));
        assertEquals(709L, row.get("copiedFromViewId"));
        assertEquals("private", row.get("shareScope"));
        ArgumentCaptor<ReportView> insertCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).insert(insertCaptor.capture());
        ReportView copied = insertCaptor.getValue();
        assertEquals("{fields=[region]}", copied.getDimensionConfig());
        assertEquals("{metrics=[amountCent]}", copied.getMetricConfig());
        assertEquals("{columns=[customerName, amountCent]}", copied.getColumnConfig());
        assertEquals(Boolean.FALSE, copied.getDefaultView());
    }

    /**
     * 验证保存报表视图时只保留筛选、排序和字段偏好，不保存指标或明细结果快照。
     */
    @Test
    void shouldSaveFieldPreferenceAndRemoveResultSnapshot() {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        service.saveView(88L, 10L, map(
                "viewName", "销售复盘",
                "reportType", "sales",
                "filterConfig", map("rangeType", "month", "metricCards", Arrays.asList("不应保存"),
                        "detailRows", Arrays.asList("不应保存")),
                "dimensionConfig", map("dimensions", Arrays.asList("ownerUserId"), "rows", Arrays.asList("不应保存")),
                "metricConfig", map("metrics", Arrays.asList("amountCent"), "records", Arrays.asList("不应保存")),
                "sortConfig", map("sortField", "amountCent", "trendRows", Arrays.asList("不应保存")),
                "columnConfig", map("columns", Arrays.asList("customerName"), "content", "不应保存"),
                "fieldConfig", map("visibleFields", Arrays.asList("customerName", "amountCent"),
                        "distributionRows", Arrays.asList("不应保存")),
                "metricCards", Arrays.asList("页面结果"),
                "detailRows", Arrays.asList("页面明细")));

        ArgumentCaptor<ReportView> captor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).insert(captor.capture());
        ReportView saved = captor.getValue();
        assertEquals("sales", saved.getReportType());
        assertEquals("{rangeType=month}", saved.getFilterConfig());
        assertEquals("{dimensions=[ownerUserId]}", saved.getDimensionConfig());
        assertEquals("{metrics=[amountCent]}", saved.getMetricConfig());
        assertEquals("{sortField=amountCent}", saved.getSortConfig());
        assertEquals("{columns=[customerName]}", saved.getColumnConfig());
        assertEquals("{visibleFields=[customerName, amountCent]}", saved.getFieldConfig());
        assertFalse(saved.getFilterConfig().contains("detailRows"));
        assertFalse(saved.getDimensionConfig().contains("rows"));
        assertFalse(saved.getMetricConfig().contains("records"));
        assertFalse(saved.getSortConfig().contains("trendRows"));
        assertFalse(saved.getColumnConfig().contains("content"));
        assertFalse(saved.getFieldConfig().contains("distributionRows"));
    }

    /**
     * 验证更新报表视图时可改写 P2 分析字段，并保持默认视图唯一。
     */
    @Test
    void shouldUpdateAnalysisModelFieldsAndClearPreviousDefault() throws Exception {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        ReportView existing = new ReportView(705L, 88L, 10L, "旧视图",
                "pipeline", "bar", "{}", "{}", "{}", "{}", false);
        setField(existing, "dimensionConfig", "{fields=[ownerUserId]}");
        setField(existing, "metricConfig", "{metrics=[dealCount]}");
        setField(existing, "columnConfig", "{columns=[customerName]}");
        setField(existing, "shareScope", "private");
        setField(existing, "defaultView", false);
        setField(existing, "copiedFromViewId", 600L);
        when(mapper.selectById(705L)).thenReturn(existing);
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        Map<String, Object> row = service.updateView(88L, 10L, "member", 705L, map(
                "viewName", "新版视图",
                "dimensionConfig", map("fields", Arrays.asList("region")),
                "metricConfig", map("metrics", Arrays.asList("amountCent")),
                "columnConfig", map("columns", Arrays.asList("customerName", "amountCent")),
                "shareScope", "tenant",
                "defaultView", true,
                "copiedFromViewId", 601L));

        ArgumentCaptor<ReportView> clearCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).update(clearCaptor.capture(), any());
        assertEquals(Boolean.FALSE, clearCaptor.getValue().getDefaultView());

        ArgumentCaptor<ReportView> updateCaptor = ArgumentCaptor.forClass(ReportView.class);
        verify(mapper).updateById(updateCaptor.capture());
        ReportView updated = updateCaptor.getValue();
        assertEquals("新版视图", updated.getViewName());
        assertEquals("{fields=[region]}", updated.getDimensionConfig());
        assertEquals("{metrics=[amountCent]}", updated.getMetricConfig());
        assertEquals("{columns=[customerName, amountCent]}", updated.getColumnConfig());
        assertEquals("tenant", updated.getShareScope());
        assertEquals(Boolean.TRUE, updated.getDefaultView());
        assertEquals(601L, updated.getCopiedFromViewId());
        assertEquals(Boolean.TRUE, updated.getShared());
        assertEquals(Boolean.TRUE, row.get("defaultView"));
        assertTrue(Boolean.TRUE.equals(row.get("shared")));
    }

    /**
     * 验证共享视图修改必须由创建人或管理员执行，普通成员不能修改他人共享视图。
     */
    @Test
    void shouldRestrictSharedViewUpdateToOwnerOrManager() {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        when(mapper.selectById(702L)).thenReturn(new ReportView(702L, 88L, 20L, "团队视图",
                "sales", "bar", "{}", "{}", "{}", "{}", true));
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        assertThrows(AccessDeniedException.class,
                () -> service.updateView(88L, 10L, "member", 702L, map("viewName", "改名")));
        Map<String, Object> updated = service.updateView(88L, 10L, "tenant_admin", 702L,
                map("viewName", "管理员改名", "fieldConfig", map("visibleFields", Arrays.asList("name"))));

        assertEquals("管理员改名", updated.get("viewName"));
        verify(mapper).updateById(any(ReportView.class));
    }

    /**
     * 验证共享视图删除必须由创建人或管理员执行，拒绝普通成员删除他人视图。
     */
    @Test
    void shouldRestrictSharedViewDeleteToOwnerOrManager() {
        ReportViewMapper mapper = mock(ReportViewMapper.class);
        when(mapper.selectById(703L)).thenReturn(new ReportView(703L, 88L, 20L, "团队视图",
                "sales", "bar", "{}", "{}", "{}", "{}", true));
        TenantReportViewService service = new TenantReportViewService(provider(mapper), missingProvider());

        assertThrows(AccessDeniedException.class,
                () -> service.deleteView(88L, 10L, "member", 703L));
        service.deleteView(88L, 10L, "tenant_manager", 703L);

        verify(mapper).deleteById(703L);
    }

    private void setId(Object target, Long value) throws Exception {
        setField(target, "id", value);
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        if (!"id".equals(fieldName)) {
            field = target.getClass().getDeclaredField(fieldName);
        }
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
