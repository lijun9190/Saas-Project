package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.service.TenantSalesProcessService.SalesStageDefinition;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        QueryWrapper<Opportunity> query = tenantOpportunityQuery(tenantId, normalizedPipelineCode, normalizedStage, normalizedStatus,
                ownerScope, sharedObjectIds, normalizedMinAmount, normalizedMaxAmount, parsedExpectedCloseStart,
                parsedExpectedCloseEnd).orderByDesc("updated_at");
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (opportunities == null) {
            return rows;
        }
        for (Opportunity opportunity : opportunities) {
            if (isCurrentFilteredOpportunity(opportunity, tenantId, normalizedPipelineCode, normalizedStage, normalizedStatus,
                    ownerScope, sharedObjectIds,
                    normalizedMinAmount, normalizedMaxAmount, parsedExpectedCloseStart, parsedExpectedCloseEnd)) {
                rows.add(opportunityRow(opportunity));
            }
        }
        return rows;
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
                "expectedCloseDate", opportunity.getExpectedCloseDate(),
                "nextFollowAt", opportunity.getNextFollowAt(),
                "createdAt", opportunity.getCreatedAt(),
                "updatedAt", opportunity.getUpdatedAt()
        );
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
}
