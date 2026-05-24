package com.aicode.saas.service;

import java.time.LocalDateTime;

/**
 * 生产健康告警记录，保存平台排障所需的非敏感状态，不保存数据库连接串、SQL、密码或 Token。
 */
public class ProductionHealthAlertRecord {
    private final Long id;
    private final String source;
    private final String status;
    private final String severity;
    private final String errorSummary;
    private final LocalDateTime occurredAt;

    /**
     * 创建不可变告警记录，调用方必须传入已脱敏的错误摘要。
     */
    public ProductionHealthAlertRecord(Long id,
                                       String source,
                                       String status,
                                       String severity,
                                       String errorSummary,
                                       LocalDateTime occurredAt) {
        this.id = id;
        this.source = source;
        this.status = status;
        this.severity = severity;
        this.errorSummary = errorSummary;
        this.occurredAt = occurredAt;
    }

    public Long getId() { return id; }
    public String getSource() { return source; }
    public String getStatus() { return status; }
    public String getSeverity() { return severity; }
    public String getErrorSummary() { return errorSummary; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
}
