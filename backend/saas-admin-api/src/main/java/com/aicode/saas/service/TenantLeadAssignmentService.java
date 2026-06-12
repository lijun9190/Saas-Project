package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索分配服务，负责当前租户线索负责人分配、自动分配和负责人变更历史查询。
 */
@Service
public class TenantLeadAssignmentService {
    private static final Logger LOGGER = LoggerFactory.getLogger(TenantLeadAssignmentService.class);
    private static final int DEFAULT_LEAD_CLAIM_LIMIT = 20;

    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private LeadAssignmentHistoryMapper leadAssignmentHistoryMapper;
    private LeadFollowRecordMapper leadFollowRecordMapper;
    private FollowTaskMapper followTaskMapper;
    private TenantNotificationService tenantNotificationService;
    private TenantAssignmentRuleService tenantAssignmentRuleService;

    /**
     * 注入线索分配所需 Mapper，所有负责人变更都必须在服务端租户边界内完成。
     */
    public TenantLeadAssignmentService(ObjectProvider<LeadMapper> leadMapperProvider,
                                       ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                       ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                       ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入线索负责人历史 Mapper，负责人变更必须结构化留痕。
     */
    @Autowired(required = false)
    public void setLeadAssignmentHistoryMapper(LeadAssignmentHistoryMapper leadAssignmentHistoryMapper) {
        this.leadAssignmentHistoryMapper = leadAssignmentHistoryMapper;
    }

    /**
     * 注入线索跟进记录 Mapper，用于分配结果补充最近跟进摘要。
     */
    @Autowired(required = false)
    public void setLeadFollowRecordMapper(LeadFollowRecordMapper leadFollowRecordMapper) {
        this.leadFollowRecordMapper = leadFollowRecordMapper;
    }

    /**
     * 注入跟进任务 Mapper，线索分配成功后为新负责人生成首次跟进任务。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入站内通知服务，用于线索分配后提醒新负责人。
     */
    @Autowired(required = false)
    public void setTenantNotificationService(TenantNotificationService tenantNotificationService) {
        this.tenantNotificationService = tenantNotificationService;
    }

    /**
     * 注入分配规则服务，自动分配和队列领取可基于区域、队列和容量候选人执行。
     */
    @Autowired(required = false)
    public void setTenantAssignmentRuleService(TenantAssignmentRuleService tenantAssignmentRuleService) {
        this.tenantAssignmentRuleService = tenantAssignmentRuleService;
    }

    /**
     * 分配当前租户线索负责人，负责人必须是当前企业内可用成员。
     */
    public Map<String, Object> assignTenantLead(Long tenantId, Long actorUserId, Long leadId, Map<String, Object> body) {
        Long ownerUserId = longValue(body.get("ownerUserId"), "负责人不能为空");
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
        ensureAssignableTenantMember(tenantId, ownerUserId);
        assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
        return leadRow(lead);
    }

    /**
     * 领取未分配线索，只有池中线索才能被当前成员接手并生成负责人历史。
     */
    public Map<String, Object> claimUnassignedTenantLead(Long tenantId, Long actorUserId, Long leadId) {
        LeadMapper leadMapper = requireLeadMapper();
        Lead lead = loadUnassignedTenantLeadForUpdate(leadMapper, tenantId, leadId);
        ensureAssignableTenantMember(tenantId, actorUserId);
        Map<String, Object> ruleResult = queueRuleResult(tenantId, lead);
        ensureQueueClaimLimitAvailable(leadMapper, tenantId, actorUserId, lead, ruleResult);
        ensureQueueMemberCandidateAvailable(actorUserId, lead, ruleResult);
        markQueueAssignedIfNeeded(lead, lead.getQueueId());
        assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, actorUserId);
        return leadRow(lead);
    }

    /**
     * 批量分配当前租户线索负责人，逐条按租户读取线索，避免前端伪造跨租户线索编号。
     */
    @Transactional
    public Map<String, Object> batchAssignTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Long ownerUserId = longValue(body.get("ownerUserId"), "负责人不能为空");
        List<Long> leadIds = leadIdsValue(body.get("leadIds"));
        ensureAssignableTenantMember(tenantId, ownerUserId);
        LeadMapper leadMapper = requireLeadMapper();
        for (Long leadId : leadIds) {
            Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
            assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.batch_assigned",
                "批量分配线索 " + leadIds.size() + " 条给成员 " + ownerUserId);
        return row(
                "tenantId", tenantId,
                "ownerUserId", ownerUserId,
                "assignedCount", leadIds.size(),
                "leadIds", leadIds
        );
    }

    /**
     * 自动分配当前租户线索，按可用成员已有线索数选择负载最低的负责人。
     */
    @Transactional
    public Map<String, Object> autoAssignTenantLeads(Long tenantId, Long actorUserId, Map<String, Object> body) {
        List<Long> leadIds = leadIdsValue(body.get("leadIds"));
        if (shouldUseAssignmentRule(body)) {
            return autoAssignTenantLeadsByRule(tenantId, actorUserId, body, leadIds);
        }
        List<Long> memberUserIds = assignableTenantMemberUserIds(tenantId);
        if (memberUserIds.isEmpty()) {
            throw new IllegalStateException("当前企业没有可分配成员");
        }
        LeadMapper leadMapper = requireLeadMapper();
        Map<Long, Long> ownerLoads = currentLeadOwnerLoads(leadMapper, tenantId, memberUserIds);
        List<Map<String, Object>> assignments = new ArrayList<>();
        for (Long leadId : leadIds) {
            Long ownerUserId = lowestLoadOwnerUserId(ownerLoads, memberUserIds);
            Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
            assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
            ownerLoads.put(ownerUserId, ownerLoads.get(ownerUserId) + 1L);
            assignments.add(row("leadId", leadId, "ownerUserId", ownerUserId));
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.auto_assigned",
                "自动分配线索 " + leadIds.size() + " 条");
        return row(
                "tenantId", tenantId,
                "assignedCount", assignments.size(),
                "assignments", assignments
        );
    }

    /**
     * 只有请求显式携带区域或队列条件时启用规则候选，普通自动分配继续按成员负载执行。
     */
    private boolean shouldUseAssignmentRule(Map<String, Object> body) {
        if (tenantAssignmentRuleService == null || body == null) {
            return false;
        }
        Object regionCode = body.get("regionCode");
        return optionalLongValue(body.get("queueId")) != null
                || (regionCode != null && !String.valueOf(regionCode).trim().isEmpty());
    }

    /**
     * 按区域队列候选服务执行自动分配，候选为空时拒绝写入，避免静默落回错误负责人。
     */
    private Map<String, Object> autoAssignTenantLeadsByRule(Long tenantId, Long actorUserId,
                                                            Map<String, Object> body, List<Long> leadIds) {
        LeadMapper leadMapper = requireLeadMapper();
        List<Map<String, Object>> assignments = new ArrayList<>();
        for (Long leadId : leadIds) {
            Lead lead = loadTenantLeadForUpdate(leadMapper, tenantId, leadId);
            Map<String, Object> candidate = firstRuleCandidate(tenantId, body, lead);
            Long ownerUserId = longValue(candidate.get("memberUserId"), "候选负责人无效");
            Long queueId = optionalLongValue(candidate.get("queueId"));
            ensureAssignableTenantMember(tenantId, ownerUserId);
            markQueueAssignedIfNeeded(lead, queueId == null ? lead.getQueueId() : queueId);
            assignTenantLeadOwner(leadMapper, tenantId, actorUserId, lead, ownerUserId);
            assignments.add(row(
                    "leadId", leadId,
                    "ownerUserId", ownerUserId,
                    "queueId", lead.getQueueId(),
                    "queueName", candidate.get("queueName")
            ));
        }
        writeTenantAuditLog(tenantId, actorUserId, "lead.auto_assigned",
                "按规则自动分配线索 " + leadIds.size() + " 条");
        return row(
                "tenantId", tenantId,
                "assignedCount", assignments.size(),
                "queueStatus", "assigned",
                "assignments", assignments
        );
    }

    /**
     * 查询当前租户内指定线索的负责人变更历史，普通成员只能查看本人可读线索。
     */
    public List<Map<String, Object>> tenantLeadAssignmentHistory(Long tenantId, Long leadId,
                                                                 Long currentUserId, String roleCode) {
        loadTenantLeadForRead(requireLeadMapper(), tenantId, leadId, currentUserId, roleCode);
        List<LeadAssignmentHistory> histories = requireLeadAssignmentHistoryMapper().selectList(tenantScope(tenantId)
                .leadAssignmentHistoryQuery(leadId)
                .orderByDesc("assigned_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LeadAssignmentHistory history : histories) {
            rows.add(leadAssignmentHistoryRow(history));
        }
        return rows;
    }

    /**
     * 更新线索负责人并写入独立历史，批量和单条分配复用同一逻辑保证审计口径一致。
     */
    private void assignTenantLeadOwner(LeadMapper leadMapper, Long tenantId, Long actorUserId,
                                       Lead lead, Long ownerUserId) {
        Long fromOwnerUserId = lead.getOwnerUserId();
        lead.assignOwner(ownerUserId);
        updateTenantLeadWithinTenant(leadMapper, tenantId, lead);
        requireLeadAssignmentHistoryMapper().insert(new LeadAssignmentHistory(null, tenantId, lead.getId(),
                fromOwnerUserId, ownerUserId, actorUserId));
        writeTenantAuditLog(tenantId, actorUserId, "lead.assigned",
                "线索 " + lead.getId() + " 分配给成员 " + ownerUserId);
        createAssignedLeadFirstFollowTask(tenantId, actorUserId, lead, ownerUserId);
        notifyLeadAssigned(tenantId, actorUserId, lead, ownerUserId);
    }

    /**
     * 线索分配后通知新负责人，操作者本人接手时跳过，避免无意义自通知。
     */
    private void notifyLeadAssigned(Long tenantId, Long actorUserId, Lead lead, Long ownerUserId) {
        if (tenantNotificationService == null || ownerUserId == null || ownerUserId.equals(actorUserId)) {
            return;
        }
        try {
            tenantNotificationService.createTenantNotification(tenantId, ownerUserId, row(
                    "notificationType", "lead_assigned",
                    "title", "新线索分配",
                    "content", "线索已分配给你：" + lead.getName(),
                    "sourceType", "lead",
                    "sourceId", lead.getId()
            ));
        } catch (RuntimeException exception) {
            // 分配通知是旁路提醒，不能影响负责人变更、历史和首次跟进任务这些主流程写入。
            LOGGER.warn("线索分配通知写入失败，已保留主流程结果: tenantId={}, leadId={}, ownerUserId={}, errorType={}",
                    tenantId, lead == null ? null : lead.getId(), ownerUserId,
                    exception.getClass().getSimpleName());
        }
    }

    /**
     * 线索分配成功后生成首次跟进任务，确保新负责人接手后能在待办中看到下一步行动。
     */
    private void createAssignedLeadFirstFollowTask(Long tenantId, Long actorUserId, Lead lead, Long ownerUserId) {
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, tenantId, ownerUserId,
                "lead", lead.getId(), "跟进线索：" + lead.getName(),
                "线索分配后自动生成首次跟进任务", LocalDateTime.now().plusDays(1));
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.created",
                "线索 " + lead.getId() + " 分配后自动生成首次跟进任务，负责人=" + ownerUserId);
    }

    /**
     * 从分配规则服务读取首个可用候选，候选为空时带上首条排除原因方便页面解释。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> firstRuleCandidate(Long tenantId, Map<String, Object> body, Lead lead) {
        Map<String, Object> request = assignmentRuleRequest(body, lead);
        Map<String, Object> result = tenantAssignmentRuleService.calculateTenantAssignmentCandidates(tenantId, request);
        List<Map<String, Object>> candidates = listRows(result.get("candidates"));
        if (!candidates.isEmpty()) {
            return candidates.get(0);
        }
        List<Map<String, Object>> excluded = listRows(result.get("excludedCandidates"));
        String reason = excluded.isEmpty() ? "无可用候选" : String.valueOf(excluded.get(0).get("excludeReason"));
        throw new IllegalStateException("当前队列没有可用分配候选：" + reason);
    }

    /**
     * 构造候选计算请求，租户编号不接受前端传入，队列编号优先使用请求体，其次使用线索当前队列。
     */
    private Map<String, Object> assignmentRuleRequest(Map<String, Object> body, Lead lead) {
        Long queueId = optionalLongValue(body == null ? null : body.get("queueId"));
        if (queueId == null) {
            queueId = lead.getQueueId();
        }
        return row(
                "objectScope", "lead",
                "queueId", queueId,
                "source", lead.getSource(),
                "leadStatus", lead.getStatus()
        );
    }

    /**
     * 校验队列领取上限，只有进入队列的线索走上限保护，旧未入队领取保持兼容。
     */
    private void ensureQueueClaimLimitAvailable(LeadMapper leadMapper, Long tenantId, Long actorUserId, Lead lead,
                                                Map<String, Object> ruleResult) {
        if (ruleResult == null || lead.getQueueId() == null) {
            return;
        }
        int claimLimit = claimLimitForActor(ruleResult, actorUserId);
        Long ownedCount = leadMapper.selectCount(tenantScope(tenantId).leadQuery()
                .eq("owner_user_id", actorUserId)
                .eq("queue_id", lead.getQueueId()));
        long count = ownedCount == null ? 0L : ownedCount;
        if (count >= claimLimit) {
            throw new IllegalStateException("当前成员已达到线索领取上限");
        }
    }

    /**
     * 校验手动领取人必须仍是队列可用候选，容量满或成员停用时禁止绕过规则领取。
     */
    private void ensureQueueMemberCandidateAvailable(Long actorUserId, Lead lead, Map<String, Object> ruleResult) {
        if (ruleResult == null || lead.getQueueId() == null) {
            return;
        }
        for (Map<String, Object> candidate : listRows(ruleResult.get("candidates"))) {
            if (actorUserId.equals(optionalLongValue(candidate.get("memberUserId")))) {
                return;
            }
        }
        String reason = "无可用候选";
        for (Map<String, Object> excluded : listRows(ruleResult.get("excludedCandidates"))) {
            if (actorUserId.equals(optionalLongValue(excluded.get("memberUserId")))) {
                reason = String.valueOf(excluded.get("excludeReason"));
                break;
            }
        }
        throw new IllegalStateException("当前成员在队列中不可领取：" + reason);
    }

    /**
     * 读取当前线索队列的候选快照，未配置规则服务或未入队时返回空，保持旧领取流程兼容。
     */
    private Map<String, Object> queueRuleResult(Long tenantId, Lead lead) {
        if (tenantAssignmentRuleService == null || lead.getQueueId() == null) {
            return null;
        }
        return tenantAssignmentRuleService.calculateTenantAssignmentCandidates(tenantId, assignmentRuleRequest(null, lead));
    }

    /**
     * 读取当前领取人的队列领取上限，候选结果缺失时回退到安全默认值。
     */
    private int claimLimitForActor(Map<String, Object> ruleResult, Long actorUserId) {
        for (Map<String, Object> candidate : listRows(ruleResult.get("candidates"))) {
            if (actorUserId.equals(optionalLongValue(candidate.get("memberUserId")))) {
                return intValue(candidate.get("claimLimit"), DEFAULT_LEAD_CLAIM_LIMIT);
            }
        }
        for (Map<String, Object> excluded : listRows(ruleResult.get("excludedCandidates"))) {
            if (actorUserId.equals(optionalLongValue(excluded.get("memberUserId")))) {
                return intValue(excluded.get("claimLimit"), DEFAULT_LEAD_CLAIM_LIMIT);
            }
        }
        return DEFAULT_LEAD_CLAIM_LIMIT;
    }

    /**
     * 标记队列线索已分配，未入队线索不强制写队列状态，避免影响旧数据。
     */
    private void markQueueAssignedIfNeeded(Lead lead, Long queueId) {
        if (queueId != null) {
            lead.markQueueAssigned(queueId);
        }
    }

    /**
     * 读取候选服务返回的列表结构，非列表按空集合处理，避免异常响应误触发写入。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listRows(Object value) {
        if (!(value instanceof List)) {
            return new ArrayList<>();
        }
        return (List<Map<String, Object>>) value;
    }

    /**
     * 查询当前租户可参与自动分配的 active 成员，账号不可用的成员不会进入候选池。
     */
    private List<Long> assignableTenantMemberUserIds(Long tenantId) {
        List<TenantMember> members = requireTenantMemberMapper().selectList(tenantScope(tenantId)
                .tenantMemberQuery()
                .eq("status", "active")
                .orderByAsc("user_id"));
        List<Long> userIds = new ArrayList<>();
        for (TenantMember member : members) {
            UserAccount account = loadUserAccount(member.getUserId());
            if (account != null && "active".equals(account.getStatus())) {
                userIds.add(member.getUserId());
            }
        }
        return userIds;
    }

    /**
     * 统计候选成员当前负责线索数，作为自动分配的负载基线。
     */
    private Map<Long, Long> currentLeadOwnerLoads(LeadMapper leadMapper, Long tenantId, List<Long> memberUserIds) {
        Map<Long, Long> loads = new LinkedHashMap<>();
        for (Long userId : memberUserIds) {
            Long count = leadMapper.selectCount(tenantLeadQuery(tenantId, userId));
            loads.put(userId, count == null ? 0L : count);
        }
        return loads;
    }

    /**
     * 从候选成员中选择当前负载最低的负责人，负载相同时按成员列表顺序稳定选择。
     */
    private Long lowestLoadOwnerUserId(Map<Long, Long> ownerLoads, List<Long> memberUserIds) {
        Long selectedUserId = memberUserIds.get(0);
        Long selectedLoad = ownerLoads.get(selectedUserId);
        for (Long userId : memberUserIds) {
            Long load = ownerLoads.get(userId);
            if (load < selectedLoad) {
                selectedUserId = userId;
                selectedLoad = load;
            }
        }
        return selectedUserId;
    }

    /**
     * 校验线索负责人必须是当前租户内 active 成员，避免把业务数据分配给停用或外部账号。
     */
    private void ensureAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMemberMapper tenantMemberMapper = requireTenantMemberMapper();
        TenantMember member = tenantMemberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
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
     * 按最小 CRM 数据权限读取线索，普通成员必须同时命中本人负责人条件。
     */
    private Lead loadTenantLeadForRead(LeadMapper leadMapper, Long tenantId, Long leadId,
                                       Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery().eq("id", leadId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Lead lead = leadMapper.selectOne(query);
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(lead.getOwnerUserId(), currentUserId, roleCode);
        return lead;
    }

    /**
     * 按当前租户和线索编号读取线索，确保租户后台不能修改其他企业销售数据。
     */
    private Lead loadTenantLeadForUpdate(LeadMapper leadMapper, Long tenantId, Long leadId) {
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery()
                .eq("id", leadId));
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        return lead;
    }

    /**
     * 按未分配池语义读取线索，已分配线索不能通过领取入口重复抢占。
     */
    private Lead loadUnassignedTenantLeadForUpdate(LeadMapper leadMapper, Long tenantId, Long leadId) {
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery()
                .eq("id", leadId)
                .isNull("owner_user_id"));
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在、已分配或不属于当前企业");
        }
        return lead;
    }

    /**
     * 按当前租户和线索编号执行线索更新，避免前置读取之后又退化为只按主键写入。
     */
    private void updateTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Lead lead) {
        leadMapper.update(lead, tenantScope(tenantId).leadQuery().eq("id", lead.getId()));
    }

    /**
     * 将线索实体转换为租户 CRM 列表字段，保留负责人编号用于后续权限和分配展示。
     */
    private Map<String, Object> leadRow(Lead lead) {
        Map<String, Object> data = row(
                "id", lead.getId(),
                "tenantId", lead.getTenantId(),
                "name", lead.getName(),
                "company", lead.getCompany(),
                "source", lead.getSource(),
                "phone", lead.getPhone(),
                "email", lead.getEmail(),
                "remark", lead.getRemark(),
                "ownerUserId", lead.getOwnerUserId(),
                "queueId", lead.getQueueId(),
                "queueStatus", lead.getQueueStatus(),
                "assignmentReviewStatus", lead.getAssignmentReviewStatus(),
                "assignmentReviewedByUserId", lead.getAssignmentReviewedByUserId(),
                "assignmentReviewedAt", lead.getAssignmentReviewedAt(),
                "assignmentReviewRemark", lead.getAssignmentReviewRemark(),
                "status", lead.getStatus(),
                "convertedCustomerId", lead.getConvertedCustomerId(),
                "createdAt", lead.getCreatedAt(),
                "unassigned", lead.getOwnerUserId() == null
        );
        data.putAll(leadFollowSummary(lead));
        return data;
    }

    /**
     * 汇总线索最近跟进情况，供销售按未跟进天数判断优先级。
     */
    private Map<String, Object> leadFollowSummary(Lead lead) {
        LocalDateTime lastFollowAt = null;
        if (leadFollowRecordMapper != null && lead.getId() != null) {
            List<LeadFollowRecord> records = leadFollowRecordMapper.selectList(tenantScope(lead.getTenantId())
                    .leadFollowRecordQuery(lead.getId())
                    .orderByDesc("followed_at"));
            if (records != null && !records.isEmpty()) {
                lastFollowAt = records.get(0).getFollowedAt();
            }
        }
        LocalDateTime baseline = lastFollowAt == null ? lead.getCreatedAt() : lastFollowAt;
        Long unfollowedDays = baseline == null ? null : ChronoUnit.DAYS.between(baseline.toLocalDate(), LocalDate.now());
        boolean overdue = unfollowedDays != null && unfollowedDays >= 3 && !"converted".equals(lead.getStatus());
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", unfollowedDays,
                "overdue", overdue
        );
    }

    /**
     * 将线索负责人变更历史转换为前端展示字段，并补充负责人和操作人姓名。
     */
    private Map<String, Object> leadAssignmentHistoryRow(LeadAssignmentHistory history) {
        return row(
                "id", history.getId(),
                "tenantId", history.getTenantId(),
                "leadId", history.getLeadId(),
                "fromOwnerUserId", history.getFromOwnerUserId(),
                "fromOwnerName", nullableActorName(history.getFromOwnerUserId()),
                "toOwnerUserId", history.getToOwnerUserId(),
                "toOwnerName", nullableActorName(history.getToOwnerUserId()),
                "actorUserId", history.getActorUserId(),
                "actorName", nullableActorName(history.getActorUserId()),
                "assignedAt", history.getAssignedAt()
        );
    }

    /**
     * 读取批量线索编号，去除重复编号并限制单次处理量，避免一次请求锁定过多销售数据。
     */
    private List<Long> leadIdsValue(Object value) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("请选择要分配的线索");
        }
        List<?> rawIds = (List<?>) value;
        if (rawIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要分配的线索");
        }
        List<Long> leadIds = new ArrayList<>();
        for (Object rawId : rawIds) {
            Long leadId = longValue(rawId, "线索编号格式无效");
            if (!leadIds.contains(leadId)) {
                leadIds.add(leadId);
            }
        }
        if (leadIds.size() > 100) {
            throw new IllegalArgumentException("单次最多分配 100 条线索");
        }
        return leadIds;
    }

    /**
     * 读取必填数字参数，供负责人分配等需要服务端可信编号的业务动作使用。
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
     * 读取可选数字参数，队列编号等为空时由调用方按未配置处理。
     */
    private Long optionalLongValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("数字参数格式无效");
        }
    }

    /**
     * 读取整数参数，队列领取上限缺失或格式异常时回退到安全默认值。
     */
    private int intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 构造线索查询条件，负责人筛选只接受后端解析后的成员编号并继续服从当前租户边界。
     */
    private QueryWrapper<Lead> tenantLeadQuery(Long tenantId, Long ownerUserId) {
        QueryWrapper<Lead> query = tenantScope(tenantId).leadQuery();
        if (ownerUserId != null) {
            query.eq("owner_user_id", ownerUserId);
        }
        return query;
    }

    /**
     * 获取线索 Mapper，分配入口必须真实读取和更新线索表。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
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
     * 获取线索负责人历史 Mapper，负责人变更必须独立留痕。
     */
    private LeadAssignmentHistoryMapper requireLeadAssignmentHistoryMapper() {
        if (leadAssignmentHistoryMapper == null) {
            throw new IllegalStateException("线索负责人历史组件不可用");
        }
        return leadAssignmentHistoryMapper;
    }

    /**
     * 获取跟进任务 Mapper，线索分配后必须真实创建首次跟进任务。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        if (followTaskMapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return followTaskMapper;
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名和状态等非敏感展示字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }

    /**
     * 查询可为空的操作者姓名，历史负责人为空时不展示“用户-null”这类占位文本。
     */
    private String nullableActorName(Long userId) {
        return userId == null ? null : actorName(userId);
    }

    /**
     * 查询操作者姓名，避免页面展示密码摘要或其他敏感账号字段。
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
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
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
