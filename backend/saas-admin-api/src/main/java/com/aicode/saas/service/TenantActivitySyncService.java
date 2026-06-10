package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerCommunication;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.module.crm.model.VisitResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 租户活动同步服务，负责把各 CRM 业务事实幂等写入统一活动主表和关联对象表。
 */
@Service
public class TenantActivitySyncService {
    private final ObjectProvider<CrmActivityMapper> activityMapperProvider;
    private final ObjectProvider<CrmActivityRelationMapper> relationMapperProvider;

    /**
     * 注入活动主表和关联表 Mapper，所有同步动作都以业务实体已有租户为准。
     */
    @Autowired
    public TenantActivitySyncService(ObjectProvider<CrmActivityMapper> activityMapperProvider,
                                     ObjectProvider<CrmActivityRelationMapper> relationMapperProvider) {
        this.activityMapperProvider = activityMapperProvider;
        this.relationMapperProvider = relationMapperProvider;
    }

    /**
     * 同步客户沟通记录，客户负责人优先作为活动负责人，缺失时回落为记录人。
     */
    public void syncCustomerCommunication(Customer customer, CustomerCommunication communication) {
        requireNotNull(customer, "客户不能为空");
        requireNotNull(communication, "客户沟通记录不能为空");
        Long sourceId = requiredId(communication.getId(), "客户沟通记录编号不能为空");
        Long tenantId = communication.getTenantId();
        Long customerId = communication.getCustomerId();
        Long ownerUserId = firstLong(customer.getOwnerUserId(), communication.getActorUserId());
        CrmActivity activity = new CrmActivity(null, tenantId, "communication",
                communication.getCommunicationType(),
                limitedText("客户沟通：" + firstText(communication.getCommunicationType(), "记录"), 128),
                limitedText(communication.getContent(), 1000), null,
                "customer", customerId, customerId, null, null,
                ownerUserId, communication.getActorUserId(), communication.getCommunicatedAt(), null,
                "completed", "normal", "customer_communication", sourceId,
                "customer_communication:" + sourceId, communication.getActorUserId(), communication.getActorUserId());
        upsertActivity(activity, relation("customer", customerId, "primary"));
    }

    /**
     * 同步线索跟进记录，负责人继承线索负责人，未分配线索回落为本次跟进人。
     */
    public void syncLeadFollowRecord(Lead lead, LeadFollowRecord record) {
        requireNotNull(lead, "线索不能为空");
        requireNotNull(record, "线索跟进记录不能为空");
        Long sourceId = requiredId(record.getId(), "线索跟进记录编号不能为空");
        Long tenantId = record.getTenantId();
        Long leadId = record.getLeadId();
        Long ownerUserId = firstLong(lead.getOwnerUserId(), record.getActorUserId());
        CrmActivity activity = new CrmActivity(null, tenantId, "lead_follow",
                "note".equals(record.getFollowType()) ? null : record.getFollowType(),
                limitedText("线索跟进：" + firstText(lead.getName(), String.valueOf(leadId)), 128),
                limitedText(record.getContent(), 1000), null,
                "lead", leadId, null, leadId, null,
                ownerUserId, record.getActorUserId(), record.getFollowedAt(), null,
                "completed", "normal", "lead_follow_record", sourceId,
                "lead_follow_record:" + sourceId, record.getActorUserId(), record.getActorUserId());
        upsertActivity(activity, relation("lead", leadId, "primary"));
    }

    /**
     * 同步跟进任务状态，任务创建、延期、完成、关闭和重开都会复用同一来源幂等键。
     */
    public void syncFollowTask(FollowTask task, Long actorUserId) {
        requireNotNull(task, "跟进任务不能为空");
        Long sourceId = requiredId(task.getId(), "跟进任务编号不能为空");
        String primaryObjectType = normalizedTaskObjectType(task.getSourceType());
        Long primaryObjectId = task.getSourceId() == null ? sourceId : task.getSourceId();
        CrmActivity activity = new CrmActivity(null, task.getTenantId(), "follow_task", null,
                limitedText(firstText(task.getTitle(), "跟进任务"), 128),
                limitedText(task.getContent(), 1000), null,
                primaryObjectType, primaryObjectId,
                "customer".equals(primaryObjectType) ? primaryObjectId : null,
                "lead".equals(primaryObjectType) ? primaryObjectId : null,
                "opportunity".equals(primaryObjectType) ? primaryObjectId : null,
                task.getOwnerUserId(), actorUserId, task.getCompletedAt(), task.getDueAt(),
                normalizeTaskStatus(task.getStatus()), "normal", "follow_task", sourceId,
                "follow_task:" + sourceId, firstLong(actorUserId, task.getOwnerUserId()), actorUserId);
        upsertActivity(activity, relationForTask(primaryObjectType, task.getSourceId()));
    }

    /**
     * 同步商机阶段历史，阶段变化会同时挂接商机和客户，方便两个对象时间线复用。
     */
    public void syncOpportunityStageHistory(Opportunity opportunity, OpportunityStageHistory history) {
        requireNotNull(opportunity, "商机不能为空");
        requireNotNull(history, "商机阶段历史不能为空");
        Long sourceId = requiredId(history.getId(), "商机阶段历史编号不能为空");
        Long opportunityId = history.getOpportunityId();
        Long customerId = history.getCustomerId();
        CrmActivity activity = new CrmActivity(null, history.getTenantId(), "opportunity_action", null,
                limitedText("商机阶段变化：" + firstText(history.getFromStage(), "-")
                        + " -> " + firstText(history.getToStage(), "-"), 128),
                limitedText("商机 " + opportunityId + " 阶段从 " + firstText(history.getFromStage(), "-")
                        + " 更新为 " + firstText(history.getToStage(), "-")
                        + closeReviewSummary(history), 1000),
                limitedText(history.getCloseNextStep(), 1000), "opportunity", opportunityId, customerId, null, opportunityId,
                opportunity.getOwnerUserId(), history.getActorUserId(), history.getChangedAt(), null,
                "completed", "normal", "opportunity_stage_history", sourceId,
                "opportunity_stage_history:" + sourceId, history.getActorUserId(), history.getActorUserId());
        upsertActivity(activity, relation("opportunity", opportunityId, "primary"),
                relation("customer", customerId, "customer"));
    }

    /**
     * 同步报价动作，报价创建、修订、审批和确认会同时挂接报价、商机和客户时间线。
     */
    public void syncQuoteActivity(Opportunity opportunity, Quote quote, String actionType,
                                  Long actorUserId, String detail) {
        requireNotNull(opportunity, "商机不能为空");
        requireNotNull(quote, "报价不能为空");
        Long quoteId = requiredId(quote.getId(), "报价编号不能为空");
        Long opportunityId = requiredId(quote.getOpportunityId(), "报价商机编号不能为空");
        Long customerId = requiredId(opportunity.getCustomerId(), "报价客户编号不能为空");
        String normalizedAction = firstText(actionType, quote.getQuoteStatus(), "updated");
        CrmActivity activity = new CrmActivity(null, quote.getTenantId(), "quote_action", null,
                limitedText("报价" + quoteActionText(normalizedAction) + "：" + firstText(quote.getQuoteName(), quote.getQuoteNo()), 128),
                limitedText(firstText(detail, "报价状态=" + firstText(quote.getQuoteStatus(), normalizedAction))
                        + "，版本=V" + (quote.getVersionNo() == null ? 1 : quote.getVersionNo()), 1000),
                null, "quote", quoteId, customerId, null, opportunityId,
                firstLong(opportunity.getOwnerUserId(), quote.getCreatedByUserId()),
                firstLong(actorUserId, quote.getCreatedByUserId()), LocalDateTime.now(), null,
                "completed", "normal", "quote", quoteId,
                "quote:" + quoteId + ":" + normalizedAction,
                firstLong(actorUserId, quote.getCreatedByUserId()), firstLong(actorUserId, quote.getCreatedByUserId()));
        upsertActivity(activity, relation("quote", quoteId, "primary"),
                relation("opportunity", opportunityId, "opportunity"),
                relation("customer", customerId, "customer"));
    }

    /**
     * 同步合同动作，合同生成、变更、续签、终止和作废会同时挂接合同、商机和客户时间线。
     */
    public void syncContractActivity(Contract contract, String actionType, Long actorUserId, String detail) {
        requireNotNull(contract, "合同不能为空");
        Long contractId = requiredId(contract.getId(), "合同编号不能为空");
        Long customerId = requiredId(contract.getCustomerId(), "合同客户编号不能为空");
        Long opportunityId = requiredId(contract.getOpportunityId(), "合同商机编号不能为空");
        String normalizedAction = firstText(actionType, contract.getContractStatus(), "updated");
        CrmActivity activity = new CrmActivity(null, contract.getTenantId(), "contract_action", null,
                limitedText("合同" + contractActionText(normalizedAction) + "：" + firstText(contract.getContractName(), contract.getContractNo()), 128),
                limitedText(firstText(detail, "合同状态=" + firstText(contract.getContractStatus(), normalizedAction))
                        + "，版本=V" + (contract.getVersionNo() == null ? 1 : contract.getVersionNo()), 1000),
                null, "contract", contractId, customerId, null, opportunityId,
                firstLong(contract.getOwnerUserId(), contract.getCreatedByUserId()),
                firstLong(actorUserId, contract.getCreatedByUserId()), LocalDateTime.now(), null,
                "completed", "normal", "contract", contractId,
                "contract:" + contractId + ":" + normalizedAction,
                firstLong(actorUserId, contract.getCreatedByUserId()), firstLong(actorUserId, contract.getCreatedByUserId()));
        upsertActivity(activity, relation("contract", contractId, "primary"),
                relation("opportunity", opportunityId, "opportunity"),
                relation("customer", customerId, "customer"));
    }

    /**
     * 生成商机关闭复盘摘要，只有输赢单或无效关闭历史才补充关闭原因和复盘说明。
     */
    private String closeReviewSummary(OpportunityStageHistory history) {
        String closeType = optionalText(history.getCloseType());
        if (closeType == null) {
            return "";
        }
        return "，关闭类型=" + closeTypeName(closeType)
                + "，原因=" + firstText(history.getCloseReason(), "未填写")
                + "，竞品=" + firstText(history.getCloseCompetitor(), "未填写")
                + "，复盘=" + firstText(history.getCloseReview(), "未填写");
    }

    /**
     * 返回关闭类型展示名，统一活动正文保持业务可读。
     */
    private String closeTypeName(String closeType) {
        if ("won".equals(closeType)) {
            return "赢单";
        }
        if ("lost".equals(closeType)) {
            return "输单";
        }
        if ("invalid".equals(closeType)) {
            return "无效关闭";
        }
        return closeType;
    }

    /**
     * 同步拜访计划，计划和已签到计划都保持待处理，直到拜访结果完成后再产生完成活动。
     */
    public void syncVisitPlan(VisitPlan plan) {
        requireNotNull(plan, "拜访计划不能为空");
        Long sourceId = requiredId(plan.getId(), "拜访计划编号不能为空");
        CrmActivity activity = new CrmActivity(null, plan.getTenantId(), "visit_plan", "offline",
                limitedText("拜访计划：" + firstText(plan.getPurpose(), plan.getVisitNo(), String.valueOf(sourceId)), 128),
                limitedText(plan.getPurpose(), 1000), null,
                "visit_plan", sourceId, plan.getCustomerId(), null, null,
                plan.getOwnerUserId(), plan.getCreatedByUserId(), null, plan.getPlannedAt(),
                normalizeVisitPlanStatus(plan.getVisitStatus()), "normal", "visit_plan", sourceId,
                "visit_plan:" + sourceId + ":plan", plan.getCreatedByUserId(), plan.getCreatedByUserId());
        upsertActivity(activity, relation("visit_plan", sourceId, "primary"),
                relation("customer", plan.getCustomerId(), "customer"));
    }

    /**
     * 同步拜访签到，签到是已发生事实，负责人继承对应拜访计划负责人。
     */
    public void syncVisitCheckin(VisitPlan plan, VisitCheckin checkin) {
        requireNotNull(plan, "拜访计划不能为空");
        requireNotNull(checkin, "拜访签到不能为空");
        Long sourceId = requiredId(checkin.getId(), "拜访签到编号不能为空");
        Long visitPlanId = checkin.getVisitPlanId();
        CrmActivity activity = new CrmActivity(null, checkin.getTenantId(), "visit_checkin", "offline",
                limitedText("拜访签到：" + firstText(checkin.getLocationText(), String.valueOf(visitPlanId)), 128),
                limitedText(firstText(checkin.getRemark(), checkin.getLocationText()), 1000), null,
                "visit_plan", visitPlanId, checkin.getCustomerId(), null, null,
                firstLong(plan.getOwnerUserId(), checkin.getActorUserId()), checkin.getActorUserId(),
                checkin.getCheckedInAt(), null, "completed", "normal",
                "visit_checkin", sourceId, "visit_checkin:" + sourceId,
                checkin.getActorUserId(), checkin.getActorUserId());
        upsertActivity(activity, relation("visit_plan", visitPlanId, "source"),
                relation("customer", checkin.getCustomerId(), "customer"));
    }

    /**
     * 同步拜访结果，结果活动会保留下次跟进时间和下一步动作。
     */
    public void syncVisitResult(VisitResult result) {
        requireNotNull(result, "拜访结果不能为空");
        Long sourceId = requiredId(result.getId(), "拜访结果编号不能为空");
        Long visitPlanId = result.getVisitPlanId();
        CrmActivity activity = new CrmActivity(null, result.getTenantId(), "visit_result", "offline",
                limitedText("拜访结果：" + firstText(result.getResultSummary(), String.valueOf(visitPlanId)), 128),
                limitedText(firstText(result.getCustomerFeedback(), result.getResultSummary()), 1000),
                limitedText(result.getNextAction(), 1000),
                "visit_plan", visitPlanId, result.getCustomerId(), null, null,
                result.getOwnerUserId(), result.getCreatedByUserId(), result.getCreatedAt(), result.getNextFollowAt(),
                "completed", "normal", "visit_result", sourceId,
                "visit_result:" + sourceId, result.getCreatedByUserId(), result.getCreatedByUserId());
        upsertActivity(activity, relation("visit_plan", visitPlanId, "source"),
                relation("customer", result.getCustomerId(), "customer"));
    }

    /**
     * 按来源幂等键插入或更新活动，并确保对象关联存在。
     */
    private void upsertActivity(CrmActivity activity, ActivityRelationDraft... relationDrafts) {
        validateActivity(activity);
        CrmActivity existing = existingActivity(activity.getTenantId(), activity.getSourceEventKey());
        Long activityId;
        if (existing == null || !activity.getTenantId().equals(existing.getTenantId())) {
            requireActivityMapper().insert(activity);
            activityId = activity.getId();
        } else {
            updateActivity(activity);
            activityId = existing.getId();
        }
        if (activityId == null) {
            throw new IllegalStateException("统一活动编号不能为空");
        }
        for (ActivityRelationDraft draft : safeRelations(relationDrafts)) {
            ensureRelation(activity.getTenantId(), activityId, draft);
        }
    }

    /**
     * 查询当前来源事件是否已有活动，来源事件键是业务同步幂等边界。
     */
    private CrmActivity existingActivity(Long tenantId, String sourceEventKey) {
        return requireActivityMapper().selectOne(new QueryWrapper<CrmActivity>()
                .eq("tenant_id", tenantId)
                .eq("source_event_key", sourceEventKey));
    }

    /**
     * 更新已存在活动的可变字段，避免状态流转时重复插入活动主表。
     */
    private void updateActivity(CrmActivity activity) {
        requireActivityMapper().update(null, new UpdateWrapper<CrmActivity>()
                .eq("tenant_id", activity.getTenantId())
                .eq("source_event_key", activity.getSourceEventKey())
                .set("activity_type", activity.getActivityType())
                .set("channel", activity.getChannel())
                .set("title", activity.getTitle())
                .set("content", activity.getContent())
                .set("next_action", activity.getNextAction())
                .set("primary_object_type", activity.getPrimaryObjectType())
                .set("primary_object_id", activity.getPrimaryObjectId())
                .set("customer_id", activity.getCustomerId())
                .set("lead_id", activity.getLeadId())
                .set("opportunity_id", activity.getOpportunityId())
                .set("owner_user_id", activity.getOwnerUserId())
                .set("actor_user_id", activity.getActorUserId())
                .set("occurred_at", activity.getOccurredAt())
                .set("due_at", activity.getDueAt())
                .set("activity_status", activity.getActivityStatus())
                .set("priority", activity.getPriority())
                .set("source_object_type", activity.getSourceObjectType())
                .set("source_object_id", activity.getSourceObjectId())
                .set("updated_by_user_id", activity.getUpdatedByUserId())
                .set("updated_at", LocalDateTime.now()));
    }

    /**
     * 确保活动和对象的关联只写一次，防止同步重试污染对象时间线。
     */
    private void ensureRelation(Long tenantId, Long activityId, ActivityRelationDraft draft) {
        if (draft == null || draft.objectType == null || draft.objectId == null) {
            return;
        }
        CrmActivityRelation existing = requireRelationMapper().selectOne(new QueryWrapper<CrmActivityRelation>()
                .eq("tenant_id", tenantId)
                .eq("activity_id", activityId)
                .eq("object_type", draft.objectType)
                .eq("object_id", draft.objectId)
                .eq("relation_role", draft.relationRole));
        if (existing != null && tenantId.equals(existing.getTenantId())
                && activityId.equals(existing.getActivityId())
                && draft.objectType.equals(existing.getObjectType())
                && draft.objectId.equals(existing.getObjectId())
                && draft.relationRole.equals(existing.getRelationRole())) {
            return;
        }
        requireRelationMapper().insert(new CrmActivityRelation(null, tenantId, activityId,
                draft.objectType, draft.objectId, draft.relationRole));
    }

    /**
     * 校验活动核心字段，避免写入缺少租户、负责人、主对象或幂等键的脏活动。
     */
    private void validateActivity(CrmActivity activity) {
        requireNotNull(activity, "活动不能为空");
        requiredId(activity.getTenantId(), "活动租户不能为空");
        requiredId(activity.getOwnerUserId(), "活动负责人不能为空");
        requiredId(activity.getPrimaryObjectId(), "活动主对象编号不能为空");
        if (optionalText(activity.getActivityType()) == null
                || optionalText(activity.getPrimaryObjectType()) == null
                || optionalText(activity.getActivityStatus()) == null
                || optionalText(activity.getSourceObjectType()) == null
                || optionalText(activity.getSourceEventKey()) == null) {
            throw new IllegalArgumentException("活动核心字段不能为空");
        }
    }

    /**
     * 根据跟进任务来源规范化活动主对象类型，未知或手动任务统一归为 manual。
     */
    private String normalizedTaskObjectType(String sourceType) {
        if ("customer".equals(sourceType) || "lead".equals(sourceType) || "opportunity".equals(sourceType)) {
            return sourceType;
        }
        return "manual";
    }

    /**
     * 将跟进任务状态映射为统一活动状态。
     */
    private String normalizeTaskStatus(String status) {
        if ("completed".equals(status) || "closed".equals(status) || "cancelled".equals(status)) {
            return status;
        }
        return "pending";
    }

    /**
     * 将拜访计划状态映射为统一活动状态，签到后仍保留待处理直到结果沉淀。
     */
    private String normalizeVisitPlanStatus(String status) {
        if ("cancelled".equals(status)) {
            return "cancelled";
        }
        if ("completed".equals(status)) {
            return "completed";
        }
        return "pending";
    }

    /**
     * 根据任务主对象生成关联草稿，手动任务不额外写对象关联。
     */
    private ActivityRelationDraft relationForTask(String primaryObjectType, Long sourceId) {
        if (sourceId == null || "manual".equals(primaryObjectType)) {
            return null;
        }
        return relation(primaryObjectType, sourceId, "primary");
    }

    private String quoteActionText(String actionType) {
        if ("created".equals(actionType)) {
            return "创建";
        }
        if ("revised".equals(actionType)) {
            return "修订";
        }
        if ("submitted".equals(actionType)) {
            return "提交";
        }
        if ("confirmed".equals(actionType)) {
            return "确认";
        }
        return "更新";
    }

    private String contractActionText(String actionType) {
        if ("created".equals(actionType) || "new".equals(actionType)) {
            return "生成";
        }
        if ("change".equals(actionType)) {
            return "变更";
        }
        if ("renewal".equals(actionType)) {
            return "续签";
        }
        if ("terminated".equals(actionType)) {
            return "终止";
        }
        if ("voided".equals(actionType)) {
            return "作废";
        }
        return "更新";
    }

    /**
     * 构造活动关联草稿，后续 upsert 时会补入活动 ID。
     */
    private ActivityRelationDraft relation(String objectType, Long objectId, String relationRole) {
        return new ActivityRelationDraft(objectType, objectId, relationRole == null ? "primary" : relationRole);
    }

    /**
     * 清理空关联草稿，避免手动任务等无对象场景写入空关联。
     */
    private List<ActivityRelationDraft> safeRelations(ActivityRelationDraft... relationDrafts) {
        List<ActivityRelationDraft> drafts = new ArrayList<>();
        if (relationDrafts == null) {
            return drafts;
        }
        for (ActivityRelationDraft draft : relationDrafts) {
            if (draft != null && draft.objectType != null && draft.objectId != null) {
                drafts.add(draft);
            }
        }
        return drafts;
    }

    /**
     * 获取活动 Mapper，同步服务必须真实写入统一活动表。
     */
    private CrmActivityMapper requireActivityMapper() {
        CrmActivityMapper mapper = activityMapperProvider == null ? null : activityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("统一活动组件不可用");
        }
        return mapper;
    }

    /**
     * 获取活动关联 Mapper，对象时间线依赖该表聚合活动。
     */
    private CrmActivityRelationMapper requireRelationMapper() {
        CrmActivityRelationMapper mapper = relationMapperProvider == null ? null : relationMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("活动关联组件不可用");
        }
        return mapper;
    }

    /**
     * 读取第一个非空 Long 值，用于负责人和操作者的安全回落。
     */
    private Long firstLong(Long first, Long fallback) {
        return first == null ? fallback : first;
    }

    /**
     * 读取第一个非空文本，便于标题和说明字段稳定生成。
     */
    private String firstText(Object... values) {
        if (values == null) {
            return "";
        }
        for (Object value : values) {
            String text = optionalText(value);
            if (text != null) {
                return text;
            }
        }
        return "";
    }

    /**
     * 读取可选文本，空白值统一视为未填写。
     */
    private String optionalText(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 限制活动标题或正文长度，避免同步读模型超过数据库字段长度。
     */
    private String limitedText(String value, int maxLength) {
        String text = optionalText(value);
        if (text == null) {
            return null;
        }
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    /**
     * 校验必填编号，活动同步不能使用空来源生成幂等键。
     */
    private Long requiredId(Long value, String message) {
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    /**
     * 校验必填对象，调用方必须传入已成功写入或已校验的业务实体。
     */
    private void requireNotNull(Object value, String message) {
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 活动关联草稿，先保存对象信息，等待主活动 upsert 后再补活动 ID。
     */
    private static class ActivityRelationDraft {
        private final String objectType;
        private final Long objectId;
        private final String relationRole;

        /**
         * 创建活动关联草稿，字段值来自业务同步映射结果。
         */
        private ActivityRelationDraft(String objectType, Long objectId, String relationRole) {
            this.objectType = objectType;
            this.objectId = objectId;
            this.relationRole = relationRole;
        }
    }
}
