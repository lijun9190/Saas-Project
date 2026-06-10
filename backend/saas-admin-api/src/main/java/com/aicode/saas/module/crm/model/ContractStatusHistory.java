package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 合同状态历史模型，记录合同创建、变更、续签、终止和作废的站内流转。
 */
@TableName("crm_contract_status_history")
public class ContractStatusHistory {
    @TableId
    private Long id;
    private Long tenantId;
    private Long contractId;
    private String fromStatus;
    private String toStatus;
    private Long changedByUserId;
    private String changeReason;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ContractStatusHistory() {
    }

    /**
     * 创建合同状态历史，原因由服务端根据动作和业务原因拼接。
     */
    public ContractStatusHistory(Long id, Long tenantId, Long contractId, String fromStatus, String toStatus,
                                 Long changedByUserId, String changeReason) {
        this.id = id;
        this.tenantId = tenantId;
        this.contractId = contractId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedByUserId = changedByUserId;
        this.changeReason = changeReason;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getContractId() { return contractId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public Long getChangedByUserId() { return changedByUserId; }
    public String getChangeReason() { return changeReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
