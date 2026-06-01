package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 工单处理记录模型，保存工单创建、分配和状态流转历史。
 */
@TableName("crm_ticket_record")
public class TicketRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private Long ticketId;
    private Long actorUserId;
    private String actionType;
    private String fromStatus;
    private String toStatus;
    private String content;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TicketRecord() {
    }

    /**
     * 创建工单处理记录，保留状态变化前后值和处理说明。
     */
    public TicketRecord(Long id, Long tenantId, Long ticketId, Long actorUserId,
                        String actionType, String fromStatus, String toStatus, String content) {
        this.id = id;
        this.tenantId = tenantId;
        this.ticketId = ticketId;
        this.actorUserId = actorUserId;
        this.actionType = actionType;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.content = content;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getTicketId() { return ticketId; }
    public Long getActorUserId() { return actorUserId; }
    public String getActionType() { return actionType; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
