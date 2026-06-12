package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 客户模型，表示已经进入正式客户池并可持续跟进的企业客户。
 */
@TableName("crm_customer")
public class Customer {
    @TableId
    private Long id;
    private Long tenantId;
    private String customerNo;
    private String name;
    private Long ownerUserId;
    private Long parentCustomerId;
    private Long sourceLeadId;
    private String contactName;
    private String priority;
    private String industry;
    private String region;
    private String companySize;
    private String customerType;
    private String lifecycleStage;
    private String source;
    private String address;
    private String longitude;
    private String latitude;
    private LocalDateTime lastDealAt;
    private String healthStatus;
    private String publicPoolStatus;
    private String publicPoolReason;
    private LocalDateTime publicPoolRetainUntil;
    private LocalDateTime publicPoolDueAt;
    private String publicPoolReviewStatus;
    private Long publicPoolReviewedByUserId;
    private LocalDateTime publicPoolReviewedAt;
    private String publicPoolReviewRemark;
    private LocalDateTime createdAt;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer concurrencyVersion;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_customer 表时由框架填充字段。
     */
    public Customer() {
    }

    /**
     * 从线索转化为客户，继承租户、负责人和来源线索以保证业务链路完整。
     */
    public Customer(Long id, Long tenantId, String name, Long ownerUserId, Long sourceLeadId, String contactName) {
        this(id, tenantId, null, name, ownerUserId, sourceLeadId, contactName);
    }

    /**
     * 从线索或人工录入创建客户，并写入租户内唯一客户编号用于后续检索和审计。
     */
    public Customer(Long id, Long tenantId, String customerNo, String name,
                    Long ownerUserId, Long sourceLeadId, String contactName) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerNo = customerNo;
        this.name = name;
        this.ownerUserId = ownerUserId;
        this.sourceLeadId = sourceLeadId;
        this.contactName = contactName;
        this.priority = "normal";
        this.publicPoolStatus = ownerUserId == null ? "public_pool" : "owned";
        this.publicPoolReviewStatus = "none";
        this.createdAt = LocalDateTime.now();
        this.concurrencyVersion = 1;
    }

    /**
     * 更新客户基础资料，保留租户和来源线索，避免编辑动作破坏客户归属与转化追溯。
     */
    public void updateBasicInfo(String name, String contactName) {
        this.name = name;
        this.contactName = contactName;
    }

    /**
     * 更新客户优先级，优先级用于销售工作台和客户列表识别重点跟进对象。
     */
    public void updatePriority(String priority) {
        this.priority = priority;
    }

    /**
     * 更新客户经营画像字段，供列表、详情和导出使用同一份客户资料。
     */
    public void updateProfile(String industry, String region, String companySize, String customerType,
                              String lifecycleStage, String source, LocalDateTime lastDealAt,
                              String healthStatus) {
        this.industry = industry;
        this.region = region;
        this.companySize = companySize;
        this.customerType = customerType;
        this.lifecycleStage = lifecycleStage;
        this.source = source;
        this.lastDealAt = lastDealAt;
        this.healthStatus = healthStatus;
    }

    /**
     * 更新客户外勤地址字段，用于附近客户和路线清单，不依赖真实地图服务。
     */
    public void updateVisitLocation(String address, String longitude, String latitude) {
        this.address = address;
        this.longitude = longitude;
        this.latitude = latitude;
    }

    /**
     * 手动调整客户生命周期阶段，调整历史由服务层写入生命周期历史表。
     */
    public void updateLifecycleStage(String lifecycleStage) {
        this.lifecycleStage = lifecycleStage;
    }

    /**
     * 调整客户负责人，后续客户可见范围和跟进任务会基于新的负责人计算。
     */
    public void assignOwner(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    /**
     * 将客户放入公海，保留结构化原因、保留截止和复核默认状态，方便后续公海列表筛选。
     */
    public void enterPublicPool(String reason, LocalDateTime retainUntil) {
        this.ownerUserId = null;
        this.publicPoolStatus = "public_pool";
        this.publicPoolReason = reason;
        this.publicPoolRetainUntil = retainUntil;
        this.publicPoolDueAt = retainUntil;
        this.publicPoolReviewStatus = "none";
        this.publicPoolReviewedByUserId = null;
        this.publicPoolReviewedAt = null;
        this.publicPoolReviewRemark = null;
    }

    /**
     * 从公海领取客户，清理公海保留和复核字段，恢复为已分配客户状态。
     */
    public void claimPublicPool(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
        this.publicPoolStatus = "owned";
        this.publicPoolReason = null;
        this.publicPoolRetainUntil = null;
        this.publicPoolDueAt = null;
        this.publicPoolReviewStatus = "none";
        this.publicPoolReviewedByUserId = null;
        this.publicPoolReviewedAt = null;
        this.publicPoolReviewRemark = null;
    }

    /**
     * 标记客户待回收，先保留原负责人并写入到期提醒，后续人工确认后再进入公海。
     */
    public void markPublicPoolPendingRecycle(String reason, LocalDateTime dueAt) {
        this.lifecycleStage = "risk";
        this.publicPoolStatus = "pending_recycle";
        this.publicPoolReason = reason;
        this.publicPoolDueAt = dueAt;
        this.publicPoolReviewStatus = "none";
        this.publicPoolReviewRemark = null;
    }

    /**
     * 将领取动作转入经理复核占位，第一版只做站内状态留痕，不调用外部审批流。
     */
    public void markPublicPoolReviewPending(String reason, String remark) {
        this.publicPoolStatus = "review_pending";
        this.publicPoolReason = reason;
        this.publicPoolReviewStatus = "pending";
        this.publicPoolReviewRemark = remark;
        this.publicPoolDueAt = LocalDateTime.now();
    }

    /**
     * 记录公海经理复核结果，复核人权限由服务层在调用前完成校验。
     */
    public void reviewPublicPool(String reviewStatus, Long reviewerUserId, String remark) {
        this.publicPoolReviewStatus = reviewStatus;
        this.publicPoolReviewedByUserId = reviewerUserId;
        this.publicPoolReviewedAt = LocalDateTime.now();
        this.publicPoolReviewRemark = remark;
    }

    /**
     * 调整客户上级客户，用于表达母子公司或集团客户层级。
     */
    public void assignParentCustomer(Long parentCustomerId) {
        this.parentCustomerId = parentCustomerId;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getCustomerNo() { return customerNo; }
    public String getName() { return name; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Long getParentCustomerId() { return parentCustomerId; }
    public Long getSourceLeadId() { return sourceLeadId; }
    public String getContactName() { return contactName; }
    public String getPriority() { return priority; }
    public String getIndustry() { return industry; }
    public String getRegion() { return region; }
    public String getCompanySize() { return companySize; }
    public String getCustomerType() { return customerType; }
    public String getLifecycleStage() { return lifecycleStage; }
    public String getSource() { return source; }
    public String getAddress() { return address; }
    public String getLongitude() { return longitude; }
    public String getLatitude() { return latitude; }
    public LocalDateTime getLastDealAt() { return lastDealAt; }
    public String getHealthStatus() { return healthStatus; }
    public String getPublicPoolStatus() { return publicPoolStatus; }
    public String getPublicPoolReason() { return publicPoolReason; }
    public LocalDateTime getPublicPoolRetainUntil() { return publicPoolRetainUntil; }
    public LocalDateTime getPublicPoolDueAt() { return publicPoolDueAt; }
    public String getPublicPoolReviewStatus() { return publicPoolReviewStatus; }
    public Long getPublicPoolReviewedByUserId() { return publicPoolReviewedByUserId; }
    public LocalDateTime getPublicPoolReviewedAt() { return publicPoolReviewedAt; }
    public String getPublicPoolReviewRemark() { return publicPoolReviewRemark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Integer getConcurrencyVersion() { return concurrencyVersion == null ? 1 : concurrencyVersion; }
}
