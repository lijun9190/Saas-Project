package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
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
 * 平台留存查询服务，负责平台留存摘要、单租户留存钻取、脱敏导出和平台审计。
 */
@Service
public class PlatformRetentionQueryService {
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
    public PlatformRetentionQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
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
    public PlatformRetentionQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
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
     * 查询平台留存摘要，聚合最近 7 天和前 7 天 CRM 活跃租户，帮助运营识别连续使用和回流风险。
     */
    public Map<String, Object> platformRetentionSummary() {
        return metricsQueryService().platformRetentionSummary(fallbackTenantsSupplier.get());
    }

    /**
     * 查询平台留存摘要并记录查看审计，审计只保存区间、聚合数量和分桶数量。
     */
    public Map<String, Object> platformRetentionSummary(Long actorUserId) {
        Map<String, Object> summary = platformRetentionSummary();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.retention_summary_viewed",
                    "平台查看留存摘要，" + platformRetentionSummaryAuditDetail(summary));
        }
        return summary;
    }

    /**
     * 导出平台留存摘要，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformRetentionSummary(Long actorUserId) {
        Map<String, Object> summary = platformRetentionSummary();
        Object bucketsValue = summary.get("tenantRetentionBuckets");
        List<Map<String, Object>> buckets = bucketsValue instanceof List
                ? (List<Map<String, Object>>) bucketsValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-retention-summary.csv",
                "content", platformRetentionSummaryExportCsv(summary, buckets),
                "count", buckets.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.retention_summary_exported",
                    "平台导出留存摘要，" + platformRetentionSummaryExportAuditDetail(summary, buckets.size()));
        }
        return result;
    }

    /**
     * 查询单租户留存钻取，返回目标租户的留存区间、聚合数量和枚举原因，不返回客户或线索明细。
     */
    public Map<String, Object> platformTenantRetentionDetail(Long tenantId) {
        Tenant tenant = loadTenantForRetentionDetail(tenantId);
        return metricsQueryService().platformTenantRetentionDetail(tenantId, tenant.getStatus(), null, null);
    }

    /**
     * 查询单租户留存钻取并记录查看审计，审计只保存目标租户编号、留存状态和聚合数量。
     */
    public Map<String, Object> platformTenantRetentionDetail(Long actorUserId, Long tenantId) {
        Map<String, Object> detail = platformTenantRetentionDetail(tenantId);
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.tenant_retention_detail_viewed",
                    "平台查看租户留存钻取，" + platformTenantRetentionDetailAuditDetail(detail));
        }
        return detail;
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
     * 生成留存摘要审计详情，仅记录日期区间和聚合数量，不记录线索、客户或联系人明细。
     */
    private String platformRetentionSummaryAuditDetail(Map<String, Object> summary) {
        return "recentWindow=" + summary.get("recentWindowStart") + "~" + summary.get("recentWindowEnd")
                + "，previousWindow=" + summary.get("previousWindowStart") + "~" + summary.get("previousWindowEnd")
                + "，recent7ActiveTenantCount=" + summary.get("recent7ActiveTenantCount")
                + "，previous7ActiveTenantCount=" + summary.get("previous7ActiveTenantCount")
                + "，retainedTenantCount=" + summary.get("retainedTenantCount")
                + "，reactivationRiskTenantCount=" + summary.get("reactivationRiskTenantCount")
                + "，bucketCount=" + listSize(summary.get("tenantRetentionBuckets"));
    }

    /**
     * 生成平台留存摘要 CSV，只包含租户编号、枚举状态、原因和聚合数量，避免导出客户或联系人明细。
     */
    private String platformRetentionSummaryExportCsv(Map<String, Object> summary, List<Map<String, Object>> buckets) {
        String recentWindow = summary.get("recentWindowStart") + "~" + summary.get("recentWindowEnd");
        String previousWindow = summary.get("previousWindowStart") + "~" + summary.get("previousWindowEnd");
        StringBuilder content = new StringBuilder("租户编号,留存状态,原因,最近7天活跃数,前7天活跃数,最近窗口,前期窗口\n");
        for (Map<String, Object> bucket : buckets) {
            content.append(csvValue(bucket.get("tenantId"))).append(',')
                    .append(csvValue(bucket.get("retentionStatus"))).append(',')
                    .append(csvValue(bucket.get("reasonCode"))).append(',')
                    .append(csvValue(bucket.get("recent7ActivityCount"))).append(',')
                    .append(csvValue(bucket.get("previous7ActivityCount"))).append(',')
                    .append(csvValue(recentWindow)).append(',')
                    .append(csvValue(previousWindow)).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成平台留存摘要导出审计详情，只记录区间和导出数量，不写租户名称、客户资料或底层查询信息。
     */
    private String platformRetentionSummaryExportAuditDetail(Map<String, Object> summary, int count) {
        return "recentWindow=" + summary.get("recentWindowStart") + "~" + summary.get("recentWindowEnd")
                + "，previousWindow=" + summary.get("previousWindowStart") + "~" + summary.get("previousWindowEnd")
                + "，count=" + count
                + "，retainedTenantCount=" + summary.get("retainedTenantCount")
                + "，reactivationRiskTenantCount=" + summary.get("reactivationRiskTenantCount");
    }

    /**
     * 生成单租户留存钻取审计详情，仅记录编号、区间、聚合数量和枚举状态。
     */
    private String platformTenantRetentionDetailAuditDetail(Map<String, Object> detail) {
        return "tenantId=" + detail.get("tenantId")
                + "，recentWindow=" + detail.get("recentWindowStart") + "~" + detail.get("recentWindowEnd")
                + "，previousWindow=" + detail.get("previousWindowStart") + "~" + detail.get("previousWindowEnd")
                + "，retentionStatus=" + detail.get("retentionStatus")
                + "，reasonCode=" + detail.get("reasonCode")
                + "，recent7ActivityCount=" + detail.get("recent7ActivityCount")
                + "，previous7ActivityCount=" + detail.get("previous7ActivityCount");
    }

    /**
     * 加载留存钻取目标租户，只使用状态参与计算，避免把租户名称或联系人带入钻取结果。
     */
    private Tenant loadTenantForRetentionDetail(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("TenantMapper 未配置");
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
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
