package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 销售内容使用记录模型，记录内容查看、复制、应用以及检查项完成和对象结果。
 */
@TableName("crm_sales_content_usage")
public class SalesContentUsage {
    @TableId
    private Long id;
    private Long tenantId;
    private Long contentId;
    private Long checklistId;
    private String objectType;
    private Long objectId;
    private String actionType;
    private Long actorUserId;
    private String actorRoleCode;
    private String objectResult;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public SalesContentUsage() {
    }

    /**
     * 创建脱敏使用记录，只保存动作和对象结果摘要，不保存内容正文。
     */
    public SalesContentUsage(Long id, Long tenantId, Long contentId, Long checklistId,
                             String objectType, Long objectId, String actionType,
                             Long actorUserId, String actorRoleCode, String objectResult) {
        this.id = id;
        this.tenantId = tenantId;
        this.contentId = contentId;
        this.checklistId = checklistId;
        this.objectType = objectType;
        this.objectId = objectId;
        this.actionType = actionType;
        this.actorUserId = actorUserId;
        this.actorRoleCode = actorRoleCode;
        this.objectResult = objectResult;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getContentId() { return contentId; }
    public Long getChecklistId() { return checklistId; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public String getActionType() { return actionType; }
    public Long getActorUserId() { return actorUserId; }
    public String getActorRoleCode() { return actorRoleCode; }
    public String getObjectResult() { return objectResult; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
