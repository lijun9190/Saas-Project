package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 工单 SLA 规则模型，按优先级配置响应和解决时限。
 */
@TableName("crm_ticket_sla_rule")
public class TicketSlaRule {
    @TableId
    private Long id;
    private Long tenantId;
    private String priority;
    private Integer firstResponseHours;
    private Integer resolveHours;
    private Long updatedBy;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TicketSlaRule() {
    }

    /**
     * 创建工单 SLA 规则，响应和解决时限均以小时为单位。
     */
    public TicketSlaRule(Long id, Long tenantId, String priority, Integer firstResponseHours,
                         Integer resolveHours, Long updatedBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.priority = priority;
        this.firstResponseHours = firstResponseHours == null ? 4 : firstResponseHours;
        this.resolveHours = resolveHours == null ? 48 : resolveHours;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getPriority() { return priority; }
    public Integer getFirstResponseHours() { return firstResponseHours; }
    public Integer getResolveHours() { return resolveHours; }
    public Long getUpdatedBy() { return updatedBy; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
