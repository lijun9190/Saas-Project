package com.aicode.saas.module.tenant.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 试点发布回归清单项模型，按租户、版本和清单项记录检查状态与失败关联问题。
 */
@TableName("platform_pilot_regression_checklist_item")
public class PilotRegressionChecklistItem {
    @TableId
    private Long id;
    private Long tenantId;
    private String versionNo;
    private String checklistItem;
    private String itemName;
    private String status;
    private String remark;
    private Long linkedIssueId;
    private Long checkedByUserId;
    private LocalDateTime checkedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public PilotRegressionChecklistItem() {
    }

    /**
     * 创建待检查的回归清单项，后续由平台运营更新状态和备注。
     */
    public PilotRegressionChecklistItem(Long id, Long tenantId, String versionNo,
                                        String checklistItem, String itemName) {
        LocalDateTime now = LocalDateTime.now();
        this.id = id;
        this.tenantId = tenantId;
        this.versionNo = versionNo;
        this.checklistItem = checklistItem;
        this.itemName = itemName;
        this.status = "pending";
        this.remark = "";
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 更新回归清单项状态，失败项必须由服务层提前校验关联问题。
     */
    public void updateStatus(String status, String remark, Long linkedIssueId, Long checkedByUserId) {
        LocalDateTime now = LocalDateTime.now();
        this.status = status;
        this.remark = remark == null ? "" : remark;
        this.linkedIssueId = linkedIssueId;
        this.checkedByUserId = checkedByUserId;
        this.checkedAt = now;
        this.updatedAt = now;
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }

    /**
     * 返回清单项主键。
     */
    public Long getId() { return id; }

    /**
     * 返回租户编号。
     */
    public Long getTenantId() { return tenantId; }

    /**
     * 返回试点版本号。
     */
    public String getVersionNo() { return versionNo; }

    /**
     * 返回回归清单项编码。
     */
    public String getChecklistItem() { return checklistItem; }

    /**
     * 返回回归清单项名称。
     */
    public String getItemName() { return itemName; }

    /**
     * 返回检查状态。
     */
    public String getStatus() { return status; }

    /**
     * 返回检查备注。
     */
    public String getRemark() { return remark; }

    /**
     * 返回失败项关联问题编号。
     */
    public Long getLinkedIssueId() { return linkedIssueId; }

    /**
     * 返回检查人用户编号。
     */
    public Long getCheckedByUserId() { return checkedByUserId; }

    /**
     * 返回检查时间。
     */
    public LocalDateTime getCheckedAt() { return checkedAt; }

    /**
     * 返回记录创建时间。
     */
    public LocalDateTime getCreatedAt() { return createdAt; }

    /**
     * 返回记录更新时间。
     */
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
