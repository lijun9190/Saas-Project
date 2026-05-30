package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 商机产品明细模型，记录商机下产品数量、单价、折扣和行金额。
 */
@TableName("crm_opportunity_line_item")
public class OpportunityLineItem {
    @TableId
    private Long id;
    private Long tenantId;
    private Long opportunityId;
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
    public OpportunityLineItem() {
    }

    /**
     * 创建商机产品明细，金额由服务端按数量、单价和折扣计算。
     */
    public OpportunityLineItem(Long id, Long tenantId, Long opportunityId, Long productId, String productName,
                               Integer quantity, Long unitPriceCent, Integer discountRate, Long amountCent) {
        this.id = id;
        this.tenantId = tenantId;
        this.opportunityId = opportunityId;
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
    public Long getOpportunityId() { return opportunityId; }
    public Long getProductId() { return productId; }
    public String getProductName() { return productName; }
    public Integer getQuantity() { return quantity; }
    public Long getUnitPriceCent() { return unitPriceCent; }
    public Integer getDiscountRate() { return discountRate; }
    public Long getAmountCent() { return amountCent; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
