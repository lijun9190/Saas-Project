package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户导入正式执行服务，负责把预检任务状态、依赖编排和最终结果摘要串成受控闭环。
 */
@Service
public class TenantImportExecutionService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private final ObjectProvider<TenantImportJobMapper> importJobMapperProvider;
    private final ObjectProvider<TenantImportJobService> importJobServiceProvider;
    private TenantImportDependencyService dependencyService;
    private TenantImportQualityTaskService importQualityTaskService;
    private TenantImportFailureRecorder importFailureRecorder;
    private BackgroundTaskService backgroundTaskService;

    /**
     * 注入导入任务和八类对象导入服务，执行层只做状态前置校验和结果持久化。
     */
    @Autowired
    public TenantImportExecutionService(ObjectProvider<TenantImportJobMapper> importJobMapperProvider,
                                        ObjectProvider<TenantImportJobService> importJobServiceProvider,
                                        ObjectProvider<TenantCustomerImportService> customerImportServiceProvider,
                                        ObjectProvider<TenantContactImportService> contactImportServiceProvider,
                                        ObjectProvider<TenantLeadImportService> leadImportServiceProvider,
                                        ObjectProvider<TenantOpportunityImportService> opportunityImportServiceProvider,
                                        ObjectProvider<TenantContractImportService> contractImportServiceProvider,
                                        ObjectProvider<TenantTicketImportService> ticketImportServiceProvider,
                                        ObjectProvider<TenantVisitImportService> visitImportServiceProvider,
                                        ObjectProvider<TenantFollowTaskImportService> followTaskImportServiceProvider) {
        this.importJobMapperProvider = importJobMapperProvider;
        this.importJobServiceProvider = importJobServiceProvider;
        this.dependencyService = new TenantImportDependencyService(customerImportServiceProvider,
                contactImportServiceProvider, leadImportServiceProvider, opportunityImportServiceProvider,
                contractImportServiceProvider, ticketImportServiceProvider, visitImportServiceProvider,
                followTaskImportServiceProvider, importJobServiceProvider);
    }

    /**
     * 注入导入质量任务服务，正式结果落库后自动生成可跟踪问题任务。
     */
    @Autowired(required = false)
    public void setImportQualityTaskService(TenantImportQualityTaskService importQualityTaskService) {
        this.importQualityTaskService = importQualityTaskService;
    }

    /**
     * 注入受 Spring 代理的依赖编排服务，正式导入业务数据在独立完整事务中执行。
     */
    @Autowired(required = false)
    public void setDependencyService(TenantImportDependencyService dependencyService) {
        this.dependencyService = dependencyService;
    }

    /**
     * 注入独立失败记录器，业务事务回滚后仍可稳定保存失败状态。
     */
    @Autowired(required = false)
    public void setImportFailureRecorder(TenantImportFailureRecorder importFailureRecorder) {
        this.importFailureRecorder = importFailureRecorder;
    }

    /**
     * 注入统一后台任务服务，导入领域任务继续保存明细，同时上报统一状态摘要。
     */
    @Autowired(required = false)
    public void setBackgroundTaskService(BackgroundTaskService backgroundTaskService) {
        this.backgroundTaskService = backgroundTaskService;
    }

    /**
     * 创建导入任务并执行 CSV 预检，预检结果会同步写入任务和批次状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> previewImportCsv(Long tenantId, Long actorUserId, String roleCode,
                                                Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        Map<String, Object> input = importInput(body);
        Map<String, Object> job = requireImportJobService().createJob(tenantId, actorUserId, roleCode, input);
        Long jobId = requiredLong(job.get("id"), "导入任务ID不能为空");
        Map<String, Object> preview = dependencyService.previewBatch(tenantId, actorUserId, roleCode, input);
        String status = previewPassed(preview)
                ? TenantImportJobService.STATUS_PREVIEW_PASSED : TenantImportJobService.STATUS_PREVIEW_FAILED;
        Map<String, Object> marked = requireImportJobService().markPreviewResult(tenantId, actorUserId,
                roleCode, jobId, status, toJson(preview));
        Map<String, Object> result = new LinkedHashMap<>(preview);
        result.put("jobId", jobId);
        result.put("status", marked.get("status"));
        result.put("statusLabel", marked.get("statusLabel"));
        if (job.get("batchNo") != null) {
            result.put("batchNo", job.get("batchNo"));
        }
        return result;
    }

    /**
     * 执行已预检通过的导入任务，正式写表前会再次通过依赖编排服务复跑对象级预检。
     */
    public Map<String, Object> executeImport(Long tenantId, Long actorUserId, String roleCode,
                                             Long jobId, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        TenantImportJob job = loadJob(tenantId, jobId);
        if (!TenantImportJobService.STATUS_PREVIEW_PASSED.equals(job.getStatus())) {
            throw new IllegalStateException("当前导入任务尚未预检通过");
        }
        Map<String, Object> input = importInput(body);
        assertObjectTypeMatchesJob(job, input);
        String importingJson = toJson(row("jobId", jobId, "status", TenantImportJobService.STATUS_IMPORTING));
        int claimed = requireImportJobMapper().claimImportExecution(tenantId, jobId, importingJson);
        if (claimed != 1) {
            throw new IllegalStateException("当前导入任务已被其他请求执行");
        }
        try {
            Map<String, Object> imported = dependencyService.importBatch(tenantId, actorUserId, roleCode, input);
            List<Map<String, Object>> createdRecords = createdRecords(imported);
            Map<String, Object> summary = imported.get("summary") instanceof Map
                    ? new LinkedHashMap<>((Map<String, Object>) imported.get("summary"))
                    : new LinkedHashMap<String, Object>();
            summary.put("createdRecords", createdRecords);
            summary.put("createdCount", intValue(summary.get("successCount"), 0));
            summary.put("skippedCount", intValue(summary.get("skipCount"), 0));
            summary.put("failedCount", intValue(summary.get("failCount"), 0));
            Map<String, Object> resultForStorage = new LinkedHashMap<>(imported);
            resultForStorage.put("jobId", jobId);
            resultForStorage.put("summary", summary);
            resultForStorage.put("createdRecords", createdRecords);
            String status = String.valueOf(imported.get("status"));
            Map<String, Object> marked = requireImportJobService().markImportResult(tenantId, actorUserId,
                    roleCode, jobId, status, toJson(resultForStorage));
            recordBackgroundSuccess(tenantId, actorUserId, jobId, summary);
            generateQualityTasksSafely(tenantId, actorUserId, jobId);
            Map<String, Object> result = new LinkedHashMap<>(marked);
            result.putAll(resultForStorage);
            result.put("status", marked.get("status"));
            result.put("statusLabel", marked.get("statusLabel"));
            return result;
        } catch (RuntimeException ex) {
            if (importFailureRecorder != null) {
                importFailureRecorder.recordFailure(tenantId, actorUserId, roleCode, jobId, ex);
            }
            recordBackgroundFailure(tenantId, actorUserId, jobId, ex);
            throw ex;
        }
    }

    /**
     * 将导入成功摘要接入统一任务中心，不复制 CSV 原文和行级敏感数据。
     */
    private void recordBackgroundSuccess(Long tenantId, Long actorUserId, Long jobId, Map<String, Object> summary) {
        if (backgroundTaskService != null) {
            backgroundTaskService.recordSuccess(tenantId, actorUserId, "crm_import", "import-job-" + jobId,
                    toJson(summary), null, null, null);
        }
    }

    /**
     * 将导入失败状态接入统一任务中心，失败摘要由任务服务统一脱敏。
     */
    private void recordBackgroundFailure(Long tenantId, Long actorUserId, Long jobId, RuntimeException error) {
        if (backgroundTaskService != null) {
            backgroundTaskService.recordFailure(tenantId, actorUserId, "crm_import", "import-job-" + jobId,
                    error.getMessage(), null);
        }
    }

    /**
     * 质量任务属于导入后治理能力，生成异常不能覆盖已经成功持久化的正式导入结果。
     */
    private void generateQualityTasksSafely(Long tenantId, Long actorUserId, Long jobId) {
        if (importQualityTaskService == null) {
            return;
        }
        try {
            importQualityTaskService.generateTasks(tenantId, actorUserId, jobId);
        } catch (RuntimeException ignored) {
            // 用户仍可从导入中心手动补生成，正式导入结果不能因治理任务异常被回滚。
        }
    }

    /**
     * 读取当前租户导入任务，Mapper 返回后再次校验租户边界。
     */
    private TenantImportJob loadJob(Long tenantId, Long jobId) {
        TenantImportJob job = requireImportJobMapper().selectOne(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId)
                .eq("id", jobId));
        if (job == null || !tenantId.equals(job.getTenantId())) {
            throw new IllegalArgumentException("导入任务不存在");
        }
        return job;
    }

    /**
     * 规范化导入输入，兼容旧前端未传文件名时自动生成脱敏文件名。
     */
    private Map<String, Object> importInput(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("导入请求不能为空");
        }
        Map<String, Object> input = new LinkedHashMap<>(body);
        if (optionalString(input.get("fileName")) == null) {
            String objectType = optionalString(input.get("objectType"));
            input.put("fileName", (objectType == null ? "crm" : objectType) + "-import.csv");
        }
        if (!input.containsKey("fileSize")) {
            String content = optionalString(input.get("content"));
            input.put("fileSize", content == null ? 0L : (long) content.length());
        }
        return input;
    }

    /**
     * 校验正式执行对象类型必须与预检任务一致，防止拿客户预检任务执行工单导入。
     */
    private void assertObjectTypeMatchesJob(TenantImportJob job, Map<String, Object> input) {
        String objectType = optionalString(input.get("objectType"));
        if (objectType == null) {
            input.put("objectType", job.getObjectType());
            return;
        }
        if (!job.getObjectType().equals(objectType)) {
            throw new IllegalArgumentException("导入对象类型与预检任务不一致");
        }
    }

    /**
     * 根据预检摘要判断是否允许正式执行，表头错误和行级错误都会使任务停在预检失败。
     */
    @SuppressWarnings("unchecked")
    private boolean previewPassed(Map<String, Object> preview) {
        Map<String, Object> summary = preview.get("summary") instanceof Map
                ? (Map<String, Object>) preview.get("summary") : Collections.<String, Object>emptyMap();
        return intValue(summary.get("errorRows"), 0) <= 0
                && copyRows(summary.get("rowErrors")).isEmpty()
                && copyRows(summary.get("headerErrors")).isEmpty();
    }

    /**
     * 从批次对象结果中汇总新建记录标识，后续回滚预览只依赖该受控摘要。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> createdRecords(Map<String, Object> imported) {
        Map<String, Object> summary = imported.get("summary") instanceof Map
                ? (Map<String, Object>) imported.get("summary") : Collections.<String, Object>emptyMap();
        List<Map<String, Object>> records = copyRows(summary.get("createdRecords"));
        if (!records.isEmpty()) {
            return records;
        }
        for (Map<String, Object> objectResult : copyRows(summary.get("objectResults"))) {
            records.addAll(copyRows(objectResult.get("createdRecords")));
        }
        return records;
    }

    /**
     * 复制 Map 列表，避免外部结果对象被二次修改。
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
     * 将导入预检或执行结果序列化，失败时用明确异常阻止不完整状态落库。
     */
    private String toJson(Map<String, Object> data) {
        try {
            return JSON_MAPPER.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("导入结果摘要序列化失败");
        }
    }

    /**
     * 获取任务 Mapper，正式执行必须以持久化任务状态作为安全前置条件。
     */
    private TenantImportJobMapper requireImportJobMapper() {
        TenantImportJobMapper mapper = importJobMapperProvider == null ? null : importJobMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取导入任务服务，状态流转、审计和批次同步都复用任务服务。
     */
    private TenantImportJobService requireImportJobService() {
        TenantImportJobService service = importJobServiceProvider == null ? null : importJobServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入任务服务不可用");
        }
        return service;
    }

    /**
     * 读取必填 Long 值。
     */
    private Long requiredLong(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return Long.valueOf(text);
    }

    /**
     * 读取整数，失败时使用默认值。
     */
    private int intValue(Object value, int defaultValue) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return defaultValue;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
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
     * 构造有序 Map，保持接口和 JSON 摘要字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
