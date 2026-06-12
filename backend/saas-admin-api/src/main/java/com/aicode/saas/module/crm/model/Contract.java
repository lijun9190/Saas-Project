package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * CRM 合同记录模型，保存赢单后的合同编号、金额、周期和状态。
 */
@TableName("crm_contract")
public class Contract {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long opportunityId;
    private Long quoteId;
    private String contractNo;
    private String contractName;
    private String contractType;
    private Long amountCent;
    private LocalDate signedDate;
    private LocalDate effectiveDate;
    private LocalDate expireDate;
    private String contractStatus;
    private Integer versionNo;
    private Long sourceContractId;
    private String changeType;
    private String changeReason;
    private String terminateReason;
    private String voidReason;
    private String approvalStatus;
    private String attachmentTemplateCode;
    private Long ownerUserId;
    private String remark;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer concurrencyVersion;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public Contract() {
    }

    /**
     * 创建合同记录，合同不触发真实收款，仅作为 CRM 经营对象保存。
     */
    public Contract(Long id, Long tenantId, Long customerId, Long opportunityId, Long quoteId,
                    String contractNo, String contractName, Long amountCent, LocalDate signedDate,
                    LocalDate effectiveDate, LocalDate expireDate, String contractStatus, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.opportunityId = opportunityId;
        this.quoteId = quoteId;
        this.contractNo = contractNo;
        this.contractName = contractName;
        this.ownerUserId = createdByUserId;
        this.amountCent = amountCent == null ? 0L : amountCent;
        this.signedDate = signedDate;
        this.effectiveDate = effectiveDate;
        this.expireDate = expireDate;
        this.contractStatus = contractStatus;
        this.versionNo = 1;
        this.approvalStatus = "pending_approval".equals(contractStatus) ? "pending" : "approved";
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
        this.concurrencyVersion = 1;
    }

    /**
     * 创建合同版本记录，变更、续签和模板字段只用于站内 CRM 追溯。
     */
    public Contract(Long id, Long tenantId, Long customerId, Long opportunityId, Long quoteId,
                    String contractNo, String contractName, Long amountCent, LocalDate signedDate,
                    LocalDate effectiveDate, LocalDate expireDate, String contractStatus, Long createdByUserId,
                    Integer versionNo, Long sourceContractId, String changeType, String changeReason,
                    String terminateReason, String approvalStatus, String attachmentTemplateCode) {
        this(id, tenantId, customerId, opportunityId, quoteId, contractNo, contractName, amountCent,
                signedDate, effectiveDate, expireDate, contractStatus, createdByUserId);
        this.versionNo = versionNo == null ? 1 : versionNo;
        this.sourceContractId = sourceContractId;
        this.changeType = changeType;
        this.changeReason = changeReason;
        this.terminateReason = terminateReason;
        this.approvalStatus = approvalStatus == null ? this.approvalStatus : approvalStatus;
        this.attachmentTemplateCode = attachmentTemplateCode;
    }

    /**
     * 更新导入合同画像字段，合同类型、负责人和备注均来自受控导入模板。
     */
    public void updateImportProfile(String contractType, Long ownerUserId, String remark) {
        this.contractType = contractType;
        this.ownerUserId = ownerUserId == null ? this.createdByUserId : ownerUserId;
        this.remark = remark;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getOpportunityId() { return opportunityId; }
    public Long getQuoteId() { return quoteId; }
    public String getContractNo() { return contractNo; }
    public String getContractName() { return contractName; }
    public String getContractType() { return contractType; }
    public Long getAmountCent() { return amountCent; }
    public LocalDate getSignedDate() { return signedDate; }
    public LocalDate getEffectiveDate() { return effectiveDate; }
    public LocalDate getExpireDate() { return expireDate; }
    public String getContractStatus() { return contractStatus; }
    public Integer getVersionNo() { return versionNo; }
    public Long getSourceContractId() { return sourceContractId; }
    public String getChangeType() { return changeType; }
    public String getChangeReason() { return changeReason; }
    public String getTerminateReason() { return terminateReason; }
    public String getVoidReason() { return voidReason; }
    public String getApprovalStatus() { return approvalStatus; }
    public String getAttachmentTemplateCode() { return attachmentTemplateCode; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getRemark() { return remark; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Integer getConcurrencyVersion() { return concurrencyVersion == null ? 1 : concurrencyVersion; }
}
