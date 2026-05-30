package com.aicode.saas;

import com.aicode.saas.service.support.ConsoleCsvExporter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 控制台 CSV 导出组件测试，验证共享转义规则能被平台和租户导出能力复用。
 */
class ConsoleCsvExporterTest {

    /**
     * 验证普通值、空值、逗号、换行、回车和引号按 CSV 规则稳定输出。
     */
    @Test
    void shouldEscapeCsvCellValues() {
        assertEquals("", ConsoleCsvExporter.csvValue(null));
        assertEquals("active", ConsoleCsvExporter.csvValue("active"));
        assertEquals("\"a,b\"", ConsoleCsvExporter.csvValue("a,b"));
        assertEquals("\"a\nb\"", ConsoleCsvExporter.csvValue("a\nb"));
        assertEquals("\"a\rb\"", ConsoleCsvExporter.csvValue("a\rb"));
        assertEquals("\"a\"\"b\"", ConsoleCsvExporter.csvValue("a\"b"));
    }

    /**
     * 验证报表导出会带 BOM、筛选条件、生成时间、操作者和指标口径，敏感字段只输出脱敏值。
     */
    @Test
    void shouldBuildReportCsvWithMetadataAndMaskedCells() {
        String csv = ConsoleCsvExporter.reportCsv("经营报表", "2026-05-01 至 2026-05-31",
                "管理员", java.util.Arrays.asList("赢单金额=状态为 won 的商机金额汇总"),
                java.util.Arrays.asList("客户", "手机"),
                java.util.Collections.singletonList(java.util.Arrays.asList("上海样例客户", "138****5678")));

        org.junit.jupiter.api.Assertions.assertTrue(csv.startsWith("\uFEFF"));
        org.junit.jupiter.api.Assertions.assertTrue(csv.contains("报表名称,经营报表"));
        org.junit.jupiter.api.Assertions.assertTrue(csv.contains("筛选条件,2026-05-01 至 2026-05-31"));
        org.junit.jupiter.api.Assertions.assertTrue(csv.contains("生成时间,"));
        org.junit.jupiter.api.Assertions.assertTrue(csv.contains("操作者,管理员"));
        org.junit.jupiter.api.Assertions.assertTrue(csv.contains("指标口径,赢单金额=状态为 won 的商机金额汇总"));
        org.junit.jupiter.api.Assertions.assertTrue(csv.contains("上海样例客户,138****5678"));
        org.junit.jupiter.api.Assertions.assertFalse(csv.contains("13812345678"));
    }
}
