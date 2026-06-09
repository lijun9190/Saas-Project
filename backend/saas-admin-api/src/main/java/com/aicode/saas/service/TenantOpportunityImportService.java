package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantSalesProcessService.SalesStageDefinition;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户商机导入服务，负责商机 CSV 的客户关联、负责人、销售流程和金额后端校验。
 */
@Service
public class TenantOpportunityImportService {
    private static final int MAX_AMOUNT_CENT = Integer.MAX_VALUE;

    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;

    /**
     * 注入商机导入依赖，通用预检负责字段白名单，业务预检负责客户、阶段和负责人边界。
     */
    @Autowired
    public TenantOpportunityImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                          ObjectProvider<CustomerMapper> customerMapperProvider,
                                          ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                          ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                          ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                          ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 预检商机 CSV，叠加客户唯一关联、数据范围、负责人账号、销售阶段和金额校验，不写商机表。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewOpportunities(Long tenantId, Long currentUserId, String roleCode,
                                                    Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(currentUserId, "当前用户不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "opportunity", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<OpportunityImportRow> rows = parseRows(input);
        List<Map<String, Object>> rowErrors = suppressCustomerNameRequiredWhenCustomerNoPresent(
                copyRows(baseSummary.get("rowErrors")), rows);
        OpportunityImportContext context = opportunityImportContext(tenantId);
        OpportunityImportValidation validation = validateRows(tenantId, currentUserId, roleCode, rows, context);
        rowErrors.addAll(validation.rowErrors);

        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRowCount(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "opportunity", "imported", false, "summary", summary);
    }

    /**
     * 正式导入商机 CSV，只创建通过预检的商机，客户、负责人和阶段全部以服务端解析结果为准。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importOpportunities(Long tenantId, Long actorUserId, String roleCode,
                                                   Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作者不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> preview = previewOpportunities(tenantId, actorUserId, roleCode, input);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> rowErrors = copyRows(summary.get("rowErrors"));
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(rowErrors);
        List<OpportunityImportRow> rows = parseRows(input);
        OpportunityImportContext context = opportunityImportContext(tenantId);
        int createdCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();

        for (OpportunityImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            List<Map<String, Object>> errors = errorsByLine.get(row.lineNumber);
            if (errors != null && !errors.isEmpty()) {
                errorRows++;
                continue;
            }
            Opportunity opportunity = opportunityFromRow(tenantId, row, context);
            requireOpportunityMapper().insert(opportunity);
            createdRecords.add(createdRecord("opportunity", opportunity.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "opportunity", "imported", true,
                "createdCount", createdCount,
                "errorRows", errorRows,
                "createdRecords", createdRecords,
                "rowErrors", rowErrors);
    }

    /**
     * 记录本次导入新建商机标识，供后续回滚预览判断影响范围。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 对每行商机执行客户关联、负责人、阶段、金额和成员数据范围校验。
     */
    private OpportunityImportValidation validateRows(Long tenantId, Long currentUserId, String roleCode,
                                                     List<OpportunityImportRow> rows,
                                                     OpportunityImportContext context) {
        OpportunityImportValidation validation = new OpportunityImportValidation();
        for (OpportunityImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            if (customer == null) {
                validation.addError(row.lineNumber, customerFieldForError(row), "客户不存在或无法唯一关联");
            } else if (!canWriteCustomer(customer, currentUserId, roleCode)) {
                validation.addError(row.lineNumber, "customerNo", "无权为该客户导入商机");
            }
            validateOwner(tenantId, currentUserId, roleCode, row, validation);
            validatePipelineAndStage(tenantId, row, validation);
            validateAmount(row, validation);
            validateExpectedCloseDate(row, validation);
            validateImportProfile(row, validation);
        }
        return validation;
    }

    /**
     * 解析行对应客户，客户编号优先，客户名称必须在当前租户内唯一。
     */
    private Customer resolveCustomer(OpportunityImportRow row, OpportunityImportContext context) {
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
    private String customerFieldForError(OpportunityImportRow row) {
        return optionalString(row.value("customerNo")) == null ? "customerName" : "customerNo";
    }

    /**
     * 普通成员只能为本人负责客户导入商机，管理员和 owner 可导入全量客户。
     */
    private boolean canWriteCustomer(Customer customer, Long currentUserId, String roleCode) {
        return canManageAllCrm(roleCode) || currentUserId.equals(customer.getOwnerUserId());
    }

    /**
     * 校验负责人必须是当前租户 active 成员且账号可用，普通成员只能指定自己。
     */
    private void validateOwner(Long tenantId, Long currentUserId, String roleCode, OpportunityImportRow row,
                               OpportunityImportValidation validation) {
        Long ownerUserId = parseOwner(row, validation);
        if (ownerUserId == null) {
            return;
        }
        if (!isAssignableTenantMember(tenantId, ownerUserId)) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人无效或不属于当前租户");
            return;
        }
        if (!canManageAllCrm(roleCode) && !currentUserId.equals(ownerUserId)) {
            validation.addError(row.lineNumber, "ownerUserId", "无权将商机导入给其他负责人");
        }
    }

    /**
     * 读取负责人用户编号，格式错误直接追加行级错误。
     */
    private Long parseOwner(OpportunityImportRow row, OpportunityImportValidation validation) {
        String ownerValue = optionalString(row.value("ownerUserId"));
        if (ownerValue == null) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人不能为空");
            return null;
        }
        try {
            return Long.valueOf(ownerValue);
        } catch (NumberFormatException ex) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人格式无效");
            return null;
        }
    }

    /**
     * 校验销售管道和阶段必须能由租户销售流程解析，避免导入绕过销售漏斗配置。
     */
    private void validatePipelineAndStage(Long tenantId, OpportunityImportRow row,
                                          OpportunityImportValidation validation) {
        try {
            normalizeStage(tenantId, normalizePipelineCode(row.value("pipelineCode")), row.value("stage"));
        } catch (RuntimeException ex) {
            validation.addError(row.lineNumber, "stage", safeBusinessError(ex, "商机阶段不属于当前销售流程"));
        }
    }

    /**
     * 校验金额必须是非负整数并在商机表金额字段范围内。
     */
    private void validateAmount(OpportunityImportRow row, OpportunityImportValidation validation) {
        try {
            parseAmountCent(row.value("amountCent"));
        } catch (IllegalArgumentException ex) {
            validation.addError(row.lineNumber, "amountCent", ex.getMessage());
        }
    }

    /**
     * 校验预计成交日期格式，避免正式导入阶段才因日期解析失败中断批次。
     */
    private void validateExpectedCloseDate(OpportunityImportRow row, OpportunityImportValidation validation) {
        try {
            parseExpectedCloseDate(row.value("expectedCloseDate"));
        } catch (IllegalArgumentException ex) {
            validation.addError(row.lineNumber, "expectedCloseDate", ex.getMessage());
        }
    }

    /**
     * 校验来源和备注长度，导入错误只返回业务提示，不暴露底层字段异常。
     */
    private void validateImportProfile(OpportunityImportRow row, OpportunityImportValidation validation) {
        String source = optionalString(row.value("source"));
        if (source != null && source.length() > 64) {
            validation.addError(row.lineNumber, "source", "商机来源不能超过 64 个字符");
        }
        String remark = optionalString(row.value("remark"));
        if (remark != null && remark.length() > 500) {
            validation.addError(row.lineNumber, "remark", "商机备注不能超过 500 个字符");
        }
    }

    /**
     * 构造商机实体，客户和阶段来自服务端解析结果，导入来源和备注写入专用画像字段。
     */
    private Opportunity opportunityFromRow(Long tenantId, OpportunityImportRow row, OpportunityImportContext context) {
        Customer customer = resolveCustomer(row, context);
        Long ownerUserId = Long.valueOf(requiredString(row.value("ownerUserId"), "负责人不能为空"));
        String pipelineCode = normalizePipelineCode(row.value("pipelineCode"));
        SalesStageDefinition stageDefinition = normalizeStage(tenantId, pipelineCode, row.value("stage"));
        Opportunity opportunity = new Opportunity(null, tenantId, customer.getId(),
                requiredString(row.value("name"), "商机名称不能为空"),
                ownerUserId,
                parseAmountCent(row.value("amountCent")),
                stageDefinition.getStageCode(),
                parseExpectedCloseDate(row.value("expectedCloseDate")),
                null);
        opportunity.usePipeline(pipelineCode);
        opportunity.changeStage(stageDefinition.getStageCode(), opportunityStatusForStage(stageDefinition));
        opportunity.updateImportProfile(optionalString(row.value("source")), optionalString(row.value("remark")));
        return opportunity;
    }

    /**
     * 加载当前租户客户索引，客户编号和客户名称都只在当前租户内解析。
     */
    private OpportunityImportContext opportunityImportContext(Long tenantId) {
        OpportunityImportContext context = new OpportunityImportContext();
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        if (customers == null) {
            return context;
        }
        for (Customer customer : customers) {
            if (customer == null || !tenantId.equals(customer.getTenantId())) {
                continue;
            }
            String customerNo = optionalString(customer.getCustomerNo());
            if (customerNo != null) {
                context.customersByNo.put(customerNo, customer);
            }
            String customerName = optionalString(customer.getName());
            if (customerName != null) {
                if (!context.customersByName.containsKey(customerName)) {
                    context.customersByName.put(customerName, new ArrayList<Customer>());
                }
                context.customersByName.get(customerName).add(customer);
            }
        }
        return context;
    }

    /**
     * 解析请求体中的 CSV 内容，表头支持导入模板展示名、字段编码和常见业务别名。
     */
    private List<OpportunityImportRow> parseRows(Map<String, Object> body) {
        String content = requiredString(body.get("content"), "导入 CSV 内容不能为空");
        List<CsvRow> csvRows = parseCsv(content);
        if (csvRows.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        List<String> fieldsByIndex = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, opportunityFieldAliases(), body.get("fieldMapping"));
        List<OpportunityImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            CsvRow csvRow = csvRows.get(i);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < fieldsByIndex.size(); column++) {
                String field = fieldsByIndex.get(column);
                if (field != null) {
                    values.put(field, column < csvRow.columns.size() ? optionalString(csvRow.columns.get(column)) : null);
                }
            }
            rows.add(new OpportunityImportRow(csvRow.lineNumber, values, isBlankRow(csvRow.columns)));
        }
        return rows;
    }

    /**
     * 将表头转换为商机导入字段编码，未知表头交给通用预检服务提示。
     */
    private List<String> fieldsByIndex(List<String> headers) {
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            fields.add(opportunityField(optionalString(header)));
        }
        return fields;
    }

    /**
     * 识别商机导入支持的中文表头和字段编码。
     */
    private String opportunityField(String header) {
        if (header == null) {
            return null;
        }
        return opportunityFieldAliases().get(header);
    }

    /**
     * 返回商机导入表头别名，字段必须来自导入模板的商机白名单。
     */
    private Map<String, String> opportunityFieldAliases() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("商机名称", "name");
        fields.put("name", "name");
        fields.put("客户编号", "customerNo");
        fields.put("customerNo", "customerNo");
        fields.put("客户名称", "customerName");
        fields.put("customerName", "customerName");
        fields.put("负责人", "ownerUserId");
        fields.put("ownerUserId", "ownerUserId");
        fields.put("销售管道", "pipelineCode");
        fields.put("管道", "pipelineCode");
        fields.put("pipelineCode", "pipelineCode");
        fields.put("阶段", "stage");
        fields.put("stage", "stage");
        fields.put("金额", "amountCent");
        fields.put("amountCent", "amountCent");
        fields.put("预计成交日期", "expectedCloseDate");
        fields.put("expectedCloseDate", "expectedCloseDate");
        fields.put("来源", "source");
        fields.put("source", "source");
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
     * 当客户编号已填写时，移除通用模板对客户名称必填的错误，使编号关联可用。
     */
    private List<Map<String, Object>> suppressCustomerNameRequiredWhenCustomerNoPresent(
            List<Map<String, Object>> errors, List<OpportunityImportRow> rows) {
        Map<Integer, OpportunityImportRow> rowsByLine = new LinkedHashMap<>();
        for (OpportunityImportRow row : rows) {
            rowsByLine.put(row.lineNumber, row);
        }
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            OpportunityImportRow row = lineNumber == null ? null : rowsByLine.get(lineNumber);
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
     * 校验用户是否可作为当前租户商机负责人。
     */
    private boolean isAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMember member = requireTenantMemberMapper().selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", ownerUserId)
                .eq("status", "active"));
        if (member == null || !tenantId.equals(member.getTenantId()) || !ownerUserId.equals(member.getUserId())) {
            return false;
        }
        UserAccount account = requireUserAccountMapper().selectById(ownerUserId);
        return account != null && "active".equals(account.getStatus());
    }

    /**
     * 管理员和 owner 可导入全量 CRM 数据，普通成员受本人负责人范围限制。
     */
    private boolean canManageAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode);
    }

    /**
     * 规范化销售管道编码，销售流程服务缺失时沿用默认管道。
     */
    private String normalizePipelineCode(Object value) {
        String pipelineCode = optionalString(value);
        TenantSalesProcessService service = salesProcessService();
        if (service != null) {
            String normalized = service.normalizePipelineCode(pipelineCode);
            return optionalString(normalized) == null ? "default" : normalized;
        }
        return pipelineCode == null ? "default" : pipelineCode;
    }

    /**
     * 按租户销售流程解析阶段，配置服务缺失时只接受内置五阶段。
     */
    private SalesStageDefinition normalizeStage(Long tenantId, String pipelineCode, Object value) {
        TenantSalesProcessService service = salesProcessService();
        if (service != null) {
            return service.normalizeStage(tenantId, pipelineCode, value);
        }
        String stage = optionalString(value);
        if (stage == null) {
            stage = "qualified";
        }
        if ("qualified".equals(stage) || "proposal".equals(stage) || "negotiation".equals(stage)
                || "won".equals(stage) || "lost".equals(stage)) {
            return new SalesStageDefinition(stage, stage, opportunityStatusForStage(stage));
        }
        throw new IllegalArgumentException("商机阶段不属于当前销售流程");
    }

    /**
     * 根据阶段定义推导商机状态，保持与商机命令服务的销售漏斗口径一致。
     */
    private String opportunityStatusForStage(SalesStageDefinition definition) {
        TenantSalesProcessService service = salesProcessService();
        if (service != null) {
            return service.stageStatus(definition);
        }
        return opportunityStatusForStage(definition.getStageCode());
    }

    /**
     * 根据内置阶段推导商机状态。
     */
    private String opportunityStatusForStage(String stage) {
        if ("won".equals(stage)) {
            return "won";
        }
        if ("lost".equals(stage)) {
            return "lost";
        }
        return "open";
    }

    /**
     * 解析金额分，空值按 0 写入，非负校验必须在后端执行。
     */
    private Integer parseAmountCent(String value) {
        String text = optionalString(value);
        if (text == null) {
            return 0;
        }
        long amount;
        try {
            amount = Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("金额格式无效");
        }
        if (amount < 0L) {
            throw new IllegalArgumentException("金额不能小于 0");
        }
        if (amount > MAX_AMOUNT_CENT) {
            throw new IllegalArgumentException("金额超过系统支持范围");
        }
        return (int) amount;
    }

    /**
     * 解析预计成交日期，空值表示历史数据没有该计划日期。
     */
    private LocalDate parseExpectedCloseDate(String value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("预计成交日期格式必须是 yyyy-MM-dd");
        }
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
     * 统计非空数据行数量。
     */
    private int nonBlankRowCount(List<OpportunityImportRow> rows) {
        int count = 0;
        for (OpportunityImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
    }

    /**
     * 清理销售流程异常，只回显业务错误，避免底层异常细节外泄。
     */
    private String safeBusinessError(RuntimeException ex, String defaultMessage) {
        String message = optionalString(ex.getMessage());
        return message == null ? defaultMessage : message;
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
     * 获取商机 Mapper。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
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
     * 获取用户账号 Mapper。
     */
    private UserAccountMapper requireUserAccountMapper() {
        UserAccountMapper mapper = userAccountMapperProvider == null ? null : userAccountMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("用户账号组件不可用");
        }
        return mapper;
    }

    /**
     * 获取销售流程服务，缺失时使用内置默认流程。
     */
    private TenantSalesProcessService salesProcessService() {
        return salesProcessServiceProvider == null ? null : salesProcessServiceProvider.getIfAvailable();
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
     * 商机导入 CSV 行，保存源文件行号和值映射。
     */
    private static class OpportunityImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;

        /**
         * 创建商机导入行。
         */
        private OpportunityImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 商机导入上下文，保存客户编号和名称关联索引。
     */
    private static class OpportunityImportContext {
        private final Map<String, Customer> customersByNo = new LinkedHashMap<>();
        private final Map<String, List<Customer>> customersByName = new LinkedHashMap<>();
    }

    /**
     * 商机导入业务校验结果，包含追加行级错误。
     */
    private class OpportunityImportValidation {
        private final List<Map<String, Object>> rowErrors = new ArrayList<>();

        /**
         * 添加普通行级错误。
         */
        private void addError(int lineNumber, String fieldCode, String reason) {
            rowErrors.add(row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason));
        }
    }
}
