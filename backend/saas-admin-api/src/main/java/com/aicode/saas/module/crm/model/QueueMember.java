package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 队列成员容量模型，记录成员所属队列、容量上限、当前负载和轮询权重。
 */
@TableName("crm_queue_member")
public class QueueMember {
    @TableId
    private Long id;
    private Long tenantId;
    private Long queueId;
    private Long memberUserId;
    private Integer capacity;
    private Integer currentLoad;
    private Integer roundRobinWeight;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询队列成员容量时由框架填充字段。
     */
    public QueueMember() {
    }

    /**
     * 创建队列成员容量配置，默认容量和轮询权重用于后续自动分配候选人排序。
     */
    public QueueMember(Long id, Long tenantId, Long queueId, Long memberUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.queueId = queueId;
        this.memberUserId = memberUserId;
        this.capacity = 50;
        this.currentLoad = 0;
        this.roundRobinWeight = 1;
        this.status = "active";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新成员容量配置，空值回退到安全默认值，避免规则计算时出现无效容量。
     */
    public void updateCapacity(Integer capacity, Integer currentLoad, Integer roundRobinWeight) {
        this.capacity = capacity == null ? 50 : capacity;
        this.currentLoad = currentLoad == null ? 0 : currentLoad;
        this.roundRobinWeight = roundRobinWeight == null ? 1 : roundRobinWeight;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 切换队列成员启停状态，停用成员后续不会进入自动分配候选池。
     */
    public void changeStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getQueueId() { return queueId; }
    public Long getMemberUserId() { return memberUserId; }
    public Integer getCapacity() { return capacity; }
    public Integer getCurrentLoad() { return currentLoad; }
    public Integer getRoundRobinWeight() { return roundRobinWeight; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
