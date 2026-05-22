package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 权益使用记录，按租户、功能和自然月累计商业权益消耗次数。
 */
@TableName("billing_entitlement_usage")
public class EntitlementUsage {
    @TableId
    private Long id;
    private Long tenantId;
    private String featureCode;
    private String periodMonth;
    private int usedCount;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询权益使用记录时由框架填充字段。
     */
    public EntitlementUsage() {
    }

    /**
     * 创建指定租户、功能和月份的权益使用记录，初始次数由调用方传入。
     */
    public EntitlementUsage(Long id, Long tenantId, String featureCode, String periodMonth, int usedCount) {
        this.id = id;
        this.tenantId = tenantId;
        this.featureCode = featureCode;
        this.periodMonth = periodMonth;
        this.usedCount = usedCount;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 增加权益使用次数，导出等按次权益成功消费时调用。
     */
    public void increase(int delta) {
        this.usedCount += delta;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getFeatureCode() { return featureCode; }
    public String getPeriodMonth() { return periodMonth; }
    public int getUsedCount() { return usedCount; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
