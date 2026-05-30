package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 对象标签关系模型，记录客户、线索或商机与标签的多对多绑定。
 */
@TableName("crm_object_tag")
public class ObjectTag {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private Long objectId;
    private Long tagId;
    private Long actorUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ObjectTag() {
    }

    /**
     * 创建对象标签关系，租户、对象类型、对象 ID 和标签 ID 共同限定绑定范围。
     */
    public ObjectTag(Long id, Long tenantId, String objectType, Long objectId, Long tagId, Long actorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.tagId = tagId;
        this.actorUserId = actorUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getTagId() { return tagId; }
    public Long getActorUserId() { return actorUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
