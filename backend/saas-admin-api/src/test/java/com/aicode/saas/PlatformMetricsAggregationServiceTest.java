package com.aicode.saas;

import com.aicode.saas.service.PlatformMetricsAggregationService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 平台指标聚合支撑服务测试，验证低耦合收入统计从平台指标查询入口中拆出。
 */
class PlatformMetricsAggregationServiceTest {

    /**
     * 验证最近七天收入趋势只统计已支付订单，并优先使用支付时间作为收入口径。
     */
    @Test
    void shouldBuildRecentSevenDayRevenueTrendFromPaidOrders() {
        PlatformMetricsAggregationService service = new PlatformMetricsAggregationService();
        LocalDateTime todayPaidAt = LocalDateTime.now().withHour(10);
        LocalDateTime yesterdayPaidAt = LocalDateTime.now().minusDays(1).withHour(11);

        List<Map<String, Object>> trend = service.revenueTrend(Arrays.asList(
                row("status", "paid", "amountCent", 1000L, "paidAt", todayPaidAt),
                row("status", "paid", "amountCent", 2300L, "paidAt", yesterdayPaidAt),
                row("status", "failed", "amountCent", 9000L, "paidAt", todayPaidAt),
                row("status", "paid", "amountCent", 800L, "createdAt", LocalDateTime.now().minusDays(10))
        ));

        assertEquals(7, trend.size());
        assertEquals(todayPaidAt.toLocalDate().toString(), trend.get(6).get("date"));
        assertEquals(1000L, trend.get(6).get("amountCent"));
        assertEquals(1, trend.get(6).get("paidOrderCount"));
        assertEquals(yesterdayPaidAt.toLocalDate().toString(), trend.get(5).get("date"));
        assertEquals(2300L, trend.get(5).get("amountCent"));
    }

    /**
     * 验证收入维度聚合只输出已支付订单金额和数量，空维度归入 unknown。
     */
    @Test
    void shouldGroupPaidRevenueByDimensionAndCalculateRate() {
        PlatformMetricsAggregationService service = new PlatformMetricsAggregationService();

        List<Map<String, Object>> rows = service.revenueByDimension(Arrays.asList(
                row("status", "paid", "amountCent", 1200L, "channel", "wechat"),
                row("status", "paid", "amountCent", 800L, "channel", "wechat"),
                row("status", "paid", "amountCent", 500L, "channel", ""),
                row("status", "pending", "amountCent", 700L, "channel", "wechat")
        ), "channel");

        assertEquals(2, rows.size());
        assertEquals("wechat", rows.get(0).get("channel"));
        assertEquals(2000L, rows.get(0).get("amountCent"));
        assertEquals(2, rows.get(0).get("paidOrderCount"));
        assertEquals("unknown", rows.get(1).get("channel"));
        assertEquals(500L, rows.get(1).get("amountCent"));
        assertEquals(33L, service.ratePercent(1, 3));
        assertEquals(0L, service.ratePercent(1, 0));
    }

    /**
     * 验证收入维度只能使用平台概览允许的白名单字段，避免调用方把任意字段作为聚合键。
     */
    @Test
    void shouldRejectUnsupportedRevenueDimension() {
        PlatformMetricsAggregationService service = new PlatformMetricsAggregationService();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.revenueByDimension(java.util.Collections.emptyList(), "amountCent;drop"));

        assertEquals("不支持的收入统计维度", exception.getMessage());
    }

    private static Map<String, Object> row(Object... values) {
        java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
