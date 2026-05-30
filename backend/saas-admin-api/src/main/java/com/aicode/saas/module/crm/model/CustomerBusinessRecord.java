package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 客户业务记录模型，保存客户合同或长期服务记录的金额、周期、状态和关联商机。
 */
@TableName("crm_customer_business_record")
public class CustomerBusinessRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private Long opportunityId;
    private String recordName;
    private Long amountCent;
    private String recordStatus;
    private LocalDate startDate;
    private LocalDate endDate;
    private Long createdByUserId;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询客户业务记录时由框架填充字段。
     */
    public CustomerBusinessRecord() {
    }

    /**
     * 创建客户业务记录，租户、客户和创建人必须来自服务端已校验上下文。
     */
    public CustomerBusinessRecord(Long id, Long tenantId, Long customerId, Long opportunityId,
                                  String recordName, Long amountCent, String recordStatus,
                                  LocalDate startDate, LocalDate endDate, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.opportunityId = opportunityId;
        this.recordName = recordName;
        this.amountCent = amountCent == null ? 0L : amountCent;
        this.recordStatus = recordStatus;
        this.startDate = startDate;
        this.endDate = endDate;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public Long getOpportunityId() { return opportunityId; }
    public String getRecordName() { return recordName; }
    public Long getAmountCent() { return amountCent; }
    public String getRecordStatus() { return recordStatus; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
