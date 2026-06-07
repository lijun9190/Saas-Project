package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户初始化状态模型，记录默认模板应用结果、错误摘要和重试状态。
 */
@TableName("crm_tenant_initialization_status")
public class TenantInitializationStatus {
    @TableId
    private Long id;
    private Long tenantId;
    private String templateVersion;
    private String status;
    private Integer createdCount;
    private Integer skippedCount;
    private String lastError;
    private String reason;
    private LocalDateTime initializedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantInitializationStatus() {
    }

    /**
     * 创建初始化状态记录，status 只保存 pending、success 或 failed。
     */
    public TenantInitializationStatus(Long id, Long tenantId, String templateVersion, String status,
                                      Integer createdCount, Integer skippedCount, String lastError,
                                      String reason) {
        this.id = id;
        this.tenantId = tenantId;
        this.templateVersion = templateVersion;
        this.status = status;
        this.createdCount = createdCount == null ? 0 : createdCount;
        this.skippedCount = skippedCount == null ? 0 : skippedCount;
        this.lastError = lastError;
        this.reason = reason;
        this.initializedAt = "success".equals(status) ? LocalDateTime.now() : null;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 标记初始化成功并保存本次创建和跳过数量。
     */
    public void markSuccess(String templateVersion, Integer createdCount, Integer skippedCount, String reason) {
        this.templateVersion = templateVersion;
        this.status = "success";
        this.createdCount = createdCount == null ? 0 : createdCount;
        this.skippedCount = skippedCount == null ? 0 : skippedCount;
        this.lastError = null;
        this.reason = reason;
        this.initializedAt = LocalDateTime.now();
        this.updatedAt = this.initializedAt;
    }

    /**
     * 标记初始化失败，保留错误摘要使后续重试能看到失败原因。
     */
    public void markFailed(String templateVersion, String lastError, String reason) {
        this.templateVersion = templateVersion;
        this.status = "failed";
        this.lastError = lastError;
        this.reason = reason;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getTemplateVersion() { return templateVersion; }
    public String getStatus() { return status; }
    public Integer getCreatedCount() { return createdCount == null ? 0 : createdCount; }
    public Integer getSkippedCount() { return skippedCount == null ? 0 : skippedCount; }
    public String getLastError() { return lastError; }
    public String getReason() { return reason; }
    public LocalDateTime getInitializedAt() { return initializedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
