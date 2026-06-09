package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 活动关联对象模型，用于把同一活动挂接到客户、线索、商机、合同、工单或拜访计划等对象。
 */
@TableName("crm_activity_relation")
public class CrmActivityRelation {
    @TableId
    private Long id;
    private Long tenantId;
    private Long activityId;
    private String objectType;
    private Long objectId;
    private String relationRole;
    private LocalDateTime createdAt;
}
