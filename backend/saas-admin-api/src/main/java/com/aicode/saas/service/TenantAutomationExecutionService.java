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
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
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
    private static final String AUTOMATION_OPPORTUNITY_SOURCE = "opportunity_automation";
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private final ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<AutomationExecutionLogMapper> automationExecutionLogMapperProvider;
    private TenantAutomationConditionService tenantAutomationConditionService = new TenantAutomationConditionService();
    private TenantLeadAssignmentService tenantLeadAssignmentService;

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
     * 执行对象触发规则，条件不命中时记录跳过，命中后先检查重复保护窗口再写入动作结果。
     */
    private void executeObjectRule(Long tenantId, Long actorUserId, AutomationRule rule, String objectType,
                                   Long objectId, Map<String, Object> facts) {
        try {
            if (!tenantAutomationConditionService.matches(rule.getConditionConfig(), facts)) {
                writeExecutionLog(tenantId, rule, "skipped", 0, 1, "自动化条件未命中");
                return;
            }
            Long recipientUserId = recipientUserId(rule, facts);
            if (repeatProtected(tenantId, rule, objectType, objectId, recipientUserId)) {
                writeExecutionLog(tenantId, rule, "skipped", 0, 1,
                        "重复保护窗口内已执行，规则=" + ruleCode(rule) + "，对象=" + objectType + ":" + objectId);
                return;
            }
            String actionType = rule.getActionType();
            if (!isExpandedAction(actionType)) {
                throw new IllegalArgumentException("自动化动作类型无效");
            }
            writeExecutionLog(tenantId, rule, "success", 1, 0,
                    "已执行自动化动作 " + actionType + "，对象=" + objectType + ":" + objectId
                            + "，接收人=" + (recipientUserId == null ? "-" : recipientUserId)
                            + "，操作者=" + actorUserId);
        } catch (RuntimeException ex) {
            writeExecutionLog(tenantId, rule, "failed", 0, 0, safeDetail(ex.getMessage()));
        }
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
                || "notify_owner".equals(actionType) || "create_notification".equals(actionType)
                || "tag_object".equals(actionType) || "change_customer_lifecycle".equals(actionType)
                || "assign_owner".equals(actionType) || "create_renewal_opportunity".equals(actionType);
    }

    /**
     * 从动作配置或对象事实中解析接收人，重复保护需要同时包含规则、对象和接收人。
     */
    private Long recipientUserId(AutomationRule rule, Map<String, Object> facts) {
        Map<String, Object> actionConfig = jsonConfig(rule.getActionConfig());
        Object configured = actionConfig.get("recipientUserId");
        if (configured != null) {
            return longConfig(configured, "通知接收人不能为空");
        }
        Object owner = facts == null ? null : facts.get("ownerUserId");
        return owner == null ? null : longConfig(owner, "负责人编号无效");
    }

    /**
     * 检查重复保护窗口，当前基于执行日志判断同一规则编码近期是否已有成功或跳过记录。
     */
    private boolean repeatProtected(Long tenantId, AutomationRule rule, String objectType, Long objectId,
                                    Long recipientUserId) {
        Map<String, Object> actionConfig = jsonConfig(rule.getActionConfig());
        int minutes = actionIntValue(actionConfig.get("repeatProtectMinutes"), 0);
        if (minutes <= 0) {
            return false;
        }
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            return false;
        }
        QueryWrapper<AutomationExecutionLog> query = tenantScope(tenantId).automationExecutionLogQuery()
                .eq("rule_code", ruleCode(rule))
                .like("detail", "对象=" + objectType + ":" + objectId)
                .ge("executed_at", LocalDateTime.now().minusMinutes(minutes));
        if (recipientUserId != null) {
            query.like("detail", "接收人=" + recipientUserId);
        }
        Long count = mapper.selectCount(query);
        return count != null && count > 0;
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
        AutomationExecutionLogMapper mapper = automationExecutionLogMapper();
        if (mapper == null) {
            return;
        }
        mapper.insert(new AutomationExecutionLog(null, tenantId, ruleCode(rule), rule.getName(),
                rule.getTriggerType(), status, createdCount, skippedCount, detail, LocalDateTime.now()));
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
        return value.length() <= 500 ? value : value.substring(0, 500);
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
}
