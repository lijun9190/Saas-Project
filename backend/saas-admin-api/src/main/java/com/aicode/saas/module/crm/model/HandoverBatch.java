package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 批量交接批次模型，记录成员负责数据从旧负责人迁移到新负责人的摘要。
 */
@TableName("crm_handover_batch")
public class HandoverBatch {
    @TableId
    private Long id;
    private Long tenantId;
    private Long fromOwnerUserId;
    private Long toOwnerUserId;
    private Long actorUserId;
    private String reason;
    private Integer leadCount;
    private Integer customerCount;
    private Integer opportunityCount;
    private Integer taskCount;
    private String status;
    private String reviewRemark;
    private Long reviewedByUserId;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询交接批次时由框架填充字段。
     */
    public HandoverBatch() {
    }

    /**
     * 创建交接批次摘要，数量来自服务端交接前统计并与实际更新条件保持一致。
     */
    public HandoverBatch(Long id, Long tenantId, Long fromOwnerUserId, Long toOwnerUserId,
                         Long actorUserId, String reason, int leadCount, int customerCount,
                         int opportunityCount, int taskCount) {
        this.id = id;
        this.tenantId = tenantId;
        this.fromOwnerUserId = fromOwnerUserId;
        this.toOwnerUserId = toOwnerUserId;
        this.actorUserId = actorUserId;
        this.reason = reason;
        this.leadCount = leadCount;
        this.customerCount = customerCount;
        this.opportunityCount = opportunityCount;
        this.taskCount = taskCount;
        this.status = "pending";
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getFromOwnerUserId() { return fromOwnerUserId; }
    public Long getToOwnerUserId() { return toOwnerUserId; }
    public Long getActorUserId() { return actorUserId; }
    public String getReason() { return reason; }
    public Integer getLeadCount() { return leadCount; }
    public Integer getCustomerCount() { return customerCount; }
    public Integer getOpportunityCount() { return opportunityCount; }
    public Integer getTaskCount() { return taskCount; }
    public String getStatus() { return status; }
    public String getReviewRemark() { return reviewRemark; }
    public Long getReviewedByUserId() { return reviewedByUserId; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
