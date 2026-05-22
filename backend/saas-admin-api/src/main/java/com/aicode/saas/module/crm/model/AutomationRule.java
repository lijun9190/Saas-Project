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
    private String actionType;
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
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.triggerType = triggerType;
        this.actionType = actionType;
        this.status = "active";
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getTriggerType() { return triggerType; }
    public String getActionType() { return actionType; }
    public String getStatus() { return status; }
    public Long getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
