package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.mapper.TenantImportQualityTaskMapper;
import com.aicode.saas.module.crm.mapper.CrmDataQualityTaskMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.crm.model.TenantImportQualityTask;
import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 导入数据质量任务服务，负责从正式导入摘要生成、查询和处理租户内质量任务。
 */
@Service
public class TenantImportQualityTaskService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final Set<String> ALLOWED_STATUSES =
            new HashSet<>(Arrays.asList("pending", "resolved", "ignored"));
    private static final Pattern SENSITIVE_FRAGMENT = Pattern.compile(
            "(?i)(storagekey|localpath|tenantstoragepath|password|token|apikey|api_key|secret|privatekey|credential|stack)\\s*[:=]\\s*[^,，;；\\s]+");
    private static final Pattern WINDOWS_PATH = Pattern.compile("(?i)[a-z]:\\\\[^,，;；\\s]+");

    private final ObjectProvider<TenantImportJobMapper> jobMapperProvider;
    private final ObjectProvider<TenantImportQualityTaskMapper> taskMapperProvider;
    private CrmDataQualityTaskMapper crmDataQualityTaskMapper;

    /**
     * 注入导入任务和质量任务 Mapper，服务始终以登录态租户为查询边界。
     */
    @Autowired
    public TenantImportQualityTaskService(ObjectProvider<TenantImportJobMapper> jobMapperProvider,
                                          ObjectProvider<TenantImportQualityTaskMapper> taskMapperProvider) {
        this.jobMapperProvider = jobMapperProvider;
        this.taskMapperProvider = taskMapperProvider;
    }

    /**
     * 注入统一数据质量任务 Mapper，用于导入问题进入统一治理工作台。
     */
    @Autowired(required = false)
    public void setCrmDataQualityTaskMapper(CrmDataQualityTaskMapper crmDataQualityTaskMapper) {
        this.crmDataQualityTaskMapper = crmDataQualityTaskMapper;
    }

    /**
     * 从已持久化正式导入结果幂等生成质量任务，无法识别的问题仍保留在原始导入详情中。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> generateTasks(Long tenantId, Long actorUserId, Long jobId) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        TenantImportJob job = loadJob(tenantId, jobId);
        Map<String, Object> result = jsonMap(job.getImportResultJson());
        List<Map<String, Object>> issueRows = collectIssueRows(result);
        Set<String> existingKeys = existingTaskKeys(tenantId, jobId);
        int createdCount = 0;
        for (Map<String, Object> issueRow : issueRows) {
            ClassifiedIssue issue = classify(issueRow);
            if (issue == null) {
                continue;
            }
            Integer lineNumber = integerValue(first(issueRow, "lineNumber", "line", "rowNumber"));
            Long objectId = longValue(first(issueRow, "objectId", "recordId", "id"));
            String fieldCode = text(first(issueRow, "fieldCode", "field", "column"));
            String taskKey = taskKey(lineNumber, objectId, issue.type, fieldCode, issue.summary);
            if (!existingKeys.add(taskKey)) {
                continue;
            }
            TenantImportQualityTask task = new TenantImportQualityTask(null, tenantId, jobId, taskKey,
                    job.getObjectType(), objectId, lineNumber, issue.type, issue.label, fieldCode,
                    sanitizeSummary(issue.summary), "pending",
                    routePath(jobId, job.getObjectType(), objectId, lineNumber), actorUserId);
            requireTaskMapper().insert(task);
            createdCount++;
        }
        return row("jobId", jobId, "createdCount", createdCount,
                "totalCount", listTasks(tenantId, jobId, null, null).size());
    }

    /**
     * 查询当前租户指定导入任务的质量任务，可按受控状态和问题类型筛选。
     */
    public List<Map<String, Object>> listTasks(Long tenantId, Long jobId, String status, String issueType) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        loadJob(tenantId, jobId);
        String normalizedStatus = optionalText(status);
        if (normalizedStatus != null && !ALLOWED_STATUSES.contains(normalizedStatus)) {
            throw new IllegalArgumentException("质量任务状态不合法");
        }
        QueryWrapper<TenantImportQualityTask> query = new QueryWrapper<TenantImportQualityTask>()
                .eq("tenant_id", tenantId).eq("import_job_id", jobId);
        if (normalizedStatus != null) {
            query.eq("status", normalizedStatus);
        }
        String normalizedIssueType = optionalText(issueType);
        if (normalizedIssueType != null) {
            query.eq("issue_type", normalizedIssueType);
        }
        query.orderByAsc("status").orderByAsc("line_number").orderByAsc("id");
        List<TenantImportQualityTask> tasks = requireTaskMapper().selectList(query);
        if (tasks == null) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (TenantImportQualityTask task : tasks) {
            if (task != null && tenantId.equals(task.getTenantId()) && jobId.equals(task.getImportJobId())) {
                result.add(toRow(task));
            }
        }
        return result;
    }

    /**
     * 更新质量任务状态，只允许待处理、已解决和已忽略三种受控状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateStatus(Long tenantId, Long actorUserId, Long taskId, String status) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(taskId, "质量任务ID不能为空");
        String normalizedStatus = optionalText(status);
        if (normalizedStatus == null || !ALLOWED_STATUSES.contains(normalizedStatus)) {
            throw new IllegalArgumentException("质量任务状态不合法");
        }
        TenantImportQualityTask task = requireTaskMapper().selectOne(new QueryWrapper<TenantImportQualityTask>()
                .eq("tenant_id", tenantId).eq("id", taskId));
        if (task == null || !tenantId.equals(task.getTenantId())) {
            throw new IllegalArgumentException("质量任务不存在");
        }
        task.updateStatus(normalizedStatus, actorUserId);
        requireTaskMapper().updateById(task);
        return toRow(task);
    }

    /**
     * 将导入质量任务同步到统一数据质量工作台，保留导入批次和行号上下文。
     */
    public Map<String, Object> syncToDataQualityWorkbench(Long tenantId, Long actorUserId, Long jobId) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        loadJob(tenantId, jobId);
        CrmDataQualityTaskMapper mapper = requireCrmDataQualityTaskMapper();
        List<Map<String, Object>> importTasks = listTasks(tenantId, jobId, "pending", null);
        Set<String> existingKeys = existingUnifiedTaskKeys(tenantId, jobId);
        int createdCount = 0;
        for (Map<String, Object> importTask : importTasks) {
            String taskKey = "import:" + jobId + ":" + importTask.get("id");
            if (!existingKeys.add(taskKey)) {
                continue;
            }
            mapper.insert(new CrmDataQualityTask(null, tenantId, taskKey,
                    String.valueOf(importTask.get("issueType")),
                    String.valueOf(importTask.get("issueLabel")),
                    String.valueOf(importTask.get("objectType")),
                    longValue(importTask.get("objectId")), null,
                    String.valueOf(importTask.get("fieldCode")),
                    String.valueOf(importTask.get("issueSummary")),
                    "跳转导入上下文修正数据或标记忽略",
                    "pending", "import_job", jobId,
                    integerValue(importTask.get("lineNumber")), actorUserId));
            createdCount++;
        }
        return row("jobId", jobId, "createdCount", createdCount);
    }

    /**
     * 读取当前租户导入任务，并拒绝跨租户 Mapper 返回值。
     */
    private TenantImportJob loadJob(Long tenantId, Long jobId) {
        TenantImportJob job = requireJobMapper().selectOne(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId).eq("id", jobId));
        if (job == null || !tenantId.equals(job.getTenantId())) {
            throw new IllegalArgumentException("导入任务不存在");
        }
        return job;
    }

    /**
     * 汇总根级、摘要和对象结果中的失败或跳过行，按内容去重。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> collectIssueRows(Map<String, Object> root) {
        List<Map<String, Object>> rows = new ArrayList<>();
        addRows(rows, root);
        Object summary = root.get("summary");
        if (summary instanceof Map) {
            addRows(rows, (Map<String, Object>) summary);
            for (Map<String, Object> objectResult : maps(((Map<String, Object>) summary).get("objectResults"))) {
                addRows(rows, objectResult);
            }
        }
        for (Map<String, Object> objectResult : maps(root.get("objectResults"))) {
            addRows(rows, objectResult);
        }
        return rows;
    }

    /**
     * 从单层结果中收集常见错误明细键，避免同一 Map 重复加入。
     */
    private void addRows(List<Map<String, Object>> target, Map<String, Object> source) {
        for (String key : Arrays.asList("rowErrors", "failedRecords", "skippedRecords", "skippedRows")) {
            for (Map<String, Object> item : maps(source.get(key))) {
                if (!target.contains(item)) {
                    target.add(item);
                }
            }
        }
    }

    /**
     * 根据字段编码和原因文本识别五类受控质量问题。
     */
    private ClassifiedIssue classify(Map<String, Object> row) {
        String field = optionalText(text(first(row, "fieldCode", "field", "column")));
        String reason = text(first(row, "reason", "message", "error", "issueSummary"));
        String probe = ((field == null ? "" : field) + " " + reason).toLowerCase(Locale.ROOT);
        if (probe.contains("重复") || probe.contains("已存在") || probe.contains("duplicate")) {
            return new ClassifiedIssue("duplicate", "重复数据", reason);
        }
        if (isOwnerField(field) && (probe.contains("未分配") || probe.contains("不能为空")
                || probe.contains("不存在") || probe.contains("缺失"))) {
            return new ClassifiedIssue("unassigned_owner", "未分配负责人", reason);
        }
        if (isCustomerField(field) && (probe.contains("不存在") || probe.contains("无法关联")
                || probe.contains("关联客户") || probe.contains("不能为空") || probe.contains("缺失"))) {
            return new ClassifiedIssue("missing_relation", "缺少关联客户", reason);
        }
        if (isAmountField(field) || probe.contains("金额异常") || probe.contains("金额格式")) {
            return new ClassifiedIssue("abnormal_amount", "金额异常", reason);
        }
        if (probe.contains("不能为空") || probe.contains("必填") || probe.contains("缺失")) {
            return new ClassifiedIssue("missing_field", "缺失字段", reason);
        }
        return null;
    }

    /**
     * 读取已存在任务键，生成接口重复调用时不创建重复任务。
     */
    private Set<String> existingTaskKeys(Long tenantId, Long jobId) {
        List<TenantImportQualityTask> tasks = requireTaskMapper().selectList(new QueryWrapper<TenantImportQualityTask>()
                .eq("tenant_id", tenantId).eq("import_job_id", jobId));
        Set<String> keys = new HashSet<>();
        if (tasks != null) {
            for (TenantImportQualityTask task : tasks) {
                if (task != null && task.getTaskKey() != null) {
                    keys.add(task.getTaskKey());
                }
            }
        }
        return keys;
    }

    private Set<String> existingUnifiedTaskKeys(Long tenantId, Long jobId) {
        Set<String> keys = new HashSet<>();
        List<CrmDataQualityTask> tasks = requireCrmDataQualityTaskMapper().selectList(new QueryWrapper<CrmDataQualityTask>()
                .eq("tenant_id", tenantId).eq("source_type", "import_job").eq("source_id", jobId));
        if (tasks != null) {
            for (CrmDataQualityTask task : tasks) {
                if (task != null && task.getTaskKey() != null) {
                    keys.add(task.getTaskKey());
                }
            }
        }
        return keys;
    }

    /**
     * 构造稳定任务键，优先使用行号或对象编号并纳入问题类型和字段。
     */
    private String taskKey(Integer lineNumber, Long objectId, String issueType, String fieldCode, String summary) {
        String context = lineNumber != null ? "line:" + lineNumber
                : objectId != null ? "object:" + objectId : "summary:" + Integer.toHexString(summary.hashCode());
        return limit(context + ":" + issueType + ":" + (fieldCode == null ? "-" : fieldCode), 160);
    }

    /**
     * 根据业务对象或 CSV 行号生成站内上下文，不生成外部地址。
     */
    private String routePath(Long jobId, String objectType, Long objectId, Integer lineNumber) {
        if (objectId != null) {
            if ("customer".equals(objectType)) {
                return "/tenant/crm/customers?customerId=" + objectId;
            }
            if ("lead".equals(objectType)) {
                return "/tenant/crm/leads?leadId=" + objectId;
            }
            if ("opportunity".equals(objectType)) {
                return "/tenant/crm/opportunities?opportunityId=" + objectId;
            }
        }
        return "/tenant/crm/import-center?jobId=" + jobId
                + (lineNumber == null ? "" : "&line=" + lineNumber);
    }

    /**
     * 清理敏感键值和本地路径，并限制摘要长度。
     */
    private String sanitizeSummary(String value) {
        String sanitized = SENSITIVE_FRAGMENT.matcher(text(value)).replaceAll("[已隐藏]");
        sanitized = WINDOWS_PATH.matcher(sanitized).replaceAll("[已隐藏路径]");
        return limit(sanitized.trim().isEmpty() ? "导入数据存在质量问题" : sanitized.trim(), 255);
    }

    /**
     * 将任务模型转换为前端稳定结构，不返回任务键等内部幂等信息。
     */
    private Map<String, Object> toRow(TenantImportQualityTask task) {
        return row("id", task.getId(), "importJobId", task.getImportJobId(),
                "objectType", task.getObjectType(), "objectId", task.getObjectId(),
                "lineNumber", task.getLineNumber(), "issueType", task.getIssueType(),
                "issueLabel", task.getIssueLabel(), "fieldCode", task.getFieldCode(),
                "issueSummary", sanitizeSummary(task.getIssueSummary()), "status", task.getStatus(),
                "statusLabel", statusLabel(task.getStatus()), "routePath", task.getRoutePath(),
                "resolvedByUserId", task.getResolvedByUserId(), "resolvedAt", task.getResolvedAt(),
                "createdAt", task.getCreatedAt(), "updatedAt", task.getUpdatedAt());
    }

    private boolean isAmountField(String field) {
        return field != null && field.toLowerCase(Locale.ROOT).contains("amount");
    }

    private boolean isCustomerField(String field) {
        return field != null && field.toLowerCase(Locale.ROOT).startsWith("customer");
    }

    private boolean isOwnerField(String field) {
        return field != null && field.toLowerCase(Locale.ROOT).contains("owner");
    }

    private String statusLabel(String status) {
        if ("resolved".equals(status)) return "已解决";
        if ("ignored".equals(status)) return "已忽略";
        return "待处理";
    }

    private Map<String, Object> jsonMap(String value) {
        if (value == null || value.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            return JSON_MAPPER.readValue(value, new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (Exception ex) {
            throw new IllegalArgumentException("导入结果摘要格式不正确");
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> maps(Object value) {
        if (!(value instanceof List)) return Collections.emptyList();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object item : (List<Object>) value) {
            if (item instanceof Map) rows.add(new LinkedHashMap<>((Map<String, Object>) item));
        }
        return rows;
    }

    private Object first(Map<String, Object> row, String... keys) {
        for (String key : keys) {
            if (row.get(key) != null) return row.get(key);
        }
        return null;
    }

    private Integer integerValue(Object value) {
        try { return value == null ? null : Integer.valueOf(String.valueOf(value)); }
        catch (NumberFormatException ex) { return null; }
    }

    private Long longValue(Object value) {
        try { return value == null ? null : Long.valueOf(String.valueOf(value)); }
        catch (NumberFormatException ex) { return null; }
    }

    private String optionalText(String value) {
        String normalized = text(value).trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String limit(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0) throw new IllegalArgumentException(message);
    }

    private TenantImportJobMapper requireJobMapper() {
        TenantImportJobMapper mapper = jobMapperProvider.getIfAvailable();
        if (mapper == null) throw new IllegalStateException("导入任务组件不可用");
        return mapper;
    }

    private TenantImportQualityTaskMapper requireTaskMapper() {
        TenantImportQualityTaskMapper mapper = taskMapperProvider.getIfAvailable();
        if (mapper == null) throw new IllegalStateException("导入质量任务组件不可用");
        return mapper;
    }

    private CrmDataQualityTaskMapper requireCrmDataQualityTaskMapper() {
        if (crmDataQualityTaskMapper == null) throw new IllegalStateException("统一数据质量任务组件不可用");
        return crmDataQualityTaskMapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put(String.valueOf(values[i]), values[i + 1]);
        return result;
    }

    /**
     * 质量问题分类结果，集中保存类型、标签和原始原因。
     */
    private static class ClassifiedIssue {
        private final String type;
        private final String label;
        private final String summary;

        private ClassifiedIssue(String type, String label, String summary) {
            this.type = type;
            this.label = label;
            this.summary = summary;
        }
    }
}
