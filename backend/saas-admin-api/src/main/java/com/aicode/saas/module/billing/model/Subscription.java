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
    }

    public Long getId() { return id; }
    public Long getTenantId() { return tenantId; }
    public String getPlanCode() { return planCode; }
    public String getStatus() { return status; }
    public String getSource() { return source; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
}
