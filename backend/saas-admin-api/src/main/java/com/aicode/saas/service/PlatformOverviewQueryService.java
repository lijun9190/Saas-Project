package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.security.SecurityUsers;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 平台概览查询服务，负责平台概览查看审计、脱敏导出和导出审计。
 */
@Service
public class PlatformOverviewQueryService {
    private final SecurityUsers securityUsers;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入审计 Mapper，用于记录平台运营查看和导出聚合概览的关键操作。
     */
    @Autowired
    public PlatformOverviewQueryService(SecurityUsers securityUsers,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.securityUsers = securityUsers;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询平台运营概览并记录查看审计，审计只保存聚合数量摘要，避免将租户、订单或客户明细二次写入日志。
     */
    public Map<String, Object> platformOverview(Long actorUserId, Supplier<Map<String, Object>> overviewSupplier) {
        Map<String, Object> overview = overviewSupplier.get();
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.overview_viewed",
                    "平台查看概览统计，" + platformOverviewAuditSummary(overview));
        }
        return overview;
    }

    /**
     * 导出平台概览统计，复用服务端聚合结果生成脱敏 CSV，并记录平台导出审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exportPlatformOverview(Long actorUserId,
                                                      Supplier<Map<String, Object>> overviewSupplier) {
        Map<String, Object> overview = overviewSupplier.get();
        Object channelValue = overview.get("revenueByChannel");
        Object planValue = overview.get("revenueByPlan");
        Object trendValue = overview.get("revenueTrend");
        List<Map<String, Object>> revenueByChannel = channelValue instanceof List
                ? (List<Map<String, Object>>) channelValue : Collections.emptyList();
        List<Map<String, Object>> revenueByPlan = planValue instanceof List
                ? (List<Map<String, Object>>) planValue : Collections.emptyList();
        List<Map<String, Object>> revenueTrend = trendValue instanceof List
                ? (List<Map<String, Object>>) trendValue : Collections.emptyList();
        Map<String, Object> result = row(
                "filename", "platform-overview.csv",
                "content", platformOverviewExportCsv(overview, revenueByChannel, revenueByPlan, revenueTrend),
                "count", revenueTrend.size()
        );
        if (actorUserId != null) {
            writePlatformAuditLog(actorUserId, "platform.overview_exported",
                    "平台导出概览统计，" + platformOverviewAuditSummary(overview));
        }
        return result;
    }

    /**
     * 生成平台概览查看审计摘要，仅记录数量和列表长度，不记录租户名称、订单号、客户资料或支付流水。
     */
    private String platformOverviewAuditSummary(Map<String, Object> overview) {
        return "tenantCount=" + overview.get("tenantCount")
                + "，paidOrderCount=" + overview.get("paidOrderCount")
                + "，pendingOrderCount=" + overview.get("pendingOrderCount")
                + "，failedOrderCount=" + overview.get("failedOrderCount")
                + "，leadCount=" + overview.get("leadCount")
                + "，revenueByChannelCount=" + listSize(overview.get("revenueByChannel"))
                + "，revenueByPlanCount=" + listSize(overview.get("revenueByPlan"))
                + "，revenueTrendDays=" + listSize(overview.get("revenueTrend"));
    }

    /**
     * 生成平台概览 CSV，只输出聚合指标、收入维度和趋势分桶，避免导出租户名称或订单明细。
     */
    private String platformOverviewExportCsv(Map<String, Object> overview,
                                             List<Map<String, Object>> revenueByChannel,
                                             List<Map<String, Object>> revenueByPlan,
                                             List<Map<String, Object>> revenueTrend) {
        StringBuilder content = new StringBuilder("指标,数值\n");
        content.append("租户数,").append(csvValue(overview.get("tenantCount"))).append('\n')
                .append("活跃租户数,").append(csvValue(overview.get("activeTenantCount"))).append('\n')
                .append("已支付订单数,").append(csvValue(overview.get("paidOrderCount"))).append('\n')
                .append("待支付订单数,").append(csvValue(overview.get("pendingOrderCount"))).append('\n')
                .append("失败订单数,").append(csvValue(overview.get("failedOrderCount"))).append('\n')
                .append("收入金额分,").append(csvValue(overview.get("revenueCent"))).append('\n')
                .append("线索数,").append(csvValue(overview.get("leadCount"))).append('\n');
        content.append("收入渠道,金额分,已支付订单数\n");
        for (Map<String, Object> row : revenueByChannel) {
            content.append(csvValue(row.get("channel"))).append(',')
                    .append(csvValue(row.get("amountCent"))).append(',')
                    .append(csvValue(row.get("paidOrderCount"))).append('\n');
        }
        content.append("收入套餐,金额分,已支付订单数\n");
        for (Map<String, Object> row : revenueByPlan) {
            content.append(csvValue(row.get("planCode"))).append(',')
                    .append(csvValue(row.get("amountCent"))).append(',')
                    .append(csvValue(row.get("paidOrderCount"))).append('\n');
        }
        content.append("收入趋势日期,金额分,已支付订单数\n");
        for (Map<String, Object> row : revenueTrend) {
            content.append(csvValue(row.get("date"))).append(',')
                    .append(csvValue(row.get("amountCent"))).append(',')
                    .append(csvValue(row.get("paidOrderCount"))).append('\n');
        }
        return content.toString();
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
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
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
}
