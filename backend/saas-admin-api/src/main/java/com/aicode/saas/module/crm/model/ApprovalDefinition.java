package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 审批定义模型，描述租户内不同业务对象默认由哪个角色审批。
 */
@TableName("crm_approval_definition")
public class ApprovalDefinition {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String definitionName;
    private String approverRoleCode;
    private Boolean active;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApprovalDefinition() {
    }

    /**
     * 创建审批定义，当前阶段采用单节点角色审批，后续规则引擎可复用该定义入口。
     */
    public ApprovalDefinition(Long id, Long tenantId, String objectType, String definitionName,
                              String approverRoleCode, Boolean active, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.definitionName = definitionName;
        this.approverRoleCode = approverRoleCode;
        this.active = active == null || active;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getDefinitionName() { return definitionName; }
    public String getApproverRoleCode() { return approverRoleCode; }
    public Boolean getActive() { return active; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
