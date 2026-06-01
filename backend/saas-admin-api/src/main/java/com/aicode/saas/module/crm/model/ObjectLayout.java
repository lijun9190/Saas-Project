package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 对象布局模型，保存字段分组、排序、显隐和只读配置。
 */
@TableName("crm_object_layout")
public class ObjectLayout {
    @TableId
    private Long id;
    private Long tenantId;
    private String objectType;
    private String layoutName;
    private String fieldGroups;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ObjectLayout() {
    }

    /**
     * 创建对象布局，布局 JSON 由服务端按对象白名单保存，前端按原文渲染。
     */
    public ObjectLayout(Long id, Long tenantId, String objectType, String layoutName,
                        String fieldGroups, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.objectType = objectType;
        this.layoutName = layoutName;
        this.fieldGroups = fieldGroups;
        this.status = status == null ? "active" : status;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getObjectType() { return objectType; }
    public String getLayoutName() { return layoutName; }
    public String getFieldGroups() { return fieldGroups; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
