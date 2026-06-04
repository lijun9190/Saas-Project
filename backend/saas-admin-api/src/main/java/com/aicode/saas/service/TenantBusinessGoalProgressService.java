package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.BusinessGoalMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitResultMapper;
import com.aicode.saas.module.crm.model.BusinessGoal;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户经营目标达成率服务，按已有 CRM 经营数据计算目标进度和排名。
 */
@Service
public class TenantBusinessGoalProgressService {
    private final ObjectProvider<BusinessGoalMapper> businessGoalMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<VisitResultMapper> visitResultMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入目标、CRM 数据源和权限服务，金额展示必须在服务端完成脱敏判断。
     */
    @Autowired
    public TenantBusinessGoalProgressService(ObjectProvider<BusinessGoalMapper> businessGoalMapperProvider,
                                             ObjectProvider<ContractMapper> contractMapperProvider,
                                             ObjectProvider<VisitResultMapper> visitResultMapperProvider,
                                             ObjectProvider<TicketMapper> ticketMapperProvider,
                                             ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                             RbacPermissionService rbacPermissionService) {
        this.businessGoalMapperProvider = businessGoalMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.visitResultMapperProvider = visitResultMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询目标达成进度，完成率按真实比例输出，超过 100% 不截断。
     */
    public List<Map<String, Object>> progress(Long tenantId, Long userId, String roleCode, Map<String, Object> params) {
        List<BusinessGoal> goals = activeGoals(tenantId, params);
        List<Contract> contracts = contracts(tenantId);
        List<VisitResult> visits = visits(tenantId);
        List<Ticket> tickets = tickets(tenantId);
        List<FollowTask> followTasks = followTasks(tenantId);
        boolean canViewAmount = canViewAmount(roleCode);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (BusinessGoal goal : goals) {
            long actualValue = actualValue(goal, contracts, visits, tickets, followTasks);
            long targetValue = goal.getTargetValue() == null ? 0L : goal.getTargetValue();
            long gapValue = targetValue - actualValue;
            int completionRate = targetValue <= 0 ? 0 : (int) (actualValue * 100L / targetValue);
            boolean amountMetric = isAmountMetric(goal.getMetricCode());
            Map<String, Object> row = row("id", goal.getId(), "tenantId", goal.getTenantId(),
                    "metricCode", goal.getMetricCode(), "periodType", goal.getPeriodType(),
                    "periodKey", goal.getPeriodKey(), "dimensionType", goal.getDimensionType(),
                    "departmentId", goal.getDepartmentId(), "ownerUserId", goal.getOwnerUserId(),
                    "targetValue", targetValue, "actualValue", actualValue, "completionRate", completionRate,
                    "gapValue", gapValue, "amountMasked", false);
            row.put("_rankValue", actualValue);
            if (amountMetric && !canViewAmount) {
                // 金额类目标即使计算完成，也不能向无权限用户返回金额原值。
                row.put("actualValue", null);
                row.put("gapValue", null);
                row.put("completionRate", null);
                row.put("actualValueText", "需金额权限");
                row.put("amountMasked", true);
            }
            rows.add(row);
        }
        rows.sort(Comparator.comparingLong(row -> -Long.valueOf(String.valueOf(row.get("_rankValue")))));
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).put("rank", i + 1);
            rows.get(i).remove("_rankValue");
        }
        return rows;
    }

    /**
     * active 目标查询必须按租户和周期收敛，避免跨租户目标参与进度计算。
     */
    private List<BusinessGoal> activeGoals(Long tenantId, Map<String, Object> params) {
        QueryWrapper<BusinessGoal> wrapper = new QueryWrapper<BusinessGoal>()
                .eq("tenant_id", tenantId)
                .eq("status", "active")
                .orderByDesc("created_at");
        if (params.get("periodType") != null) {
            wrapper.eq("period_type", String.valueOf(params.get("periodType")));
        }
        if (params.get("periodKey") != null) {
            wrapper.eq("period_key", String.valueOf(params.get("periodKey")));
        }
        BusinessGoalMapper mapper = requireBusinessGoalMapper();
        List<BusinessGoal> rows = mapper.selectList(wrapper);
        return rows == null ? new ArrayList<BusinessGoal>() : rows;
    }

    private long actualValue(BusinessGoal goal, List<Contract> contracts, List<VisitResult> visits,
                             List<Ticket> tickets, List<FollowTask> followTasks) {
        if (isAmountMetric(goal.getMetricCode())) {
            return contractAmount(goal, contracts);
        }
        if ("visit_count".equals(goal.getMetricCode())) {
            return visits.stream().filter(visit -> matchesGoal(goal, visit.getTenantId(), visit.getOwnerUserId())).count();
        }
        if ("ticket_response".equals(goal.getMetricCode())) {
            return tickets.stream().filter(ticket -> matchesGoal(goal, ticket.getTenantId(), ticket.getOwnerUserId())).count();
        }
        if ("follow_completion_rate".equals(goal.getMetricCode())) {
            long total = followTasks.stream().filter(task -> matchesGoal(goal, task.getTenantId(), task.getOwnerUserId())).count();
            long completed = followTasks.stream().filter(task -> matchesGoal(goal, task.getTenantId(), task.getOwnerUserId()))
                    .filter(task -> "completed".equals(task.getStatus())).count();
            return total == 0 ? 0 : completed * 100 / total;
        }
        return 0L;
    }

    /**
     * 金额类目标复用合同金额作为第一版统一经营口径，后续回款表落地后可在此切换真实回款来源。
     */
    private long contractAmount(BusinessGoal goal, List<Contract> contracts) {
        long total = 0L;
        for (Contract contract : contracts) {
            if (contract != null && matchesGoal(goal, contract.getTenantId(), contract.getCreatedByUserId())
                    && !"terminated".equals(contract.getContractStatus())) {
                total += contract.getAmountCent() == null ? 0L : contract.getAmountCent();
            }
        }
        return total;
    }

    private boolean matchesGoal(BusinessGoal goal, Long tenantId, Long ownerUserId) {
        if (!goal.getTenantId().equals(tenantId)) {
            return false;
        }
        if ("owner".equals(goal.getDimensionType())) {
            return goal.getOwnerUserId() != null && goal.getOwnerUserId().equals(ownerUserId);
        }
        return true;
    }

    private boolean isAmountMetric(String metricCode) {
        return "new_contract_amount".equals(metricCode)
                || "renewal_amount".equals(metricCode)
                || "payment_amount".equals(metricCode);
    }

    private boolean canViewAmount(String roleCode) {
        if (rbacPermissionService == null) {
            return false;
        }
        List<String> permissions = rbacPermissionService.permissionCodes("tenant", roleCode);
        return permissions.contains("crm.metrics.amount.view") || permissions.contains("crm.manage");
    }

    private List<Contract> contracts(Long tenantId) {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Contract> rows = mapper.selectList(new QueryWrapper<Contract>().eq("tenant_id", tenantId));
        return rows == null ? new ArrayList<Contract>() : rows;
    }

    private List<VisitResult> visits(Long tenantId) {
        VisitResultMapper mapper = visitResultMapperProvider == null ? null : visitResultMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<VisitResult> rows = mapper.selectList(new QueryWrapper<VisitResult>().eq("tenant_id", tenantId));
        return rows == null ? new ArrayList<VisitResult>() : rows;
    }

    private List<Ticket> tickets(Long tenantId) {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Ticket> rows = mapper.selectList(new QueryWrapper<Ticket>().eq("tenant_id", tenantId));
        return rows == null ? new ArrayList<Ticket>() : rows;
    }

    private List<FollowTask> followTasks(Long tenantId) {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<FollowTask> rows = mapper.selectList(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId));
        return rows == null ? new ArrayList<FollowTask>() : rows;
    }

    private BusinessGoalMapper requireBusinessGoalMapper() {
        BusinessGoalMapper mapper = businessGoalMapperProvider == null ? null : businessGoalMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("经营目标组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
