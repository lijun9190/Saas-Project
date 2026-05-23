package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户评分变化历史模型，记录客户评分和等级变化过程，支撑主管追踪客户优先级风险。
 */
@TableName("crm_customer_score_history")
public class CustomerScoreHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Integer oldScore;
    private Integer newScore;
    private String oldLevel;
    private String newLevel;
    private String changeReason;
    private Long actorUserId;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户评分历史时由框架填充字段。
     */
    public CustomerScoreHistory() {
    }

    /**
     * 创建客户评分变化历史，评分值和等级必须由服务端评分规则计算后传入。
     */
    public CustomerScoreHistory(Long id, Long tenantId, Long customerId, Integer oldScore, Integer newScore,
                                String oldLevel, String newLevel, String changeReason, Long actorUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.oldScore = oldScore;
        this.newScore = newScore;
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
        this.changeReason = changeReason;
        this.actorUserId = actorUserId;
        this.changedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Integer getOldScore() { return oldScore; }
    public Integer getNewScore() { return newScore; }
    public String getOldLevel() { return oldLevel; }
    public String getNewLevel() { return newLevel; }
    public String getChangeReason() { return changeReason; }
    public Long getActorUserId() { return actorUserId; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
