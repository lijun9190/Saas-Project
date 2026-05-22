package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户内部备注模型，记录团队围绕客户协作时沉淀的非公开过程信息。
 */
@TableName("crm_customer_note")
public class CustomerNote {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long actorUserId;
    private String content;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户备注时由框架填充字段。
     */
    public CustomerNote() {
    }

    /**
     * 创建客户备注，租户、客户和操作人必须来自服务端已校验上下文。
     */
    public CustomerNote(Long id, Long tenantId, Long customerId, Long actorUserId, String content) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.actorUserId = actorUserId;
        this.content = content;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getActorUserId() { return actorUserId; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
