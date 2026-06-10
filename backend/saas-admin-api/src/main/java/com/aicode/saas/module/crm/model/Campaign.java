package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 营销活动模型，保存租户站内 Campaign 的负责人、渠道、预算、状态和时间窗口。
 */
@TableName("crm_campaign")
public class Campaign {
    @TableId
    private Long id;
    private Long tenantId;
    private String campaignCode;
    private String campaignName;
    private String source;
    private String channel;
    private String batchCode;
    private Long ownerUserId;
    private Long budgetCent;
    private String budgetType;
    private String status;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String remark;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_campaign 表时由框架填充字段。
     */
    public Campaign() {
    }

    /**
     * 创建站内 Campaign，租户和创建人来自服务端登录态，预算与状态使用安全默认值。
     */
    public Campaign(Long id, Long tenantId, String campaignCode, String campaignName, Long createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignCode = campaignCode;
        this.campaignName = campaignName;
        this.createdByUserId = createdByUserId;
        this.budgetCent = 0L;
        this.budgetType = "manual";
        this.status = "draft";
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * 更新 Campaign 基础业务字段，后续服务层会先完成租户、权限和字段白名单校验。
     */
    public void updateProfile(String campaignName, String source, String channel, String batchCode, Long ownerUserId,
                              Long budgetCent, String budgetType, LocalDateTime startAt,
                              LocalDateTime endAt, String remark) {
        this.campaignName = campaignName;
        this.source = source;
        this.channel = channel;
        this.batchCode = batchCode;
        this.ownerUserId = ownerUserId;
        this.budgetCent = budgetCent == null ? 0L : budgetCent;
        this.budgetType = budgetType;
        this.startAt = startAt;
        this.endAt = endAt;
        this.remark = remark;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 切换 Campaign 状态，启停动作后续会由服务层写入审计并保持租户边界。
     */
    public void changeStatus(String status) {
        this.status = status;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getCampaignCode() { return campaignCode; }
    public String getCampaignName() { return campaignName; }
    public String getSource() { return source; }
    public String getChannel() { return channel; }
    public String getBatchCode() { return batchCode; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Long getBudgetCent() { return budgetCent; }
    public String getBudgetType() { return budgetType; }
    public String getStatus() { return status; }
    public LocalDateTime getStartAt() { return startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public String getRemark() { return remark; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
