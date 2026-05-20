package com.aicode.saas.service;

import java.time.LocalDateTime;

/**
 * 订阅到期降级任务最近一次运行快照，用于内测排查调度是否执行、是否失败以及处理规模。
 */
public class SubscriptionExpiryJobRun {
    private final String status;
    private final LocalDateTime startedAt;
    private final LocalDateTime finishedAt;
    private final int candidateCount;
    private final int processedCount;
    private final int downgradedCount;
    private final int repairedCount;
    private final int skippedCount;
    private final String errorType;
    private final String errorSummary;

    /**
     * 创建不可变运行快照，错误信息只保存脱敏摘要，不保存完整异常堆栈或敏感连接信息。
     */
    public SubscriptionExpiryJobRun(String status,
                                    LocalDateTime startedAt,
                                    LocalDateTime finishedAt,
                                    int candidateCount,
                                    int processedCount,
                                    int downgradedCount,
                                    int repairedCount,
                                    int skippedCount,
                                    String errorType,
                                    String errorSummary) {
        this.status = status;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.candidateCount = candidateCount;
        this.processedCount = processedCount;
        this.downgradedCount = downgradedCount;
        this.repairedCount = repairedCount;
        this.skippedCount = skippedCount;
        this.errorType = errorType;
        this.errorSummary = errorSummary;
    }

    public String getStatus() { return status; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getFinishedAt() { return finishedAt; }
    public int getCandidateCount() { return candidateCount; }
    public int getProcessedCount() { return processedCount; }
    public int getDowngradedCount() { return downgradedCount; }
    public int getRepairedCount() { return repairedCount; }
    public int getSkippedCount() { return skippedCount; }
    public String getErrorType() { return errorType; }
    public String getErrorSummary() { return errorSummary; }
}
