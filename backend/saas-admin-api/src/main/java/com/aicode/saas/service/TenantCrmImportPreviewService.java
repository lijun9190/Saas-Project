package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRM 导入预览服务，解析客户、联系人和商机 CSV 并返回不会落库的预检摘要。
 */
@Service
public class TenantCrmImportPreviewService {

    /**
     * 预览指定 CRM 对象导入结果，只解析内容和错误，不写数据库、不消耗容量。
     */
    public Map<String, Object> previewImport(Long tenantId, String objectType, Map<String, Object> body) {
        String normalizedType = normalizeObjectType(objectType);
        String content = stringValue(body == null ? null : body.get("content"), "导入 CSV 内容不能为空");
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        List<String> headers = csvColumns(lines.get(0));
        List<String> requiredFields = requiredFields(normalizedType);
        List<String> recognizedFields = recognizedFields(headers, body == null ? null : body.get("fieldMapping"));
        int createdCount = 0;
        List<Map<String, Object>> errors = new ArrayList<>();
        int skippedCount = 0;
        for (int i = 1; i < lines.size(); i++) {
            List<String> columns = csvColumns(lines.get(i));
            if (isBlankCsvRow(columns)) {
                skippedCount++;
                continue;
            }
            List<String> rowErrors = validateRequiredFields(headers, columns, requiredFields);
            if (rowErrors.isEmpty()) {
                createdCount++;
            } else {
                errors.add(row("lineNumber", i + 1, "reason", String.join("；", rowErrors)));
            }
        }
        return row("tenantId", tenantId, "objectType", normalizedType, "imported", false,
                "summary", row("createdCount", createdCount, "errorCount", errors.size(),
                        "skippedCount", skippedCount, "errors", errors,
                        "recognizedFields", recognizedFields, "conflictCount", 0));
    }

    /**
     * 将错误行摘要导出为 CSV，前端可直接下载给运营人员修正。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> importErrorsCsv(Long tenantId, Map<String, Object> body) {
        Object errorsValue = body == null ? null : body.get("errors");
        List<Map<String, Object>> errors = errorsValue instanceof List
                ? (List<Map<String, Object>>) errorsValue : new ArrayList<Map<String, Object>>();
        StringBuilder content = new StringBuilder("原始行号,错误原因,处理建议\n");
        for (Map<String, Object> error : errors) {
            content.append(csvValue(error.get("lineNumber"))).append(',')
                    .append(csvValue(error.get("reason"))).append(',')
                    .append(csvValue("修正源文件后重新预览")).append('\n');
        }
        return row("tenantId", tenantId, "filename", "import-errors-" + tenantId + ".csv",
                "content", content.toString(), "count", errors.size());
    }

    private List<String> validateRequiredFields(List<String> headers, List<String> columns, List<String> requiredFields) {
        List<String> errors = new ArrayList<>();
        for (String requiredField : requiredFields) {
            int index = fieldIndex(headers, requiredField);
            String value = index >= 0 && index < columns.size() ? optionalString(columns.get(index)) : null;
            if (value == null) {
                errors.add(requiredFieldName(requiredField) + "不能为空");
            }
        }
        return errors;
    }

    private int fieldIndex(List<String> headers, String field) {
        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i);
            if (field.equals(header) || field.equals(canonicalField(header))) {
                return i;
            }
        }
        return -1;
    }

    @SuppressWarnings("unchecked")
    private List<String> recognizedFields(List<String> headers, Object mappingValue) {
        Map<String, String> mapping = mappingValue instanceof Map
                ? (Map<String, String>) mappingValue : new LinkedHashMap<String, String>();
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            String mapped = null;
            for (Map.Entry<String, String> entry : mapping.entrySet()) {
                if (header.equals(entry.getValue())) {
                    mapped = entry.getKey();
                    break;
                }
            }
            String field = mapped == null ? canonicalField(header) : mapped;
            if (field != null && !fields.contains(field)) {
                fields.add(field);
            }
        }
        return fields;
    }

    private List<String> requiredFields(String objectType) {
        List<String> fields = new ArrayList<>();
        if ("customer".equals(objectType)) {
            fields.add("name");
            fields.add("contactName");
        } else if ("contact".equals(objectType)) {
            fields.add("customerId");
            fields.add("name");
        } else {
            fields.add("customerId");
            fields.add("name");
            fields.add("amountCent");
        }
        return fields;
    }

    private String canonicalField(String header) {
        String text = optionalString(header);
        if (text == null) {
            return null;
        }
        if ("客户名称".equals(text) || "商机名称".equals(text) || "联系人姓名".equals(text) || "name".equalsIgnoreCase(text)) {
            return "name";
        }
        if ("联系人".equals(text) || "contactName".equalsIgnoreCase(text)) {
            return "contactName";
        }
        if ("客户ID".equals(text) || "customerId".equalsIgnoreCase(text)) {
            return "customerId";
        }
        if ("金额".equals(text) || "amountCent".equalsIgnoreCase(text)) {
            return "amountCent";
        }
        if ("电话".equals(text) || "phone".equalsIgnoreCase(text)) {
            return "phone";
        }
        return text;
    }

    private String requiredFieldName(String field) {
        if ("name".equals(field)) {
            return "名称";
        }
        if ("contactName".equals(field)) {
            return "联系人";
        }
        if ("customerId".equals(field)) {
            return "客户ID";
        }
        if ("amountCent".equals(field)) {
            return "金额";
        }
        return field;
    }

    private String normalizeObjectType(String objectType) {
        if ("customer".equals(objectType) || "contact".equals(objectType) || "opportunity".equals(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("导入对象类型无效");
    }

    private List<String> csvLines(String content) {
        List<String> lines = new ArrayList<>();
        for (String line : content.split("\\r?\\n")) {
            if (!line.trim().isEmpty()) {
                lines.add(line);
            }
        }
        return lines;
    }

    private List<String> csvColumns(String line) {
        List<String> columns = new ArrayList<>();
        for (String column : line.split(",", -1)) {
            columns.add(column.trim());
        }
        return columns;
    }

    private boolean isBlankCsvRow(List<String> columns) {
        for (String column : columns) {
            if (optionalString(column) != null) {
                return false;
            }
        }
        return true;
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value);
    }

    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        return text.contains(",") || text.contains("\"") || text.contains("\n")
                ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
