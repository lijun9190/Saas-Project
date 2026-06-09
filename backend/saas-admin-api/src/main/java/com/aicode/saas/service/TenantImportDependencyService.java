package com.aicode.saas.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户导入依赖编排服务，负责同批多对象的预检顺序、跨对象引用消解和批次结果汇总。
 */
@Service
public class TenantImportDependencyService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final List<String> IMPORT_ORDER = Arrays.asList(
            "customer", "contact", "lead", "opportunity", "contract", "ticket", "visit", "follow_record");

    private final ObjectProvider<TenantCustomerImportService> customerImportServiceProvider;
    private final ObjectProvider<TenantContactImportService> contactImportServiceProvider;
    private final ObjectProvider<TenantLeadImportService> leadImportServiceProvider;
    private final ObjectProvider<TenantOpportunityImportService> opportunityImportServiceProvider;
    private final ObjectProvider<TenantContractImportService> contractImportServiceProvider;
    private final ObjectProvider<TenantTicketImportService> ticketImportServiceProvider;
    private final ObjectProvider<TenantVisitImportService> visitImportServiceProvider;
    private final ObjectProvider<TenantFollowTaskImportService> followTaskImportServiceProvider;
    private final ObjectProvider<TenantImportJobService> importJobServiceProvider;

    /**
     * 注入各对象导入服务，编排层只负责依赖顺序和结果统计，不绕过对象服务内的租户校验。
     */
    @Autowired
    public TenantImportDependencyService(ObjectProvider<TenantCustomerImportService> customerImportServiceProvider,
                                         ObjectProvider<TenantContactImportService> contactImportServiceProvider,
                                         ObjectProvider<TenantLeadImportService> leadImportServiceProvider,
                                         ObjectProvider<TenantOpportunityImportService> opportunityImportServiceProvider,
                                         ObjectProvider<TenantContractImportService> contractImportServiceProvider,
                                         ObjectProvider<TenantTicketImportService> ticketImportServiceProvider,
                                         ObjectProvider<TenantVisitImportService> visitImportServiceProvider,
                                         ObjectProvider<TenantFollowTaskImportService> followTaskImportServiceProvider,
                                         ObjectProvider<TenantImportJobService> importJobServiceProvider) {
        this.customerImportServiceProvider = customerImportServiceProvider;
        this.contactImportServiceProvider = contactImportServiceProvider;
        this.leadImportServiceProvider = leadImportServiceProvider;
        this.opportunityImportServiceProvider = opportunityImportServiceProvider;
        this.contractImportServiceProvider = contractImportServiceProvider;
        this.ticketImportServiceProvider = ticketImportServiceProvider;
        this.visitImportServiceProvider = visitImportServiceProvider;
        this.followTaskImportServiceProvider = followTaskImportServiceProvider;
        this.importJobServiceProvider = importJobServiceProvider;
    }

    /**
     * 预检同批多对象导入，按固定依赖顺序执行对象预检并抵消可由本批上游对象满足的引用错误。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> previewBatch(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(currentUserId, "当前用户不能为空");
        List<BatchObject> objects = orderedObjects(body);
        BatchReferenceIndex referenceIndex = referenceIndex(objects);
        List<Map<String, Object>> objectResults = new ArrayList<>();
        List<Map<String, Object>> rowErrors = new ArrayList<>();
        List<Map<String, Object>> headerErrors = new ArrayList<>();
        int totalRows = 0;
        int validRows = 0;
        int errorRows = 0;
        int skippedRows = 0;

        for (BatchObject object : objects) {
            Map<String, Object> preview = previewObject(tenantId, currentUserId, roleCode, object);
            Map<String, Object> summary = preview.get("summary") instanceof Map
                    ? (Map<String, Object>) preview.get("summary") : Collections.<String, Object>emptyMap();
            Map<String, Object> objectSummary = objectPreviewSummary(object, summary, referenceIndex);
            objectResults.add(objectSummary);
            totalRows += intValue(objectSummary.get("totalRows"), 0);
            validRows += intValue(objectSummary.get("validRows"), 0);
            errorRows += intValue(objectSummary.get("errorRows"), 0);
            skippedRows += intValue(objectSummary.get("skippedRows"), 0);
            rowErrors.addAll(copyRows(objectSummary.get("rowErrors")));
            headerErrors.addAll(copyRows(objectSummary.get("headerErrors")));
        }

        Map<String, Object> summary = row("totalRows", totalRows,
                "validRows", validRows,
                "errorRows", errorRows,
                "skippedRows", skippedRows,
                "rowErrors", rowErrors,
                "headerErrors", headerErrors,
                "objectResults", objectResults);
        return row("tenantId", tenantId,
                "objectType", "batch",
                "imported", false,
                "orderedObjectTypes", orderedObjectTypes(objects),
                "summary", summary);
    }

    /**
     * 正式导入同批多对象，先复跑依赖预检；仍存在错误的对象会被跳过以避免孤儿数据。
     */
    @Transactional(rollbackFor = Exception.class)
    @SuppressWarnings("unchecked")
    public Map<String, Object> importBatch(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作者不能为空");
        List<BatchObject> objects = orderedObjects(body);
        Map<String, Object> preview = previewBatch(tenantId, actorUserId, roleCode, body);
        Map<String, Object> previewSummary = (Map<String, Object>) preview.get("summary");
        List<Map<String, Object>> previewObjectResults = copyRows(previewSummary.get("objectResults"));
        List<Map<String, Object>> objectResults = new ArrayList<>();
        List<Map<String, Object>> rowErrors = new ArrayList<>();
        List<Map<String, Object>> createdRecords = new ArrayList<>();
        int successCount = 0;
        int skipCount = 0;
        int failCount = 0;

        for (int i = 0; i < objects.size(); i++) {
            BatchObject object = objects.get(i);
            Map<String, Object> previewObject = i < previewObjectResults.size()
                    ? previewObjectResults.get(i) : row("objectType", object.objectType, "errorRows", 0);
            int objectErrorRows = intValue(previewObject.get("errorRows"), 0);
            if (objectErrorRows > 0 || !copyRows(previewObject.get("headerErrors")).isEmpty()) {
                List<Map<String, Object>> errors = copyRows(previewObject.get("rowErrors"));
                rowErrors.addAll(errors);
                int objectFailCount = objectErrorRows > 0 ? objectErrorRows : Math.max(errors.size(), 1);
                failCount += objectFailCount;
                objectResults.add(row("objectType", object.objectType, "imported", false,
                        "successCount", 0, "skipCount", 0, "failCount", objectFailCount, "rowErrors", errors));
                continue;
            }
            Map<String, Object> imported = importObject(tenantId, actorUserId, roleCode, object);
            Map<String, Object> objectResult = objectImportSummary(object.objectType, imported);
            objectResults.add(objectResult);
            successCount += intValue(objectResult.get("successCount"), 0);
            skipCount += intValue(objectResult.get("skipCount"), 0);
            failCount += intValue(objectResult.get("failCount"), 0);
            createdRecords.addAll(copyRows(objectResult.get("createdRecords")));
            rowErrors.addAll(copyRows(objectResult.get("rowErrors")));
        }

        Map<String, Object> summary = row("successCount", successCount,
                "skipCount", skipCount,
                "failCount", failCount,
                "createdRecords", createdRecords,
                "rowErrors", rowErrors,
                "objectResults", objectResults);
        String status = importStatus(successCount, failCount);
        markImportJobIfRequested(tenantId, actorUserId, roleCode, body, status, summary);
        return row("tenantId", tenantId,
                "objectType", "batch",
                "imported", true,
                "status", status,
                "orderedObjectTypes", orderedObjectTypes(objects),
                "summary", summary);
    }

    /**
     * 构造单个对象的预检摘要，移除已由本批上游对象满足的客户或联系人引用错误。
     */
    private Map<String, Object> objectPreviewSummary(BatchObject object, Map<String, Object> baseSummary,
                                                     BatchReferenceIndex referenceIndex) {
        List<Map<String, Object>> baseRowErrors = copyRows(baseSummary.get("rowErrors"));
        List<Map<String, Object>> filteredRowErrors = filteredReferenceErrors(object, baseRowErrors, referenceIndex);
        List<Map<String, Object>> headerErrors = copyRows(baseSummary.get("headerErrors"));
        int totalRows = intValue(baseSummary.get("totalRows"), nonBlankRowCount(object.rows));
        int skippedRows = intValue(baseSummary.get("skippedRows"), 0);
        int errorRows = baseRowErrors.isEmpty()
                ? intValue(baseSummary.get("errorRows"), 0) : errorLines(filteredRowErrors).size();
        int validRows = Math.max(totalRows - errorRows, 0);
        return row("objectType", object.objectType,
                "totalRows", totalRows,
                "validRows", validRows,
                "errorRows", errorRows,
                "skippedRows", skippedRows,
                "rowErrors", filteredRowErrors,
                "headerErrors", headerErrors);
    }

    /**
     * 构造正式导入后的对象级统计，统一各对象服务的 created/error/skip 字段命名。
     */
    private Map<String, Object> objectImportSummary(String objectType, Map<String, Object> imported) {
        List<Map<String, Object>> errors = copyRows(imported.get("rowErrors"));
        int successCount = firstInt(imported, 0, "successCount", "createdCount", "importedCount");
        int skipCount = firstInt(imported, 0, "skipCount", "skippedDuplicateCount", "skippedRows");
        int failCount = firstInt(imported, errors.size(), "failCount", "errorRows", "failedCount");
        List<Map<String, Object>> createdRecords = copyRows(imported.get("createdRecords"));
        return row("objectType", objectType,
                "imported", true,
                "successCount", successCount,
                "skipCount", skipCount,
                "failCount", failCount,
                "createdRecords", createdRecords,
                "rowErrors", errors);
    }

    /**
     * 移除本批客户或联系人已经能够满足的下游引用错误，保留其他业务错误。
     */
    private List<Map<String, Object>> filteredReferenceErrors(BatchObject object, List<Map<String, Object>> errors,
                                                              BatchReferenceIndex referenceIndex) {
        if (errors.isEmpty()) {
            return errors;
        }
        Map<Integer, ImportRow> rowsByLine = rowsByLine(object.rows);
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> error : errors) {
            Integer lineNumber = intObject(error.get("lineNumber"));
            ImportRow row = lineNumber == null ? null : rowsByLine.get(lineNumber);
            if (row != null && isResolvedByBatchReference(row, error, referenceIndex)) {
                continue;
            }
            Map<String, Object> enriched = new LinkedHashMap<>(error);
            enriched.put("objectType", object.objectType);
            filtered.add(enriched);
        }
        return filtered;
    }

    /**
     * 判断行级引用错误是否可由本批上游对象解析，避免同批导入被错误识别为孤儿数据。
     */
    private boolean isResolvedByBatchReference(ImportRow row, Map<String, Object> error,
                                               BatchReferenceIndex referenceIndex) {
        String fieldCode = optionalString(error.get("fieldCode"));
        String reason = optionalString(error.get("reason"));
        if (reason == null) {
            return false;
        }
        if (isCustomerReferenceError(fieldCode, reason)) {
            String customerNo = optionalString(row.value("customerNo"));
            String customerName = optionalString(row.value("customerName"));
            return referenceIndex.hasCustomerNo(customerNo) || referenceIndex.hasCustomerName(customerName);
        }
        if (isContactReferenceError(fieldCode, reason)) {
            String contactName = optionalString(row.value("contactName"));
            String customerNo = optionalString(row.value("customerNo"));
            String customerName = optionalString(row.value("customerName"));
            return referenceIndex.hasContact(contactName, customerNo, customerName);
        }
        return false;
    }

    /**
     * 判断错误是否为客户引用缺失，其他字段错误不能被批次依赖规则吞掉。
     */
    private boolean isCustomerReferenceError(String fieldCode, String reason) {
        return ("customerNo".equals(fieldCode) || "customerName".equals(fieldCode))
                && reason.contains("客户不存在");
    }

    /**
     * 判断错误是否为联系人引用缺失，用于拜访和跟进记录引用本批联系人。
     */
    private boolean isContactReferenceError(String fieldCode, String reason) {
        return ("contactId".equals(fieldCode) || "contactName".equals(fieldCode))
                && reason.contains("联系人不存在");
    }

    /**
     * 依赖预检通过后分发正式导入请求，各对象服务继续负责自身业务校验和落库。
     */
    private Map<String, Object> importObject(Long tenantId, Long actorUserId, String roleCode, BatchObject object) {
        if ("customer".equals(object.objectType)) {
            return requireCustomerImportService().importCustomers(tenantId, actorUserId, object.body);
        }
        if ("contact".equals(object.objectType)) {
            return requireContactImportService().importContacts(tenantId, actorUserId, roleCode, object.body);
        }
        if ("lead".equals(object.objectType)) {
            return requireLeadImportService().importLeads(tenantId, actorUserId, roleCode, object.body);
        }
        if ("opportunity".equals(object.objectType)) {
            return requireOpportunityImportService().importOpportunities(tenantId, actorUserId, roleCode, object.body);
        }
        if ("contract".equals(object.objectType)) {
            return requireContractImportService().importContracts(tenantId, actorUserId, roleCode, object.body);
        }
        if ("ticket".equals(object.objectType)) {
            return requireTicketImportService().importTickets(tenantId, actorUserId, roleCode, object.body);
        }
        if ("visit".equals(object.objectType)) {
            return requireVisitImportService().importVisits(tenantId, actorUserId, roleCode, object.body);
        }
        if ("follow_record".equals(object.objectType)) {
            return requireFollowTaskImportService().importFollowRecords(tenantId, actorUserId, roleCode, object.body);
        }
        throw new IllegalArgumentException("导入对象类型无效");
    }

    /**
     * 分发对象预检请求，保证正式导入前的预检和单对象导入中心口径一致。
     */
    private Map<String, Object> previewObject(Long tenantId, Long currentUserId, String roleCode, BatchObject object) {
        if ("customer".equals(object.objectType)) {
            return requireCustomerImportService().previewCustomers(tenantId, object.body);
        }
        if ("contact".equals(object.objectType)) {
            return requireContactImportService().previewContacts(tenantId, currentUserId, roleCode, object.body);
        }
        if ("lead".equals(object.objectType)) {
            return requireLeadImportService().previewLeads(tenantId, currentUserId, roleCode, object.body);
        }
        if ("opportunity".equals(object.objectType)) {
            return requireOpportunityImportService().previewOpportunities(tenantId, currentUserId, roleCode, object.body);
        }
        if ("contract".equals(object.objectType)) {
            return requireContractImportService().previewContracts(tenantId, currentUserId, roleCode, object.body);
        }
        if ("ticket".equals(object.objectType)) {
            return requireTicketImportService().previewTickets(tenantId, currentUserId, roleCode, object.body);
        }
        if ("visit".equals(object.objectType)) {
            return requireVisitImportService().previewVisits(tenantId, currentUserId, roleCode, object.body);
        }
        if ("follow_record".equals(object.objectType)) {
            return requireFollowTaskImportService().previewFollowRecords(tenantId, currentUserId, roleCode, object.body);
        }
        throw new IllegalArgumentException("导入对象类型无效");
    }

    /**
     * 解析并排序批次对象，输入顺序可以任意但执行顺序必须固定。
     */
    @SuppressWarnings("unchecked")
    private List<BatchObject> orderedObjects(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("导入批次不能为空");
        }
        List<Map<String, Object>> objectBodies = new ArrayList<>();
        Object objectsValue = body.get("objects");
        if (objectsValue instanceof List) {
            for (Object item : (List<Object>) objectsValue) {
                if (item instanceof Map) {
                    objectBodies.add(new LinkedHashMap<>((Map<String, Object>) item));
                }
            }
        } else if (body.get("objectType") != null) {
            objectBodies.add(new LinkedHashMap<>(body));
        }
        if (objectBodies.isEmpty()) {
            throw new IllegalArgumentException("导入批次至少需要一个对象");
        }
        List<BatchObject> objects = new ArrayList<>();
        for (Map<String, Object> item : objectBodies) {
            String objectType = normalizeObjectType(item.get("objectType"));
            objects.add(new BatchObject(objectType, item, parseRows(objectType, item)));
        }
        objects.sort(Comparator.comparingInt(item -> IMPORT_ORDER.indexOf(item.objectType)));
        return objects;
    }

    /**
     * 从同批上游对象中构建客户和联系人引用索引，供下游预检错误抵消使用。
     */
    private BatchReferenceIndex referenceIndex(List<BatchObject> objects) {
        BatchReferenceIndex index = new BatchReferenceIndex();
        for (BatchObject object : objects) {
            if ("customer".equals(object.objectType)) {
                for (ImportRow row : object.rows) {
                    if (!row.blank) {
                        index.addCustomer(row.value("customerNo"), firstNotBlank(row.value("name"), row.value("customerName")));
                    }
                }
            }
            if ("contact".equals(object.objectType)) {
                for (ImportRow row : object.rows) {
                    if (!row.blank) {
                        index.addContact(row.value("contactName") == null ? row.value("name") : row.value("contactName"),
                                row.value("customerNo"), row.value("customerName"));
                    }
                }
            }
        }
        return index;
    }

    /**
     * 将 CSV 内容解析为带字段编码的导入行，用于读取引用字段。
     */
    private List<ImportRow> parseRows(String objectType, Map<String, Object> body) {
        String content = optionalString(body.get("content"));
        if (content == null) {
            return Collections.emptyList();
        }
        List<CsvRow> csvRows = parseCsv(content);
        if (csvRows.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> fieldsByIndex = fieldsByIndex(objectType, csvRows.get(0).columns, body.get("fieldMapping"));
        List<ImportRow> rows = new ArrayList<>();
        for (int i = 1; i < csvRows.size(); i++) {
            CsvRow csvRow = csvRows.get(i);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < fieldsByIndex.size(); column++) {
                String field = fieldsByIndex.get(column);
                if (field != null) {
                    values.put(field, column < csvRow.columns.size() ? optionalString(csvRow.columns.get(column)) : null);
                }
            }
            rows.add(new ImportRow(csvRow.lineNumber, values, isBlankRow(csvRow.columns)));
        }
        return rows;
    }

    /**
     * 将表头转换为依赖编排所需的少量引用字段编码。
     */
    private List<String> fieldsByIndex(String objectType, List<String> headers, Object fieldMappingValue) {
        Map<String, String> explicitMapping = referenceFieldMapping(objectType, fieldMappingValue);
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            String normalizedHeader = optionalString(header);
            String mappedField = normalizedHeader == null ? null : explicitMapping.get(normalizedHeader);
            fields.add(mappedField == null ? fieldAlias(objectType, normalizedHeader) : mappedField);
        }
        return fields;
    }

    /**
     * 解析可视化字段映射中的引用字段，兼容旧版 targetField -> header 方向。
     */
    @SuppressWarnings("unchecked")
    private Map<String, String> referenceFieldMapping(String objectType, Object fieldMappingValue) {
        Map<String, String> mapping = new LinkedHashMap<>();
        if (!(fieldMappingValue instanceof Map)) {
            return mapping;
        }
        Set<String> allowedReferenceFields = new LinkedHashSet<>(referenceFieldAliases(objectType).values());
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) fieldMappingValue).entrySet()) {
            String sourceHeader = optionalString(entry.getKey());
            String targetField = optionalString(entry.getValue());
            if (sourceHeader == null || targetField == null) {
                continue;
            }
            if (!allowedReferenceFields.contains(targetField) && allowedReferenceFields.contains(sourceHeader)) {
                String legacyHeader = targetField;
                targetField = sourceHeader;
                sourceHeader = legacyHeader;
            }
            if (allowedReferenceFields.contains(targetField)) {
                mapping.put(sourceHeader, targetField);
            }
        }
        return mapping;
    }

    /**
     * 识别跨对象引用字段，业务字段仍由各对象导入服务独立识别。
     */
    private String fieldAlias(String objectType, String header) {
        if (header == null) {
            return null;
        }
        Map<String, String> aliases = referenceFieldAliases(objectType);
        return aliases.get(header);
    }

    /**
     * 返回不同对象在依赖编排中需要识别的字段别名。
     */
    private Map<String, String> referenceFieldAliases(String objectType) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("客户编号", "customerNo");
        fields.put("customerNo", "customerNo");
        fields.put("客户名称", "customerName");
        fields.put("customerName", "customerName");
        fields.put("联系人姓名", "contactName");
        fields.put("联系人", "contactName");
        fields.put("contactName", "contactName");
        fields.put("contactId", "contactId");
        if ("customer".equals(objectType)) {
            fields.put("客户名称", "name");
            fields.put("name", "name");
        }
        if ("contact".equals(objectType)) {
            fields.put("联系人姓名", "name");
            fields.put("姓名", "name");
            fields.put("name", "name");
        }
        return fields;
    }

    /**
     * 解析 CSV，支持双引号内逗号和双引号转义，行号用于错误回显。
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
     * 根据成功和失败数量选择导入任务状态，供导入中心回显。
     */
    private String importStatus(int successCount, int failCount) {
        if (failCount <= 0) {
            return TenantImportJobService.STATUS_IMPORT_SUCCESS;
        }
        return successCount > 0 ? TenantImportJobService.STATUS_PARTIAL_SUCCESS
                : TenantImportJobService.STATUS_IMPORT_FAILED;
    }

    /**
     * 如果请求绑定了导入任务，则将批次统计写回任务结果 JSON。
     */
    private void markImportJobIfRequested(Long tenantId, Long actorUserId, String roleCode,
                                          Map<String, Object> body, String status, Map<String, Object> summary) {
        Long jobId = optionalLong(body == null ? null : body.get("jobId"));
        if (jobId == null) {
            return;
        }
        requireImportJobService().markImportResult(tenantId, actorUserId, roleCode, jobId, status, toJson(summary));
    }

    /**
     * 将导入摘要序列化为 JSON，失败时返回明确错误而不是写入不完整摘要。
     */
    private String toJson(Map<String, Object> summary) {
        try {
            return JSON_MAPPER.writeValueAsString(summary);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("导入结果摘要序列化失败");
        }
    }

    /**
     * 规范化对象类型，跟进记录兼容 follow 简写。
     */
    private String normalizeObjectType(Object value) {
        String objectType = requiredString(value, "导入对象类型不能为空").toLowerCase(Locale.ROOT);
        if ("follow".equals(objectType) || "follow_task".equals(objectType) || "followrecord".equals(objectType)) {
            objectType = "follow_record";
        }
        if (!IMPORT_ORDER.contains(objectType)) {
            throw new IllegalArgumentException("导入对象类型无效");
        }
        return objectType;
    }

    /**
     * 返回排序后的对象类型列表，供前端展示批次真实执行顺序。
     */
    private List<String> orderedObjectTypes(List<BatchObject> objects) {
        List<String> types = new ArrayList<>();
        for (BatchObject object : objects) {
            types.add(object.objectType);
        }
        return types;
    }

    /**
     * 按源文件行号索引导入行。
     */
    private Map<Integer, ImportRow> rowsByLine(List<ImportRow> rows) {
        Map<Integer, ImportRow> result = new LinkedHashMap<>();
        for (ImportRow row : rows) {
            result.put(row.lineNumber, row);
        }
        return result;
    }

    /**
     * 提取行级错误中的错误行号集合，摘要按行数而不是错误条数统计。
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
     * 统计非空数据行数量，用于对象预检摘要缺少 totalRows 时兜底。
     */
    private int nonBlankRowCount(List<ImportRow> rows) {
        int count = 0;
        for (ImportRow row : rows) {
            if (!row.blank) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断 CSV 行是否为空行。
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
     * 获取 Map 中第一个可用整数值。
     */
    private int firstInt(Map<String, Object> row, int defaultValue, String... keys) {
        for (String key : keys) {
            Integer value = intObject(row.get(key));
            if (value != null) {
                return value;
            }
        }
        return defaultValue;
    }

    /**
     * 返回首个非空字符串。
     */
    private String firstNotBlank(String first, String second) {
        String firstText = optionalString(first);
        return firstText == null ? optionalString(second) : firstText;
    }

    /**
     * 复制 Map 列表，避免调用方修改对象导入服务的原始返回。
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
     * 读取可选 Long。
     */
    private Long optionalLong(Object value) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        return Long.valueOf(text);
    }

    /**
     * 读取整数，失败返回空。
     */
    private Integer intObject(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 读取整数，失败使用默认值。
     */
    private int intValue(Object value, int defaultValue) {
        Integer parsed = intObject(value);
        return parsed == null ? defaultValue : parsed;
    }

    /**
     * 校验正整数参数，租户和操作者是导入安全边界。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 规范化引用比较值，避免大小写或首尾空白造成同批引用识别失败。
     */
    private String normalized(String value) {
        String text = optionalString(value);
        return text == null ? null : text.toLowerCase(Locale.ROOT);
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
     * 获取客户导入服务。
     */
    private TenantCustomerImportService requireCustomerImportService() {
        TenantCustomerImportService service = customerImportServiceProvider == null ? null : customerImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("客户导入服务不可用");
        }
        return service;
    }

    /**
     * 获取联系人导入服务。
     */
    private TenantContactImportService requireContactImportService() {
        TenantContactImportService service = contactImportServiceProvider == null ? null : contactImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("联系人导入服务不可用");
        }
        return service;
    }

    /**
     * 获取线索导入服务。
     */
    private TenantLeadImportService requireLeadImportService() {
        TenantLeadImportService service = leadImportServiceProvider == null ? null : leadImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("线索导入服务不可用");
        }
        return service;
    }

    /**
     * 获取商机导入服务。
     */
    private TenantOpportunityImportService requireOpportunityImportService() {
        TenantOpportunityImportService service = opportunityImportServiceProvider == null ? null : opportunityImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("商机导入服务不可用");
        }
        return service;
    }

    /**
     * 获取合同导入服务。
     */
    private TenantContractImportService requireContractImportService() {
        TenantContractImportService service = contractImportServiceProvider == null ? null : contractImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("合同导入服务不可用");
        }
        return service;
    }

    /**
     * 获取工单导入服务。
     */
    private TenantTicketImportService requireTicketImportService() {
        TenantTicketImportService service = ticketImportServiceProvider == null ? null : ticketImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("工单导入服务不可用");
        }
        return service;
    }

    /**
     * 获取拜访导入服务。
     */
    private TenantVisitImportService requireVisitImportService() {
        TenantVisitImportService service = visitImportServiceProvider == null ? null : visitImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("拜访导入服务不可用");
        }
        return service;
    }

    /**
     * 获取跟进记录导入服务。
     */
    private TenantFollowTaskImportService requireFollowTaskImportService() {
        TenantFollowTaskImportService service = followTaskImportServiceProvider == null ? null : followTaskImportServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("跟进记录导入服务不可用");
        }
        return service;
    }

    /**
     * 获取导入任务服务。
     */
    private TenantImportJobService requireImportJobService() {
        TenantImportJobService service = importJobServiceProvider == null ? null : importJobServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入任务服务不可用");
        }
        return service;
    }

    /**
     * 批次对象，保存对象类型、原始请求体和依赖字段行。
     */
    private static class BatchObject {
        private final String objectType;
        private final Map<String, Object> body;
        private final List<ImportRow> rows;

        /**
         * 创建批次对象。
         */
        private BatchObject(String objectType, Map<String, Object> body, List<ImportRow> rows) {
            this.objectType = objectType;
            this.body = body;
            this.rows = rows;
        }
    }

    /**
     * CSV 原始行，记录源文件行号和列值。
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
     * 导入行，保存依赖字段值和空行标记。
     */
    private static class ImportRow {
        private final int lineNumber;
        private final Map<String, String> values;
        private final boolean blank;

        /**
         * 创建导入行。
         */
        private ImportRow(int lineNumber, Map<String, String> values, boolean blank) {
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
     * 同批引用索引，保存客户和联系人可被下游对象引用的键。
     */
    private class BatchReferenceIndex {
        private final Set<String> customerNos = new LinkedHashSet<>();
        private final Set<String> customerNames = new LinkedHashSet<>();
        private final Set<String> contactNames = new LinkedHashSet<>();
        private final Set<String> contactByCustomerNo = new LinkedHashSet<>();
        private final Set<String> contactByCustomerName = new LinkedHashSet<>();

        /**
         * 添加客户引用键。
         */
        private void addCustomer(String customerNo, String customerName) {
            String normalizedNo = normalized(customerNo);
            String normalizedName = normalized(customerName);
            if (normalizedNo != null) {
                customerNos.add(normalizedNo);
            }
            if (normalizedName != null) {
                customerNames.add(normalizedName);
            }
        }

        /**
         * 添加联系人引用键。
         */
        private void addContact(String contactName, String customerNo, String customerName) {
            String normalizedContact = normalized(contactName);
            if (normalizedContact == null) {
                return;
            }
            contactNames.add(normalizedContact);
            String normalizedNo = normalized(customerNo);
            String normalizedName = normalized(customerName);
            if (normalizedNo != null) {
                contactByCustomerNo.add(normalizedNo + "|" + normalizedContact);
            }
            if (normalizedName != null) {
                contactByCustomerName.add(normalizedName + "|" + normalizedContact);
            }
        }

        /**
         * 判断客户编号是否来自本批客户。
         */
        private boolean hasCustomerNo(String customerNo) {
            String normalizedNo = normalized(customerNo);
            return normalizedNo != null && customerNos.contains(normalizedNo);
        }

        /**
         * 判断客户名称是否来自本批客户。
         */
        private boolean hasCustomerName(String customerName) {
            String normalizedName = normalized(customerName);
            return normalizedName != null && customerNames.contains(normalizedName);
        }

        /**
         * 判断联系人是否来自本批联系人。
         */
        private boolean hasContact(String contactName, String customerNo, String customerName) {
            String normalizedContact = normalized(contactName);
            if (normalizedContact == null) {
                return false;
            }
            String normalizedNo = normalized(customerNo);
            if (normalizedNo != null && contactByCustomerNo.contains(normalizedNo + "|" + normalizedContact)) {
                return true;
            }
            String normalizedName = normalized(customerName);
            if (normalizedName != null && contactByCustomerName.contains(normalizedName + "|" + normalizedContact)) {
                return true;
            }
            return contactNames.contains(normalizedContact);
        }
    }
}
