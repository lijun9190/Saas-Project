package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 活动关联对象模型，用于把同一活动挂接到客户、线索、商机、合同、工单或拜访计划等对象。
 */
@TableName("crm_activity_relation")
public class CrmActivityRelation {
    @TableId
    private Long id;
    private Long tenantId;
    private Long activityId;
    private String objectType;
    private Long objectId;
    private String relationRole;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询活动关联表时由框架填充字段。
     */
    public CrmActivityRelation() {
    }

    /**
     * 创建活动关联记录，租户、活动和对象编号必须来自服务端已校验上下文。
     */
    public CrmActivityRelation(Long id, Long tenantId, Long activityId,
                               String objectType, Long objectId, String relationRole) {
        this.id = id;
        this.tenantId = tenantId;
        this.activityId = activityId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.relationRole = relationRole == null ? "primary" : relationRole;
        this.createdAt = LocalDateTime.now();
    }

    /** 返回关联 ID。 */
    public Long getId() { return id; }

    /** 返回关联所属租户 ID。 */
    public Long getTenantId() { return tenantId; }

    /** 返回活动 ID。 */
    public Long getActivityId() { return activityId; }

    /** 返回关联对象类型。 */
    public String getObjectType() { return objectType; }

    /** 返回关联对象 ID。 */
    public Long getObjectId() { return objectId; }

    /** 返回关联角色。 */
    public String getRelationRole() { return relationRole; }

    /** 返回创建时间。 */
    public LocalDateTime getCreatedAt() { return createdAt; }
}
