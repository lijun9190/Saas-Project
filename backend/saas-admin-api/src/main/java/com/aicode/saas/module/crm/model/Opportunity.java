package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 销售商机模型，记录客户进入报价、谈判、赢单或输单阶段后的金额和跟进计划。
 */
@TableName("crm_opportunity")
public class Opportunity {
    @TableId
    private Long id;
    private Long tenantId;
    private Long customerId;
    private String name;
    private Long ownerUserId;
    private Integer amountCent;
    private String pipelineCode;
    private String stage;
    private String status;
    private String lossReason;
    private String lostCompetitor;
    private String lostReview;
    private String lostNextStep;
    private String closeType;
    private String closeReason;
    private String closeCompetitor;
    private String closeReview;
    private String closeNextStep;
    private Long sourceContractId;
    private Long sourceCustomerId;
    private String suggestionReason;
    private String source;
    private String remark;
    private LocalDate expectedCloseDate;
    private LocalDateTime nextFollowAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer concurrencyVersion;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 crm_opportunity 表时由框架填充字段。
     */
    public Opportunity() {
    }

    /**
     * 创建销售商机，租户、客户和负责人都由服务端校验后写入，避免前端伪造业务归属。
     */
    public Opportunity(Long id, Long tenantId, Long customerId, String name, Long ownerUserId,
                       Integer amountCent, String stage, LocalDate expectedCloseDate, LocalDateTime nextFollowAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.name = name;
        this.ownerUserId = ownerUserId;
        this.amountCent = amountCent;
        this.pipelineCode = "default";
        this.stage = stage;
        this.status = "open";
        this.expectedCloseDate = expectedCloseDate;
        this.nextFollowAt = nextFollowAt;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
        this.concurrencyVersion = 1;
    }

    /**
     * 更新商机基础信息，保持租户和客户归属不被普通编辑动作改变。
     */
    public void updateBasicInfo(String name, Integer amountCent, String stage, String status,
                                LocalDate expectedCloseDate, LocalDateTime nextFollowAt, String lossReason) {
        this.name = name;
        this.amountCent = amountCent;
        this.stage = stage;
        this.status = status;
        this.lossReason = "lost".equals(status) ? lossReason : null;
        this.expectedCloseDate = expectedCloseDate;
        this.nextFollowAt = nextFollowAt;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新商机阶段和状态，用于销售漏斗推进、赢单和输单闭环。
     */
    public void changeStage(String stage, String status) {
        changeStage(stage, status, this.lossReason);
    }

    /**
     * 设置商机所属销售管道，旧数据或空值统一回落到默认管道。
     */
    public void usePipeline(String pipelineCode) {
        if (pipelineCode == null || pipelineCode.trim().isEmpty()) {
            this.pipelineCode = "default";
            return;
        }
        this.pipelineCode = pipelineCode.trim();
    }

    /**
     * 批量交接或分配商机负责人，租户和目标成员有效性由服务层先校验。
     */
    public void assignOwner(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 标记续约商机来源合同和建议原因，用于续约建议确认后的幂等判断。
     */
    public void markRenewalSource(Long sourceContractId, Long sourceCustomerId, String suggestionReason) {
        this.sourceContractId = sourceContractId;
        this.sourceCustomerId = sourceCustomerId;
        this.suggestionReason = suggestionReason;
        this.usePipeline("renewal");
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新导入画像字段，来源和备注只承接受控模板字段，避免前端写入任意导入外数据。
     */
    public void updateImportProfile(String source, String remark) {
        this.source = source;
        this.remark = remark;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新商机阶段、状态和输单原因，非输单阶段会清空原因，避免旧原因污染当前漏斗统计。
     */
    public void changeStage(String stage, String status, String lossReason) {
        this.stage = stage;
        this.status = status;
        this.lossReason = "lost".equals(status) ? lossReason : null;
        applyLegacyLostReview(status, lossReason, this.lostCompetitor, this.lostReview, this.lostNextStep);
        applyCloseReview(closeTypeForStatus(status), this.lossReason, this.lostCompetitor, this.lostReview,
                this.lostNextStep);
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 更新商机阶段和输单复盘字段，输单阶段必须保留原因、竞品、复盘和下一步建议。
     */
    public void changeStage(String stage, String status, String lossReason, String lostCompetitor,
                            String lostReview, String lostNextStep) {
        changeStage(stage, status, lossReason, lostCompetitor, lostReview, lostNextStep,
                closeTypeForStatus(status), "lost".equals(status) ? lossReason : null,
                lostCompetitor, lostReview, lostNextStep);
    }

    /**
     * 更新商机阶段和统一关闭复盘字段，赢单、输单和无效关闭都走同一结构化口径。
     */
    public void changeStage(String stage, String status, String lossReason, String lostCompetitor,
                            String lostReview, String lostNextStep, String closeType, String closeReason,
                            String closeCompetitor, String closeReview, String closeNextStep) {
        this.stage = stage;
        this.status = status;
        this.lossReason = "lost".equals(status) ? lossReason : null;
        applyLegacyLostReview(status, lossReason, lostCompetitor, lostReview, lostNextStep);
        applyCloseReview(closeType, closeReason, closeCompetitor, closeReview, closeNextStep);
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 推进商机阶段并同步本次推进补充字段，支持阶段必填规则一次性保存。
     */
    public void changeStageWithFields(String stage, String status, String lossReason,
                                      LocalDate expectedCloseDate, LocalDateTime nextFollowAt) {
        this.stage = stage;
        this.status = status;
        this.lossReason = "lost".equals(status) ? lossReason : null;
        this.expectedCloseDate = expectedCloseDate;
        this.nextFollowAt = nextFollowAt;
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * 同步旧输单复盘字段，保留历史老板看板和导出接口的兼容字段。
     */
    private void applyLegacyLostReview(String status, String lossReason, String lostCompetitor,
                                       String lostReview, String lostNextStep) {
        if ("lost".equals(status)) {
            this.lostCompetitor = lostCompetitor;
            this.lostReview = lostReview;
            this.lostNextStep = lostNextStep;
            return;
        }
        this.lossReason = null;
        this.lostCompetitor = null;
        this.lostReview = null;
        this.lostNextStep = null;
    }

    /**
     * 同步统一关闭复盘字段，非关闭状态清空快照以避免旧关闭原因污染推进中商机。
     */
    private void applyCloseReview(String closeType, String closeReason, String closeCompetitor,
                                  String closeReview, String closeNextStep) {
        if (closeType == null || closeType.trim().isEmpty()) {
            this.closeType = null;
            this.closeReason = null;
            this.closeCompetitor = null;
            this.closeReview = null;
            this.closeNextStep = null;
            return;
        }
        this.closeType = closeType;
        this.closeReason = closeReason;
        this.closeCompetitor = closeCompetitor;
        this.closeReview = closeReview;
        this.closeNextStep = closeNextStep;
    }

    /**
     * 根据商机状态推导默认关闭类型，关闭无效由服务层覆盖为 invalid。
     */
    private String closeTypeForStatus(String status) {
        if ("won".equals(status) || "lost".equals(status)) {
            return status;
        }
        return null;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getName() { return name; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Integer getAmountCent() { return amountCent; }
    public String getPipelineCode() { return pipelineCode == null ? "default" : pipelineCode; }
    public String getStage() { return stage; }
    public String getStatus() { return status; }
    public String getLossReason() { return lossReason; }
    public String getLostCompetitor() { return lostCompetitor; }
    public String getLostReview() { return lostReview; }
    public String getLostNextStep() { return lostNextStep; }
    public String getCloseType() { return closeType; }
    public String getCloseReason() { return closeReason; }
    public String getCloseCompetitor() { return closeCompetitor; }
    public String getCloseReview() { return closeReview; }
    public String getCloseNextStep() { return closeNextStep; }
    public Long getSourceContractId() { return sourceContractId; }
    public Long getSourceCustomerId() { return sourceCustomerId; }
    public String getSuggestionReason() { return suggestionReason; }
    public String getSource() { return source; }
    public String getRemark() { return remark; }
    public LocalDate getExpectedCloseDate() { return expectedCloseDate; }
    public LocalDateTime getNextFollowAt() { return nextFollowAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Integer getConcurrencyVersion() { return concurrencyVersion == null ? 1 : concurrencyVersion; }
}
