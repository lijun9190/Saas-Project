package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户成功回访记录模型，记录站内回访目标、满意度、问题摘要和下一步动作。
 */
@TableName("crm_customer_success_visit")
public class CustomerSuccessVisit {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String targetType;
    private Long targetId;
    private Integer satisfactionScore;
    private String issueSummary;
    private String nextAction;
    private Long visitorUserId;
    private LocalDateTime visitedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public CustomerSuccessVisit() {
    }

    /**
     * 创建客户成功回访记录，回访时间为空时默认使用当前时间。
     */
    public CustomerSuccessVisit(Long id, Long tenantId, Long customerId, String targetType, Long targetId,
                                Integer satisfactionScore, String issueSummary, String nextAction,
                                Long visitorUserId, LocalDateTime visitedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.satisfactionScore = satisfactionScore;
        this.issueSummary = issueSummary;
        this.nextAction = nextAction;
        this.visitorUserId = visitorUserId;
        this.visitedAt = visitedAt == null ? LocalDateTime.now() : visitedAt;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public Integer getSatisfactionScore() { return satisfactionScore; }
    public String getIssueSummary() { return issueSummary; }
    public String getNextAction() { return nextAction; }
    public Long getVisitorUserId() { return visitorUserId; }
    public LocalDateTime getVisitedAt() { return visitedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
