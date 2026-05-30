package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户生命周期历史模型，记录客户生命周期阶段的手动调整和服务端推断结果变更。
 */
@TableName("crm_customer_lifecycle_history")
public class CustomerLifecycleHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String fromStage;
    private String toStage;
    private Long actorUserId;
    private String changeReason;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询生命周期历史时由框架填充字段。
     */
    public CustomerLifecycleHistory() {
    }

    /**
     * 创建客户生命周期变更历史，阶段值必须来自服务端白名单或计算口径。
     */
    public CustomerLifecycleHistory(Long id, Long tenantId, Long customerId, String fromStage,
                                    String toStage, Long actorUserId, String changeReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.fromStage = fromStage;
        this.toStage = toStage;
        this.actorUserId = actorUserId;
        this.changeReason = changeReason;
        this.changedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getFromStage() { return fromStage; }
    public String getToStage() { return toStage; }
    public Long getActorUserId() { return actorUserId; }
    public String getChangeReason() { return changeReason; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
