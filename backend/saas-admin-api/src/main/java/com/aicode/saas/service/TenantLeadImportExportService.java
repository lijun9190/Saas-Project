package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * 租户线索导入导出服务，负责当前租户线索 CSV 导入预览、正式导入、导出和导入冲突清洗。
 */
@Service
public class TenantLeadImportExportService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;

    /**
     * 注入线索导入导出所需 Mapper 和套餐权益服务，确保 CSV 能力仍服从租户隔离和商业权益。
     */
    public TenantLeadImportExportService(ObjectProvider<LeadMapper> leadMapperProvider,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 导出当前租户线索列表，兼容旧入口未传角色时按 owner/admin 全量读取。
     */
    public Map<String, Object> exportTenantLeads(Long tenantId, Long actorUserId) {
        return exportTenantLeads(tenantId, actorUserId, null);
    }

    /**
     * 导出当前租户线索，导出前校验套餐权益，普通成员只能导出本人负责线索。
     */
    public Map<String, Object> exportTenantLeads(Long tenantId, Long actorUserId, String roleCode) {
        ensureExportFeatureEnabled(tenantId);
        consumeMonthlyExportQuota(tenantId);
        LeadMapper leadMapper = requireLeadMapper();
        List<Lead> leads = leadMapper.selectList(tenantLeadQuery(tenantId,
                effectiveCrmOwnerScope(actorUserId, roleCode, null)).orderByDesc("created_at"));
        List<Lead> safeLeads = leads == null ? new ArrayList<Lead>() : leads;
        String content = leadExportCsv(safeLeads);
        writeTenantAuditLog(tenantId, actorUserId, "lead.exported",
                "导出线索 " + safeLeads.size() + " 条");
        return row(
                "filename", "leads-" + tenantId + ".csv",
                "content", content,
                "count", safeLeads.size()
        );
    }

    /**
     * 导入当前租户线索 CSV，先完整解析和冲突计算，再按实际落库数量校验套餐容量。
     */
    @Transactional
    public Map<String, Object> importTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        LeadMapper leadMapper = requireLeadMapper();
        LeadImportParseResult parseResult = parseLeadImportCsv(tenantId, actorUserId, content, body.get("fieldMapping"));
        List<Lead> leads = parseResult.getLeads();
        if (leads.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条线索数据");
        }
        List<Lead> existingLeads = safeLeadList(leadMapper.selectList(tenantLeadQuery(tenantId, null)));
        Map<String, Object> summary = leadImportSummary(leads, existingLeads, parseResult.getSkippedCount());
        boolean skipConflictRows = body.get("skipConflictRows") != null && booleanValue(body.get("skipConflictRows"));
        List<Lead> leadsToImport = skipConflictRows ? conflictFreeImportedLeads(leads, existingLeads) : leads;
        int skippedConflictCount = leads.size() - leadsToImport.size();
        summary.put("createdCount", leadsToImport.size());
        summary.put("skippedConflictCount", skippedConflictCount);
        if (!leadsToImport.isEmpty()) {
            ensureLeadCapacity(tenantId, leadsToImport.size());
        }
        try {
            for (Lead lead : leadsToImport) {
                leadMapper.insert(lead);
            }
        } catch (RuntimeException ex) {
            // 导入失败只返回业务错误，避免 SQL、表名或驱动堆栈透出到前端。
            throw new IllegalStateException("线索导入失败，请稍后重试");
        }
        String auditDetail = "导入线索 " + leadsToImport.size() + " 条";
        if (skippedConflictCount > 0) {
            auditDetail += "，跳过冲突 " + skippedConflictCount + " 条";
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.imported", auditDetail);
        return row(
                "tenantId", tenantId,
                "count", leadsToImport.size(),
                "summary", summary
        );
    }

    /**
     * 预览当前租户线索 CSV 导入结果，只解析数据和读取冲突摘要，不消耗容量、不落库、不写导入审计。
     */
    public Map<String, Object> previewTenantLeadImport(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String content = stringValue(body.get("content"), "导入 CSV 内容不能为空");
        LeadMapper leadMapper = requireLeadMapper();
        LeadImportParseResult parseResult = parseLeadImportCsv(tenantId, actorUserId, content, body.get("fieldMapping"));
        List<Lead> leads = parseResult.getLeads();
        if (leads.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条线索数据");
        }
        List<Lead> existingLeads = safeLeadList(leadMapper.selectList(tenantLeadQuery(tenantId, null)));
        Map<String, Object> summary = leadImportSummary(leads, existingLeads, parseResult.getSkippedCount());
        summary.put("recognizedFields", parseResult.getRecognizedFields());
        summary.put("conflictFields", importConflictFields(summary));
        return row(
                "tenantId", tenantId,
                "previewCount", leads.size(),
                "imported", false,
                "summary", summary
        );
    }

    /**
     * 线索导入解析结果，保留已通过校验的线索和空白行跳过数量，避免正式导入重复解析。
     */
    private static class LeadImportParseResult {
        private final List<Lead> leads;
        private final int skippedCount;
        private final List<String> recognizedFields;

        /**
         * 保存解析后的有效线索和跳过空白行数量，供导入摘要与正式写入复用。
         */
        private LeadImportParseResult(List<Lead> leads, int skippedCount, List<String> recognizedFields) {
            this.leads = leads;
            this.skippedCount = skippedCount;
            this.recognizedFields = recognizedFields;
        }

        /**
         * 返回已绑定当前租户和当前操作者的待导入线索列表。
         */
        private List<Lead> getLeads() {
            return leads;
        }

        /**
         * 返回导入清洗阶段跳过的空白数据行数量。
         */
        private int getSkippedCount() {
            return skippedCount;
        }

        /**
         * 返回本次导入实际识别出的业务字段。
         */
        private List<String> getRecognizedFields() {
            return recognizedFields;
        }
    }

    /**
     * 解析线索导入 CSV，支持英文或中文表头，并把租户和负责人强制绑定为服务端登录态。
     */
    private LeadImportParseResult parseLeadImportCsv(Long tenantId, Long actorUserId, String content, Object fieldMappingValue) {
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        Map<String, Integer> headerIndexes = leadImportHeaderIndexes(csvColumns(lines.get(0), 1), fieldMappingValue);
        List<Lead> leads = new ArrayList<>();
        int skippedCount = 0;
        for (int i = 1; i < lines.size(); i++) {
            int lineNumber = i + 1;
            List<String> columns = csvColumns(lines.get(i), lineNumber);
            if (isBlankCsvRow(columns)) {
                skippedCount++;
                continue;
            }
            String name = requiredCsvColumn(columns, headerIndexes.get("name"), lineNumber, "线索名称不能为空");
            String source = requiredCsvColumn(columns, headerIndexes.get("source"), lineNumber, "线索来源不能为空");
            String phone = normalizeLeadPhone(optionalCsvColumn(columns, headerIndexes.get("phone")));
            String email = normalizeLeadEmail(optionalCsvColumn(columns, headerIndexes.get("email")));
            Lead lead = new Lead(null, tenantId, name, source, actorUserId);
            lead.updateContactInfo(phone, email);
            lead.updateAttribution(optionalCsvColumn(columns, headerIndexes.get("channel")),
                    optionalCsvColumn(columns, headerIndexes.get("campaign")),
                    optionalCsvColumn(columns, headerIndexes.get("utmSource")),
                    optionalCsvColumn(columns, headerIndexes.get("utmMedium")),
                    optionalCsvColumn(columns, headerIndexes.get("utmCampaign")),
                    optionalCsvColumn(columns, headerIndexes.get("utmContent")),
                    optionalCsvColumn(columns, headerIndexes.get("utmTerm")));
            lead.updateCampaignNurture(optionalCsvLong(columns, headerIndexes.get("campaignId"), lineNumber,
                            "Campaign ID 必须是数字"),
                    optionalCsvColumn(columns, headerIndexes.get("campaign")),
                    normalizeNurtureStage(optionalCsvColumn(columns, headerIndexes.get("nurtureStage"))),
                    normalizeLeadScore(optionalCsvColumn(columns, headerIndexes.get("leadScore")), lineNumber),
                    optionalCsvDateTime(columns, headerIndexes.get("slaDeadlineAt"), lineNumber, "SLA 截止时间格式必须是 yyyy-MM-ddTHH:mm:ss"),
                    optionalCsvDateTime(columns, headerIndexes.get("firstResponseAt"), lineNumber, "首次响应时间格式必须是 yyyy-MM-ddTHH:mm:ss"),
                    optionalCsvColumn(columns, headerIndexes.get("invalidReason")));
            leads.add(lead);
        }
        return new LeadImportParseResult(leads, skippedCount, new ArrayList<>(headerIndexes.keySet()));
    }

    /**
     * 汇总线索导入清洗摘要，在正式写入前对比当前租户已有线索和本批线索。
     */
    private Map<String, Object> leadImportSummary(List<Lead> importedLeads, List<Lead> existingLeads, int skippedCount) {
        List<Map<String, Object>> nameGroups = leadImportDuplicateGroupsByType(importedLeads, existingLeads, "name");
        List<Map<String, Object>> phoneGroups = leadImportDuplicateGroupsByType(importedLeads, existingLeads, "phone");
        List<Map<String, Object>> emailGroups = leadImportDuplicateGroupsByType(importedLeads, existingLeads, "email");
        List<Map<String, Object>> duplicateGroups = new ArrayList<>();
        duplicateGroups.addAll(nameGroups);
        duplicateGroups.addAll(phoneGroups);
        duplicateGroups.addAll(emailGroups);
        return row(
                "createdCount", importedLeads.size(),
                "duplicateNameCount", nameGroups.size(),
                "duplicatePhoneCount", phoneGroups.size(),
                "duplicateEmailCount", emailGroups.size(),
                "contactDuplicateCount", phoneGroups.size() + emailGroups.size(),
                "conflictCount", duplicateGroups.size(),
                "conflictGroups", duplicateGroups,
                "skippedCount", skippedCount,
                "skippedConflictCount", 0,
                "errorCount", 0,
                "duplicateGroups", duplicateGroups
        );
    }

    /**
     * 过滤导入中与历史线索或本批线索重复的行，重复维度由服务端按当前租户已有数据重新计算。
     */
    private List<Lead> conflictFreeImportedLeads(List<Lead> importedLeads, List<Lead> existingLeads) {
        List<Lead> rows = new ArrayList<>();
        Map<String, Integer> existingNameCounts = leadValueCounts(existingLeads, "name");
        Map<String, Integer> importedNameCounts = leadValueCounts(importedLeads, "name");
        Map<String, Integer> existingPhoneCounts = leadValueCounts(existingLeads, "phone");
        Map<String, Integer> importedPhoneCounts = leadValueCounts(importedLeads, "phone");
        Map<String, Integer> existingEmailCounts = leadValueCounts(existingLeads, "email");
        Map<String, Integer> importedEmailCounts = leadValueCounts(importedLeads, "email");
        for (Lead lead : importedLeads) {
            if (isLeadImportConflict(lead, "name", existingNameCounts, importedNameCounts)
                    || isLeadImportConflict(lead, "phone", existingPhoneCounts, importedPhoneCounts)
                    || isLeadImportConflict(lead, "email", existingEmailCounts, importedEmailCounts)) {
                continue;
            }
            rows.add(lead);
        }
        return rows;
    }

    /**
     * 判断单条导入线索在指定维度是否冲突，历史已有或本批超过一条都视为需要跳过。
     */
    private boolean isLeadImportConflict(Lead lead, String duplicateType,
                                         Map<String, Integer> existingCounts,
                                         Map<String, Integer> importedCounts) {
        String value = duplicateLeadValue(lead, duplicateType);
        if (value == null) {
            return false;
        }
        return existingCounts.getOrDefault(value, 0) > 0 || importedCounts.getOrDefault(value, 0) > 1;
    }

    /**
     * 按指定维度汇总导入重复风险，分别标出历史存量和本批导入数量。
     */
    private List<Map<String, Object>> leadImportDuplicateGroupsByType(List<Lead> importedLeads,
                                                                      List<Lead> existingLeads,
                                                                      String duplicateType) {
        Map<String, Integer> existingCounts = leadValueCounts(existingLeads, duplicateType);
        Map<String, Integer> importedCounts = leadValueCounts(importedLeads, duplicateType);
        Map<String, Map<String, Object>> groupsByName = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : existingCounts.entrySet()) {
            appendLeadImportDuplicateGroup(groupsByName, duplicateType, entry.getKey(),
                    entry.getValue(), importedCounts.get(entry.getKey()));
        }
        for (Map.Entry<String, Integer> entry : importedCounts.entrySet()) {
            if (!groupsByName.containsKey(entry.getKey())) {
                appendLeadImportDuplicateGroup(groupsByName, duplicateType, entry.getKey(),
                        existingCounts.get(entry.getKey()), entry.getValue());
            }
        }
        List<Map<String, Object>> groups = new ArrayList<>(groupsByName.values());
        groups.sort(Comparator.<Map<String, Object>>comparingInt(group -> (Integer) group.get("count"))
                .reversed()
                .thenComparing(group -> String.valueOf(group.get("duplicateKey"))));
        return groups;
    }

    /**
     * 统计指定重复维度的标准化值数量，手机号和邮箱使用与落库一致的清洗口径。
     */
    private Map<String, Integer> leadValueCounts(List<Lead> leads, String duplicateType) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (leads == null) {
            return counts;
        }
        for (Lead lead : leads) {
            String value = duplicateLeadValue(lead, duplicateType);
            if (value == null) {
                continue;
            }
            counts.put(value, counts.getOrDefault(value, 0) + 1);
        }
        return counts;
    }

    /**
     * 只保留总数大于 1 的导入冲突分组，避免正常导入行被前端误判为重复提醒。
     */
    private void appendLeadImportDuplicateGroup(Map<String, Map<String, Object>> groupsByName,
                                                String duplicateType, String name,
                                                Integer existingCount, Integer importedCount) {
        int safeExistingCount = existingCount == null ? 0 : existingCount;
        int safeImportedCount = importedCount == null ? 0 : importedCount;
        int count = safeExistingCount + safeImportedCount;
        if (count <= 1) {
            return;
        }
        groupsByName.put(name, row(
                "duplicateKey", name,
                "duplicateType", duplicateType,
                "conflictType", duplicateType,
                "conflictLevel", safeExistingCount > 0 ? "existing" : "batch",
                "suggestedAction", safeExistingCount > 0 ? "manual_merge" : "skip_duplicate_import",
                "count", count,
                "existingCount", safeExistingCount,
                "importedCount", safeImportedCount
        ));
    }

    /**
     * 读取重复检测维度值，名称去空白、电话去分隔符、邮箱统一小写。
     */
    private String duplicateLeadValue(Lead lead, String duplicateType) {
        if ("phone".equals(duplicateType)) {
            return normalizeLeadPhoneForCompare(lead.getPhone());
        }
        if ("email".equals(duplicateType)) {
            return normalizeLeadEmailForCompare(lead.getEmail());
        }
        return optionalString(lead.getName());
    }

    /**
     * 生成线索导出 CSV，只包含 CRM 线索基础字段，避免输出账号、Token 等敏感信息。
     */
    private String leadExportCsv(List<Lead> leads) {
        StringBuilder content = new StringBuilder("线索ID,线索名称,来源,电话,邮箱,负责人ID,状态,转化客户ID\n");
        for (Lead lead : leads) {
            content.append(csvValue(lead.getId())).append(',')
                    .append(csvValue(lead.getName())).append(',')
                    .append(csvValue(lead.getSource())).append(',')
                    .append(csvValue(lead.getPhone())).append(',')
                    .append(csvValue(lead.getEmail())).append(',')
                    .append(csvValue(lead.getOwnerUserId())).append(',')
                    .append(csvValue(lead.getStatus())).append(',')
                    .append(csvValue(lead.getConvertedCustomerId())).append('\n');
        }
        return content.toString();
    }

    /**
     * 读取线索导入表头位置，缺少必填列时提前返回清晰错误。
     */
    private Map<String, Integer> leadImportHeaderIndexes(List<String> headers, Object fieldMappingValue) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        Map<String, String> fieldMapping = fieldMapping(fieldMappingValue);
        for (int i = 0; i < headers.size(); i++) {
            String header = optionalString(headers.get(i));
            String mappedField = mappedFieldForHeader(fieldMapping, header);
            if (mappedField != null) {
                indexes.put(mappedField, i);
                continue;
            }
            if ("name".equalsIgnoreCase(header) || "线索名称".equals(header)) {
                indexes.put("name", i);
            }
            if ("source".equalsIgnoreCase(header) || "来源".equals(header) || "线索来源".equals(header)) {
                indexes.put("source", i);
            }
            if ("phone".equalsIgnoreCase(header) || "电话".equals(header) || "手机号".equals(header)) {
                indexes.put("phone", i);
            }
            if ("email".equalsIgnoreCase(header) || "邮箱".equals(header) || "联系邮箱".equals(header)) {
                indexes.put("email", i);
            }
            if ("campaignId".equalsIgnoreCase(header) || "Campaign ID".equalsIgnoreCase(header)
                    || "活动ID".equals(header) || "活动编号".equals(header)) {
                indexes.put("campaignId", i);
            }
            if ("nurtureStage".equalsIgnoreCase(header) || "培育阶段".equals(header)) {
                indexes.put("nurtureStage", i);
            }
            if ("leadScore".equalsIgnoreCase(header) || "评分".equals(header) || "线索评分".equals(header)) {
                indexes.put("leadScore", i);
            }
            if ("slaDeadlineAt".equalsIgnoreCase(header) || "SLA截止".equals(header) || "SLA 截止".equals(header)) {
                indexes.put("slaDeadlineAt", i);
            }
            if ("firstResponseAt".equalsIgnoreCase(header) || "首次响应".equals(header) || "首次响应时间".equals(header)) {
                indexes.put("firstResponseAt", i);
            }
            if ("invalidReason".equalsIgnoreCase(header) || "无效原因".equals(header)) {
                indexes.put("invalidReason", i);
            }
        }
        if (!indexes.containsKey("name")) {
            throw new IllegalArgumentException("导入 CSV 缺少线索名称列");
        }
        if (!indexes.containsKey("source")) {
            throw new IllegalArgumentException("导入 CSV 缺少线索来源列");
        }
        return indexes;
    }

    /**
     * 读取导入字段映射，键为目标字段，值为 CSV 原始列名。
     */
    private Map<String, String> fieldMapping(Object fieldMappingValue) {
        Map<String, String> mapping = new LinkedHashMap<>();
        if (!(fieldMappingValue instanceof Map)) {
            return mapping;
        }
        Map<?, ?> rawMapping = (Map<?, ?>) fieldMappingValue;
        for (Map.Entry<?, ?> entry : rawMapping.entrySet()) {
            String targetField = optionalString(entry.getKey());
            String sourceHeader = optionalString(entry.getValue());
            if (targetField != null && sourceHeader != null && supportedImportField(targetField)) {
                mapping.put(targetField, sourceHeader);
            }
        }
        return mapping;
    }

    /**
     * 根据 CSV 表头查找目标字段映射。
     */
    private String mappedFieldForHeader(Map<String, String> fieldMapping, String header) {
        if (header == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : fieldMapping.entrySet()) {
            if (header.equals(entry.getValue())) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * 判断导入映射是否为支持的线索字段。
     */
    private boolean supportedImportField(String field) {
        return "name".equals(field) || "source".equals(field) || "phone".equals(field) || "email".equals(field)
                || "channel".equals(field) || "campaign".equals(field)
                || "utmSource".equals(field) || "utmMedium".equals(field) || "utmCampaign".equals(field)
                || "utmContent".equals(field) || "utmTerm".equals(field)
                || "campaignId".equals(field) || "nurtureStage".equals(field) || "leadScore".equals(field)
                || "slaDeadlineAt".equals(field) || "firstResponseAt".equals(field) || "invalidReason".equals(field);
    }

    /**
     * 根据导入冲突分组返回涉及的冲突字段列表。
     */
    private List<String> importConflictFields(Map<String, Object> summary) {
        List<String> fields = new ArrayList<>();
        Object groups = summary.get("conflictGroups");
        if (!(groups instanceof List)) {
            return fields;
        }
        for (Object item : (List<?>) groups) {
            if (!(item instanceof Map)) {
                continue;
            }
            String field = optionalString(((Map<?, ?>) item).get("conflictType"));
            if (field != null && !fields.contains(field)) {
                fields.add(field);
            }
        }
        return fields;
    }

    /**
     * 将 CSV 文本按记录拆分，识别引号内换行，避免字段内容导致行号错乱。
     */
    private List<String> csvLines(String content) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < content.length() && content.charAt(i + 1) == '"') {
                    current.append(ch).append(content.charAt(i + 1));
                    i++;
                    continue;
                }
                quoted = !quoted;
            }
            if (!quoted && (ch == '\n' || ch == '\r')) {
                lines.add(current.toString());
                current.setLength(0);
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                continue;
            }
            current.append(ch);
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV 格式不正确：引号未闭合");
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * 解析单行 CSV 字段，处理逗号、双引号转义，并在格式错误时返回具体行号。
     */
    private List<String> csvColumns(String line, int lineNumber) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                    continue;
                }
                quoted = !quoted;
                continue;
            }
            if (!quoted && ch == ',') {
                columns.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(ch);
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV 格式不正确：第 " + lineNumber + " 行引号未闭合");
        }
        columns.add(current.toString());
        return columns;
    }

    /**
     * 判断 CSV 数据行是否为空行，空行跳过不参与导入计数。
     */
    private boolean isBlankCsvRow(List<String> columns) {
        for (String column : columns) {
            if (optionalString(column) != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 读取 CSV 必填字段，错误信息包含行号，便于运营人员快速修正源文件。
     */
    private String requiredCsvColumn(List<String> columns, int index, int lineNumber, String message) {
        String value = index < columns.size() ? optionalString(columns.get(index)) : null;
        if (value == null) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行" + message);
        }
        return value;
    }

    /**
     * 读取 CSV 可选字段，缺列或空白都按 null 处理，避免导入模板列不足时抛出下标异常。
     */
    private String optionalCsvColumn(List<String> columns, Integer index) {
        if (index == null || index >= columns.size()) {
            return null;
        }
        return optionalString(columns.get(index));
    }

    /**
     * 读取 CSV 可选长整数，活动编号等结构化字段格式错误时返回带行号的业务错误。
     */
    private Long optionalCsvLong(List<String> columns, Integer index, int lineNumber, String message) {
        String value = optionalCsvColumn(columns, index);
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行" + message);
        }
    }

    /**
     * 读取 CSV 可选时间，保持与线索创建编辑接口一致的 ISO 本地时间格式。
     */
    private LocalDateTime optionalCsvDateTime(List<String> columns, Integer index, int lineNumber, String message) {
        String value = optionalCsvColumn(columns, index);
        if (value == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行" + message);
        }
    }

    /**
     * 规范化 CSV 培育阶段，缺省保持新线索阶段，导入模板不能写入任意状态。
     */
    private String normalizeNurtureStage(String value) {
        String stage = optionalString(value);
        if (stage == null) {
            return "new";
        }
        if ("new".equals(stage) || "nurturing".equals(stage) || "qualified".equals(stage) || "invalid".equals(stage)) {
            return stage;
        }
        throw new IllegalArgumentException("线索培育阶段只能是 new、nurturing、qualified 或 invalid");
    }

    /**
     * 规范化 CSV 线索评分，空值按 0 处理，避免异常分值影响后续排序和统计。
     */
    private Integer normalizeLeadScore(String value, int lineNumber) {
        String scoreText = optionalString(value);
        if (scoreText == null) {
            return 0;
        }
        try {
            int score = Integer.parseInt(scoreText);
            if (score < 0 || score > 100) {
                throw new IllegalArgumentException("第 " + lineNumber + " 行线索评分必须在 0 到 100 之间");
            }
            return score;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行线索评分必须是数字");
        }
    }

    /**
     * 转义 CSV 字段，处理逗号、引号和换行，避免导出内容破坏表格结构。
     */
    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /**
     * 构造线索查询条件，查询范围必须从服务端当前租户出发，负责人条件只使用后端解析后的范围。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, Long ownerUserId) {
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery();
        if (ownerUserId != null) {
            query.eq("owner_user_id", ownerUserId);
        }
        return query;
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 校验当前套餐是否允许导出，导出属于商业权益，不能在功能开关关闭时继续读取数据。
     */
    private void ensureExportFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, "export");
        }
    }

    /**
     * 消费月度导出额度，线索导出与客户、联系人导出共享同一套餐次数。
     */
    private void consumeMonthlyExportQuota(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.consumeMonthlyExportQuota(tenantId);
        }
    }

    /**
     * 在线索导入前执行套餐线索容量校验，跳过冲突时只按实际写入数量占用容量。
     */
    private void ensureLeadCapacity(Long tenantId, int requestedCount) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            // 导入属于正式商用功能权益，容量校验前先确认当前套餐开通数据导入模块。
            entitlementService.ensureFeatureEnabled(tenantId, CommercialFeatureEntitlements.DATA_IMPORT);
            entitlementService.ensureLeadCapacity(tenantId, requestedCount);
        }
    }

    /**
     * 获取线索 Mapper，导入、预览和导出都必须真实读取当前租户线索表。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 写入租户侧线索导入导出审计，Mapper 缺失时保持兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 规范化线索手机号，统一去掉空白、横杠和括号，便于后续按联系方式稳定去重。
     */
    private String normalizeLeadPhone(Object value) {
        String phone = normalizeLeadPhoneForCompare(value);
        if (phone == null) {
            return null;
        }
        if (!phone.matches("^\\+?\\d{6,20}$")) {
            throw new IllegalArgumentException("线索电话格式不正确");
        }
        return phone;
    }

    /**
     * 按重复比较口径清洗手机号，历史脏数据只做分隔符归一，不在读取路径抛出异常。
     */
    private String normalizeLeadPhoneForCompare(Object value) {
        String phone = optionalString(value);
        if (phone == null) {
            return null;
        }
        String normalized = phone.replaceAll("[\\s\\-()]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * 规范化线索邮箱，统一小写并做基础格式校验，避免同一邮箱因大小写被拆成多条线索。
     */
    private String normalizeLeadEmail(Object value) {
        String email = normalizeLeadEmailForCompare(value);
        if (email == null) {
            return null;
        }
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("线索邮箱格式不正确");
        }
        return email;
    }

    /**
     * 按重复比较口径清洗邮箱，读取历史数据时只做小写归一，避免脏数据影响整个列表。
     */
    private String normalizeLeadEmailForCompare(Object value) {
        String email = optionalString(value);
        return email == null ? null : email.toLowerCase();
    }

    /**
     * 读取必填文本参数，统一处理空白值并返回稳定业务错误。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取布尔开关参数，导入冲突跳过策略只接受明确的 true 或 false。
     */
    private boolean booleanValue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException("功能开关必须是布尔值");
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 将 Mapper 可能返回的 null 列表转换为空列表，避免导入摘要出现空指针。
     */
    private List<Lead> safeLeadList(List<Lead> leads) {
        return leads == null ? new ArrayList<Lead>() : leads;
    }

    /**
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
