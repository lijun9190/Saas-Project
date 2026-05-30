package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户输单原因模型，保存企业可复用的输单归因选项。
 */
@TableName("crm_loss_reason")
public class LossReason {
    @TableId
    private Long id;
    private Long tenantId;
    private String reasonCode;
    private String reasonName;
    private Integer sortOrder;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public LossReason() {
    }

    /**
     * 创建输单原因，租户边界由服务端保存流程配置时统一注入。
     */
    public LossReason(Long id, Long tenantId, String reasonCode, String reasonName,
                      Integer sortOrder, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.reasonCode = reasonCode;
        this.reasonName = reasonName;
        this.sortOrder = sortOrder;
        this.status = status;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getReasonCode() { return reasonCode; }
    public String getReasonName() { return reasonName; }
    public Integer getSortOrder() { return sortOrder; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
