package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户销售风险自动化扫描服务，通过显式命令扫描临期商机和逾期任务。
 */
@Service
public class TenantSalesAutomationScanService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final TenantAutomationExecutionService automationExecutionService;

    /**
     * 注入风险对象 Mapper 和自动化执行器，扫描与工作台查询保持完全分离。
     */
    public TenantSalesAutomationScanService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                            ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                            TenantAutomationExecutionService automationExecutionService) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 扫描当前租户销售风险并触发规则，返回扫描数量供调度任务或管理入口审计。
     */
    public Map<String, Object> scan(Long tenantId, Long actorUserId) {
        LocalDate today = LocalDate.now();
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("status", "open")
                .lt("expected_close_date", today));
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>()
                .eq("tenant_id", tenantId)
                .eq("status", "pending")
                .lt("due_at", today.atStartOfDay()));
        int opportunityCount = 0;
        int taskCount = 0;
        if (opportunities != null) {
            for (Opportunity opportunity : opportunities) {
                if (opportunity == null || !tenantId.equals(opportunity.getTenantId())) {
                    continue;
                }
                automationExecutionService.executeObjectTriggeredRules(tenantId, actorUserId,
                        "opportunity_close_due", "opportunity", opportunity.getId(), row(
                                "ownerUserId", opportunity.getOwnerUserId(),
                                "amountCent", opportunity.getAmountCent(),
                                "stage", opportunity.getStage()));
                opportunityCount++;
            }
        }
        if (tasks != null) {
            for (FollowTask task : tasks) {
                if (task == null || !tenantId.equals(task.getTenantId())) {
                    continue;
                }
                automationExecutionService.executeObjectTriggeredRules(tenantId, actorUserId,
                        "task_overdue", "task", task.getId(), row("ownerUserId", task.getOwnerUserId()));
                taskCount++;
            }
        }
        return row("opportunityCount", opportunityCount, "taskCount", taskCount,
                "scannedCount", opportunityCount + taskCount);
    }

    /**
     * 获取商机 Mapper，显式扫描必须真实读取当前租户业务数据。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取任务 Mapper，显式扫描必须真实读取当前租户待办数据。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务数据源不可用");
        }
        return mapper;
    }

    /**
     * 构造稳定有序的扫描结果和自动化事实。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
