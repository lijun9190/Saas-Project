package com.aicode.saas.service;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 租户客户生命周期服务，负责按成交和跟进数据计算客户默认生命周期阶段。
 */
@Service
public class TenantCustomerLifecycleService {
    private static final int DORMANT_DAYS = 30;
    private static final int RISK_DAYS = 60;

    /**
     * 使用当前时间计算客户默认生命周期，供列表、详情和自动化规则复用同一口径。
     */
    public String resolveDefaultLifecycleStage(Customer customer, List<FollowTask> followTasks,
                                               List<Opportunity> opportunities) {
        return resolveDefaultLifecycleStage(customer, followTasks, opportunities, LocalDateTime.now());
    }

    /**
     * 使用指定基准时间计算客户默认生命周期，便于测试和定时任务获得稳定结果。
     */
    public String resolveDefaultLifecycleStage(Customer customer, List<FollowTask> followTasks,
                                               List<Opportunity> opportunities, LocalDateTime now) {
        if (customer == null) {
            return "prospect";
        }
        if (customer.getLastDealAt() != null || hasWonOpportunity(customer, opportunities)) {
            return "won";
        }
        LocalDateTime latestFollowAt = latestCompletedFollowAt(customer, followTasks);
        LocalDateTime baseline = latestFollowAt == null ? customer.getCreatedAt() : latestFollowAt;
        if (baseline == null) {
            return "prospect";
        }
        long days = ChronoUnit.DAYS.between(baseline.toLocalDate(), now.toLocalDate());
        if (days >= RISK_DAYS) {
            return "risk";
        }
        if (days >= DORMANT_DAYS) {
            return "dormant";
        }
        return latestFollowAt == null ? "prospect" : "active";
    }

    /**
     * 判断客户是否存在当前租户当前客户下的赢单商机，避免其他客户商机影响生命周期。
     */
    private boolean hasWonOpportunity(Customer customer, List<Opportunity> opportunities) {
        if (opportunities == null) {
            return false;
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null
                    && customer.getTenantId().equals(opportunity.getTenantId())
                    && customer.getId().equals(opportunity.getCustomerId())
                    && ("won".equals(opportunity.getStatus()) || "won".equals(opportunity.getStage()))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 读取客户最近一次已完成跟进时间，只接受当前租户当前客户的已完成任务。
     */
    private LocalDateTime latestCompletedFollowAt(Customer customer, List<FollowTask> followTasks) {
        LocalDateTime latest = null;
        if (followTasks == null) {
            return null;
        }
        for (FollowTask task : followTasks) {
            if (task == null
                    || !customer.getTenantId().equals(task.getTenantId())
                    || !"customer".equals(task.getSourceType())
                    || !customer.getId().equals(task.getSourceId())
                    || !"completed".equals(task.getStatus())
                    || task.getCompletedAt() == null) {
                continue;
            }
            if (latest == null || task.getCompletedAt().isAfter(latest)) {
                latest = task.getCompletedAt();
            }
        }
        return latest;
    }
}
