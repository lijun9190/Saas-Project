package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.service.PlatformMetricsQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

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
 * 平台指标查询服务测试，验证概览统计、脱敏审计和导出能力从控制台门面中独立出来。
 */
class PlatformMetricsQueryServiceTest {

    /**
     * 验证独立指标服务能查看平台概览并写入不含租户名称、订单号或敏感信息的审计摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldViewPlatformOverviewAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Collections.emptyList());
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> overview = service.platformOverview(2L, fallbackTenants(), fallbackOrders(), 0L);

        assertEquals(2, overview.get("tenantCount"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.overview_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看概览统计"));
        assertTrue(detail.contains("tenantCount=2"));
        assertTrue(detail.contains("revenueByChannelCount=1"));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("SO-DEMO"));
        assertFalse(detail.toLowerCase().contains("password"));
        assertFalse(detail.toLowerCase().contains("token"));
    }

    /**
     * 验证独立指标服务能导出平台概览 CSV，并写入脱敏导出审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformOverviewAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Collections.emptyList());
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> export = service.exportPlatformOverview(2L, fallbackTenants(), fallbackOrders(), 0L);

        assertEquals("platform-overview.csv", export.get("filename"));
        assertEquals(7, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("指标,数值"));
        assertTrue(content.contains("租户数,2"));
        assertTrue(content.contains("收入金额分,9900"));
        assertTrue(content.contains("收入渠道,金额分,已支付订单数"));
        assertFalse(export.toString().contains("星河科技"));
        assertFalse(export.toString().contains("SO-DEMO"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("platform.overview_exported", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证独立指标服务能查看租户健康摘要并写入脱敏审计，旧控制台门面不再承载该业务动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldViewPlatformTenantHealthSummaryAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> summary = service.platformTenantHealthSummary(2L, fallbackTenants(), fallbackOrders());

        assertEquals(2, summary.get("tenantCount"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.tenant_health_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看租户健康度摘要"));
        assertTrue(detail.contains("tenantCount=2"));
        assertTrue(detail.contains("bucketCount=2"));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.contains("SO-DEMO"));
    }

    /**
     * 验证独立指标服务能导出租户健康摘要，并只输出聚合分桶而不泄露企业名称或订单号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformTenantHealthSummaryAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> export = service.exportPlatformTenantHealthSummary(2L, fallbackTenants(), fallbackOrders());

        assertEquals("platform-tenant-health-summary.csv", export.get("filename"));
        assertEquals(2, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("租户编号,健康状态,原因,最近7天付费订单数,失败订单数"));
        assertTrue(content.contains("1,healthy,recent_paid,1,0"));
        assertFalse(export.toString().contains("星河科技"));
        assertFalse(export.toString().contains("SO-DEMO"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("platform.tenant_health_summary_exported", auditLogCaptor.getValue().getAction());
        assertTrue(auditLogCaptor.getValue().getDetail().contains("bucketCount=2"));
    }

    /**
     * 验证独立指标服务能查看使用趋势摘要并写入脱敏审计，旧控制台门面不再拼接该审计详情。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldViewPlatformUsageTrendSummaryAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> summary = service.platformUsageTrendSummary(2L, fallbackTenants());

        assertEquals(7, summary.get("trendDays"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.usage_trend_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看使用趋势摘要"));
        assertTrue(detail.contains("trendDays=7"));
        assertTrue(detail.contains("tenantBucketCount=2"));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.toLowerCase().contains("password"));
        assertFalse(detail.toLowerCase().contains("token"));
    }

    /**
     * 验证独立指标服务能导出使用趋势摘要，并只输出日期聚合和租户使用分桶。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformUsageTrendSummaryAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> export = service.exportPlatformUsageTrendSummary(2L, fallbackTenants());

        assertEquals("platform-usage-trend-summary.csv", export.get("filename"));
        assertEquals(2, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("日期,线索数,客户数"));
        assertTrue(content.contains("租户编号,使用状态,原因,最近7天线索数,最近7天客户数"));
        assertTrue(content.contains("1,silent,no_recent_crm_activity,0,0"));
        assertFalse(export.toString().contains("星河科技"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("platform.usage_trend_summary_exported", auditLogCaptor.getValue().getAction());
        assertTrue(auditLogCaptor.getValue().getDetail().contains("tenantBucketCount=2"));
    }

    /**
     * 验证独立指标服务能查看留存摘要并写入脱敏审计，旧控制台门面不再拼接留存审计详情。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldViewPlatformRetentionSummaryAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> summary = service.platformRetentionSummary(2L, fallbackTenants());

        assertEquals(2, ((List<?>) summary.get("tenantRetentionBuckets")).size());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.retention_summary_viewed", auditLog.getAction());
        String detail = auditLog.getDetail();
        assertTrue(detail.contains("平台查看留存摘要"));
        assertTrue(detail.contains("recentWindow="));
        assertTrue(detail.contains("previousWindow="));
        assertTrue(detail.contains("bucketCount=2"));
        assertFalse(detail.contains("星河科技"));
        assertFalse(detail.toLowerCase().contains("password"));
        assertFalse(detail.toLowerCase().contains("token"));
    }

    /**
     * 验证独立指标服务能导出留存摘要，并只输出租户编号、枚举状态、原因和聚合数量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportPlatformRetentionSummaryAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> export = service.exportPlatformRetentionSummary(2L, fallbackTenants());

        assertEquals("platform-retention-summary.csv", export.get("filename"));
        assertEquals(2, export.get("count"));
        String content = String.valueOf(export.get("content"));
        assertTrue(content.contains("租户编号,留存状态,原因,最近7天活跃数,前7天活跃数,最近窗口,前期窗口"));
        assertTrue(content.contains("1,dormant,no_activity_in_both_windows,0,0"));
        assertFalse(export.toString().contains("星河科技"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("platform.retention_summary_exported", auditLogCaptor.getValue().getAction());
        assertTrue(auditLogCaptor.getValue().getDetail().contains("count=2"));
    }

    /**
     * 验证独立指标服务能查看单租户留存钻取并写入脱敏审计，旧控制台门面不再拼接钻取审计详情。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldViewPlatformTenantRetentionDetailAndWriteAuditFromDedicatedService() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformMetricsQueryService service = service(auditLogMapperProvider);

        Map<String, Object> detail = service.platformTenantRetentionDetail(2L, 88L, "active", null, null);

        assertEquals(88L, detail.get("tenantId"));
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.tenant_retention_detail_viewed", auditLog.getAction());
        String auditDetail = auditLog.getDetail();
        assertTrue(auditDetail.contains("平台查看租户留存钻取"));
        assertTrue(auditDetail.contains("tenantId=88"));
        assertTrue(auditDetail.contains("retentionStatus="));
        assertTrue(auditDetail.contains("recent7ActivityCount="));
        assertTrue(auditDetail.contains("previous7ActivityCount="));
        assertFalse(auditDetail.contains("真实企业"));
        assertFalse(auditDetail.toLowerCase().contains("password"));
        assertFalse(auditDetail.toLowerCase().contains("token"));
    }

    /**
     * 创建只依赖审计 Mapper 的指标服务，其他 Mapper 缺失时走演示兜底数据。
     */
    private PlatformMetricsQueryService service(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        return new PlatformMetricsQueryService(missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), auditLogMapperProvider);
    }

    /**
     * 构造演示租户兜底数据，模拟旧控制台门面内置租户列表。
     */
    private List<Map<String, Object>> fallbackTenants() {
        return Arrays.asList(
                row("tenantId", 1L, "name", "星河科技", "status", "active", "usage", "18/20"),
                row("tenantId", 2L, "name", "北辰咨询", "status", "active", "usage", "316/5000")
        );
    }

    /**
     * 构造演示订单兜底数据，订单号不应进入审计和导出结果。
     */
    private List<Map<String, Object>> fallbackOrders() {
        return Arrays.asList(
                row("orderNo", "SO-DEMO-1", "tenantId", 1L, "planCode", "basic",
                        "channel", "wechat", "amountCent", 9900, "status", "paid",
                        "createdAt", java.time.LocalDateTime.now()),
                row("orderNo", "SO-DEMO-2", "tenantId", 2L, "planCode", "professional",
                        "channel", "wechat", "amountCent", 29900, "status", "pending",
                        "createdAt", java.time.LocalDateTime.now())
        );
    }

    /**
     * 构造测试用 Map，保持和控制台服务测试一致的请求体表达方式。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 构造返回空依赖的 Provider，用于无关 Mapper 的测试隔离。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
