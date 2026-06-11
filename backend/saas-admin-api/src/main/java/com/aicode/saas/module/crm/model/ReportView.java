package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 报表视图模型，保存用户报表筛选、字段偏好、图表、分组和排序配置。
 */
@TableName("crm_report_view")
public class ReportView {
    @TableId
    private Long id;
    private Long tenantId;
    private Long userId;
    private String viewName;
    private String reportType;
    private String chartType;
    private String filterConfig;
    private String groupConfig;
    private String sortConfig;
    private String fieldConfig;
    private String dimensionConfig;
    private String metricConfig;
    private String columnConfig;
    private String shareScope;
    private Boolean defaultView;
    private Long copiedFromViewId;
    private Boolean shared;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ReportView() {
    }

    /**
     * 创建报表视图，shared 为 true 时同租户成员可读取。
     */
    public ReportView(Long id, Long tenantId, Long userId, String viewName, String reportType,
                      String chartType, String filterConfig, String groupConfig, String sortConfig,
                      Boolean shared) {
        this(id, tenantId, userId, viewName, reportType, chartType, filterConfig, groupConfig, sortConfig,
                "{}", shared);
    }

    /**
     * 创建报表视图，字段偏好只保存列选择等展示偏好，不保存查询结果快照。
     */
    public ReportView(Long id, Long tenantId, Long userId, String viewName, String reportType,
                      String chartType, String filterConfig, String groupConfig, String sortConfig,
                      String fieldConfig, Boolean shared) {
        this(id, tenantId, userId, viewName, reportType, chartType, filterConfig, groupConfig, sortConfig,
                fieldConfig, "{}", "{}", "{}", Boolean.TRUE.equals(shared) ? "team" : "private",
                false, null, shared);
    }

    /**
     * 创建完整报表视图，保存分析配置、共享范围、默认状态和复制来源。
     */
    public ReportView(Long id, Long tenantId, Long userId, String viewName, String reportType,
                      String chartType, String filterConfig, String groupConfig, String sortConfig,
                      String fieldConfig, String dimensionConfig, String metricConfig, String columnConfig,
                      String shareScope, Boolean defaultView, Long copiedFromViewId, Boolean shared) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.viewName = viewName;
        this.reportType = reportType;
        this.chartType = chartType;
        this.filterConfig = filterConfig;
        this.groupConfig = groupConfig;
        this.sortConfig = sortConfig;
        this.fieldConfig = fieldConfig;
        this.dimensionConfig = dimensionConfig;
        this.metricConfig = metricConfig;
        this.columnConfig = columnConfig;
        this.shareScope = shareScope;
        this.defaultView = Boolean.TRUE.equals(defaultView);
        this.copiedFromViewId = copiedFromViewId;
        this.shared = Boolean.TRUE.equals(shared);
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getUserId() { return userId; }
    public String getViewName() { return viewName; }
    public String getReportType() { return reportType; }
    public String getChartType() { return chartType; }
    public String getFilterConfig() { return filterConfig; }
    public String getGroupConfig() { return groupConfig; }
    public String getSortConfig() { return sortConfig; }
    public String getFieldConfig() { return fieldConfig; }
    public String getDimensionConfig() { return dimensionConfig; }
    public String getMetricConfig() { return metricConfig; }
    public String getColumnConfig() { return columnConfig; }
    public String getShareScope() { return shareScope; }
    public Boolean getDefaultView() { return defaultView; }
    public Long getCopiedFromViewId() { return copiedFromViewId; }
    public Boolean getShared() { return shared; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /**
     * 设置默认视图标记，供批量清理同报表旧默认时只更新该字段。
     */
    public void setDefaultView(Boolean defaultView) { this.defaultView = Boolean.TRUE.equals(defaultView); }
}
