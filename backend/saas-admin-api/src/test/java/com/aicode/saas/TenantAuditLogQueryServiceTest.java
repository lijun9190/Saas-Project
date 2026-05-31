package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.TenantAuditLogQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户审计日志查询服务测试，验证租户侧只能按当前租户读取结构化审计。
 */
class TenantAuditLogQueryServiceTest {

    /**
     * 验证租户审计支持对象、操作者和时间筛选，并脱敏详情中的联系方式。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryTenantAuditLogsWithStructuredFiltersAndSanitizedDetail() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        AuditLog auditLog = new AuditLog(501L, 88L, 20L, "customer.deleted",
                "删除客户，邮箱=contact@example.com");
        auditLog.markObject("customer", 701L, "high");
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(auditLog));
        TenantAuditLogQueryService service = new TenantAuditLogQueryService(auditLogMapperProvider);

        List<Map<String, Object>> logs = service.auditLogs(88L, "customer.deleted",
                "customer", 701L, 20L, "2026-05-01", "2026-05-31");

        assertEquals(1, logs.size());
        assertEquals(88L, logs.get(0).get("tenantId"));
        assertEquals("customer", logs.get(0).get("objectType"));
        assertEquals(701L, logs.get(0).get("objectId"));
        assertEquals("high", logs.get(0).get("riskLevel"));
        assertEquals("删除客户，邮箱=co***@example.com", logs.get(0).get("detail"));
    }
}
