package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.common.ConcurrentModificationException;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.service.TenantSalesProcessService.SalesStageDefinition;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户商机命令服务，负责当前租户商机创建、阶段推进、资料编辑和自动跟进任务同步。
 */
@Service
public class TenantOpportunityCommandService {
    private static final int DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS = 7;

    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;
    private OpportunityMapper opportunityMapper;
    private FollowTaskMapper followTaskMapper;
    private OpportunityStageHistoryMapper opportunityStageHistoryMapper;
    private TenantAutomationExecutionService automationExecutionService;
    private TenantNotificationService tenantNotificationService;
    private TenantFieldRuleService tenantFieldRuleService;
    private TenantActivitySyncService tenantActivitySyncService;
    private CrmDataScopeResolver crmDataScopeResolver;

    /**
     * 注入商机命令所需 Mapper，所有商机写操作都基于服务端可信租户和当前登录用户完成。
     */
    @Autowired
    public TenantOpportunityCommandService(ObjectProvider<PlanMapper> planMapperProvider,
                                           ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                           ObjectProvider<CustomerMapper> customerMapperProvider,
                                           ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                           ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                           ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(planMapperProvider, subscriptionMapperProvider, customerMapperProvider, opportunityMapperProvider,
                tenantMemberMapperProvider, userAccountMapperProvider, auditLogMapperProvider, null);
    }

    /**
     * 注入商机命令和销售流程配置依赖，使商机阶段可以按租户自定义流程校验。
     */
    public TenantOpportunityCommandService(ObjectProvider<PlanMapper> planMapperProvider,
                                           ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                           ObjectProvider<CustomerMapper> customerMapperProvider,
                                           ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                           ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                           ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                           ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.planMapperProvider = planMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 提供旧门面手动构造入口，商机 Mapper 由门面可选字段直接传入。
     */
    public TenantOpportunityCommandService(ObjectProvider<PlanMapper> planMapperProvider,
                                           ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                           ObjectProvider<CustomerMapper> customerMapperProvider,
                                           OpportunityMapper opportunityMapper,
                                           ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                           ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                           ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(planMapperProvider, subscriptionMapperProvider, customerMapperProvider,
                (ObjectProvider<OpportunityMapper>) null,
                tenantMemberMapperProvider, userAccountMapperProvider, auditLogMapperProvider, null);
        this.opportunityMapper = opportunityMapper;
    }

    /**
     * 注入跟进任务 Mapper，用于商机下次跟进计划和赢输单状态同步待办。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入商机阶段历史 Mapper，用于客户时间线记录商机推进轨迹。
     */
    @Autowired(required = false)
    public void setOpportunityStageHistoryMapper(OpportunityStageHistoryMapper opportunityStageHistoryMapper) {
        this.opportunityStageHistoryMapper = opportunityStageHistoryMapper;
    }

    /**
     * 注入自动化执行服务，用于商机阶段变化后触发租户配置的销售自动化规则。
     */
    @Autowired(required = false)
    public void setAutomationExecutionService(TenantAutomationExecutionService automationExecutionService) {
        this.automationExecutionService = automationExecutionService;
    }

    /**
     * 注入站内通知服务，用于商机阶段变化后通知商机负责人。
     */
    @Autowired(required = false)
    public void setTenantNotificationService(TenantNotificationService tenantNotificationService) {
        this.tenantNotificationService = tenantNotificationService;
    }

    /**
     * 注入字段规则服务，用于商机写入时执行租户自定义必填规则。
     */
    @Autowired(required = false)
    public void setTenantFieldRuleService(TenantFieldRuleService tenantFieldRuleService) {
        this.tenantFieldRuleService = tenantFieldRuleService;
    }

    /**
     * 注入统一活动同步服务，商机阶段动作和自动待办写入后进入活动中枢。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 注入 CRM 数据范围解析器，阶段推进和编辑必须复用服务端统一负责人范围。
     */
    @Autowired(required = false)
    public void setCrmDataScopeResolver(CrmDataScopeResolver crmDataScopeResolver) {
        this.crmDataScopeResolver = crmDataScopeResolver;
    }

    /**
     * 创建当前租户销售商机，客户归属、负责人和套餐层级都由服务端校验。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createTenantOpportunity(Long tenantId, Long actorUserId,
                                                       String roleCode, Map<String, Object> body) {
        ensurePaidCrmFeatureEnabled(tenantId);
        Long customerId = longValue(body.get("customerId"), "客户不能为空");
        Customer customer = loadTenantCustomerForRead(requireCustomerMapper(), tenantId, customerId,
                actorUserId, roleCode);
        String name = stringValue(body.get("name"), "商机名称不能为空");
        Integer amountCent = nonNegativeIntValue(body.get("amountCent"), "预计金额不能为空", "预计金额不能小于 0");
        String pipelineCode = normalizePipelineCode(body.get("pipelineCode"));
        if (pipelineCode == null) {
            pipelineCode = defaultPipelineCode();
        }
        SalesStageDefinition stageDefinition = normalizeOpportunityStage(tenantId, pipelineCode, body.get("stage"));
        String stage = stageDefinition.getStageCode();
        String status = opportunityStatusForStage(stageDefinition);
        LocalDate expectedCloseDate = optionalLocalDate(body.get("expectedCloseDate"), "预计成交日期格式必须是 yyyy-MM-dd");
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        String lossReason = normalizeOpportunityLossReason(firstPresentNonBlank(body, "lossReason", "reason", "closeReason"));
        String lostCompetitor = normalizeLostReviewField(firstPresentNonBlank(body, "lostCompetitor", "closeCompetitor"),
                "竞争对手不能超过 128 个字符", 128);
        String lostReview = normalizeLostReviewField(firstPresentNonBlank(body, "lostReview", "closeReview"),
                "输单复盘说明不能超过 500 个字符", 500);
        String lostNextStep = normalizeLostReviewField(firstPresentNonBlank(body, "lostNextStep", "closeNextStep"),
                "下一步建议不能超过 500 个字符", 500);
        CloseReviewDraft closeReview = closeReviewDraft(status, body, lossReason, lostCompetitor,
                lostReview, lostNextStep);
        validateStageRequiredFields(stageDefinition, lossReason, expectedCloseDate, nextFollowAt);
        validateLostReviewFields(status, lostCompetitor, lostReview, lostNextStep);
        validateCloseReviewFields(closeReview);
        validateFieldRules(tenantId, status, stage, roleCode, body);
        Long ownerUserId = optionalLongValue(body.get("ownerUserId"), customer.getOwnerUserId());
        if (!canReadAllCrm(roleCode)) {
            // 普通成员只能为自己负责的客户创建本人商机，避免通过 ownerUserId 把商机写给其他成员。
            ownerUserId = actorUserId;
        }
        ensureAssignableTenantMember(tenantId, ownerUserId);
        Opportunity opportunity = new Opportunity(null, tenantId, customerId, name, ownerUserId,
                amountCent, stage, expectedCloseDate, nextFollowAt);
        opportunity.usePipeline(pipelineCode);
        opportunity.changeStage(stage, status, lossReason, lostCompetitor, lostReview, lostNextStep,
                closeReview.closeType, closeReview.closeReason, closeReview.closeCompetitor,
                closeReview.closeReview, closeReview.closeNextStep);
        requireOpportunityMapper().insert(opportunity);
        FollowTask followTask = createOpportunityFollowTaskIfNeeded(opportunity);
        syncFollowTask(followTask, actorUserId);
        writeTenantAuditLog(tenantId, actorUserId, "opportunity.created",
                "客户 " + customerId + " 新增商机 " + name + "，阶段=" + stage);
        return opportunityRow(opportunity);
    }

    /**
     * 更新当前租户销售商机阶段，赢单和输单会进入关闭状态，其他阶段保持推进中。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateTenantOpportunityStage(Long tenantId, Long actorUserId,
                                                            String roleCode, Long opportunityId,
                                                            Map<String, Object> body) {
        ensurePaidCrmFeatureEnabled(tenantId);
        Opportunity opportunity = loadTenantOpportunityForRead(requireOpportunityMapper(), tenantId,
                opportunityId, actorUserId, roleCode);
        String pipelineCode = opportunity.getPipelineCode();
        SalesStageDefinition stageDefinition = normalizeOpportunityStage(tenantId, pipelineCode, body.get("stage"));
        String stage = stageDefinition.getStageCode();
        String status = opportunityStatusForStage(stageDefinition);
        String lossReason = normalizeOpportunityLossReason(firstPresentNonBlank(body, "lossReason", "reason", "closeReason"));
        String lostCompetitor = normalizeLostReviewField(firstPresentNonBlank(body, "lostCompetitor", "closeCompetitor"),
                "竞争对手不能超过 128 个字符", 128);
        String lostReview = normalizeLostReviewField(firstPresentNonBlank(body, "lostReview", "closeReview"),
                "输单复盘说明不能超过 500 个字符", 500);
        String lostNextStep = normalizeLostReviewField(firstPresentNonBlank(body, "lostNextStep", "closeNextStep"),
                "下一步建议不能超过 500 个字符", 500);
        CloseReviewDraft closeReview = closeReviewDraft(status, body, lossReason, lostCompetitor,
                lostReview, lostNextStep);
        LocalDate expectedCloseDate = body.containsKey("expectedCloseDate")
                ? optionalLocalDate(body.get("expectedCloseDate"), "预计成交日期格式必须是 yyyy-MM-dd")
                : opportunity.getExpectedCloseDate();
        LocalDateTime nextFollowAt = body.containsKey("nextFollowAt")
                ? optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效")
                : opportunity.getNextFollowAt();
        validateStageRequiredFields(stageDefinition, lossReason, expectedCloseDate, nextFollowAt);
        validateLostReviewFields(status, lostCompetitor, lostReview, lostNextStep);
        validateCloseReviewFields(closeReview);
        validateFieldRules(tenantId, status, stage, roleCode, body);
        String previousStage = opportunity.getStage();
        opportunity.changeStage(stage, status, lossReason, lostCompetitor, lostReview, lostNextStep,
                closeReview.closeType, closeReview.closeReason, closeReview.closeCompetitor,
                closeReview.closeReview, closeReview.closeNextStep);
        opportunity.changeStageWithFields(stage, status, lossReason, expectedCloseDate, nextFollowAt);
        updateTenantOpportunityWithinTenant(requireOpportunityMapper(), tenantId, opportunity);
        OpportunityStageHistory history = recordOpportunityStageHistoryIfChanged(tenantId, actorUserId,
                opportunity, previousStage, stage);
        syncOpportunityStageHistory(opportunity, history);
        syncOpportunityFollowTask(opportunity, actorUserId);
        executeOpportunityStageAutomation(tenantId, opportunity, previousStage, stage);
        notifyOpportunityStageChanged(tenantId, actorUserId, opportunity, previousStage, stage);
        writeTenantAuditLog(tenantId, actorUserId, "opportunity.stage_changed",
                "商机 " + opportunityId + " 阶段更新为 " + stage);
        return opportunityRow(opportunity);
    }

    /**
     * 编辑当前租户商机基础字段，租户、客户和负责人沿用原商机记录，避免前端伪造归属。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateTenantOpportunity(Long tenantId, Long actorUserId,
                                                       String roleCode, Long opportunityId,
                                                       Map<String, Object> body) {
        ensurePaidCrmFeatureEnabled(tenantId);
        Opportunity opportunity = loadTenantOpportunityForRead(requireOpportunityMapper(), tenantId,
                opportunityId, actorUserId, roleCode);
        String name = stringValue(body.get("name"), "商机名称不能为空");
        Integer amountCent = nonNegativeIntValue(body.get("amountCent"), "预计金额不能为空", "预计金额不能小于 0");
        String pipelineCode = normalizePipelineCode(firstPresent(body, "pipelineCode"));
        if (pipelineCode == null) {
            pipelineCode = opportunity.getPipelineCode();
        }
        SalesStageDefinition stageDefinition = normalizeOpportunityStage(tenantId, pipelineCode, body.get("stage"));
        String stage = stageDefinition.getStageCode();
        String status = opportunityStatusForStage(stageDefinition);
        String lossReason = normalizeOpportunityLossReason(firstPresentNonBlank(body, "lossReason", "reason", "closeReason"));
        String lostCompetitor = normalizeLostReviewField(firstPresentNonBlank(body, "lostCompetitor", "closeCompetitor"),
                "竞争对手不能超过 128 个字符", 128);
        String lostReview = normalizeLostReviewField(firstPresentNonBlank(body, "lostReview", "closeReview"),
                "输单复盘说明不能超过 500 个字符", 500);
        String lostNextStep = normalizeLostReviewField(firstPresentNonBlank(body, "lostNextStep", "closeNextStep"),
                "下一步建议不能超过 500 个字符", 500);
        CloseReviewDraft closeReview = closeReviewDraft(status, body, lossReason, lostCompetitor,
                lostReview, lostNextStep);
        LocalDate expectedCloseDate = optionalLocalDate(body.get("expectedCloseDate"), "预计成交日期格式必须是 yyyy-MM-dd");
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        validateStageRequiredFields(stageDefinition, lossReason, expectedCloseDate, nextFollowAt);
        validateLostReviewFields(status, lostCompetitor, lostReview, lostNextStep);
        validateCloseReviewFields(closeReview);
        validateFieldRules(tenantId, status, stage, roleCode, body);
        String previousStage = opportunity.getStage();
        opportunity.usePipeline(pipelineCode);
        opportunity.updateBasicInfo(name, amountCent, stage, status, expectedCloseDate, nextFollowAt, lossReason);
        opportunity.changeStage(stage, status, lossReason, lostCompetitor, lostReview, lostNextStep,
                closeReview.closeType, closeReview.closeReason, closeReview.closeCompetitor,
                closeReview.closeReview, closeReview.closeNextStep);
        updateTenantOpportunityWithinTenant(requireOpportunityMapper(), tenantId, opportunity);
        OpportunityStageHistory history = recordOpportunityStageHistoryIfChanged(tenantId, actorUserId,
                opportunity, previousStage, stage);
        syncOpportunityStageHistory(opportunity, history);
        syncOpportunityFollowTask(opportunity, actorUserId);
        executeOpportunityStageAutomation(tenantId, opportunity, previousStage, stage);
        notifyOpportunityStageChanged(tenantId, actorUserId, opportunity, previousStage, stage);
        writeTenantAuditLog(tenantId, actorUserId, "opportunity.updated",
                "编辑商机 " + opportunityId + "，阶段=" + stage);
        return opportunityRow(opportunity);
    }

    /**
     * 商机阶段实际变化后通知负责人，操作者本人推进自己的商机时跳过自通知。
     */
    private void notifyOpportunityStageChanged(Long tenantId, Long actorUserId, Opportunity opportunity,
                                               String fromStage, String toStage) {
        if (tenantNotificationService == null
                || (fromStage == null ? toStage == null : fromStage.equals(toStage))
                || opportunity.getOwnerUserId() == null
                || opportunity.getOwnerUserId().equals(actorUserId)) {
            return;
        }
        TransactionAfterCommitExecutor.execute(() -> tenantNotificationService.createTenantNotification(
                tenantId, opportunity.getOwnerUserId(), row(
                        "notificationType", "opportunity_stage_changed",
                        "title", "商机阶段已变化",
                        "content", "商机阶段已更新：" + opportunity.getName() + "，当前阶段=" + toStage,
                        "sourceType", "opportunity",
                        "sourceId", opportunity.getId()
                )));
    }

    /**
     * 为仍需跟进的商机创建自动待办，任务归属完全继承已校验的商机数据。
     */
    private FollowTask createOpportunityFollowTaskIfNeeded(Opportunity opportunity) {
        LocalDateTime dueAt = opportunityFollowTaskDueAt(opportunity);
        if (!"open".equals(opportunity.getStatus()) || dueAt == null) {
            return null;
        }
        FollowTask task = new FollowTask(null, opportunity.getTenantId(), opportunity.getOwnerUserId(),
                "opportunity", opportunity.getId(), "跟进商机：" + opportunity.getName(),
                opportunityFollowTaskContent(opportunity), dueAt);
        requireFollowTaskMapper().insert(task);
        return task;
    }

    /**
     * 同步商机当前待完成任务，避免改期后工作台继续展示旧计划。
     */
    private void syncOpportunityFollowTask(Opportunity opportunity, Long actorUserId) {
        FollowTask pendingTask = pendingOpportunityFollowTask(opportunity);
        LocalDateTime dueAt = opportunityFollowTaskDueAt(opportunity);
        if (!"open".equals(opportunity.getStatus()) || dueAt == null) {
            syncFollowTask(closePendingOpportunityFollowTask(pendingTask), actorUserId);
            return;
        }
        if (pendingTask == null) {
            syncFollowTask(createOpportunityFollowTaskIfNeeded(opportunity), actorUserId);
            return;
        }
        pendingTask.reschedule(dueAt, LocalDateTime.now());
        updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), opportunity.getTenantId(), pendingTask);
        syncFollowTask(pendingTask, actorUserId);
    }

    /**
     * 计算商机自动待办时间，优先使用显式下次跟进；近期预计成交但未填跟进计划时自动提前一天承接。
     */
    private LocalDateTime opportunityFollowTaskDueAt(Opportunity opportunity) {
        if (opportunity.getNextFollowAt() != null) {
            return opportunity.getNextFollowAt();
        }
        LocalDate expectedCloseDate = opportunity.getExpectedCloseDate();
        if (expectedCloseDate == null) {
            return null;
        }
        LocalDate today = LocalDate.now();
        if (expectedCloseDate.isBefore(today)
                || expectedCloseDate.isAfter(today.plusDays(DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS))) {
            return null;
        }
        LocalDate followDate = expectedCloseDate.minusDays(1);
        if (followDate.isBefore(today)) {
            followDate = today;
        }
        return followDate.atTime(18, 0);
    }

    /**
     * 生成商机自动待办说明，区分显式跟进计划和预计成交日期承接，便于销售理解任务来源。
     */
    private String opportunityFollowTaskContent(Opportunity opportunity) {
        if (opportunity.getNextFollowAt() != null) {
            return "商机下次跟进时间自动生成";
        }
        return "系统根据近期预计成交日期自动生成，请在成交日前确认推进状态。预计成交日期="
                + opportunity.getExpectedCloseDate();
    }

    /**
     * 读取当前租户商机关联的待完成任务，自动化同步不得触碰历史状态任务。
     */
    private FollowTask pendingOpportunityFollowTask(Opportunity opportunity) {
        FollowTask task = requireFollowTaskMapper().selectOne(tenantScope(opportunity.getTenantId()).followTaskQuery()
                .eq("source_type", "opportunity")
                .eq("source_id", opportunity.getId())
                .eq("status", "pending"));
        if (!isCurrentPendingOpportunityTask(task, opportunity)) {
            return null;
        }
        return task;
    }

    /**
     * 校验商机自动待办确实属于当前租户和当前商机，防止异常 Mapper 返回值被后续同步流程直接改写。
     */
    private boolean isCurrentPendingOpportunityTask(FollowTask task, Opportunity opportunity) {
        return task != null
                && opportunity != null
                && opportunity.getTenantId().equals(task.getTenantId())
                && "opportunity".equals(task.getSourceType())
                && opportunity.getId().equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 关闭商机当前待办，不影响已完成和已关闭的历史记录。
     */
    private FollowTask closePendingOpportunityFollowTask(FollowTask pendingTask) {
        if (pendingTask == null) {
            return null;
        }
        pendingTask.close(LocalDateTime.now());
        updateTenantFollowTaskWithinTenant(requireFollowTaskMapper(), pendingTask.getTenantId(), pendingTask);
        return pendingTask;
    }

    /**
     * 记录商机阶段变化历史，只有阶段实际变化时才写入，避免重复保存污染客户时间线。
     */
    private OpportunityStageHistory recordOpportunityStageHistoryIfChanged(Long tenantId, Long actorUserId,
                                                                           Opportunity opportunity, String fromStage,
                                                                           String toStage) {
        if (fromStage == null ? toStage == null : fromStage.equals(toStage)) {
            return null;
        }
        OpportunityStageHistory history = new OpportunityStageHistory(null, tenantId, opportunity.getCustomerId(),
                opportunity.getId(), fromStage, toStage, actorUserId,
                opportunity.getCloseType(), opportunity.getCloseReason(), opportunity.getCloseCompetitor(),
                opportunity.getCloseReview(), opportunity.getCloseNextStep());
        requireOpportunityStageHistoryMapper().insert(history);
        return history;
    }

    /**
     * 阶段实际变化后执行租户自动化规则，组件缺失时不影响商机主流程。
     */
    private void executeOpportunityStageAutomation(Long tenantId, Opportunity opportunity,
                                                   String fromStage, String toStage) {
        if (automationExecutionService == null) {
            return;
        }
        TransactionAfterCommitExecutor.execute(() ->
                automationExecutionService.executeOpportunityStageChanged(tenantId, opportunity, fromStage, toStage));
    }

    /**
     * 按 CRM 数据权限读取客户，负责人范围来自服务端角色数据范围而非前端参数。
     */
    private Customer loadTenantCustomerForRead(CustomerMapper customerMapper, Long tenantId, Long customerId,
                                               Long currentUserId, String roleCode) {
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        applyOwnerScope(query, effectiveCrmOwnerScopes(tenantId, currentUserId, roleCode, null));
        Customer customer = customerMapper.selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(tenantId, customer.getOwnerUserId(), currentUserId, roleCode);
        return customer;
    }

    /**
     * 按 CRM 数据权限读取商机，部门主管和管理员都必须按服务端范围收敛。
     */
    private Opportunity loadTenantOpportunityForRead(OpportunityMapper mapper, Long tenantId, Long opportunityId,
                                                     Long currentUserId, String roleCode) {
        QueryWrapper<Opportunity> query = tenantScope(tenantId).opportunityQuery().eq("id", opportunityId);
        applyOwnerScope(query, effectiveCrmOwnerScopes(tenantId, currentUserId, roleCode, null));
        Opportunity opportunity = mapper.selectOne(query);
        if (opportunity == null) {
            throw new IllegalArgumentException("商机不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(tenantId, opportunity.getOwnerUserId(), currentUserId, roleCode);
        return opportunity;
    }

    /**
     * 按当前租户和商机编号执行商机更新，避免阶段推进或资料编辑最终退化为只按主键更新。
     */
    private void updateTenantOpportunityWithinTenant(OpportunityMapper mapper, Long tenantId, Opportunity opportunity) {
        int updated = mapper.update(opportunity, new UpdateWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("id", opportunity.getId())
                .eq("concurrency_version", opportunity.getConcurrencyVersion())
                .setSql("concurrency_version = concurrency_version + 1"));
        if (updated != 1) {
            throw new ConcurrentModificationException("opportunity", opportunity.getId());
        }
    }

    /**
     * 按当前租户和跟进任务编号执行任务更新，避免状态变更最终退化为只按主键更新。
     */
    private void updateTenantFollowTaskWithinTenant(FollowTaskMapper mapper, Long tenantId, FollowTask task) {
        mapper.update(task, tenantScope(tenantId).followTaskQuery().eq("id", task.getId()));
    }

    /**
     * 同步商机阶段变化活动，只有真实写入阶段历史后才生成活动。
     */
    private void syncOpportunityStageHistory(Opportunity opportunity, OpportunityStageHistory history) {
        if (tenantActivitySyncService != null && history != null) {
            TransactionAfterCommitExecutor.execute(() ->
                    tenantActivitySyncService.syncOpportunityStageHistory(opportunity, history));
        }
    }

    /**
     * 同步商机自动待办活动，未生成或未改动任务时不写活动。
     */
    private void syncFollowTask(FollowTask task, Long actorUserId) {
        if (tenantActivitySyncService != null && task != null) {
            TransactionAfterCommitExecutor.execute(() ->
                    tenantActivitySyncService.syncFollowTask(task, actorUserId));
        }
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
     * 查询当前租户的生效订阅，套餐摘要以这条记录为准。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(tenantScope(tenantId).subscriptionQuery()
                .eq("status", "active"));
    }

    /**
     * 根据订阅套餐编码查询套餐权益，用于判断商机能力是否开放。
     */
    private Plan loadPlan(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return null;
        }
        return planMapper.selectById(subscription.getPlanCode());
    }

    /**
     * 校验商机负责人必须是当前租户内 active 成员，避免把业务数据分配给停用或外部账号。
     */
    private void ensureAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMember member = requireTenantMemberMapper().selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", ownerUserId));
        if (member == null) {
            throw new IllegalArgumentException("负责人不存在或不属于当前企业");
        }
        if (!"active".equals(member.getStatus())) {
            throw new IllegalStateException("负责人不可用");
        }
        UserAccount account = loadUserAccount(ownerUserId);
        if (account == null || !"active".equals(account.getStatus())) {
            throw new IllegalStateException("负责人账号不可用");
        }
    }

    /**
     * 计算 CRM 读取负责人范围，统一解析器可用时优先复用组织树和角色数据范围配置。
     */
    private List<Long> effectiveCrmOwnerScopes(Long tenantId, Long currentUserId, String roleCode,
                                               Long requestedOwnerUserId) {
        if (crmDataScopeResolver != null) {
            return crmDataScopeResolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        }
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId == null ? null : singletonOwner(requestedOwnerUserId);
        }
        if ("department_manager".equals(roleCode)) {
            return requestedOrAllowedOwner(currentUserId, requestedOwnerUserId,
                    departmentOwnerUserIds(tenantId, currentUserId));
        }
        return singletonOwner(currentUserId);
    }

    /**
     * 将负责人集合追加到查询条件；空集合强制命中不存在的负责人，避免权限缺失时扩大读取。
     */
    private <T> void applyOwnerScope(QueryWrapper<T> query, List<Long> ownerUserIds) {
        if (ownerUserIds == null) {
            return;
        }
        if (ownerUserIds.isEmpty()) {
            query.eq("owner_user_id", -1L);
            return;
        }
        if (ownerUserIds.size() == 1) {
            query.eq("owner_user_id", ownerUserIds.get(0));
            return;
        }
        query.in("owner_user_id", ownerUserIds);
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，owner/admin/tenant_admin 可看全租户。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long tenantId, Long ownerUserId, Long currentUserId, String roleCode) {
        List<Long> ownerUserIds = effectiveCrmOwnerScopes(tenantId, currentUserId, roleCode, null);
        if (ownerUserIds == null) {
            return;
        }
        if (ownerUserId == null || !ownerUserIds.contains(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 缺少统一解析器时按当前成员所属部门收敛，保证老构造路径不会把主管扩大为全租户。
     */
    private List<Long> departmentOwnerUserIds(Long tenantId, Long currentUserId) {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            return singletonOwner(currentUserId);
        }
        TenantMember currentMember = mapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", currentUserId)
                .eq("status", "active"));
        if (currentMember == null || currentMember.getDepartmentId() == null) {
            return singletonOwner(currentUserId);
        }
        List<TenantMember> members = mapper.selectList(tenantScope(tenantId).tenantMemberQuery()
                .eq("status", "active")
                .eq("department_id", currentMember.getDepartmentId()));
        List<Long> ownerUserIds = new ArrayList<>();
        if (members != null) {
            for (TenantMember member : members) {
                if (member != null && member.getUserId() != null
                        && currentMember.getDepartmentId().equals(member.getDepartmentId())) {
                    ownerUserIds.add(member.getUserId());
                }
            }
        }
        if (!ownerUserIds.contains(currentUserId)) {
            ownerUserIds.add(currentUserId);
        }
        return ownerUserIds;
    }

    /**
     * 将请求负责人收敛到服务端允许集合内，避免前端 ownerUserId 扩大查询或写入范围。
     */
    private List<Long> requestedOrAllowedOwner(Long currentUserId, Long requestedOwnerUserId,
                                               List<Long> allowedOwnerUserIds) {
        List<Long> safeOwnerIds = allowedOwnerUserIds == null || allowedOwnerUserIds.isEmpty()
                ? singletonOwner(currentUserId) : allowedOwnerUserIds;
        if (requestedOwnerUserId == null) {
            return safeOwnerIds;
        }
        return safeOwnerIds.contains(requestedOwnerUserId)
                ? singletonOwner(requestedOwnerUserId) : new ArrayList<Long>();
    }

    /**
     * 构造单负责人集合，当前用户为空时返回空集合以保持拒绝读取。
     */
    private List<Long> singletonOwner(Long ownerUserId) {
        List<Long> values = new ArrayList<>();
        if (ownerUserId != null) {
            values.add(ownerUserId);
        }
        return values;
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
                "updatedAt", opportunity.getUpdatedAt(),
                "concurrencyVersion", opportunity.getConcurrencyVersion()
        );
    }

    /**
     * 根据商机阶段推导商机状态，赢单和输单视为关闭，其余阶段仍在推进中。
     */
    private String opportunityStatusForStage(String stage) {
        if ("won".equals(stage)) {
            return "won";
        }
        if ("lost".equals(stage)) {
            return "lost";
        }
        return "open";
    }

    /**
     * 根据租户销售阶段定义推导商机状态，自定义 won/lost 阶段与内置阶段保持同一语义。
     */
    private String opportunityStatusForStage(SalesStageDefinition definition) {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        if (salesProcessService != null) {
            return salesProcessService.stageStatus(definition);
        }
        return opportunityStatusForStage(definition.getStageCode());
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
     * 规范化当前租户销售阶段，优先使用租户自定义流程，未启用配置服务时沿用内置五阶段。
     */
    private SalesStageDefinition normalizeOpportunityStage(Long tenantId, String pipelineCode, Object value) {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        if (salesProcessService != null) {
            return salesProcessService.normalizeStage(tenantId, pipelineCode, value);
        }
        String stage = normalizeOpportunityStage(value);
        return new SalesStageDefinition(stage, opportunityStageName(tenantId, pipelineCode, stage), opportunityStatusForStage(stage));
    }

    /**
     * 按目标阶段配置校验本次商机写入字段，避免前端绕过阶段推进必填规则。
     */
    private void validateStageRequiredFields(SalesStageDefinition definition, String lossReason,
                                             LocalDate expectedCloseDate, LocalDateTime nextFollowAt) {
        for (String field : definition.getRequiredFields()) {
            if ("lossReason".equals(field) && optionalString(lossReason) == null) {
                throw new IllegalArgumentException("推进到该阶段必须填写输单原因");
            }
            if ("expectedCloseDate".equals(field) && expectedCloseDate == null) {
                throw new IllegalArgumentException("推进到该阶段必须填写预计成交日");
            }
            if ("nextFollowAt".equals(field) && nextFollowAt == null) {
                throw new IllegalArgumentException("推进到该阶段必须填写下次跟进时间");
            }
        }
    }

    /**
     * 获取默认销售管道编码，配置服务缺失时保持旧商机默认值。
     */
    private String defaultPipelineCode() {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        return salesProcessService == null ? "default" : salesProcessService.defaultPipelineCode();
    }

    /**
     * 规范化销售管道编码，空值返回 null 供编辑场景沿用原商机管道。
     */
    private String normalizePipelineCode(Object value) {
        String pipelineCode = optionalString(value);
        if (pipelineCode == null) {
            return null;
        }
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        return salesProcessService == null ? pipelineCode : salesProcessService.normalizePipelineCode(pipelineCode);
    }

    /**
     * 获取销售流程服务，可选依赖便于单元测试和旧启动场景平滑兼容。
     */
    private TenantSalesProcessService currentSalesProcessService() {
        if (salesProcessServiceProvider == null) {
            return null;
        }
        return salesProcessServiceProvider.getIfAvailable();
    }

    /**
     * 规范化输单原因，当前允许为空以兼容旧数据，统计时会归入未标注。
     */
    private String normalizeOpportunityLossReason(Object value) {
        String reason = optionalString(value);
        if (reason == null) {
            return null;
        }
        if (reason.length() > 255) {
            throw new IllegalArgumentException("输单原因不能超过 255 个字符");
        }
        return reason;
    }

    /**
     * 校验输单复盘字段，进入输单状态时必须能支撑后续复盘分析。
     */
    private void validateLostReviewFields(String status, String lostCompetitor, String lostReview, String lostNextStep) {
        if (!"lost".equals(status)) {
            return;
        }
        if (optionalString(lostCompetitor) == null) {
            throw new IllegalArgumentException("竞争对手不能为空");
        }
        if (optionalString(lostReview) == null || optionalString(lostNextStep) == null) {
            throw new IllegalArgumentException("输单复盘说明和下一步建议不能为空");
        }
    }

    /**
     * 组装关闭复盘草稿，输单兼容旧字段，赢单和关闭无效使用统一关闭字段。
     */
    private CloseReviewDraft closeReviewDraft(String status, Map<String, Object> body, String lossReason,
                                              String lostCompetitor, String lostReview, String lostNextStep) {
        String closeType = closeTypeForStatus(status);
        if (closeType == null) {
            return CloseReviewDraft.empty();
        }
        Object reasonValue = "lost".equals(closeType)
                ? firstPresentNonBlank(body, "closeReason", "lossReason", "reason")
                : firstPresentNonBlank(body, "closeReason", "winReason", "reason");
        Object competitorValue = "lost".equals(closeType)
                ? firstPresentNonBlank(body, "closeCompetitor", "lostCompetitor")
                : firstPresentNonBlank(body, "closeCompetitor", "wonCompetitor");
        Object reviewValue = "lost".equals(closeType)
                ? firstPresentNonBlank(body, "closeReview", "lostReview")
                : firstPresentNonBlank(body, "closeReview", "wonReview");
        Object nextStepValue = "lost".equals(closeType)
                ? firstPresentNonBlank(body, "closeNextStep", "lostNextStep")
                : firstPresentNonBlank(body, "closeNextStep", "closeNextAction", "wonNextStep", "nextAction");
        String closeReason = normalizeCloseReviewField(reasonValue == null ? lossReason : reasonValue,
                "关闭原因不能超过 255 个字符", 255);
        String closeCompetitor = normalizeCloseReviewField(competitorValue == null ? lostCompetitor : competitorValue,
                "关闭相关竞品不能超过 128 个字符", 128);
        String closeReview = normalizeCloseReviewField(reviewValue == null ? lostReview : reviewValue,
                "关闭复盘说明不能超过 500 个字符", 500);
        String closeNextStep = normalizeCloseReviewField(nextStepValue == null ? lostNextStep : nextStepValue,
                "关闭下一步动作不能超过 500 个字符", 500);
        return new CloseReviewDraft(closeType, closeReason, closeCompetitor, closeReview, closeNextStep);
    }

    /**
     * 校验关闭复盘必填字段，保证赢单、输单和关闭无效都能进入后续经营复盘。
     */
    private void validateCloseReviewFields(CloseReviewDraft draft) {
        if (draft == null || draft.closeType == null) {
            return;
        }
        if (optionalString(draft.closeReason) == null) {
            throw new IllegalArgumentException("关闭原因不能为空");
        }
        if (optionalString(draft.closeCompetitor) == null) {
            throw new IllegalArgumentException("关闭相关竞品不能为空");
        }
        if (optionalString(draft.closeReview) == null || optionalString(draft.closeNextStep) == null) {
            throw new IllegalArgumentException("关闭复盘说明和下一步动作不能为空");
        }
    }

    /**
     * 根据商机状态推导默认关闭类型，关闭无效动作由批量服务覆盖为 invalid。
     */
    private String closeTypeForStatus(String status) {
        if ("won".equals(status) || "lost".equals(status)) {
            return status;
        }
        return null;
    }

    /**
     * 规范化关闭复盘文本，统一长度限制并把空白文本转为空值。
     */
    private String normalizeCloseReviewField(Object value, String message, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 规范化输单复盘文本，空白转为空值并限制长度，避免长文本污染列表接口。
     */
    private String normalizeLostReviewField(Object value, String message, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 获取客户 Mapper，商机创建前必须先校验客户真实属于当前租户和当前可见范围。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
    }

    /**
     * 获取商机 Mapper，商机创建、推进和编辑必须真实写入商机表。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper opportunityMapper = this.opportunityMapper;
        if (opportunityMapper == null && opportunityMapperProvider != null) {
            opportunityMapper = opportunityMapperProvider.getIfAvailable();
        }
        if (opportunityMapper == null) {
            throw new IllegalStateException("商机查询组件不可用");
        }
        return opportunityMapper;
    }

    /**
     * 获取跟进任务 Mapper，商机自动待办必须真实写入并按租户边界同步。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        if (followTaskMapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return followTaskMapper;
    }

    /**
     * 获取商机阶段历史 Mapper，商机推进过程必须结构化留痕以支撑客户时间线。
     */
    private OpportunityStageHistoryMapper requireOpportunityStageHistoryMapper() {
        if (opportunityStageHistoryMapper == null) {
            throw new IllegalStateException("商机阶段历史组件不可用");
        }
        return opportunityStageHistoryMapper;
    }

    /**
     * 获取成员 Mapper，负责人校验必须真实读取租户成员关系。
     */
    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper tenantMemberMapper = tenantMemberMapperProvider.getIfAvailable();
        if (tenantMemberMapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        return tenantMemberMapper;
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名和启停状态等非敏感字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }

    /**
     * 查询操作者或负责人姓名，账号缺失时保留用户编号便于排查数据。
     */
    private String actorName(Long userId) {
        UserAccount account = loadUserAccount(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 执行商机字段规则校验，规则服务未启用时沿用原有阶段规则。
     */
    private void validateFieldRules(Long tenantId, String status, String stage, String roleCode, Map<String, Object> body) {
        if (tenantFieldRuleService != null) {
            tenantFieldRuleService.validateRequiredFields(tenantId, "opportunity", status, stage, roleCode, body);
        }
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空名称写入 CRM 核心表。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 按顺序读取请求体中的候选字段，用于兼容前端新旧参数名但仍保持服务端统一语义。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 按顺序读取第一个非空白字段，兼容新旧复盘字段别名但不让空字符串覆盖有效值。
     */
    private Object firstPresentNonBlank(Map<String, Object> body, String... keys) {
        for (String key : keys) {
            if (body.containsKey(key) && optionalString(body.get(key)) != null) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 读取必填数字参数，供客户和商机编号等服务端可信业务动作使用。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选数字参数，未传值时使用服务端默认编号，避免前端必须传入当前操作者编号。
     */
    private Long optionalLongValue(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return longValue(value, "编号格式无效");
    }

    /**
     * 读取非负整数参数，商机预计金额允许为 0 但不允许负数破坏销售预测口径。
     */
    private int nonNegativeIntValue(Object value, String missingMessage, String negativeMessage) {
        int parsedValue = intValue(value, missingMessage);
        if (parsedValue < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return parsedValue;
    }

    /**
     * 读取整数参数，兼容 JSON 数字和字符串数字，错误时返回清晰业务提示。
     */
    private int intValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选日期，商机预计成交日期允许为空但格式必须稳定。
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
     * 读取可选日期时间，下次跟进时间用于今日待办和逾期统计。
     */
    private LocalDateTime optionalLocalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 关闭复盘草稿，集中保存已规范化的关闭类型、原因、竞品、说明和下一步动作。
     */
    private static class CloseReviewDraft {
        private final String closeType;
        private final String closeReason;
        private final String closeCompetitor;
        private final String closeReview;
        private final String closeNextStep;

        /**
         * 创建关闭复盘草稿，字段均来自服务端归一后的可信业务参数。
         */
        private CloseReviewDraft(String closeType, String closeReason, String closeCompetitor,
                                 String closeReview, String closeNextStep) {
            this.closeType = closeType;
            this.closeReason = closeReason;
            this.closeCompetitor = closeCompetitor;
            this.closeReview = closeReview;
            this.closeNextStep = closeNextStep;
        }

        /**
         * 创建非关闭阶段的空草稿，调用方可统一执行校验流程。
         */
        private static CloseReviewDraft empty() {
            return new CloseReviewDraft(null, null, null, null, null);
        }
    }

    /**
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
