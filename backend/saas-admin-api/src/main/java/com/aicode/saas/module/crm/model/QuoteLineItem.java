package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 报价单明细模型，保存报价版本中的产品、数量、单价和金额快照。
 */
@TableName("crm_quote_line_item")
public class QuoteLineItem {
    @TableId
    private Long id;
    private Long tenantId;
    private Long quoteId;
    private Long sourceLineItemId;
    private Long productId;
    private String productName;
    private Integer quantity;
    private Long unitPriceCent;
    private Integer discountRate;
    private Long amountCent;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public QuoteLineItem() {
    }

    /**
     * 从商机明细复制生成报价明细快照。
     */
    public QuoteLineItem(Long id, Long tenantId, Long quoteId, Long productId, String productName,
                         Integer quantity, Long unitPriceCent, Integer discountRate, Long amountCent) {
        this(id, tenantId, quoteId, null, productId, productName, quantity, unitPriceCent, discountRate, amountCent);
    }

    /**
     * 从来源报价明细复制生成新版本报价明细快照。
     */
    public QuoteLineItem(Long id, Long tenantId, Long quoteId, Long sourceLineItemId, Long productId, String productName,
                         Integer quantity, Long unitPriceCent, Integer discountRate, Long amountCent) {
        this.id = id;
        this.tenantId = tenantId;
        this.quoteId = quoteId;
        this.sourceLineItemId = sourceLineItemId;
        this.productId = productId;
        this.productName = productName;
        this.quantity = quantity;
        this.unitPriceCent = unitPriceCent;
        this.discountRate = discountRate;
        this.amountCent = amountCent;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getQuoteId() { return quoteId; }
    public Long getSourceLineItemId() { return sourceLineItemId; }
    public Long getProductId() { return productId; }
    public String getProductName() { return productName; }
    public Integer getQuantity() { return quantity; }
    public Long getUnitPriceCent() { return unitPriceCent; }
    public Integer getDiscountRate() { return discountRate; }
    public Long getAmountCent() { return amountCent; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
