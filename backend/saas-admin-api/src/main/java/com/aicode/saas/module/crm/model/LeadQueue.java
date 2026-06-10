package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 线索队列模型，描述租户内队列适用对象、区域归属、容量默认值和规则优先级。
 */
@TableName("crm_lead_queue")
public class LeadQueue {
    @TableId
    private Long id;
    private Long tenantId;
    private String queueCode;
    private String queueName;
    private Long regionId;
    private String objectScope;
    private Integer priority;
    private Integer defaultCapacity;
    private Integer claimLimit;
    private String status;
    private String remark;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询线索队列时由框架填充字段。
     */
    public LeadQueue() {
    }

    /**
     * 创建线索队列基础资料，默认面向线索对象并采用保守容量和领取上限。
     */
    public LeadQueue(Long id, Long tenantId, String queueCode, String queueName, Long regionId,
                     Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.queueCode = queueCode;
        this.queueName = queueName;
        this.regionId = regionId;
        this.createdByUserId = createdByUserId;
        this.objectScope = "lead";
        this.priority = 100;
        this.defaultCapacity = 50;
        this.claimLimit = 20;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新队列规则基础配置，容量和领取上限为空时保持安全默认值，避免后续分配出现无界领取。
     */
    public void updateProfile(String queueName, Long regionId, String objectScope, Integer priority,
                              Integer defaultCapacity, Integer claimLimit, String remark) {
        this.queueName = queueName;
        this.regionId = regionId;
        this.objectScope = objectScope;
        this.priority = priority == null ? 100 : priority;
        this.defaultCapacity = defaultCapacity == null ? 50 : defaultCapacity;
        this.claimLimit = claimLimit == null ? 20 : claimLimit;
        this.remark = remark;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 切换队列启停状态，后续自动分配和领取服务会跳过停用队列。
     */
    public void changeStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getQueueCode() { return queueCode; }
    public String getQueueName() { return queueName; }
    public Long getRegionId() { return regionId; }
    public String getObjectScope() { return objectScope; }
    public Integer getPriority() { return priority; }
    public Integer getDefaultCapacity() { return defaultCapacity; }
    public Integer getClaimLimit() { return claimLimit; }
    public String getStatus() { return status; }
    public String getRemark() { return remark; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
