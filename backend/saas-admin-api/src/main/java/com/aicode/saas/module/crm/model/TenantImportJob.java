package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户导入任务模型，记录一次受控文件导入从上传、预检到正式导入的可审计状态。
 */
@TableName("crm_import_job")
public class TenantImportJob {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String fileName;
    private Long fileSize;
    private String fileDigest;
    private String status;
    private String previewResultJson;
    private String importResultJson;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantImportJob() {
    }

    /**
     * 创建导入任务，文件名必须由服务层清理本地路径后再写入模型。
     */
    public TenantImportJob(Long id, Long tenantId, String objectType, String fileName, Long fileSize,
                           String fileDigest, String status, String previewResultJson,
                           String importResultJson, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.fileName = fileName;
        this.fileSize = fileSize == null ? 0L : fileSize;
        this.fileDigest = fileDigest;
        this.status = status;
        this.previewResultJson = previewResultJson;
        this.importResultJson = importResultJson;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 记录预检结果状态，预检阶段只保存摘要 JSON，不写入 CRM 业务表。
     */
    public void markPreviewResult(String status, String previewResultJson) {
        this.status = status;
        this.previewResultJson = previewResultJson;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 记录正式导入结果状态，导入明细后续按批次继续扩展行级结果。
     */
    public void markImportResult(String status, String importResultJson) {
        this.status = status;
        this.importResultJson = importResultJson;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 仅更新任务状态，不覆盖既有预检或导入摘要，适用于重试创建和回滚预览等派生状态。
     */
    public void markStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getFileName() { return fileName; }
    public Long getFileSize() { return fileSize; }
    public String getFileDigest() { return fileDigest; }
    public String getStatus() { return status; }
    public String getPreviewResultJson() { return previewResultJson; }
    public String getImportResultJson() { return importResultJson; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
