package com.aicode.saas.module.crm.model;

import com.baomidou.mybatisplus.annotation.TableId;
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
    private String stage;
    private String status;
    private String lossReason;
    private LocalDate expectedCloseDate;
    private LocalDateTime nextFollowAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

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
        this.stage = stage;
        this.status = "open";
        this.expectedCloseDate = expectedCloseDate;
        this.nextFollowAt = nextFollowAt;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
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
     * 更新商机阶段、状态和输单原因，非输单阶段会清空原因，避免旧原因污染当前漏斗统计。
     */
    public void changeStage(String stage, String status, String lossReason) {
        this.stage = stage;
        this.status = status;
        this.lossReason = "lost".equals(status) ? lossReason : null;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public Long getCustomerId() { return customerId; }
    public String getName() { return name; }
    public Long getOwnerUserId() { return ownerUserId; }
    public Integer getAmountCent() { return amountCent; }
    public String getStage() { return stage; }
    public String getStatus() { return status; }
    public String getLossReason() { return lossReason; }
    public LocalDate getExpectedCloseDate() { return expectedCloseDate; }
    public LocalDateTime getNextFollowAt() { return nextFollowAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
