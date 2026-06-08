package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 套餐权益定义模型，记录平台为每个套餐维护的功能、数量和用量权益。
 */
@TableName("billing_plan_entitlement")
public class PlanEntitlementDefinition {
    @TableId
    private Long id;
    private String planCode;
    private String entitlementCode;
    private String entitlementName;
    private String entitlementType;
    private boolean enabled;
    private Integer limitValue;
    private String unit;
    private boolean allowOverage;
    private int displayOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询套餐权益定义时由框架填充字段。
     */
    public PlanEntitlementDefinition() {
    }

    /**
     * 创建套餐权益定义，平台维护套餐权益时用该实体统一落库和返回只读摘要。
     */
    public PlanEntitlementDefinition(Long id, String planCode, String entitlementCode, String entitlementName,
                                     String entitlementType, boolean enabled, Integer limitValue, String unit,
                                     boolean allowOverage, int displayOrder) {
        this.id = id;
        this.planCode = planCode;
        this.entitlementCode = entitlementCode;
        this.entitlementName = entitlementName;
        this.entitlementType = entitlementType;
        this.enabled = enabled;
        this.limitValue = limitValue;
        this.unit = unit;
        this.allowOverage = allowOverage;
        this.displayOrder = displayOrder;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新权益定义字段，保留主键和套餐编码不变，避免平台误把历史权益移动到其他套餐。
     */
    public void updateDefinition(String entitlementName, String entitlementType, boolean enabled,
                                 Integer limitValue, String unit, boolean allowOverage, int displayOrder) {
        this.entitlementName = entitlementName;
        this.entitlementType = entitlementType;
        this.enabled = enabled;
        this.limitValue = limitValue;
        this.unit = unit;
        this.allowOverage = allowOverage;
        this.displayOrder = displayOrder;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getPlanCode() { return planCode; }
    public String getEntitlementCode() { return entitlementCode; }
    public String getEntitlementName() { return entitlementName; }
    public String getEntitlementType() { return entitlementType; }
    public boolean isEnabled() { return enabled; }
    public boolean getEnabled() { return enabled; }
    public Integer getLimitValue() { return limitValue; }
    public String getUnit() { return unit; }
    public boolean isAllowOverage() { return allowOverage; }
    public boolean getAllowOverage() { return allowOverage; }
    public int getDisplayOrder() { return displayOrder; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
