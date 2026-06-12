package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 审批实例模型，记录某个报价、合同或管控对象的一次审批过程。
 */
@TableName("crm_approval_instance")
public class ApprovalInstance {
    @TableId
    private Long id;
    private Long tenantId;
    private Long definitionId;
    private String objectType;
    private Long objectId;
    private Long initiatorUserId;
    private String instanceStatus;
    private String currentApproverRoleCode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer concurrencyVersion;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApprovalInstance() {
    }

    /**
     * 创建审批实例，初始状态通常为 pending，当前审批角色来自审批定义。
     */
    public ApprovalInstance(Long id, Long tenantId, Long definitionId, String objectType, Long objectId,
                            Long initiatorUserId, String instanceStatus, String currentApproverRoleCode) {
        this.id = id;
        this.tenantId = tenantId;
        this.definitionId = definitionId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.initiatorUserId = initiatorUserId;
        this.instanceStatus = instanceStatus;
        this.currentApproverRoleCode = currentApproverRoleCode;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
        this.concurrencyVersion = 1;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getDefinitionId() { return definitionId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getInitiatorUserId() { return initiatorUserId; }
    public String getInstanceStatus() { return instanceStatus; }
    public String getCurrentApproverRoleCode() { return currentApproverRoleCode; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Integer getConcurrencyVersion() { return concurrencyVersion == null ? 1 : concurrencyVersion; }
}
