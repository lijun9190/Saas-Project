package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.UsageEventMapper;
import com.aicode.saas.module.crm.model.UsageEvent;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformUsageAnalyticsService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台功能使用统计服务测试，验证使用事件聚合和客户成功视图都不输出敏感资料。
 */
class PlatformUsageAnalyticsServiceTest {

    /**
     * 验证记录功能使用事件时只保存租户、功能编码、次数和时间。
     */
    @Test
    void shouldRecordUsageEventWithoutSensitivePayload() {
        UsageEventMapper usageEventMapper = mock(UsageEventMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlatformUsageAnalyticsService service = new PlatformUsageAnalyticsService(
                provider(usageEventMapper), provider(tenantMapper));

        Map<String, Object> result = service.recordUsage(88L, "crm.lead.import", 3,
                LocalDateTime.of(2026, 5, 30, 10, 0));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("crm.lead.import", result.get("featureCode"));
        ArgumentCaptor<UsageEvent> captor = ArgumentCaptor.forClass(UsageEvent.class);
        verify(usageEventMapper).insert(captor.capture());
        assertEquals(Integer.valueOf(3), captor.getValue().getUsageCount());
    }

    /**
     * 验证可按租户、功能和日期范围统计使用量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSummarizeUsageByTenantFeatureAndDateRange() {
        UsageEventMapper usageEventMapper = mock(UsageEventMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        when(usageEventMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UsageEvent(1L, 88L, "crm.lead.import", 2, LocalDateTime.of(2026, 5, 29, 9, 0)),
                new UsageEvent(2L, 88L, "crm.lead.import", 4, LocalDateTime.of(2026, 5, 30, 9, 0)),
                new UsageEvent(3L, 88L, "crm.customer.export", 8, LocalDateTime.of(2026, 5, 30, 9, 0)),
                new UsageEvent(4L, 89L, "crm.lead.import", 9, LocalDateTime.of(2026, 5, 30, 9, 0))
        ));
        PlatformUsageAnalyticsService service = new PlatformUsageAnalyticsService(
                provider(usageEventMapper), provider(tenantMapper));

        Map<String, Object> summary = service.featureUsageSummary(88L, "crm.lead.import",
                LocalDate.of(2026, 5, 29), LocalDate.of(2026, 5, 30));

        assertEquals(6L, summary.get("totalUsageCount"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) summary.get("usageRows");
        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("crm.lead.import", rows.get(0).get("featureCode"));
    }

    /**
     * 验证客户成功跟进视图只包含租户编号、使用量和跟进优先级，不输出企业联系人。
     */
    @Test
    void shouldBuildCustomerSuccessRowsWithoutSensitiveTenantProfile() {
        UsageEventMapper usageEventMapper = mock(UsageEventMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Tenant(88L, "敏感企业名"),
                new Tenant(89L, "另一个企业")
        ));
        when(usageEventMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new UsageEvent(1L, 88L, "crm.lead.import", 1, LocalDateTime.now()),
                new UsageEvent(2L, 89L, "crm.customer.export", 12, LocalDateTime.now())
        ));
        PlatformUsageAnalyticsService service = new PlatformUsageAnalyticsService(
                provider(usageEventMapper), provider(tenantMapper));

        List<Map<String, Object>> rows = service.customerSuccessRows();

        assertEquals(2, rows.size());
        assertTrue(rows.stream().anyMatch(row -> Long.valueOf(88L).equals(row.get("tenantId"))
                && "high".equals(row.get("followUpPriority"))));
        assertFalse(rows.get(0).containsKey("name"));
        assertFalse(rows.get(0).containsKey("contactEmail"));
        assertFalse(rows.get(0).containsKey("contactPhone"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
