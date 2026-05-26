package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台租户套餐变更预览服务，负责升级补差价、降级策略和账务说明的只读计算。
 */
@Service
public class PlatformTenantPlanChangePreviewService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;

    /**
     * 注入套餐和订阅 Mapper，预览金额只来自服务端真实套餐与当前有效订阅。
     */
    @Autowired
    public PlatformTenantPlanChangePreviewService(ObjectProvider<PlanMapper> planMapperProvider,
                                                  ObjectProvider<SubscriptionMapper> subscriptionMapperProvider) {
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
    }

    /**
     * 预览租户套餐升级或降级的最小差价规则，金额只来自服务端套餐和订阅，不接受前端报价。
     */
    public Map<String, Object> previewPlatformTenantPlanChange(Long tenantId, Map<String, Object> body) {
        String targetPlanCode = stringValue(body.get("targetPlanCode"), "目标套餐不能为空");
        Subscription subscription = requireSubscriptionMapper().selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        if (subscription == null) {
            throw new IllegalStateException("当前租户暂无有效订阅");
        }
        PlanMapper planMapper = requirePlanMapper();
        Plan currentPlan = planMapper.selectById(subscription.getPlanCode());
        Plan targetPlan = planMapper.selectById(targetPlanCode);
        if (currentPlan == null) {
            throw new IllegalStateException("当前套餐不存在");
        }
        if (targetPlan == null) {
            throw new IllegalArgumentException("目标套餐不存在");
        }
        int remainingDays = remainingSubscriptionDays(subscription, currentPlan);
        String changeType = planChangeType(currentPlan, targetPlan);
        int dueAmountCent = planChangeDueAmountCent(currentPlan, targetPlan, remainingDays, changeType);
        String effectivePolicy = planChangeEffectivePolicy(changeType);
        return row(
                "tenantId", tenantId,
                "currentPlanCode", currentPlan.getCode(),
                "currentPlanName", currentPlan.getName(),
                "currentPriceCent", currentPlan.getPriceCent(),
                "targetPlanCode", targetPlan.getCode(),
                "targetPlanName", targetPlan.getName(),
                "targetPriceCent", targetPlan.getPriceCent(),
                "remainingDays", remainingDays,
                "changeType", changeType,
                "dueAmountCent", dueAmountCent,
                "refundAmountCent", 0,
                "effectivePolicy", effectivePolicy,
                "billingNote", planChangeBillingNote(changeType)
        );
    }

    /**
     * 计算当前订阅剩余天数，免费版无到期时间时按一个完整试用周期估算差价。
     */
    private int remainingSubscriptionDays(Subscription subscription, Plan currentPlan) {
        if (subscription.getExpiresAt() == null) {
            return "free".equals(currentPlan.getCode()) ? 30 : 0;
        }
        long days = ChronoUnit.DAYS.between(LocalDate.now(), subscription.getExpiresAt().toLocalDate());
        return (int) Math.max(0, Math.min(30, days));
    }

    /**
     * 根据服务端套餐价格判断套餐变更方向，用于决定补款、降级或无变化策略。
     */
    private String planChangeType(Plan currentPlan, Plan targetPlan) {
        if (currentPlan.getCode().equals(targetPlan.getCode()) || currentPlan.getPriceCent() == targetPlan.getPriceCent()) {
            return "no_change";
        }
        return targetPlan.getPriceCent() > currentPlan.getPriceCent() ? "upgrade" : "downgrade";
    }

    /**
     * 计算升级应补金额，降级不自动退款，避免小范围人工运营阶段出现无审核退款。
     */
    private int planChangeDueAmountCent(Plan currentPlan, Plan targetPlan, int remainingDays, String changeType) {
        if (!"upgrade".equals(changeType)) {
            return 0;
        }
        if (remainingDays <= 0 || "free".equals(currentPlan.getCode())) {
            return targetPlan.getPriceCent();
        }
        int priceDiff = targetPlan.getPriceCent() - currentPlan.getPriceCent();
        return (int) Math.ceil(priceDiff * remainingDays / 30.0d);
    }

    /**
     * 返回套餐变更生效策略，升级需支付后立即生效，降级只做到期后生效提示。
     */
    private String planChangeEffectivePolicy(String changeType) {
        if ("upgrade".equals(changeType)) {
            return "immediate_after_payment";
        }
        if ("downgrade".equals(changeType)) {
            return "after_current_period";
        }
        return "unchanged";
    }

    /**
     * 生成平台可读的账务说明，帮助运营在人工沟通时解释金额来源。
     */
    private String planChangeBillingNote(String changeType) {
        if ("upgrade".equals(changeType)) {
            return "升级按当前订阅剩余天数补差价";
        }
        if ("downgrade".equals(changeType)) {
            return "降级不自动退款，如需退款必须走人工退款记录";
        }
        return "套餐未变化，无需补差价";
    }

    /**
     * 获取订阅 Mapper，套餐变更预览必须基于当前有效订阅计算。
     */
    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return subscriptionMapper;
    }

    /**
     * 获取套餐 Mapper，套餐变更预览必须读取服务端套餐定义。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空目标套餐进入预览计算。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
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
