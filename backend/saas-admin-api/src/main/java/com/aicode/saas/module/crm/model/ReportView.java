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
    public Boolean getShared() { return shared; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
