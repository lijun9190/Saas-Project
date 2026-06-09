package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 商机预测提交模型，记录负责人、部门或租户范围在指定周期内的 forecast commit。
 */
@TableName("crm_opportunity_forecast_commit")
public class OpportunityForecastCommit {
    @TableId
    private Long id;
    private Long tenantId;
    private String periodType;
    private String periodKey;
    private LocalDate forecastStartDate;
    private LocalDate forecastEndDate;
    private String scopeType;
    private Long ownerUserId;
    private Long departmentId;
    private String pipelineCode;
    private Long commitAmountCent;
    private Long bestCaseAmountCent;
    private Long conservativeAmountCent;
    private String note;
    private Long submittedBy;
    private LocalDateTime submittedAt;
    private String revisionStatus;
    private Long revisedFromId;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询预测提交表时由框架填充字段。
     */
    public OpportunityForecastCommit() {
    }

    /**
     * 创建预测提交记录，提交范围和周期由服务层规范化后写入。
     */
    public OpportunityForecastCommit(Long id, Long tenantId, String periodType, String periodKey,
                                     String scopeType, Long ownerUserId, Long departmentId, String pipelineCode,
                                     Long commitAmountCent, Long bestCaseAmountCent, Long conservativeAmountCent,
                                     String note, Long submittedBy, Long revisedFromId) {
        this(id, tenantId, periodType, periodKey, null, null, scopeType, ownerUserId, departmentId, pipelineCode,
                commitAmountCent, bestCaseAmountCent, conservativeAmountCent, note, submittedBy, revisedFromId);
    }

    /**
     * 创建带预测日期区间的提交记录，便于后续页面和统一报表直接复用提交时周期边界。
     */
    public OpportunityForecastCommit(Long id, Long tenantId, String periodType, String periodKey,
                                     LocalDate forecastStartDate, LocalDate forecastEndDate,
                                     String scopeType, Long ownerUserId, Long departmentId, String pipelineCode,
                                     Long commitAmountCent, Long bestCaseAmountCent, Long conservativeAmountCent,
                                     String note, Long submittedBy, Long revisedFromId) {
        this.id = id;
        this.tenantId = tenantId;
        this.periodType = periodType;
        this.periodKey = periodKey;
        this.forecastStartDate = forecastStartDate;
        this.forecastEndDate = forecastEndDate;
        this.scopeType = scopeType;
        this.ownerUserId = ownerUserId;
        this.departmentId = departmentId;
        this.pipelineCode = pipelineCode == null || pipelineCode.trim().isEmpty() ? "default" : pipelineCode;
        this.commitAmountCent = safeAmount(commitAmountCent);
        this.bestCaseAmountCent = safeAmount(bestCaseAmountCent);
        this.conservativeAmountCent = safeAmount(conservativeAmountCent);
        this.note = note;
        this.submittedBy = submittedBy;
        this.submittedAt = LocalDateTime.now();
        this.revisionStatus = "current";
        this.revisedFromId = revisedFromId;
    }

    /**
     * 标记旧提交已被后续版本修正，保留原记录用于复盘差异。
     */
    public void markRevised() {
        this.revisionStatus = "revised";
    }

    private Long safeAmount(Long value) {
        return value == null ? 0L : value;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getPeriodType() { return periodType; }
    public String getPeriodKey() { return periodKey; }
    public LocalDate getForecastStartDate() { return forecastStartDate; }
    public LocalDate getForecastEndDate() { return forecastEndDate; }
    public String getScopeType() { return scopeType; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Long getDepartmentId() { return departmentId; }
    public String getPipelineCode() { return pipelineCode == null ? "default" : pipelineCode; }
    public Long getCommitAmountCent() { return commitAmountCent; }
    public Long getBestCaseAmountCent() { return bestCaseAmountCent; }
    public Long getConservativeAmountCent() { return conservativeAmountCent; }
    public String getNote() { return note; }
    public Long getSubmittedBy() { return submittedBy; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public String getRevisionStatus() { return revisionStatus; }
    public Long getRevisedFromId() { return revisedFromId; }
}
