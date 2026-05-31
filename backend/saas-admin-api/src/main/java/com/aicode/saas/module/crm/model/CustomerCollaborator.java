package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户协作人模型，记录负责人之外可查看或跟进客户的租户成员。
 */
@TableName("crm_customer_collaborator")
public class CustomerCollaborator {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long userId;
    private String permission;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public CustomerCollaborator() {
    }

    /**
     * 创建客户协作人关系，协作权限仅允许 read 或 follow，不等同客户负责人权限。
     */
    public CustomerCollaborator(Long id, Long tenantId, Long customerId, Long userId,
                                String permission, Long createdBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.userId = userId;
        this.permission = permission;
        this.status = "active";
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getUserId() { return userId; }
    public String getPermission() { return permission; }
    public String getStatus() { return status; }
    public Long getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
