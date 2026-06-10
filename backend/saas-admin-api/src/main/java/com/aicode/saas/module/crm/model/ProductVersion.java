package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 产品价格版本模型，记录产品标准价的历史版本和生效说明。
 */
@TableName("crm_product_price_version")
public class ProductVersion {
    @TableId
    private Long id;
    private Long tenantId;
    private Long productId;
    private Integer versionNo;
    private Long priceCent;
    private String effectiveDate;
    private String expireDate;
    private String changeReason;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ProductVersion() {
    }

    /**
     * 创建产品价格版本，版本号由服务层按产品维度控制递增。
     */
    public ProductVersion(Long id, Long tenantId, Long productId, Integer versionNo, Long priceCent,
                          String effectiveDate, String expireDate, String changeReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.productId = productId;
        this.versionNo = versionNo == null ? 1 : versionNo;
        this.priceCent = priceCent == null ? 0L : priceCent;
        this.effectiveDate = effectiveDate;
        this.expireDate = expireDate;
        this.changeReason = changeReason;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getProductId() { return productId; }
    public Integer getVersionNo() { return versionNo; }
    public Long getPriceCent() { return priceCent; }
    public String getEffectiveDate() { return effectiveDate; }
    public String getExpireDate() { return expireDate; }
    public String getChangeReason() { return changeReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
