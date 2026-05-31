package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 成员销售目标模型，记录租户内成员在指定月、季或年的个人成交金额目标。
 */
@TableName("crm_member_sales_target")
public class MemberSalesTarget {
    @TableId
    private Long id;
    private Long tenantId;
    private Long ownerUserId;
    private String targetMonth;
    private String targetPeriodType;
    private String targetPeriodKey;
    private Long targetAmountCent;
    private Long updatedBy;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询成员销售目标表时由框架填充字段。
     */
    public MemberSalesTarget() {
    }

    /**
     * 创建成员月度销售目标，租户和目标成员都必须由服务层校验后写入。
     */
    public MemberSalesTarget(Long id, Long tenantId, Long ownerUserId, String targetMonth,
                             Long targetAmountCent, Long updatedBy) {
        this(id, tenantId, ownerUserId, "month", targetMonth, targetAmountCent, updatedBy);
    }

    /**
     * 创建成员周期销售目标，周期类型和周期键由服务层规范化后写入。
     */
    public MemberSalesTarget(Long id, Long tenantId, Long ownerUserId, String targetPeriodType, String targetPeriodKey,
                             Long targetAmountCent, Long updatedBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.ownerUserId = ownerUserId;
        this.targetMonth = targetPeriodKey;
        this.targetPeriodType = targetPeriodType;
        this.targetPeriodKey = targetPeriodKey;
        this.targetAmountCent = targetAmountCent;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新目标金额和操作人，保留原租户、成员和月份以避免编辑动作改变归属。
     */
    public void updateTarget(Long targetAmountCent, Long updatedBy) {
        this.targetAmountCent = targetAmountCent;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getTargetMonth() { return targetMonth; }
    public String getTargetPeriodType() { return targetPeriodType == null ? "month" : targetPeriodType; }
    public String getTargetPeriodKey() { return targetPeriodKey == null ? targetMonth : targetPeriodKey; }
    public Long getTargetAmountCent() { return targetAmountCent; }
    public Long getUpdatedBy() { return updatedBy; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
