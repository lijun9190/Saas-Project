package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 审批阈值规则模型，保存租户报价折扣、合同金额和审批角色配置。
 */
@TableName("crm_approval_rule")
public class ApprovalRule {
    @TableId
    private Long id;
    private Long tenantId;
    private Integer quoteDiscountThresholdRate;
    private Long contractAmountThresholdCent;
    private String approverRoleCode;
    private Long updatedBy;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ApprovalRule() {
    }

    /**
     * 创建审批阈值规则，折扣阈值使用百分比整数，合同金额使用分为单位。
     */
    public ApprovalRule(Long id, Long tenantId, Integer quoteDiscountThresholdRate,
                        Long contractAmountThresholdCent, String approverRoleCode, Long updatedBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.quoteDiscountThresholdRate = quoteDiscountThresholdRate == null ? 80 : quoteDiscountThresholdRate;
        this.contractAmountThresholdCent = contractAmountThresholdCent == null ? 0L : contractAmountThresholdCent;
        this.approverRoleCode = approverRoleCode == null ? "sales_manager" : approverRoleCode;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Integer getQuoteDiscountThresholdRate() { return quoteDiscountThresholdRate; }
    public Long getContractAmountThresholdCent() { return contractAmountThresholdCent; }
    public String getApproverRoleCode() { return approverRoleCode; }
    public Long getUpdatedBy() { return updatedBy; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
