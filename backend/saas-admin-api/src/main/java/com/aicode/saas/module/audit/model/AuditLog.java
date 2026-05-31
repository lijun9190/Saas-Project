package com.aicode.saas.module.audit.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 审计日志模型，记录关键业务动作的操作者、目标对象和业务说明。
 */
@TableName("audit_log")
public class AuditLog {
    @TableId
    private Long id;
    private Long tenantId;
    private Long actorUserId;
    private String action;
    private String objectType;
    private Long objectId;
    private String riskLevel;
    private String detail;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 audit_log 表时由框架填充字段。
     */
    public AuditLog() {
    }

    /**
     * 创建审计日志，用于追踪权限变更、套餐调整、支付开通和 CRM 核心动作。
     */
    public AuditLog(Long id, Long tenantId, Long actorUserId, String action, String detail) {
        this.id = id;
        this.tenantId = tenantId;
        this.actorUserId = actorUserId;
        this.action = action;
        this.riskLevel = "normal";
        this.detail = detail;
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 标记审计对象和风险等级，便于高风险动作按客户、商机、合同等对象筛选追踪。
     */
    public void markObject(String objectType, Long objectId, String riskLevel) {
        this.objectType = objectType;
        this.objectId = objectId;
        this.riskLevel = riskLevel == null || riskLevel.trim().isEmpty() ? "normal" : riskLevel.trim();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getActorUserId() { return actorUserId; }
    public String getAction() { return action; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public String getRiskLevel() { return riskLevel == null ? "normal" : riskLevel; }
    public String getDetail() { return detail; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
