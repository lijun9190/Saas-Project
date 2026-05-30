package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.UsageEventMapper;
import com.aicode.saas.module.crm.model.UsageEvent;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleCsvExporter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台功能使用统计服务，汇总租户功能事件并提供客户成功跟进视图。
 */
@Service
public class PlatformUsageAnalyticsService {
    private final ObjectProvider<UsageEventMapper> usageEventMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;

    /**
     * 注入使用统计依赖，统计输出只包含租户编号、功能编码和聚合次数。
     */
    @Autowired
    public PlatformUsageAnalyticsService(ObjectProvider<UsageEventMapper> usageEventMapperProvider,
                                         ObjectProvider<TenantMapper> tenantMapperProvider) {
        this.usageEventMapperProvider = usageEventMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
    }

    /**
     * 记录租户功能使用事件，不保存业务对象内容、联系人或其他敏感资料。
     */
    public Map<String, Object> recordUsage(Long tenantId, String featureCode, Integer usageCount,
                                           LocalDateTime occurredAt) {
        String normalizedFeatureCode = requiredString(featureCode, "功能编码不能为空");
        int normalizedCount = usageCount == null || usageCount <= 0 ? 1 : usageCount;
        UsageEvent event = new UsageEvent(null, tenantId, normalizedFeatureCode, normalizedCount, occurredAt);
        requireUsageEventMapper().insert(event);
        return row("tenantId", tenantId, "featureCode", normalizedFeatureCode, "usageCount", normalizedCount);
    }

    /**
     * 按租户、功能和日期范围汇总使用量，平台导出和客户成功分析共用同一聚合口径。
     */
    public Map<String, Object> featureUsageSummary(Long tenantId, String featureCode,
                                                   LocalDate startDate, LocalDate endDate) {
        List<UsageEvent> events = requireUsageEventMapper().selectList(new QueryWrapper<UsageEvent>());
        Map<String, UsageBucket> buckets = new LinkedHashMap<>();
        long totalUsageCount = 0L;
        if (events != null) {
            for (UsageEvent event : events) {
                if (!matches(event, tenantId, featureCode, startDate, endDate)) {
                    continue;
                }
                String key = event.getTenantId() + "|" + event.getFeatureCode();
                UsageBucket bucket = buckets.get(key);
                if (bucket == null) {
                    bucket = new UsageBucket(event.getTenantId(), event.getFeatureCode());
                    buckets.put(key, bucket);
                }
                int count = event.getUsageCount() == null ? 0 : event.getUsageCount();
                bucket.usageCount += count;
                totalUsageCount += count;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (UsageBucket bucket : buckets.values()) {
            rows.add(row("tenantId", bucket.tenantId, "featureCode", bucket.featureCode,
                    "usageCount", bucket.usageCount));
        }
        return row("totalUsageCount", totalUsageCount, "usageRows", rows);
    }

    /**
     * 构建客户成功跟进列表，只输出租户编号、使用量和跟进优先级，避免暴露企业联系人。
     */
    public List<Map<String, Object>> customerSuccessRows() {
        List<Tenant> tenants = loadTenants();
        Map<Long, Long> usageByTenant = usageCountByTenant();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Tenant tenant : tenants) {
            Long tenantId = tenant.getId();
            long usageCount = usageByTenant.containsKey(tenantId) ? usageByTenant.get(tenantId) : 0L;
            rows.add(row("tenantId", tenantId, "usageCount", usageCount,
                    "successStage", successStage(usageCount),
                    "followUpPriority", followUpPriority(usageCount)));
        }
        return rows;
    }

    /**
     * 导出功能使用统计，CSV 只包含租户编号、功能编码和汇总次数。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportFeatureUsageSummary(Long tenantId, String featureCode,
                                                         LocalDate startDate, LocalDate endDate) {
        Map<String, Object> summary = featureUsageSummary(tenantId, featureCode, startDate, endDate);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) summary.get("usageRows");
        StringBuilder content = new StringBuilder("租户编号,功能编码,使用次数\n");
        for (Map<String, Object> row : rows) {
            content.append(csvValue(row.get("tenantId"))).append(',')
                    .append(csvValue(row.get("featureCode"))).append(',')
                    .append(csvValue(row.get("usageCount"))).append('\n');
        }
        return row("filename", "platform-feature-usage.csv", "content", content.toString(), "count", rows.size());
    }

    private boolean matches(UsageEvent event, Long tenantId, String featureCode,
                            LocalDate startDate, LocalDate endDate) {
        if (event == null) {
            return false;
        }
        if (tenantId != null && !tenantId.equals(event.getTenantId())) {
            return false;
        }
        if (featureCode != null && !featureCode.trim().isEmpty()
                && !featureCode.trim().equals(event.getFeatureCode())) {
            return false;
        }
        LocalDate occurredDate = event.getOccurredAt() == null ? null : event.getOccurredAt().toLocalDate();
        if (startDate != null && (occurredDate == null || occurredDate.isBefore(startDate))) {
            return false;
        }
        return endDate == null || (occurredDate != null && !occurredDate.isAfter(endDate));
    }

    private Map<Long, Long> usageCountByTenant() {
        List<UsageEvent> events = requireUsageEventMapper().selectList(new QueryWrapper<UsageEvent>());
        Map<Long, Long> usageByTenant = new LinkedHashMap<>();
        if (events != null) {
            for (UsageEvent event : events) {
                if (event == null || event.getTenantId() == null) {
                    continue;
                }
                long count = event.getUsageCount() == null ? 0L : event.getUsageCount();
                usageByTenant.put(event.getTenantId(), usageByTenant.getOrDefault(event.getTenantId(), 0L) + count);
            }
        }
        return usageByTenant;
    }

    private List<Tenant> loadTenants() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Tenant> tenants = mapper.selectList(new QueryWrapper<Tenant>());
        return tenants == null ? new ArrayList<Tenant>() : tenants;
    }

    private String successStage(long usageCount) {
        if (usageCount <= 0) {
            return "silent";
        }
        if (usageCount < 10) {
            return "trial_conversion_watch";
        }
        return "healthy_adoption";
    }

    private String followUpPriority(long usageCount) {
        if (usageCount < 3) {
            return "high";
        }
        if (usageCount < 10) {
            return "medium";
        }
        return "low";
    }

    private String requiredString(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private UsageEventMapper requireUsageEventMapper() {
        UsageEventMapper mapper = usageEventMapperProvider == null ? null : usageEventMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("功能使用统计组件不可用");
        }
        return mapper;
    }

    private String csvValue(Object value) {
        return ConsoleCsvExporter.csvValue(value);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 功能使用聚合桶，按租户和功能编码累计使用次数。
     */
    private static class UsageBucket {
        private final Long tenantId;
        private final String featureCode;
        private long usageCount;

        /**
         * 创建使用聚合桶，桶内不保存任何业务对象明细。
         */
        private UsageBucket(Long tenantId, String featureCode) {
            this.tenantId = tenantId;
            this.featureCode = featureCode;
        }
    }
}
