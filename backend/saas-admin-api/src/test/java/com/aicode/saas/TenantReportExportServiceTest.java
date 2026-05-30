package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.TenantReportExportService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户报表导出服务测试，验证导出内容包含口径元数据并写入租户审计。
 */
class TenantReportExportServiceTest {

    /**
     * 验证经营报表导出返回文件名、CSV 内容、筛选说明和指标口径，并记录审计。
     */
    @Test
    void shouldExportReportWithScopeDefinitionsAndAuditLog() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantReportExportService service = new TenantReportExportService(provider(auditLogMapper));

        Map<String, Object> result = service.exportReport(88L, 10L, "经营报表",
                "2026-05-01 至 2026-05-31", "管理员",
                Arrays.asList("赢单金额=状态为 won 的商机金额汇总", "预测收入=开放商机金额按阶段赢率加权"),
                Arrays.asList("客户", "手机"),
                Collections.singletonList(Arrays.asList("上海样例客户", "138****5678")));

        assertTrue(String.valueOf(result.get("filename")).startsWith("tenant-report-"));
        assertEquals("2026-05-01 至 2026-05-31", result.get("scopeDescription"));
        assertEquals(2, ((java.util.List<?>) result.get("metricDefinitions")).size());
        assertTrue(String.valueOf(result.get("content")).contains("指标口径"));
        assertTrue(String.valueOf(result.get("content")).contains("138****5678"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals(88L, auditCaptor.getValue().getTenantId());
        assertEquals(10L, auditCaptor.getValue().getActorUserId());
        assertEquals("tenant_report.exported", auditCaptor.getValue().getAction());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
