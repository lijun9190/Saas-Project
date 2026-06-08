package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点客户反馈模型，记录平台运营或租户管理员提交的试点反馈基础字段。
 */
@TableName("platform_pilot_feedback")
public class PilotFeedback {
    @TableId
    private Long id;
    private Long tenantId;
    private Long submittedByUserId;
    private String source;
    private String category;
    private String priority;
    private String severity;
    private String status;
    private String title;
    private String description;
    private String relatedModule;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotFeedback() {
    }

    /**
     * 创建试点反馈，文本内容已由服务层完成敏感信息识别和枚举校验。
     */
    public PilotFeedback(Long id, Long tenantId, Long submittedByUserId, String source, String category,
                         String priority, String severity, String status, String title, String description,
                         String relatedModule) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.submittedByUserId = submittedByUserId;
        this.source = source;
        this.category = category;
        this.priority = priority;
        this.severity = severity;
        this.status = status;
        this.title = title;
        this.description = description;
        this.relatedModule = relatedModule;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 返回反馈主键。
     */
    public Long getId() { return id; }

    /**
     * 返回反馈所属租户。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回提交人用户编号。
     */
    public Long getSubmittedByUserId() { return submittedByUserId; }

    /**
     * 返回反馈来源。
     */
    public String getSource() { return source; }

    /**
     * 返回反馈分类。
     */
    public String getCategory() { return category; }

    /**
     * 返回优先级。
     */
    public String getPriority() { return priority; }

    /**
     * 返回严重级别。
     */
    public String getSeverity() { return severity; }

    /**
     * 返回处理状态。
     */
    public String getStatus() { return status; }

    /**
     * 返回反馈标题。
     */
    public String getTitle() { return title; }

    /**
     * 返回反馈描述。
     */
    public String getDescription() { return description; }

    /**
     * 返回关联模块。
     */
    public String getRelatedModule() { return relatedModule; }

    /**
     * 返回创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 返回更新时间。
     */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
