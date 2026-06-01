package com.aicode.saas.module.integration.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * API 调用日志模型，记录开放接口路径、状态、耗时和脱敏错误。
 */
@TableName("integration_api_usage_log")
public class ApiUsageLog {
    @TableId
    private Long id;
    private Long tenantId;
    private Long apiKeyId;
    private String requestPath;
    private Integer statusCode;
    private Long durationMs;
    private String errorMessage;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApiUsageLog() {
    }

    /**
     * 创建 API 调用日志，错误信息应由服务层先脱敏。
     */
    public ApiUsageLog(Long id, Long tenantId, Long apiKeyId, String requestPath,
                       Integer statusCode, Long durationMs, String errorMessage) {
        this.id = id;
        this.tenantId = tenantId;
        this.apiKeyId = apiKeyId;
        this.requestPath = requestPath;
        this.statusCode = statusCode;
        this.durationMs = durationMs;
        this.errorMessage = errorMessage;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getApiKeyId() { return apiKeyId; }
    public String getRequestPath() { return requestPath; }
    public Integer getStatusCode() { return statusCode; }
    public Long getDurationMs() { return durationMs; }
    public String getErrorMessage() { return errorMessage; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
