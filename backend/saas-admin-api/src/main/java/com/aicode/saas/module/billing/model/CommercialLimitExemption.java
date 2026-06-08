package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 商业限额豁免模型，记录平台为租户短期放行指定新增动作的原因和有效期。
 */
@TableName("billing_commercial_limit_exemption")
public class CommercialLimitExemption {
    @TableId
    private Long id;
    private Long tenantId;
    private String actionCode;
    private String entitlementCode;
    private String moduleName;
    private String reason;
    private LocalDateTime validUntil;
    private Boolean active;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询豁免表时由框架填充字段。
     */
    public CommercialLimitExemption() {
    }

    /**
     * 创建短期限额豁免，调用方已完成平台权限、原因和有效期校验。
     */
    public CommercialLimitExemption(Long id, Long tenantId, String actionCode, String entitlementCode,
                                    String moduleName, String reason, LocalDateTime validUntil,
                                    Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.actionCode = actionCode;
        this.entitlementCode = entitlementCode;
        this.moduleName = moduleName;
        this.reason = reason;
        this.validUntil = validUntil;
        this.active = true;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 判断豁免当前是否仍可使用，过期或停用的记录不能支撑新增动作放行。
     */
    public boolean isUsableFor(String actionCode, String entitlementCode, LocalDateTime now) {
        return Boolean.TRUE.equals(active)
                && validUntil != null
                && validUntil.isAfter(now)
                && (this.actionCode == null ? actionCode == null : this.actionCode.equals(actionCode))
                && (this.entitlementCode == null ? entitlementCode == null : this.entitlementCode.equals(entitlementCode));
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getActionCode() { return actionCode; }
    public String getEntitlementCode() { return entitlementCode; }
    public String getModuleName() { return moduleName; }
    public String getReason() { return reason; }
    public LocalDateTime getValidUntil() { return validUntil; }
    public Boolean getActive() { return active; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
