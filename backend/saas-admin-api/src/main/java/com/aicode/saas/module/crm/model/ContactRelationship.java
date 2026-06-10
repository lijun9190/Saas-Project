package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 联系人关系模型，表达同一客户决策链中的汇报、影响、推荐和阻碍关系。
 */
@TableName("crm_contact_relationship")
public class ContactRelationship {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long fromContactId;
    private Long toContactId;
    private String relationType;
    private String remark;
    private Long createdByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ContactRelationship() {
    }

    /**
     * 创建联系人关系，服务层会先校验联系人均属于当前租户当前客户。
     */
    public ContactRelationship(Long id, Long tenantId, Long customerId, Long fromContactId, Long toContactId,
                               String relationType, String remark, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.fromContactId = fromContactId;
        this.toContactId = toContactId;
        this.relationType = relationType;
        this.remark = remark;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 迁移联系人合并后的起点联系人编号。
     */
    public void moveFromContact(Long targetContactId) {
        this.fromContactId = targetContactId;
    }

    /**
     * 迁移联系人合并后的终点联系人编号。
     */
    public void moveToContact(Long targetContactId) {
        this.toContactId = targetContactId;
    }

    /**
     * 更新决策链关系两端和业务说明，租户与客户归属保持不变。
     */
    public void updateRelationship(Long fromContactId, Long toContactId, String relationType, String remark) {
        this.fromContactId = fromContactId;
        this.toContactId = toContactId;
        this.relationType = relationType;
        this.remark = remark;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getFromContactId() { return fromContactId; }
    public Long getToContactId() { return toContactId; }
    public String getRelationType() { return relationType; }
    public String getRemark() { return remark; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
