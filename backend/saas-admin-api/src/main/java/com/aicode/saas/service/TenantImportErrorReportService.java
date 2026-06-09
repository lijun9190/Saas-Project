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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 租户导入错误报告服务，负责从导入任务摘要中生成脱敏错误 CSV 并创建失败任务重试链路。
 */
@Service
public class TenantImportErrorReportService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final DateTimeFormatter RETRY_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT);

    private final ObjectProvider<TenantImportJobMapper> jobMapperProvider;
    private final ObjectProvider<TenantImportBatchMapper> batchMapperProvider;
    private final ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider;
    private final ObjectProvider<TenantImportAuditService> importAuditServiceProvider;

    /**
     * 注入错误报告依赖，任务和批次 Mapper 用于读取失败摘要并创建重试任务。
     */
    @Autowired
    public TenantImportErrorReportService(ObjectProvider<TenantImportJobMapper> jobMapperProvider,
                                          ObjectProvider<TenantImportBatchMapper> batchMapperProvider,
                                          ObjectProvider<TenantActionPermissionService> actionPermissionServiceProvider,
                                          ObjectProvider<TenantImportAuditService> importAuditServiceProvider) {
        this.jobMapperProvider = jobMapperProvider;
        this.batchMapperProvider = batchMapperProvider;
        this.actionPermissionServiceProvider = actionPermissionServiceProvider;
        this.importAuditServiceProvider = importAuditServiceProvider;
    }

    /**
     * 下载导入错误报告，报告仅包含行号、字段、脱敏错误原因和建议修正方式。
     */
    public Map<String, Object> downloadErrorReport(Long tenantId, Long actorUserId, String roleCode, Long jobId) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(jobId, "导入任务ID不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.error_report.download", jobId);
        TenantImportJob job = loadJob(tenantId, jobId);
        List<ImportErrorRow> errors = errorRows(job);
        if (errors.isEmpty()) {
            throw new IllegalArgumentException("导入错误报告暂无行级错误");
        }
        String content = errorReportCsv(errors);
        requireImportAuditService().recordErrorReportDownload(tenantId, actorUserId, jobId,
                job.getObjectType(), errors.size());
        return row("tenantId", tenantId,
                "jobId", jobId,
                "objectType", job.getObjectType(),
                "filename", job.getObjectType() + "-import-errors-" + jobId + ".csv",
                "content", content,
                "errorCount", errors.size());
    }

    /**
     * 基于失败导入任务创建重试任务和批次，返回源任务与重试任务关联关系。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createRetryJob(Long tenantId, Long actorUserId, String roleCode,
                                              Long sourceJobId, Map<String, Object> body) {
        requirePositive(tenantId, "租户ID不能为空");
        requirePositive(actorUserId, "操作人不能为空");
        requirePositive(sourceJobId, "源导入任务ID不能为空");
        requireAction(tenantId, actorUserId, roleCode, "import.retry", sourceJobId);
        TenantImportJob sourceJob = loadJob(tenantId, sourceJobId);
        ensureRetryable(sourceJob);
        TenantImportStatus.requireTransition(sourceJob.getStatus(), TenantImportJobService.STATUS_RETRY_CREATED);
        String fileName = sanitizeFileName(optionalString(body == null ? null : body.get("fileName")) == null
                ? sourceJob.getFileName() : String.valueOf(body.get("fileName")));
        Long fileSize = nonNegativeLong(body == null ? null : body.get("fileSize"), sourceJob.getFileSize());
        String fileDigest = optionalString(body == null ? null : body.get("fileDigest"));

        TenantImportJob retryJob = new TenantImportJob(null, tenantId, sourceJob.getObjectType(), fileName,
                fileSize, fileDigest, TenantImportJobService.STATUS_PENDING_PREVIEW, null, null, actorUserId);
        requireJobMapper().insert(retryJob);
        String batchNo = retryBatchNo(sourceJobId);
        TenantImportBatch batch = new TenantImportBatch(null, tenantId, retryJob.getId(), batchNo,
                sourceJob.getObjectType(), fileName, fileSize, fileDigest,
                TenantImportJobService.STATUS_PENDING_PREVIEW, actorUserId);
        requireBatchMapper().insert(batch);
        sourceJob.markStatus(TenantImportJobService.STATUS_RETRY_CREATED);
        requireJobMapper().updateById(sourceJob);
        syncSourceBatches(tenantId, sourceJobId, TenantImportJobService.STATUS_RETRY_CREATED);
        requireImportAuditService().recordImportRetry(tenantId, actorUserId, sourceJobId, retryJob.getId(),
                sourceJob.getObjectType());
        return row("tenantId", tenantId,
                "retryOfJobId", sourceJobId,
                "retryJobId", retryJob.getId(),
                "objectType", sourceJob.getObjectType(),
                "fileName", fileName,
                "batchNo", batchNo,
                "status", retryJob.getStatus());
    }

    /**
     * 按当前租户读取导入任务，避免前端伪造任务编号读取其他租户错误报告。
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
     * 同步源任务批次状态，创建重试后源批次不再展示为仍待处理的失败批次。
     */
    private void syncSourceBatches(Long tenantId, Long sourceJobId, String status) {
        List<TenantImportBatch> batches = requireBatchMapper().selectList(new QueryWrapper<TenantImportBatch>()
                .eq("tenant_id", tenantId)
                .eq("job_id", sourceJobId));
        if (batches == null) {
            return;
        }
        for (TenantImportBatch batch : batches) {
            if (batch != null && tenantId.equals(batch.getTenantId()) && sourceJobId.equals(batch.getJobId())) {
                batch.markStatus(status);
                requireBatchMapper().updateById(batch);
            }
        }
    }

    /**
     * 从预检或正式导入摘要中读取行级错误，优先使用预检结果。
     */
    private List<ImportErrorRow> errorRows(TenantImportJob job) {
        List<ImportErrorRow> previewErrors = errorRowsFromJson(job.getPreviewResultJson());
        if (!previewErrors.isEmpty()) {
            return previewErrors;
        }
        return errorRowsFromJson(job.getImportResultJson());
    }

    /**
     * 解析结果 JSON 中的 rowErrors 数组，兼容 summary.rowErrors 和根级 rowErrors 两类结构。
     */
    @SuppressWarnings("unchecked")
    private List<ImportErrorRow> errorRowsFromJson(String json) {
        List<ImportErrorRow> rows = new ArrayList<>();
        String text = optionalString(json);
        if (text == null) {
            return rows;
        }
        try {
            Map<String, Object> root = JSON_MAPPER.readValue(text, new TypeReference<Map<String, Object>>() {});
            Object rowErrors = root.get("rowErrors");
            if (rowErrors == null && root.get("summary") instanceof Map) {
                rowErrors = ((Map<String, Object>) root.get("summary")).get("rowErrors");
            }
            if (!(rowErrors instanceof List)) {
                return rows;
            }
            for (Object item : (List<Object>) rowErrors) {
                if (item instanceof Map) {
                    Map<String, Object> error = (Map<String, Object>) item;
                    rows.add(new ImportErrorRow(intValue(error.get("lineNumber"), 0),
                            safeFieldCode(error.get("fieldCode")),
                            sanitizeReason(error.get("reason"))));
                }
            }
            return rows;
        } catch (Exception ex) {
            throw new IllegalArgumentException("导入结果摘要不是有效 JSON");
        }
    }

    /**
     * 生成错误报告 CSV，字段值统一转义，避免错误原因破坏 CSV 结构。
     */
    private String errorReportCsv(List<ImportErrorRow> errors) {
        StringBuilder content = new StringBuilder("行号,字段,错误原因,建议修正方式\n");
        for (ImportErrorRow error : errors) {
            content.append(csvValue(error.lineNumber <= 0 ? "" : error.lineNumber)).append(',')
                    .append(csvValue(error.fieldCode)).append(',')
                    .append(csvValue(error.reason)).append(',')
                    .append(csvValue(suggestion(error.reason))).append('\n');
        }
        return content.toString();
    }

    /**
     * 根据错误原因生成简洁修正建议，避免报告只给出问题不给出处理方向。
     */
    private String suggestion(String reason) {
        String text = optionalString(reason);
        if (text == null) {
            return "按模板要求修正后重新上传";
        }
        if (text.contains("不能为空")) {
            return "补充必填字段后重新上传";
        }
        if (text.contains("格式")) {
            return "按模板格式修正后重新上传";
        }
        if (text.contains("重复")) {
            return "核对重复数据并选择跳过或合并";
        }
        if (text.contains("无权")) {
            return "联系管理员调整权限或负责人";
        }
        return "按错误原因修正后重新上传";
    }

    /**
     * 校验源任务是否允许创建重试任务，只有预检失败、导入失败和部分成功可重试。
     */
    private void ensureRetryable(TenantImportJob job) {
        String status = optionalString(job.getStatus());
        if (status != null && TenantImportStatus.isRetryable(status)) {
            return;
        }
        throw new IllegalStateException("当前导入任务状态不可重试");
    }

    /**
     * 调用动作权限服务，错误报告下载和重试都必须在后端校验导入管理权限。
     */
    private void requireAction(Long tenantId, Long actorUserId, String roleCode, String actionCode, Long jobId) {
        TenantActionPermissionService service = requireActionPermissionService();
        service.requireAction(tenantId, actorUserId, roleCode, actionCode, "import_job", jobId);
    }

    /**
     * 清理错误原因中的本地路径、存储键、堆栈词和常见凭证片段。
     */
    private String sanitizeReason(Object value) {
        String text = optionalString(value);
        if (text == null) {
            return "导入校验失败";
        }
        String sanitized = text
                .replaceAll("[A-Za-z]:\\\\[^\\s，。；,]+", "[已脱敏]")
                .replaceAll("(?i)storageKey\\s*[:=]\\s*[^\\s，。；,]+", "[已脱敏]")
                .replaceAll("tenant/\\d+/[^\\s，。；,]+", "[已脱敏]")
                .replaceAll("(?i)(token|password|apiKey|api_key|secret)\\s*[:=]\\s*[^\\s，。；,]+", "$1=[已脱敏]")
                .replaceAll("(?i)sk-[a-z0-9]{8,}", "[已脱敏]")
                .replaceAll("(?i)(Exception|StackTrace)", "")
                .trim();
        if (sanitized.isEmpty()) {
            return "导入校验失败";
        }
        return sanitized.length() > 500 ? sanitized.substring(0, 500) : sanitized;
    }

    /**
     * 清理字段编码，报告中不回显未知隐藏字段原文的超长内容。
     */
    private String safeFieldCode(Object value) {
        String fieldCode = optionalString(value);
        if (fieldCode == null) {
            return "";
        }
        return fieldCode.length() > 64 ? fieldCode.substring(0, 64) : fieldCode;
    }

    /**
     * 清理文件名中的客户端路径，只保留文件本名用于重试任务摘要。
     */
    private String sanitizeFileName(String fileName) {
        String text = requiredString(fileName, "导入文件名不能为空").replace('\u0000', ' ');
        int slashIndex = Math.max(text.lastIndexOf('/'), text.lastIndexOf('\\'));
        if (slashIndex >= 0 && slashIndex + 1 < text.length()) {
            text = text.substring(slashIndex + 1);
        }
        text = text.replace("..", "").trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("导入文件名不能为空");
        }
        return text.length() > 255 ? text.substring(text.length() - 255) : text;
    }

    /**
     * 生成重试批次编号，显式带上源任务编号便于运营人员追踪。
     */
    private String retryBatchNo(Long sourceJobId) {
        long suffix = Math.abs(System.nanoTime() % 1000000L);
        return "RETRY-" + sourceJobId + "-" + LocalDateTime.now().format(RETRY_TIME_FORMATTER)
                + "-" + String.format(Locale.ROOT, "%06d", suffix);
    }

    /**
     * 转义 CSV 字段，处理逗号、引号和换行。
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
     * 读取可选字符串，空白值按 null 处理。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取必填字符串，统一返回中文业务错误。
     */
    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取非负文件大小，重试上传未传时沿用源任务文件大小。
     */
    private Long nonNegativeLong(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue == null ? 0L : defaultValue;
        }
        Long number = value instanceof Number ? ((Number) value).longValue() : Long.parseLong(String.valueOf(value));
        if (number < 0) {
            throw new IllegalArgumentException("导入文件大小不能为负数");
        }
        return number;
    }

    /**
     * 读取整数值，无法读取时使用默认值。
     */
    private int intValue(Object value, int defaultValue) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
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
     * 获取动作权限服务。
     */
    private TenantActionPermissionService requireActionPermissionService() {
        TenantActionPermissionService service = actionPermissionServiceProvider == null
                ? null : actionPermissionServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入权限组件不可用");
        }
        return service;
    }

    /**
     * 获取导入审计服务。
     */
    private TenantImportAuditService requireImportAuditService() {
        TenantImportAuditService service = importAuditServiceProvider == null
                ? null : importAuditServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入审计组件不可用");
        }
        return service;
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
     * 导入错误报告行，保存脱敏后的错误信息。
     */
    private static class ImportErrorRow {
        private final int lineNumber;
        private final String fieldCode;
        private final String reason;

        /**
         * 创建错误报告行。
         */
        private ImportErrorRow(int lineNumber, String fieldCode, String reason) {
            this.lineNumber = lineNumber;
            this.fieldCode = fieldCode;
            this.reason = reason;
        }
    }
}
