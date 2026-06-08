package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Subscription;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正式商用限额守卫服务，按订阅状态控制新增高消耗资源，不影响租户只读访问。
 */
@Service
public class CommercialLimitGuardService {
    private static final List<String> HIGH_CONSUMPTION_ACTIONS = Arrays.asList(
            "member.create",
            "customer.create",
            "lead.create",
            "opportunity.create",
            "contract.create",
            "attachment.upload",
            "automation.rule.create",
            "export.run",
            "import.batch.create"
    );

    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;

    /**
     * 注入订阅 Mapper，限额守卫只读取当前订阅状态，不修改租户数据或历史资源。
     */
    @Autowired
    public CommercialLimitGuardService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
    }

    /**
     * 校验高消耗新增动作是否允许执行，到期和暂停只拦截新增，不拦截只读访问动作。
     */
    public void assertHighConsumptionActionAllowed(Long tenantId, String actionCode) {
        if (!isHighConsumptionAction(actionCode)) {
            return;
        }
        Subscription subscription = currentSubscription(tenantId);
        if ("suspended".equals(subscription.getStatus())) {
            throw new IllegalStateException("订阅已暂停，仅允许登录和只读访问");
        }
        if (isExpired(subscription)) {
            throw new IllegalStateException("订阅已到期，暂不能新增高消耗资源");
        }
        if ("canceled".equals(subscription.getStatus()) || "archived".equals(subscription.getStatus())) {
            throw new IllegalStateException("订阅已取消或归档，不能新增资源");
        }
    }

    /**
     * 查询订阅访问策略，前端和业务入口可据此展示登录、只读和高消耗动作限制。
     */
    public Map<String, Object> subscriptionAccessPolicy(Long tenantId) {
        Subscription subscription = currentSubscription(tenantId);
        boolean suspended = "suspended".equals(subscription.getStatus());
        boolean expired = isExpired(subscription);
        boolean closed = "canceled".equals(subscription.getStatus()) || "archived".equals(subscription.getStatus());
        return row(
                "tenantId", tenantId,
                "subscriptionStatus", subscription.getStatus(),
                "accessPolicy", accessPolicy(subscription),
                "loginAllowed", !closed,
                "readOnly", suspended || expired,
                "highConsumptionBlocked", suspended || expired || closed
        );
    }

    /**
     * 读取当前租户订阅，守卫缺少订阅时必须停止新增高消耗动作。
     */
    private Subscription currentSubscription(Long tenantId) {
        Subscription subscription = requireSubscriptionMapper().selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .last("limit 1"));
        if (subscription == null) {
            throw new IllegalStateException("当前租户订阅不存在，不能新增高消耗资源");
        }
        return subscription;
    }

    /**
     * 判断动作是否属于本轮定义的高消耗新增资源。
     */
    private boolean isHighConsumptionAction(String actionCode) {
        return HIGH_CONSUMPTION_ACTIONS.contains(actionCode);
    }

    /**
     * 判断订阅是否已经到期，状态 expired 或 ended_at 早于当前时间都视为到期。
     */
    private boolean isExpired(Subscription subscription) {
        return "expired".equals(subscription.getStatus())
                || (subscription.getEndedAt() != null && subscription.getEndedAt().isBefore(LocalDateTime.now()));
    }

    /**
     * 解释访问策略，暂停和到期保留登录只读，取消归档禁止继续登录。
     */
    private String accessPolicy(Subscription subscription) {
        if ("suspended".equals(subscription.getStatus())) {
            return "login_allowed_readonly";
        }
        if (isExpired(subscription)) {
            return "login_allowed_readonly_high_consumption_blocked";
        }
        if ("canceled".equals(subscription.getStatus()) || "archived".equals(subscription.getStatus())) {
            return "login_denied";
        }
        return "normal";
    }

    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅查询组件不可用");
        }
        return mapper;
    }

    /**
     * 构造保持插入顺序的策略行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
