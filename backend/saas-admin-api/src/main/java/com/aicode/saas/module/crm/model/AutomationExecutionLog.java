package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 自动化执行日志模型，记录系统自动生成跟进任务等规则的执行结果。
 */
@TableName("crm_automation_execution_log")
public class AutomationExecutionLog {
    @TableId
    private Long id;
    private Long tenantId;
    private String ruleCode;
    private String ruleName;
    private String triggerType;
    private String actionType;
    private String objectType;
    private Long objectId;
    private Long targetUserId;
    private String idempotencyKey;
    private String status;
    private Integer createdCount;
    private Integer skippedCount;
    private String detail;
    private LocalDateTime executedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询执行日志表时由框架填充字段。
     */
    public AutomationExecutionLog() {
    }

    /**
     * 创建自动化执行日志，执行结果只记录结构化数量和脱敏说明，避免写入敏感业务内容。
     */
    public AutomationExecutionLog(Long id, Long tenantId, String ruleCode, String ruleName, String triggerType,
                                  String status, Integer createdCount, Integer skippedCount, String detail,
                                  LocalDateTime executedAt) {
        this(id, tenantId, ruleCode, ruleName, triggerType, null, null, null, null, null,
                status, createdCount, skippedCount, detail, executedAt);
    }

    /**
     * 创建带动作和对象维度的自动化执行日志，供动作级幂等保护做结构化匹配。
     */
    public AutomationExecutionLog(Long id, Long tenantId, String ruleCode, String ruleName, String triggerType,
                                  String actionType, String objectType, Long objectId, Long targetUserId,
                                  String status, Integer createdCount, Integer skippedCount, String detail,
                                  LocalDateTime executedAt) {
        this(id, tenantId, ruleCode, ruleName, triggerType, actionType, objectType, objectId, targetUserId, null,
                status, createdCount, skippedCount, detail, executedAt);
    }

    /**
     * 创建带原子幂等键的自动化执行日志，窗口认领记录与最终结果复用同一行。
     */
    public AutomationExecutionLog(Long id, Long tenantId, String ruleCode, String ruleName, String triggerType,
                                  String actionType, String objectType, Long objectId, Long targetUserId,
                                  String idempotencyKey,
                                  String status, Integer createdCount, Integer skippedCount, String detail,
                                  LocalDateTime executedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.ruleCode = ruleCode;
        this.ruleName = ruleName;
        this.triggerType = triggerType;
        this.actionType = actionType;
        this.objectType = objectType;
        this.objectId = objectId;
        this.targetUserId = targetUserId;
        this.idempotencyKey = idempotencyKey;
        this.status = status;
        this.createdCount = createdCount;
        this.skippedCount = skippedCount;
        this.detail = detail;
        this.executedAt = executedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getRuleCode() { return ruleCode; }
    public String getRuleName() { return ruleName; }
    public String getTriggerType() { return triggerType; }
    public String getActionType() { return actionType; }
    public String getObjectType() { return objectType; }
    public Long getObjectId() { return objectId; }
    public Long getTargetUserId() { return targetUserId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getStatus() { return status; }
    public Integer getCreatedCount() { return createdCount; }
    public Integer getSkippedCount() { return skippedCount; }
    public String getDetail() { return detail; }
    public LocalDateTime getExecutedAt() { return executedAt; }
}
