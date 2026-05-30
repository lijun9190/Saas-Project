package com.aicode.saas.module.notification.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户站内通知模型，承载任务提醒、分配流转和阶段变化等发送给租户用户的站内消息。
 */
@TableName("tenant_notification")
public class Notification {
    @TableId
    private Long id;
    private Long tenantId;
    private Long recipientUserId;
    private String notificationType;
    private String title;
    private String content;
    private String readStatus;
    private String sourceType;
    private Long sourceId;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 tenant_notification 表时由框架填充字段。
     */
    public Notification() {
    }

    /**
     * 创建未读站内通知，租户、接收人和来源对象必须由服务端已校验业务上下文决定。
     */
    public Notification(Long id, Long tenantId, Long recipientUserId, String notificationType,
                        String title, String content, String sourceType, Long sourceId) {
        this.id = id;
        this.tenantId = tenantId;
        this.recipientUserId = recipientUserId;
        this.notificationType = notificationType;
        this.title = title;
        this.content = content;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.readStatus = "unread";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 标记通知为已读，保留已读时间便于通知中心展示和后续统计。
     */
    public void markRead(LocalDateTime readAt) {
        this.readStatus = "read";
        this.readAt = readAt;
        this.updatedAt = readAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getRecipientUserId() { return recipientUserId; }
    public String getNotificationType() { return notificationType; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getReadStatus() { return readStatus; }
    public String getSourceType() { return sourceType; }
    public Long getSourceId() { return sourceId; }
    public LocalDateTime getReadAt() { return readAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
