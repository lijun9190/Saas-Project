package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 商业跟进模型，记录平台侧订阅、报价、折扣和内部账单待确认事项，不进入租户 CRM 跟进。
 */
@TableName("billing_commercial_followup")
public class CommercialFollowup {
    @TableId
    private Long id;
    private Long tenantId;
    private Long subscriptionId;
    private Long internalBillId;
    private String followupType;
    private String sourceType;
    private Long sourceId;
    private String content;
    private String quoteCommunication;
    private String discountReason;
    private String pendingItems;
    private LocalDateTime nextFollowAt;
    private String todoStatus;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询商业跟进表时由框架填充字段。
     */
    public CommercialFollowup() {
    }

    /**
     * 创建平台商业跟进记录，调用方已完成权限、租户和敏感内容校验。
     */
    public CommercialFollowup(Long id, Long tenantId, Long subscriptionId, Long internalBillId,
                              String followupType, String sourceType, Long sourceId, String content,
                              String quoteCommunication, String discountReason, String pendingItems,
                              LocalDateTime nextFollowAt, String todoStatus, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.subscriptionId = subscriptionId;
        this.internalBillId = internalBillId;
        this.followupType = followupType;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.content = content;
        this.quoteCommunication = quoteCommunication;
        this.discountReason = discountReason;
        this.pendingItems = pendingItems;
        this.nextFollowAt = nextFollowAt;
        this.todoStatus = todoStatus;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getSubscriptionId() { return subscriptionId; }
    public Long getInternalBillId() { return internalBillId; }
    public String getFollowupType() { return followupType; }
    public String getSourceType() { return sourceType; }
    public Long getSourceId() { return sourceId; }
    public String getContent() { return content; }
    public String getQuoteCommunication() { return quoteCommunication; }
    public String getDiscountReason() { return discountReason; }
    public String getPendingItems() { return pendingItems; }
    public LocalDateTime getNextFollowAt() { return nextFollowAt; }
    public String getTodoStatus() { return todoStatus; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
