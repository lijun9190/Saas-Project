package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 平台使用趋势查询服务，负责 CRM 使用趋势聚合、脱敏 CSV 导出和平台审计。
 */
@Service
public class PlatformUsageTrendQueryService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PlatformMetricsQueryService injectedMetricsQueryService;
    private final Supplier<List<Map<String, Object>>> fallbackTenantsSupplier;

    /**
     * 注入平台指标服务和 Mapper Provider，Spring 场景下真实 Mapper 优先，演示兜底为空列表。
     */
    @Autowired
    public PlatformUsageTrendQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                          ObjectProvider<CustomerMapper> customerMapperProvider,
                                          ObjectProvider<LeadMapper> leadMapperProvider,
                                          ObjectProvider<OrderMapper> orderMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                          PlatformMetricsQueryService metricsQueryService) {
        this(tenantMapperProvider, customerMapperProvider, leadMapperProvider, orderMapperProvider,
                auditLogMapperProvider, metricsQueryService, ArrayList::new);
    }

    /**
     * 直接构造时传入演示兜底 Supplier，兼容控制台服务单元测试直接 new 的场景。
     */
    public PlatformUsageTrendQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                          ObjectProvider<CustomerMapper> customerMapperProvider,
                                          ObjectProvider<LeadMapper> leadMapperProvider,
                                          ObjectProvider<OrderMapper> orderMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                          PlatformMetricsQueryService metricsQueryService,
                                          Supplier<List<Map<String, Object>>> fallbackTenantsSupplier) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.injectedMetricsQueryService = metricsQueryService;
        this.fallbackTenantsSupplier = fallbackTenantsSupplier == null ? ArrayList::new : fallbackTenantsSupplier;
    }

    /**
     * 查询平台使用趋势摘要，聚合最近 7 天 CRM 使用量和租户活跃分桶，避免平台运营直接读取客户明细。
     */
    public Map<String, Object> platformUsageTrendSummary() {
        return metricsQueryService().platformUsageTrendSummary(fallbackTenantsSupplier.get());
    }

    /**
     * 查询平台使用趋势摘要并记录查看审计，审计只保存聚合数量和列表长度，不记录线索、客户或联系人明细。
     */
    public Map<String, Object> platformUsageTrendSummary(Long actorUserId) {
        Map<String, Object> summary = platformUsageTrendSummary();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.usage_trend_summary_viewed",
                    "平台查看使用趋势摘要，" + platformUsageTrendSummaryAuditDetail(summary));
        }
        return summary;
    }

    /**
     * 导出平台使用趋势摘要，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformUsageTrendSummary(Long actorUserId) {
        Map<String, Object> summary = platformUsageTrendSummary();
        Object trendValue = summary.get("usageTrend");
        Object bucketsValue = summary.get("tenantUsageBuckets");
        List<Map<String, Object>> trend = trendValue instanceof List
                ? (List<Map<String, Object>>) trendValue : Collections.emptyList();
        List<Map<String, Object>> buckets = bucketsValue instanceof List
                ? (List<Map<String, Object>>) bucketsValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-usage-trend-summary.csv",
                "content", platformUsageTrendSummaryExportCsv(trend, buckets),
                "count", buckets.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.usage_trend_summary_exported",
                    "平台导出使用趋势摘要，" + platformUsageTrendSummaryExportAuditDetail(summary));
        }
        return result;
    }

    /**
     * 获取平台指标服务；直接构造且无注入实例时按同一组 Mapper Provider 创建。
     */
    private PlatformMetricsQueryService metricsQueryService() {
        if (injectedMetricsQueryService != null) {
            return injectedMetricsQueryService;
        }
        return new PlatformMetricsQueryService(tenantMapperProvider, customerMapperProvider,
                leadMapperProvider, orderMapperProvider, auditLogMapperProvider);
    }

    /**
     * 生成使用趋势摘要审计详情，仅记录趋势天数、聚合数量和分桶数量，不记录客户资料或线索明细。
     */
    private String platformUsageTrendSummaryAuditDetail(Map<String, Object> summary) {
        return "trendDays=" + summary.get("trendDays")
                + "，recent7LeadCount=" + summary.get("recent7LeadCount")
                + "，recent7CustomerCount=" + summary.get("recent7CustomerCount")
                + "，growthTenantCount=" + summary.get("growthTenantCount")
                + "，silentTenantCount=" + summary.get("silentTenantCount")
                + "，trendBucketCount=" + listSize(summary.get("usageTrend"))
                + "，tenantBucketCount=" + listSize(summary.get("tenantUsageBuckets"));
    }

    /**
     * 生成平台使用趋势 CSV，只包含日期聚合和租户使用分桶，不携带客户、线索或联系人明细。
     */
    private String platformUsageTrendSummaryExportCsv(List<Map<String, Object>> trend,
                                                      List<Map<String, Object>> buckets) {
        StringBuilder content = new StringBuilder("日期,线索数,客户数\n");
        for (Map<String, Object> day : trend) {
            content.append(csvValue(day.get("date"))).append(',')
                    .append(csvValue(day.get("leadCount"))).append(',')
                    .append(csvValue(day.get("customerCount"))).append('\n');
        }
        content.append("租户编号,使用状态,原因,最近7天线索数,最近7天客户数\n");
        for (Map<String, Object> bucket : buckets) {
            content.append(csvValue(bucket.get("tenantId"))).append(',')
                    .append(csvValue(bucket.get("usageStatus"))).append(',')
                    .append(csvValue(bucket.get("reasonCode"))).append(',')
                    .append(csvValue(bucket.get("recent7LeadCount"))).append(',')
                    .append(csvValue(bucket.get("recent7CustomerCount"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成平台使用趋势导出审计详情，只记录趋势天数和聚合数量，不写业务对象明细或底层查询信息。
     */
    private String platformUsageTrendSummaryExportAuditDetail(Map<String, Object> summary) {
        return "trendDays=" + summary.get("trendDays")
                + "，recent7LeadCount=" + summary.get("recent7LeadCount")
                + "，recent7CustomerCount=" + summary.get("recent7CustomerCount")
                + "，growthTenantCount=" + summary.get("growthTenantCount")
                + "，silentTenantCount=" + summary.get("silentTenantCount")
                + "，trendBucketCount=" + listSize(summary.get("usageTrend"))
                + "，tenantBucketCount=" + listSize(summary.get("tenantUsageBuckets"));
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 计算列表字段长度，异常或空值按 0 处理，避免审计摘要暴露原始对象。
     */
    private int listSize(Object value) {
        return value instanceof List ? ((List<?>) value).size() : 0;
    }

    /**
     * 转义 CSV 单元格，避免逗号、换行或引号破坏导出结构。
     */
    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
