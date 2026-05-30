package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户沟通记录模型，记录电话、邮件、会议、IM 等客户互动历史。
 */
@TableName("crm_customer_communication")
public class CustomerCommunication {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String communicationType;
    private String content;
    private Long actorUserId;
    private LocalDateTime communicatedAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户沟通记录时由框架填充字段。
     */
    public CustomerCommunication() {
    }

    /**
     * 创建客户沟通记录，租户、客户和记录人必须来自服务端已校验上下文。
     */
    public CustomerCommunication(Long id, Long tenantId, Long customerId, String communicationType,
                                 String content, Long actorUserId, LocalDateTime communicatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.communicationType = communicationType;
        this.content = content;
        this.actorUserId = actorUserId;
        this.communicatedAt = communicatedAt == null ? LocalDateTime.now() : communicatedAt;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getCommunicationType() { return communicationType; }
    public String getContent() { return content; }
    public Long getActorUserId() { return actorUserId; }
    public LocalDateTime getCommunicatedAt() { return communicatedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
