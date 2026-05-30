package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 产品服务目录模型，记录租户可用于商机、报价和合同的标准产品或服务。
 */
@TableName("crm_product")
public class Product {
    @TableId
    private Long id;
    private Long tenantId;
    private String name;
    private String productCode;
    private String productType;
    private Long standardPriceCent;
    private String unit;
    private String status;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public Product() {
    }

    /**
     * 创建租户产品目录记录，租户编号必须来自服务端登录态。
     */
    public Product(Long id, Long tenantId, String name, String productCode, String productType,
                   Long standardPriceCent, String unit, String status, String description) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.productCode = productCode;
        this.productType = productType;
        this.standardPriceCent = standardPriceCent == null ? 0L : standardPriceCent;
        this.unit = unit;
        this.status = status == null ? "active" : status;
        this.description = description;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getProductCode() { return productCode; }
    public String getProductType() { return productType; }
    public Long getStandardPriceCent() { return standardPriceCent; }
    public String getUnit() { return unit; }
    public String getStatus() { return status; }
    public String getDescription() { return description; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
