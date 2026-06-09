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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 租户导入任务服务，负责导入文件元数据、批次状态和结果摘要的安全落库。
 */
@Service
public class TenantImportJobService {
    public static final String STATUS_PENDING_PREVIEW = TenantImportStatus.PENDING_PREVIEW.code();
    public static final String STATUS_PREVIEW_FAILED = TenantImportStatus.PREVIEW_FAILED.code();
    public static final String STATUS_PREVIEW_PASSED = TenantImportStatus.PREVIEW_PASSED.code();
    public static final String STATUS_IMPORTING = TenantImportStatus.IMPORTING.code();
    public static final String STATUS_IMPORT_SUCCESS = TenantImportStatus.IMPORT_SUCCESS.code();
    public static final String STATUS_PARTIAL_SUCCESS = TenantImportStatus.PARTIAL_SUCCESS.code();
    public static final String STATUS_IMPORT_FAILED = TenantImportStatus.IMPORT_FAILED.code();
    public static final String STATUS_RETRY_CREATED = TenantImportStatus.RETRY_CREATED.code();
    public static final String STATUS_ROLLBACK_PREVIEW = TenantImportStatus.ROLLBACK_PREVIEW.code();
    public static final String STATUS_NON_ROLLBACKABLE = TenantImportStatus.NON_ROLLBACKABLE.code();
    public static final String STATUS_ROLLED_BACK = TenantImportStatus.ROLLED_BACK.code();

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final Set<String> SUPPORTED_OBJECT_TYPES = new LinkedHashSet<>(Arrays.asList(
            "customer", "contact", "lead", "opportunity", "contract", "ticket", "visit", "follow_record"));
    private static final Set<String> PREVIEW_STATUSES = TenantImportStatus.codes(
            TenantImportStatus.PREVIEW_FAILED, TenantImportStatus.PREVIEW_PASSED);
    private static final Set<String> IMPORT_STATUSES = TenantImportStatus.codes(
            TenantImportStatus.IMPORTING, TenantImportStatus.IMPORT_SUCCESS,
            TenantImportStatus.PARTIAL_SUCCESS, TenantImportStatus.IMPORT_FAILED,
            TenantImportStatus.ROLLED_BACK);
    private static final DateTimeFormatter BATCH_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT);

    private final ObjectProvider<TenantImportJobMapper> jobMapperProvider;
    private final ObjectProvider<TenantImportBatchMapper> batchMapperProvider;
    private final ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider;
    private ObjectProvider<TenantImportAuditService> importAuditServiceProvider;
    private ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider;

    /**
     * 注入导入任务、批次和动作权限依赖，服务层负责最终租户边界和权限校验。
     */
    @Autowired
    public TenantImportJobService(ObjectProvider<TenantImportJobMapper> jobMapperProvider,
                                  ObjectProvider<TenantImportBatchMapper> batchMapperProvider,
                                  ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider) {
        this.jobMapperProvider = jobMapperProvider;
        this.batchMapperProvider = batchMapperProvider;
        this.actionPermissionServiceProvider = actionPermissionServiceProvider;
    }

    /**
     * 注入导入审计服务，上传、预检和正式导入主流程都需要可追溯记录。
     */
    @Autowired(required = false)
    public void setImportAuditService(ObjectProvider<TenantImportAuditService> importAuditServiceProvider) {
        this.importAuditServiceProvider = importAuditServiceProvider;
    }

    /**
     * 注入正式商用限额守卫，导入上传入口需要按月导入批次数执行结构化拦截。
     */
    @Autowired(required = false)
    public void setCommercialLimitGuardServiceProvider(ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider) {
        this.commercialLimitGuardServiceProvider = commercialLimitGuardServiceProvider;
    }

    /**
     * 创建导入任务和首个批次，上传阶段只记录脱敏后的文件摘要，不返回 storageKey 或本地路径。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createJob(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.upload", "import_job", null);
        assertCommercialImportBatchQuotaAvailable(tenantId);
        String objectType = normalizeObjectType(body == null ? null : body.get("objectType"));
        String fileName = sanitizeFileName(requiredString(body == null ? null : body.get("fileName"), "导入文件名不能为空"));
        Long fileSize = nonNegativeLong(body == null ? null : body.get("fileSize"), "导入文件大小不能为负数");
        String fileDigest = optionalString(body == null ? null : body.get("fileDigest"));
        String batchNo = nextBatchNo(tenantId);

        TenantImportJob job = new TenantImportJob(null, tenantId, objectType, fileName, fileSize, fileDigest,
                STATUS_PENDING_PREVIEW, null, null, actorUserId);
        requireJobMapper().insert(job);
        TenantImportBatch batch = new TenantImportBatch(null, tenantId, job.getId(), batchNo, objectType,
                fileName, fileSize, fileDigest, STATUS_PENDING_PREVIEW, actorUserId);
        requireBatchMapper().insert(batch);
        recordImportUpload(tenantId, actorUserId, job.getId(), objectType, fileName);
        Map<String, Object> row = jobRow(job);
        row.put("batchNo", batchNo);
        return row;
    }

    /**
     * 查询当前租户指定对象类型的导入任务，返回前再次过滤租户避免 Mapper 异常数据越界展示。
     */
    public List<Map<String, Object>> jobs(Long tenantId, String objectType) {
        requirePositive(tenantId, "租户ID不能为空");
        String normalizedType = normalizeObjectType(objectType);
        List<TenantImportJob> jobs = requireJobMapper().selectList(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId)
                .eq("object_type", normalizedType)
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (jobs == null) {
            return rows;
        }
        for (TenantImportJob job : jobs) {
            if (job != null && tenantId.equals(job.getTenantId()) && normalizedType.equals(job.getObjectType())) {
                rows.add(jobRow(job));
            }
        }
        return rows;
    }

    /**
     * 标记预检结果，预检只更新任务和批次摘要，不允许写入客户、线索等业务表。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> markPreviewResult(Long tenantId, Long actorUserId, String roleCode,
                                                 Long jobId, String status, String previewResultJson) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.preview", "import_job", jobId);
        String normalizedStatus = normalizeStatus(status, PREVIEW_STATUSES, "预检状态不受支持");
        TenantImportJob job = loadJob(tenantId, jobId);
        TenantImportStatus.requireTransition(job.getStatus(), normalizedStatus);
        job.markPreviewResult(normalizedStatus, previewResultJson);
        requireJobMapper().updateById(job);
        syncBatchPreviewResult(tenantId, jobId, normalizedStatus, previewResultJson);
        recordImportPreview(tenantId, actorUserId, jobId, job.getObjectType(), normalizedStatus);
        return jobRow(job);
    }

    /**
     * 标记正式导入结果，状态必须来自受控枚举，供后续错误报告和回滚服务复用。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> markImportResult(Long tenantId, Long actorUserId, String roleCode,
                                                Long jobId, String status, String importResultJson) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.execute", "import_job", jobId);
        String normalizedStatus = normalizeStatus(status, IMPORT_STATUSES, "导入状态不受支持");
        TenantImportJob job = loadJob(tenantId, jobId);
        TenantImportStatus.requireTransition(job.getStatus(), normalizedStatus);
        job.markImportResult(normalizedStatus, importResultJson);
        requireJobMapper().updateById(job);
        syncBatchImportResult(tenantId, jobId, normalizedStatus, importResultJson);
        recordImportExecute(tenantId, actorUserId, jobId, job.getObjectType(), normalizedStatus);
        return jobRow(job);
    }

    /**
     * 写入导入上传审计，测试或轻量环境未注入审计服务时保持主流程可运行。
     */
    private void recordImportUpload(Long tenantId, Long actorUserId, Long jobId,
                                    String objectType, String fileName) {
        TenantImportAuditService service = importAuditService();
        if (service != null) {
            service.recordImportUpload(tenantId, actorUserId, jobId, objectType, fileName);
        }
    }

    /**
     * 写入导入预检审计。
     */
    private void recordImportPreview(Long tenantId, Long actorUserId, Long jobId,
                                     String objectType, String status) {
        TenantImportAuditService service = importAuditService();
        if (service != null) {
            service.recordImportPreview(tenantId, actorUserId, jobId, objectType, status);
        }
    }

    /**
     * 写入正式导入审计。
     */
    private void recordImportExecute(Long tenantId, Long actorUserId, Long jobId,
                                     String objectType, String status) {
        TenantImportAuditService service = importAuditService();
        if (service != null) {
            service.recordImportExecute(tenantId, actorUserId, jobId, objectType, status);
        }
    }

    /**
     * 获取可选导入审计服务。
     */
    private TenantImportAuditService importAuditService() {
        return importAuditServiceProvider == null ? null : importAuditServiceProvider.getIfAvailable();
    }

    /**
     * 按租户和任务 ID 读取任务，并对返回模型再做租户校验防止测试桩或异常数据越界。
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
     * 同步当前任务下批次的预检状态，批次 Mapper 不可用时由 require 方法抛出明确错误。
     */
    private void syncBatchPreviewResult(Long tenantId, Long jobId, String status, String previewResultJson) {
        List<TenantImportBatch> batches = requireBatchMapper().selectList(new QueryWrapper<TenantImportBatch>()
                .eq("tenant_id", tenantId)
                .eq("job_id", jobId));
        if (batches == null) {
            return;
        }
        ImportCounts counts = resultCounts(previewResultJson);
        for (TenantImportBatch batch : batches) {
            if (batch != null && tenantId.equals(batch.getTenantId()) && jobId.equals(batch.getJobId())) {
                batch.markPreviewResult(status, previewResultJson);
                applyCounts(batch, counts);
                requireBatchMapper().updateById(batch);
            }
        }
    }

    /**
     * 同步当前任务下批次的正式导入状态，后续回滚可直接按批次状态判断。
     */
    private void syncBatchImportResult(Long tenantId, Long jobId, String status, String importResultJson) {
        List<TenantImportBatch> batches = requireBatchMapper().selectList(new QueryWrapper<TenantImportBatch>()
                .eq("tenant_id", tenantId)
                .eq("job_id", jobId));
        if (batches == null) {
            return;
        }
        ImportCounts counts = resultCounts(importResultJson);
        for (TenantImportBatch batch : batches) {
            if (batch != null && tenantId.equals(batch.getTenantId()) && jobId.equals(batch.getJobId())) {
                batch.markImportResult(status, importResultJson);
                applyCounts(batch, counts);
                requireBatchMapper().updateById(batch);
            }
        }
    }

    /**
     * 将解析出的统计计数同步到批次，结果摘要缺少计数时不覆盖既有值。
     */
    private void applyCounts(TenantImportBatch batch, ImportCounts counts) {
        if (batch != null && counts != null && !counts.isEmpty()) {
            batch.markCounts(counts.totalCount, counts.successCount, counts.failedCount, counts.skippedCount);
        }
    }

    /**
     * 从预检或导入结果 JSON 中解析统计计数，兼容根级和 summary 两种摘要结构。
     */
    @SuppressWarnings("unchecked")
    private ImportCounts resultCounts(String resultJson) {
        if (resultJson == null || resultJson.trim().isEmpty()) {
            return null;
        }
        try {
            Map<String, Object> root = JSON_MAPPER.readValue(resultJson, new TypeReference<Map<String, Object>>() {});
            Map<String, Object> summary = root.get("summary") instanceof Map
                    ? (Map<String, Object>) root.get("summary") : root;
            return new ImportCounts(
                    firstInt(summary, "totalCount", "totalRows", "total"),
                    firstInt(summary, "successCount", "successRows", "validRows", "success"),
                    firstInt(summary, "failedCount", "failedRows", "errorRows", "failed"),
                    firstInt(summary, "skippedCount", "skippedRows", "skipped")
            );
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 按候选字段顺序读取第一个整数计数，无法解析时返回 null 保持原值。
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
     * 调用统一动作权限服务，导入上传、预检和执行都不能依赖前端按钮隐藏。
     */
    private void requireAction(Long tenantId, Long actorUserId, String roleCode,
                               String actionCode, String objectType, Long objectId) {
        TenantActionPermissionService service = actionPermissionServiceProvider == null
                ? null : actionPermissionServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入权限组件不可用");
        }
        service.requireAction(tenantId, actorUserId, roleCode, actionCode, objectType, objectId);
    }

    /**
     * 校验月导入批次数，导入任务和批次创建前必须先确认套餐用量仍可用。
     */
    private void assertCommercialImportBatchQuotaAvailable(Long tenantId) {
        CommercialLimitGuardService limitGuardService = commercialLimitGuardServiceProvider == null
                ? null : commercialLimitGuardServiceProvider.getIfAvailable();
        if (limitGuardService != null) {
            limitGuardService.assertQuotaAvailable(tenantId, "import.batch.create", 1L);
        }
    }

    /**
     * 将导入任务转换为前端可见行，刻意不暴露 storageKey、本地路径或后端配置字段。
     */
    private Map<String, Object> jobRow(TenantImportJob job) {
        return row("id", job.getId(), "tenantId", job.getTenantId(), "objectType", job.getObjectType(),
                "fileName", job.getFileName(), "fileSize", job.getFileSize(), "fileDigest", job.getFileDigest(),
                "status", job.getStatus(), "statusLabel", TenantImportStatus.fromCode(job.getStatus()).label(),
                "previewResultJson", job.getPreviewResultJson(),
                "importResultJson", job.getImportResultJson(), "createdByUserId", job.getCreatedByUserId(),
                "createdAt", job.getCreatedAt(), "updatedAt", job.getUpdatedAt());
    }

    /**
     * 规范化导入对象类型，只允许 procedure.md 中定义的第一版受控 CRM 对象。
     */
    private String normalizeObjectType(Object value) {
        String objectType = requiredString(value, "导入对象类型不能为空").toLowerCase(Locale.ROOT);
        if ("follow".equals(objectType)) {
            objectType = "follow_record";
        }
        if (!SUPPORTED_OBJECT_TYPES.contains(objectType)) {
            throw new IllegalArgumentException("导入对象类型无效");
        }
        return objectType;
    }

    /**
     * 规范化状态并限制在当前阶段允许的状态集合内。
     */
    private String normalizeStatus(String status, Set<String> allowedStatuses, String message) {
        return TenantImportStatus.normalize(status, allowedStatuses, message);
    }

    /**
     * 清理上传文件名中的客户端本地路径，避免绝对路径进入接口返回或数据库摘要。
     */
    private String sanitizeFileName(String fileName) {
        String normalized = fileName.trim().replace('\u0000', ' ');
        int slashIndex = Math.max(normalized.lastIndexOf('/'), normalized.lastIndexOf('\\'));
        if (slashIndex >= 0 && slashIndex + 1 < normalized.length()) {
            normalized = normalized.substring(slashIndex + 1);
        }
        normalized = normalized.replace("..", "").trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("导入文件名不能为空");
        }
        return normalized.length() > 255 ? normalized.substring(normalized.length() - 255) : normalized;
    }

    /**
     * 生成租户内批次编号，编号不包含文件路径或存储键，仅用于审计和后续回滚定位。
     */
    private String nextBatchNo(Long tenantId) {
        long suffix = Math.abs(System.nanoTime() % 1000000L);
        return "IMP-" + tenantId + "-" + LocalDateTime.now().format(BATCH_TIME_FORMATTER)
                + "-" + String.format(Locale.ROOT, "%06d", suffix);
    }

    /**
     * 读取必填字符串并去掉首尾空白，避免空字段进入导入元数据。
     */
    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选字符串，空白值按 null 处理。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.length() > 128 ? text.substring(0, 128) : text;
    }

    /**
     * 读取非负 Long 值，文件大小缺失时按 0 记录但不允许负数。
     */
    private Long nonNegativeLong(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        Long number = value instanceof Number ? ((Number) value).longValue() : Long.parseLong(String.valueOf(value));
        if (number < 0) {
            throw new IllegalArgumentException(message);
        }
        return number;
    }

    /**
     * 校验正整数参数，租户、操作者和任务编号都是服务端安全边界。
     */
    private void requirePositive(Long value, String message) {
        if (value == null || value <= 0L) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 获取任务 Mapper，导入任务必须真实持久化才能支撑后续预检和回滚。
     */
    private TenantImportJobMapper requireJobMapper() {
        TenantImportJobMapper mapper = jobMapperProvider == null ? null : jobMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取批次 Mapper，导入批次必须真实持久化才能支撑错误报告和回滚。
     */
    private TenantImportBatchMapper requireBatchMapper() {
        TenantImportBatchMapper mapper = batchMapperProvider == null ? null : batchMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入批次组件不可用");
        }
        return mapper;
    }

    /**
     * 构造接口返回 Map，保持服务输出字段稳定且便于前端复用。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 导入结果统计计数，字段为空表示摘要中未提供该类计数。
     */
    private static class ImportCounts {
        private final Integer totalCount;
        private final Integer successCount;
        private final Integer failedCount;
        private final Integer skippedCount;

        /**
         * 创建导入计数摘要，服务层会按非空值同步到批次。
         */
        private ImportCounts(Integer totalCount, Integer successCount, Integer failedCount, Integer skippedCount) {
            this.totalCount = totalCount;
            this.successCount = successCount;
            this.failedCount = failedCount;
            this.skippedCount = skippedCount;
        }

        /**
         * 判断摘要是否没有任何可同步计数。
         */
        private boolean isEmpty() {
            return totalCount == null && successCount == null && failedCount == null && skippedCount == null;
        }
    }
}
