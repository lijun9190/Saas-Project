package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台指标聚合支撑服务，承载收入趋势、收入维度和百分比等纯计算口径。
 */
@Service
public class PlatformMetricsAggregationService {

    /**
     * 按最近 7 天聚合已支付收入，优先使用 paidAt，历史数据缺失时用 createdAt 兜底。
     */
    public List<Map<String, Object>> revenueTrend(List<Map<String, Object>> orders) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        Map<LocalDate, TrendBucket> buckets = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            buckets.put(startDate.plusDays(i), new TrendBucket());
        }
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status"))) {
                continue;
            }
            LocalDate orderDate = orderDate(order);
            if (orderDate == null || orderDate.isBefore(startDate) || orderDate.isAfter(today)) {
                continue;
            }
            TrendBucket bucket = buckets.get(orderDate);
            bucket.amountCent += safeLong(order.get("amountCent"));
            bucket.paidOrderCount += 1;
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        for (Map.Entry<LocalDate, TrendBucket> entry : buckets.entrySet()) {
            trend.add(row(
                    "date", entry.getKey().toString(),
                    "amountCent", entry.getValue().amountCent,
                    "paidOrderCount", entry.getValue().paidOrderCount
            ));
        }
        return trend;
    }

    /**
     * 按渠道或套餐聚合已支付订单收入，只输出金额和订单数，避免把支付流水排障字段带到概览接口。
     */
    public List<Map<String, Object>> revenueByDimension(List<Map<String, Object>> orders, String dimensionKey) {
        validateRevenueDimension(dimensionKey);
        Map<String, TrendBucket> buckets = new LinkedHashMap<>();
        for (Map<String, Object> order : orders) {
            if (!"paid".equals(order.get("status"))) {
                continue;
            }
            String dimensionValue = safeText(order.get(dimensionKey), "unknown");
            TrendBucket bucket = buckets.computeIfAbsent(dimensionValue, key -> new TrendBucket());
            bucket.amountCent += safeLong(order.get("amountCent"));
            bucket.paidOrderCount += 1;
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, TrendBucket> entry : buckets.entrySet()) {
            rows.add(row(
                    dimensionKey, entry.getKey(),
                    "amountCent", entry.getValue().amountCent,
                    "paidOrderCount", entry.getValue().paidOrderCount
            ));
        }
        return rows;
    }

    /**
     * 校验平台收入聚合维度，避免调用方把任意字段名透传到统计结果结构中。
     */
    private void validateRevenueDimension(String dimensionKey) {
        if (!"channel".equals(dimensionKey) && !"planCode".equals(dimensionKey)) {
            throw new IllegalArgumentException("不支持的收入统计维度");
        }
    }

    /**
     * 计算订单状态占比，按整数百分比返回，避免平台概览因小数格式产生展示歧义。
     */
    public long ratePercent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0L;
        }
        return Math.round(numerator * 100.0 / denominator);
    }

    /**
     * 解析订单收入归属日期，paidAt 优先用于真实收入口径，历史缺失时回退 createdAt。
     */
    private LocalDate orderDate(Map<String, Object> order) {
        Object paidAt = order.get("paidAt");
        if (paidAt instanceof LocalDateTime) {
            return ((LocalDateTime) paidAt).toLocalDate();
        }
        Object createdAt = order.get("createdAt");
        if (createdAt instanceof LocalDateTime) {
            return ((LocalDateTime) createdAt).toLocalDate();
        }
        return null;
    }

    /**
     * 金额类字段按 long 解析，空值或异常值按 0 处理以保护指标接口稳定性。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        return Long.parseLong(String.valueOf(value));
    }

    /**
     * 文本维度归一化，空白值落入默认分组便于前端稳定展示。
     */
    private String safeText(Object value, String fallback) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return fallback;
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }

    /**
     * 收入聚合桶，内部只保存接口需要输出的金额和订单数。
     */
    private static class TrendBucket {
        private long amountCent;
        private int paidOrderCount;
    }
}
