package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户客户导入服务，负责客户 CSV 的业务预检、重复识别和默认跳过重复的正式导入。
 */
@Service
public class TenantCustomerImportService {
    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider;

    /**
     * 注入客户导入依赖，导入前先复用通用预检服务，再叠加客户去重和负责人校验。
     */
    @Autowired
    public TenantCustomerImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<ContactMapper> contactMapperProvider,
                                       ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                       ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.numberingRuleServiceProvider = numberingRuleServiceProvider;
    }

    /**
     * 预检客户 CSV，返回通用字段错误、重复客户错误和负责人有效性错误，不写客户表。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewCustomers(Long tenantId, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "customer", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<Map<String, Object>> rowErrors = copyRows(baseSummary.get("rowErrors"));
        List<CustomerImportRow> rows = parseRows(input);
        CustomerDuplicateContext duplicateContext = duplicateContext(tenantId);
        CustomerImportValidation validation = validateRows(tenantId, rows, duplicateContext);
        rowErrors.addAll(validation.rowErrors);

        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRowCount(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("duplicateRows", validation.duplicateLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "customer", "imported", false, "summary", summary);
    }

    /**
     * 正式导入客户 CSV，默认跳过重复行和错误行，只创建通过预检的当前租户客户。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importCustomers(Long tenantId, Long actorUserId, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作者不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> preview = previewCustomers(tenantId, input);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> rowErrors = copyRows(summary.get("rowErrors"));
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(rowErrors);
        List<CustomerImportRow> rows = parseRows(input);
        int createdCount = 0;
        int skippedDuplicateCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();

        for (CustomerImportRow row : rows) {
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
            Customer customer = customerFromRow(tenantId, actorUserId, row);
            requireCustomerMapper().insert(customer);
            createdRecords.add(createdRecord("customer", customer.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "customer", "imported", true,
                "createdCount", createdCount,
                "skippedDuplicateCount", skippedDuplicateCount,
                "errorRows", errorRows,
                "createdRecords", createdRecords,
                "rowErrors", rowErrors);
    }

    /**
     * 记录本次导入新建客户标识，后续回滚预览只处理这些由当前批次创建的对象。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 叠加客户业务校验，包括名称/手机号/邮箱重复和负责人是否属于当前租户。
     */
    private CustomerImportValidation validateRows(Long tenantId, List<CustomerImportRow> rows,
                                                  CustomerDuplicateContext duplicateContext) {
        CustomerImportValidation validation = new CustomerImportValidation();
        Set<String> seenNames = new LinkedHashSet<>();
        Set<String> seenPhones = new LinkedHashSet<>();
        Set<String> seenEmails = new LinkedHashSet<>();
        for (CustomerImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            validateDuplicateValue(row, "name", "name", "客户名称重复，存在重复客户", duplicateContext.names, seenNames, validation);
            validateDuplicateValue(row, "phone", "phone", "手机号重复，存在重复客户", duplicateContext.phones, seenPhones, validation);
            validateDuplicateValue(row, "email", "email", "邮箱重复，存在重复客户", duplicateContext.emails, seenEmails, validation);
            validateOwner(tenantId, row, validation);
        }
        return validation;
    }

    /**
     * 校验单个重复维度，既检查租户内已有数据，也检查本次文件内重复值。
     */
    private void validateDuplicateValue(CustomerImportRow row, String fieldCode, String duplicateType, String reason,
                                        Set<String> existingValues, Set<String> seenValues,
                                        CustomerImportValidation validation) {
        String value = normalizedDuplicateValue(fieldCode, row.value(fieldCode));
        if (value == null) {
            return;
        }
        if (existingValues.contains(value) || seenValues.contains(value)) {
            validation.addDuplicate(row.lineNumber, fieldCode, reason, duplicateType);
            return;
        }
        seenValues.add(value);
    }

    /**
     * 校验负责人必须是当前租户 active 成员，未填写时正式导入会回退操作者。
     */
    private void validateOwner(Long tenantId, CustomerImportRow row, CustomerImportValidation validation) {
        String ownerValue = optionalString(row.value("ownerUserId"));
        if (ownerValue == null) {
            return;
        }
        Long ownerUserId;
        try {
            ownerUserId = Long.valueOf(ownerValue);
        } catch (NumberFormatException ex) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人格式无效");
            return;
        }
        if (!isActiveTenantMember(tenantId, ownerUserId)) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人无效或不属于当前租户");
        }
    }

    /**
     * 构造客户实体，导入只写现有客户模型字段，手机号和邮箱留给联系人导入阶段处理。
     */
    private Customer customerFromRow(Long tenantId, Long actorUserId, CustomerImportRow row) {
        Long ownerUserId = optionalLong(row.value("ownerUserId"), actorUserId);
        Customer customer = new Customer(null, tenantId, nextCustomerNo(tenantId, actorUserId, row.lineNumber),
                requiredString(row.value("name"), "客户名称不能为空"), ownerUserId, null, null);
        customer.updatePriority(optionalString(row.value("customerLevel")) == null ? "normal" : row.value("customerLevel"));
        customer.updateProfile(null, null, null, null,
                optionalString(row.value("lifecycleStage")),
                optionalString(row.value("source")), null, null);
        customer.updateVisitLocation(optionalString(row.value("address")), null, null);
        return customer;
    }

    /**
     * 加载当前租户已有客户和主联系人重复索引，重复识别不得跨租户比较。
     */
    private CustomerDuplicateContext duplicateContext(Long tenantId) {
        CustomerDuplicateContext context = new CustomerDuplicateContext();
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        if (customers != null) {
            for (Customer customer : customers) {
                if (customer != null && tenantId.equals(customer.getTenantId())) {
                    addNormalized(context.names, "name", customer.getName());
                }
            }
        }
        ContactMapper contactMapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (contactMapper == null) {
            return context;
        }
        List<Contact> contacts = contactMapper.selectList(new QueryWrapper<Contact>()
                .eq("tenant_id", tenantId)
                .eq("is_primary", true));
        if (contacts != null) {
            for (Contact contact : contacts) {
                if (contact != null && tenantId.equals(contact.getTenantId())) {
                    addNormalized(context.phones, "phone", contact.getPhone());
                    addNormalized(context.emails, "email", contact.getEmail());
                }
            }
        }
        return context;
    }

    /**
     * 解析请求体中的 CSV 内容，表头支持中文展示名和字段编码。
     */
    private List<CustomerImportRow> parseRows(Map<String, Object> body) {
        String content = requiredString(body.get("content"), "导入 CSV 内容不能为空");
        List<CsvRow> csvRows = parseCsv(content);
        if (csvRows.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        List<String> fieldsByIndex = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, customerFieldAliases(), body.get("fieldMapping"));
        List<CustomerImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            CsvRow csvRow = csvRows.get(i);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < fieldsByIndex.size(); column++) {
                String field = fieldsByIndex.get(column);
                if (field != null) {
                    values.put(field, column < csvRow.columns.size() ? optionalString(csvRow.columns.get(column)) : null);
                }
            }
            rows.add(new CustomerImportRow(csvRow.lineNumber, values, isBlankRow(csvRow.columns)));
        }
        return rows;
    }

    /**
     * 将表头转换为客户导入字段编码，未知表头交给通用预检服务报错。
     */
    private List<String> fieldsByIndex(List<String> headers) {
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            fields.add(customerField(optionalString(header)));
        }
        return fields;
    }

    /**
     * 识别客户导入支持的中文表头和字段编码。
     */
    private String customerField(String header) {
        if (header == null) {
            return null;
        }
        Map<String, String> fields = customerFieldAliases();
        return fields.get(header);
    }

    /**
     * 返回客户导入表头别名，字段必须来自导入模板的客户白名单。
     */
    private Map<String, String> customerFieldAliases() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("客户名称", "name");
        fields.put("name", "name");
        fields.put("客户等级", "customerLevel");
        fields.put("customerLevel", "customerLevel");
        fields.put("客户来源", "source");
        fields.put("source", "source");
        fields.put("负责人", "ownerUserId");
        fields.put("ownerUserId", "ownerUserId");
        fields.put("生命周期", "lifecycleStage");
        fields.put("lifecycleStage", "lifecycleStage");
        fields.put("手机号", "phone");
        fields.put("phone", "phone");
        fields.put("邮箱", "email");
        fields.put("email", "email");
        fields.put("地址", "address");
        fields.put("address", "address");
        fields.put("备注", "remark");
        fields.put("remark", "remark");
        return fields;
    }

    /**
     * 解析 CSV 文本，支持双引号包裹字段和逗号分隔。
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
     * 解析单行 CSV 列，保留引号内逗号并处理双引号转义。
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
     * 判断整行是否为空，空行不参与重复和导入。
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
     * 校验用户是否为当前租户 active 成员。
     */
    private boolean isActiveTenantMember(Long tenantId, Long userId) {
        TenantMember member = requireTenantMemberMapper().selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId)
                .eq("status", "active"));
        return member != null && tenantId.equals(member.getTenantId()) && userId.equals(member.getUserId());
    }

    /**
     * 生成客户编号，优先复用编号规则服务，缺失时使用导入行号兜底避免空编号。
     */
    private String nextCustomerNo(Long tenantId, Long actorUserId, int lineNumber) {
        TenantNumberingRuleService service = numberingRuleServiceProvider == null ? null : numberingRuleServiceProvider.getIfAvailable();
        if (service != null) {
            return service.nextNumber(tenantId, "customer", LocalDate.now());
        }
        return "IMP-" + tenantId + "-" + actorUserId + "-" + lineNumber;
    }

    /**
     * 统计非空数据行数量，用于通用预检摘要缺失时兜底。
     */
    private int nonBlankRowCount(List<CustomerImportRow> rows) {
        int count = 0;
        for (CustomerImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
    }

    /**
     * 复制行级错误列表，避免直接修改通用预检服务返回对象。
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
     * 提取错误行号集合，摘要按行数统计而不是按错误条数统计。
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
     * 判断某行是否只有重复错误，正式导入对重复行执行默认跳过。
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
     * 将重复字段值按字段类型规范化后加入索引。
     */
    private void addNormalized(Set<String> values, String fieldCode, String value) {
        String normalized = normalizedDuplicateValue(fieldCode, value);
        if (normalized != null) {
            values.add(normalized);
        }
    }

    /**
     * 规范化重复比较值，手机号去除常见分隔符，邮箱统一小写。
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
     * 读取必填字符串参数。
     */
    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选字符串参数。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选负责人编号，未填写时回退操作者。
     */
    private Long optionalLong(Object value, Long defaultValue) {
        String text = optionalString(value);
        return text == null ? defaultValue : Long.valueOf(text);
    }

    /**
     * 读取整数值，无法读取时使用默认值。
     */
    private int intValue(Object value, int defaultValue) {
        Integer parsed = intObject(value);
        return parsed == null ? defaultValue : parsed;
    }

    /**
     * 将对象转换为整数，非数字返回空。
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
     * 获取租户成员 Mapper。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("成员组件不可用");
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
     * 客户导入 CSV 行，保存源文件行号和值映射。
     */
    private static class CustomerImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;

        /**
         * 创建客户导入行。
         */
        private CustomerImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 客户重复索引，分别保存名称、手机号和邮箱。
     */
    private static class CustomerDuplicateContext {
        private final Set<String> names = new LinkedHashSet<>();
        private final Set<String> phones = new LinkedHashSet<>();
        private final Set<String> emails = new LinkedHashSet<>();
    }

    /**
     * 客户导入业务校验结果，包含追加行级错误和重复行号。
     */
    private class CustomerImportValidation {
        private final List<Map<String, Object>> rowErrors = new ArrayList<>();
        private final Set<Integer> duplicateLines = new LinkedHashSet<>();

        /**
         * 添加普通行级错误。
         */
        private void addError(int lineNumber, String fieldCode, String reason) {
            rowErrors.add(row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason));
        }

        /**
         * 添加重复行级错误，并标记正式导入可默认跳过。
         */
        private void addDuplicate(int lineNumber, String fieldCode, String reason, String duplicateType) {
            Map<String, Object> error = row("lineNumber", lineNumber, "fieldCode", fieldCode,
                    "reason", reason, "duplicate", true, "duplicateType", duplicateType);
            rowErrors.add(error);
            duplicateLines.add(lineNumber);
        }
    }
}
