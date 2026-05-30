package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户功能使用事件模型，记录平台侧可统计的非敏感功能使用次数。
 */
@TableName("platform_usage_event")
public class UsageEvent {
    @TableId
    private Long id;
    private Long tenantId;
    private String featureCode;
    private Integer usageCount;
    private LocalDateTime occurredAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public UsageEvent() {
    }

    /**
     * 创建功能使用事件，只记录功能编码和次数，不保存业务对象敏感内容。
     */
    public UsageEvent(Long id, Long tenantId, String featureCode, Integer usageCount, LocalDateTime occurredAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.featureCode = featureCode;
        this.usageCount = usageCount;
        this.occurredAt = occurredAt == null ? LocalDateTime.now() : occurredAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getFeatureCode() { return featureCode; }
    public Integer getUsageCount() { return usageCount; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
}
