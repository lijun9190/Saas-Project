package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * CRM 自定义报表指标模型，保存指标对象、计算方式、字段和筛选配置。
 */
@TableName("crm_report_metric")
public class ReportMetric {
    @TableId
    private Long id;
    private Long tenantId;
    private String metricName;
    private String objectType;
    private String calcType;
    private String fieldCode;
    private String filterConfig;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public ReportMetric() {
    }

    /**
     * 创建自定义指标，字段和计算方式已由服务层白名单校验。
     */
    public ReportMetric(Long id, Long tenantId, String metricName, String objectType,
                        String calcType, String fieldCode, String filterConfig) {
        this.id = id;
        this.tenantId = tenantId;
        this.metricName = metricName;
        this.objectType = objectType;
        this.calcType = calcType;
        this.fieldCode = fieldCode;
        this.filterConfig = filterConfig;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getMetricName() { return metricName; }
    public String getObjectType() { return objectType; }
    public String getCalcType() { return calcType; }
    public String getFieldCode() { return fieldCode; }
    public String getFilterConfig() { return filterConfig; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
