package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 商机预测快照模型，固化 forecast commit 提交瞬间的商机阶段、金额和赢率口径。
 */
@TableName("crm_opportunity_forecast_snapshot")
public class OpportunityForecastSnapshot {
    @TableId
    private Long id;
    private Long tenantId;
    private Long forecastCommitId;
    private String periodType;
    private String periodKey;
    private String scopeType;
    private Long ownerUserId;
    private Long departmentId;
    private String pipelineCode;
    private Long opportunityId;
    private String stage;
    private String status;
    private Long amountCent;
    private Integer winProbability;
    private Long forecastAmountCent;
    private LocalDate expectedCloseDate;
    private LocalDateTime snapshottedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询预测快照表时由框架填充字段。
     */
    public OpportunityForecastSnapshot() {
    }

    /**
     * 创建预测快照，金额和赢率均由服务端阶段配置计算后写入。
     */
    public OpportunityForecastSnapshot(Long id, Long tenantId, Long forecastCommitId, String periodType,
                                       String periodKey, String scopeType, Long ownerUserId, Long departmentId,
                                       String pipelineCode, Long opportunityId, String stage, String status,
                                       Long amountCent, Integer winProbability, Long forecastAmountCent,
                                       LocalDate expectedCloseDate) {
        this.id = id;
        this.tenantId = tenantId;
        this.forecastCommitId = forecastCommitId;
        this.periodType = periodType;
        this.periodKey = periodKey;
        this.scopeType = scopeType;
        this.ownerUserId = ownerUserId;
        this.departmentId = departmentId;
        this.pipelineCode = pipelineCode == null || pipelineCode.trim().isEmpty() ? "default" : pipelineCode;
        this.opportunityId = opportunityId;
        this.stage = stage;
        this.status = status;
        this.amountCent = amountCent == null ? 0L : amountCent;
        this.winProbability = winProbability == null ? 0 : winProbability;
        this.forecastAmountCent = forecastAmountCent == null ? 0L : forecastAmountCent;
        this.expectedCloseDate = expectedCloseDate;
        this.snapshottedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getForecastCommitId() { return forecastCommitId; }
    public String getPeriodType() { return periodType; }
    public String getPeriodKey() { return periodKey; }
    public String getScopeType() { return scopeType; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Long getDepartmentId() { return departmentId; }
    public String getPipelineCode() { return pipelineCode == null ? "default" : pipelineCode; }
    public Long getOpportunityId() { return opportunityId; }
    public String getStage() { return stage; }
    public String getStatus() { return status; }
    public Long getAmountCent() { return amountCent; }
    public Integer getWinProbability() { return winProbability; }
    public Long getForecastAmountCent() { return forecastAmountCent; }
    public LocalDate getExpectedCloseDate() { return expectedCloseDate; }
    public LocalDateTime getSnapshottedAt() { return snapshottedAt; }
}
