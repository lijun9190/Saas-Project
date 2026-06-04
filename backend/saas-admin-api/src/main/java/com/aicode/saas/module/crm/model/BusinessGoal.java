package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 经营目标模型，记录租户、部门或负责人的周期经营目标。
 */
@TableName("crm_business_goal")
public class BusinessGoal {
    @TableId
    private Long id;
    private Long tenantId;
    private String metricCode;
    private String periodType;
    private String periodKey;
    private String dimensionType;
    private Long departmentId;
    private Long ownerUserId;
    private Long targetValue;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public BusinessGoal() {
    }

    /**
     * 创建经营目标，周期和维度已经由服务层规范化后写入。
     */
    public BusinessGoal(Long id, Long tenantId, String metricCode, String periodType, String periodKey,
                        String dimensionType, Long departmentId, Long ownerUserId, Long targetValue,
                        Long createdBy) {
        this(id, tenantId, metricCode, periodType, periodKey, dimensionType, departmentId, ownerUserId,
                targetValue, "active", createdBy);
    }

    /**
     * 创建指定状态的经营目标，用于编辑和停用时保留历史目标状态。
     */
    public BusinessGoal(Long id, Long tenantId, String metricCode, String periodType, String periodKey,
                        String dimensionType, Long departmentId, Long ownerUserId, Long targetValue,
                        String status, Long createdBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.metricCode = metricCode;
        this.periodType = periodType;
        this.periodKey = periodKey;
        this.dimensionType = dimensionType;
        this.departmentId = departmentId;
        this.ownerUserId = ownerUserId;
        this.targetValue = targetValue;
        this.status = status == null ? "active" : status;
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getMetricCode() { return metricCode; }
    public String getPeriodType() { return periodType; }
    public String getPeriodKey() { return periodKey; }
    public String getDimensionType() { return dimensionType; }
    public Long getDepartmentId() { return departmentId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Long getTargetValue() { return targetValue; }
    public String getStatus() { return status == null ? "active" : status; }
    public Long getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
