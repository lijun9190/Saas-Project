package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 通用附件元数据模型，统一承载客户、合同、工单和拜访资料的文件索引。
 */
@TableName("crm_attachment")
public class Attachment {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private Long objectId;
    private Long customerId;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private String storageKey;
    private Long uploadedByUserId;
    private Boolean deleted;
    private LocalDateTime deletedAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public Attachment() {
    }

    /**
     * 创建附件元数据，真实文件内容只保存在存储 provider 中，数据库保存相对 storageKey。
     */
    public Attachment(Long id, Long tenantId, String objectType, Long objectId, Long customerId,
                      String fileName, String contentType, Long fileSize, String storageKey,
                      Long uploadedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.customerId = customerId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.fileSize = fileSize == null ? 0L : fileSize;
        this.storageKey = storageKey;
        this.uploadedByUserId = uploadedByUserId;
        this.deleted = false;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 测试中模拟数据库自增主键回填，生产路径由 MyBatis-Plus 负责填充。
     */
    public void assignIdForTest(Long id) {
        this.id = id;
    }

    /**
     * 测试中模拟软删除状态，生产路径由服务层更新 deleted 和 deleted_at 字段。
     */
    public void markDeletedForTest(LocalDateTime deletedAt) {
        this.deleted = true;
        this.deletedAt = deletedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getCustomerId() { return customerId; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public Long getFileSize() { return fileSize; }
    public String getStorageKey() { return storageKey; }
    public Long getUploadedByUserId() { return uploadedByUserId; }
    public Boolean getDeleted() { return deleted; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
