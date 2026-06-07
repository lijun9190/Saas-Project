package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 平台异常事件模型，按租户、模块、事件类型和脱敏摘要指纹聚合重复失败事件。
 */
@TableName("platform_ops_event")
public class PlatformOpsEvent {
    private static final List<String> SUPPORTED_STATUSES = Arrays.asList("pending", "processing", "resolved", "ignored");
    private static final List<String> SUPPORTED_SEVERITIES = Arrays.asList("info", "warning", "critical");

    @TableId
    private Long id;
    private Long tenantId;
    private String module;
    private String eventType;
    private String severity;
    private String status;
    private String summary;
    private String summaryFingerprint;
    private LocalDateTime firstOccurredAt;
    private LocalDateTime lastOccurredAt;
    private Integer occurrenceCount;
    private Long handledByUserId;
    private LocalDateTime handledAt;
    private String handlingRemark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询平台异常事件时由框架填充字段。
     */
    public PlatformOpsEvent() {
    }

    /**
     * 创建平台异常事件聚合记录，服务端已完成摘要脱敏和指纹计算。
     */
    public PlatformOpsEvent(Long id, Long tenantId, String module, String eventType, String severity, String status,
                            String summary, String summaryFingerprint, LocalDateTime firstOccurredAt,
                            LocalDateTime lastOccurredAt, Integer occurrenceCount) {
        this.id = id;
        this.tenantId = tenantId;
        this.module = module;
        this.eventType = eventType;
        this.severity = normalizeSeverity(severity);
        this.status = normalizeStatus(status == null ? "pending" : status);
        this.summary = summary;
        this.summaryFingerprint = summaryFingerprint;
        this.firstOccurredAt = firstOccurredAt;
        this.lastOccurredAt = lastOccurredAt;
        this.occurrenceCount = occurrenceCount == null || occurrenceCount < 1 ? 1 : occurrenceCount;
        this.createdAt = firstOccurredAt;
        this.updatedAt = lastOccurredAt;
    }

    /**
     * 合并同一摘要指纹的重复事件，只推进最近发生时间、严重级别、摘要和次数。
     */
    public void mergeOccurrence(String severity, String summary, LocalDateTime occurredAt) {
        LocalDateTime eventTime = occurredAt == null ? LocalDateTime.now() : occurredAt;
        this.severity = normalizeSeverity(severity);
        this.summary = summary;
        this.lastOccurredAt = eventTime;
        this.occurrenceCount = this.occurrenceCount == null || this.occurrenceCount < 1 ? 1 : this.occurrenceCount + 1;
        this.updatedAt = eventTime;
    }

    /**
     * 标记异常事件处理状态，后续处置流程只能写入受控状态值。
     */
    public void markStatus(String status, LocalDateTime updatedAt) {
        this.status = normalizeStatus(status);
        this.updatedAt = updatedAt == null ? LocalDateTime.now() : updatedAt;
    }

    /**
     * 记录平台运营对异常事件的处置状态、处理人和脱敏备注。
     */
    public void handle(String status, Long handledByUserId, String handlingRemark, LocalDateTime handledAt) {
        LocalDateTime eventTime = handledAt == null ? LocalDateTime.now() : handledAt;
        markStatus(status, eventTime);
        this.handledByUserId = handledByUserId;
        this.handledAt = eventTime;
        this.handlingRemark = handlingRemark;
    }

    /**
     * 判断状态是否属于平台异常事件受控枚举。
     */
    public static boolean isSupportedStatus(String status) {
        return SUPPORTED_STATUSES.contains(status);
    }

    /**
     * 标准化异常事件严重级别，空值默认写入关注级别。
     */
    public static String normalizeSeverity(String severity) {
        String value = severity == null ? "warning" : severity.trim();
        if (value.isEmpty()) {
            return "warning";
        }
        if (!SUPPORTED_SEVERITIES.contains(value)) {
            throw new IllegalArgumentException("异常事件严重级别不支持");
        }
        return value;
    }

    /**
     * 标准化异常事件处理状态，避免任意状态值污染平台处置队列。
     */
    private static String normalizeStatus(String status) {
        String value = status == null ? "" : status.trim();
        if (!isSupportedStatus(value)) {
            throw new IllegalArgumentException("异常事件状态不支持");
        }
        return value;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getModule() { return module; }
    public String getEventType() { return eventType; }
    public String getSeverity() { return severity; }
    public String getStatus() { return status; }
    public String getSummary() { return summary; }
    public String getSummaryFingerprint() { return summaryFingerprint; }
    public LocalDateTime getFirstOccurredAt() { return firstOccurredAt; }
    public LocalDateTime getLastOccurredAt() { return lastOccurredAt; }
    public Integer getOccurrenceCount() { return occurrenceCount; }
    public Long getHandledByUserId() { return handledByUserId; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public String getHandlingRemark() { return handlingRemark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
