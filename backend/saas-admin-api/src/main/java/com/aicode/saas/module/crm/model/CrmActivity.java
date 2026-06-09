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
}
