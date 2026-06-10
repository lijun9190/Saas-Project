package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 报价状态历史模型，记录报价创建、提交、确认、作废和修订的站内流转。
 */
@TableName("crm_quote_status_history")
public class QuoteStatusHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long quoteId;
    private String fromStatus;
    private String toStatus;
    private Long changedByUserId;
    private String changeReason;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public QuoteStatusHistory() {
    }

    /**
     * 创建报价状态历史，操作者来自登录态，不能由前端提交。
     */
    public QuoteStatusHistory(Long id, Long tenantId, Long quoteId, String fromStatus, String toStatus,
                              Long changedByUserId, String changeReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.quoteId = quoteId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedByUserId = changedByUserId;
        this.changeReason = changeReason;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getQuoteId() { return quoteId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public Long getChangedByUserId() { return changedByUserId; }
    public String getChangeReason() { return changeReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
