package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户跟进记录导入服务，将历史跟进记录保存为已完成任务，避免导入后生成当前待办。
 */
@Service
public class TenantFollowTaskImportService {
    private static final DateTimeFormatter STANDARD_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;

    /**
     * 注入跟进记录导入依赖，导入路径不依赖自动任务生成服务。
     */
    @Autowired
    public TenantFollowTaskImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                         ObjectProvider<CustomerMapper> customerMapperProvider,
                                         ObjectProvider<ContactMapper> contactMapperProvider,
                                         ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                         ObjectProvider<UserAccountMapper> userAccountMapperProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
    }

    /**
     * 正式导入跟进记录 CSV，写入完成态历史任务，不创建下次跟进待办。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importFollowRecords(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Map<String, Object> preview = previewFollowRecords(tenantId, actorUserId, roleCode, body);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(copyRows(summary.get("rowErrors")));
        List<FollowImportRow> rows = parseRows(body);
        FollowContext context = context(tenantId);
        int createdCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();
        for (FollowImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            if (errorsByLine.containsKey(row.lineNumber)) {
                errorRows++;
                continue;
            }
            FollowTask task = taskFromRow(tenantId, actorUserId, row, context);
            requireFollowTaskMapper().insert(task);
            createdRecords.add(createdRecord("follow_record", task.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "follow_record", "imported", true,
                "createdCount", createdCount, "errorRows", errorRows,
                "createdRecords", createdRecords, "rowErrors", summary.get("rowErrors"));
    }

    /**
     * 记录本次导入新建跟进记录标识，回滚预览以该批次摘要限定可处理范围。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 预检跟进记录 CSV，叠加客户、联系人、负责人和跟进时间校验。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewFollowRecords(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> body) {
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "follow_record", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<FollowImportRow> rows = parseRows(input);
        List<Map<String, Object>> rowErrors = copyRows(baseSummary.get("rowErrors"));
        FollowContext context = context(tenantId);
        rowErrors.addAll(validateRows(tenantId, currentUserId, roleCode, rows, context));
        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRows(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "follow_record", "imported", false, "summary", summary);
    }

    /**
     * 执行行级业务校验。
     */
    private List<Map<String, Object>> validateRows(Long tenantId, Long currentUserId, String roleCode,
                                                   List<FollowImportRow> rows, FollowContext context) {
        List<Map<String, Object>> errors = new ArrayList<>();
        for (FollowImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            if (customer == null) {
                errors.add(error(row.lineNumber, "customerName", "客户不存在或无法唯一关联"));
                continue;
            }
            if (!canManageAllCrm(roleCode) && !currentUserId.equals(customer.getOwnerUserId())) {
                errors.add(error(row.lineNumber, "customerName", "无权为该客户导入跟进记录"));
            }
            if (optionalString(row.value("contactName")) != null && resolveContact(row, customer, context) == null) {
                errors.add(error(row.lineNumber, "contactName", "联系人不存在或不属于该客户"));
            }
            Long ownerUserId = parseOwner(row.value("ownerUserId"), currentUserId, row.lineNumber, errors);
            if (ownerUserId != null && !isAssignableTenantMember(tenantId, ownerUserId)) {
                errors.add(error(row.lineNumber, "ownerUserId", "负责人无效或不属于当前租户"));
            }
            try {
                parseDateTime(row.value("followedAt"), "跟进时间格式必须是 yyyy-MM-dd HH:mm:ss");
            } catch (IllegalArgumentException ex) {
                errors.add(error(row.lineNumber, "followedAt", ex.getMessage()));
            }
        }
        return errors;
    }

    /**
     * 构造完成态历史跟进任务，nextFollowAt 仅作为导入字段校验，不生成新待办。
     */
    private FollowTask taskFromRow(Long tenantId, Long actorUserId, FollowImportRow row, FollowContext context) {
        Customer customer = resolveCustomer(row, context);
        LocalDateTime followedAt = parseDateTime(row.value("followedAt"), "跟进时间格式必须是 yyyy-MM-dd HH:mm:ss");
        String content = requiredString(row.value("content"), "跟进内容不能为空");
        String followType = optionalString(row.value("followType"));
        FollowTask task = new FollowTask(null, tenantId,
                parseOwner(row.value("ownerUserId"), actorUserId, row.lineNumber, new ArrayList<Map<String, Object>>()),
                "customer", customer.getId(), "历史跟进：" + customer.getName(),
                followType == null ? content : followType + "：" + content,
                followedAt);
        task.complete(followedAt);
        return task;
    }

    private FollowContext context(Long tenantId) {
        FollowContext context = new FollowContext();
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        if (customers != null) {
            for (Customer customer : customers) {
                if (customer != null && tenantId.equals(customer.getTenantId())) {
                    addCustomer(context, customer);
                }
            }
        }
        List<Contact> contacts = requireContactMapper().selectList(new QueryWrapper<Contact>().eq("tenant_id", tenantId));
        if (contacts != null) {
            for (Contact contact : contacts) {
                if (contact != null && tenantId.equals(contact.getTenantId())) {
                    addContact(context, contact);
                }
            }
        }
        return context;
    }

    private void addCustomer(FollowContext context, Customer customer) {
        String name = optionalString(customer.getName());
        if (name == null) {
            return;
        }
        if (!context.customersByName.containsKey(name)) {
            context.customersByName.put(name, new ArrayList<Customer>());
        }
        context.customersByName.get(name).add(customer);
    }

    private void addContact(FollowContext context, Contact contact) {
        if (contact.getCustomerId() == null || optionalString(contact.getName()) == null) {
            return;
        }
        String key = contact.getCustomerId() + "|" + contact.getName();
        if (!context.contactsByCustomerAndName.containsKey(key)) {
            context.contactsByCustomerAndName.put(key, new ArrayList<Contact>());
        }
        context.contactsByCustomerAndName.get(key).add(contact);
    }

    private Customer resolveCustomer(FollowImportRow row, FollowContext context) {
        List<Customer> customers = context.customersByName.get(optionalString(row.value("customerName")));
        return customers == null || customers.size() != 1 ? null : customers.get(0);
    }

    private Contact resolveContact(FollowImportRow row, Customer customer, FollowContext context) {
        if (customer == null || optionalString(row.value("contactName")) == null) {
            return null;
        }
        List<Contact> contacts = context.contactsByCustomerAndName.get(customer.getId() + "|" + optionalString(row.value("contactName")));
        return contacts == null || contacts.size() != 1 ? null : contacts.get(0);
    }

    private List<FollowImportRow> parseRows(Map<String, Object> body) {
        List<CsvRow> csvRows = parseCsv(requiredString(requiredBody(body).get("content"), "导入 CSV 内容不能为空"));
        List<String> fields = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, aliases(), body.get("fieldMapping"));
        List<FollowImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            rows.add(new FollowImportRow(csvRows.get(i).lineNumber, values(csvRows.get(i), fields), isBlankRow(csvRows.get(i).columns)));
        }
        return rows;
    }

    private Map<String, String> aliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("客户名称", "customerName"); aliases.put("customerName", "customerName");
        aliases.put("联系人姓名", "contactName"); aliases.put("contactName", "contactName");
        aliases.put("跟进时间", "followedAt"); aliases.put("followedAt", "followedAt");
        aliases.put("跟进方式", "followType"); aliases.put("followType", "followType");
        aliases.put("跟进内容", "content"); aliases.put("content", "content");
        aliases.put("下次跟进时间", "nextFollowAt"); aliases.put("nextFollowAt", "nextFollowAt");
        aliases.put("负责人", "ownerUserId"); aliases.put("ownerUserId", "ownerUserId");
        return aliases;
    }

    private LocalDateTime parseDateTime(String value, String message) {
        String text = requiredString(value, message);
        try {
            return LocalDateTime.parse(text, STANDARD_DATE_TIME);
        } catch (DateTimeParseException ex) {
            try {
                return LocalDateTime.parse(text);
            } catch (DateTimeParseException nested) {
                throw new IllegalArgumentException(message);
            }
        }
    }

    private Long parseOwner(String value, Long defaultOwnerUserId, int lineNumber, List<Map<String, Object>> errors) {
        String text = optionalString(value);
        if (text == null) {
            return defaultOwnerUserId;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException ex) {
            errors.add(error(lineNumber, "ownerUserId", "负责人格式无效"));
            return null;
        }
    }

    private boolean isAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMember member = requireTenantMemberMapper().selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId).eq("user_id", ownerUserId).eq("status", "active"));
        if (member == null || !tenantId.equals(member.getTenantId()) || !ownerUserId.equals(member.getUserId())) {
            return false;
        }
        UserAccount account = requireUserAccountMapper().selectById(ownerUserId);
        return account != null && "active".equals(account.getStatus());
    }

    private boolean canManageAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
    }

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

    private List<String> csvColumns(String line) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                quoted = !quoted;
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

    private List<String> fieldsByIndex(List<String> headers, Map<String, String> aliases) {
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            fields.add(aliases.get(optionalString(header)));
        }
        return fields;
    }

    private Map<String, String> values(CsvRow csvRow, List<String> fields) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i) != null) {
                values.put(fields.get(i), i < csvRow.columns.size() ? optionalString(csvRow.columns.get(i)) : null);
            }
        }
        return values;
    }

    private boolean isBlankRow(List<String> columns) {
        for (String column : columns) {
            if (optionalString(column) != null) {
                return false;
            }
        }
        return true;
    }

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

    private Map<Integer, List<Map<String, Object>>> errorsByLine(List<Map<String, Object>> errors) {
        Map<Integer, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            if (lineNumber != null) {
                result.put(lineNumber, new ArrayList<Map<String, Object>>());
            }
        }
        return result;
    }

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

    private int nonBlankRows(List<FollowImportRow> rows) {
        int count = 0;
        for (FollowImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
    }

    private Map<String, Object> error(int lineNumber, String fieldCode, String reason) {
        return row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason);
    }

    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private int intValue(Object value, int defaultValue) {
        Integer parsed = intObject(value);
        return parsed == null ? defaultValue : parsed;
    }

    private Integer intObject(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return value == null ? null : Integer.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private TenantImportPreviewService requireImportPreviewService() { return importPreviewServiceProvider.getIfAvailable(); }
    private CustomerMapper requireCustomerMapper() { return customerMapperProvider.getIfAvailable(); }
    private ContactMapper requireContactMapper() { return contactMapperProvider.getIfAvailable(); }
    private FollowTaskMapper requireFollowTaskMapper() { return followTaskMapperProvider.getIfAvailable(); }
    private TenantMemberMapper requireTenantMemberMapper() { return tenantMemberMapperProvider.getIfAvailable(); }
    private UserAccountMapper requireUserAccountMapper() { return userAccountMapperProvider.getIfAvailable(); }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 跟进导入行。
     */
    private static class FollowImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;
        private FollowImportRow(int lineNumber, Map<String, String> values, boolean blank) {
            this.lineNumber = lineNumber; this.values = values; this.blank = blank;
        }
        private String value(String fieldCode) { return values.get(fieldCode); }
    }

    /**
     * CSV 原始行。
     */
    private static class CsvRow {
        private final int lineNumber;
        private final List<String> columns;
        private CsvRow(int lineNumber, List<String> columns) { this.lineNumber = lineNumber; this.columns = columns; }
    }

    /**
     * 跟进导入上下文。
     */
    private static class FollowContext {
        private final Map<String, List<Customer>> customersByName = new LinkedHashMap<>();
        private final Map<String, List<Contact>> contactsByCustomerAndName = new LinkedHashMap<>();
    }
}
