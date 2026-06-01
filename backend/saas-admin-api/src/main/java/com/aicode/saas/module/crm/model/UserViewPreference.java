package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 用户列表视图偏好模型，保存个人常用筛选条件和列显示配置。
 */
@TableName("crm_user_view_preference")
public class UserViewPreference {
    @TableId
    private Long id;
    private Long tenantId;
    private Long userId;
    private String objectType;
    private String viewName;
    private String filterConfig;
    private String columnConfig;
    private String sortConfig;
    private String columnWidthConfig;
    private Boolean shared;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public UserViewPreference() {
    }

    /**
     * 创建用户视图偏好，租户、用户、对象类型和视图名共同限定个人配置。
     */
    public UserViewPreference(Long id, Long tenantId, Long userId, String objectType, String viewName,
                              String filterConfig, String columnConfig) {
        this(id, tenantId, userId, objectType, viewName, filterConfig, columnConfig, null, null, false);
    }

    /**
     * 创建增强列表视图偏好，保存列宽、排序和团队共享状态。
     */
    public UserViewPreference(Long id, Long tenantId, Long userId, String objectType, String viewName,
                              String filterConfig, String columnConfig, String sortConfig,
                              String columnWidthConfig, Boolean shared) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.objectType = objectType;
        this.viewName = viewName;
        this.filterConfig = filterConfig;
        this.columnConfig = columnConfig;
        this.sortConfig = sortConfig;
        this.columnWidthConfig = columnWidthConfig;
        this.shared = Boolean.TRUE.equals(shared);
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getUserId() { return userId; }
    public String getObjectType() { return objectType; }
    public String getViewName() { return viewName; }
    public String getFilterConfig() { return filterConfig; }
    public String getColumnConfig() { return columnConfig; }
    public String getSortConfig() { return sortConfig; }
    public String getColumnWidthConfig() { return columnWidthConfig; }
    public Boolean getShared() { return shared; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
