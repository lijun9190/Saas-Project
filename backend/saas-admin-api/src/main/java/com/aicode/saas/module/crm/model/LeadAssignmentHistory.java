package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 线索负责人变更历史模型，记录每次分配前后的负责人和操作人。
 */
@TableName("crm_lead_assignment_history")
public class LeadAssignmentHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long leadId;
    private Long fromOwnerUserId;
    private Long toOwnerUserId;
    private Long actorUserId;
    private LocalDateTime assignedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询负责人历史时由框架填充字段。
     */
    public LeadAssignmentHistory() {
    }

    /**
     * 创建负责人变更历史，租户、线索和操作者均来自服务端可信上下文。
     */
    public LeadAssignmentHistory(Long id, Long tenantId, Long leadId, Long fromOwnerUserId,
                                 Long toOwnerUserId, Long actorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.leadId = leadId;
        this.fromOwnerUserId = fromOwnerUserId;
        this.toOwnerUserId = toOwnerUserId;
        this.actorUserId = actorUserId;
        this.assignedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getLeadId() { return leadId; }
    public Long getFromOwnerUserId() { return fromOwnerUserId; }
    public Long getToOwnerUserId() { return toOwnerUserId; }
    public Long getActorUserId() { return actorUserId; }
    public LocalDateTime getAssignedAt() { return assignedAt; }
}
