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
}
