package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户 CRM 设置模型，保存销售提醒阈值和月度销售目标等企业级工作台配置。
 */
@TableName("crm_tenant_setting")
public class TenantCrmSetting {
    @TableId
    private Long id;
    private Long tenantId;
    private Integer staleCustomerDays;
    private Long monthlySalesGoalCent;
    private Integer dueSoonTaskHours;
    private Integer opportunityCloseReminderDays;
    private Integer customerPriorityScoreWeight;
    private Integer customerUnfollowedScoreWeight;
    private Integer customerOpportunityScoreWeight;
    private Long updatedBy;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_tenant_setting 表时由框架填充字段。
     */
    public TenantCrmSetting() {
    }

    /**
     * 创建租户 CRM 设置，缺省值由服务层传入，保证新租户不会破坏既有 30 天提醒口径。
     */
    public TenantCrmSetting(Long id, Long tenantId, Integer staleCustomerDays,
                            Long monthlySalesGoalCent, Long updatedBy) {
        this(id, tenantId, staleCustomerDays, monthlySalesGoalCent, 24, 7, 65, 20, 35, updatedBy);
    }

    /**
     * 创建租户 CRM 设置，提醒规则字段由服务层完成范围校验后写入。
     */
    public TenantCrmSetting(Long id, Long tenantId, Integer staleCustomerDays,
                            Long monthlySalesGoalCent, Integer dueSoonTaskHours,
                            Integer opportunityCloseReminderDays, Long updatedBy) {
        this(id, tenantId, staleCustomerDays, monthlySalesGoalCent, dueSoonTaskHours,
                opportunityCloseReminderDays, 65, 20, 35, updatedBy);
    }

    /**
     * 创建租户 CRM 设置，提醒规则和客户评分权重都由服务层完成范围校验后写入。
     */
    public TenantCrmSetting(Long id, Long tenantId, Integer staleCustomerDays,
                            Long monthlySalesGoalCent, Integer dueSoonTaskHours,
                            Integer opportunityCloseReminderDays, Integer customerPriorityScoreWeight,
                            Integer customerUnfollowedScoreWeight, Integer customerOpportunityScoreWeight,
                            Long updatedBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.staleCustomerDays = staleCustomerDays;
        this.monthlySalesGoalCent = monthlySalesGoalCent;
        this.dueSoonTaskHours = dueSoonTaskHours;
        this.opportunityCloseReminderDays = opportunityCloseReminderDays;
        this.customerPriorityScoreWeight = customerPriorityScoreWeight;
        this.customerUnfollowedScoreWeight = customerUnfollowedScoreWeight;
        this.customerOpportunityScoreWeight = customerOpportunityScoreWeight;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新工作台配置，阈值和目标金额都已经由服务层完成范围校验。
     */
    public void updateSettings(Integer staleCustomerDays, Long monthlySalesGoalCent, Long updatedBy) {
        updateSettings(staleCustomerDays, monthlySalesGoalCent, this.dueSoonTaskHours,
                this.opportunityCloseReminderDays, this.customerPriorityScoreWeight,
                this.customerUnfollowedScoreWeight, this.customerOpportunityScoreWeight, updatedBy);
    }

    /**
     * 更新提醒规则和目标配置，所有参数都已经由服务层校验，避免模型层承载请求解析逻辑。
     */
    public void updateSettings(Integer staleCustomerDays, Long monthlySalesGoalCent,
                               Integer dueSoonTaskHours, Integer opportunityCloseReminderDays,
                               Long updatedBy) {
        updateSettings(staleCustomerDays, monthlySalesGoalCent, dueSoonTaskHours,
                opportunityCloseReminderDays, this.customerPriorityScoreWeight,
                this.customerUnfollowedScoreWeight, this.customerOpportunityScoreWeight, updatedBy);
    }

    /**
     * 更新提醒规则、目标配置和客户评分权重，所有参数都已经由服务层校验。
     */
    public void updateSettings(Integer staleCustomerDays, Long monthlySalesGoalCent,
                               Integer dueSoonTaskHours, Integer opportunityCloseReminderDays,
                               Integer customerPriorityScoreWeight, Integer customerUnfollowedScoreWeight,
                               Integer customerOpportunityScoreWeight, Long updatedBy) {
        this.staleCustomerDays = staleCustomerDays;
        this.monthlySalesGoalCent = monthlySalesGoalCent;
        this.dueSoonTaskHours = dueSoonTaskHours;
        this.opportunityCloseReminderDays = opportunityCloseReminderDays;
        this.customerPriorityScoreWeight = customerPriorityScoreWeight;
        this.customerUnfollowedScoreWeight = customerUnfollowedScoreWeight;
        this.customerOpportunityScoreWeight = customerOpportunityScoreWeight;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Integer getStaleCustomerDays() { return staleCustomerDays; }
    public Long getMonthlySalesGoalCent() { return monthlySalesGoalCent; }
    public Integer getDueSoonTaskHours() { return dueSoonTaskHours; }
    public Integer getOpportunityCloseReminderDays() { return opportunityCloseReminderDays; }
    public Integer getCustomerPriorityScoreWeight() { return customerPriorityScoreWeight; }
    public Integer getCustomerUnfollowedScoreWeight() { return customerUnfollowedScoreWeight; }
    public Integer getCustomerOpportunityScoreWeight() { return customerOpportunityScoreWeight; }
    public Long getUpdatedBy() { return updatedBy; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
