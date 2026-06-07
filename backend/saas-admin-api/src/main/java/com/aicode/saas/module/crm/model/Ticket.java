package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 客户工单模型，记录售后问题、负责人、状态和 SLA 截止时间。
 */
@TableName("crm_ticket")
public class Ticket {
    @TableId
    private Long id;
    private Long tenantId;
    private String ticketNo;
    private Long customerId;
    private Long contactId;
    private String title;
    private String issueType;
    private String priority;
    private String ticketStatus;
    private Long ownerUserId;
    private LocalDateTime resolveDueAt;
    private String source;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public Ticket() {
    }

    /**
     * 创建客户工单，状态默认由调用方传入，SLA 截止时间可为空后续补算。
     */
    public Ticket(Long id, Long tenantId, Long customerId, Long contactId, String title,
                  String issueType, String priority, String ticketStatus, Long ownerUserId,
                  LocalDateTime resolveDueAt, String source, Long createdByUserId) {
        this(id, tenantId, null, customerId, contactId, title, issueType, priority, ticketStatus,
                ownerUserId, resolveDueAt, source, createdByUserId);
    }

    /**
     * 创建客户工单并写入租户内唯一工单编号，便于客服沟通和审计追踪。
     */
    public Ticket(Long id, Long tenantId, String ticketNo, Long customerId, Long contactId, String title,
                  String issueType, String priority, String ticketStatus, Long ownerUserId,
                  LocalDateTime resolveDueAt, String source, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.ticketNo = ticketNo;
        this.customerId = customerId;
        this.contactId = contactId;
        this.title = title;
        this.issueType = issueType;
        this.priority = priority;
        this.ticketStatus = ticketStatus;
        this.ownerUserId = ownerUserId;
        this.resolveDueAt = resolveDueAt;
        this.source = source;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 标记导入历史创建时间，历史工单迁移不应被当前导入时间污染。
     */
    public void markImportedAt(LocalDateTime createdAt) {
        if (createdAt == null) {
            return;
        }
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getTicketNo() { return ticketNo; }
    public Long getCustomerId() { return customerId; }
    public Long getContactId() { return contactId; }
    public String getTitle() { return title; }
    public String getIssueType() { return issueType; }
    public String getPriority() { return priority; }
    public String getTicketStatus() { return ticketStatus; }
    public Long getOwnerUserId() { return ownerUserId; }
    public LocalDateTime getResolveDueAt() { return resolveDueAt; }
    public String getSource() { return source; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
