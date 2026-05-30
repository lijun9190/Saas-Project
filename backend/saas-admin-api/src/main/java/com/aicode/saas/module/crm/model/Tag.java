package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 标签模型，表示租户可复用于客户、线索和商机的分类标记。
 */
@TableName("crm_tag")
public class Tag {
    @TableId
    private Long id;
    private Long tenantId;
    private String tagName;
    private String color;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public Tag() {
    }

    /**
     * 创建租户标签，标签名称在租户内保持唯一，颜色用于前端展示。
     */
    public Tag(Long id, Long tenantId, String tagName, String color) {
        this.id = id;
        this.tenantId = tenantId;
        this.tagName = tagName;
        this.color = color;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 软删除标签，只改变标签状态，不删除已打标签的业务对象。
     */
    public void markDeleted() {
        this.status = "deleted";
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getTagName() { return tagName; }
    public String getColor() { return color; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
