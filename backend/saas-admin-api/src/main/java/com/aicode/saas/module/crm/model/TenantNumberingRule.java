package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户自动编号规则模型，保存受控 CRM 对象的前缀、日期片段和递增序列。
 */
@TableName("crm_tenant_numbering_rule")
public class TenantNumberingRule {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String prefix;
    private String datePattern;
    private Integer sequenceValue;
    private Integer minWidth;
    private Boolean enabled;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantNumberingRule() {
    }

    /**
     * 创建租户编号规则，序列值表示已使用的最大序列，生成下一个编号时会先递增。
     */
    public TenantNumberingRule(Long id, Long tenantId, String objectType, String prefix,
                               String datePattern, Integer sequenceValue, Integer minWidth, Boolean enabled) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.prefix = prefix;
        this.datePattern = datePattern;
        this.sequenceValue = sequenceValue == null || sequenceValue < 0 ? 0 : sequenceValue;
        this.minWidth = minWidth == null || minWidth <= 0 ? 4 : minWidth;
        this.enabled = enabled == null || enabled;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新规则主体字段，保留租户和对象类型唯一边界，只调整后续生成口径。
     */
    public void changeRule(String prefix, String datePattern, Integer sequenceValue,
                           Integer minWidth, Boolean enabled) {
        this.prefix = prefix;
        this.datePattern = datePattern;
        if (sequenceValue != null) {
            this.sequenceValue = Math.max(sequenceValue, 0);
        }
        this.minWidth = minWidth == null || minWidth <= 0 ? 4 : minWidth;
        this.enabled = enabled == null || enabled;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 递增并返回本次使用的序列值，调用方负责在同一事务内写回规则表。
     */
    public int incrementSequence() {
        this.sequenceValue = getSequenceValue() + 1;
        this.updatedAt = LocalDateTime.now();
        return this.sequenceValue;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getPrefix() { return prefix; }
    public String getDatePattern() { return datePattern; }
    public Integer getSequenceValue() { return sequenceValue == null || sequenceValue < 0 ? 0 : sequenceValue; }
    public Integer getMinWidth() { return minWidth == null || minWidth <= 0 ? 4 : minWidth; }
    public Boolean getEnabled() { return enabled == null || enabled; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
