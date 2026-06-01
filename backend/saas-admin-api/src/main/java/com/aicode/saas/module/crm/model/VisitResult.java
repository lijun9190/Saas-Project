package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 拜访结果模型，记录客户反馈、拜访结论、下一步动作和下次跟进时间。
 */
@TableName("crm_visit_result")
public class VisitResult {
    @TableId
    private Long id;
    private Long tenantId;
    private Long visitPlanId;
    private Long customerId;
    private Long ownerUserId;
    private String resultSummary;
    private String customerFeedback;
    private String nextAction;
    private LocalDateTime nextFollowAt;
    private Long createdByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public VisitResult() {
    }

    /**
     * 创建拜访结果，客户和负责人来自已校验的拜访计划。
     */
    public VisitResult(Long id, Long tenantId, Long visitPlanId, Long customerId, Long ownerUserId,
                       String resultSummary, String customerFeedback, String nextAction,
                       LocalDateTime nextFollowAt, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.visitPlanId = visitPlanId;
        this.customerId = customerId;
        this.ownerUserId = ownerUserId;
        this.resultSummary = resultSummary;
        this.customerFeedback = customerFeedback;
        this.nextAction = nextAction;
        this.nextFollowAt = nextFollowAt;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getVisitPlanId() { return visitPlanId; }
    public Long getCustomerId() { return customerId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getResultSummary() { return resultSummary; }
    public String getCustomerFeedback() { return customerFeedback; }
    public String getNextAction() { return nextAction; }
    public LocalDateTime getNextFollowAt() { return nextFollowAt; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
