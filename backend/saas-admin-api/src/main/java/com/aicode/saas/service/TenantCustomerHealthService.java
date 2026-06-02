package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户健康度服务，统一聚合客户经营基础数据、可解释健康评分和续约风险识别口径。
 */
@Service
public class TenantCustomerHealthService {
    private static final int CONTRACT_EXPIRING_DAYS = 30;
    private static final int STALE_FOLLOW_DAYS = 30;
    private static final int STALE_VISIT_DAYS = 60;
    private static final int STAGNANT_RENEWAL_DAYS = 14;

    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<CustomerAttachmentMapper> attachmentMapperProvider;

    /**
     * 注入客户健康度聚合所需 Mapper，所有读取都由服务端按租户和负责人范围二次收敛。
     */
    @Autowired
    public TenantCustomerHealthService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<ContractMapper> contractMapperProvider,
                                       ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                       ObjectProvider<TicketMapper> ticketMapperProvider,
                                       ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                       ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider,
                                       ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                       ObjectProvider<CustomerAttachmentMapper> attachmentMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.visitCheckinMapperProvider = visitCheckinMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.attachmentMapperProvider = attachmentMapperProvider;
    }

    /**
     * 分页查询客户健康度列表，筛选条件只会缩小当前用户可见客户范围。
     */
    public Map<String, Object> customerHealthPage(Long tenantId, Long currentUserId, String roleCode,
                                                  Map<String, Object> filters, long page, long pageSize) {
        Long ownerScope = effectiveOwnerScope(currentUserId, roleCode, longFilter(filters, "ownerUserId"));
        Page<Customer> pageResult = requireCustomerMapper().selectPage(
                new Page<Customer>(normalizePage(page), normalizePageSize(pageSize)),
                customerQuery(tenantId, ownerScope, filters).orderByDesc("created_at"));
        List<Map<String, Object>> records = new ArrayList<>();
        for (Customer customer : safeList(pageResult.getRecords())) {
            if (!isVisibleCustomer(customer, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> row = healthRow(tenantId, customer);
            if (matchesListFilters(row, filters)) {
                records.add(row);
            }
        }
        return row("records", records, "total", (long) records.size(),
                "page", normalizePage(page), "pageSize", normalizePageSize(pageSize));
    }

    /**
     * 查询单客户健康详情，详情包含完整扣分原因但不暴露附件存储键或本地路径。
     */
    public Map<String, Object> customerHealthDetail(Long tenantId, Long currentUserId, String roleCode,
                                                    Long customerId) {
        Long ownerScope = effectiveOwnerScope(currentUserId, roleCode, null);
        Customer customer = requireCustomerMapper().selectOne(customerQuery(tenantId, ownerScope, null)
                .eq("id", customerId));
        if (!isVisibleCustomer(customer, tenantId, ownerScope)) {
            throw new IllegalStateException("无权读取客户健康度");
        }
        return healthRow(tenantId, customer);
    }

    /**
     * 识别当前可见客户的续约风险，输出风险等级、金额、解释原因和建议动作。
     */
    public List<Map<String, Object>> renewalRisks(Long tenantId, Long currentUserId, String roleCode,
                                                  Map<String, Object> filters) {
        Long ownerScope = effectiveOwnerScope(currentUserId, roleCode, longFilter(filters, "ownerUserId"));
        List<Map<String, Object>> risks = new ArrayList<>();
        for (Customer customer : safeList(requireCustomerMapper().selectList(customerQuery(tenantId, ownerScope, filters)))) {
            if (!isVisibleCustomer(customer, tenantId, ownerScope)) {
                continue;
            }
            Map<String, Object> risk = renewalRiskRow(tenantId, customer);
            if (!((List<?>) risk.get("riskReasons")).isEmpty() && matchesRiskFilters(risk, filters)) {
                risks.add(risk);
            }
        }
        risks.sort(Comparator.comparing(row -> String.valueOf(((Map<String, Object>) row).get("riskLevel"))));
        return risks;
    }

    /**
     * 聚合单客户健康读模型，后续工作台和风险预警都复用这一份基础口径。
     */
    private Map<String, Object> healthRow(Long tenantId, Customer customer) {
        List<Contract> contracts = contracts(tenantId, customer.getId());
        List<Opportunity> opportunities = opportunities(tenantId, customer.getId());
        List<Ticket> tickets = tickets(tenantId, customer.getId());
        List<VisitPlan> visitPlans = visitPlans(tenantId, customer.getId());
        List<VisitCheckin> checkins = visitCheckins(tenantId, customer.getId());
        List<FollowTask> tasks = followTasks(tenantId, customer.getId());
        List<CustomerAttachment> attachments = attachments(tenantId, customer.getId());
        List<Map<String, Object>> reasons = healthReasons(contracts, opportunities, tickets, visitPlans, checkins, tasks, attachments);
        int score = healthScore(reasons);
        return row(
                "customerId", customer.getId(),
                "customerName", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(),
                "lifecycleStage", customer.getLifecycleStage(),
                "priority", customer.getPriority(),
                "activeContractCount", countActiveContracts(contracts),
                "nearestContractExpireDate", nearestContractExpireDate(contracts),
                "openOpportunityCount", countOpenOpportunities(opportunities),
                "openTicketCount", countOpenTickets(tickets),
                "pendingTaskCount", countPendingTasks(tasks),
                "visitCount", countCurrentRows(visitPlans),
                "attachmentCount", countCurrentRows(attachments),
                "lastActivityAt", latestActivityAt(customer, contracts, opportunities, tickets, visitPlans, checkins, tasks, attachments),
                "healthScore", score,
                "healthLevel", healthLevel(score),
                "healthReasons", reasons
        );
    }

    /**
     * 计算健康扣分原因，每个原因都携带关联对象类型和编号，便于人工解释。
     */
    private List<Map<String, Object>> healthReasons(List<Contract> contracts, List<Opportunity> opportunities,
                                                    List<Ticket> tickets, List<VisitPlan> visitPlans,
                                                    List<VisitCheckin> checkins, List<FollowTask> tasks,
                                                    List<CustomerAttachment> attachments) {
        List<Map<String, Object>> reasons = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (Contract contract : contracts) {
            if (isActiveContract(contract) && contract.getExpireDate() != null
                    && !contract.getExpireDate().isBefore(today)
                    && !contract.getExpireDate().isAfter(today.plusDays(CONTRACT_EXPIRING_DAYS))) {
                reasons.add(reason("contract_expiring", "合同即将在30天内到期", 20,
                        "contract", contract.getId(), "确认续约计划"));
            }
        }
        for (Ticket ticket : tickets) {
            if (isOpenTicket(ticket) && isHighPriority(ticket.getPriority())) {
                reasons.add(reason("open_high_priority_ticket", "存在高优先级未解决工单", 20,
                        "ticket", ticket.getId(), "优先处理客户问题"));
            }
        }
        if (isStaleFollow(tasks)) {
            reasons.add(reason("long_time_no_follow", "长期无有效跟进", 15,
                    "follow_task", latestTaskId(tasks), "补充客户跟进"));
        }
        if (isStaleVisit(visitPlans, checkins)) {
            reasons.add(reason("long_time_no_visit", "长期无拜访记录", 10,
                    "visit", latestVisitId(visitPlans, checkins), "安排客户拜访"));
        }
        if (hasExpiringContractWithoutRenewalOpportunity(contracts, opportunities)) {
            reasons.add(reason("renewal_opportunity_missing", "临期合同缺少续约商机", 20,
                    "contract", firstExpiringContractId(contracts), "创建续约商机"));
        }
        if (attachments.isEmpty()) {
            reasons.add(reason("profile_attachment_missing", "客户关键资料附件不完整", 5,
                    "customer_attachment", null, "补充客户资料"));
        }
        return reasons;
    }

    /**
     * 生成单客户续约风险结果，风险金额优先使用合同金额，缺失时回退续约商机预计金额。
     */
    private Map<String, Object> renewalRiskRow(Long tenantId, Customer customer) {
        List<Contract> contracts = contracts(tenantId, customer.getId());
        List<Opportunity> opportunities = opportunities(tenantId, customer.getId());
        List<Ticket> tickets = tickets(tenantId, customer.getId());
        List<VisitPlan> visits = visitPlans(tenantId, customer.getId());
        List<Map<String, Object>> reasons = new ArrayList<>();
        List<Map<String, Object>> actions = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (Contract contract : contracts) {
            if (!isActiveContract(contract) || contract.getExpireDate() == null) {
                continue;
            }
            if (contract.getExpireDate().isBefore(today)) {
                reasons.add(reason("contract_expired", "合同已过期未完成续约", 35,
                        "contract", contract.getId(), "立即确认续约状态"));
                actions.add(action("confirm_renewal_status", "确认合同续约状态"));
            } else if (!contract.getExpireDate().isAfter(today.plusDays(CONTRACT_EXPIRING_DAYS))) {
                reasons.add(reason("contract_expiring", "合同即将在30天内到期", 20,
                        "contract", contract.getId(), "推进续约沟通"));
                actions.add(action("start_renewal_follow", "推进续约沟通"));
            }
            if (!hasOpenRenewalOpportunity(opportunities)) {
                reasons.add(reason("renewal_opportunity_missing", "临期合同缺少续约商机", 25,
                        "contract", contract.getId(), "创建续约商机"));
                actions.add(action("create_renewal_opportunity", "创建续约商机"));
            }
        }
        for (Opportunity opportunity : opportunities) {
            if (isOpenRenewalOpportunity(opportunity) && isStagnantOpportunity(opportunity)) {
                reasons.add(reason("renewal_opportunity_stagnant", "续约商机超过14天未推进", 20,
                        "opportunity", opportunity.getId(), "更新续约商机阶段"));
                actions.add(action("update_renewal_stage", "更新续约商机阶段"));
            }
        }
        for (Ticket ticket : tickets) {
            if (isOpenTicket(ticket) && isHighPriority(ticket.getPriority())) {
                reasons.add(reason("high_risk_ticket", "近期存在高风险未解决工单", 20,
                        "ticket", ticket.getId(), "先处理高风险工单"));
                actions.add(action("process_high_risk_ticket", "先处理高风险工单"));
            }
        }
        if (isStaleVisit(visits, new ArrayList<VisitCheckin>())) {
            reasons.add(reason("long_time_no_visit", "长期无拜访客户", 10,
                    "visit", latestVisitId(visits, new ArrayList<VisitCheckin>()), "安排续约拜访"));
            actions.add(action("schedule_renewal_visit", "安排续约拜访"));
        }
        int riskScore = sumPenalty(reasons);
        return row("customerId", customer.getId(), "customerName", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(), "riskLevel", renewalRiskLevel(riskScore),
                "riskAmountCent", renewalRiskAmount(contracts, opportunities), "riskReasons", reasons,
                "suggestedActions", deduplicateActions(actions));
    }

    private QueryWrapper<Customer> customerQuery(Long tenantId, Long ownerScope, Map<String, Object> filters) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        String lifecycleStage = stringFilter(filters, "lifecycleStage");
        if (lifecycleStage != null) {
            query.eq("lifecycle_stage", lifecycleStage);
        }
        return query;
    }

    private boolean matchesListFilters(Map<String, Object> row, Map<String, Object> filters) {
        String healthLevel = stringFilter(filters, "healthLevel");
        if (healthLevel != null && !healthLevel.equals(row.get("healthLevel"))) {
            return false;
        }
        String healthStatus = stringFilter(filters, "healthStatus");
        if (healthStatus != null && !healthStatus.equals(row.get("healthLevel"))) {
            return false;
        }
        String contractExpireEnd = stringFilter(filters, "contractExpireEnd");
        if (contractExpireEnd != null && row.get("nearestContractExpireDate") instanceof LocalDate) {
            LocalDate expireEnd = LocalDate.parse(contractExpireEnd);
            return !((LocalDate) row.get("nearestContractExpireDate")).isAfter(expireEnd);
        }
        return true;
    }

    /**
     * 按风险等级收敛续约风险列表，风险原因仍由服务端统一计算。
     */
    private boolean matchesRiskFilters(Map<String, Object> risk, Map<String, Object> filters) {
        String riskLevel = stringFilter(filters, "riskLevel");
        return riskLevel == null || riskLevel.equals(risk.get("riskLevel"));
    }

    private List<Contract> contracts(Long tenantId, Long customerId) {
        ContractMapper mapper = mapper(contractMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentContracts(mapper.selectList(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId)), tenantId, customerId);
    }

    private List<Opportunity> opportunities(Long tenantId, Long customerId) {
        OpportunityMapper mapper = mapper(opportunityMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentOpportunities(mapper.selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId)), tenantId, customerId);
    }

    private List<Ticket> tickets(Long tenantId, Long customerId) {
        TicketMapper mapper = mapper(ticketMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentTickets(mapper.selectList(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId)), tenantId, customerId);
    }

    private List<VisitPlan> visitPlans(Long tenantId, Long customerId) {
        VisitPlanMapper mapper = mapper(visitPlanMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentVisitPlans(mapper.selectList(new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId)), tenantId, customerId);
    }

    private List<VisitCheckin> visitCheckins(Long tenantId, Long customerId) {
        VisitCheckinMapper mapper = mapper(visitCheckinMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentVisitCheckins(mapper.selectList(new QueryWrapper<VisitCheckin>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId)), tenantId, customerId);
    }

    private List<FollowTask> followTasks(Long tenantId, Long customerId) {
        FollowTaskMapper mapper = mapper(followTaskMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentTasks(mapper.selectList(new QueryWrapper<FollowTask>()
                .eq("tenant_id", tenantId).eq("source_type", "customer").eq("source_id", customerId)), tenantId, customerId);
    }

    private List<CustomerAttachment> attachments(Long tenantId, Long customerId) {
        CustomerAttachmentMapper mapper = mapper(attachmentMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        return currentAttachments(mapper.selectList(new QueryWrapper<CustomerAttachment>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId)), tenantId, customerId);
    }

    private List<Contract> currentContracts(List<Contract> rows, Long tenantId, Long customerId) {
        List<Contract> result = new ArrayList<>();
        for (Contract row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId()) && customerId.equals(row.getCustomerId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<Opportunity> currentOpportunities(List<Opportunity> rows, Long tenantId, Long customerId) {
        List<Opportunity> result = new ArrayList<>();
        for (Opportunity row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId()) && customerId.equals(row.getCustomerId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<Ticket> currentTickets(List<Ticket> rows, Long tenantId, Long customerId) {
        List<Ticket> result = new ArrayList<>();
        for (Ticket row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId()) && customerId.equals(row.getCustomerId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<VisitPlan> currentVisitPlans(List<VisitPlan> rows, Long tenantId, Long customerId) {
        List<VisitPlan> result = new ArrayList<>();
        for (VisitPlan row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId()) && customerId.equals(row.getCustomerId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<VisitCheckin> currentVisitCheckins(List<VisitCheckin> rows, Long tenantId, Long customerId) {
        List<VisitCheckin> result = new ArrayList<>();
        for (VisitCheckin row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId()) && customerId.equals(row.getCustomerId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<FollowTask> currentTasks(List<FollowTask> rows, Long tenantId, Long customerId) {
        List<FollowTask> result = new ArrayList<>();
        for (FollowTask row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId())
                    && "customer".equals(row.getSourceType()) && customerId.equals(row.getSourceId())) {
                result.add(row);
            }
        }
        return result;
    }

    private List<CustomerAttachment> currentAttachments(List<CustomerAttachment> rows, Long tenantId, Long customerId) {
        List<CustomerAttachment> result = new ArrayList<>();
        for (CustomerAttachment row : safeList(rows)) {
            if (row != null && tenantId.equals(row.getTenantId()) && customerId.equals(row.getCustomerId())) {
                result.add(row);
            }
        }
        return result;
    }

    private int healthScore(List<Map<String, Object>> reasons) {
        return Math.max(0, 100 - sumPenalty(reasons));
    }

    private int sumPenalty(List<Map<String, Object>> reasons) {
        int score = 0;
        for (Map<String, Object> reason : reasons) {
            score += intValue(reason.get("penalty"));
        }
        return score;
    }

    private String healthLevel(int score) {
        if (score >= 85) {
            return "healthy";
        }
        if (score >= 70) {
            return "watch";
        }
        if (score >= 60) {
            return "risk";
        }
        return "high_risk";
    }

    private String renewalRiskLevel(int riskScore) {
        if (riskScore >= 50) {
            return "high";
        }
        if (riskScore >= 25) {
            return "medium";
        }
        if (riskScore > 0) {
            return "low";
        }
        return "none";
    }

    private long renewalRiskAmount(List<Contract> contracts, List<Opportunity> opportunities) {
        for (Contract contract : contracts) {
            if (isActiveContract(contract) && contract.getAmountCent() != null && contract.getAmountCent() > 0) {
                return contract.getAmountCent();
            }
        }
        for (Opportunity opportunity : opportunities) {
            if (isOpenRenewalOpportunity(opportunity) && opportunity.getAmountCent() != null) {
                return opportunity.getAmountCent().longValue();
            }
        }
        return 0L;
    }

    private boolean hasExpiringContractWithoutRenewalOpportunity(List<Contract> contracts, List<Opportunity> opportunities) {
        return firstExpiringContractId(contracts) != null && !hasOpenRenewalOpportunity(opportunities);
    }

    private Long firstExpiringContractId(List<Contract> contracts) {
        LocalDate today = LocalDate.now();
        for (Contract contract : contracts) {
            if (isActiveContract(contract) && contract.getExpireDate() != null
                    && !contract.getExpireDate().isBefore(today)
                    && !contract.getExpireDate().isAfter(today.plusDays(CONTRACT_EXPIRING_DAYS))) {
                return contract.getId();
            }
        }
        return null;
    }

    private boolean hasOpenRenewalOpportunity(List<Opportunity> opportunities) {
        for (Opportunity opportunity : opportunities) {
            if (isOpenRenewalOpportunity(opportunity)) {
                return true;
            }
        }
        return false;
    }

    private boolean isOpenRenewalOpportunity(Opportunity opportunity) {
        return opportunity != null && "open".equals(opportunity.getStatus())
                && ("renewal".equals(opportunity.getStage())
                || containsText(opportunity.getName(), "续约")
                || containsText(opportunity.getName(), "renewal"));
    }

    private boolean isStagnantOpportunity(Opportunity opportunity) {
        LocalDateTime base = opportunity.getUpdatedAt() == null ? opportunity.getCreatedAt() : opportunity.getUpdatedAt();
        return base != null && ChronoUnit.DAYS.between(base.toLocalDate(), LocalDate.now()) > STAGNANT_RENEWAL_DAYS;
    }

    private boolean isStaleFollow(List<FollowTask> tasks) {
        LocalDateTime latest = null;
        for (FollowTask task : tasks) {
            LocalDateTime time = task.getCompletedAt() == null ? task.getUpdatedAt() : task.getCompletedAt();
            latest = latest(latest, time);
        }
        return latest == null || ChronoUnit.DAYS.between(latest.toLocalDate(), LocalDate.now()) > STALE_FOLLOW_DAYS;
    }

    private boolean isStaleVisit(List<VisitPlan> visits, List<VisitCheckin> checkins) {
        LocalDateTime latest = null;
        for (VisitPlan visit : visits) {
            latest = latest(latest, visit.getPlannedAt());
        }
        for (VisitCheckin checkin : checkins) {
            latest = latest(latest, checkin.getCheckedInAt());
        }
        return latest == null || ChronoUnit.DAYS.between(latest.toLocalDate(), LocalDate.now()) > STALE_VISIT_DAYS;
    }

    private Long latestTaskId(List<FollowTask> tasks) {
        return tasks.isEmpty() ? null : tasks.get(0).getId();
    }

    private Long latestVisitId(List<VisitPlan> visits, List<VisitCheckin> checkins) {
        if (!checkins.isEmpty()) {
            return checkins.get(0).getId();
        }
        return visits.isEmpty() ? null : visits.get(0).getId();
    }

    private LocalDateTime latestActivityAt(Customer customer, List<Contract> contracts, List<Opportunity> opportunities,
                                           List<Ticket> tickets, List<VisitPlan> visits, List<VisitCheckin> checkins,
                                           List<FollowTask> tasks, List<CustomerAttachment> attachments) {
        LocalDateTime latest = customer.getCreatedAt();
        for (Contract contract : contracts) {
            latest = latest(latest, contract.getUpdatedAt());
            latest = latest(latest, dateStart(contract.getSignedDate()));
        }
        for (Opportunity opportunity : opportunities) {
            latest = latest(latest, opportunity.getUpdatedAt());
        }
        for (Ticket ticket : tickets) {
            latest = latest(latest, ticket.getUpdatedAt());
        }
        for (VisitPlan visit : visits) {
            latest = latest(latest, visit.getPlannedAt());
        }
        for (VisitCheckin checkin : checkins) {
            latest = latest(latest, checkin.getCheckedInAt());
        }
        for (FollowTask task : tasks) {
            latest = latest(latest, task.getUpdatedAt());
        }
        for (CustomerAttachment attachment : attachments) {
            latest = latest(latest, attachment.getCreatedAt());
        }
        return latest;
    }

    private int countActiveContracts(List<Contract> contracts) {
        int count = 0;
        for (Contract contract : contracts) {
            if (isActiveContract(contract)) {
                count++;
            }
        }
        return count;
    }

    private LocalDate nearestContractExpireDate(List<Contract> contracts) {
        LocalDate nearest = null;
        for (Contract contract : contracts) {
            if (isActiveContract(contract) && contract.getExpireDate() != null
                    && (nearest == null || contract.getExpireDate().isBefore(nearest))) {
                nearest = contract.getExpireDate();
            }
        }
        return nearest;
    }

    private int countOpenOpportunities(List<Opportunity> opportunities) {
        int count = 0;
        for (Opportunity opportunity : opportunities) {
            if ("open".equals(opportunity.getStatus())) {
                count++;
            }
        }
        return count;
    }

    private int countOpenTickets(List<Ticket> tickets) {
        int count = 0;
        for (Ticket ticket : tickets) {
            if (isOpenTicket(ticket)) {
                count++;
            }
        }
        return count;
    }

    private int countPendingTasks(List<FollowTask> tasks) {
        int count = 0;
        for (FollowTask task : tasks) {
            if ("pending".equals(task.getStatus())) {
                count++;
            }
        }
        return count;
    }

    private int countCurrentRows(List<?> rows) {
        return rows == null ? 0 : rows.size();
    }

    private boolean isActiveContract(Contract contract) {
        return contract != null && ("active".equals(contract.getContractStatus()) || "signed".equals(contract.getContractStatus()));
    }

    private boolean isOpenTicket(Ticket ticket) {
        return ticket != null && !"closed".equals(ticket.getTicketStatus()) && !"resolved".equals(ticket.getTicketStatus());
    }

    private boolean isHighPriority(String priority) {
        return "high".equals(priority) || "urgent".equals(priority);
    }

    private Long effectiveOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if ("owner".equals(roleCode) || "admin".equals(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    private boolean isVisibleCustomer(Customer customer, Long tenantId, Long ownerScope) {
        return customer != null && tenantId.equals(customer.getTenantId())
                && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()));
    }

    private List<Map<String, Object>> deduplicateActions(List<Map<String, Object>> actions) {
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Map<String, Object> action : actions) {
            rows.put(String.valueOf(action.get("code")), action);
        }
        return new ArrayList<>(rows.values());
    }

    private Map<String, Object> reason(String code, String message, int penalty,
                                       String objectType, Long objectId, String action) {
        return row("code", code, "message", message, "penalty", penalty,
                "objectType", objectType, "objectId", objectId, "suggestedAction", action);
    }

    private Map<String, Object> action(String code, String label) {
        return row("code", code, "label", label);
    }

    private LocalDateTime latest(LocalDateTime current, LocalDateTime candidate) {
        if (candidate == null) {
            return current;
        }
        return current == null || candidate.isAfter(current) ? candidate : current;
    }

    private LocalDateTime dateStart(LocalDate date) {
        return date == null ? null : date.atStartOfDay();
    }

    private boolean containsText(String value, String keyword) {
        return value != null && value.toLowerCase().contains(keyword.toLowerCase());
    }

    private String stringFilter(Map<String, Object> filters, String key) {
        if (filters == null || filters.get(key) == null || String.valueOf(filters.get(key)).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(filters.get(key)).trim();
    }

    private Long longFilter(Map<String, Object> filters, String key) {
        String value = stringFilter(filters, key);
        return value == null ? null : Long.valueOf(value);
    }

    private int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value));
    }

    private long normalizePage(long page) {
        return page < 1 ? 1 : page;
    }

    private long normalizePageSize(long pageSize) {
        if (pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 100);
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = mapper(customerMapperProvider);
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private <T> T mapper(ObjectProvider<T> provider) {
        return provider == null ? null : provider.getIfAvailable();
    }

    private <T> List<T> safeList(List<T> rows) {
        return rows == null ? new ArrayList<T>() : rows;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
