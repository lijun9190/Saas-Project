package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 内部账单模型，记录平台运营使用的内部应收口径，不代表真实发票或税务凭证。
 */
@TableName("billing_internal_bill")
public class InternalBill {
    @TableId
    private Long id;
    private Long tenantId;
    private Long subscriptionId;
    private String planCode;
    private LocalDateTime periodStart;
    private LocalDateTime periodEnd;
    private int planAmountCent;
    private int discountCent;
    private int receivableAmountCent;
    private String status;
    private Long createdByUserId;
    private String remark;
    private String voidReason;
    private Long voidedByUserId;
    private LocalDateTime voidedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 billing_internal_bill 表时由框架填充字段。
     */
    public InternalBill() {
    }

    /**
     * 创建内部账单，服务层已完成租户、订阅、金额和状态校验。
     */
    public InternalBill(Long id, Long tenantId, Long subscriptionId, String planCode,
                        LocalDateTime periodStart, LocalDateTime periodEnd,
                        int planAmountCent, int discountCent, String status,
                        Long createdByUserId, String remark) {
        this.id = id;
        this.tenantId = tenantId;
        this.subscriptionId = subscriptionId;
        this.planCode = planCode;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
        this.planAmountCent = planAmountCent;
        this.discountCent = discountCent;
        this.receivableAmountCent = planAmountCent - discountCent;
        this.status = status;
        this.createdByUserId = createdByUserId;
        this.remark = remark;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 确认内部账单应收金额，只更新内部状态，不触发收款、发票或外部财务动作。
     */
    public void confirm() {
        this.status = "confirmed";
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 归档内部账单，表示平台运营完成账期跟踪，不产生真实财务归档凭证。
     */
    public void archive() {
        this.status = "archived";
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 作废内部账单并保留原因、操作者和时间，方便后续审计追溯。
     */
    public void voidWithReason(String reason, Long actorUserId) {
        this.status = "voided";
        this.voidReason = reason;
        this.voidedByUserId = actorUserId;
        this.voidedAt = LocalDateTime.now();
        this.updatedAt = this.voidedAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getSubscriptionId() { return subscriptionId; }
    public String getPlanCode() { return planCode; }
    public LocalDateTime getPeriodStart() { return periodStart; }
    public LocalDateTime getPeriodEnd() { return periodEnd; }
    public int getPlanAmountCent() { return planAmountCent; }
    public int getDiscountCent() { return discountCent; }
    public int getReceivableAmountCent() { return receivableAmountCent; }
    public String getStatus() { return status; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public String getRemark() { return remark; }
    public String getVoidReason() { return voidReason; }
    public Long getVoidedByUserId() { return voidedByUserId; }
    public LocalDateTime getVoidedAt() { return voidedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
