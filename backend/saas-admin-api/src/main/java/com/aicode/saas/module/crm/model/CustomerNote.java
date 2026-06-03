package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户内部备注模型，记录团队围绕客户协作时沉淀的非公开过程信息。
 */
@TableName("crm_customer_note")
public class CustomerNote {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long actorUserId;
    private String content;
    private Boolean deleted;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户备注时由框架填充字段。
     */
    public CustomerNote() {
    }

    /**
     * 创建客户备注，租户、客户和操作人必须来自服务端已校验上下文。
     */
    public CustomerNote(Long id, Long tenantId, Long customerId, Long actorUserId, String content) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.actorUserId = actorUserId;
        this.content = content;
        this.deleted = false;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getActorUserId() { return actorUserId; }
    public String getContent() { return content; }
    public boolean isDeleted() { return Boolean.TRUE.equals(deleted); }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public Long getDeletedBy() { return deletedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 标记备注软删除，保留原始内容和创建人以支持误删恢复与审计追溯。
     */
    public void markDeleted(Long actorUserId, LocalDateTime deletedAt) {
        this.deleted = true;
        this.deletedBy = actorUserId;
        this.deletedAt = deletedAt;
    }
}
