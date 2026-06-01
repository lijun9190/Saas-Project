package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 审批节点模型，记录审批实例中每个审批角色节点的处理状态。
 */
@TableName("crm_approval_node")
public class ApprovalNode {
    @TableId
    private Long id;
    private Long tenantId;
    private Long instanceId;
    private Integer nodeOrder;
    private String approverRoleCode;
    private String nodeStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApprovalNode() {
    }

    /**
     * 创建审批节点，当前版本只创建首个节点，后续多级审批可按 nodeOrder 扩展。
     */
    public ApprovalNode(Long id, Long tenantId, Long instanceId, Integer nodeOrder,
                        String approverRoleCode, String nodeStatus) {
        this.id = id;
        this.tenantId = tenantId;
        this.instanceId = instanceId;
        this.nodeOrder = nodeOrder;
        this.approverRoleCode = approverRoleCode;
        this.nodeStatus = nodeStatus;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getInstanceId() { return instanceId; }
    public Integer getNodeOrder() { return nodeOrder; }
    public String getApproverRoleCode() { return approverRoleCode; }
    public String getNodeStatus() { return nodeStatus; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
