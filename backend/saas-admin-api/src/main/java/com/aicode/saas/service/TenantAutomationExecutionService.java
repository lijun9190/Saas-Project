package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户自动化执行服务，负责把已启用的自动化规则应用到商机阶段变化等业务事件。
 */
@Service
public class TenantAutomationExecutionService {
    private static final String OPPORTUNITY_STAGE_TRIGGER = "opportunity_stage_changed";
    private static final String LEAD_CREATED_TRIGGER = "lead_created";
    private static final String CREATE_FOLLOW_TASK_ACTION = "create_follow_task";
    private static final String ASSIGN_LEAD_ACTION = "assign_lead";
    private static final String CREATE_NOTIFICATION_ACTION = "create_notification";
    private static final String NOTIFY_OWNER_ACTION = "notify_owner";
    private static final String TAG_OBJECT_ACTION = "tag_object";
    private static final String CHANGE_CUSTOMER_LIFECYCLE_ACTION = "change_customer_lifecycle";
    private static final String ASSIGN_OWNER_ACTION = "assign_owner";
    private static final String CREATE_RENEWAL_OPPORTUNITY_ACTION = "create_renewal_opportunity";
    private static final String AUTOMATION_OPPORTUNITY_SOURCE = "opportunity_automation";
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private final ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider;
    private TenantAutomationConditionService tenantAutomationConditionService = new TenantAutomationConditionService();
    private TenantLeadAssignmentService tenantLeadAssignmentService;
    private TenantNotificationService tenantNotificationService;
    private TenantTagService tenantTagService;
    private TenantCustomerCommandService tenantCustomerCommandService;
    private TenantOpportunityBulkOperationService tenantOpportunityBulkOperationService;
    private TenantContractRenewalService tenantContractRenewalService;

    /**
     * 注入自动化规则、跟进任务和执行日志 Mapper，执行过程始终在当前租户边界内读写。
     */
    @Autowired
    public TenantAutomationExecutionService(ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider,
                                            ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                            ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider) {
        this.automationRuleMapperProvider = automationRuleMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.automationExecutionLogMapperProvider = automationExecutionLogMapperProvider;
    }

    /**
     * 注入线索分配服务，自动化规则只负责策略路由，实际负责人变更和历史由分配服务统一处理。
     */
    @Autowired(required = false)
    public void setTenantLeadAssignmentService(TenantLeadAssignmentService tenantLeadAssignmentService) {
        this.tenantLeadAssignmentService = tenantLeadAssignmentService;
    }

    /**
     * 注入站内通知服务，自动化只创建站内通知，不触发外部消息投递。
     */
    @Autowired(required = false)
    public void setTenantNotificationService(TenantNotificationService tenantNotificationService) {
        this.tenantNotificationService = tenantNotificationService;
    }

    /**
     * 注入对象标签服务，自动化打标复用标签白名单和重复绑定保护。
     */
    @Autowired(required = false)
    public void setTenantTagService(TenantTagService tenantTagService) {
        this.tenantTagService = tenantTagService;
    }

    /**
     * 注入客户命令服务，客户生命周期和负责人变化必须通过客户领域规则留痕。
     */
    @Autowired(required = false)
    public void setTenantCustomerCommandService(TenantCustomerCommandService tenantCustomerCommandService) {
        this.tenantCustomerCommandService = tenantCustomerCommandService;
    }

    /**
     * 注入商机批量操作服务，商机负责人分配沿用成员校验和审计口径。
     */
    @Autowired(required = false)
    public void setTenantOpportunityBulkOperationService(
            TenantOpportunityBulkOperationService tenantOpportunityBulkOperationService) {
        this.tenantOpportunityBulkOperationService = tenantOpportunityBulkOperationService;
    }

    /**
     * 注入合同续约服务，自动化只复用站内续约商机创建能力。
     */
    @Autowired(required = false)
    public void setTenantContractRenewalService(TenantContractRenewalService tenantContractRenewalService) {
        this.tenantContractRenewalService = tenantContractRenewalService;
    }

    /**
     * 执行商机阶段变化自动化，只有目标阶段命中规则配置时才创建跟进任务。
     */
    public void executeOpportunityStageChanged(Long tenantId, Opportunity opportunity, String fromStage, String toStage) {
        if (tenantId == null || opportunity == null || toStage == null || sameStage(fromStage, toStage)) {
            return;
        }
        for (AutomationRule rule : opportunityStageRules(tenantId)) {
            if (!isCurrentTenantStageRule(rule, tenantId) || !matchesStage(rule, opportunity, toStage)) {
                continue;
            }
            executeOpportunityRule(tenantId, opportunity, rule);
        }
    }

    /**
     * 执行新线索创建自动化，支持指定成员、按负载和轮询三类分配策略。
     */
    public void executeLeadCreated(Long tenantId, Long actorUserId, Lead lead) {
        if (tenantId == null || lead == null || lead.getId() == null || tenantLeadAssignmentService == null) {
            return;
        }
        for (AutomationRule rule : leadCreatedRules(tenantId)) {
            if (!isCurrentTenantLeadAssignmentRule(rule, tenantId)) {
                continue;
            }
            executeLeadAssignmentRule(tenantId, actorUserId, lead, rule);
        }
    }

    /**
     * 执行对象触发类自动化规则，当前用于客户、合同、商机和任务类事件的条件匹配、动作分发和重复保护。
     */
    public void executeObjectTriggeredRules(Long tenantId, Long actorUserId, String triggerType, String objectType,
                                            Long objectId, Map<String, Object> facts) {
        if (tenantId == null || triggerType == null || objectType == null || objectId == null) {
            return;
        }
        for (AutomationRule rule : objectTriggeredRules(tenantId, triggerType)) {
            if (!isCurrentTenantObjectRule(rule, tenantId, triggerType)) {
                continue;
            }
            executeObjectRule(tenantId, actorUserId, rule, objectType, objectId, facts);
        }
    }

    /**
     * 注入条件匹配服务，测试和运行时都使用同一套白名单解析规则。
     */
    @Autowired(required = false)
    public void setTenantAutomationConditionService(TenantAutomationConditionService tenantAutomationConditionService) {
        if (tenantAutomationConditionService != null) {
            this.tenantAutomationConditionService = tenantAutomationConditionService;
        }
    }

    /**
     * 查询当前租户启用的商机阶段变化规则，按优先级升序执行。
     */
    private List<AutomationRule> opportunityStageRules(Long tenantId) {
        AutomationRuleMapper mapper = automationRuleMapper();
        if (mapper == null) {
            return Collections.emptyList();
        }
        return mapper.selectList(tenantScope(tenantId).automationRuleQuery()
                .eq("trigger_type", OPPORTUNITY_STAGE_TRIGGER)
                .eq("action_type", CREATE_FOLLOW_TASK_ACTION)
                .eq("enabled", true)
                .eq("status", "active")
                .orderByAsc("priority"));
    }

    /**
     * 查询当前租户启用的新线索分配规则，按优先级升序执行。
     */
    private List<AutomationRule> leadCreatedRules(Long tenantId) {
        AutomationRuleMapper mapper = automationRuleMapper();
        if (mapper == null) {
            return Collections.emptyList();
        }
        return mapper.selectList(tenantScope(tenantId).automationRuleQuery()
                .eq("trigger_type", LEAD_CREATED_TRIGGER)
                .eq("action_type", ASSIGN_LEAD_ACTION)
                .eq("enabled", true)
                .eq("status", "active")
                .orderByAsc("priority"));
    }

    /**
     * 查询当前租户指定触发器下的启用规则，动作类型在执行分发时再做白名单处理。
     */
    private List<AutomationRule> objectTriggeredRules(Long tenantId, String triggerType) {
        AutomationRuleMapper mapper = automationRuleMapper();
        if (mapper == null) {
            return Collections.emptyList();
        }
        return mapper.selectList(tenantScope(tenantId).automationRuleQuery()
                .eq("trigger_type", triggerType)
                .eq("enabled", true)
                .eq("status", "active")
                .orderByAsc("priority"));
    }

    /**
     * 执行单条阶段变化规则，成功、跳过和失败都会写入执行日志便于管理员排查。
     */
    private void executeOpportunityRule(Long tenantId, Opportunity opportunity, AutomationRule rule) {
        try {
            String title = actionText(rule, "title", "跟进商机：" + opportunity.getName());
            String content = actionText(rule, "content", "商机进入阶段后自动创建跟进任务");
            LocalDateTime dueAt = LocalDateTime.now().plusDays(actionInt(rule, "dueDays", 1));
            if (duplicateTaskExists(tenantId, opportunity, title)) {
                writeExecutionLog(tenantId, rule, "skipped", 0, 1, "同一商机同一规则已存在自动化任务");
                return;
            }
            FollowTask task = new FollowTask(null, tenantId, opportunity.getOwnerUserId(),
                    AUTOMATION_OPPORTUNITY_SOURCE, opportunity.getId(), title, content, dueAt);
            requireFollowTaskMapper().insert(task);
            writeExecutionLog(tenantId, rule, "success", 1, 0, "已创建商机阶段跟进任务");
        } catch (RuntimeException ex) {
            writeExecutionLog(tenantId, rule, "failed", 0, 0, safeDetail(ex.getMessage()));
        }
    }

    /**
     * 执行线索分配规则，具体更新、历史和首次跟进任务由线索分配服务完成。
     */
    private void executeLeadAssignmentRule(Long tenantId, Long actorUserId, Lead lead, AutomationRule rule) {
        try {
            Map<String, Object> actionConfig = jsonConfig(rule.getActionConfig());
            String strategy = optionalString(actionConfig.get("strategy"));
            if ("specified".equals(strategy)) {
                Long ownerUserId = longConfig(actionConfig.get("ownerUserId"), "指定分配成员不能为空");
                tenantLeadAssignmentService.assignTenantLead(tenantId, actorUserId, lead.getId(),
                        row("ownerUserId", ownerUserId));
            } else if ("load".equals(strategy) || "round_robin".equals(strategy) || strategy == null) {
                tenantLeadAssignmentService.autoAssignTenantLeads(tenantId, actorUserId,
                        row("leadIds", Collections.singletonList(lead.getId())));
            } else {
                throw new IllegalArgumentException("线索分配策略无效");
            }
            writeExecutionLog(tenantId, rule, "success", 1, 0, "新线索已按自动化规则分配");
        } catch (RuntimeException ex) {
            writeExecutionLog(tenantId, rule, "failed", 0, 0, safeDetail(ex.getMessage()));
        }
    }

    /**
     * 执行对象触发规则，条件、重复保护和动作分发都返回统一动作结果便于日志解释。
     */
    private void executeObjectRule(Long tenantId, Long actorUserId, AutomationRule rule, String objectType,
                                   Long objectId, Map<String, Object> facts) {
        try {
            if (!tenantAutomationConditionService.matches(rule.getConditionConfig(), facts)) {
                return;
            }
            Long targetUserId = actionTargetUserId(rule, facts);
            AutomationExecutionLog claim = claimRepeatProtectedExecution(tenantId, rule, objectType, objectId,
                    targetUserId);
            if (repeatProtectMinutes(rule) > 0 && claim == null) {
                return;
            }
            ActionResult result = executeObjectAction(tenantId, actorUserId, rule, objectType, objectId, facts,
                    targetUserId);
            if (claim == null) {
                writeExecutionLog(tenantId, rule, objectType, objectId, targetUserId, result);
            } else {
                finishClaimedExecution(claim, result);
            }
        } catch (RuntimeException ex) {
            writeExecutionLog(tenantId, rule, objectType, objectId, null,
                    ActionResult.failed(safeDetail(ex.getMessage())));
        }
    }

    /**
     * 按动作类型分发到站内领域服务，所有外部通知和支付类动作都不在本执行器内实现。
     */
    private ActionResult executeObjectAction(Long tenantId, Long actorUserId, AutomationRule rule, String objectType,
                                             Long objectId, Map<String, Object> facts, Long targetUserId) {
        String actionType = rule.getActionType();
        if (CREATE_FOLLOW_TASK_ACTION.equals(actionType)) {
            return executeCreateFollowTaskAction(tenantId, rule, objectType, objectId, targetUserId);
        }
        if (CREATE_NOTIFICATION_ACTION.equals(actionType) || NOTIFY_OWNER_ACTION.equals(actionType)) {
            return executeNotificationAction(tenantId, rule, objectType, objectId, targetUserId);
        }
        if (TAG_OBJECT_ACTION.equals(actionType)) {
            return executeTagObjectAction(tenantId, actorUserId, rule, objectType, objectId);
        }
        if (CHANGE_CUSTOMER_LIFECYCLE_ACTION.equals(actionType)) {
            return executeChangeCustomerLifecycleAction(tenantId, actorUserId, rule, objectType, objectId);
        }
        if (ASSIGN_OWNER_ACTION.equals(actionType)) {
            return executeAssignOwnerAction(tenantId, actorUserId, rule, objectType, objectId, targetUserId);
        }
        if (ASSIGN_LEAD_ACTION.equals(actionType)) {
            return executeAssignLeadAction(tenantId, actorUserId, rule, objectType, objectId);
        }
        if (CREATE_RENEWAL_OPPORTUNITY_ACTION.equals(actionType)) {
            return executeCreateRenewalOpportunityAction(tenantId, actorUserId, rule, objectType, objectId);
        }
        throw new IllegalArgumentException("自动化动作类型无效");
    }

    /**
     * 执行对象触发的跟进任务创建，来源对象直接使用触发对象，避免来源链路丢失。
     */
    private ActionResult executeCreateFollowTaskAction(Long tenantId, AutomationRule rule, String objectType,
                                                       Long objectId, Long ownerUserId) {
        if (ownerUserId == null) {
            return ActionResult.skipped("跟进任务负责人缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        String title = actionText(rule, "title", "自动化跟进任务");
        String content = actionText(rule, "content", "自动化规则触发后创建跟进任务");
        LocalDateTime dueAt = LocalDateTime.now().plusDays(actionInt(rule, "dueDays", 1));
        if (duplicateObjectTaskExists(tenantId, objectType, objectId, title)) {
            return ActionResult.skipped("重复保护命中，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId + "，标题=" + title);
        }
        requireFollowTaskMapper().insert(new FollowTask(null, tenantId, ownerUserId,
                objectType, objectId, title, content, dueAt));
        return ActionResult.success(1, "已真实执行动作 create_follow_task，对象=" + objectType + ":" + objectId
                + "，创建或更新=1，跳过=0，接收人=" + ownerUserId);
    }

    /**
     * 执行站内通知创建，create_notification 使用配置接收人，notify_owner 使用对象负责人。
     */
    private ActionResult executeNotificationAction(Long tenantId, AutomationRule rule, String objectType,
                                                   Long objectId, Long recipientUserId) {
        if (tenantNotificationService == null) {
            return ActionResult.skipped("通知组件缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        if (recipientUserId == null) {
            return ActionResult.skipped("通知接收人缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        tenantNotificationService.createTenantNotification(tenantId, recipientUserId, row(
                "notificationType", actionText(rule, "notificationType", "automation_action"),
                "title", actionText(rule, "title", "自动化通知"),
                "content", actionText(rule, "content", "自动化规则触发后创建站内通知"),
                "sourceType", objectType,
                "sourceId", objectId
        ));
        return ActionResult.success(1, "已真实执行动作 " + rule.getActionType()
                + "，对象=" + objectType + ":" + objectId + "，创建或更新=1，跳过=0，接收人=" + recipientUserId);
    }

    /**
     * 执行对象标签绑定，仅支持标签服务当前开放的客户、线索和商机对象类型。
     */
    private ActionResult executeTagObjectAction(Long tenantId, Long actorUserId, AutomationRule rule,
                                                String objectType, Long objectId) {
        if (!isTaggableObjectType(objectType)) {
            return ActionResult.skipped("对象类型不支持打标，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        if (tenantTagService == null) {
            return ActionResult.skipped("标签组件缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        List<Long> tagIds = tagIds(rule);
        if (tagIds.isEmpty()) {
            return ActionResult.skipped("标签配置缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        Map<String, Object> result = tenantTagService.bindObjectTags(tenantId, actorUserId, objectType, objectId, tagIds);
        int boundCount = intResult(result, "boundCount", 0);
        if (boundCount <= 0) {
            return ActionResult.skipped("标签关系已存在或未新增，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        return ActionResult.success(boundCount, "已真实执行动作 tag_object，对象=" + objectType + ":" + objectId
                + "，创建或更新=" + boundCount + "，跳过=0");
    }

    /**
     * 执行客户生命周期调整，非客户对象直接跳过，避免规则配置误改其他对象。
     */
    private ActionResult executeChangeCustomerLifecycleAction(Long tenantId, Long actorUserId, AutomationRule rule,
                                                              String objectType, Long objectId) {
        if (!"customer".equals(objectType)) {
            return ActionResult.skipped("对象类型不支持生命周期调整，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        if (tenantCustomerCommandService == null) {
            return ActionResult.skipped("客户命令组件缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        String lifecycleStage = optionalString(jsonConfig(rule.getActionConfig()).get("lifecycleStage"));
        if (lifecycleStage == null) {
            return ActionResult.skipped("生命周期目标阶段缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        Map<String, Object> result = tenantCustomerCommandService.changeCustomerLifecycleByAutomation(tenantId,
                actorUserId, objectId, lifecycleStage);
        return actionResultFromCounts(result, "changedCount", "skippedCount", rule.getActionType(), objectType,
                objectId, null);
    }

    /**
     * 执行负责人分配，客户和商机分别复用各自领域服务，其他对象类型跳过。
     */
    private ActionResult executeAssignOwnerAction(Long tenantId, Long actorUserId, AutomationRule rule,
                                                  String objectType, Long objectId, Long ownerUserId) {
        if (ownerUserId == null) {
            return ActionResult.skipped("目标负责人缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        if ("customer".equals(objectType)) {
            if (tenantCustomerCommandService == null) {
                return ActionResult.skipped("客户命令组件缺失，动作=" + rule.getActionType()
                        + "，对象=" + objectType + ":" + objectId);
            }
            Map<String, Object> result = tenantCustomerCommandService.assignCustomerOwnerByAutomation(tenantId,
                    actorUserId, objectId, ownerUserId);
            return actionResultFromCounts(result, "changedCount", "skippedCount", rule.getActionType(), objectType,
                    objectId, ownerUserId);
        }
        if ("opportunity".equals(objectType)) {
            if (tenantOpportunityBulkOperationService == null) {
                return ActionResult.skipped("商机批量操作组件缺失，动作=" + rule.getActionType()
                        + "，对象=" + objectType + ":" + objectId);
            }
            Map<String, Object> result = tenantOpportunityBulkOperationService.bulkAssign(tenantId, actorUserId,
                    "owner", Collections.singletonList(objectId), ownerUserId);
            return actionResultFromCounts(result, "successCount", "failureCount", rule.getActionType(), objectType,
                    objectId, ownerUserId);
        }
        return ActionResult.skipped("对象类型不支持负责人分配，动作=" + rule.getActionType()
                + "，对象=" + objectType + ":" + objectId);
    }

    /**
     * 执行线索分配动作，继续把负责人写入、历史和首次跟进任务交给线索分配服务。
     */
    private ActionResult executeAssignLeadAction(Long tenantId, Long actorUserId, AutomationRule rule,
                                                 String objectType, Long objectId) {
        if (!"lead".equals(objectType)) {
            return ActionResult.skipped("对象类型不支持线索分配，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        if (tenantLeadAssignmentService == null) {
            return ActionResult.skipped("线索分配组件缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        Map<String, Object> actionConfig = jsonConfig(rule.getActionConfig());
        String strategy = optionalString(actionConfig.get("strategy"));
        if ("specified".equals(strategy)) {
            Long ownerUserId = longConfig(actionConfig.get("ownerUserId"), "指定分配成员不能为空");
            tenantLeadAssignmentService.assignTenantLead(tenantId, actorUserId, objectId,
                    row("ownerUserId", ownerUserId));
        } else if ("load".equals(strategy) || "round_robin".equals(strategy) || strategy == null) {
            tenantLeadAssignmentService.autoAssignTenantLeads(tenantId, actorUserId,
                    row("leadIds", Collections.singletonList(objectId)));
        } else {
            throw new IllegalArgumentException("线索分配策略无效");
        }
        return ActionResult.success(1, "已真实执行动作 assign_lead，对象=" + objectType + ":" + objectId
                + "，创建或更新=1，跳过=0");
    }

    /**
     * 执行合同续约商机创建，非合同对象跳过，续约商机编号来自合同续约服务返回值。
     */
    private ActionResult executeCreateRenewalOpportunityAction(Long tenantId, Long actorUserId, AutomationRule rule,
                                                               String objectType, Long objectId) {
        if (!"contract".equals(objectType)) {
            return ActionResult.skipped("对象类型不支持创建续约商机，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        if (tenantContractRenewalService == null) {
            return ActionResult.skipped("合同续约组件缺失，动作=" + rule.getActionType()
                    + "，对象=" + objectType + ":" + objectId);
        }
        Map<String, Object> result = tenantContractRenewalService.createRenewalOpportunity(tenantId, actorUserId,
                objectId);
        Object opportunityId = result == null ? null : result.get("opportunityId");
        return ActionResult.success(1, "已真实执行动作 create_renewal_opportunity，对象=" + objectType + ":" + objectId
                + "，创建或更新=1，跳过=0，商机=" + (opportunityId == null ? "-" : opportunityId));
    }

    /**
     * 判断是否已经为同一商机创建过相同规则任务，避免阶段重复提交导致待办膨胀。
     */
    private boolean duplicateTaskExists(Long tenantId, Opportunity opportunity, String title) {
        FollowTask task = requireFollowTaskMapper().selectOne(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", AUTOMATION_OPPORTUNITY_SOURCE)
                .eq("source_id", opportunity.getId())
                .eq("title", title));
        return task != null && tenantId.equals(task.getTenantId())
                && AUTOMATION_OPPORTUNITY_SOURCE.equals(task.getSourceType())
                && opportunity.getId().equals(task.getSourceId());
    }

    /**
     * 判断对象触发的跟进任务是否已存在，重复任务以触发对象和标题作为幂等边界。
     */
    private boolean duplicateObjectTaskExists(Long tenantId, String objectType, Long objectId, String title) {
        FollowTask task = requireFollowTaskMapper().selectOne(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", objectType)
                .eq("source_id", objectId)
                .eq("title", title));
        return task != null && tenantId.equals(task.getTenantId())
                && objectType.equals(task.getSourceType())
                && objectId.equals(task.getSourceId());
    }

    /**
     * 判断规则阶段配置是否命中本次商机目标阶段，管道编码未配置时默认匹配全部管道。
     */
    private boolean matchesStage(AutomationRule rule, Opportunity opportunity, String toStage) {
        Map<String, Object> triggerConfig = jsonConfig(rule.getTriggerConfig());
        String stageCode = optionalString(triggerConfig.get("stageCode"));
        if (stageCode != null && !stageCode.equals(toStage)) {
            return false;
        }
        String pipelineCode = optionalString(triggerConfig.get("pipelineCode"));
        return pipelineCode == null || pipelineCode.equals(opportunity.getPipelineCode());
    }

    /**
     * 校验规则来自当前租户且仍处于启用状态，防御异常 Mapper 返回跨租户或停用规则。
     */
    private boolean isCurrentTenantStageRule(AutomationRule rule, Long tenantId) {
        return rule != null
                && tenantId.equals(rule.getTenantId())
                && OPPORTUNITY_STAGE_TRIGGER.equals(rule.getTriggerType())
                && CREATE_FOLLOW_TASK_ACTION.equals(rule.getActionType())
                && !"inactive".equals(rule.getStatus())
                && !Boolean.FALSE.equals(rule.getEnabled());
    }

    /**
     * 校验线索分配规则来自当前租户且仍处于启用状态。
     */
    private boolean isCurrentTenantLeadAssignmentRule(AutomationRule rule, Long tenantId) {
        return rule != null
                && tenantId.equals(rule.getTenantId())
                && LEAD_CREATED_TRIGGER.equals(rule.getTriggerType())
                && ASSIGN_LEAD_ACTION.equals(rule.getActionType())
                && !"inactive".equals(rule.getStatus())
                && !Boolean.FALSE.equals(rule.getEnabled());
    }

    /**
     * 校验对象触发规则来自当前租户且触发类型一致，防御异常 Mapper 返回跨租户规则。
     */
    private boolean isCurrentTenantObjectRule(AutomationRule rule, Long tenantId, String triggerType) {
        return rule != null
                && tenantId.equals(rule.getTenantId())
                && triggerType.equals(rule.getTriggerType())
                && !"inactive".equals(rule.getStatus())
                && !Boolean.FALSE.equals(rule.getEnabled());
    }

    /**
     * 判断对象触发规则是否使用已开放的动作类型。
     */
    private boolean isExpandedAction(String actionType) {
        return CREATE_FOLLOW_TASK_ACTION.equals(actionType) || ASSIGN_LEAD_ACTION.equals(actionType)
                || NOTIFY_OWNER_ACTION.equals(actionType) || CREATE_NOTIFICATION_ACTION.equals(actionType)
                || TAG_OBJECT_ACTION.equals(actionType) || CHANGE_CUSTOMER_LIFECYCLE_ACTION.equals(actionType)
                || ASSIGN_OWNER_ACTION.equals(actionType) || CREATE_RENEWAL_OPPORTUNITY_ACTION.equals(actionType);
    }

    /**
     * 从动作配置或对象事实中解析动作目标用户，重复保护需要同时包含规则、对象和目标用户。
     */
    private Long actionTargetUserId(AutomationRule rule, Map<String, Object> facts) {
        Map<String, Object> actionConfig = jsonConfig(rule.getActionConfig());
        Object configured = actionConfig.get("recipientUserId");
        if (configured == null) {
            configured = actionConfig.get("ownerUserId");
        }
        if (configured != null) {
            return longConfig(configured, "动作目标用户不能为空");
        }
        Object owner = facts == null ? null : facts.get("ownerUserId");
        return owner == null ? null : longConfig(owner, "负责人编号无效");
    }

    /**
     * 判断标签服务当前支持的业务对象类型，合同和工单暂不写入对象标签。
     */
    private boolean isTaggableObjectType(String objectType) {
        return "customer".equals(objectType) || "lead".equals(objectType) || "opportunity".equals(objectType);
    }

    /**
     * 从动作配置读取标签编号数组，支持 JSON 数字和字符串数字两类输入。
     */
    private List<Long> tagIds(AutomationRule rule) {
        Object value = jsonConfig(rule.getActionConfig()).get("tagIds");
        List<Long> ids = new ArrayList<>();
        if (!(value instanceof List)) {
            return ids;
        }
        for (Object item : (List<?>) value) {
            ids.add(longConfig(item, "标签编号无效"));
        }
        return ids;
    }

    /**
     * 将领域服务返回的数量统一转换为自动化执行结果，零变更按跳过记录。
     */
    private ActionResult actionResultFromCounts(Map<String, Object> result, String createdKey, String skippedKey,
                                                String actionType, String objectType, Long objectId,
                                                Long targetUserId) {
        int createdCount = intResult(result, createdKey, result == null ? 1 : 0);
        int skippedCount = intResult(result, skippedKey, 0);
        String detail = "已真实执行动作 " + actionType + "，对象=" + objectType + ":" + objectId
                + "，创建或更新=" + createdCount + "，跳过=" + skippedCount
                + "，接收人=" + (targetUserId == null ? "-" : targetUserId);
        if (createdCount <= 0 && skippedCount > 0) {
            return ActionResult.skipped(detail);
        }
        return ActionResult.success(createdCount, detail);
    }

    /**
     * 从领域服务结果中读取整型计数，空返回时允许调用方用默认值承接旧服务。
     */
    private int intResult(Map<String, Object> result, String key, int defaultValue) {
        if (result == null || result.get(key) == null) {
            return defaultValue;
        }
        Object value = result.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    /**
     * 检查重复保护窗口，按规则、动作、对象和目标用户做结构化匹配，不依赖日志说明文本。
     */
    private AutomationExecutionLog claimRepeatProtectedExecution(Long tenantId, AutomationRule rule,
                                                                  String objectType, Long objectId,
                                                                  Long recipientUserId) {
        int minutes = repeatProtectMinutes(rule);
        if (minutes <= 0) {
            return null;
        }
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            throw new IllegalStateException("自动化执行日志组件不可用");
        }
        String idempotencyKey = idempotencyKey(rule, objectType, objectId, recipientUserId, minutes);
        AutomationExecutionLog claim = new AutomationExecutionLog(null, tenantId, ruleCode(rule), rule.getName(),
                rule.getTriggerType(), rule.getActionType(), objectType, objectId, recipientUserId, idempotencyKey,
                "running", 0, 0, "自动化动作已原子认领", LocalDateTime.now());
        try {
            mapper.insert(claim);
            return claim;
        } catch (DuplicateKeyException ex) {
            return null;
        }
    }

    /**
     * 完成已认领的自动化执行记录，同一幂等键只更新一行而不追加 skipped 日志。
     */
    private void finishClaimedExecution(AutomationExecutionLog claim, ActionResult result) {
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null || claim == null) {
            return;
        }
        mapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<AutomationExecutionLog>()
                .set("status", result.status)
                .set("created_count", result.createdCount)
                .set("skipped_count", result.skippedCount)
                .set("detail", result.detail)
                .set("executed_at", LocalDateTime.now())
                .eq("tenant_id", claim.getTenantId())
                .eq("idempotency_key", claim.getIdempotencyKey()));
    }

    /**
     * 读取规则重复保护窗口，非正数表示该动作不启用窗口幂等。
     */
    private int repeatProtectMinutes(AutomationRule rule) {
        return actionIntValue(jsonConfig(rule.getActionConfig()).get("repeatProtectMinutes"), 0);
    }

    /**
     * 生成规则、动作、对象、接收人和时间窗口组成的稳定幂等键。
     */
    private String idempotencyKey(AutomationRule rule, String objectType, Long objectId,
                                  Long recipientUserId, int minutes) {
        long window = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC) / Math.max(60L, minutes * 60L);
        return ruleCode(rule) + "|" + rule.getActionType() + "|" + objectType + "|" + objectId + "|"
                + (recipientUserId == null ? "-" : recipientUserId) + "|" + window;
    }

    /**
     * 读取动作配置中的文本字段，空值使用服务端默认文案。
     */
    private String actionText(AutomationRule rule, String key, String defaultValue) {
        String value = optionalString(jsonConfig(rule.getActionConfig()).get(key));
        return value == null ? defaultValue : value;
    }

    /**
     * 读取动作配置中的整数字段，非法配置交由执行日志记录失败原因。
     */
    private int actionInt(AutomationRule rule, String key, int defaultValue) {
        Object value = jsonConfig(rule.getActionConfig()).get(key);
        return actionIntValue(value, defaultValue);
    }

    /**
     * 读取动作配置中的整数值，用于到期天数和重复保护窗口。
     */
    private int actionIntValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        int parsed = Integer.parseInt(String.valueOf(value).trim());
        if (parsed < 0) {
            throw new IllegalArgumentException("自动化任务到期天数不能为负数");
        }
        return parsed;
    }

    /**
     * 读取必填长整型配置，供指定成员分配策略使用。
     */
    private Long longConfig(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 解析 JSON 配置，空配置按空对象处理，非法 JSON 作为规则执行失败写入日志。
     */
    private Map<String, Object> jsonConfig(String text) {
        String value = optionalString(text);
        if (value == null) {
            return Collections.emptyMap();
        }
        try {
            return JSON_MAPPER.readValue(value, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            throw new IllegalArgumentException("自动化规则配置不是有效 JSON");
        }
    }

    /**
     * 写入自动化执行日志，日志内容只保留脱敏结果和数量，不写入客户敏感信息。
     */
    private void writeExecutionLog(Long tenantId, AutomationRule rule, String status,
                                   int createdCount, int skippedCount, String detail) {
        writeExecutionLog(tenantId, rule, null, null, null, status, createdCount, skippedCount, detail);
    }

    /**
     * 写入带对象维度的自动化执行日志，结构化字段用于动作级重复保护。
     */
    private void writeExecutionLog(Long tenantId, AutomationRule rule, String objectType, Long objectId,
                                   Long targetUserId, String status, int createdCount, int skippedCount,
                                   String detail) {
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            return;
        }
        mapper.insert(new AutomationExecutionLog(null, tenantId, ruleCode(rule), rule.getName(),
                rule.getTriggerType(), rule.getActionType(), objectType, objectId, targetUserId, null,
                status, createdCount, skippedCount, detail, LocalDateTime.now()));
    }

    /**
     * 写入统一动作结果，避免各动作自行拼接状态和数量导致日志口径不一致。
     */
    private void writeExecutionLog(Long tenantId, AutomationRule rule, ActionResult result) {
        writeExecutionLog(tenantId, rule, result.status, result.createdCount, result.skippedCount, result.detail);
    }

    /**
     * 写入对象触发动作结果，保留动作、对象和目标用户用于后续幂等判断。
     */
    private void writeExecutionLog(Long tenantId, AutomationRule rule, String objectType, Long objectId,
                                   Long targetUserId, ActionResult result) {
        writeExecutionLog(tenantId, rule, objectType, objectId, targetUserId,
                result.status, result.createdCount, result.skippedCount, result.detail);
    }

    /**
     * 生成稳定规则编码，优先使用重复保护键，否则使用规则编号兜底。
     */
    private String ruleCode(AutomationRule rule) {
        String repeatProtectKey = optionalString(rule.getRepeatProtectKey());
        return repeatProtectKey == null ? "automation_rule_" + rule.getId() : repeatProtectKey;
    }

    /**
     * 限制异常说明长度，避免日志字段超长导致二次写入失败。
     */
    private String safeDetail(String detail) {
        String value = optionalString(detail);
        if (value == null) {
            return "自动化规则执行失败";
        }
        String redacted = value
                .replaceAll("(?i)(token|password|apiKey|api_key|secret)\\s*[:=]\\s*[^\\s,;]+",
                        "$1=[REDACTED]")
                .replaceAll("(?i)sk-[a-z0-9]{8,}", "[REDACTED]");
        return redacted.length() <= 500 ? redacted : redacted.substring(0, 500);
    }

    /**
     * 判断阶段是否实际变化，重复保存相同阶段不触发自动化动作。
     */
    private boolean sameStage(String fromStage, String toStage) {
        return fromStage == null ? toStage == null : fromStage.equals(toStage);
    }

    /**
     * 读取可选文本，空白字符串按未配置处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 获取自动化规则 Mapper，缺失时不影响主业务阶段更新。
     */
    private AutomationRuleMapper automationRuleMapper() {
        return automationRuleMapperProvider == null ? null : automationRuleMapperProvider.getIfAvailable();
    }

    /**
     * 获取跟进任务 Mapper，执行规则时必须真实写入或查询重复任务。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取自动化执行日志 Mapper，缺失时只跳过日志不影响主业务流程。
     */
    private AutomationExecutionLogMapper automationExecutionLogMapper() {
        return automationExecutionLogMapperProvider == null ? null
                : automationExecutionLogMapperProvider.getIfAvailable();
    }

    /**
     * 创建当前租户的查询工厂，自动化规则和任务读取必须追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 组装接口风格参数 Map，复用线索分配服务已有入参结构。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 自动化动作执行结果，统一表达成功、跳过、失败三类日志状态和数量。
     */
    private static class ActionResult {
        private final String status;
        private final int createdCount;
        private final int skippedCount;
        private final String detail;

        /**
         * 创建动作结果，调用方必须传入已脱敏且可解释的日志详情。
         */
        private ActionResult(String status, int createdCount, int skippedCount, String detail) {
            this.status = status;
            this.createdCount = createdCount;
            this.skippedCount = skippedCount;
            this.detail = detail;
        }

        /**
         * 构造成功结果，createdCount 表示真实创建或更新的业务记录数。
         */
        private static ActionResult success(int createdCount, String detail) {
            return new ActionResult("success", createdCount, 0, detail);
        }

        /**
         * 构造跳过结果，skippedCount 固定计为一条命中的跳过动作。
         */
        private static ActionResult skipped(String detail) {
            return new ActionResult("skipped", 0, 1, detail);
        }

        /**
         * 构造失败结果，失败只写脱敏原因，不把配置原文或凭证写入日志。
         */
        private static ActionResult failed(String detail) {
            return new ActionResult("failed", 0, 0, detail);
        }
    }
}
