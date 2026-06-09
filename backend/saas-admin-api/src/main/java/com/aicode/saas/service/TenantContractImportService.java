package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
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
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户合同导入服务，负责合同 CSV 的编号唯一性、客户关联、负责人、状态和金额后端校验。
 */
@Service
public class TenantContractImportService {
    private static final Set<String> FALLBACK_CONTRACT_STATUSES = new LinkedHashSet<>(
            Arrays.asList("active", "voided", "expired", "terminated", "pending_approval", "rejected"));

    private final ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider;
    private final ObjectProvider<TenantStageConfigService> stageConfigServiceProvider;

    /**
     * 注入合同导入依赖，通用预检负责字段白名单，业务预检负责编号、客户、负责人和状态边界。
     */
    @Autowired
    public TenantContractImportService(ObjectProvider<TenantImportPreviewService> importPreviewServiceProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<ContractMapper> contractMapperProvider,
                                       ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                       ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                       ObjectProvider<TenantNumberingRuleService> numberingRuleServiceProvider,
                                       ObjectProvider<TenantStageConfigService> stageConfigServiceProvider) {
        this.importPreviewServiceProvider = importPreviewServiceProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.numberingRuleServiceProvider = numberingRuleServiceProvider;
        this.stageConfigServiceProvider = stageConfigServiceProvider;
    }

    /**
     * 预检合同 CSV，叠加客户关联、合同编号唯一性、金额、状态和负责人校验，不写合同表。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewContracts(Long tenantId, Long currentUserId, String roleCode,
                                                Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(currentUserId, "当前用户不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> basePreview = requireImportPreviewService().previewCsv(tenantId, "contract", input);
        Map<String, Object> baseSummary = basePreview.get("summary") instanceof Map
                ? (Map<String, Object>) basePreview.get("summary") : new LinkedHashMap<String, Object>();
        List<ContractImportRow> rows = parseRows(input);
        List<Map<String, Object>> rowErrors = suppressCustomerNameRequiredWhenCustomerNoPresent(
                copyRows(baseSummary.get("rowErrors")), rows);
        ContractImportContext context = contractImportContext(tenantId);
        ContractImportValidation validation = validateRows(tenantId, currentUserId, roleCode, rows, context);
        rowErrors.addAll(validation.rowErrors);

        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRowCount(rows));
        Set<Integer> errorLines = errorLines(rowErrors);
        Map<String, Object> summary = new LinkedHashMap<>(baseSummary);
        summary.put("totalRows", totalRows);
        summary.put("validRows", Math.max(totalRows - errorLines.size(), 0));
        summary.put("errorRows", errorLines.size());
        summary.put("rowErrors", rowErrors);
        return row("tenantId", tenantId, "objectType", "contract", "imported", false, "summary", summary);
    }

    /**
     * 正式导入合同 CSV，只创建通过预检的合同；空合同编号在写入前按租户编号规则生成。
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> importContracts(Long tenantId, Long actorUserId, String roleCode,
                                               Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作者不能为空");
        Map<String, Object> input = requiredBody(body);
        Map<String, Object> preview = previewContracts(tenantId, actorUserId, roleCode, input);
        Map<String, Object> summary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> rowErrors = copyRows(summary.get("rowErrors"));
        Map<Integer, List<Map<String, Object>>> errorsByLine = errorsByLine(rowErrors);
        List<ContractImportRow> rows = parseRows(input);
        ContractImportContext context = contractImportContext(tenantId);
        int createdCount = 0;
        int errorRows = 0;
        List<Map<String, Object>> createdRecords = new ArrayList<>();

        for (ContractImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            List<Map<String, Object>> errors = errorsByLine.get(row.lineNumber);
            if (errors != null && !errors.isEmpty()) {
                errorRows++;
                continue;
            }
            Contract contract = contractFromRow(tenantId, actorUserId, row, context);
            requireContractMapper().insert(contract);
            createdRecords.add(createdRecord("contract", contract.getId(), row.lineNumber));
            createdCount++;
        }
        return row("tenantId", tenantId, "objectType", "contract", "imported", true,
                "createdCount", createdCount,
                "errorRows", errorRows,
                "createdRecords", createdRecords,
                "rowErrors", rowErrors);
    }

    /**
     * 记录本次导入新建合同标识，后续回滚预览基于该摘要定位批次影响。
     */
    private Map<String, Object> createdRecord(String objectType, Long objectId, Integer lineNumber) {
        return row("objectType", objectType, "objectId", objectId, "lineNumber", lineNumber);
    }

    /**
     * 对每行合同执行客户、编号、金额、日期、状态、负责人和成员数据范围校验。
     */
    private ContractImportValidation validateRows(Long tenantId, Long currentUserId, String roleCode,
                                                  List<ContractImportRow> rows, ContractImportContext context) {
        ContractImportValidation validation = new ContractImportValidation();
        Set<String> seenContractNos = new LinkedHashSet<>();
        for (ContractImportRow row : rows) {
            if (row.blank) {
                continue;
            }
            Customer customer = resolveCustomer(row, context);
            if (customer == null) {
                validation.addError(row.lineNumber, customerFieldForError(row), "客户不存在或无法唯一关联");
            } else if (!canWriteCustomer(customer, currentUserId, roleCode)) {
                validation.addError(row.lineNumber, "customerNo", "无权为该客户导入合同");
            }
            validateContractNo(row, context.existingContractNos, seenContractNos, validation);
            validateOwner(tenantId, currentUserId, roleCode, row, validation);
            validateAmount(row, validation);
            validateDates(row, validation);
            validateStatus(tenantId, row, validation);
            validateImportProfile(row, validation);
        }
        return validation;
    }

    /**
     * 校验合同编号在租户内唯一，本批文件重复也视为错误。
     */
    private void validateContractNo(ContractImportRow row, Set<String> existingNos, Set<String> seenNos,
                                    ContractImportValidation validation) {
        String contractNo = optionalString(row.value("contractNo"));
        if (contractNo == null) {
            if (numberingRuleService() == null) {
                validation.addError(row.lineNumber, "contractNo", "合同编号为空时编号服务不可用");
            }
            return;
        }
        String normalized = contractNo.toLowerCase();
        if (existingNos.contains(normalized) || seenNos.contains(normalized)) {
            validation.addError(row.lineNumber, "contractNo", "合同编号已存在");
            return;
        }
        seenNos.add(normalized);
    }

    /**
     * 校验负责人必须是当前租户 active 成员且账号可用，普通成员只能指定自己。
     */
    private void validateOwner(Long tenantId, Long currentUserId, String roleCode, ContractImportRow row,
                               ContractImportValidation validation) {
        Long ownerUserId = parseOwner(row, currentUserId, validation);
        if (ownerUserId == null) {
            return;
        }
        if (!isAssignableTenantMember(tenantId, ownerUserId)) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人无效或不属于当前租户");
            return;
        }
        if (!canManageAllCrm(roleCode) && !currentUserId.equals(ownerUserId)) {
            validation.addError(row.lineNumber, "ownerUserId", "无权将合同导入给其他负责人");
        }
    }

    /**
     * 读取负责人用户编号，未填写时回退当前操作者。
     */
    private Long parseOwner(ContractImportRow row, Long defaultOwnerUserId, ContractImportValidation validation) {
        String ownerValue = optionalString(row.value("ownerUserId"));
        if (ownerValue == null) {
            return defaultOwnerUserId;
        }
        try {
            return Long.valueOf(ownerValue);
        } catch (NumberFormatException ex) {
            validation.addError(row.lineNumber, "ownerUserId", "负责人格式无效");
            return null;
        }
    }

    /**
     * 校验合同金额必须是非负整数，不能依赖前端格式化或脱敏展示。
     */
    private void validateAmount(ContractImportRow row, ContractImportValidation validation) {
        try {
            parseAmountCent(row.value("amountCent"));
        } catch (IllegalArgumentException ex) {
            validation.addError(row.lineNumber, "amountCent", ex.getMessage());
        }
    }

    /**
     * 校验合同开始和结束日期格式，并阻止结束日期早于开始日期。
     */
    private void validateDates(ContractImportRow row, ContractImportValidation validation) {
        try {
            LocalDate startDate = parseDate(row.value("startDate"), "开始日期格式必须是 yyyy-MM-dd");
            LocalDate endDate = parseDate(row.value("endDate"), "结束日期格式必须是 yyyy-MM-dd");
            if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
                validation.addError(row.lineNumber, "endDate", "结束日期不能早于开始日期");
            }
        } catch (IllegalArgumentException ex) {
            String fieldCode = ex.getMessage().startsWith("开始") ? "startDate" : "endDate";
            validation.addError(row.lineNumber, fieldCode, ex.getMessage());
        }
    }

    /**
     * 校验合同状态必须来自租户合同状态配置，配置缺失时使用内置安全状态集合。
     */
    private void validateStatus(Long tenantId, ContractImportRow row, ContractImportValidation validation) {
        String status = normalizeStatus(row.value("status"));
        if (!allowedContractStatuses(tenantId).contains(status)) {
            validation.addError(row.lineNumber, "status", "合同状态无效");
        }
    }

    /**
     * 校验合同类型和备注长度，附件本轮不参与批量导入。
     */
    private void validateImportProfile(ContractImportRow row, ContractImportValidation validation) {
        String contractType = optionalString(row.value("contractType"));
        if (contractType != null && contractType.length() > 32) {
            validation.addError(row.lineNumber, "contractType", "合同类型不能超过 32 个字符");
        }
        String remark = optionalString(row.value("remark"));
        if (remark != null && remark.length() > 500) {
            validation.addError(row.lineNumber, "remark", "合同备注不能超过 500 个字符");
        }
    }

    /**
     * 构造合同实体，合同编号可由租户编号规则补齐，客户和负责人均来自服务端校验结果。
     */
    private Contract contractFromRow(Long tenantId, Long actorUserId, ContractImportRow row,
                                     ContractImportContext context) {
        Customer customer = resolveCustomer(row, context);
        LocalDate startDate = parseDate(row.value("startDate"), "开始日期格式必须是 yyyy-MM-dd");
        String contractNo = optionalString(row.value("contractNo"));
        if (contractNo == null) {
            contractNo = nextContractNo(tenantId, startDate);
        }
        Long ownerUserId = optionalLong(row.value("ownerUserId"), actorUserId);
        Contract contract = new Contract(null, tenantId, customer.getId(), null, null,
                contractNo,
                contractName(customer, contractNo),
                parseAmountCent(row.value("amountCent")),
                null,
                startDate,
                parseDate(row.value("endDate"), "结束日期格式必须是 yyyy-MM-dd"),
                normalizeStatus(row.value("status")),
                actorUserId);
        contract.updateImportProfile(optionalString(row.value("contractType")), ownerUserId, optionalString(row.value("remark")));
        return contract;
    }

    /**
     * 解析行对应客户，客户编号优先，客户名称必须在当前租户内唯一。
     */
    private Customer resolveCustomer(ContractImportRow row, ContractImportContext context) {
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
    private String customerFieldForError(ContractImportRow row) {
        return optionalString(row.value("customerNo")) == null ? "customerName" : "customerNo";
    }

    /**
     * 普通成员只能为本人负责客户导入合同。
     */
    private boolean canWriteCustomer(Customer customer, Long currentUserId, String roleCode) {
        return canManageAllCrm(roleCode) || currentUserId.equals(customer.getOwnerUserId());
    }

    /**
     * 加载客户和合同编号索引，重复识别不得跨租户比较。
     */
    private ContractImportContext contractImportContext(Long tenantId) {
        ContractImportContext context = new ContractImportContext();
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
        if (customers != null) {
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
        }
        List<Contract> contracts = requireContractMapper().selectList(new QueryWrapper<Contract>().eq("tenant_id", tenantId));
        if (contracts != null) {
            for (Contract contract : contracts) {
                if (contract != null && tenantId.equals(contract.getTenantId())
                        && optionalString(contract.getContractNo()) != null) {
                    context.existingContractNos.add(contract.getContractNo().toLowerCase());
                }
            }
        }
        return context;
    }

    /**
     * 解析请求体中的 CSV 内容，表头支持导入模板展示名、字段编码和常见业务别名。
     */
    private List<ContractImportRow> parseRows(Map<String, Object> body) {
        String content = requiredString(body.get("content"), "导入 CSV 内容不能为空");
        List<CsvRow> csvRows = parseCsv(content);
        if (csvRows.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        List<String> fieldsByIndex = TenantImportFieldMappingSupport.fieldsByIndex(
                csvRows.get(0).columns, contractFieldAliases(), body.get("fieldMapping"));
        List<ContractImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            CsvRow csvRow = csvRows.get(i);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < fieldsByIndex.size(); column++) {
                String field = fieldsByIndex.get(column);
                if (field != null) {
                    values.put(field, column < csvRow.columns.size() ? optionalString(csvRow.columns.get(column)) : null);
                }
            }
            rows.add(new ContractImportRow(csvRow.lineNumber, values, isBlankRow(csvRow.columns)));
        }
        return rows;
    }

    /**
     * 将表头转换为合同导入字段编码，未知表头交给通用预检服务提示。
     */
    private List<String> fieldsByIndex(List<String> headers) {
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            fields.add(contractField(optionalString(header)));
        }
        return fields;
    }

    /**
     * 识别合同导入支持的中文表头和字段编码。
     */
    private String contractField(String header) {
        if (header == null) {
            return null;
        }
        return contractFieldAliases().get(header);
    }

    /**
     * 返回合同导入表头别名，字段必须来自导入模板的合同白名单。
     */
    private Map<String, String> contractFieldAliases() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("合同编号", "contractNo");
        fields.put("contractNo", "contractNo");
        fields.put("客户编号", "customerNo");
        fields.put("customerNo", "customerNo");
        fields.put("客户名称", "customerName");
        fields.put("customerName", "customerName");
        fields.put("合同类型", "contractType");
        fields.put("contractType", "contractType");
        fields.put("金额", "amountCent");
        fields.put("amountCent", "amountCent");
        fields.put("开始日期", "startDate");
        fields.put("startDate", "startDate");
        fields.put("结束日期", "endDate");
        fields.put("endDate", "endDate");
        fields.put("状态", "status");
        fields.put("status", "status");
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
     * 当客户编号已填写时，移除通用模板对客户名称必填的错误，使编号关联可用。
     */
    private List<Map<String, Object>> suppressCustomerNameRequiredWhenCustomerNoPresent(
            List<Map<String, Object>> errors, List<ContractImportRow> rows) {
        Map<Integer, ContractImportRow> rowsByLine = new LinkedHashMap<>();
        for (ContractImportRow row : rows) {
            rowsByLine.put(row.lineNumber, row);
        }
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            ContractImportRow row = lineNumber == null ? null : rowsByLine.get(lineNumber);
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
     * 校验用户是否可作为当前租户合同负责人。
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
     * 返回当前租户允许的合同状态集合。
     */
    @SuppressWarnings("unchecked")
    private Set<String> allowedContractStatuses(Long tenantId) {
        TenantStageConfigService service = stageConfigService();
        if (service == null) {
            return FALLBACK_CONTRACT_STATUSES;
        }
        try {
            List<Map<String, Object>> rows = service.stages(tenantId, "contract_status");
            Set<String> statuses = new LinkedHashSet<>();
            if (rows != null) {
                for (Map<String, Object> row : rows) {
                    String stageCode = optionalString(row.get("stageCode"));
                    if (stageCode != null && !Boolean.FALSE.equals(row.get("enabled"))) {
                        statuses.add(stageCode);
                    }
                }
            }
            return statuses.isEmpty() ? FALLBACK_CONTRACT_STATUSES : statuses;
        } catch (RuntimeException ex) {
            return FALLBACK_CONTRACT_STATUSES;
        }
    }

    /**
     * 规范化合同状态，未填写时按 active 导入。
     */
    private String normalizeStatus(String value) {
        String status = optionalString(value);
        return status == null ? "active" : status;
    }

    /**
     * 解析金额分，空值按 0 写入。
     */
    private Long parseAmountCent(String value) {
        String text = optionalString(value);
        if (text == null) {
            return 0L;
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
        return amount;
    }

    /**
     * 解析日期字段，空值表示历史数据没有该日期。
     */
    private LocalDate parseDate(String value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 合同编号为空时按租户自动编号规则生成，日期优先使用合同开始日期。
     */
    private String nextContractNo(Long tenantId, LocalDate startDate) {
        TenantNumberingRuleService service = numberingRuleService();
        if (service == null) {
            throw new IllegalStateException("合同编号为空时编号服务不可用");
        }
        return service.nextNumber(tenantId, "contract", startDate == null ? LocalDate.now() : startDate);
    }

    /**
     * 构造导入合同名称，导入模板首版不开放合同名称字段。
     */
    private String contractName(Customer customer, String contractNo) {
        String customerName = customer == null ? null : optionalString(customer.getName());
        if (customerName != null) {
            return customerName + "合同";
        }
        return contractNo + "合同";
    }

    /**
     * 读取可选数字参数，未传值时使用默认值。
     */
    private Long optionalLong(Object value, Long defaultValue) {
        String text = optionalString(value);
        return text == null ? defaultValue : Long.valueOf(text);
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
    private int nonBlankRowCount(List<ContractImportRow> rows) {
        int count = 0;
        for (ContractImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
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
     * 获取合同 Mapper。
     */
    private ContractMapper requireContractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同组件不可用");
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
     * 获取编号规则服务。
     */
    private TenantNumberingRuleService numberingRuleService() {
        return numberingRuleServiceProvider == null ? null : numberingRuleServiceProvider.getIfAvailable();
    }

    /**
     * 获取阶段配置服务。
     */
    private TenantStageConfigService stageConfigService() {
        return stageConfigServiceProvider == null ? null : stageConfigServiceProvider.getIfAvailable();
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
     * 合同导入 CSV 行，保存源文件行号和值映射。
     */
    private static class ContractImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;

        /**
         * 创建合同导入行。
         */
        private ContractImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 合同导入上下文，保存客户关联索引和存量合同编号。
     */
    private static class ContractImportContext {
        private final Map<String, Customer> customersByNo = new LinkedHashMap<>();
        private final Map<String, List<Customer>> customersByName = new LinkedHashMap<>();
        private final Set<String> existingContractNos = new LinkedHashSet<>();
    }

    /**
     * 合同导入业务校验结果。
     */
    private class ContractImportValidation {
        private final List<Map<String, Object>> rowErrors = new ArrayList<>();

        /**
         * 添加普通行级错误。
         */
        private void addError(int lineNumber, String fieldCode, String reason) {
            rowErrors.add(row("lineNumber", lineNumber, "fieldCode", fieldCode, "reason", reason));
        }
    }
}
