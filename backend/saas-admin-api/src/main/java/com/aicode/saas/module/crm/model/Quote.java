package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 报价单模型，记录商机关联报价的编号、版本、有效期、折扣原因、状态和总金额。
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
    private Integer versionNo;
    private Long sourceQuoteId;
    private String validUntil;
    private String discountReason;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer concurrencyVersion;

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
        this(id, tenantId, opportunityId, quoteNo, quoteName, quoteStatus, totalAmountCent,
                createdByUserId, 1, null, null, null);
    }

    /**
     * 创建报价单版本，来源报价为空表示首版报价。
     */
    public Quote(Long id, Long tenantId, Long opportunityId, String quoteNo, String quoteName,
                 String quoteStatus, Long totalAmountCent, Long createdByUserId,
                 Integer versionNo, Long sourceQuoteId, String validUntil, String discountReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.opportunityId = opportunityId;
        this.quoteNo = quoteNo;
        this.quoteName = quoteName;
        this.quoteStatus = quoteStatus;
        this.totalAmountCent = totalAmountCent == null ? 0L : totalAmountCent;
        this.versionNo = versionNo == null ? 1 : versionNo;
        this.sourceQuoteId = sourceQuoteId;
        this.validUntil = validUntil;
        this.discountReason = discountReason;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
        this.concurrencyVersion = 1;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getOpportunityId() { return opportunityId; }
    public String getQuoteNo() { return quoteNo; }
    public String getQuoteName() { return quoteName; }
    public String getQuoteStatus() { return quoteStatus; }
    public Long getTotalAmountCent() { return totalAmountCent; }
    public Integer getVersionNo() { return versionNo; }
    public Long getSourceQuoteId() { return sourceQuoteId; }
    public String getValidUntil() { return validUntil; }
    public String getDiscountReason() { return discountReason; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Integer getConcurrencyVersion() { return concurrencyVersion == null ? 1 : concurrencyVersion; }
}
