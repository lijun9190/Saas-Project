package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 报表快照模型，保存某一时点的筛选条件和指标结果，避免历史复盘随实时数据变化。
 */
@TableName("crm_report_snapshot")
public class ReportSnapshot {
    @TableId
    private Long id;
    private Long tenantId;
    private Long createdByUserId;
    private String snapshotName;
    private String reportType;
    private String filterConfig;
    private String metricResultJson;
    private LocalDateTime generatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ReportSnapshot() {
    }

    /**
     * 创建报表快照，筛选条件和指标结果都以 JSON 文本固化保存。
     */
    public ReportSnapshot(Long id, Long tenantId, Long createdByUserId, String snapshotName,
                          String reportType, String filterConfig, String metricResultJson) {
        this.id = id;
        this.tenantId = tenantId;
        this.createdByUserId = createdByUserId;
        this.snapshotName = snapshotName;
        this.reportType = reportType;
        this.filterConfig = filterConfig;
        this.metricResultJson = metricResultJson;
        this.generatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public String getSnapshotName() { return snapshotName; }
    public String getReportType() { return reportType; }
    public String getFilterConfig() { return filterConfig; }
    public String getMetricResultJson() { return metricResultJson; }
    public LocalDateTime getGeneratedAt() { return generatedAt; }
}
