package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户导入批次模型，作为预检、执行、错误报告和后续回滚的统一边界。
 */
@TableName("crm_import_batch")
public class TenantImportBatch {
    @TableId
    private Long id;
    private Long tenantId;
    private Long jobId;
    private String batchNo;
    private String objectType;
    private String fileName;
    private Long fileSize;
    private String fileDigest;
    private String status;
    private Integer totalCount;
    private Integer successCount;
    private Integer failedCount;
    private Integer skippedCount;
    private String previewResultJson;
    private String importResultJson;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantImportBatch() {
    }

    /**
     * 创建导入批次，初始计数为 0，后续预检和正式导入阶段逐步回填统计结果。
     */
    public TenantImportBatch(Long id, Long tenantId, Long jobId, String batchNo, String objectType,
                             String fileName, Long fileSize, String fileDigest, String status,
                             Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.jobId = jobId;
        this.batchNo = batchNo;
        this.objectType = objectType;
        this.fileName = fileName;
        this.fileSize = fileSize == null ? 0L : fileSize;
        this.fileDigest = fileDigest;
        this.status = status;
        this.totalCount = 0;
        this.successCount = 0;
        this.failedCount = 0;
        this.skippedCount = 0;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 同步预检阶段状态和摘要，保证批次列表和任务详情状态一致。
     */
    public void markPreviewResult(String status, String previewResultJson) {
        this.status = status;
        this.previewResultJson = previewResultJson;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 同步正式导入阶段状态和摘要，供后续错误报告与回滚按批次定位。
     */
    public void markImportResult(String status, String importResultJson) {
        this.status = status;
        this.importResultJson = importResultJson;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 仅更新批次状态，不覆盖导入结果摘要，适用于重试创建和回滚预览状态同步。
     */
    public void markStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 同步批次统计计数，空值表示保持原计数，负数按 0 兜底避免异常摘要污染统计。
     */
    public void markCounts(Integer totalCount, Integer successCount, Integer failedCount, Integer skippedCount) {
        if (totalCount != null) {
            this.totalCount = Math.max(0, totalCount);
        }
        if (successCount != null) {
            this.successCount = Math.max(0, successCount);
        }
        if (failedCount != null) {
            this.failedCount = Math.max(0, failedCount);
        }
        if (skippedCount != null) {
            this.skippedCount = Math.max(0, skippedCount);
        }
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getJobId() { return jobId; }
    public String getBatchNo() { return batchNo; }
    public String getObjectType() { return objectType; }
    public String getFileName() { return fileName; }
    public Long getFileSize() { return fileSize; }
    public String getFileDigest() { return fileDigest; }
    public String getStatus() { return status; }
    public Integer getTotalCount() { return totalCount; }
    public Integer getSuccessCount() { return successCount; }
    public Integer getFailedCount() { return failedCount; }
    public Integer getSkippedCount() { return skippedCount; }
    public String getPreviewResultJson() { return previewResultJson; }
    public String getImportResultJson() { return importResultJson; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
