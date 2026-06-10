package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户成功工作台服务，聚合续约风险、临期合同、待办、工单和最近拜访。
 */
@Service
public class TenantCustomerSuccessWorkbenchService {
    private final ObjectProvider<TenantRenewalRiskService> renewalRiskServiceProvider;
    private final ObjectProvider<TenantContractRenewalService> contractRenewalServiceProvider;
    private final ObjectProvider<TenantRenewalOpportunityService> renewalOpportunityServiceProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;

    /**
     * 注入工作台读模型依赖，所有数据二次按租户和负责人范围收敛。
     */
    @Autowired
    public TenantCustomerSuccessWorkbenchService(ObjectProvider<TenantRenewalRiskService> renewalRiskServiceProvider,
                                                 ObjectProvider<TenantContractRenewalService> contractRenewalServiceProvider,
                                                 ObjectProvider<TenantRenewalOpportunityService> renewalOpportunityServiceProvider,
                                                 ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                                 ObjectProvider<TicketMapper> ticketMapperProvider,
                                                 ObjectProvider<VisitPlanMapper> visitPlanMapperProvider) {
        this.renewalRiskServiceProvider = renewalRiskServiceProvider;
        this.contractRenewalServiceProvider = contractRenewalServiceProvider;
        this.renewalOpportunityServiceProvider = renewalOpportunityServiceProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
    }

    /**
     * 查询客户成功工作台数据，结构化输出适配前端卡片、列表和筛选。
     */
    public Map<String, Object> workbench(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> filters) {
        Long ownerScope = ownerScope(currentUserId, roleCode, optionalLong(filters, "ownerUserId"));
        Map<String, Object> serviceFilters = new LinkedHashMap<>();
        if (filters != null) {
            serviceFilters.putAll(filters);
        }
        if (ownerScope != null) {
            serviceFilters.put("ownerUserId", ownerScope);
        }
        List<Map<String, Object>> highRiskCustomers = highRiskCustomers(tenantId, currentUserId, roleCode, serviceFilters, ownerScope);
        List<Map<String, Object>> expiringContracts = expiringContracts(tenantId, currentUserId, roleCode);
        List<Map<String, Object>> renewalOpportunitySuggestions = renewalOpportunitySuggestions(tenantId, currentUserId, roleCode, serviceFilters);
        List<Map<String, Object>> overdueFollowTasks = overdueFollowTasks(tenantId, ownerScope);
        List<Map<String, Object>> openTickets = openTickets(tenantId, ownerScope, filters);
        List<Map<String, Object>> recentVisits = recentVisits(tenantId, ownerScope);
        return row("summary", row("highRiskCustomerCount", highRiskCustomers.size(),
                        "expiringContractCount", expiringContracts.size(),
                        "renewalOpportunitySuggestionCount", renewalOpportunitySuggestions.size(),
                        "openTicketCount", openTickets.size(),
                        "overdueFollowTaskCount", overdueFollowTasks.size()),
                "highRiskCustomers", highRiskCustomers,
                "expiringContracts", expiringContracts,
                "renewalOpportunitySuggestions", renewalOpportunitySuggestions,
                "openTickets", openTickets,
                "overdueFollowTasks", overdueFollowTasks,
                "recentVisits", recentVisits);
    }

    private List<Map<String, Object>> highRiskCustomers(Long tenantId, Long currentUserId, String roleCode,
                                                        Map<String, Object> filters, Long ownerScope) {
        TenantRenewalRiskService service = renewalRiskServiceProvider == null ? null : renewalRiskServiceProvider.getIfAvailable();
        List<Map<String, Object>> risks = service == null ? new ArrayList<Map<String, Object>>()
                : service.renewalRisks(tenantId, currentUserId, roleCode, filters);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> risk : risks) {
            if ("high".equals(String.valueOf(risk.get("riskLevel"))) && matchesOwner(risk.get("ownerUserId"), ownerScope)
                    && matchesSuccessStage(risk, filters)) {
                rows.add(risk);
            }
        }
        return rows;
    }

    private List<Map<String, Object>> expiringContracts(Long tenantId, Long currentUserId, String roleCode) {
        TenantContractRenewalService service = contractRenewalServiceProvider == null ? null : contractRenewalServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.expiringContracts(tenantId, currentUserId, roleCode);
    }

    private List<Map<String, Object>> renewalOpportunitySuggestions(Long tenantId, Long currentUserId, String roleCode,
                                                                    Map<String, Object> filters) {
        TenantRenewalOpportunityService service = renewalOpportunityServiceProvider == null
                ? null : renewalOpportunityServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>()
                : service.renewalOpportunitySuggestions(tenantId, currentUserId, roleCode, filters);
    }

    private List<Map<String, Object>> overdueFollowTasks(Long tenantId, Long ownerScope) {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FollowTask task : safeList(mapper.selectList(new QueryWrapper<FollowTask>().eq("tenant_id", tenantId)))) {
            if (task != null && tenantId.equals(task.getTenantId()) && matchesOwner(task.getOwnerUserId(), ownerScope)
                    && "pending".equals(task.getStatus()) && task.getDueAt() != null
                    && task.getDueAt().isBefore(LocalDateTime.now())) {
                rows.add(row("taskId", task.getId(), "customerId", task.getSourceId(),
                        "sourceType", task.getSourceType(), "title", task.getTitle(),
                        "ownerUserId", task.getOwnerUserId(), "dueAt", task.getDueAt()));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> openTickets(Long tenantId, Long ownerScope, Map<String, Object> filters) {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Ticket ticket : safeList(mapper.selectList(new QueryWrapper<Ticket>().eq("tenant_id", tenantId)))) {
            if (ticket != null && tenantId.equals(ticket.getTenantId()) && matchesOwner(ticket.getOwnerUserId(), ownerScope)
                    && !"closed".equals(ticket.getTicketStatus()) && !"resolved".equals(ticket.getTicketStatus())
                    && matchesTicketOperations(ticket, filters)) {
                rows.add(row("ticketId", ticket.getId(), "customerId", ticket.getCustomerId(),
                        "title", ticket.getTitle(), "priority", ticket.getPriority(),
                        "ticketStatus", ticket.getTicketStatus(), "ownerUserId", ticket.getOwnerUserId(),
                        "queueCode", ticket.getQueueCode(), "firstResponseDueAt", ticket.getFirstResponseDueAt(),
                        "resolveDueAt", ticket.getResolveDueAt(),
                        "slaPaused", Boolean.TRUE.equals(ticket.getSlaPaused()),
                        "slaBreached", Boolean.TRUE.equals(ticket.getSlaBreached()),
                        "escalationLevel", ticket.getEscalationLevel(),
                        "reopenCount", ticket.getReopenCount()));
            }
        }
        return rows;
    }

    private List<Map<String, Object>> recentVisits(Long tenantId, Long ownerScope) {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VisitPlan visit : safeList(mapper.selectList(new QueryWrapper<VisitPlan>().eq("tenant_id", tenantId)))) {
            if (visit != null && tenantId.equals(visit.getTenantId()) && matchesOwner(visit.getOwnerUserId(), ownerScope)
                    && visit.getPlannedAt() != null && !visit.getPlannedAt().isAfter(LocalDateTime.now())) {
                rows.add(row("visitId", visit.getId(), "customerId", visit.getCustomerId(),
                        "ownerUserId", visit.getOwnerUserId(), "purpose", visit.getPurpose(),
                        "visitStatus", visit.getVisitStatus(), "plannedAt", visit.getPlannedAt()));
            }
        }
        return rows;
    }

    private Long ownerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        return "member".equals(roleCode) ? currentUserId : requestedOwnerUserId;
    }

    private boolean matchesOwner(Object ownerUserId, Long ownerScope) {
        return ownerScope == null || (ownerUserId != null && ownerScope.equals(longValue(ownerUserId)));
    }

    private boolean matchesSuccessStage(Map<String, Object> risk, Map<String, Object> filters) {
        String successStage = optionalString(filters, "successStage");
        return successStage == null || successStage.equals(risk.get("lifecycleStage")) || successStage.equals(risk.get("successStage"));
    }

    /**
     * 按工单状态和队列收敛运营列表，筛选只会减少服务端已授权范围。
     */
    private boolean matchesTicketOperations(Ticket ticket, Map<String, Object> filters) {
        String ticketStatus = optionalString(filters, "ticketStatus");
        String queueCode = optionalString(filters, "queueCode");
        return (ticketStatus == null || ticketStatus.equals(ticket.getTicketStatus()))
                && (queueCode == null || queueCode.equals(ticket.getQueueCode()));
    }

    private Long optionalLong(Map<String, Object> filters, String key) {
        String value = optionalString(filters, key);
        return value == null ? null : Long.valueOf(value);
    }

    private String optionalString(Map<String, Object> filters, String key) {
        if (filters == null || filters.get(key) == null || String.valueOf(filters.get(key)).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(filters.get(key)).trim();
    }

    private Long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : Long.valueOf(String.valueOf(value));
    }

    private <T> List<T> safeList(List<T> rows) {
        return rows == null ? new ArrayList<T>() : rows;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
