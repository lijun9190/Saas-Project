package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportSnapshotMapper;
import com.aicode.saas.module.crm.model.ReportSnapshot;
import com.aicode.saas.service.TenantReportSnapshotService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户报表快照服务测试，验证快照固定保存指标结果和审计。
 */
class TenantReportSnapshotServiceTest {

    /**
     * 验证生成快照时保存筛选条件、指标结果和生成操作者。
     */
    @Test
    void shouldCreateReportSnapshotWithAudit() throws Exception {
        ReportSnapshotMapper snapshotMapper = mock(ReportSnapshotMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(snapshotMapper.insert(any(ReportSnapshot.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 901L);
            return 1;
        });
        TenantReportSnapshotService service = new TenantReportSnapshotService(provider(snapshotMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createSnapshot(88L, 10L, map(
                "snapshotName", "五月经营复盘", "reportType", "sales",
                "filterConfig", "{\"month\":\"2026-05\"}", "metricResultJson", "{\"won\":3}"));

        assertEquals(901L, row.get("id"));
        assertEquals("五月经营复盘", row.get("snapshotName"));
        assertEquals("{\"won\":3}", row.get("metricResultJson"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证 P2 指标快照保存周期、指标编码、口径版本、状态和生成方式。
     */
    @Test
    void shouldCreatePeriodicMetricSnapshotWithSnapshotMetadata() throws Exception {
        ReportSnapshotMapper snapshotMapper = mock(ReportSnapshotMapper.class);
        when(snapshotMapper.insert(any(ReportSnapshot.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 902L);
            return 1;
        });
        TenantReportSnapshotService service = new TenantReportSnapshotService(provider(snapshotMapper), missingProvider());

        Map<String, Object> row = service.createSnapshot(88L, 10L, map(
                "snapshotName", "六月销售漏斗日快照",
                "reportType", "sales_funnel",
                "periodType", "day",
                "periodKey", "2026-06-11",
                "metricCode", "sales_funnel",
                "calcVersion", "p2-v1",
                "snapshotStatus", "generated",
                "generationType", "manual",
                "safeSummary", "赢单3个，阶段推进12次",
                "filterConfig", map("rangeType", "day", "detailRows", Arrays.asList("不应保存")),
                "metricResultJson", "{\"wonCount\":3,\"detailRows\":[\"不应保存\"]}"));

        assertEquals(902L, row.get("id"));
        assertEquals("day", row.get("periodType"));
        assertEquals("2026-06-11", row.get("periodKey"));
        assertEquals("sales_funnel", row.get("metricCode"));
        assertEquals("p2-v1", row.get("calcVersion"));
        assertEquals("generated", row.get("snapshotStatus"));
        assertEquals("manual", row.get("generationType"));
        assertEquals("赢单3个，阶段推进12次", row.get("safeSummary"));
        verify(snapshotMapper).insert(any(ReportSnapshot.class));
    }

    /**
     * 验证快照摘要、筛选配置和指标结果在入库前脱敏，避免快照成为敏感信息旁路。
     */
    @Test
    void shouldSanitizeSnapshotSummaryFilterAndMetricResult() throws Exception {
        ReportSnapshotMapper snapshotMapper = mock(ReportSnapshotMapper.class);
        when(snapshotMapper.insert(any(ReportSnapshot.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 905L);
            return 1;
        });
        TenantReportSnapshotService service = new TenantReportSnapshotService(provider(snapshotMapper), missingProvider());

        Map<String, Object> row = service.createSnapshot(88L, 10L, map(
                "snapshotName", "敏感信息验证快照",
                "reportType", "sales_process",
                "safeSummary", "storageKey=tenant/88/secret.pdf，token=secret-token，手机号13800000001，邮箱sales@example.com，路径D:\\secret\\report.csv",
                "filterConfig", map("rangeType", "month", "remark",
                        "storageKey=tenant/88/filter.pdf，token=filter-token，路径D:\\secret\\filter.csv"),
                "metricResultJson", "{\"summary\":\"手机号13800000001\",\"storageKey\":\"tenant/88/secret.pdf\","
                        + "\"token\":\"secret-token\",\"localPath\":\"D:\\\\secret\\\\report.csv\","
                        + "\"detailRows\":[\"原始明细\"]}"));

        String safeSummary = String.valueOf(row.get("safeSummary"));
        String filterConfig = String.valueOf(row.get("filterConfig"));
        String metricResultJson = String.valueOf(row.get("metricResultJson"));
        assertFalse(safeSummary.contains("tenant/88/secret.pdf"));
        assertFalse(safeSummary.contains("secret-token"));
        assertFalse(safeSummary.contains("13800000001"));
        assertFalse(safeSummary.contains("sales@example.com"));
        assertFalse(safeSummary.contains("D:\\secret"));
        assertFalse(filterConfig.contains("tenant/88/filter.pdf"));
        assertFalse(filterConfig.contains("filter-token"));
        assertFalse(filterConfig.contains("D:\\secret"));
        assertFalse(metricResultJson.contains("tenant/88/secret.pdf"));
        assertFalse(metricResultJson.contains("secret-token"));
        assertFalse(metricResultJson.contains("13800000001"));
        assertFalse(metricResultJson.contains("D:\\secret"));
        assertFalse(metricResultJson.contains("detailRows"));
    }

    /**
     * 验证快照列表只返回当前租户摘要，避免跨租户快照和明细结果泄漏。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListSnapshotSummariesByTenant() throws Exception {
        ReportSnapshotMapper snapshotMapper = mock(ReportSnapshotMapper.class);
        ReportSnapshot current = new ReportSnapshot(903L, 88L, 10L, "本周线索质量",
                "lead_quality", "{}", "{\"qualified\":8}");
        setField(current, "periodType", "week");
        setField(current, "periodKey", "2026-W24");
        setField(current, "metricCode", "lead_quality");
        setField(current, "calcVersion", "p2-v1");
        setField(current, "snapshotStatus", "generated");
        setField(current, "generationType", "manual");
        setField(current, "safeSummary", "合格线索8条");
        ReportSnapshot otherTenant = new ReportSnapshot(904L, 99L, 10L, "外部快照",
                "sales", "{}", "{\"won\":99}");
        when(snapshotMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(current, otherTenant));
        TenantReportSnapshotService service = new TenantReportSnapshotService(provider(snapshotMapper), missingProvider());

        List<Map<String, Object>> rows = service.snapshots(88L, map("periodType", "week", "metricCode", "lead_quality"));

        assertEquals(1, rows.size());
        assertEquals(903L, rows.get(0).get("id"));
        assertEquals("2026-W24", rows.get(0).get("periodKey"));
        assertEquals("合格线索8条", rows.get(0).get("safeSummary"));
        org.junit.jupiter.api.Assertions.assertFalse(rows.get(0).containsKey("metricResultJson"));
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
