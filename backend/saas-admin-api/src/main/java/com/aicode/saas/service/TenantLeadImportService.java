package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户线索导入服务，负责导入中心线索 CSV 的业务预检、重复识别、负责人校验和受控分配策略处理。
 */
@Service
public class TenantLeadImportService {
    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private final ObjectProvider<TenantAutomationExecutionService> automationExecutionServiceProvider;

    /**
     * 注入线索导入依赖，通用预检负责字段白名单，线索服务补充去重、数据范围和分配策略校验。
     */
    @Autowired
    public TenantLeadImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                   ObjectProvider<LeadMapper> leadMapperProvider,
                                   ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                   ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider,
                                   ObjectProvider<TenantAutomationExecutionService> automationExecutionServiceProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
        this.automationExecutionServiceProvider = automationExecutionServiceProvider;
    }

    /**
     * 预检线索 CSV，返回通用字段错误、线索重复错误、负责人错误和空负责人分配策略错误，不写线索表。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewLeads(Long tenantId, Long currentUserId, String roleCode,
                                            Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(currentUserId, "当前用户不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "lead", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<Map<String, Object>> rowErrors = copyRows(baseSummary.get("rowErrors"));
        List<LeadImportRow> rows = parseRows(input);
        LeadDuplicateContext duplicateContext = duplicateContext(tenantId);
        LeadImportValidation validation = validateRows(tenantId, currentUserId, roleCode, rows, duplicateContext,
                normalizeAssignmentStrategy(input.get("assignmentStrategy")));
        rowErrors.addAll(validation.rowErrors);

        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRowCount(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("duplicateRows", validation.duplicateLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "lead", "imported", false, "summary", summary);
    }

    /**
     * 正式导入线索 CSV，默认跳过重复行和错误行，空负责人按 auto 或 pool 策略处理。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importLeads(Long tenantId, Long actorUserId, String roleCode,
                                           Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作者不能为空");
        Map<String, Object> input = requiredBody(body);
        String assignmentStrategy = normalizeAssignmentStrategy(input.get("assignmentStrategy"));
        Map<String, Object> preview = previewLeads(tenantId, actorUserId, roleCode, input);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> rowErrors = copyRows(summary.get("rowErrors"));
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(rowErrors);
        List<LeadImportRow> rows = parseRows(input);
        List<Lead> leadsToCreate = new ArrayList<>();
        List<Map<String, Object>> createdRecords = new ArrayList<>();
        int skippedDuplicateCount = 0;
        int errorRows = 0;

        for (LeadImportRow row : rows) {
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
            leadsToCreate.add(leadFromRow(tenantId, row));
        }
        ensureLeadCapacity(tenantId, leadsToCreate.size());

        int automationTriggeredCount = 0;
        for (Lead lead : leadsToCreate) {
            requireLeadMapper().insert(lead);
            createdRecords.add(createdRecord("lead", lead.getId(), null));
            if (shouldTriggerAutoAssignment(lead, assignmentStrategy)) {
                executeLeadCreatedAutomation(tenantId, actorUserId, lead);
                automationTriggeredCount++;
            }
        }
        return row("tenantId", tenantId, "objectType", "lead", "imported", true,
                "createdCount", leadsToCreate.size(),
                "skippedDuplicateCount", skippedDuplicateCount,
                "errorRows", errorRows,
                "automationTriggeredCount", automationTriggeredCount,
                "assignmentStrategy", assignmentStrategy,
                "createdRecords", createdRecords,
                "rowErrors", rowErrors);
    }

    /**
     * 记录本次导入新建线索标识，后续回滚预览只处理当前批次创建的数据。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 叠加线索业务校验，包括名称/手机号/邮箱重复、负责人有效性和空负责人策略选择。
     */
    private LeadImportValidation validateRows(Long tenantId, Long currentUserId, String roleCode,
                                              List<LeadImportRow> rows, LeadDuplicateContext duplicateContext,
                                              String assignmentStrategy) {
        LeadImportValidation validation = new LeadImportValidation();
        Set<String> seenNames = new LinkedHashSet<>();
        Set<String> seenPhones = new LinkedHashSet<>();
        Set<String> seenEmails = new LinkedHashSet<>();
        for (LeadImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            validateDuplicateValue(row, "name", "name", "线索重复，存在重复线索",
                    duplicateContext.names, seenNames, validation);
            validateDuplicateValue(row, "phone", "phone", "手机号重复，存在重复线索",
                    duplicateContext.phones, seenPhones, validation);
            validateDuplicateValue(row, "email", "email", "邮箱重复，存在重复线索",
                    duplicateContext.emails, seenEmails, validation);
            validateOwnerAndStrategy(tenantId, currentUserId, roleCode, row, assignmentStrategy, validation);
        }
        return validation;
    }

    /**
     * 校验单个重复维度，历史已有或本批重复都会标记为可跳过的重复错误。
     */
    private void validateDuplicateValue(LeadImportRow row, String fieldCode, String duplicateType, String reason,
                                        Set<String> existingValues, Set<String> seenValues,
                                        LeadImportValidation validation) {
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
     * 校验负责人和分配策略，普通成员只能导入给自己，空负责人必须明确进入自动分配或线索池。
     */
    private void validateOwnerAndStrategy(Long tenantId, Long currentUserId, String roleCode, LeadImportRow row,
                                          String assignmentStrategy, LeadImportValidation validation) {
        String ownerValue = optionalString(row.value("ownerUserId"));
        if (ownerValue == null) {
            if (assignmentStrategy == null) {
                validation.addError(row.lineNumber, "ownerUserId", "负责人为空，请选择分配策略");
            }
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
            return;
        }
        if (!canAssignImportedLeadTo(roleCode, currentUserId, ownerUserId)) {
            validation.addError(row.lineNumber, "ownerUserId", "无权将线索导入给其他负责人");
        }
    }

    /**
     * 构造线索实体，租户编号来自服务端上下文，公司和备注仅来自受控模板字段。
     */
    private Lead leadFromRow(Long tenantId, LeadImportRow row) {
        Long ownerUserId = optionalLong(row.value("ownerUserId"));
        Lead lead = new Lead(null, tenantId,
                requiredString(row.value("name"), "线索姓名不能为空"),
                requiredString(row.value("source"), "线索来源不能为空"),
                ownerUserId);
        lead.updateContactInfo(normalizedPhoneForStore(row.value("phone")), normalizedEmailForStore(row.value("email")));
        lead.updateImportProfile(optionalString(row.value("company")), optionalString(row.value("remark")));
        return lead;
    }

    /**
     * 加载当前租户已有线索重复索引，重复识别不得跨租户比较。
     */
    private LeadDuplicateContext duplicateContext(Long tenantId) {
        LeadDuplicateContext context = new LeadDuplicateContext();
        List<Lead> leads = requireLeadMapper().selectList(new QueryWrapper<Lead>().eq("tenant_id", tenantId));
        if (leads == null) {
            return context;
        }
        for (Lead lead : leads) {
            if (lead == null || !tenantId.equals(lead.getTenantId())) {
                continue;
            }
            addNormalized(context.names, "name", lead.getName());
            addNormalized(context.phones, "phone", lead.getPhone());
            addNormalized(context.emails, "email", lead.getEmail());
        }
        return context;
    }

    /**
     * 解析请求体中的 CSV 内容，表头支持导入模板展示名、字段编码和常见业务别名。
     */
    private List<LeadImportRow> parseRows(Map<String, Object> body) {
        String content = requiredString(body.get("content"), "导入 CSV 内容不能为空");
        List<CsvRow> csvRows = parseCsv(content);
        if (csvRows.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        List<String> fieldsByIndex = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, leadFieldAliases(), body.get("fieldMapping"));
        List<LeadImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            CsvRow csvRow = csvRows.get(i);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < fieldsByIndex.size(); column++) {
                String field = fieldsByIndex.get(column);
                if (field != null) {
                    values.put(field, column < csvRow.columns.size() ? optionalString(csvRow.columns.get(column)) : null);
                }
            }
            rows.add(new LeadImportRow(csvRow.lineNumber, values, isBlankRow(csvRow.columns)));
        }
        return rows;
    }

    /**
     * 将表头转换为线索导入字段编码，未知表头由通用预检服务生成表头错误。
     */
    private List<String> fieldsByIndex(List<String> headers) {
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            fields.add(leadField(optionalString(header)));
        }
        return fields;
    }

    /**
     * 识别线索导入支持的中文表头和字段编码。
     */
    private String leadField(String header) {
        if (header == null) {
            return null;
        }
        return leadFieldAliases().get(header);
    }

    /**
     * 返回线索导入表头别名，字段必须来自导入模板的线索白名单。
     */
    private Map<String, String> leadFieldAliases() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("线索姓名", "name");
        fields.put("线索名称", "name");
        fields.put("姓名", "name");
        fields.put("name", "name");
        fields.put("公司", "company");
        fields.put("company", "company");
        fields.put("来源", "source");
        fields.put("线索来源", "source");
        fields.put("source", "source");
        fields.put("手机号", "phone");
        fields.put("电话", "phone");
        fields.put("phone", "phone");
        fields.put("邮箱", "email");
        fields.put("email", "email");
        fields.put("负责人", "ownerUserId");
        fields.put("ownerUserId", "ownerUserId");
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
     * 判断整行是否为空，空行不参与预检和正式导入。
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
     * 判断当前角色是否可以将导入线索指定给目标负责人，普通成员只能指定自己。
     */
    private boolean canAssignImportedLeadTo(String roleCode, Long currentUserId, Long ownerUserId) {
        if (canAssignAllLeads(roleCode)) {
            return true;
        }
        return currentUserId != null && currentUserId.equals(ownerUserId);
    }

    /**
     * 判断角色是否具备跨负责人导入能力。
     */
    private boolean canAssignAllLeads(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode);
    }

    /**
     * 判断是否需要触发线索创建自动化，只有空负责人且选择 auto 策略时才交给租户自动化规则处理。
     */
    private boolean shouldTriggerAutoAssignment(Lead lead, String assignmentStrategy) {
        return lead.getOwnerUserId() == null && "auto".equals(assignmentStrategy);
    }

    /**
     * 线索落库后触发自动化，自动化失败不反向破坏已导入线索，失败细节由自动化日志承接。
     */
    private void executeLeadCreatedAutomation(Long tenantId, Long actorUserId, Lead lead) {
        TenantAutomationExecutionService service = automationExecutionService();
        if (service == null) {
            return;
        }
        try {
            service.executeLeadCreated(tenantId, actorUserId, lead);
        } catch (RuntimeException ex) {
            // 导入主流程已经完成落库，自动化是后置分配动作，异常不能导致本批数据回滚为不可解释状态。
        }
    }

    /**
     * 导入前按实际创建数量校验线索容量，重复和错误行不占用套餐额度。
     */
    private void ensureLeadCapacity(Long tenantId, int requestedCount) {
        if (requestedCount <= 0) {
            return;
        }
        PlanEntitlementService service = planEntitlementService();
        if (service != null) {
            // 批量导入必须先校验数据导入功能权益，再按实际新增数量占用线索容量。
            service.ensureFeatureEnabled(tenantId, CommercialFeatureEntitlements.DATA_IMPORT);
            service.ensureLeadCapacity(tenantId, requestedCount);
        }
    }

    /**
     * 规范化分配策略，auto 表示使用租户自动化分配规则，pool 表示进入未分配线索池。
     */
    private String normalizeAssignmentStrategy(Object value) {
        String strategy = optionalString(value);
        if (strategy == null) {
            return null;
        }
        if ("auto".equals(strategy) || "pool".equals(strategy)) {
            return strategy;
        }
        throw new IllegalArgumentException("线索分配策略只能是 auto 或 pool");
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
     * 统计非空数据行数量，用于通用预检摘要缺失时兜底。
     */
    private int nonBlankRowCount(List<LeadImportRow> rows) {
        int count = 0;
        for (LeadImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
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
            String phone = text.replaceAll("[\\s\\-()（）]", "");
            return phone.isEmpty() ? null : phone;
        }
        if ("email".equals(fieldCode)) {
            return text.toLowerCase(Locale.ROOT);
        }
        return text.toLowerCase(Locale.ROOT);
    }

    /**
     * 规范化入库手机号，和重复比较使用同一分隔符清理口径。
     */
    private String normalizedPhoneForStore(String value) {
        String phone = normalizedDuplicateValue("phone", value);
        return phone == null ? null : phone;
    }

    /**
     * 规范化入库邮箱，避免同一邮箱因大小写差异被拆成多条线索。
     */
    private String normalizedEmailForStore(String value) {
        String email = normalizedDuplicateValue("email", value);
        return email == null ? null : email;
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
     * 读取可选负责人编号，未填写时返回空用于线索池或自动分配。
     */
    private Long optionalLong(Object value) {
        String text = optionalString(value);
        return text == null ? null : Long.valueOf(text);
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
     * 获取线索 Mapper。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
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
     * 获取套餐权益服务，缺失时保持测试和本地轻量环境兼容。
     */
    private PlanEntitlementService planEntitlementService() {
        return planEntitlementServiceProvider == null ? null : planEntitlementServiceProvider.getIfAvailable();
    }

    /**
     * 获取自动化执行服务，缺失时仅跳过后置分配动作。
     */
    private TenantAutomationExecutionService automationExecutionService() {
        return automationExecutionServiceProvider == null ? null : automationExecutionServiceProvider.getIfAvailable();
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
     * 线索导入 CSV 行，保存源文件行号和值映射。
     */
    private static class LeadImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;

        /**
         * 创建线索导入行。
         */
        private LeadImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 线索重复索引，分别保存名称、手机号和邮箱。
     */
    private static class LeadDuplicateContext {
        private final Set<String> names = new LinkedHashSet<>();
        private final Set<String> phones = new LinkedHashSet<>();
        private final Set<String> emails = new LinkedHashSet<>();
    }

    /**
     * 线索导入业务校验结果，包含追加行级错误和重复行号。
     */
    private class LeadImportValidation {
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
