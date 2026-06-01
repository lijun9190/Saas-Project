package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户关系模型，表达同一租户内客户之间的合作、竞争、渠道等关系。
 */
@TableName("crm_customer_relationship")
public class CustomerRelationship {
    @TableId
    private Long id;
    private Long tenantId;
    private Long fromCustomerId;
    private Long toCustomerId;
    private String relationType;
    private String remark;
    private Long createdByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public CustomerRelationship() {
    }

    /**
     * 创建客户关系，关系两端必须由服务层先校验属于同一租户。
     */
    public CustomerRelationship(Long id, Long tenantId, Long fromCustomerId, Long toCustomerId,
                                String relationType, String remark, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.fromCustomerId = fromCustomerId;
        this.toCustomerId = toCustomerId;
        this.relationType = relationType;
        this.remark = remark;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getFromCustomerId() { return fromCustomerId; }
    public Long getToCustomerId() { return toCustomerId; }
    public String getRelationType() { return relationType; }
    public String getRemark() { return remark; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
