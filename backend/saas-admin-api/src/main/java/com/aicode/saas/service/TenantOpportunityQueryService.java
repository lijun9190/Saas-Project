package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.service.TenantSalesProcessService.SalesStageDefinition;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户商机查询服务，负责商机列表的套餐校验、数据权限筛选、租户隔离和展示字段组装。
 */
@Service
public class TenantOpportunityQueryService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;
    private final ConsoleDisplayNameResolver displayNameResolver;
    private OpportunityMapper opportunityMapper;
    private ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;
    private ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider;
    private ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider;
    private ObjectProvider<CrmActivityMapper> crmActivityMapperProvider;
    private ObjectProvider<CrmActivityRelationMapper> crmActivityRelationMapperProvider;

    /**
     * 注入商机查询所需 Mapper 和展示名称解析组件，商机读取必须先通过套餐和租户边界校验。
     */
    @Autowired
    public TenantOpportunityQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                         ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                         ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                         ConsoleDisplayNameResolver displayNameResolver) {
        this(planMapperProvider, subscriptionMapperProvider, opportunityMapperProvider, displayNameResolver, null);
    }

    /**
     * 注入商机查询和销售流程配置依赖，列表展示阶段名称时优先使用租户自定义流程。
     */
    public TenantOpportunityQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                         ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                         ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                         ConsoleDisplayNameResolver displayNameResolver,
                                         ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.displayNameResolver = displayNameResolver;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 提供旧控制台门面手动构造入口，兼容门面中按字段注入的商机 Mapper。
     */
    public TenantOpportunityQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                         ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                         OpportunityMapper opportunityMapper,
                                         ConsoleDisplayNameResolver displayNameResolver) {
        this(planMapperProvider, subscriptionMapperProvider, (ObjectProvider<OpportunityMapper>) null,
                displayNameResolver);
        this.opportunityMapper = opportunityMapper;
    }

    /**
     * 注入 CRM 数据范围依赖，商机列表必须按角色数据范围和部门结构收敛负责人集合。
     */
    @Autowired(required = false)
    public void setDataScopeDependencies(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                         ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
    }

    /**
     * 注入协作数据范围服务，商机列表在负责人范围外允许显式共享对象补充放行。
     */
    @Autowired(required = false)
    public void setTenantDataScopeServiceProvider(ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider) {
        this.tenantDataScopeServiceProvider = tenantDataScopeServiceProvider;
    }

    /**
     * 注入商机看板依赖，阶段历史用于计算停滞天数，统一活动用于展示最近跟进时间。
     */
    @Autowired(required = false)
    public void setOpportunityKanbanDependencies(ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider,
                                                 ObjectProvider<CrmActivityMapper> crmActivityMapperProvider,
                                                 ObjectProvider<CrmActivityRelationMapper> crmActivityRelationMapperProvider) {
        this.opportunityStageHistoryMapperProvider = opportunityStageHistoryMapperProvider;
        this.crmActivityMapperProvider = crmActivityMapperProvider;
        this.crmActivityRelationMapperProvider = crmActivityRelationMapperProvider;
    }

    /**
     * 查询当前租户销售商机列表，普通成员只能看到本人负责商机，owner/admin 可看当前租户全部商机。
     */
    public List<Map<String, Object>> tenantOpportunities(Long tenantId, String stage, String status,
                                                         Long requestedOwnerUserId, Integer minAmountCent,
                                                         Integer maxAmountCent, String expectedCloseStart,
                                                         String expectedCloseEnd, Long currentUserId,
                                                         String roleCode) {
        return tenantOpportunities(tenantId, null, stage, status, requestedOwnerUserId, minAmountCent,
                maxAmountCent, expectedCloseStart, expectedCloseEnd, currentUserId, roleCode);
    }

    /**
     * 查询当前租户销售商机列表，可按销售管道和阶段筛选，阶段校验使用所选管道的流程配置。
     */
    public List<Map<String, Object>> tenantOpportunities(Long tenantId, String pipelineCode, String stage, String status,
                                                         Long requestedOwnerUserId, Integer minAmountCent,
                                                         Integer maxAmountCent, String expectedCloseStart,
                                                         String expectedCloseEnd, Long currentUserId,
                                                         String roleCode) {
        OpportunityQueryContext context = opportunityQueryContext(tenantId, pipelineCode, stage, status,
                requestedOwnerUserId, minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd,
                currentUserId, roleCode);
        List<Opportunity> opportunities = filteredTenantOpportunities(context);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            rows.add(opportunityRow(opportunity));
        }
        return rows;
    }

    /**
     * 查询当前租户商机看板，列表和看板共用同一套服务端租户、角色和负责人范围。
     */
    public Map<String, Object> tenantOpportunityKanban(Long tenantId, String pipelineCode, String stage, String status,
                                                       Long requestedOwnerUserId, Integer minAmountCent,
                                                       Integer maxAmountCent, String expectedCloseStart,
                                                       String expectedCloseEnd, Long currentUserId,
                                                       String roleCode) {
        OpportunityQueryContext context = opportunityQueryContext(tenantId, pipelineCode, stage, status,
                requestedOwnerUserId, minAmountCent, maxAmountCent, expectedCloseStart, expectedCloseEnd,
                currentUserId, roleCode);
        List<Opportunity> opportunities = filteredTenantOpportunities(context);
        Map<Long, OpportunityStageHistory> stageHistories = latestCurrentStageHistories(tenantId, opportunities);
        Map<Long, LocalDateTime> latestActivityAt = latestOpportunityActivityAt(tenantId, opportunities);
        List<Map<String, Object>> pipelines = kanbanPipelineRows(context, opportunities, stageHistories, latestActivityAt);
        int totalCount = 0;
        long totalAmountCent = 0L;
        for (Map<String, Object> pipeline : pipelines) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> stages = (List<Map<String, Object>>) pipeline.get("stages");
            for (Map<String, Object> stageRow : stages) {
                totalCount += intValue(stageRow.get("count"), 0);
                totalAmountCent += longValue(stageRow.get("amountCent"), 0L);
            }
        }
        return row("pipelines", pipelines, "totalCount", totalCount, "totalAmountCent", totalAmountCent);
    }

    /**
     * 构造商机查询上下文，所有参数在这里统一规范化，避免列表和看板使用不同权限口径。
     */
    private OpportunityQueryContext opportunityQueryContext(Long tenantId, String pipelineCode, String stage, String status,
                                                            Long requestedOwnerUserId, Integer minAmountCent,
                                                            Integer maxAmountCent, String expectedCloseStart,
                                                            String expectedCloseEnd, Long currentUserId,
                                                            String roleCode) {
        ensurePaidCrmFeatureEnabled(tenantId);
        String normalizedPipelineCode = normalizeOptionalPipelineCode(pipelineCode);
        String stagePipelineCode = normalizedPipelineCode == null ? defaultPipelineCode() : normalizedPipelineCode;
        String normalizedStage = normalizeOptionalOpportunityStage(tenantId, stagePipelineCode, stage);
        String normalizedStatus = normalizeOpportunityStatus(status);
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        List<Long> sharedObjectIds = sharedObjectIds(tenantId, currentUserId, "opportunity");
        Integer normalizedMinAmount = optionalNonNegativeInteger(minAmountCent, "最小金额不能小于 0");
        Integer normalizedMaxAmount = optionalNonNegativeInteger(maxAmountCent, "最大金额不能小于 0");
        if (normalizedMinAmount != null && normalizedMaxAmount != null && normalizedMinAmount > normalizedMaxAmount) {
            throw new IllegalArgumentException("最小金额不能大于最大金额");
        }
        LocalDate parsedExpectedCloseStart = optionalLocalDate(expectedCloseStart, "预计成交开始日期格式必须是 yyyy-MM-dd");
        LocalDate parsedExpectedCloseEnd = optionalLocalDate(expectedCloseEnd, "预计成交结束日期格式必须是 yyyy-MM-dd");
        if (parsedExpectedCloseStart != null && parsedExpectedCloseEnd != null
                && parsedExpectedCloseStart.isAfter(parsedExpectedCloseEnd)) {
            throw new IllegalArgumentException("预计成交开始日期不能晚于结束日期");
        }
        return new OpportunityQueryContext(tenantId, normalizedPipelineCode, normalizedStage, normalizedStatus,
                ownerScope, sharedObjectIds, normalizedMinAmount, normalizedMaxAmount, parsedExpectedCloseStart,
                parsedExpectedCloseEnd);
    }

    /**
     * 执行商机实体查询并再次按租户、管道、阶段、状态和负责人范围过滤，防御异常 Mapper 返回越界数据。
     */
    private List<Opportunity> filteredTenantOpportunities(OpportunityQueryContext context) {
        QueryWrapper<Opportunity> query = tenantOpportunityQuery(context.tenantId, context.pipelineCode, context.stage,
                context.status, context.ownerScope, context.sharedObjectIds, context.minAmountCent, context.maxAmountCent,
                context.expectedCloseStart, context.expectedCloseEnd).orderByDesc("updated_at");
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(query);
        List<Opportunity> result = new ArrayList<>();
        if (opportunities == null) {
            return result;
        }
        for (Opportunity opportunity : opportunities) {
            if (isCurrentFilteredOpportunity(opportunity, context.tenantId, context.pipelineCode, context.stage,
                    context.status, context.ownerScope, context.sharedObjectIds, context.minAmountCent,
                    context.maxAmountCent, context.expectedCloseStart, context.expectedCloseEnd)) {
                result.add(opportunity);
            }
        }
        return result;
    }

    /**
     * 构造商机查询条件，所有筛选都必须叠加在当前租户范围内。
     */
    private QueryWrapper<Opportunity> tenantOpportunityQuery(Long tenantId, String pipelineCode, String stage, String status,
                                                             List<Long> ownerUserIds, Integer minAmountCent,
                                                             Integer maxAmountCent, LocalDate expectedCloseStart,
                                                             LocalDate expectedCloseEnd) {
        QueryWrapper<Opportunity> query = tenantScope(tenantId).opportunityQueryWithOwners(ownerUserIds);
        if (pipelineCode != null) {
            query.eq("pipeline_code", pipelineCode);
        }
        if (stage != null) {
            query.eq("stage", stage);
        }
        if (status != null) {
            query.eq("status", status);
        }
        if (minAmountCent != null) {
            query.ge("amount_cent", minAmountCent);
        }
        if (maxAmountCent != null) {
            query.le("amount_cent", maxAmountCent);
        }
        if (expectedCloseStart != null) {
            query.ge("expected_close_date", expectedCloseStart);
        }
        if (expectedCloseEnd != null) {
            query.le("expected_close_date", expectedCloseEnd);
        }
        return query;
    }

    /**
     * 构造商机查询条件，负责人范围之外追加显式共享商机 ID，保证协作人可见共享商机。
     */
    private QueryWrapper<Opportunity> tenantOpportunityQuery(Long tenantId, String pipelineCode, String stage, String status,
                                                             List<Long> ownerUserIds, List<Long> sharedObjectIds,
                                                             Integer minAmountCent, Integer maxAmountCent,
                                                             LocalDate expectedCloseStart, LocalDate expectedCloseEnd) {
        QueryWrapper<Opportunity> query = tenantScope(tenantId).opportunityQuery();
        applyOwnerOrSharedScope(query, ownerUserIds, sharedObjectIds);
        if (pipelineCode != null) {
            query.eq("pipeline_code", pipelineCode);
        }
        if (stage != null) {
            query.eq("stage", stage);
        }
        if (status != null) {
            query.eq("status", status);
        }
        if (minAmountCent != null) {
            query.ge("amount_cent", minAmountCent);
        }
        if (maxAmountCent != null) {
            query.le("amount_cent", maxAmountCent);
        }
        if (expectedCloseStart != null) {
            query.ge("expected_close_date", expectedCloseStart);
        }
        if (expectedCloseEnd != null) {
            query.le("expected_close_date", expectedCloseEnd);
        }
        return query;
    }

    /**
     * 对 Mapper 返回的商机做二次业务防御，避免测试桩或异常 Mapper 返回跨租户数据。
     */
    private boolean isCurrentFilteredOpportunity(Opportunity opportunity, Long tenantId, String pipelineCode, String stage, String status,
                                                 List<Long> ownerUserIds, List<Long> sharedObjectIds,
                                                 Integer minAmountCent, Integer maxAmountCent,
                                                 LocalDate expectedCloseStart, LocalDate expectedCloseEnd) {
        if (opportunity == null || !tenantId.equals(opportunity.getTenantId())) {
            return false;
        }
        if (pipelineCode != null && !pipelineCode.equals(opportunity.getPipelineCode())) {
            return false;
        }
        if (stage != null && !stage.equals(opportunity.getStage())) {
            return false;
        }
        if (status != null && !status.equals(opportunity.getStatus())) {
            return false;
        }
        boolean sharedReadable = sharedObjectIds != null && sharedObjectIds.contains(opportunity.getId());
        if (ownerUserIds != null && !ownerUserIds.contains(opportunity.getOwnerUserId()) && !sharedReadable) {
            return false;
        }
        Integer amountCent = opportunity.getAmountCent();
        if (minAmountCent != null && (amountCent == null || amountCent < minAmountCent)) {
            return false;
        }
        if (maxAmountCent != null && (amountCent == null || amountCent > maxAmountCent)) {
            return false;
        }
        LocalDate expectedCloseDate = opportunity.getExpectedCloseDate();
        if (expectedCloseStart != null && (expectedCloseDate == null || expectedCloseDate.isBefore(expectedCloseStart))) {
            return false;
        }
        return expectedCloseEnd == null || (expectedCloseDate != null && !expectedCloseDate.isAfter(expectedCloseEnd));
    }

    /**
     * 校验付费 CRM 能力，免费版只保留基础客户和线索管理，不开放商机和销售漏斗。
     */
    private Plan ensurePaidCrmFeatureEnabled(Long tenantId) {
        Subscription subscription = loadActiveSubscription(tenantId);
        Plan plan = loadPlan(subscription);
        if (subscription == null || plan == null || "free".equals(plan.getCode())) {
            throw new IllegalStateException("当前套餐未开通销售工作台");
        }
        return plan;
    }

    /**
     * 查询当前租户生效订阅，商机能力必须以服务端订阅记录为准。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper mapper = subscriptionMapperProvider == null ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            return null;
        }
        return mapper.selectOne(tenantScope(tenantId).subscriptionQuery()
                .eq("status", "active"));
    }

    /**
     * 根据订阅套餐编码读取套餐定义，免费版以套餐定义强制拦截商机能力。
     */
    private Plan loadPlan(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        PlanMapper mapper = planMapperProvider == null ? null : planMapperProvider.getIfAvailable();
        if (mapper == null) {
            return null;
        }
        return mapper.selectById(subscription.getPlanCode());
    }

    /**
     * 获取商机 Mapper，商机列表必须读取真实商机表。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapper;
        if (mapper == null && opportunityMapperProvider != null) {
            mapper = opportunityMapperProvider.getIfAvailable();
        }
        if (mapper == null) {
            throw new IllegalStateException("商机查询组件不可用");
        }
        return mapper;
    }

    /**
     * 将销售商机转换为租户 CRM 展示字段，保留金额、阶段和下次跟进时间用于销售工作台统计。
     */
    private Map<String, Object> opportunityRow(Opportunity opportunity) {
        return row(
                "id", opportunity.getId(),
                "tenantId", opportunity.getTenantId(),
                "customerId", opportunity.getCustomerId(),
                "name", opportunity.getName(),
                "ownerUserId", opportunity.getOwnerUserId(),
                "ownerName", actorName(opportunity.getOwnerUserId()),
                "amountCent", opportunity.getAmountCent(),
                "pipelineCode", opportunity.getPipelineCode(),
                "stage", opportunity.getStage(),
                "stageName", opportunityStageName(opportunity.getTenantId(), opportunity.getPipelineCode(), opportunity.getStage()),
                "status", opportunity.getStatus(),
                "lossReason", opportunity.getLossReason(),
                "lostCompetitor", opportunity.getLostCompetitor(),
                "lostReview", opportunity.getLostReview(),
                "lostNextStep", opportunity.getLostNextStep(),
                "closeType", opportunity.getCloseType(),
                "closeReason", opportunity.getCloseReason(),
                "closeCompetitor", opportunity.getCloseCompetitor(),
                "closeReview", opportunity.getCloseReview(),
                "closeNextStep", opportunity.getCloseNextStep(),
                "expectedCloseDate", opportunity.getExpectedCloseDate(),
                "nextFollowAt", opportunity.getNextFollowAt(),
                "createdAt", opportunity.getCreatedAt(),
                "updatedAt", opportunity.getUpdatedAt()
        );
    }

    /**
     * 组装看板管道和阶段列，先放入销售流程配置，再把异常旧数据阶段补入对应管道避免卡片丢失。
     */
    private List<Map<String, Object>> kanbanPipelineRows(OpportunityQueryContext context,
                                                         List<Opportunity> opportunities,
                                                         Map<Long, OpportunityStageHistory> stageHistories,
                                                         Map<Long, LocalDateTime> latestActivityAt) {
        List<Map<String, Object>> pipelines = configuredKanbanPipelines(context);
        Map<String, Map<String, Object>> pipelineIndex = new LinkedHashMap<>();
        Map<String, Map<String, Object>> stageIndex = new LinkedHashMap<>();
        for (Map<String, Object> pipeline : pipelines) {
            pipelineIndex.put(String.valueOf(pipeline.get("pipelineCode")), pipeline);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> stages = (List<Map<String, Object>>) pipeline.get("stages");
            for (Map<String, Object> stageRow : stages) {
                stageIndex.put(stageKey(pipeline.get("pipelineCode"), stageRow.get("stageCode")), stageRow);
            }
        }
        for (Opportunity opportunity : opportunities) {
            String pipelineCode = opportunity.getPipelineCode();
            Map<String, Object> pipeline = pipelineIndex.get(pipelineCode);
            if (pipeline == null) {
                pipeline = emptyKanbanPipeline(pipelineCode, pipelineName(context.tenantId, pipelineCode));
                pipelines.add(pipeline);
                pipelineIndex.put(pipelineCode, pipeline);
            }
            String stageKey = stageKey(pipelineCode, opportunity.getStage());
            Map<String, Object> stageRow = stageIndex.get(stageKey);
            if (stageRow == null) {
                stageRow = emptyKanbanStage(opportunity.getStage(),
                        opportunityStageName(context.tenantId, pipelineCode, opportunity.getStage()),
                        "open", stageStayLimitDays(context.tenantId, pipelineCode, opportunity.getStage()));
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> stages = (List<Map<String, Object>>) pipeline.get("stages");
                stages.add(stageRow);
                stageIndex.put(stageKey, stageRow);
            }
            addOpportunityCard(stageRow, opportunity,
                    stageHistories.get(opportunity.getId()), latestActivityAt.get(opportunity.getId()));
        }
        return pipelines;
    }

    /**
     * 读取销售流程中的管道阶段作为看板列，前端筛选阶段时只返回目标阶段列。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> configuredKanbanPipelines(OpportunityQueryContext context) {
        List<Map<String, Object>> result = new ArrayList<>();
        Map<String, Object> process = currentSalesProcessService() == null
                ? defaultSalesProcess() : currentSalesProcessService().tenantSalesProcess(context.tenantId);
        List<Map<String, Object>> pipelines = listValue(process.get("pipelines"));
        for (Map<String, Object> pipeline : pipelines) {
            String pipelineCode = String.valueOf(pipeline.get("pipelineCode"));
            if (context.pipelineCode != null && !context.pipelineCode.equals(pipelineCode)) {
                continue;
            }
            Map<String, Object> pipelineRow = emptyKanbanPipeline(pipelineCode, String.valueOf(pipeline.get("pipelineName")));
            List<Map<String, Object>> stages = listValue(pipeline.get("stages"));
            for (Map<String, Object> stage : stages) {
                String stageCode = String.valueOf(stage.get("stageCode"));
                if (context.stage != null && !context.stage.equals(stageCode)) {
                    continue;
                }
                ((List<Map<String, Object>>) pipelineRow.get("stages")).add(emptyKanbanStage(
                        stageCode,
                        String.valueOf(stage.get("stageName")),
                        String.valueOf(stage.get("stageType")),
                        intValue(stage.get("stayLimitDays"), 0)
                ));
            }
            result.add(pipelineRow);
        }
        if (result.isEmpty()) {
            Map<String, Object> fallback = emptyKanbanPipeline(
                    context.pipelineCode == null ? defaultPipelineCode() : context.pipelineCode,
                    pipelineName(context.tenantId, context.pipelineCode == null ? defaultPipelineCode() : context.pipelineCode));
            if (context.stage != null) {
                ((List<Map<String, Object>>) fallback.get("stages")).add(emptyKanbanStage(context.stage,
                        opportunityStageName(context.tenantId, context.pipelineCode, context.stage),
                        "open", stageStayLimitDays(context.tenantId, context.pipelineCode, context.stage)));
            }
            result.add(fallback);
        }
        return result;
    }

    /**
     * 将商机加入阶段列，同时维护阶段卡片数量和金额汇总。
     */
    @SuppressWarnings("unchecked")
    private void addOpportunityCard(Map<String, Object> stageRow, Opportunity opportunity,
                                    OpportunityStageHistory history, LocalDateTime lastFollowAt) {
        List<Map<String, Object>> cards = (List<Map<String, Object>>) stageRow.get("cards");
        cards.add(opportunityKanbanCard(opportunity, history, lastFollowAt,
                intValue(stageRow.get("stayLimitDays"), 0)));
        stageRow.put("count", intValue(stageRow.get("count"), 0) + 1);
        stageRow.put("amountCent", longValue(stageRow.get("amountCent"), 0L) + safeAmountCent(opportunity));
    }

    /**
     * 组装商机看板卡片，停滞天数按进入当前阶段时间计算，缺失阶段历史时回落到更新时间。
     */
    private Map<String, Object> opportunityKanbanCard(Opportunity opportunity, OpportunityStageHistory history,
                                                      LocalDateTime lastFollowAt, int stayLimitDays) {
        LocalDateTime stageEnteredAt = stageEnteredAt(opportunity, history);
        long stalledDays = stageEnteredAt == null ? 0L
                : Math.max(0L, ChronoUnit.DAYS.between(stageEnteredAt.toLocalDate(), LocalDate.now()));
        return row(
                "id", opportunity.getId(),
                "tenantId", opportunity.getTenantId(),
                "customerId", opportunity.getCustomerId(),
                "name", opportunity.getName(),
                "ownerUserId", opportunity.getOwnerUserId(),
                "ownerName", actorName(opportunity.getOwnerUserId()),
                "amountCent", opportunity.getAmountCent(),
                "pipelineCode", opportunity.getPipelineCode(),
                "stage", opportunity.getStage(),
                "stageName", opportunityStageName(opportunity.getTenantId(), opportunity.getPipelineCode(), opportunity.getStage()),
                "status", opportunity.getStatus(),
                "lossReason", opportunity.getLossReason(),
                "lostCompetitor", opportunity.getLostCompetitor(),
                "lostReview", opportunity.getLostReview(),
                "lostNextStep", opportunity.getLostNextStep(),
                "closeType", opportunity.getCloseType(),
                "closeReason", opportunity.getCloseReason(),
                "closeCompetitor", opportunity.getCloseCompetitor(),
                "closeReview", opportunity.getCloseReview(),
                "closeNextStep", opportunity.getCloseNextStep(),
                "expectedCloseDate", opportunity.getExpectedCloseDate(),
                "nextFollowAt", opportunity.getNextFollowAt(),
                "lastFollowAt", lastFollowAt,
                "stageEnteredAt", stageEnteredAt,
                "stalledDays", stalledDays,
                "stayLimitDays", stayLimitDays,
                "updatedAt", opportunity.getUpdatedAt()
        );
    }

    /**
     * 按商机当前阶段挑选最新进入记录，避免反复进出同一阶段时误用旧时间计算停滞天数。
     */
    private Map<Long, OpportunityStageHistory> latestCurrentStageHistories(Long tenantId, List<Opportunity> opportunities) {
        Map<Long, OpportunityStageHistory> histories = new LinkedHashMap<>();
        OpportunityStageHistoryMapper mapper = opportunityStageHistoryMapper();
        if (mapper == null || opportunities == null || opportunities.isEmpty()) {
            return histories;
        }
        List<Long> opportunityIds = opportunityIds(opportunities);
        if (opportunityIds.isEmpty()) {
            return histories;
        }
        List<OpportunityStageHistory> rows = mapper.selectList(new QueryWrapper<OpportunityStageHistory>()
                .eq("tenant_id", tenantId)
                .in("opportunity_id", opportunityIds));
        if (rows == null) {
            return histories;
        }
        for (Opportunity opportunity : opportunities) {
            for (OpportunityStageHistory history : rows) {
                if (!isCurrentStageHistory(tenantId, opportunity, history)) {
                    continue;
                }
                OpportunityStageHistory previous = histories.get(opportunity.getId());
                if (previous == null || isAfter(history.getChangedAt(), previous.getChangedAt())) {
                    histories.put(opportunity.getId(), history);
                }
            }
        }
        return histories;
    }

    /**
     * 基于统一活动关联表读取商机最近活动时间，避免看板把活动时间交给前端自行拼接。
     */
    private Map<Long, LocalDateTime> latestOpportunityActivityAt(Long tenantId, List<Opportunity> opportunities) {
        Map<Long, LocalDateTime> result = new LinkedHashMap<>();
        CrmActivityRelationMapper relationMapper = crmActivityRelationMapper();
        CrmActivityMapper activityMapper = crmActivityMapper();
        List<Long> opportunityIds = opportunityIds(opportunities);
        if (relationMapper == null || activityMapper == null || opportunityIds.isEmpty()) {
            return result;
        }
        List<CrmActivityRelation> relations = relationMapper.selectList(new QueryWrapper<CrmActivityRelation>()
                .eq("tenant_id", tenantId)
                .eq("object_type", "opportunity")
                .in("object_id", opportunityIds));
        if (relations == null || relations.isEmpty()) {
            return result;
        }
        Set<Long> activityIds = new HashSet<>();
        Map<Long, List<Long>> activityOpportunityIds = new LinkedHashMap<>();
        for (CrmActivityRelation relation : relations) {
            if (relation == null || !tenantId.equals(relation.getTenantId())
                    || !"opportunity".equals(relation.getObjectType())
                    || relation.getActivityId() == null || relation.getObjectId() == null
                    || !opportunityIds.contains(relation.getObjectId())) {
                continue;
            }
            activityIds.add(relation.getActivityId());
            if (!activityOpportunityIds.containsKey(relation.getActivityId())) {
                activityOpportunityIds.put(relation.getActivityId(), new ArrayList<Long>());
            }
            activityOpportunityIds.get(relation.getActivityId()).add(relation.getObjectId());
        }
        if (activityIds.isEmpty()) {
            return result;
        }
        List<CrmActivity> activities = activityMapper.selectList(new QueryWrapper<CrmActivity>()
                .eq("tenant_id", tenantId)
                .in("id", activityIds));
        if (activities == null) {
            return result;
        }
        for (CrmActivity activity : activities) {
            LocalDateTime activityAt = activityAt(activity);
            List<Long> relatedOpportunityIds = activityOpportunityIds.get(activity == null ? null : activity.getId());
            if (activityAt == null || relatedOpportunityIds == null) {
                continue;
            }
            for (Long opportunityId : relatedOpportunityIds) {
                LocalDateTime previous = result.get(opportunityId);
                if (previous == null || activityAt.isAfter(previous)) {
                    result.put(opportunityId, activityAt);
                }
            }
        }
        return result;
    }

    /**
     * 判断阶段历史是否对应商机当前阶段，租户和商机编号都必须匹配。
     */
    private boolean isCurrentStageHistory(Long tenantId, Opportunity opportunity, OpportunityStageHistory history) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && opportunity.getId() != null
                && opportunity.getId().equals(history.getOpportunityId())
                && opportunity.getStage() != null
                && opportunity.getStage().equals(history.getToStage());
    }

    /**
     * 读取进入当前阶段时间，缺少阶段历史时兼容旧数据回落到商机更新时间和创建时间。
     */
    private LocalDateTime stageEnteredAt(Opportunity opportunity, OpportunityStageHistory history) {
        if (history != null && history.getChangedAt() != null) {
            return history.getChangedAt();
        }
        if (opportunity.getUpdatedAt() != null) {
            return opportunity.getUpdatedAt();
        }
        return opportunity.getCreatedAt();
    }

    /**
     * 读取活动发生时间，历史同步数据缺失发生时间时回落到更新时间或创建时间。
     */
    private LocalDateTime activityAt(CrmActivity activity) {
        if (activity == null) {
            return null;
        }
        if (activity.getOccurredAt() != null) {
            return activity.getOccurredAt();
        }
        if (activity.getUpdatedAt() != null) {
            return activity.getUpdatedAt();
        }
        return activity.getCreatedAt();
    }

    /**
     * 从商机集合提取非空编号，用于阶段历史和统一活动的批量读取。
     */
    private List<Long> opportunityIds(List<Opportunity> opportunities) {
        List<Long> ids = new ArrayList<>();
        if (opportunities == null) {
            return ids;
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && opportunity.getId() != null && !ids.contains(opportunity.getId())) {
                ids.add(opportunity.getId());
            }
        }
        return ids;
    }

    /**
     * 构造空管道列，后续由商机卡片填充汇总。
     */
    private Map<String, Object> emptyKanbanPipeline(String pipelineCode, String pipelineName) {
        return row("pipelineCode", pipelineCode, "pipelineName", pipelineName, "stages", new ArrayList<Map<String, Object>>());
    }

    /**
     * 构造空阶段列，统计字段由卡片写入时累加。
     */
    private Map<String, Object> emptyKanbanStage(String stageCode, String stageName, String stageType, int stayLimitDays) {
        return row("stageCode", stageCode, "stage", stageCode, "stageName", stageName,
                "stageType", stageType, "stayLimitDays", stayLimitDays,
                "count", 0, "amountCent", 0L, "cards", new ArrayList<Map<String, Object>>());
    }

    /**
     * 构造默认销售流程响应，销售流程服务缺失时看板仍可按旧五阶段展示。
     */
    private Map<String, Object> defaultSalesProcess() {
        List<Map<String, Object>> stages = new ArrayList<>();
        stages.add(row("stageCode", "qualified", "stageName", "需求确认", "stageType", "open", "stayLimitDays", 14));
        stages.add(row("stageCode", "proposal", "stageName", "报价方案", "stageType", "open", "stayLimitDays", 14));
        stages.add(row("stageCode", "negotiation", "stageName", "谈判推进", "stageType", "open", "stayLimitDays", 14));
        stages.add(row("stageCode", "won", "stageName", "赢单", "stageType", "won", "stayLimitDays", 0));
        stages.add(row("stageCode", "lost", "stageName", "输单", "stageType", "lost", "stayLimitDays", 0));
        List<Map<String, Object>> pipelines = new ArrayList<>();
        pipelines.add(row("pipelineCode", "default", "pipelineName", "默认销售流程", "stages", stages));
        return row("pipelines", pipelines);
    }

    /**
     * 查询管道展示名称，配置缺失时保留默认销售流程名称。
     */
    private String pipelineName(Long tenantId, String pipelineCode) {
        Map<String, Object> process = currentSalesProcessService() == null
                ? defaultSalesProcess() : currentSalesProcessService().tenantSalesProcess(tenantId);
        for (Map<String, Object> pipeline : listValue(process.get("pipelines"))) {
            if (pipelineCode != null && pipelineCode.equals(String.valueOf(pipeline.get("pipelineCode")))) {
                return String.valueOf(pipeline.get("pipelineName"));
            }
        }
        return "默认销售流程";
    }

    /**
     * 返回阶段建议停留天数，0 表示该阶段不参与停滞风险提醒。
     */
    private int stageStayLimitDays(Long tenantId, String pipelineCode, String stageCode) {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        return salesProcessService == null ? 0 : salesProcessService.stageStayLimitDays(tenantId, pipelineCode, stageCode);
    }

    /**
     * 查询负责人展示名，账号缺失时保留用户编号便于排查数据。
     */
    private String actorName(Long userId) {
        if (displayNameResolver == null) {
            return "用户-" + userId;
        }
        return displayNameResolver.actorName(userId);
    }

    /**
     * 将商机阶段转换为中文名称，前端和导出展示统一复用该口径。
     */
    private String opportunityStageName(Long tenantId, String pipelineCode, String stage) {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        if (salesProcessService != null) {
            return salesProcessService.stageName(tenantId, pipelineCode, stage);
        }
        if ("qualified".equals(stage)) {
            return "需求确认";
        }
        if ("proposal".equals(stage)) {
            return "报价方案";
        }
        if ("negotiation".equals(stage)) {
            return "谈判推进";
        }
        if ("won".equals(stage)) {
            return "赢单";
        }
        if ("lost".equals(stage)) {
            return "输单";
        }
        return "未知阶段";
    }

    /**
     * 规范化可选商机阶段筛选，空值代表查询全部阶段。
     */
    private String normalizeOptionalOpportunityStage(Long tenantId, String pipelineCode, String value) {
        if (optionalString(value) == null) {
            return null;
        }
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        if (salesProcessService != null) {
            SalesStageDefinition definition = salesProcessService.normalizeStage(tenantId, pipelineCode, value);
            return definition.getStageCode();
        }
        return normalizeOpportunityStage(value);
    }

    /**
     * 规范化可选销售管道筛选，空值代表查询全部管道。
     */
    private String normalizeOptionalPipelineCode(Object value) {
        String pipelineCode = optionalString(value);
        if (pipelineCode == null) {
            return null;
        }
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        return salesProcessService == null ? pipelineCode : salesProcessService.normalizePipelineCode(pipelineCode);
    }

    /**
     * 获取默认管道编码，销售流程服务缺失时保持旧字段默认值。
     */
    private String defaultPipelineCode() {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        return salesProcessService == null ? "default" : salesProcessService.defaultPipelineCode();
    }

    /**
     * 获取销售流程服务，可选依赖便于旧测试和未配置 Mapper 的启动场景兼容。
     */
    private TenantSalesProcessService currentSalesProcessService() {
        if (salesProcessServiceProvider == null) {
            return null;
        }
        return salesProcessServiceProvider.getIfAvailable();
    }

    /**
     * 规范化商机阶段，阶段直接影响销售漏斗统计和赢单金额口径。
     */
    private String normalizeOpportunityStage(Object value) {
        String stage = optionalString(value);
        if (stage == null) {
            return "qualified";
        }
        if ("qualified".equals(stage) || "proposal".equals(stage) || "negotiation".equals(stage)
                || "won".equals(stage) || "lost".equals(stage)) {
            return stage;
        }
        throw new IllegalArgumentException("商机阶段只能是 qualified、proposal、negotiation、won 或 lost");
    }

    /**
     * 规范化商机状态筛选，避免任意状态值污染销售预测统计。
     */
    private String normalizeOpportunityStatus(String value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("open".equals(status) || "won".equals(status) || "lost".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("商机状态只能是 open、won 或 lost");
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private List<Long> effectiveCrmOwnerScope(Long tenantId, Long currentUserId, String roleCode,
                                              Long requestedOwnerUserId) {
        return new CrmDataScopeResolver(rbacPermissionServiceProvider, tenantMemberMapperProvider,
                tenantDepartmentMapperProvider)
                .readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
    }

    /**
     * 对查询追加负责人或共享对象条件，空负责人且无共享对象时返回空结果。
     */
    private <T> void applyOwnerOrSharedScope(QueryWrapper<T> query, List<Long> ownerUserIds, List<Long> sharedObjectIds) {
        if (ownerUserIds == null) {
            return;
        }
        boolean hasOwners = !ownerUserIds.isEmpty();
        boolean hasShared = sharedObjectIds != null && !sharedObjectIds.isEmpty();
        if (!hasOwners && !hasShared) {
            query.apply("1 = 0");
            return;
        }
        query.and(wrapper -> {
            if (hasOwners) {
                wrapper.in("owner_user_id", ownerUserIds);
            }
            if (hasShared) {
                if (hasOwners) {
                    wrapper.or();
                }
                wrapper.in("id", sharedObjectIds);
            }
        });
    }

    /**
     * 读取当前用户被共享的对象编号，协作服务未装配时保持旧权限行为。
     */
    private List<Long> sharedObjectIds(Long tenantId, Long currentUserId, String objectType) {
        TenantDataScopeService service = tenantDataScopeServiceProvider == null ? null
                : tenantDataScopeServiceProvider.getIfAvailable();
        if (service == null) {
            return new ArrayList<>();
        }
        return service.sharedObjectIds(tenantId, currentUserId, objectType);
    }

    /**
     * 读取可选非负整数，金额筛选允许为空但不允许负数破坏范围语义。
     */
    private Integer optionalNonNegativeInteger(Integer value, String negativeMessage) {
        if (value == null) {
            return null;
        }
        if (value < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return value;
    }

    /**
     * 读取可选日期，商机预计成交日期筛选允许为空但格式必须稳定。
     */
    private LocalDate optionalLocalDate(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于表达未筛选。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取销售流程中的列表字段，类型异常时按空列表处理，避免配置脏数据影响看板主查询。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listValue(Object value) {
        if (!(value instanceof List)) {
            return new ArrayList<>();
        }
        return (List<Map<String, Object>>) value;
    }

    /**
     * 读取整数展示字段，空值或格式异常时使用默认值。
     */
    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    /**
     * 读取长整型汇总字段，空值或格式异常时使用默认值。
     */
    private long longValue(Object value, long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    /**
     * 返回商机金额，空金额按 0 参与阶段汇总。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 构造看板阶段索引键，避免不同管道下同名阶段互相覆盖。
     */
    private String stageKey(Object pipelineCode, Object stageCode) {
        return String.valueOf(pipelineCode) + "#" + String.valueOf(stageCode);
    }

    /**
     * 比较两个可为空时间，空时间视为更早，避免脏历史阻断最新记录选择。
     */
    private boolean isAfter(LocalDateTime candidate, LocalDateTime base) {
        if (candidate == null) {
            return false;
        }
        return base == null || candidate.isAfter(base);
    }

    /**
     * 获取商机阶段历史 Mapper，可选依赖缺失时看板停滞时间回退到商机更新时间。
     */
    private OpportunityStageHistoryMapper opportunityStageHistoryMapper() {
        return opportunityStageHistoryMapperProvider == null ? null : opportunityStageHistoryMapperProvider.getIfAvailable();
    }

    /**
     * 获取统一活动 Mapper，可选依赖缺失时看板最近跟进时间为空。
     */
    private CrmActivityMapper crmActivityMapper() {
        return crmActivityMapperProvider == null ? null : crmActivityMapperProvider.getIfAvailable();
    }

    /**
     * 获取统一活动关联 Mapper，可选依赖缺失时看板最近跟进时间为空。
     */
    private CrmActivityRelationMapper crmActivityRelationMapper() {
        return crmActivityRelationMapperProvider == null ? null : crmActivityRelationMapperProvider.getIfAvailable();
    }

    /**
     * 创建当前租户的查询工厂，商机和订阅读取入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 组装接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 商机查询上下文值对象，集中保存已规范化的筛选条件和服务端可信数据范围。
     */
    private static class OpportunityQueryContext {
        private final Long tenantId;
        private final String pipelineCode;
        private final String stage;
        private final String status;
        private final List<Long> ownerScope;
        private final List<Long> sharedObjectIds;
        private final Integer minAmountCent;
        private final Integer maxAmountCent;
        private final LocalDate expectedCloseStart;
        private final LocalDate expectedCloseEnd;

        /**
         * 创建商机查询上下文，调用方必须传入已经过服务端规范化的条件。
         */
        private OpportunityQueryContext(Long tenantId, String pipelineCode, String stage, String status,
                                        List<Long> ownerScope, List<Long> sharedObjectIds,
                                        Integer minAmountCent, Integer maxAmountCent,
                                        LocalDate expectedCloseStart, LocalDate expectedCloseEnd) {
            this.tenantId = tenantId;
            this.pipelineCode = pipelineCode;
            this.stage = stage;
            this.status = status;
            this.ownerScope = ownerScope;
            this.sharedObjectIds = sharedObjectIds;
            this.minAmountCent = minAmountCent;
            this.maxAmountCent = maxAmountCent;
            this.expectedCloseStart = expectedCloseStart;
            this.expectedCloseEnd = expectedCloseEnd;
        }
    }
}
