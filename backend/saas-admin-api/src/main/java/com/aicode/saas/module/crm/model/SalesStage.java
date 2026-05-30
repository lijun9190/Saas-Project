package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 租户销售阶段模型，定义商机可流转的阶段、赢率和赢输单语义。
 */
@TableName("crm_sales_stage")
public class SalesStage {
    @TableId
    private Long id;
    private Long tenantId;
    private String pipelineCode;
    private String stageCode;
    private String stageName;
    private String stageType;
    private Integer winProbability;
    private Integer stayLimitDays;
    private String requiredFields;
    private Integer sortOrder;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * 提供 MyBatis-Plus 反射实例化入口。
     */
    public SalesStage() {
    }

    /**
     * 创建销售阶段，阶段类型决定商机状态映射，排序决定漏斗展示顺序。
     */
    public SalesStage(Long id, Long tenantId, String pipelineCode, String stageCode, String stageName,
                      String stageType, Integer winProbability, Integer sortOrder, String status) {
        this(id, tenantId, pipelineCode, stageCode, stageName, stageType, winProbability, 14, sortOrder, status);
    }

    /**
     * 创建销售阶段并记录建议停留天数，后续用于识别商机停滞风险。
     */
    public SalesStage(Long id, Long tenantId, String pipelineCode, String stageCode, String stageName,
                      String stageType, Integer winProbability, Integer stayLimitDays, Integer sortOrder, String status) {
        this(id, tenantId, pipelineCode, stageCode, stageName, stageType, winProbability, stayLimitDays, "", sortOrder, status);
    }

    /**
     * 创建销售阶段并记录推进必填字段，后续商机推进会按该规则做服务端校验。
     */
    public SalesStage(Long id, Long tenantId, String pipelineCode, String stageCode, String stageName,
                      String stageType, Integer winProbability, Integer stayLimitDays, String requiredFields,
                      Integer sortOrder, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.pipelineCode = pipelineCode;
        this.stageCode = stageCode;
        this.stageName = stageName;
        this.stageType = stageType;
        this.winProbability = winProbability;
        this.stayLimitDays = stayLimitDays;
        this.requiredFields = requiredFields == null ? "" : requiredFields;
        this.sortOrder = sortOrder;
        this.status = status;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getPipelineCode() { return pipelineCode; }
    public String getStageCode() { return stageCode; }
    public String getStageName() { return stageName; }
    public String getStageType() { return stageType; }
    public Integer getWinProbability() { return winProbability; }
    public Integer getStayLimitDays() { return stayLimitDays; }
    public String getRequiredFields() { return requiredFields == null ? "" : requiredFields; }
    public Integer getSortOrder() { return sortOrder; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
