package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 商机阶段变更历史模型，记录商机在客户生命周期中的阶段推进、赢单和输单过程。
 */
@TableName("crm_opportunity_stage_history")
public class OpportunityStageHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long opportunityId;
    private String fromStage;
    private String toStage;
    private Long actorUserId;
    private String closeType;
    private String closeReason;
    private String closeCompetitor;
    private String closeReview;
    private String closeNextStep;
    private LocalDateTime changedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询商机阶段历史时由框架填充字段。
     */
    public OpportunityStageHistory() {
    }

    /**
     * 创建商机阶段历史，租户、客户和原阶段必须来自服务端已加载商机记录。
     */
    public OpportunityStageHistory(Long id, Long tenantId, Long customerId, Long opportunityId,
                                   String fromStage, String toStage, Long actorUserId) {
        this(id, tenantId, customerId, opportunityId, fromStage, toStage, actorUserId,
                null, null, null, null, null);
    }

    /**
     * 创建商机阶段历史并保存关闭复盘快照，避免后续编辑覆盖当次输赢单结论。
     */
    public OpportunityStageHistory(Long id, Long tenantId, Long customerId, Long opportunityId,
                                   String fromStage, String toStage, Long actorUserId,
                                   String closeType, String closeReason, String closeCompetitor,
                                   String closeReview, String closeNextStep) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.opportunityId = opportunityId;
        this.fromStage = fromStage;
        this.toStage = toStage;
        this.actorUserId = actorUserId;
        this.closeType = closeType;
        this.closeReason = closeReason;
        this.closeCompetitor = closeCompetitor;
        this.closeReview = closeReview;
        this.closeNextStep = closeNextStep;
        this.changedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getOpportunityId() { return opportunityId; }
    public String getFromStage() { return fromStage; }
    public String getToStage() { return toStage; }
    public Long getActorUserId() { return actorUserId; }
    public String getCloseType() { return closeType; }
    public String getCloseReason() { return closeReason; }
    public String getCloseCompetitor() { return closeCompetitor; }
    public String getCloseReview() { return closeReview; }
    public String getCloseNextStep() { return closeNextStep; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
