package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 统一活动模型，承载站内沟通、跟进任务、拜访和商机动作的统一读模型字段。
 */
@TableName("crm_activity")
public class CrmActivity {
    @TableId
    private Long id;
    private Long tenantId;
    private String activityType;
    private String channel;
    private String title;
    private String content;
    private String nextAction;
    private String primaryObjectType;
    private Long primaryObjectId;
    private Long customerId;
    private Long leadId;
    private Long opportunityId;
    private Long ownerUserId;
    private Long actorUserId;
    private LocalDateTime occurredAt;
    private LocalDateTime dueAt;
    private String activityStatus;
    private String priority;
    private String sourceObjectType;
    private Long sourceObjectId;
    private String sourceEventKey;
    private Long createdByUserId;
    private Long updatedByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询统一活动表时由框架填充字段。
     */
    public CrmActivity() {
    }

    /**
     * 创建统一活动记录，租户、负责人、操作者和来源幂等键必须由服务端可信上下文生成。
     */
    public CrmActivity(Long id, Long tenantId, String activityType, String channel, String title,
                       String content, String nextAction, String primaryObjectType, Long primaryObjectId,
                       Long customerId, Long leadId, Long opportunityId, Long ownerUserId, Long actorUserId,
                       LocalDateTime occurredAt, LocalDateTime dueAt, String activityStatus, String priority,
                       String sourceObjectType, Long sourceObjectId, String sourceEventKey,
                       Long createdByUserId, Long updatedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.activityType = activityType;
        this.channel = channel;
        this.title = title;
        this.content = content;
        this.nextAction = nextAction;
        this.primaryObjectType = primaryObjectType;
        this.primaryObjectId = primaryObjectId;
        this.customerId = customerId;
        this.leadId = leadId;
        this.opportunityId = opportunityId;
        this.ownerUserId = ownerUserId;
        this.actorUserId = actorUserId;
        this.occurredAt = occurredAt;
        this.dueAt = dueAt;
        this.activityStatus = activityStatus;
        this.priority = priority == null ? "normal" : priority;
        this.sourceObjectType = sourceObjectType;
        this.sourceObjectId = sourceObjectId;
        this.sourceEventKey = sourceEventKey;
        this.createdByUserId = createdByUserId;
        this.updatedByUserId = updatedByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /** 返回活动 ID。 */
    public Long getId() { return id; }

    /** 返回活动所属租户 ID。 */
    public Long getTenantId() { return tenantId; }

    /** 返回统一活动类型。 */
    public String getActivityType() { return activityType; }

    /** 返回沟通渠道。 */
    public String getChannel() { return channel; }

    /** 返回活动标题。 */
    public String getTitle() { return title; }

    /** 返回活动正文。 */
    public String getContent() { return content; }

    /** 返回下一步动作。 */
    public String getNextAction() { return nextAction; }

    /** 返回主对象类型。 */
    public String getPrimaryObjectType() { return primaryObjectType; }

    /** 返回主对象 ID。 */
    public Long getPrimaryObjectId() { return primaryObjectId; }

    /** 返回冗余客户 ID。 */
    public Long getCustomerId() { return customerId; }

    /** 返回冗余线索 ID。 */
    public Long getLeadId() { return leadId; }

    /** 返回冗余商机 ID。 */
    public Long getOpportunityId() { return opportunityId; }

    /** 返回活动负责人用户 ID。 */
    public Long getOwnerUserId() { return ownerUserId; }

    /** 返回实际操作者用户 ID。 */
    public Long getActorUserId() { return actorUserId; }

    /** 返回实际发生时间。 */
    public LocalDateTime getOccurredAt() { return occurredAt; }

    /** 返回计划或截止时间。 */
    public LocalDateTime getDueAt() { return dueAt; }

    /** 返回活动状态。 */
    public String getActivityStatus() { return activityStatus; }

    /** 返回活动优先级。 */
    public String getPriority() { return priority; }

    /** 返回来源对象类型。 */
    public String getSourceObjectType() { return sourceObjectType; }

    /** 返回来源对象 ID。 */
    public Long getSourceObjectId() { return sourceObjectId; }

    /** 返回来源事件幂等键。 */
    public String getSourceEventKey() { return sourceEventKey; }

    /** 返回创建人用户 ID。 */
    public Long getCreatedByUserId() { return createdByUserId; }

    /** 返回更新人用户 ID。 */
    public Long getUpdatedByUserId() { return updatedByUserId; }

    /** 返回创建时间。 */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /** 返回更新时间。 */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
