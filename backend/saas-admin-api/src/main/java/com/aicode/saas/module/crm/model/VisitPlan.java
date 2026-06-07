package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 拜访计划模型，记录销售外勤拜访的客户、联系人、负责人、计划时间和当前状态。
 */
@TableName("crm_visit_plan")
public class VisitPlan {
    @TableId
    private Long id;
    private Long tenantId;
    private String visitNo;
    private Long customerId;
    private Long contactId;
    private Long ownerUserId;
    private LocalDateTime plannedAt;
    private String purpose;
    private String visitStatus;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public VisitPlan() {
    }

    /**
     * 创建拜访计划，初始状态由服务层传入，便于后续签到和完成动作推进状态。
     */
    public VisitPlan(Long id, Long tenantId, Long customerId, Long contactId, Long ownerUserId,
                     LocalDateTime plannedAt, String purpose, String visitStatus, Long createdByUserId) {
        this(id, tenantId, null, customerId, contactId, ownerUserId, plannedAt, purpose, visitStatus, createdByUserId);
    }

    /**
     * 创建拜访计划并写入租户内唯一拜访编号，方便移动端和客户 360 页面定位计划。
     */
    public VisitPlan(Long id, Long tenantId, String visitNo, Long customerId, Long contactId, Long ownerUserId,
                     LocalDateTime plannedAt, String purpose, String visitStatus, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.visitNo = visitNo;
        this.customerId = customerId;
        this.contactId = contactId;
        this.ownerUserId = ownerUserId;
        this.plannedAt = plannedAt;
        this.purpose = purpose;
        this.visitStatus = visitStatus;
        this.createdByUserId = createdByUserId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 标记计划已签到，避免移动端重复签到后仍显示待拜访。
     */
    public void markCheckedIn() {
        this.visitStatus = "checked_in";
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getVisitNo() { return visitNo; }
    public Long getCustomerId() { return customerId; }
    public Long getContactId() { return contactId; }
    public Long getOwnerUserId() { return ownerUserId; }
    public LocalDateTime getPlannedAt() { return plannedAt; }
    public String getPurpose() { return purpose; }
    public String getVisitStatus() { return visitStatus; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
