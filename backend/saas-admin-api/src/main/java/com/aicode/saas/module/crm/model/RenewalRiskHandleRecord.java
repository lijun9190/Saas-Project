package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 续约风险处理记录模型，按客户和风险窗口保存人工处理状态。
 */
@TableName("crm_renewal_risk_handle_record")
public class RenewalRiskHandleRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String riskWindowKey;
    private String riskLevel;
    private String status;
    private Long handledByUserId;
    private LocalDateTime handledAt;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public RenewalRiskHandleRecord() {
    }

    /**
     * 创建风险处理记录，同一风险窗口内后续状态变化会更新同一条记录。
     */
    public RenewalRiskHandleRecord(Long id, Long tenantId, Long customerId, String riskWindowKey,
                                   String riskLevel, String status, Long handledByUserId, String remark) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.riskWindowKey = riskWindowKey;
        this.riskLevel = riskLevel;
        this.status = status;
        this.handledByUserId = handledByUserId;
        this.handledAt = LocalDateTime.now();
        this.remark = remark;
        this.createdAt = this.handledAt;
        this.updatedAt = this.handledAt;
    }

    /**
     * 更新处理状态，保留同一客户同一风险窗口的连续处理轨迹。
     */
    public void updateStatus(String status, Long handledByUserId, String remark) {
        this.status = status;
        this.handledByUserId = handledByUserId;
        this.handledAt = LocalDateTime.now();
        this.remark = remark;
        this.updatedAt = this.handledAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getRiskWindowKey() { return riskWindowKey; }
    public String getRiskLevel() { return riskLevel; }
    public String getStatus() { return status; }
    public Long getHandledByUserId() { return handledByUserId; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public String getRemark() { return remark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
