package com.aicode.saas.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 租户导入文件预检服务，负责解析受控 CSV 并基于导入模板生成不落库的预检摘要。
 */
@Service
public class TenantImportPreviewService {
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern DIGITS_PATTERN = Pattern.compile("^\\d+$");
    private static final DateTimeFormatter STANDARD_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectProvider<TenantImportTemplateService> templateServiceProvider;

    /**
     * 注入导入模板服务，预检字段和枚举选项全部来自后端模板白名单。
     */
    @Autowired
    public TenantImportPreviewService(ObjectProvider<TenantImportTemplateService> templateServiceProvider) {
        this.templateServiceProvider = templateServiceProvider;
    }

    /**
     * 预检 CSV 内容，返回表头错误、行级错误和统计摘要，整个过程不写入业务表。
     */
    public Map<String, Object> previewCsv(Long tenantId, String objectType, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        String content = requiredString(body == null ? null : body.get("content"), "导入 CSV 内容不能为空");
        List<CsvRow> rows = parseCsv(content);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }

        Map<String, Object> template = requireTemplateService().template(tenantId, objectType);
        List<ImportField> fields = fields(template);
        Map<String, ImportField> fieldsByCode = fieldsByCode(fields);
        HeaderResolution headerResolution = resolveHeaders(rows.get(0).columns, fields, fieldsByCode,
                body == null ? null : body.get("fieldMapping"));
        PreviewSummary summary = validateRows(rows, headerResolution, fields);

        return row("tenantId", tenantId,
                "objectType", template.get("objectType"),
                "imported", false,
                "summary", row("totalRows", summary.totalRows,
                        "validRows", summary.validRows,
                        "errorRows", summary.errorRows,
                        "skippedRows", summary.skippedRows,
                        "recognizedFields", headerResolution.recognizedFields,
                        "sourceHeaders", headerResolution.sourceHeaders,
                        "targetFields", targetFieldRows(fields),
                        "fieldMappings", headerResolution.fieldMappings,
                        "headerErrors", headerResolution.headerErrors,
                        "rowErrors", summary.rowErrors));
    }

    /**
     * 逐行校验数据行，空行只计入跳过数，非空行按模板必填和字段类型生成行级错误。
     */
    private PreviewSummary validateRows(List<CsvRow> rows, HeaderResolution headerResolution, List<ImportField> fields) {
        PreviewSummary summary = new PreviewSummary();
        for (int i = 1; i < rows.size(); i++) {
            CsvRow row = rows.get(i);
            if (isBlankRow(row.columns)) {
                summary.skippedRows++;
                continue;
            }
            summary.totalRows++;
            List<Map<String, Object>> errors = validateRow(row, headerResolution, fields);
            if (errors.isEmpty()) {
                summary.validRows++;
            } else {
                summary.errorRows++;
                summary.rowErrors.addAll(errors);
            }
        }
        return summary;
    }

    /**
     * 校验单行数据，必填字段即使表头缺失也会报错，类型校验只处理已识别字段。
     */
    private List<Map<String, Object>> validateRow(CsvRow row, HeaderResolution headerResolution, List<ImportField> fields) {
        List<Map<String, Object>> errors = new ArrayList<>();
        for (ImportField field : fields) {
            String value = valueOf(row.columns, headerResolution.indexByField.get(field.fieldCode));
            if (field.required && isBlank(value)) {
                errors.add(rowError(row.lineNumber, field.fieldCode, field.displayName + "不能为空"));
            }
        }
        for (int i = 0; i < headerResolution.fieldsByIndex.size(); i++) {
            ImportField field = headerResolution.fieldsByIndex.get(i);
            if (field == null) {
                continue;
            }
            String value = valueOf(row.columns, i);
            if (isBlank(value)) {
                continue;
            }
            String reason = validateTypedValue(field, value);
            if (reason != null) {
                errors.add(rowError(row.lineNumber, field.fieldCode, reason));
            }
        }
        return errors;
    }

    /**
     * 按字段数据类型执行轻量预检，避免无效枚举、日期和联系方式进入正式导入流程。
     */
    private String validateTypedValue(ImportField field, String value) {
        if ("dictionary".equals(field.dataType)) {
            return field.dictionaryValues.isEmpty() || field.dictionaryValues.contains(value)
                    ? null : "字典值无效，请使用模板中的受控选项";
        }
        if ("stage".equals(field.dataType)) {
            return field.stageValues.isEmpty() || field.stageValues.contains(value)
                    ? null : "阶段值无效，请使用模板中的受控阶段";
        }
        if ("phone".equals(field.dataType) && !PHONE_PATTERN.matcher(value).matches()) {
            return "手机号格式不正确";
        }
        if ("email".equals(field.dataType) && !EMAIL_PATTERN.matcher(value).matches()) {
            return "邮箱格式不正确";
        }
        if ("user_id".equals(field.dataType) && !DIGITS_PATTERN.matcher(value).matches()) {
            return "用户编号格式不正确";
        }
        if ("amount_cent".equals(field.dataType) && !DIGITS_PATTERN.matcher(value).matches()) {
            return "金额格式不正确";
        }
        if ("date".equals(field.dataType) && !isDate(value)) {
            return "日期格式不正确";
        }
        if ("datetime".equals(field.dataType) && !isDateTime(value)) {
            return "日期时间格式不正确";
        }
        return null;
    }

    /**
     * 解析和识别表头，支持前端显式字段映射，也支持按展示名或字段编码自动匹配。
     */
    private HeaderResolution resolveHeaders(List<String> headers, List<ImportField> fields,
                                            Map<String, ImportField> fieldsByCode, Object mappingValue) {
        Map<String, String> fieldMapping = TenantImportFieldMappingSupport.normalizeFieldMapping(
                headers, fieldsByCode.keySet(), mappingValue);
        Map<String, ImportField> fieldsByDisplayName = fieldsByDisplayName(fields);
        HeaderResolution resolution = new HeaderResolution();
        for (int i = 0; i < headers.size(); i++) {
            String header = optionalString(headers.get(i));
            String displayHeader = header == null ? "" : header;
            ImportField field = fieldByHeader(header, fieldMapping, fieldsByCode, fieldsByDisplayName);
            resolution.sourceHeaders.add(displayHeader);
            resolution.fieldsByIndex.add(field);
            if (field == null) {
                String reason = "表头未识别，请确认字段映射或导入模板";
                resolution.headerErrors.add(row("index", i, "header", displayHeader,
                        "sourceHeader", displayHeader, "reason", reason));
                resolution.fieldMappings.add(fieldMappingRow(i, displayHeader, null, "unmatched", reason));
                continue;
            }
            resolution.fieldMappings.add(fieldMappingRow(i, displayHeader, field, "matched", null));
            if (!resolution.indexByField.containsKey(field.fieldCode)) {
                resolution.indexByField.put(field.fieldCode, i);
            }
            if (!resolution.recognizedFields.contains(field.fieldCode)) {
                resolution.recognizedFields.add(field.fieldCode);
            }
        }
        return resolution;
    }

    /**
     * 根据显式映射、展示名和字段编码查找表头对应的模板字段。
     */
    private ImportField fieldByHeader(String header, Map<String, String> fieldMapping,
                                      Map<String, ImportField> fieldsByCode,
                                      Map<String, ImportField> fieldsByDisplayName) {
        if (header == null) {
            return null;
        }
        String mappedField = fieldMapping.get(header);
        if (mappedField != null) {
            return fieldsByCode.get(mappedField);
        }
        ImportField field = fieldsByDisplayName.get(header);
        if (field != null) {
            return field;
        }
        return fieldsByCode.get(header);
    }

    /**
     * 将模板字段列表转换为预检内部字段定义，保留字典和阶段的受控编码集合。
     */
    @SuppressWarnings("unchecked")
    private List<ImportField> fields(Map<String, Object> template) {
        Object fieldsValue = template == null ? null : template.get("fields");
        if (!(fieldsValue instanceof List)) {
            throw new IllegalArgumentException("导入模板字段不能为空");
        }
        List<ImportField> fields = new ArrayList<>();
        for (Object fieldValue : (List<Object>) fieldsValue) {
            if (!(fieldValue instanceof Map)) {
                continue;
            }
            Map<String, Object> field = (Map<String, Object>) fieldValue;
            fields.add(new ImportField(requiredString(field.get("fieldCode"), "导入字段编码不能为空"),
                    requiredString(field.get("displayName"), "导入字段名称不能为空"),
                    Boolean.TRUE.equals(field.get("required")),
                    requiredString(field.get("dataType"), "导入字段类型不能为空"),
                    optionalString(field.get("dictionaryType")),
                    optionalString(field.get("stageGroup")),
                    options(field),
                    codeSet(field.get("dictionaryItems"), "itemCode"),
                    codeSet(field.get("stageOptions"), "stageCode")));
        }
        return fields;
    }

    /**
     * 构造模板目标字段列表，供前端可视化映射面板展示可选目标字段。
     */
    private List<Map<String, Object>> targetFieldRows(List<ImportField> fields) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ImportField field : fields) {
            rows.add(targetFieldRow(field));
        }
        return rows;
    }

    /**
     * 构造目标字段元数据，统一字典和阶段选项字段名，降低前端分支判断。
     */
    private Map<String, Object> targetFieldRow(ImportField field) {
        return row("fieldCode", field.fieldCode,
                "displayName", field.displayName,
                "required", field.required,
                "dataType", field.dataType,
                "dictionaryType", field.dictionaryType,
                "stageGroup", field.stageGroup,
                "options", field.options);
    }

    /**
     * 构造单列表头到目标字段的可视化映射状态，未知列也必须保留在列表中。
     */
    private Map<String, Object> fieldMappingRow(int index, String sourceHeader, ImportField field,
                                                String status, String reason) {
        return row("index", index,
                "sourceHeader", sourceHeader,
                "targetField", field == null ? null : field.fieldCode,
                "targetDisplayName", field == null ? null : field.displayName,
                "required", field != null && field.required,
                "dataType", field == null ? null : field.dataType,
                "dictionaryType", field == null ? null : field.dictionaryType,
                "stageGroup", field == null ? null : field.stageGroup,
                "options", field == null ? Collections.emptyList() : field.options,
                "status", status,
                "reason", reason);
    }

    /**
     * 根据字段类型选择可视化映射要展示的受控选项。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> options(Map<String, Object> field) {
        Object rowsValue = field.get("dictionaryType") == null ? field.get("stageOptions") : field.get("dictionaryItems");
        List<Map<String, Object>> rows = new ArrayList<>();
        if (!(rowsValue instanceof List)) {
            return rows;
        }
        for (Object rowValue : (List<Object>) rowsValue) {
            if (rowValue instanceof Map) {
                rows.add(new LinkedHashMap<>((Map<String, Object>) rowValue));
            }
        }
        return rows;
    }

    /**
     * 从模板枚举列表中提取受控编码，后续校验只对编码集合做精确匹配。
     */
    @SuppressWarnings("unchecked")
    private Set<String> codeSet(Object rowsValue, String codeKey) {
        Set<String> codes = new LinkedHashSet<>();
        if (!(rowsValue instanceof List)) {
            return codes;
        }
        for (Object rowValue : (List<Object>) rowsValue) {
            if (rowValue instanceof Map) {
                String code = optionalString(((Map<String, Object>) rowValue).get(codeKey));
                if (code != null) {
                    codes.add(code);
                }
            }
        }
        return codes;
    }

    /**
     * 解析 CSV 文本，支持双引号包裹字段、逗号、换行和双引号转义。
     */
    private List<CsvRow> parseCsv(String content) {
        List<CsvRow> rows = new ArrayList<>();
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        int currentLine = 1;
        int rowLine = 1;
        boolean endedWithLineBreak = false;

        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < content.length() && content.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
                endedWithLineBreak = false;
                continue;
            }
            if (ch == ',' && !inQuotes) {
                columns.add(current.toString().trim());
                current.setLength(0);
                endedWithLineBreak = false;
                continue;
            }
            if ((ch == '\n' || ch == '\r') && !inQuotes) {
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                columns.add(current.toString().trim());
                rows.add(new CsvRow(rowLine, columns));
                columns = new ArrayList<>();
                current.setLength(0);
                currentLine++;
                rowLine = currentLine;
                endedWithLineBreak = true;
                continue;
            }
            if ((ch == '\n' || ch == '\r') && inQuotes) {
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                current.append('\n');
                currentLine++;
                endedWithLineBreak = false;
                continue;
            }
            current.append(ch);
            endedWithLineBreak = false;
        }
        if (inQuotes) {
            throw new IllegalArgumentException("CSV格式不正确，请检查文件格式");
        }
        if (!endedWithLineBreak || current.length() > 0 || !columns.isEmpty()) {
            columns.add(current.toString().trim());
            rows.add(new CsvRow(rowLine, columns));
        }
        return rows;
    }

    /**
     * 判断字符串是否符合 yyyy-MM-dd 日期格式。
     */
    private boolean isDate(String value) {
        try {
            LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
            return true;
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    /**
     * 判断字符串是否符合受控日期时间格式，兼容空格分隔和 ISO 本地日期时间。
     */
    private boolean isDateTime(String value) {
        try {
            LocalDateTime.parse(value, STANDARD_DATE_TIME);
            return true;
        } catch (DateTimeParseException ex) {
            try {
                LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                return true;
            } catch (DateTimeParseException nested) {
                return false;
            }
        }
    }

    /**
     * 按字段编码构造查找表，用于映射校验和字段定位。
     */
    private Map<String, ImportField> fieldsByCode(List<ImportField> fields) {
        Map<String, ImportField> result = new LinkedHashMap<>();
        for (ImportField field : fields) {
            result.put(field.fieldCode, field);
        }
        return result;
    }

    /**
     * 按字段展示名构造查找表，用于无显式映射时识别中文表头。
     */
    private Map<String, ImportField> fieldsByDisplayName(List<ImportField> fields) {
        Map<String, ImportField> result = new LinkedHashMap<>();
        for (ImportField field : fields) {
            result.put(field.displayName, field);
        }
        return result;
    }

    /**
     * 从列集合中按下标读取值，下标缺失时按空值处理。
     */
    private String valueOf(List<String> columns, Integer index) {
        if (index == null || index < 0 || index >= columns.size()) {
            return null;
        }
        return optionalString(columns.get(index));
    }

    /**
     * 判断整行是否没有任何业务字段值。
     */
    private boolean isBlankRow(List<String> columns) {
        for (String column : columns) {
            if (!isBlank(column)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 创建行级错误，保持前端导入中心可稳定读取行号、字段和原因。
     */
    private Map<String, Object> rowError(int lineNumber, String fieldCode, String reason) {
        return row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason);
    }

    /**
     * 获取模板服务，未注入时返回明确中文错误，避免预检绕过字段白名单。
     */
    private TenantImportTemplateService requireTemplateService() {
        TenantImportTemplateService service = templateServiceProvider == null ? null : templateServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入模板服务不可用");
        }
        return service;
    }

    /**
     * 校验正整数参数，预检必须绑定可信租户编号。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填字符串参数，统一清理空白并返回中文错误。
     */
    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选字符串参数，空白统一视为没有填写。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 判断字符串是否为空白。
     */
    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * 构造接口返回 Map，保持预检输出结构稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * CSV 行数据，记录源文件行号便于行级错误回显。
     */
    private static class CsvRow {
        private final int lineNumber;
        private final List<String> columns;

        /**
         * 创建 CSV 行数据，列集合按源文件顺序保存。
         */
        private CsvRow(int lineNumber, List<String> columns) {
            this.lineNumber = lineNumber;
            this.columns = columns;
        }
    }

    /**
     * 表头识别结果，保存列到字段、字段到首个列下标以及表头错误。
     */
    private static class HeaderResolution {
        private final List<ImportField> fieldsByIndex = new ArrayList<>();
        private final Map<String, Integer> indexByField = new LinkedHashMap<>();
        private final List<String> recognizedFields = new ArrayList<>();
        private final List<String> sourceHeaders = new ArrayList<>();
        private final List<Map<String, Object>> fieldMappings = new ArrayList<>();
        private final List<Map<String, Object>> headerErrors = new ArrayList<>();
    }

    /**
     * 预检统计摘要，记录有效行、错误行、跳过行和行级错误。
     */
    private static class PreviewSummary {
        private int totalRows;
        private int validRows;
        private int errorRows;
        private int skippedRows;
        private final List<Map<String, Object>> rowErrors = new ArrayList<>();
    }

    /**
     * 导入字段定义，包含模板字段编码、展示名、必填标记、类型以及受控枚举编码。
     */
    private static class ImportField {
        private final String fieldCode;
        private final String displayName;
        private final boolean required;
        private final String dataType;
        private final String dictionaryType;
        private final String stageGroup;
        private final List<Map<String, Object>> options;
        private final Set<String> dictionaryValues;
        private final Set<String> stageValues;

        /**
         * 创建预检字段定义，字典和阶段集合用于服务端枚举校验。
         */
        private ImportField(String fieldCode, String displayName, boolean required, String dataType,
                            String dictionaryType, String stageGroup, List<Map<String, Object>> options,
                            Set<String> dictionaryValues, Set<String> stageValues) {
            this.fieldCode = fieldCode;
            this.displayName = displayName;
            this.required = required;
            this.dataType = dataType;
            this.dictionaryType = dictionaryType;
            this.stageGroup = stageGroup;
            this.options = options;
            this.dictionaryValues = dictionaryValues;
            this.stageValues = stageValues;
        }
    }
}
