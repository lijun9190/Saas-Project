package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 报价单模型，记录商机关联报价的编号、状态和总金额。
 */
@TableName("crm_quote")
public class Quote {
    @TableId
    private Long id;
    private Long tenantId;
    private Long opportunityId;
    private String quoteNo;
    private String quoteName;
    private String quoteStatus;
    private Long totalAmountCent;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public Quote() {
    }

    /**
     * 创建报价单，报价编号由服务端生成或校验后写入。
     */
    public Quote(Long id, Long tenantId, Long opportunityId, String quoteNo, String quoteName,
                 String quoteStatus, Long totalAmountCent, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.opportunityId = opportunityId;
        this.quoteNo = quoteNo;
        this.quoteName = quoteName;
        this.quoteStatus = quoteStatus;
        this.totalAmountCent = totalAmountCent == null ? 0L : totalAmountCent;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getOpportunityId() { return opportunityId; }
    public String getQuoteNo() { return quoteNo; }
    public String getQuoteName() { return quoteName; }
    public String getQuoteStatus() { return quoteStatus; }
    public Long getTotalAmountCent() { return totalAmountCent; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
