package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 对象协作人模型，统一记录客户、商机、合同和工单的显式共享权限。
 */
@TableName("crm_object_sharing")
public class ObjectSharing {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private Long objectId;
    private Long sharedUserId;
    private String permission;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询共享关系时由框架填充字段。
     */
    public ObjectSharing() {
    }

    /**
     * 创建对象协作关系，协作权限只授予指定对象，不自动扩散到客户下全部关联对象。
     */
    public ObjectSharing(Long id, Long tenantId, String objectType, Long objectId, Long sharedUserId,
                         String permission, Long createdBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.sharedUserId = sharedUserId;
        this.permission = permission;
        this.status = "active";
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getSharedUserId() { return sharedUserId; }
    public String getPermission() { return permission; }
    public String getStatus() { return status; }
    public Long getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /**
     * 测试或持久化回填协作关系主键，保证接口行可以返回新建记录编号。
     */
    public void assignIdForTest(Long id) {
        this.id = id;
    }
}
