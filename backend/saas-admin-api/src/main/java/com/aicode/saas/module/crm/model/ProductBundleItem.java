package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 产品组合成员模型，记录组合产品包含的当前租户启用产品快照。
 */
@TableName("crm_product_bundle_item")
public class ProductBundleItem {
    @TableId
    private Long id;
    private Long tenantId;
    private Long bundleProductId;
    private Long componentProductId;
    private String componentProductName;
    private Integer quantity;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ProductBundleItem() {
    }

    /**
     * 创建组合成员，成员产品名称作为快照保存，后续成员停用不影响历史组合展示。
     */
    public ProductBundleItem(Long id, Long tenantId, Long bundleProductId, Long componentProductId,
                             String componentProductName, Integer quantity) {
        this.id = id;
        this.tenantId = tenantId;
        this.bundleProductId = bundleProductId;
        this.componentProductId = componentProductId;
        this.componentProductName = componentProductName;
        this.quantity = quantity == null || quantity <= 0 ? 1 : quantity;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getBundleProductId() { return bundleProductId; }
    public Long getComponentProductId() { return componentProductId; }
    public String getComponentProductName() { return componentProductName; }
    public Integer getQuantity() { return quantity; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
