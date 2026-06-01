package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 拜访签到模型，保存移动 Web 提交的位置文本、经纬度、备注和附件元数据。
 */
@TableName("crm_visit_checkin")
public class VisitCheckin {
    @TableId
    private Long id;
    private Long tenantId;
    private Long visitPlanId;
    private Long customerId;
    private Long actorUserId;
    private String locationText;
    private String longitude;
    private String latitude;
    private String remark;
    private String attachmentMeta;
    private LocalDateTime checkedInAt;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public VisitCheckin() {
    }

    /**
     * 创建签到记录，签到时间为空时使用当前服务端时间。
     */
    public VisitCheckin(Long id, Long tenantId, Long visitPlanId, Long customerId, Long actorUserId,
                        String locationText, String longitude, String latitude, String remark,
                        String attachmentMeta, LocalDateTime checkedInAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.visitPlanId = visitPlanId;
        this.customerId = customerId;
        this.actorUserId = actorUserId;
        this.locationText = locationText;
        this.longitude = longitude;
        this.latitude = latitude;
        this.remark = remark;
        this.attachmentMeta = attachmentMeta;
        this.checkedInAt = checkedInAt == null ? LocalDateTime.now() : checkedInAt;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getVisitPlanId() { return visitPlanId; }
    public Long getCustomerId() { return customerId; }
    public Long getActorUserId() { return actorUserId; }
    public String getLocationText() { return locationText; }
    public String getLongitude() { return longitude; }
    public String getLatitude() { return latitude; }
    public String getRemark() { return remark; }
    public String getAttachmentMeta() { return attachmentMeta; }
    public LocalDateTime getCheckedInAt() { return checkedInAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
