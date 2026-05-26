package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台租户订阅调整服务，负责运营人工开通、续费补偿和对应租户审计写入。
 */
@Service
public class PlatformTenantSubscriptionAdjustmentService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入订阅调整所需 Mapper Provider，兼容测试场景下缺少真实数据库组件的构造方式。
     */
    public PlatformTenantSubscriptionAdjustmentService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                                       ObjectProvider<PlanMapper> planMapperProvider,
                                                       ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 手动调整租户订阅，先校验租户和套餐真实存在，再按租户边界写入订阅并记录审计。
     */
    public Map<String, Object> manualAdjustTenantSubscription(Long actorUserId, Long tenantId, Map<String, Object> body) {
        String planCode = stringValue(body.get("planCode"), "套餐编码不能为空");
        String reason = stringValue(body.get("reason"), "手动调整原因不能为空");
        if (requireTenantMapper().selectById(tenantId) == null) {
            throw new IllegalArgumentException("租户不存在");
        }
        if (requirePlanMapper().selectById(planCode) == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        SubscriptionMapper subscriptionMapper = requireSubscriptionMapper();
        Subscription subscription = subscriptionMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId).subscriptionQuery());
        if (subscription == null) {
            subscription = new Subscription(null, tenantId, planCode, "manual");
            subscriptionMapper.insert(subscription);
        } else {
            subscription.activate(planCode, "manual");
            subscriptionMapper.updateById(subscription);
        }
        writeTenantAuditLog(tenantId, actorUserId, "subscription.manual_adjusted",
                "平台手动调整租户 " + tenantId + " 套餐为 " + planCode + "，原因=" + reason);
        return subscriptionRow(subscription);
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空套餐编码或空调整原因进入订阅审计。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 获取租户 Mapper，人工订阅调整必须先确认目标租户真实存在。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 获取套餐 Mapper，人工订阅调整不能写入不存在的套餐编码。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
    }

    /**
     * 获取订阅 Mapper，人工调整必须真实更新订阅权益。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return subscriptionMapper;
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 将订阅实体转换为接口返回字段，便于前端调整后刷新当前套餐状态。
     */
    private Map<String, Object> subscriptionRow(Subscription subscription) {
        return row(
                "subscriptionId", subscription.getId(),
                "tenantId", subscription.getTenantId(),
                "planCode", subscription.getPlanCode(),
                "status", subscription.getStatus(),
                "source", subscription.getSource(),
                "expiresAt", subscription.getExpiresAt(),
                "expiryStatus", subscriptionExpiryStatus(subscription),
                "remainingDays", subscriptionRemainingDays(subscription)
        );
    }

    /**
     * 计算订阅到期运营状态，平台只需要状态枚举和剩余天数，不暴露支付流水或其他敏感排障字段。
     */
    private String subscriptionExpiryStatus(Subscription subscription) {
        Long remainingDays = subscriptionRemainingDays(subscription);
        if (remainingDays == null) {
            return "unknown";
        }
        if (subscription.getExpiresAt().isBefore(LocalDateTime.now())) {
            return "expired";
        }
        if (remainingDays <= 7L) {
            return "expiringSoon";
        }
        return "active";
    }

    /**
     * 按日期粒度计算订阅剩余天数，已过期统一归零，避免前端展示负数造成运营误判。
     */
    private Long subscriptionRemainingDays(Subscription subscription) {
        if (subscription == null || subscription.getExpiresAt() == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return Math.max(0L, days);
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
