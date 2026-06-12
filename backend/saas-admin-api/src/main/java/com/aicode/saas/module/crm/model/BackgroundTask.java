package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 统一后台任务模型，保存跨实例可认领、可恢复和可审计的任务状态。
 */
@TableName("system_background_task")
public class BackgroundTask {
    @TableId
    private Long id;
    private String taskId;
    private String taskType;
    private Long tenantId;
    private Long actorUserId;
    private String status;
    private Integer progress;
    private String idempotencyKey;
    private String claimNode;
    private LocalDateTime claimedAt;
    private LocalDateTime heartbeatAt;
    private Integer retryCount;
    private Integer maxRetries;
    private String failureSummary;
    private String resultSummary;
    private String resultContent;
    private String filename;
    private LocalDateTime expiresAt;
    private LocalDateTime availableAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime finishedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public BackgroundTask() {
    }

    /**
     * 创建待执行任务，任务标识和幂等键由服务端生成或校验。
     */
    public BackgroundTask(String taskId, String taskType, Long tenantId, Long actorUserId,
                          String idempotencyKey, Integer maxRetries, LocalDateTime expiresAt) {
        this.taskId = taskId;
        this.taskType = taskType;
        this.tenantId = tenantId;
        this.actorUserId = actorUserId;
        this.status = "pending";
        this.progress = 0;
        this.idempotencyKey = idempotencyKey;
        this.retryCount = 0;
        this.maxRetries = maxRetries == null ? 2 : maxRetries;
        this.expiresAt = expiresAt;
        this.availableAt = LocalDateTime.now();
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 将同步完成的任务标记成功并保存安全摘要和受控结果内容。
     */
    public void markSuccess(String resultSummary, String resultContent, String filename) {
        this.status = "success";
        this.progress = 100;
        this.resultSummary = resultSummary;
        this.resultContent = resultContent;
        this.filename = filename;
        this.finishedAt = LocalDateTime.now();
        this.updatedAt = this.finishedAt;
    }

    /**
     * 将任务标记失败，失败摘要必须先由服务层完成脱敏。
     */
    public void markFailed(String failureSummary) {
        this.status = "failed";
        this.failureSummary = failureSummary;
        this.finishedAt = LocalDateTime.now();
        this.updatedAt = this.finishedAt;
    }

    public Long getId() { return id; }
    public String getTaskId() { return taskId; }
    public String getTaskType() { return taskType; }
    public Long getTenantId() { return tenantId; }
    public Long getActorUserId() { return actorUserId; }
    public String getStatus() { return status; }
    public Integer getProgress() { return progress; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getClaimNode() { return claimNode; }
    public LocalDateTime getClaimedAt() { return claimedAt; }
    public LocalDateTime getHeartbeatAt() { return heartbeatAt; }
    public Integer getRetryCount() { return retryCount; }
    public Integer getMaxRetries() { return maxRetries; }
    public String getFailureSummary() { return failureSummary; }
    public String getResultSummary() { return resultSummary; }
    public String getResultContent() { return resultContent; }
    public String getFilename() { return filename; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public LocalDateTime getAvailableAt() { return availableAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public LocalDateTime getFinishedAt() { return finishedAt; }
}
