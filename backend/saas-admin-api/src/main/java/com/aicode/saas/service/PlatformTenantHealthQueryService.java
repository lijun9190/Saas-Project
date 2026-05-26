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
 * 平台租户健康度查询服务，负责租户健康摘要、脱敏 CSV 导出和平台审计。
 */
@Service
public class PlatformTenantHealthQueryService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OrderMapper> orderMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PlatformMetricsQueryService injectedMetricsQueryService;
    private final Supplier<List<Map<String, Object>>> fallbackTenantsSupplier;
    private final Supplier<List<Map<String, Object>>> fallbackOrdersSupplier;

    /**
     * 注入平台指标服务和 Mapper Provider，Spring 场景下真实 Mapper 优先，演示兜底为空列表。
     */
    @Autowired
    public PlatformTenantHealthQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<LeadMapper> leadMapperProvider,
                                            ObjectProvider<OrderMapper> orderMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                            PlatformMetricsQueryService metricsQueryService) {
        this(tenantMapperProvider, customerMapperProvider, leadMapperProvider, orderMapperProvider,
                auditLogMapperProvider, metricsQueryService, ArrayList::new, ArrayList::new);
    }

    /**
     * 直接构造时传入演示兜底 Supplier，兼容控制台服务单元测试直接 new 的场景。
     */
    public PlatformTenantHealthQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                            ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<LeadMapper> leadMapperProvider,
                                            ObjectProvider<OrderMapper> orderMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                            PlatformMetricsQueryService metricsQueryService,
                                            Supplier<List<Map<String, Object>>> fallbackTenantsSupplier,
                                            Supplier<List<Map<String, Object>>> fallbackOrdersSupplier) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.orderMapperProvider = orderMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.injectedMetricsQueryService = metricsQueryService;
        this.fallbackTenantsSupplier = fallbackTenantsSupplier == null ? ArrayList::new : fallbackTenantsSupplier;
        this.fallbackOrdersSupplier = fallbackOrdersSupplier == null ? ArrayList::new : fallbackOrdersSupplier;
    }

    /**
     * 查询平台租户健康度摘要，聚合活跃、风险和待跟进租户，用于公开商用后的运营分析入口。
     */
    public Map<String, Object> platformTenantHealthSummary() {
        return metricsQueryService().platformTenantHealthSummary(
                fallbackTenantsSupplier.get(),
                fallbackOrdersSupplier.get());
    }

    /**
     * 查询平台租户健康度摘要并记录查看审计，审计只保存聚合数量，不记录企业名称或订单明细。
     */
    public Map<String, Object> platformTenantHealthSummary(Long actorUserId) {
        Map<String, Object> summary = platformTenantHealthSummary();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.tenant_health_summary_viewed",
                    "平台查看租户健康度摘要，" + platformTenantHealthSummaryAuditDetail(summary));
        }
        return summary;
    }

    /**
     * 导出平台租户健康度摘要，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformTenantHealthSummary(Long actorUserId) {
        Map<String, Object> summary = platformTenantHealthSummary();
        Object bucketsValue = summary.get("tenantHealthBuckets");
        List<Map<String, Object>> buckets = bucketsValue instanceof List
                ? (List<Map<String, Object>>) bucketsValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-tenant-health-summary.csv",
                "content", platformTenantHealthSummaryExportCsv(buckets),
                "count", buckets.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.tenant_health_summary_exported",
                    "平台导出租户健康度摘要，" + platformTenantHealthSummaryExportAuditDetail(summary));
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
     * 生成租户健康度摘要审计详情，仅记录聚合数量和分桶数量，不记录租户名称、订单号或客户资料。
     */
    private String platformTenantHealthSummaryAuditDetail(Map<String, Object> summary) {
        return "tenantCount=" + summary.get("tenantCount")
                + "，recent7ActiveTenantCount=" + summary.get("recent7ActiveTenantCount")
                + "，riskTenantCount=" + summary.get("riskTenantCount")
                + "，followUpTenantCount=" + summary.get("followUpTenantCount")
                + "，bucketCount=" + listSize(summary.get("tenantHealthBuckets"));
    }

    /**
     * 生成平台租户健康度 CSV，只包含健康分桶枚举和聚合订单数量，不携带订单号或支付流水。
     */
    private String platformTenantHealthSummaryExportCsv(List<Map<String, Object>> buckets) {
        StringBuilder content = new StringBuilder("租户编号,健康状态,原因,最近7天付费订单数,失败订单数\n");
        for (Map<String, Object> bucket : buckets) {
            content.append(csvValue(bucket.get("tenantId"))).append(',')
                    .append(csvValue(bucket.get("healthStatus"))).append(',')
                    .append(csvValue(bucket.get("reasonCode"))).append(',')
                    .append(csvValue(bucket.get("recent7PaidOrderCount"))).append(',')
                    .append(csvValue(bucket.get("failedOrderCount"))).append('\n');
        }
        return content.toString();
    }

    /**
     * 生成平台租户健康度导出审计详情，只记录聚合数量，不写租户名称、订单号或支付凭证。
     */
    private String platformTenantHealthSummaryExportAuditDetail(Map<String, Object> summary) {
        return "tenantCount=" + summary.get("tenantCount")
                + "，recent7ActiveTenantCount=" + summary.get("recent7ActiveTenantCount")
                + "，riskTenantCount=" + summary.get("riskTenantCount")
                + "，followUpTenantCount=" + summary.get("followUpTenantCount")
                + "，bucketCount=" + listSize(summary.get("tenantHealthBuckets"));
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
