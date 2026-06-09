package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.mapper.VisitResultMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.module.crm.model.VisitResult;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户拜访导入服务，负责历史拜访计划和拜访结果的客户、联系人、类型和负责人校验写入。
 */
@Service
public class TenantVisitImportService {
    private static final DateTimeFormatter STANDARD_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> FALLBACK_VISIT_TYPES = new LinkedHashSet<>(Arrays.asList("onsite", "remote", "phone"));

    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final ObjectProvider<VisitResultMapper> visitResultMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider;
    private final ObjectProvider<TenantDictionaryConfigService> dictionaryConfigServiceProvider;

    /**
     * 注入拜访导入依赖，历史结果写入拜访结果表，不调用当前待办生成逻辑。
     */
    @Autowired
    public TenantVisitImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                    ObjectProvider<CustomerMapper> customerMapperProvider,
                                    ObjectProvider<ContactMapper> contactMapperProvider,
                                    ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                    ObjectProvider<VisitResultMapper> visitResultMapperProvider,
                                    ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                    ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                    ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider,
                                    ObjectProvider<TenantDictionaryConfigService> dictionaryConfigServiceProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.visitResultMapperProvider = visitResultMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.numberingRuleServiceProvider = numberingRuleServiceProvider;
        this.dictionaryConfigServiceProvider = dictionaryConfigServiceProvider;
    }

    /**
     * 正式导入拜访 CSV，只写历史计划和结果，不创建新的当前跟进待办。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importVisits(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Map<String, Object> preview = previewVisits(tenantId, actorUserId, roleCode, body);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(copyRows(summary.get("rowErrors")));
        List<VisitImportRow> rows = parseRows(body);
        VisitContext context = context(tenantId);
        int createdCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();
        for (VisitImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            if (errorsByLine.containsKey(row.lineNumber)) {
                errorRows++;
                continue;
            }
            VisitPlan plan = planFromRow(tenantId, actorUserId, row, context);
            requireVisitPlanMapper().insert(plan);
            String visitResult = optionalString(row.value("visitResult"));
            if (visitResult != null) {
                requireVisitResultMapper().insert(new VisitResult(null, tenantId, plan.getId(),
                        resolveCustomer(row, context).getId(), plan.getOwnerUserId(), visitResult,
                        optionalString(row.value("remark")) == null ? visitResult : optionalString(row.value("remark")),
                        "", null, actorUserId));
            }
            createdRecords.add(createdRecord("visit", plan.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "visit", "imported", true,
                "createdCount", createdCount, "errorRows", errorRows,
                "createdRecords", createdRecords,
                "rowErrors", summary.get("rowErrors"));
    }

    /**
     * 记录本次导入新建拜访计划标识，后续回滚预览再检查拜访结果等引用关系。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 预检拜访 CSV，叠加客户、联系人、拜访类型和负责人校验。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewVisits(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> body) {
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "visit", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<VisitImportRow> rows = parseRows(input);
        List<Map<String, Object>> rowErrors = copyRows(baseSummary.get("rowErrors"));
        VisitContext context = context(tenantId);
        rowErrors.addAll(validateRows(tenantId, currentUserId, roleCode, rows, context));
        return previewResult(tenantId, baseSummary, rows, rowErrors);
    }

    /**
     * 执行行级业务校验。
     */
    private List<Map<String, Object>> validateRows(Long tenantId, Long currentUserId, String roleCode,
                                                   List<VisitImportRow> rows, VisitContext context) {
        List<Map<String, Object>> errors = new ArrayList<>();
        for (VisitImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            if (customer == null) {
                errors.add(error(row.lineNumber, "customerName", "客户不存在或无法唯一关联"));
                continue;
            }
            if (!canManageAllCrm(roleCode) && !currentUserId.equals(customer.getOwnerUserId())) {
                errors.add(error(row.lineNumber, "customerName", "无权为该客户导入拜访"));
            }
            if (optionalString(row.value("contactName")) != null && resolveContact(row, customer, context) == null) {
                errors.add(error(row.lineNumber, "contactName", "联系人不存在或不属于该客户"));
            }
            Long ownerUserId = parseOwner(row.value("ownerUserId"), currentUserId, row.lineNumber, errors);
            if (ownerUserId != null && !isAssignableTenantMember(tenantId, ownerUserId)) {
                errors.add(error(row.lineNumber, "ownerUserId", "负责人无效或不属于当前租户"));
            }
            if (!allowedVisitTypes(tenantId).contains(requiredOrDefault(row.value("visitType"), "onsite"))) {
                errors.add(error(row.lineNumber, "visitType", "拜访类型无效"));
            }
            try {
                parseDateTime(row.value("plannedAt"), "拜访时间格式必须是 yyyy-MM-dd HH:mm:ss");
            } catch (IllegalArgumentException ex) {
                errors.add(error(row.lineNumber, "plannedAt", ex.getMessage()));
            }
        }
        return errors;
    }

    /**
     * 构造拜访计划实体，有结果的历史拜访直接落为 completed。
     */
    private VisitPlan planFromRow(Long tenantId, Long actorUserId, VisitImportRow row, VisitContext context) {
        Customer customer = resolveCustomer(row, context);
        LocalDateTime plannedAt = parseDateTime(row.value("plannedAt"), "拜访时间格式必须是 yyyy-MM-dd HH:mm:ss");
        Contact contact = resolveContact(row, customer, context);
        String purpose = requiredString(row.value("purpose"), "拜访目的不能为空");
        if (optionalString(row.value("visitType")) != null) {
            purpose = "[" + optionalString(row.value("visitType")) + "] " + purpose;
        }
        return new VisitPlan(null, tenantId, nextNumber(tenantId, "visit", plannedAt.toLocalDate()),
                customer.getId(), contact == null ? null : contact.getId(),
                parseOwner(row.value("ownerUserId"), actorUserId, row.lineNumber, new ArrayList<Map<String, Object>>()),
                plannedAt, purpose, optionalString(row.value("visitResult")) == null ? "planned" : "completed", actorUserId);
    }

    /**
     * 加载客户和联系人索引。
     */
    private VisitContext context(Long tenantId) {
        VisitContext context = new VisitContext();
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

    private void addCustomer(VisitContext context, Customer customer) {
        String name = optionalString(customer.getName());
        if (name == null) {
            return;
        }
        if (!context.customersByName.containsKey(name)) {
            context.customersByName.put(name, new ArrayList<Customer>());
        }
        context.customersByName.get(name).add(customer);
    }

    private void addContact(VisitContext context, Contact contact) {
        if (contact.getCustomerId() == null || optionalString(contact.getName()) == null) {
            return;
        }
        String key = contact.getCustomerId() + "|" + contact.getName();
        if (!context.contactsByCustomerAndName.containsKey(key)) {
            context.contactsByCustomerAndName.put(key, new ArrayList<Contact>());
        }
        context.contactsByCustomerAndName.get(key).add(contact);
    }

    private Customer resolveCustomer(VisitImportRow row, VisitContext context) {
        List<Customer> customers = context.customersByName.get(optionalString(row.value("customerName")));
        return customers == null || customers.size() != 1 ? null : customers.get(0);
    }

    private Contact resolveContact(VisitImportRow row, Customer customer, VisitContext context) {
        if (customer == null || optionalString(row.value("contactName")) == null) {
            return null;
        }
        List<Contact> contacts = context.contactsByCustomerAndName.get(customer.getId() + "|" + optionalString(row.value("contactName")));
        return contacts == null || contacts.size() != 1 ? null : contacts.get(0);
    }

    private Set<String> allowedVisitTypes(Long tenantId) {
        TenantDictionaryConfigService service = dictionaryConfigServiceProvider == null ? null : dictionaryConfigServiceProvider.getIfAvailable();
        List<Map<String, Object>> rows = service == null ? new ArrayList<Map<String, Object>>() : service.dictionaryItems(tenantId, "visit_type");
        Set<String> codes = new LinkedHashSet<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String code = optionalString(row.get("itemCode"));
                if (code != null && !Boolean.FALSE.equals(row.get("enabled"))) {
                    codes.add(code);
                }
            }
        }
        return codes.isEmpty() ? FALLBACK_VISIT_TYPES : codes;
    }

    private List<VisitImportRow> parseRows(Map<String, Object> body) {
        List<CsvRow> csvRows = parseCsv(requiredString(requiredBody(body).get("content"), "导入 CSV 内容不能为空"));
        List<String> fields = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, aliases(), body.get("fieldMapping"));
        List<VisitImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            rows.add(new VisitImportRow(csvRows.get(i).lineNumber, values(csvRows.get(i), fields), isBlankRow(csvRows.get(i).columns)));
        }
        return rows;
    }

    private Map<String, String> aliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("客户名称", "customerName"); aliases.put("customerName", "customerName");
        aliases.put("联系人姓名", "contactName"); aliases.put("contactName", "contactName");
        aliases.put("拜访类型", "visitType"); aliases.put("visitType", "visitType");
        aliases.put("拜访时间", "plannedAt"); aliases.put("plannedAt", "plannedAt");
        aliases.put("拜访目的", "purpose"); aliases.put("purpose", "purpose");
        aliases.put("拜访结果", "visitResult"); aliases.put("visitResult", "visitResult");
        aliases.put("负责人", "ownerUserId"); aliases.put("ownerUserId", "ownerUserId");
        aliases.put("备注", "remark"); aliases.put("remark", "remark");
        return aliases;
    }

    private Map<String, Object> previewResult(Long tenantId, Map<String, Object> baseSummary,
                                              List<VisitImportRow> rows, List<Map<String, Object>> rowErrors) {
        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRows(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "visit", "imported", false, "summary", summary);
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

    private String nextNumber(Long tenantId, String objectType, LocalDate date) {
        TenantNumberingRuleService service = numberingRuleServiceProvider == null ? null : numberingRuleServiceProvider.getIfAvailable();
        return service == null ? "IMP-" + objectType + "-" + tenantId + "-" + date : service.nextNumber(tenantId, objectType, date);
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

    private int nonBlankRows(List<VisitImportRow> rows) {
        int count = 0;
        for (VisitImportRow row : rows) {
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

    private String requiredOrDefault(String value, String defaultValue) {
        String text = optionalString(value);
        return text == null ? defaultValue : text;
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
    private VisitPlanMapper requireVisitPlanMapper() { return visitPlanMapperProvider.getIfAvailable(); }
    private VisitResultMapper requireVisitResultMapper() { return visitResultMapperProvider.getIfAvailable(); }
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
     * 拜访导入行。
     */
    private static class VisitImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;
        private VisitImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 拜访导入上下文。
     */
    private static class VisitContext {
        private final Map<String, List<Customer>> customersByName = new LinkedHashMap<>();
        private final Map<String, List<Contact>> contactsByCustomerAndName = new LinkedHashMap<>();
    }
}
