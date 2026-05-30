package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户负责人变更历史模型，记录客户每次负责人交接前后的人员和操作人。
 */
@TableName("crm_customer_owner_history")
public class CustomerOwnerHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long fromOwnerUserId;
    private Long toOwnerUserId;
    private Long actorUserId;
    private String transferReason;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户负责人历史时由框架填充字段。
     */
    public CustomerOwnerHistory() {
    }

    /**
     * 创建客户负责人变更历史，租户、客户和原负责人必须来自服务端已加载客户记录。
     */
    public CustomerOwnerHistory(Long id, Long tenantId, Long customerId, Long fromOwnerUserId,
                                Long toOwnerUserId, Long actorUserId) {
        this(id, tenantId, customerId, fromOwnerUserId, toOwnerUserId, actorUserId, null);
    }

    /**
     * 创建带交接原因的客户负责人变更历史，用于独立客户转移动作进入客户时间线。
     */
    public CustomerOwnerHistory(Long id, Long tenantId, Long customerId, Long fromOwnerUserId,
                                Long toOwnerUserId, Long actorUserId, String transferReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.fromOwnerUserId = fromOwnerUserId;
        this.toOwnerUserId = toOwnerUserId;
        this.actorUserId = actorUserId;
        this.transferReason = transferReason;
        this.changedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getFromOwnerUserId() { return fromOwnerUserId; }
    public Long getToOwnerUserId() { return toOwnerUserId; }
    public Long getActorUserId() { return actorUserId; }
    public String getTransferReason() { return transferReason; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
