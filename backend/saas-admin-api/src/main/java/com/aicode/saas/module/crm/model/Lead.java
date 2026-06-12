package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 销售线索模型，表示尚未成为正式客户的潜在商机。
 */
@TableName("crm_lead")
public class Lead {
    @TableId
    private Long id;
    private Long tenantId;
    private String name;
    private String company;
    private String source;
    private String phone;
    private String email;
    private String remark;
    private String channel;
    private String campaign;
    private Long campaignId;
    private String utmSource;
    private String utmMedium;
    private String utmCampaign;
    private String utmContent;
    private String utmTerm;
    private Long queueId;
    private String queueStatus;
    private Long ownerUserId;
    private String status;
    private String nurtureStage;
    private Integer leadScore;
    private LocalDateTime slaDeadlineAt;
    private LocalDateTime firstResponseAt;
    private String invalidReason;
    private String assignmentReviewStatus;
    private Long assignmentReviewedByUserId;
    private LocalDateTime assignmentReviewedAt;
    private String assignmentReviewRemark;
    private Long convertedCustomerId;
    private LocalDateTime createdAt;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer concurrencyVersion;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_lead 表时由框架填充字段。
     */
    public Lead() {
    }

    /**
     * 创建线索并绑定租户与负责人，确保后续权限过滤和转化流程有依据。
     */
    public Lead(Long id, Long tenantId, String name, String source, Long ownerUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.source = source;
        this.ownerUserId = ownerUserId;
        this.status = "new";
        this.nurtureStage = "new";
        this.leadScore = 0;
        this.queueStatus = "unqueued";
        this.assignmentReviewStatus = "none";
        this.createdAt = LocalDateTime.now();
        this.concurrencyVersion = 1;
    }

    /**
     * 将线索标记为已转化，保留生成的客户编号方便追溯来源。
     */
    public void markConverted(Long customerId) {
        this.status = "converted";
        this.convertedCustomerId = customerId;
    }

    /**
     * 更新线索基础信息，供租户后台编辑名称和来源等可维护字段。
     */
    public void updateBasicInfo(String name, String source) {
        this.name = name;
        this.source = source;
    }

    /**
     * 更新线索联系方式，手机号和邮箱允许为空，后续重复识别会基于这些结构化字段展开。
     */
    public void updateContactInfo(String phone, String email) {
        this.phone = phone;
        this.email = email;
    }

    /**
     * 更新线索导入扩展信息，公司和备注来自受控模板，用于保留历史迁入时的背景说明。
     */
    public void updateImportProfile(String company, String remark) {
        this.company = company;
        this.remark = remark;
    }

    /**
     * 更新线索渠道归因字段，公开表单、广告投放和导入线索可复用同一归因口径。
     */
    public void updateAttribution(String channel, String campaign, String utmSource, String utmMedium,
                                  String utmCampaign, String utmContent, String utmTerm) {
        this.channel = channel;
        this.campaign = campaign;
        this.utmSource = utmSource;
        this.utmMedium = utmMedium;
        this.utmCampaign = utmCampaign;
        this.utmContent = utmContent;
        this.utmTerm = utmTerm;
    }

    /**
     * 将线索放入指定队列，后续自动分配或手动领取会基于该队列计算候选负责人。
     */
    public void enterQueue(Long queueId) {
        this.queueId = queueId;
        this.queueStatus = "queued";
        this.assignmentReviewStatus = "none";
    }

    /**
     * 标记线索已完成队列分配，保留队列编号用于后续审计解释。
     */
    public void markQueueAssigned(Long queueId) {
        this.queueId = queueId;
        this.queueStatus = "assigned";
    }

    /**
     * 标记分配结果需要经理复核，第一版只保留站内状态，不调用外部审批系统。
     */
    public void markAssignmentReviewPending(Long queueId, String remark) {
        this.queueId = queueId;
        this.queueStatus = "review_pending";
        this.assignmentReviewStatus = "pending";
        this.assignmentReviewRemark = remark;
    }

    /**
     * 记录经理复核结果，服务层负责校验复核人权限和线索租户边界。
     */
    public void reviewAssignment(String reviewStatus, Long reviewerUserId, String remark) {
        this.assignmentReviewStatus = reviewStatus;
        this.assignmentReviewedByUserId = reviewerUserId;
        this.assignmentReviewedAt = LocalDateTime.now();
        this.assignmentReviewRemark = remark;
        if ("approved".equals(reviewStatus)) {
            this.queueStatus = "assigned";
        }
    }

    /**
     * 更新结构化 Campaign 和培育字段，Campaign 文本由后端校验后的活动名称写入以兼容旧页面展示。
     */
    public void updateCampaignNurture(Long campaignId, String campaignName, String nurtureStage, Integer leadScore,
                                      LocalDateTime slaDeadlineAt, LocalDateTime firstResponseAt,
                                      String invalidReason) {
        this.campaignId = campaignId;
        if (campaignName != null) {
            this.campaign = campaignName;
        }
        this.nurtureStage = nurtureStage;
        this.leadScore = leadScore;
        this.slaDeadlineAt = slaDeadlineAt;
        this.firstResponseAt = firstResponseAt;
        this.invalidReason = invalidReason;
    }

    /**
     * 更新线索状态，普通编辑只允许在未转化状态间流转，转客户必须走独立转化接口保留审计链路。
     */
    public void changeStatus(String status) {
        this.status = status;
    }

    /**
     * 重新分配线索负责人，后续数据权限会基于新的负责人重新计算可见范围。
     */
    public void assignOwner(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getCompany() { return company; }
    public String getSource() { return source; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getRemark() { return remark; }
    public String getChannel() { return channel; }
    public String getCampaign() { return campaign; }
    public Long getCampaignId() { return campaignId; }
    public String getUtmSource() { return utmSource; }
    public String getUtmMedium() { return utmMedium; }
    public String getUtmCampaign() { return utmCampaign; }
    public String getUtmContent() { return utmContent; }
    public String getUtmTerm() { return utmTerm; }
    public Long getQueueId() { return queueId; }
    public String getQueueStatus() { return queueStatus; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getStatus() { return status; }
    public String getNurtureStage() { return nurtureStage; }
    public Integer getLeadScore() { return leadScore; }
    public LocalDateTime getSlaDeadlineAt() { return slaDeadlineAt; }
    public LocalDateTime getFirstResponseAt() { return firstResponseAt; }
    public String getInvalidReason() { return invalidReason; }
    public String getAssignmentReviewStatus() { return assignmentReviewStatus; }
    public Long getAssignmentReviewedByUserId() { return assignmentReviewedByUserId; }
    public LocalDateTime getAssignmentReviewedAt() { return assignmentReviewedAt; }
    public String getAssignmentReviewRemark() { return assignmentReviewRemark; }
    public Long getConvertedCustomerId() { return convertedCustomerId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Integer getConcurrencyVersion() { return concurrencyVersion == null ? 1 : concurrencyVersion; }
}
