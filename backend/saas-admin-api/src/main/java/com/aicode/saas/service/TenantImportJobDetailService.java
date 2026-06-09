package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 租户导入任务详情服务，负责把任务、批次和结果摘要聚合为可展示的影响范围。
 */
@Service
public class TenantImportJobDetailService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final List<String> SENSITIVE_KEYS = Arrays.asList(
            "storagekey", "localpath", "tenantstoragepath", "password", "token", "apikey",
            "api_key", "secret", "privatekey", "credential", "filedigest");

    private final ObjectProvider<TenantImportJobMapper> jobMapperProvider;
    private final ObjectProvider<TenantImportBatchMapper> batchMapperProvider;

    /**
     * 注入导入任务和批次 Mapper，详情读取始终以当前登录租户为边界。
     */
    @Autowired
    public TenantImportJobDetailService(ObjectProvider<TenantImportJobMapper> jobMapperProvider,
                                        ObjectProvider<TenantImportBatchMapper> batchMapperProvider) {
        this.jobMapperProvider = jobMapperProvider;
        this.batchMapperProvider = batchMapperProvider;
    }

    /**
     * 查询导入任务详情，返回批次计数、影响记录、错误摘要和操作者，不暴露存储键或本地路径。
     */
    public Map<String, Object> jobDetail(Long tenantId, Long jobId) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        TenantImportJob job = loadJob(tenantId, jobId);
        List<TenantImportBatch> batches = loadBatches(tenantId, jobId);
        Map<String, Object> root = mergedResult(job, batches);
        Map<String, Object> summary = summary(root);
        Map<String, Object> impactSummary = impactCounts(summary, batches);
        List<Map<String, Object>> batchRows = batchRows(batches);

        return row("tenantId", tenantId,
                "jobId", job.getId(),
                "objectType", job.getObjectType(),
                "fileName", sanitizeFileName(job.getFileName()),
                "fileSize", job.getFileSize(),
                "status", job.getStatus(),
                "statusLabel", TenantImportStatus.fromCode(job.getStatus()).label(),
                "createdByUserId", job.getCreatedByUserId(),
                "operatorLabel", operatorLabel(job.getCreatedByUserId()),
                "createdAt", job.getCreatedAt(),
                "updatedAt", job.getUpdatedAt(),
                "summary", impactSummary,
                "batchDetail", row("summary", impactSummary, "batches", batchRows),
                "batches", batchRows,
                "createdRecords", sanitizedRows(collectRows(root, summary, "createdRecords")),
                "updatedRecords", sanitizedRows(collectRows(root, summary, "updatedRecords")),
                "skippedRecords", sanitizedRows(collectRows(root, summary, "skippedRecords", "skippedRows")),
                "failedRecords", sanitizedRows(collectRows(root, summary, "failedRecords", "rowErrors")),
                "rowErrors", sanitizedRows(collectRows(root, summary, "rowErrors")),
                "headerErrors", sanitizedRows(collectRows(root, summary, "headerErrors")),
                "referencedObjects", sanitizedRows(collectRows(root, summary, "referencedObjects", "referenceObjects")),
                "objectResults", sanitizedRows(collectRows(root, summary, "objectResults")));
    }

    /**
     * 按租户和任务编号读取任务，并对 Mapper 返回结果再次做租户边界校验。
     */
    private TenantImportJob loadJob(Long tenantId, Long jobId) {
        TenantImportJob job = requireJobMapper().selectOne(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId)
                .eq("id", jobId));
        if (job == null || !tenantId.equals(job.getTenantId())) {
            throw new IllegalArgumentException("导入任务不存在");
        }
        return job;
    }

    /**
     * 读取任务下所有批次，并过滤异常跨租户或跨任务返回值。
     */
    private List<TenantImportBatch> loadBatches(Long tenantId, Long jobId) {
        List<TenantImportBatch> rows = requireBatchMapper().selectList(new QueryWrapper<TenantImportBatch>()
                .eq("tenant_id", tenantId)
                .eq("job_id", jobId)
                .orderByAsc("id"));
        if (rows == null) {
            return Collections.emptyList();
        }
        List<TenantImportBatch> batches = new ArrayList<>();
        for (TenantImportBatch batch : rows) {
            if (batch != null && tenantId.equals(batch.getTenantId()) && jobId.equals(batch.getJobId())) {
                batches.add(batch);
            }
        }
        return batches;
    }

    /**
     * 合并任务和批次中可用的导入结果摘要，优先使用任务正式导入结果。
     */
    private Map<String, Object> mergedResult(TenantImportJob job, List<TenantImportBatch> batches) {
        Map<String, Object> root = jsonMap(firstText(job.getImportResultJson(), job.getPreviewResultJson()));
        if (!root.isEmpty()) {
            return root;
        }
        for (TenantImportBatch batch : batches) {
            root = jsonMap(firstText(batch.getImportResultJson(), batch.getPreviewResultJson()));
            if (!root.isEmpty()) {
                return root;
            }
        }
        return new LinkedHashMap<>();
    }

    /**
     * 读取导入摘要，兼容 summary 包裹和根级摘要两种结构。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> summary(Map<String, Object> root) {
        if (root.get("summary") instanceof Map) {
            return new LinkedHashMap<>((Map<String, Object>) root.get("summary"));
        }
        return root == null ? new LinkedHashMap<String, Object>() : new LinkedHashMap<>(root);
    }

    /**
     * 计算详情页影响计数，优先使用结果 JSON，缺失时回退批次表计数。
     */
    private Map<String, Object> impactCounts(Map<String, Object> summary, List<TenantImportBatch> batches) {
        Integer totalCount = firstInt(summary, "totalCount", "totalRows", "total");
        Integer createdCount = firstInt(summary, "createdCount", "successRows", "successCount", "success");
        Integer updatedCount = firstInt(summary, "updatedCount", "updatedRows", "updateCount");
        Integer skippedCount = firstInt(summary, "skippedCount", "skippedRows", "skipCount", "skip");
        Integer failedCount = firstInt(summary, "failedCount", "failedRows", "failCount", "errorRows", "failed");
        if (totalCount == null || createdCount == null || skippedCount == null || failedCount == null) {
            int total = 0;
            int success = 0;
            int skipped = 0;
            int failed = 0;
            for (TenantImportBatch batch : batches) {
                total += safeInt(batch.getTotalCount());
                success += safeInt(batch.getSuccessCount());
                skipped += safeInt(batch.getSkippedCount());
                failed += safeInt(batch.getFailedCount());
            }
            totalCount = totalCount == null ? total : totalCount;
            createdCount = createdCount == null ? success : createdCount;
            skippedCount = skippedCount == null ? skipped : skippedCount;
            failedCount = failedCount == null ? failed : failedCount;
        }
        return row("totalCount", safeInt(totalCount),
                "createdCount", safeInt(createdCount),
                "updatedCount", safeInt(updatedCount),
                "skippedCount", safeInt(skippedCount),
                "failedCount", safeInt(failedCount));
    }

    /**
     * 从根级和 summary 中按候选键收集行列表。
     */
    private List<Map<String, Object>> collectRows(Map<String, Object> root, Map<String, Object> summary, String... keys) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String key : keys) {
            addUniqueRows(rows, copyRows(summary.get(key)));
            addUniqueRows(rows, copyRows(root.get(key)));
        }
        return rows;
    }

    /**
     * 合并行列表并按 Map 内容去重，兼容执行结果在根级和 summary 同时保存明细的情况。
     */
    private void addUniqueRows(List<Map<String, Object>> target, List<Map<String, Object>> source) {
        for (Map<String, Object> row : source) {
            if (!target.contains(row)) {
                target.add(row);
            }
        }
    }

    /**
     * 将批次模型转换为详情页可展示行，不返回 fileDigest 或存储路径。
     */
    private List<Map<String, Object>> batchRows(List<TenantImportBatch> batches) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TenantImportBatch batch : batches) {
            rows.add(row("id", batch.getId(),
                    "batchNo", batch.getBatchNo(),
                    "objectType", batch.getObjectType(),
                    "fileName", sanitizeFileName(batch.getFileName()),
                    "status", batch.getStatus(),
                    "statusLabel", TenantImportStatus.fromCode(batch.getStatus()).label(),
                    "totalCount", safeInt(batch.getTotalCount()),
                    "successCount", safeInt(batch.getSuccessCount()),
                    "failedCount", safeInt(batch.getFailedCount()),
                    "skippedCount", safeInt(batch.getSkippedCount()),
                    "createdByUserId", batch.getCreatedByUserId(),
                    "createdAt", batch.getCreatedAt(),
                    "updatedAt", batch.getUpdatedAt()));
        }
        return rows;
    }

    /**
     * 清理多行明细中的敏感键和值，确保详情接口不会外显路径、存储键或凭据。
     */
    private List<Map<String, Object>> sanitizedRows(List<Map<String, Object>> rows) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            result.add(sanitizedMap(row));
        }
        return result;
    }

    /**
     * 清理单行 Map，敏感键直接跳过，字符串值统一脱敏。
     */
    private Map<String, Object> sanitizedMap(Map<String, Object> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (source == null) {
            return result;
        }
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            if (!isSensitiveKey(key)) {
                result.put(key, sanitizeValue(entry.getValue()));
            }
        }
        return result;
    }

    /**
     * 清理任意展示值，列表和 Map 递归处理。
     */
    @SuppressWarnings("unchecked")
    private Object sanitizeValue(Object value) {
        if (value instanceof Map) {
            return sanitizedMap((Map<String, Object>) value);
        }
        if (value instanceof List) {
            List<Object> result = new ArrayList<>();
            for (Object item : (List<Object>) value) {
                result.add(sanitizeValue(item));
            }
            return result;
        }
        return value instanceof String ? sanitizeText((String) value) : value;
    }

    /**
     * 判断字段名是否属于不能回显的敏感字段。
     */
    private boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT).replace("_", "");
        for (String sensitiveKey : SENSITIVE_KEYS) {
            if (normalized.contains(sensitiveKey)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 解析 JSON 字符串，格式异常时按空摘要处理，避免详情读取暴露原始错误栈。
     */
    private Map<String, Object> jsonMap(String json) {
        String text = optionalString(json);
        if (text == null) {
            return new LinkedHashMap<>();
        }
        try {
            return JSON_MAPPER.readValue(text, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            return new LinkedHashMap<>();
        }
    }

    /**
     * 复制 Map 列表，非列表或非 Map 元素忽略。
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
     * 按候选字段读取第一个整数值。
     */
    private Integer firstInt(Map<String, Object> source, String... keys) {
        if (source == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (!source.containsKey(key)) {
                continue;
            }
            Object value = source.get(key);
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            if (value != null && !String.valueOf(value).trim().isEmpty()) {
                try {
                    return Integer.valueOf(String.valueOf(value).trim());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * 清理展示文本中的本地路径、存储键、租户存储路径和常见凭据片段。
     */
    private String sanitizeText(String value) {
        String text = optionalString(value);
        if (text == null) {
            return "";
        }
        return text
                .replaceAll("[A-Za-z]:\\\\[^\\s，。；,]+", "[已脱敏]")
                .replaceAll("(?i)storageKey\\s*[:=]\\s*[^\\s，。；,]+", "[已脱敏]")
                .replaceAll("tenant/\\d+/[^\\s，。；,]+", "[已脱敏]")
                .replaceAll("(?i)(token|password|apiKey|api_key|secret)\\s*[:=]\\s*[^\\s，。；,]+", "$1=[已脱敏]")
                .replaceAll("(?i)sk-[a-z0-9]{8,}", "[已脱敏]")
                .replaceAll("(?i)(Exception|StackTrace)", "")
                .trim();
    }

    /**
     * 清理文件名，只保留文件本名且移除 storageKey 字样。
     */
    private String sanitizeFileName(String value) {
        String text = optionalString(value);
        if (text == null) {
            return "未命名导入文件";
        }
        int slashIndex = Math.max(text.lastIndexOf('/'), text.lastIndexOf('\\'));
        if (slashIndex >= 0 && slashIndex + 1 < text.length()) {
            text = text.substring(slashIndex + 1);
        }
        text = sanitizeText(text).replaceAll("(?i)storageKey", "").replace("..", "").trim();
        return text.isEmpty() ? "未命名导入文件" : text;
    }

    /**
     * 操作者当前以用户编号兜底展示，避免详情服务额外读取账号敏感字段。
     */
    private String operatorLabel(Long userId) {
        return userId == null ? "未知操作者" : "用户 #" + userId;
    }

    /**
     * 返回首个非空文本。
     */
    private String firstText(String first, String second) {
        String firstText = optionalString(first);
        return firstText == null ? optionalString(second) : firstText;
    }

    /**
     * 空整数按 0 处理。
     */
    private int safeInt(Integer value) {
        return value == null ? 0 : Math.max(0, value);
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
     * 校验正整数参数。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 获取导入任务 Mapper。
     */
    private TenantImportJobMapper requireJobMapper() {
        TenantImportJobMapper mapper = jobMapperProvider == null ? null : jobMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取导入批次 Mapper。
     */
    private TenantImportBatchMapper requireBatchMapper() {
        TenantImportBatchMapper mapper = batchMapperProvider == null ? null : batchMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入批次组件不可用");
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
}
