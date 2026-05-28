package com.aicode.saas.service.support;

/**
 * 控制台 CSV 导出组件，统一处理单元格转义，避免各业务服务重复维护 CSV 细节。
 */
public final class ConsoleCsvExporter {

    private ConsoleCsvExporter() {
    }

    /**
     * 输出 CSV 单元格，统一处理空值、逗号、换行和引号。
     */
    public static String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\n") || text.contains("\r") || text.contains("\"")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
