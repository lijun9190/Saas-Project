package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户联系人导入服务，负责联系人 CSV 的客户关联、去重预检和按范围正式导入。
 */
@Service
public class TenantContactImportService {
    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;

    /**
     * 注入联系人导入依赖，客户和联系人 Mapper 均用于当前租户内校验和写入。
     */
    @Autowired
    public TenantContactImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                      ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<ContactMapper> contactMapperProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
    }

    /**
     * 预检联系人 CSV，叠加客户关联、同客户下联系人去重和成员数据范围校验，不写联系人表。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewContacts(Long tenantId, Long currentUserId, String roleCode,
                                               Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(currentUserId, "当前用户不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "contact", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<ContactImportRow> rows = parseRows(input);
        List<Map<String, Object>> rowErrors = suppressCustomerNameRequiredWhenCustomerNoPresent(
                copyRows(baseSummary.get("rowErrors")), rows);
        ContactImportContext context = contactImportContext(tenantId);
        ContactImportValidation validation = validateRows(tenantId, currentUserId, roleCode, rows, context);
        rowErrors.addAll(validation.rowErrors);

        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRowCount(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("duplicateRows", validation.duplicateLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "contact", "imported", false, "summary", summary);
    }

    /**
     * 正式导入联系人 CSV，只写入已关联客户、通过范围校验且非重复的联系人。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importContacts(Long tenantId, Long actorUserId, String roleCode,
                                              Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作者不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> preview = previewContacts(tenantId, actorUserId, roleCode, input);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> rowErrors = copyRows(summary.get("rowErrors"));
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(rowErrors);
        List<ContactImportRow> rows = parseRows(input);
        ContactImportContext context = contactImportContext(tenantId);
        int createdCount = 0;
        int skippedDuplicateCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();

        for (ContactImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            List<Map<String, Object>> errors = errorsByLine.get(row.lineNumber);
            if (errors != null && !errors.isEmpty()) {
                if (onlyDuplicateErrors(errors)) {
                    skippedDuplicateCount++;
                } else {
                    errorRows++;
                }
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            Contact contact = contactFromRow(tenantId, customer.getId(), row);
            requireContactMapper().insert(contact);
            createdRecords.add(createdRecord("contact", contact.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "contact", "imported", true,
                "createdCount", createdCount,
                "skippedDuplicateCount", skippedDuplicateCount,
                "errorRows", errorRows,
                "createdRecords", createdRecords,
                "rowErrors", rowErrors);
    }

    /**
     * 记录本次导入新建联系人标识，后续回滚预览按批次摘要定位受影响对象。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 对每行联系人执行客户关联、数据范围和去重校验。
     */
    private ContactImportValidation validateRows(Long tenantId, Long currentUserId, String roleCode,
                                                 List<ContactImportRow> rows, ContactImportContext context) {
        ContactImportValidation validation = new ContactImportValidation();
        Map<Long, Set<String>> seenNames = new LinkedHashMap<>();
        Map<Long, Set<String>> seenPhones = new LinkedHashMap<>();
        Map<Long, Set<String>> seenEmails = new LinkedHashMap<>();
        for (ContactImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            if (customer == null) {
                validation.addError(row.lineNumber, customerFieldForError(row), "客户不存在或无法唯一关联");
                continue;
            }
            if (!canWriteCustomer(customer, currentUserId, roleCode)) {
                validation.addError(row.lineNumber, "customerNo", "无权为该客户导入联系人");
                continue;
            }
            validateDuplicate(row, customer.getId(), "name", "联系人重复", context.namesByCustomerId,
                    seenNames, validation);
            validateDuplicate(row, customer.getId(), "phone", "手机号重复，存在重复联系人", context.phonesByCustomerId,
                    seenPhones, validation);
            validateDuplicate(row, customer.getId(), "email", "邮箱重复，存在重复联系人", context.emailsByCustomerId,
                    seenEmails, validation);
        }
        return validation;
    }

    /**
     * 校验同一客户下的单个联系人重复维度。
     */
    private void validateDuplicate(ContactImportRow row, Long customerId, String fieldCode, String reason,
                                   Map<Long, Set<String>> existingValues,
                                   Map<Long, Set<String>> seenValues,
                                   ContactImportValidation validation) {
        String value = normalizedDuplicateValue(fieldCode, row.value(fieldCode));
        if (value == null) {
            return;
        }
        Set<String> existing = existingValues.containsKey(customerId)
                ? existingValues.get(customerId) : Collections.<String>emptySet();
        Set<String> seen = seenValues.get(customerId);
        if (seen == null) {
            seen = new LinkedHashSet<>();
            seenValues.put(customerId, seen);
        }
        if (existing.contains(value) || seen.contains(value)) {
            validation.addDuplicate(row.lineNumber, fieldCode, reason, fieldCode);
            return;
        }
        seen.add(value);
    }

    /**
     * 解析行对应客户，客户编号优先，客户名称必须在当前租户内唯一。
     */
    private Customer resolveCustomer(ContactImportRow row, ContactImportContext context) {
        String customerNo = optionalString(row.value("customerNo"));
        if (customerNo != null) {
            return context.customersByNo.get(customerNo);
        }
        String customerName = optionalString(row.value("customerName"));
        if (customerName == null) {
            return null;
        }
        List<Customer> customers = context.customersByName.get(customerName);
        return customers == null || customers.size() != 1 ? null : customers.get(0);
    }

    /**
     * 返回无法关联客户时应回显的字段编码。
     */
    private String customerFieldForError(ContactImportRow row) {
        return optionalString(row.value("customerNo")) == null ? "customerName" : "customerNo";
    }

    /**
     * 判断当前用户是否能向目标客户写入联系人，普通成员只能写本人负责客户。
     */
    private boolean canWriteCustomer(Customer customer, Long currentUserId, String roleCode) {
        return !"member".equals(roleCode) || currentUserId.equals(customer.getOwnerUserId());
    }

    /**
     * 构造联系人实体，客户编号来自服务端已解析客户，前端不能指定任意客户归属。
     */
    private Contact contactFromRow(Long tenantId, Long customerId, ContactImportRow row) {
        Contact contact = new Contact(null, tenantId, customerId,
                requiredString(row.value("name"), "联系人姓名不能为空"),
                optionalString(row.value("title")),
                optionalString(row.value("phone")),
                optionalString(row.value("email")),
                parseBoolean(row.value("primary")));
        contact.updateDecisionInfo(null, null, null, false,
                optionalString(row.value("department")),
                optionalString(row.value("remark")));
        return contact;
    }

    /**
     * 加载当前租户客户和联系人去重索引。
     */
    private ContactImportContext contactImportContext(Long tenantId) {
        ContactImportContext context = new ContactImportContext();
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        if (customers != null) {
            for (Customer customer : customers) {
                if (customer == null || !tenantId.equals(customer.getTenantId())) {
                    continue;
                }
                if (optionalString(customer.getCustomerNo()) != null) {
                    context.customersByNo.put(customer.getCustomerNo(), customer);
                }
                String name = optionalString(customer.getName());
                if (name != null) {
                    if (!context.customersByName.containsKey(name)) {
                        context.customersByName.put(name, new ArrayList<Customer>());
                    }
                    context.customersByName.get(name).add(customer);
                }
            }
        }
        List<Contact> contacts = requireContactMapper().selectList(new QueryWrapper<Contact>().eq("tenant_id", tenantId));
        if (contacts != null) {
            for (Contact contact : contacts) {
                if (contact == null || !tenantId.equals(contact.getTenantId()) || contact.getCustomerId() == null) {
                    continue;
                }
                addDuplicateValue(context.namesByCustomerId, contact.getCustomerId(), "name", contact.getName());
                addDuplicateValue(context.phonesByCustomerId, contact.getCustomerId(), "phone", contact.getPhone());
                addDuplicateValue(context.emailsByCustomerId, contact.getCustomerId(), "email", contact.getEmail());
            }
        }
        return context;
    }

    /**
     * 添加联系人重复索引值。
     */
    private void addDuplicateValue(Map<Long, Set<String>> valuesByCustomerId, Long customerId,
                                   String fieldCode, String value) {
        String normalized = normalizedDuplicateValue(fieldCode, value);
        if (normalized == null) {
            return;
        }
        Set<String> values = valuesByCustomerId.get(customerId);
        if (values == null) {
            values = new LinkedHashSet<>();
            valuesByCustomerId.put(customerId, values);
        }
        values.add(normalized);
    }

    /**
     * 解析请求体中的 CSV 内容。
     */
    private List<ContactImportRow> parseRows(Map<String, Object> body) {
        String content = requiredString(body.get("content"), "导入 CSV 内容不能为空");
        List<CsvRow> csvRows = parseCsv(content);
        if (csvRows.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        List<String> fieldsByIndex = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, contactFieldAliases(), body.get("fieldMapping"));
        List<ContactImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            CsvRow csvRow = csvRows.get(i);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < fieldsByIndex.size(); column++) {
                String field = fieldsByIndex.get(column);
                if (field != null) {
                    values.put(field, column < csvRow.columns.size() ? optionalString(csvRow.columns.get(column)) : null);
                }
            }
            rows.add(new ContactImportRow(csvRow.lineNumber, values, isBlankRow(csvRow.columns)));
        }
        return rows;
    }

    /**
     * 将表头转换为联系人导入字段编码，未知表头交给通用预检服务提示。
     */
    private List<String> fieldsByIndex(List<String> headers) {
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            fields.add(contactField(optionalString(header)));
        }
        return fields;
    }

    /**
     * 识别联系人导入支持的中文表头和字段编码。
     */
    private String contactField(String header) {
        if (header == null) {
            return null;
        }
        return contactFieldAliases().get(header);
    }

    /**
     * 返回联系人导入字段别名。
     */
    private Map<String, String> contactFieldAliases() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("客户编号", "customerNo");
        fields.put("customerNo", "customerNo");
        fields.put("客户名称", "customerName");
        fields.put("customerName", "customerName");
        fields.put("联系人姓名", "name");
        fields.put("姓名", "name");
        fields.put("name", "name");
        fields.put("手机号", "phone");
        fields.put("电话", "phone");
        fields.put("phone", "phone");
        fields.put("邮箱", "email");
        fields.put("email", "email");
        fields.put("职务", "title");
        fields.put("职位", "title");
        fields.put("title", "title");
        fields.put("部门", "department");
        fields.put("department", "department");
        fields.put("备注", "remark");
        fields.put("remark", "remark");
        fields.put("主要联系人", "primary");
        fields.put("primary", "primary");
        return fields;
    }

    /**
     * 解析 CSV 文本，支持基础双引号转义。
     */
    private List<CsvRow> parseCsv(String content) {
        List<CsvRow> rows = new ArrayList<>();
        String[] lines = content.split("\\r?\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i == lines.length - 1 && lines[i].trim().isEmpty()) {
                continue;
            }
            rows.add(new CsvRow(i + 1, csvColumns(lines[i])));
        }
        return rows;
    }

    /**
     * 解析单行 CSV 列，保留引号内逗号。
     */
    private List<String> csvColumns(String line) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                columns.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        columns.add(current.toString().trim());
        return columns;
    }

    /**
     * 空行不参与预检和正式导入。
     */
    private boolean isBlankRow(List<String> columns) {
        for (String column : columns) {
            if (optionalString(column) != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 当客户编号已填写时，移除通用模板对客户名称必填的错误，使编号关联可用。
     */
    private List<Map<String, Object>> suppressCustomerNameRequiredWhenCustomerNoPresent(
            List<Map<String, Object>> errors, List<ContactImportRow> rows) {
        Map<Integer, ContactImportRow> rowsByLine = new LinkedHashMap<>();
        for (ContactImportRow row : rows) {
            rowsByLine.put(row.lineNumber, row);
        }
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            ContactImportRow row = lineNumber == null ? null : rowsByLine.get(lineNumber);
            if (row != null
                    && "customerName".equals(error.get("fieldCode"))
                    && optionalString(row.value("customerNo")) != null
                    && String.valueOf(error.get("reason")).contains("不能为空")) {
                continue;
            }
            filtered.add(error);
        }
        return filtered;
    }

    /**
     * 复制行级错误列表，避免修改通用预检结果对象。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> copyRows(Object value) {
        if (!(value instanceof List)) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object item : (List<Object>) value) {
            if (item instanceof Map) {
                rows.add(new LinkedHashMap<>((Map<String, Object>) item));
            }
        }
        return rows;
    }

    /**
     * 按错误行号建立索引，正式导入据此跳过错误行。
     */
    private Map<Integer, List<Map<String, Object>>> errorsByLine(List<Map<String, Object>> errors) {
        Map<Integer, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            if (lineNumber == null) {
                continue;
            }
            if (!result.containsKey(lineNumber)) {
                result.put(lineNumber, new ArrayList<Map<String, Object>>());
            }
            result.get(lineNumber).add(error);
        }
        return result;
    }

    /**
     * 提取错误行号集合，摘要按错误行统计。
     */
    private Set<Integer> errorLines(List<Map<String, Object>> errors) {
        Set<Integer> lines = new LinkedHashSet<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            if (lineNumber != null) {
                lines.add(lineNumber);
            }
        }
        return lines;
    }

    /**
     * 判断某行是否只有重复错误，正式导入默认跳过这类行。
     */
    private boolean onlyDuplicateErrors(List<Map<String, Object>> errors) {
        if (errors == null || errors.isEmpty()) {
            return false;
        }
        for (Map<String, Object> error : errors) {
            if (!Boolean.TRUE.equals(error.get("duplicate"))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 统计非空数据行数量。
     */
    private int nonBlankRowCount(List<ContactImportRow> rows) {
        int count = 0;
        for (ContactImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
    }

    /**
     * 规范化联系人重复比较值。
     */
    private String normalizedDuplicateValue(String fieldCode, String value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if ("phone".equals(fieldCode)) {
            return text.replaceAll("[\\s\\-()（）]", "");
        }
        if ("email".equals(fieldCode)) {
            return text.toLowerCase(Locale.ROOT);
        }
        return text.toLowerCase(Locale.ROOT);
    }

    /**
     * 解析布尔字段，导入模板未填写时默认为非主联系人。
     */
    private Boolean parseBoolean(String value) {
        String text = optionalString(value);
        if (text == null) {
            return false;
        }
        return "true".equalsIgnoreCase(text) || "是".equals(text) || "1".equals(text);
    }

    /**
     * 读取正整数参数。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 校验请求体存在。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 读取必填字符串。
     */
    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选字符串。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取整数值，无法读取时使用默认值。
     */
    private int intValue(Object value, int defaultValue) {
        Integer parsed = intObject(value);
        return parsed == null ? defaultValue : parsed;
    }

    /**
     * 将对象转换为整数，失败返回空。
     */
    private Integer intObject(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 获取通用导入预检服务。
     */
    private TenantImportPreviewService requireImportPreviewService() {
        TenantImportPreviewService service = importPreviewServiceProvider == null ? null : importPreviewServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入预检服务不可用");
        }
        return service;
    }

    /**
     * 获取客户 Mapper。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取联系人 Mapper。
     */
    private ContactMapper requireContactMapper() {
        ContactMapper mapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("联系人组件不可用");
        }
        return mapper;
    }

    /**
     * 构造接口返回 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 联系人导入行，保存源文件行号和值映射。
     */
    private static class ContactImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;

        /**
         * 创建联系人导入行。
         */
        private ContactImportRow(int lineNumber, Map<String, String> values, boolean blank) {
            this.lineNumber = lineNumber;
            this.values = values;
            this.blank = blank;
        }

        /**
         * 读取字段值。
         */
        private String value(String fieldCode) {
            return values.get(fieldCode);
        }
    }

    /**
     * CSV 原始行，记录行号和列集合。
     */
    private static class CsvRow {
        private final int lineNumber;
        private final List<String> columns;

        /**
         * 创建 CSV 原始行。
         */
        private CsvRow(int lineNumber, List<String> columns) {
            this.lineNumber = lineNumber;
            this.columns = columns;
        }
    }

    /**
     * 联系人导入上下文，保存客户关联索引和联系人去重索引。
     */
    private static class ContactImportContext {
        private final Map<String, Customer> customersByNo = new LinkedHashMap<>();
        private final Map<String, List<Customer>> customersByName = new LinkedHashMap<>();
        private final Map<Long, Set<String>> namesByCustomerId = new LinkedHashMap<>();
        private final Map<Long, Set<String>> phonesByCustomerId = new LinkedHashMap<>();
        private final Map<Long, Set<String>> emailsByCustomerId = new LinkedHashMap<>();
    }

    /**
     * 联系人导入业务校验结果。
     */
    private class ContactImportValidation {
        private final List<Map<String, Object>> rowErrors = new ArrayList<>();
        private final Set<Integer> duplicateLines = new LinkedHashSet<>();

        /**
         * 添加普通行级错误。
         */
        private void addError(int lineNumber, String fieldCode, String reason) {
            rowErrors.add(row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason));
        }

        /**
         * 添加重复错误，并标记正式导入可跳过。
         */
        private void addDuplicate(int lineNumber, String fieldCode, String reason, String duplicateType) {
            rowErrors.add(row("lineNumber", lineNumber, "fieldCode", fieldCode,
                    "reason", reason, "duplicate", true, "duplicateType", duplicateType));
            duplicateLines.add(lineNumber);
        }
    }
}
