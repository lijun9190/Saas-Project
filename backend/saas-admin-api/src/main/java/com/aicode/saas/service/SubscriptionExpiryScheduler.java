package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订阅到期自动调度任务，按配置周期触发现有套餐权益服务完成过期降级处理。
 */
@Component
public class SubscriptionExpiryScheduler {
    private final PlanEntitlementService entitlementService;
    private final SubscriptionExpiryJobMonitor jobMonitor;
    private final TenantSqlScopeExecutor tenantSqlScopeExecutor;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入套餐权益服务和任务观测服务，调度层只负责任务触发、失败观测和复用现有降级逻辑。
     */
    public SubscriptionExpiryScheduler(PlanEntitlementService entitlementService,
                                       SubscriptionExpiryJobMonitor jobMonitor) {
        this(entitlementService, jobMonitor, new TenantSqlScopeExecutor(), null);
    }

    /**
     * 注入套餐权益、任务观测和租户 SQL 执行器，平台批处理必须显式声明跨租户原因。
     */
    public SubscriptionExpiryScheduler(PlanEntitlementService entitlementService,
                                       SubscriptionExpiryJobMonitor jobMonitor,
                                       TenantSqlScopeExecutor tenantSqlScopeExecutor) {
        this(entitlementService, jobMonitor, tenantSqlScopeExecutor, null);
    }

    /**
     * 注入调度任务全部依赖，可选审计 Mapper 通过 Provider 延迟获取以兼容无审计表环境。
     */
    @Autowired
    public SubscriptionExpiryScheduler(PlanEntitlementService entitlementService,
                                       SubscriptionExpiryJobMonitor jobMonitor,
                                       TenantSqlScopeExecutor tenantSqlScopeExecutor,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.entitlementService = entitlementService;
        this.jobMonitor = jobMonitor;
        this.tenantSqlScopeExecutor = tenantSqlScopeExecutor == null
                ? new TenantSqlScopeExecutor() : tenantSqlScopeExecutor;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 定时处理已过期订阅，默认启动后 1 分钟首次执行，之后每小时执行一次，可通过配置覆盖。
     */
    @Scheduled(
            initialDelayString = "${saas.subscription.expiry-scheduler.initial-delay-ms:60000}",
            fixedDelayString = "${saas.subscription.expiry-scheduler.fixed-delay-ms:3600000}"
    )
    public void downgradeExpiredSubscriptions() {
        // 复用统一降级服务并记录最近一次运行快照，保证自动调度失败能被内测排查。
        PlanEntitlementService.SubscriptionDowngradeSummary summary = tenantSqlScopeExecutor.withBypass(
                "subscription-expiry-scheduler",
                () -> jobMonitor.observeDowngradeRun(entitlementService::downgradeExpiredSubscriptionsWithSummary));
        writeSchedulerAudit(summary);
    }

    /**
     * 自动调度成功后写入平台级批处理审计摘要，统计口径与平台手动触发保持一致且不记录订阅明细。
     */
    private void writeSchedulerAudit(PlanEntitlementService.SubscriptionDowngradeSummary summary) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null
                ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null || summary == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, null, "subscription.expired_downgrade_triggered",
                "调度触发订阅到期降级，候选=" + summary.getCandidateCount()
                        + "，处理=" + summary.getProcessedCount()
                        + "，降级=" + summary.getDowngradedCount()
                        + "，修复=" + summary.getRepairedCount()
                        + "，跳过=" + summary.getSkippedCount()));
    }
}
