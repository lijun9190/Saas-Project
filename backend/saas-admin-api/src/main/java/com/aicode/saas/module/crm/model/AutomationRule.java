package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 自动化规则模型，表示租户用户可配置的销售流程自动化，不包含系统内置任务规则。
 */
@TableName("crm_automation_rule")
public class AutomationRule {
    @TableId
    private Long id;
    private Long tenantId;
    private String name;
    private String triggerType;
    private String triggerConfig;
    private String conditionConfig;
    private String actionType;
    private String actionConfig;
    private Boolean enabled;
    private Integer priority;
    private String repeatProtectKey;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询自动化规则表时由框架填充字段。
     */
    public AutomationRule() {
    }

    /**
     * 创建租户自定义自动化规则，租户和创建人均由服务端登录态决定。
     */
    public AutomationRule(Long id, Long tenantId, String name, String triggerType,
                          String actionType, Long createdBy) {
        this(id, tenantId, name, triggerType, null, null, actionType, null,
                true, 100, null, createdBy);
    }

    /**
     * 创建结构化租户自动化规则，将触发、条件、动作和重复保护配置一并持久化供执行器使用。
     */
    public AutomationRule(Long id, Long tenantId, String name, String triggerType,
                          String triggerConfig, String conditionConfig, String actionType,
                          String actionConfig, Boolean enabled, Integer priority,
                          String repeatProtectKey, Long createdBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.triggerType = triggerType;
        this.triggerConfig = triggerConfig;
        this.conditionConfig = conditionConfig;
        this.actionType = actionType;
        this.actionConfig = actionConfig;
        this.enabled = enabled == null ? Boolean.TRUE : enabled;
        this.priority = priority == null ? 100 : priority;
        this.repeatProtectKey = repeatProtectKey;
        this.status = "active";
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getTriggerType() { return triggerType; }
    public String getTriggerConfig() { return triggerConfig; }
    public String getConditionConfig() { return conditionConfig; }
    public String getActionType() { return actionType; }
    public String getActionConfig() { return actionConfig; }
    public Boolean getEnabled() { return enabled; }
    public Integer getPriority() { return priority; }
    public String getRepeatProtectKey() { return repeatProtectKey; }
    public String getStatus() { return status; }
    public Long getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 调整自动化规则启停状态，状态切换只影响后续执行，不删除历史执行日志。
     */
    public void changeEnabled(Boolean enabled) {
        this.enabled = enabled == null ? Boolean.TRUE : enabled;
    }
}
