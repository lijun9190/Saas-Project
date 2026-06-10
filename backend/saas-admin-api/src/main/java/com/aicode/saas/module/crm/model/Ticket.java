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
    private String queueCode;
    private LocalDateTime firstResponseDueAt;
    private LocalDateTime resolveDueAt;
    private Boolean slaPaused;
    private String slaPauseReason;
    private Boolean slaBreached;
    private Integer escalationLevel;
    private String escalationReason;
    private String handlingTemplateCode;
    private String closeReason;
    private String reopenReason;
    private Integer reopenCount;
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
        this.queueCode = "default";
        this.firstResponseDueAt = null;
        this.resolveDueAt = resolveDueAt;
        this.slaPaused = false;
        this.slaBreached = false;
        this.escalationLevel = 0;
        this.reopenCount = 0;
        this.source = source;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 写入工单队列和 SLA 时限，队列用于客户成功工作台按服务组筛选。
     */
    public void configureOperations(String queueCode, LocalDateTime firstResponseDueAt, LocalDateTime resolveDueAt) {
        this.queueCode = queueCode == null || queueCode.trim().isEmpty() ? "default" : queueCode.trim();
        this.firstResponseDueAt = firstResponseDueAt;
        if (resolveDueAt != null) {
            this.resolveDueAt = resolveDueAt;
        }
        this.slaPaused = false;
        this.slaBreached = false;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 暂停 SLA 计时，通常用于等待客户补充信息等非服务方可控场景。
     */
    public void pauseSla(String reason) {
        this.slaPaused = true;
        this.slaPauseReason = reason;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 标记 SLA 已超时，工作台据此区分已逾期和即将逾期工单。
     */
    public void markSlaBreached() {
        this.slaBreached = true;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 记录升级原因和升级级别，升级仍只在站内留痕不触发外部系统。
     */
    public void escalate(String reason) {
        this.escalationLevel = this.escalationLevel == null ? 1 : this.escalationLevel + 1;
        this.escalationReason = reason;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 记录处理模板编码，模板内容由运营口径解释，工单只保留引用。
     */
    public void applyTemplate(String templateCode) {
        this.handlingTemplateCode = templateCode;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 关闭工单并保留结构化关闭原因，便于复盘重复问题。
     */
    public void closeWithReason(String closeReason) {
        this.ticketStatus = "closed";
        this.closeReason = closeReason;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 复开工单并累计复开次数，重新进入处理中队列。
     */
    public void reopenWithReason(String reopenReason) {
        this.ticketStatus = "processing";
        this.reopenReason = reopenReason;
        this.reopenCount = this.reopenCount == null ? 1 : this.reopenCount + 1;
        this.updatedAt = LocalDateTime.now();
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
    public String getQueueCode() { return queueCode; }
    public LocalDateTime getFirstResponseDueAt() { return firstResponseDueAt; }
    public LocalDateTime getResolveDueAt() { return resolveDueAt; }
    public Boolean getSlaPaused() { return slaPaused; }
    public String getSlaPauseReason() { return slaPauseReason; }
    public Boolean getSlaBreached() { return slaBreached; }
    public Integer getEscalationLevel() { return escalationLevel; }
    public String getEscalationReason() { return escalationReason; }
    public String getHandlingTemplateCode() { return handlingTemplateCode; }
    public String getCloseReason() { return closeReason; }
    public String getReopenReason() { return reopenReason; }
    public Integer getReopenCount() { return reopenCount; }
    public String getSource() { return source; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
