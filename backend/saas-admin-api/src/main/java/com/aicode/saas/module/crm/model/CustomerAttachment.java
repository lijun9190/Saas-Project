package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户附件元数据模型，保存客户附件的文件信息和外部存储键，不承载真实文件内容。
 */
@TableName("crm_customer_attachment")
public class CustomerAttachment {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private String storageKey;
    private Long uploadedByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户附件元数据时由框架填充字段。
     */
    public CustomerAttachment() {
    }

    /**
     * 创建客户附件元数据，租户、客户和上传人必须来自服务端已校验上下文。
     */
    public CustomerAttachment(Long id, Long tenantId, Long customerId, String fileName,
                              String contentType, Long fileSize, String storageKey,
                              Long uploadedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.fileSize = fileSize == null ? 0L : fileSize;
        this.storageKey = storageKey;
        this.uploadedByUserId = uploadedByUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public Long getFileSize() { return fileSize; }
    public String getStorageKey() { return storageKey; }
    public Long getUploadedByUserId() { return uploadedByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
