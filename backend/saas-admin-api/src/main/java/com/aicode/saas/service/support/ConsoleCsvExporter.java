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

    /**
     * 生成带报表元数据的 CSV 文本，统一写入筛选范围、生成时间、操作者和指标口径。
     */
    public static String reportCsv(String reportName, String scopeDescription, String operatorName,
                                   java.util.List<String> metricDefinitions,
                                   java.util.List<String> headers,
                                   java.util.List<? extends java.util.List<?>> rows) {
        StringBuilder builder = new StringBuilder("\uFEFF");
        appendPair(builder, "报表名称", reportName);
        appendPair(builder, "筛选条件", scopeDescription);
        appendPair(builder, "生成时间", java.time.LocalDateTime.now().toString());
        appendPair(builder, "操作者", operatorName);
        java.util.List<String> definitions = metricDefinitions == null
                ? java.util.Collections.<String>emptyList() : metricDefinitions;
        appendPair(builder, "指标口径", String.join("；", definitions));
        builder.append('\n');
        appendLine(builder, headers);
        if (rows != null) {
            for (java.util.List<?> row : rows) {
                appendLine(builder, row);
            }
        }
        return builder.toString();
    }

    /**
     * 写入 CSV 元数据键值行，键和值都复用标准单元格转义规则。
     */
    private static void appendPair(StringBuilder builder, String key, Object value) {
        builder.append(csvValue(key)).append(',').append(csvValue(value)).append('\n');
    }

    /**
     * 写入一行 CSV 数据，避免业务层自行拼接导致逗号、换行或引号破坏格式。
     */
    private static void appendLine(StringBuilder builder, java.util.List<?> values) {
        if (values == null) {
            builder.append('\n');
            return;
        }
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(csvValue(values.get(i)));
        }
        builder.append('\n');
    }
}
