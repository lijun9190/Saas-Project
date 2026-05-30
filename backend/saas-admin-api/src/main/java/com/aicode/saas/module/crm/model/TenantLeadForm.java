package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户公开线索表单模型，保存公开提交 key、默认来源和默认负责人策略。
 */
@TableName("crm_tenant_lead_form")
public class TenantLeadForm {
    @TableId
    private Long id;
    private Long tenantId;
    private String formKey;
    private String defaultSource;
    private String ownerStrategy;
    private Long defaultOwnerUserId;
    private String status;
    private LocalDateTime createdAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public TenantLeadForm() {
    }

    /**
     * 创建公开表单配置，表单 key 必须由服务端生成并绑定唯一租户。
     */
    public TenantLeadForm(Long id, Long tenantId, String formKey, String defaultSource,
                          String ownerStrategy, Long defaultOwnerUserId, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.formKey = formKey;
        this.defaultSource = defaultSource;
        this.ownerStrategy = ownerStrategy;
        this.defaultOwnerUserId = defaultOwnerUserId;
        this.status = status == null ? "active" : status;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getFormKey() { return formKey; }
    public String getDefaultSource() { return defaultSource; }
    public String getOwnerStrategy() { return ownerStrategy; }
    public Long getDefaultOwnerUserId() { return defaultOwnerUserId; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
