package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.TicketRecord;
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
 * 租户工单导入服务，负责历史工单 CSV 的客户、类型、状态、负责人和处理结果校验写入。
 */
@Service
public class TenantTicketImportService {
    private static final DateTimeFormatter STANDARD_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> FALLBACK_TICKET_TYPES = new LinkedHashSet<>(Arrays.asList("after_sale", "bug", "question"));
    private static final Set<String> FALLBACK_TICKET_STATUSES = new LinkedHashSet<>(Arrays.asList("open", "processing", "closed"));

    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<TicketRecordMapper> ticketRecordMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider;
    private final ObjectProvider<TenantDictionaryConfigService> dictionaryConfigServiceProvider;
    private final ObjectProvider<TenantStageConfigService> stageConfigServiceProvider;

    /**
     * 注入工单导入依赖，导入只写工单和工单记录，不触发通知或外部动作。
     */
    @Autowired
    public TenantTicketImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                     ObjectProvider<CustomerMapper> customerMapperProvider,
                                     ObjectProvider<TicketMapper> ticketMapperProvider,
                                     ObjectProvider<TicketRecordMapper> ticketRecordMapperProvider,
                                     ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                     ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                     ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider,
                                     ObjectProvider<TenantDictionaryConfigService> dictionaryConfigServiceProvider,
                                     ObjectProvider<TenantStageConfigService> stageConfigServiceProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.ticketRecordMapperProvider = ticketRecordMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.numberingRuleServiceProvider = numberingRuleServiceProvider;
        this.dictionaryConfigServiceProvider = dictionaryConfigServiceProvider;
        this.stageConfigServiceProvider = stageConfigServiceProvider;
    }

    /**
     * 预检工单 CSV，叠加客户、类型、状态、负责人和时间校验，不写工单表。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewTickets(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> body) {
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "ticket", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<TicketImportRow> rows = parseRows(input);
        List<Map<String, Object>> rowErrors = copyRows(baseSummary.get("rowErrors"));
        TicketImportContext context = context(tenantId);
        rowErrors.addAll(validateRows(tenantId, currentUserId, roleCode, rows, context));
        return previewResult(tenantId, "ticket", baseSummary, rows, rowErrors);
    }

    /**
     * 正式导入工单 CSV，只写入通过预检的历史工单和处理记录。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importTickets(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> preview = previewTickets(tenantId, actorUserId, roleCode, input);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> rowErrors = copyRows(summary.get("rowErrors"));
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(rowErrors);
        List<TicketImportRow> rows = parseRows(input);
        TicketImportContext context = context(tenantId);
        int createdCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();
        for (TicketImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            if (errorsByLine.containsKey(row.lineNumber)) {
                errorRows++;
                continue;
            }
            Ticket ticket = ticketFromRow(tenantId, actorUserId, row, context);
            requireTicketMapper().insert(ticket);
            String result = optionalString(row.value("result"));
            if (result != null) {
                requireTicketRecordMapper().insert(new TicketRecord(null, tenantId, ticket.getId(), actorUserId,
                        "import_result", null, ticket.getTicketStatus(), result));
            }
            createdRecords.add(createdRecord("ticket", ticket.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "ticket", "imported", true,
                "createdCount", createdCount, "errorRows", errorRows,
                "createdRecords", createdRecords, "rowErrors", rowErrors);
    }

    /**
     * 记录本次导入新建工单标识，后续回滚预览按主工单判断处理记录影响。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 执行行级业务校验，类型和状态均来自租户配置或安全默认集合。
     */
    private List<Map<String, Object>> validateRows(Long tenantId, Long currentUserId, String roleCode,
                                                   List<TicketImportRow> rows, TicketImportContext context) {
        List<Map<String, Object>> errors = new ArrayList<>();
        for (TicketImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            if (customer == null) {
                errors.add(error(row.lineNumber, "customerName", "客户不存在或无法唯一关联"));
            } else if (!canWriteCustomer(customer, currentUserId, roleCode)) {
                errors.add(error(row.lineNumber, "customerName", "无权为该客户导入工单"));
            }
            Long ownerUserId = parseOwner(row.value("ownerUserId"), currentUserId, row.lineNumber, errors);
            if (ownerUserId != null && !isAssignableTenantMember(tenantId, ownerUserId)) {
                errors.add(error(row.lineNumber, "ownerUserId", "负责人无效或不属于当前租户"));
            }
            if (ownerUserId != null && !canManageAllCrm(roleCode) && !currentUserId.equals(ownerUserId)) {
                errors.add(error(row.lineNumber, "ownerUserId", "无权将工单导入给其他负责人"));
            }
            if (!allowedCodes(dictionaryItems(tenantId, "ticket_type"), FALLBACK_TICKET_TYPES)
                    .contains(requiredOrDefault(row.value("ticketType"), "after_sale"))) {
                errors.add(error(row.lineNumber, "ticketType", "工单类型无效"));
            }
            if (!allowedCodes(stageItems(tenantId, "ticket_status"), FALLBACK_TICKET_STATUSES)
                    .contains(requiredOrDefault(row.value("ticketStatus"), "open"))) {
                errors.add(error(row.lineNumber, "ticketStatus", "工单状态无效"));
            }
            try {
                parseDateTime(row.value("createdAt"), "创建时间格式必须是 yyyy-MM-dd HH:mm:ss");
            } catch (IllegalArgumentException ex) {
                errors.add(error(row.lineNumber, "createdAt", ex.getMessage()));
            }
        }
        return errors;
    }

    /**
     * 构造历史工单实体，历史创建时间会覆盖模型默认的当前时间。
     */
    private Ticket ticketFromRow(Long tenantId, Long actorUserId, TicketImportRow row, TicketImportContext context) {
        LocalDateTime createdAt = parseDateTime(row.value("createdAt"), "创建时间格式必须是 yyyy-MM-dd HH:mm:ss");
        Ticket ticket = new Ticket(null, tenantId, nextNumber(tenantId, "ticket", createdAt.toLocalDate()),
                resolveCustomer(row, context).getId(), null,
                requiredString(row.value("title"), "工单标题不能为空"),
                requiredOrDefault(row.value("ticketType"), "after_sale"),
                requiredOrDefault(row.value("priority"), "normal"),
                requiredOrDefault(row.value("ticketStatus"), "open"),
                parseOwner(row.value("ownerUserId"), actorUserId, row.lineNumber, new ArrayList<Map<String, Object>>()),
                null, "import", actorUserId);
        ticket.markImportedAt(createdAt);
        return ticket;
    }

    /**
     * 加载当前租户客户索引。
     */
    private TicketImportContext context(Long tenantId) {
        TicketImportContext context = new TicketImportContext();
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        if (customers != null) {
            for (Customer customer : customers) {
                if (customer != null && tenantId.equals(customer.getTenantId())) {
                    String name = optionalString(customer.getName());
                    if (name != null) {
                        if (!context.customersByName.containsKey(name)) {
                            context.customersByName.put(name, new ArrayList<Customer>());
                        }
                        context.customersByName.get(name).add(customer);
                    }
                }
            }
        }
        return context;
    }

    /**
     * 按客户名称唯一解析客户。
     */
    private Customer resolveCustomer(TicketImportRow row, TicketImportContext context) {
        List<Customer> customers = context.customersByName.get(optionalString(row.value("customerName")));
        return customers == null || customers.size() != 1 ? null : customers.get(0);
    }

    /**
     * 解析 CSV 行。
     */
    private List<TicketImportRow> parseRows(Map<String, Object> body) {
        List<CsvRow> csvRows = parseCsv(requiredString(body.get("content"), "导入 CSV 内容不能为空"));
        List<String> fields = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, ticketAliases(), body.get("fieldMapping"));
        List<TicketImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            rows.add(new TicketImportRow(csvRows.get(i).lineNumber, values(csvRows.get(i), fields), isBlankRow(csvRows.get(i).columns)));
        }
        return rows;
    }

    /**
     * 返回工单导入表头别名。
     */
    private Map<String, String> ticketAliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("工单标题", "title"); aliases.put("title", "title");
        aliases.put("客户名称", "customerName"); aliases.put("customerName", "customerName");
        aliases.put("类型", "ticketType"); aliases.put("ticketType", "ticketType");
        aliases.put("状态", "ticketStatus"); aliases.put("ticketStatus", "ticketStatus");
        aliases.put("负责人", "ownerUserId"); aliases.put("ownerUserId", "ownerUserId");
        aliases.put("创建时间", "createdAt"); aliases.put("createdAt", "createdAt");
        aliases.put("处理结果", "result"); aliases.put("result", "result");
        aliases.put("优先级", "priority"); aliases.put("priority", "priority");
        return aliases;
    }

    private Map<String, Object> previewResult(Long tenantId, String objectType, Map<String, Object> baseSummary,
                                              List<TicketImportRow> rows, List<Map<String, Object>> rowErrors) {
        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankTicketRows(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", objectType, "imported", false, "summary", summary);
    }

    private int nonBlankTicketRows(List<TicketImportRow> rows) {
        int count = 0;
        for (TicketImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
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

    private boolean canWriteCustomer(Customer customer, Long currentUserId, String roleCode) {
        return canManageAllCrm(roleCode) || currentUserId.equals(customer.getOwnerUserId());
    }

    private boolean canManageAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
    }

    private Set<String> allowedCodes(List<Map<String, Object>> rows, Set<String> fallback) {
        Set<String> codes = new LinkedHashSet<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String code = optionalString(row.get("itemCode"));
                if (code == null) {
                    code = optionalString(row.get("stageCode"));
                }
                if (code != null && !Boolean.FALSE.equals(row.get("enabled"))) {
                    codes.add(code);
                }
            }
        }
        return codes.isEmpty() ? fallback : codes;
    }

    private List<Map<String, Object>> dictionaryItems(Long tenantId, String type) {
        TenantDictionaryConfigService service = dictionaryConfigServiceProvider == null ? null : dictionaryConfigServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.dictionaryItems(tenantId, type);
    }

    private List<Map<String, Object>> stageItems(Long tenantId, String group) {
        TenantStageConfigService service = stageConfigServiceProvider == null ? null : stageConfigServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.stages(tenantId, group);
    }

    private String nextNumber(Long tenantId, String objectType, LocalDate date) {
        TenantNumberingRuleService service = numberingRuleServiceProvider == null ? null : numberingRuleServiceProvider.getIfAvailable();
        return service == null ? "IMP-" + objectType + "-" + tenantId + "-" + date : service.nextNumber(tenantId, objectType, date);
    }

    private Map<String, Object> error(int lineNumber, String fieldCode, String reason) {
        return row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason);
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
    private TicketMapper requireTicketMapper() { return ticketMapperProvider.getIfAvailable(); }
    private TicketRecordMapper requireTicketRecordMapper() { return ticketRecordMapperProvider.getIfAvailable(); }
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
     * 工单导入行。
     */
    private static class TicketImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;
        private TicketImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 工单导入上下文。
     */
    private static class TicketImportContext {
        private final Map<String, List<Customer>> customersByName = new LinkedHashMap<>();
    }
}
