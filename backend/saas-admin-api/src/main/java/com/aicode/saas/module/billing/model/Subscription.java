package com.aicode.saas.module.billing.model;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 企业订阅模型，记录租户当前生效套餐和开通来源。
 */
@TableName("billing_subscription")
public class Subscription {
    @TableId
    private Long id;
    private Long tenantId;
    private String planCode;
    private String status;
    private String source;
    private LocalDateTime startedAt;
    private LocalDateTime expiresAt;
    private LocalDateTime endedAt;
    private boolean trial;
    private LocalDateTime renewalReminderAt;
    private String remark;

    /**
     * 提供 MyBatis-Plus 反射实例化入口，查询 billing_subscription 表时由框架填充字段。
     */
    public Subscription() {
    }

    /**
     * 创建或更新订阅，用于支付成功、免费默认开通和运营后台手动调整。
     */
    public Subscription(Long id, Long tenantId, String planCode, String source) {
        this.id = id;
        this.tenantId = tenantId;
        this.planCode = planCode;
        this.source = source;
        this.status = "active";
        this.startedAt = LocalDateTime.now();
        this.expiresAt = this.startedAt.plusDays(30);
        this.endedAt = this.expiresAt;
        this.trial = false;
    }

    /**
     * 创建正式商用订阅，包含订阅状态、周期、试用标记、提醒时间和平台备注。
     */
    public Subscription(Long id, Long tenantId, String planCode, String status,
                        LocalDateTime startedAt, LocalDateTime endedAt, boolean trial,
                        LocalDateTime renewalReminderAt, String remark, String source) {
        this.id = id;
        this.tenantId = tenantId;
        this.planCode = planCode;
        this.status = status;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.expiresAt = endedAt;
        this.trial = trial;
        this.renewalReminderAt = renewalReminderAt;
        this.remark = remark;
        this.source = source;
    }

    /**
     * 激活或调整订阅套餐，支付和运营手动调整都会通过该方法保持状态字段一致。
     */
    public void activate(String planCode, String source) {
        this.planCode = planCode;
        this.source = source;
        this.status = "active";
        this.startedAt = LocalDateTime.now();
        this.expiresAt = this.startedAt.plusDays(30);
        this.endedAt = this.expiresAt;
        this.trial = false;
    }

    /**
     * 支付成功续费订阅，优先从当前未过期 expires_at 顺延，已过期或历史空字段则从当前时间重新计算。
     */
    public void renewByPayment(String planCode) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime baseTime = expiresAt != null && expiresAt.isAfter(now) ? expiresAt : now;
        this.planCode = planCode;
        this.source = "payment";
        this.status = "active";
        this.startedAt = now;
        this.expiresAt = baseTime.plusDays(30);
        this.endedAt = this.expiresAt;
        this.trial = false;
    }

    /**
     * 将过期付费订阅降级为免费版，保持 active 状态以便租户继续使用免费权益。
     */
    public void downgradeToFreeAfterExpiry() {
        this.planCode = "free";
        this.source = "subscription_expired_downgrade";
        this.status = "active";
        this.startedAt = LocalDateTime.now();
        this.expiresAt = null;
        this.endedAt = null;
        this.trial = false;
    }

    /**
     * 修复已是免费版的过期订阅，避免后续权益校验继续把免费权益视为过期。
     */
    public void repairFreeEntitlementAfterExpiry() {
        this.planCode = "free";
        this.source = "subscription_free_repaired";
        this.status = "active";
        this.startedAt = LocalDateTime.now();
        this.expiresAt = null;
        this.endedAt = null;
        this.trial = false;
    }

    /**
     * 更新正式商用订阅定义，平台维护订阅周期和提醒信息时统一调用。
     */
    public void updateCommercialDefinition(String planCode, String status, LocalDateTime startedAt,
                                           LocalDateTime endedAt, boolean trial,
                                           LocalDateTime renewalReminderAt, String remark, String source) {
        this.planCode = planCode;
        this.status = status;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.expiresAt = endedAt;
        this.trial = trial;
        this.renewalReminderAt = renewalReminderAt;
        this.remark = remark;
        this.source = source;
    }

    /**
     * 单独变更订阅状态，状态历史由服务层写入，实体只保存当前状态。
     */
    public void changeStatus(String status) {
        this.status = status;
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getPlanCode() { return planCode; }
    public String getStatus() { return status; }
    public String getSource() { return source; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getExpiresAt() { return expiresAt == null ? endedAt : expiresAt; }
    public LocalDateTime getEndedAt() { return endedAt == null ? expiresAt : endedAt; }
    public boolean isTrial() { return trial; }
    public LocalDateTime getRenewalReminderAt() { return renewalReminderAt; }
    public String getRemark() { return remark; }
}
