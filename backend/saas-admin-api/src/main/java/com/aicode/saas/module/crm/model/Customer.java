package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户模型，表示已经进入正式客户池并可持续跟进的企业客户。
 */
@TableName("crm_customer")
public class Customer {
    @TableId
    private Long id;
    private Long tenantId;
    private String name;
    private Long ownerUserId;
    private Long sourceLeadId;
    private String contactName;
    private String priority;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_customer 表时由框架填充字段。
     */
    public Customer() {
    }

    /**
     * 从线索转化为客户，继承租户、负责人和来源线索以保证业务链路完整。
     */
    public Customer(Long id, Long tenantId, String name, Long ownerUserId, Long sourceLeadId, String contactName) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.ownerUserId = ownerUserId;
        this.sourceLeadId = sourceLeadId;
        this.contactName = contactName;
        this.priority = "normal";
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 更新客户基础资料，保留租户和来源线索，避免编辑动作破坏客户归属与转化追溯。
     */
    public void updateBasicInfo(String name, String contactName) {
        this.name = name;
        this.contactName = contactName;
    }

    /**
     * 更新客户优先级，优先级用于销售工作台和客户列表识别重点跟进对象。
     */
    public void updatePriority(String priority) {
        this.priority = priority;
    }

    /**
     * 调整客户负责人，后续客户可见范围和跟进任务会基于新的负责人计算。
     */
    public void assignOwner(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getName() { return name; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Long getSourceLeadId() { return sourceLeadId; }
    public String getContactName() { return contactName; }
    public String getPriority() { return priority; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
