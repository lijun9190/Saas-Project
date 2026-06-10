package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 产品启停历史模型，记录产品状态变化原因和操作者。
 */
@TableName("crm_product_status_history")
public class ProductStatusHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long productId;
    private String fromStatus;
    private String toStatus;
    private Long changedByUserId;
    private String changeReason;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ProductStatusHistory() {
    }

    /**
     * 创建产品状态变化历史，用于说明停用只影响后续选择而不删除历史引用。
     */
    public ProductStatusHistory(Long id, Long tenantId, Long productId, String fromStatus, String toStatus,
                                Long changedByUserId, String changeReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.productId = productId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedByUserId = changedByUserId;
        this.changeReason = changeReason;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getProductId() { return productId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public Long getChangedByUserId() { return changedByUserId; }
    public String getChangeReason() { return changeReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
