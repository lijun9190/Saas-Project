package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportSnapshotMapper;
import com.aicode.saas.module.crm.model.ReportSnapshot;
import com.aicode.saas.service.TenantReportSnapshotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
