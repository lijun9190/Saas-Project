package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 线索跟进记录模型，记录销售人员对当前租户线索的每次沟通和推进内容。
 */
@TableName("crm_lead_follow_record")
public class LeadFollowRecord {
    @TableId
    private Long id;
    private Long tenantId;
    private Long leadId;
    private Long actorUserId;
    private String followType;
    private String content;
    private LocalDateTime followedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_lead_follow_record 表时由框架填充字段。
     */
    public LeadFollowRecord() {
    }

    /**
     * 创建线索跟进记录，租户、线索和操作者均由服务端可信上下文填充。
     */
    public LeadFollowRecord(Long id, Long tenantId, Long leadId, Long actorUserId, String followType, String content) {
        this.id = id;
        this.tenantId = tenantId;
        this.leadId = leadId;
        this.actorUserId = actorUserId;
        this.followType = followType;
        this.content = content;
        this.followedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getLeadId() { return leadId; }
    public Long getActorUserId() { return actorUserId; }
    public String getFollowType() { return followType; }
    public String getContent() { return content; }
    public LocalDateTime getFollowedAt() { return followedAt; }
}
