package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户商机批量操作服务，负责批量分配、改阶段和关闭无效商机的权限校验与审计。
 */
@Service
public class TenantOpportunityBulkOperationService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<OpportunityStageHistoryMapper> historyMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;
    private CrmDataScopeResolver crmDataScopeResolver;

    /**
     * 注入批量操作依赖，批量写入必须逐条按租户和数据范围校验。
     */
    public TenantOpportunityBulkOperationService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                                 ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                                 ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                 ObjectProvider<OpportunityStageHistoryMapper> historyMapperProvider) {
        this(opportunityMapperProvider, tenantMemberMapperProvider, userAccountMapperProvider, auditLogMapperProvider,
                historyMapperProvider, null);
    }

    /**
     * 注入批量操作和销售流程依赖，批量阶段推进必须复用单条推进的阶段准入规则。
     */
    @Autowired
    public TenantOpportunityBulkOperationService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                                 ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                                 ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                 ObjectProvider<OpportunityStageHistoryMapper> historyMapperProvider,
                                                 ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 注入 CRM 数据范围解析器，批量写入必须与看板和预测使用同一服务端负责人范围。
     */
    @Autowired(required = false)
    public void setCrmDataScopeResolver(CrmDataScopeResolver crmDataScopeResolver) {
        this.crmDataScopeResolver = crmDataScopeResolver;
    }

    /**
     * 批量分配商机负责人，目标负责人必须是当前租户 active 成员。
     */
    public Map<String, Object> bulkAssign(Long tenantId, Long actorUserId, String roleCode,
                                          List<Long> opportunityIds, Long ownerUserId) {
        ensureAssignableTenantMember(tenantId, ownerUserId);
        List<Map<String, Object>> failures = new ArrayList<>();
        int success = 0;
        for (Opportunity opportunity : loadOpportunities(tenantId, opportunityIds)) {
            if (!canOperate(tenantId, opportunity, actorUserId, roleCode)) {
                failures.add(failure(opportunity.getId(), "无权操作该商机"));
                continue;
            }
            opportunity.assignOwner(ownerUserId);
            updateOpportunity(tenantId, opportunity);
            success++;
        }
        writeAudit(tenantId, actorUserId, "opportunity.bulk_assigned",
                "批量分配商机，数量=" + success + "，目标负责人=" + ownerUserId);
        return result(success, failures);
    }

    /**
     * 批量调整商机阶段，成功变更的商机会写入阶段历史。
     */
    public Map<String, Object> bulkChangeStage(Long tenantId, Long actorUserId, String roleCode,
                                               List<Long> opportunityIds, String stage) {
        return bulkChangeStage(tenantId, actorUserId, roleCode, opportunityIds, row("stage", stage));
    }

    /**
     * 批量调整商机阶段，按每条商机自己的销售管道解析目标阶段并校验阶段准入字段。
     */
    public Map<String, Object> bulkChangeStage(Long tenantId, Long actorUserId, String roleCode,
                                               List<Long> opportunityIds, Map<String, Object> body) {
        return bulkChangeStage(tenantId, actorUserId, roleCode, opportunityIds, body, null);
    }

    /**
     * 批量调整商机阶段，forcedCloseType 仅由受控服务端入口传入，用于区分无效关闭。
     */
    private Map<String, Object> bulkChangeStage(Long tenantId, Long actorUserId, String roleCode,
                                                List<Long> opportunityIds, Map<String, Object> body,
                                                String forcedCloseType) {
        Map<String, Object> normalizedBody = body == null ? new LinkedHashMap<String, Object>() : body;
        List<Map<String, Object>> failures = new ArrayList<>();
        int success = 0;
        for (Opportunity opportunity : loadOpportunities(tenantId, opportunityIds)) {
            if (!canOperate(tenantId, opportunity, actorUserId, roleCode)) {
                failures.add(failure(opportunity.getId(), "无权操作该商机"));
                continue;
            }
            try {
                TenantSalesProcessService.SalesStageDefinition stageDefinition = normalizeOpportunityStage(
                        tenantId, opportunity.getPipelineCode(), normalizedBody.get("stage"));
                String nextStage = stageDefinition.getStageCode();
                String status = stageStatus(stageDefinition);
                String lossReason = normalizeOpportunityLossReason(firstPresentNonBlank(normalizedBody,
                        "lossReason", "reason", "closeReason"));
                String lostCompetitor = normalizeLostReviewField(firstPresentNonBlank(normalizedBody,
                        "lostCompetitor", "closeCompetitor"),
                        "竞争对手不能超过 128 个字符", 128);
                String lostReview = normalizeLostReviewField(firstPresentNonBlank(normalizedBody,
                        "lostReview", "closeReview"),
                        "输单复盘说明不能超过 500 个字符", 500);
                String lostNextStep = normalizeLostReviewField(firstPresentNonBlank(normalizedBody,
                        "lostNextStep", "closeNextStep"),
                        "下一步建议不能超过 500 个字符", 500);
                CloseReviewDraft closeReview = closeReviewDraft(status, forcedCloseType, normalizedBody,
                        lossReason, lostCompetitor, lostReview, lostNextStep);
                LocalDate expectedCloseDate = normalizedBody.containsKey("expectedCloseDate")
                        ? optionalLocalDate(normalizedBody.get("expectedCloseDate"), "预计成交日期格式必须是 yyyy-MM-dd")
                        : opportunity.getExpectedCloseDate();
                LocalDateTime nextFollowAt = normalizedBody.containsKey("nextFollowAt")
                        ? optionalLocalDateTime(normalizedBody.get("nextFollowAt"), "下次跟进时间格式无效")
                        : opportunity.getNextFollowAt();
                validateStageRequiredFields(stageDefinition, lossReason, expectedCloseDate, nextFollowAt);
                validateLostReviewFields(status, lostCompetitor, lostReview, lostNextStep);
                validateCloseReviewFields(closeReview);
                String previousStage = opportunity.getStage();
                opportunity.changeStage(nextStage, status, lossReason, lostCompetitor, lostReview, lostNextStep,
                        closeReview.closeType, closeReview.closeReason, closeReview.closeCompetitor,
                        closeReview.closeReview, closeReview.closeNextStep);
                opportunity.changeStageWithFields(nextStage, status, lossReason, expectedCloseDate, nextFollowAt);
                updateOpportunity(tenantId, opportunity);
                recordHistory(tenantId, actorUserId, opportunity, previousStage, nextStage);
                success++;
            } catch (IllegalArgumentException ex) {
                failures.add(failure(opportunity.getId(), ex.getMessage()));
            }
        }
        writeAudit(tenantId, actorUserId, "opportunity.bulk_stage_changed",
                "批量更新商机阶段，数量=" + success + "，阶段=" + optionalString(normalizedBody.get("stage")));
        return result(success, failures);
    }

    /**
     * 批量关闭无效商机，当前以输单状态承接无效关闭口径。
     */
    public Map<String, Object> bulkCloseInvalid(Long tenantId, Long actorUserId, String roleCode,
                                                List<Long> opportunityIds, String lossReason) {
        return bulkCloseInvalid(tenantId, actorUserId, roleCode, opportunityIds, row("lossReason", lossReason));
    }

    /**
     * 批量关闭无效商机，关闭口径固定落到输单状态并继续执行输单复盘字段校验。
     */
    public Map<String, Object> bulkCloseInvalid(Long tenantId, Long actorUserId, String roleCode,
                                                List<Long> opportunityIds, Map<String, Object> body) {
        Map<String, Object> normalizedBody = new LinkedHashMap<>();
        if (body != null) {
            normalizedBody.putAll(body);
        }
        normalizedBody.put("stage", "lost");
        normalizedBody.put("closeType", "invalid");
        if (optionalString(normalizedBody.get("lossReason")) == null
                && optionalString(normalizedBody.get("closeReason")) != null) {
            normalizedBody.put("lossReason", normalizedBody.get("closeReason"));
        }
        if (optionalString(normalizedBody.get("lossReason")) == null) {
            normalizedBody.put("lossReason", "无效商机");
        }
        return bulkChangeStage(tenantId, actorUserId, roleCode, opportunityIds, normalizedBody, "invalid");
    }

    /**
     * 读取待处理商机，查询条件始终绑定租户和传入编号集合。
     */
    private List<Opportunity> loadOpportunities(Long tenantId, List<Long> opportunityIds) {
        if (opportunityIds == null || opportunityIds.isEmpty()) {
            throw new IllegalArgumentException("商机不能为空");
        }
        return requireOpportunityMapper().selectList(tenantScope(tenantId).opportunityQuery()
                .in("id", opportunityIds));
    }

    /**
     * 校验单条商机仍属于当前租户且在当前角色数据范围内，防止异常查询结果被批量写入。
     */
    private boolean canOperate(Long tenantId, Opportunity opportunity, Long actorUserId, String roleCode) {
        if (opportunity == null || opportunity.getTenantId() == null || !tenantId.equals(opportunity.getTenantId())) {
            return false;
        }
        List<Long> ownerUserIds = effectiveCrmOwnerScopes(tenantId, actorUserId, roleCode, null);
        return ownerUserIds == null || ownerUserIds.contains(opportunity.getOwnerUserId());
    }

    /**
     * 计算批量操作可写负责人范围，统一解析器缺失时按安全兜底保持部门主管不越权。
     */
    private List<Long> effectiveCrmOwnerScopes(Long tenantId, Long actorUserId, String roleCode,
                                               Long requestedOwnerUserId) {
        if (crmDataScopeResolver != null) {
            return crmDataScopeResolver.readableOwnerUserIds(tenantId, actorUserId, roleCode, requestedOwnerUserId);
        }
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId == null ? null : singletonOwner(requestedOwnerUserId);
        }
        if ("department_manager".equals(roleCode)) {
            return requestedOrAllowedOwner(actorUserId, requestedOwnerUserId,
                    departmentOwnerUserIds(tenantId, actorUserId));
        }
        return singletonOwner(actorUserId);
    }

    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
    }

    /**
     * 缺少统一解析器时按主管所在部门成员收敛，避免批量入口把主管当成全租户角色。
     */
    private List<Long> departmentOwnerUserIds(Long tenantId, Long actorUserId) {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            return singletonOwner(actorUserId);
        }
        TenantMember currentMember = mapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", actorUserId)
                .eq("status", "active"));
        if (currentMember == null || currentMember.getDepartmentId() == null) {
            return singletonOwner(actorUserId);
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
        if (!ownerUserIds.contains(actorUserId)) {
            ownerUserIds.add(actorUserId);
        }
        return ownerUserIds;
    }

    /**
     * 将请求负责人限制在允许集合内，防止批量接口参数扩大写入范围。
     */
    private List<Long> requestedOrAllowedOwner(Long actorUserId, Long requestedOwnerUserId,
                                               List<Long> allowedOwnerUserIds) {
        List<Long> safeOwnerIds = allowedOwnerUserIds == null || allowedOwnerUserIds.isEmpty()
                ? singletonOwner(actorUserId) : allowedOwnerUserIds;
        if (requestedOwnerUserId == null) {
            return safeOwnerIds;
        }
        return safeOwnerIds.contains(requestedOwnerUserId)
                ? singletonOwner(requestedOwnerUserId) : new ArrayList<Long>();
    }

    /**
     * 构造单负责人集合，操作者为空时返回空集合以拒绝写入。
     */
    private List<Long> singletonOwner(Long ownerUserId) {
        List<Long> values = new ArrayList<>();
        if (ownerUserId != null) {
            values.add(ownerUserId);
        }
        return values;
    }

    private void ensureAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMemberMapper memberMapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (memberMapper == null) {
            throw new IllegalStateException("成员查询组件不可用");
        }
        TenantMember member = memberMapper.selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", ownerUserId));
        if (member == null || !"active".equals(member.getStatus())) {
            throw new IllegalArgumentException("目标负责人必须是当前企业可用成员");
        }
        UserAccountMapper userAccountMapper = userAccountMapperProvider == null ? null : userAccountMapperProvider.getIfAvailable();
        UserAccount account = userAccountMapper == null ? null : userAccountMapper.selectById(ownerUserId);
        if (account != null && !"active".equals(account.getStatus())) {
            throw new IllegalArgumentException("目标负责人账号不可用");
        }
    }

    private String stageStatus(String stage) {
        if ("won".equals(stage)) {
            return "won";
        }
        if ("lost".equals(stage)) {
            return "lost";
        }
        return "open";
    }

    private String stageStatus(TenantSalesProcessService.SalesStageDefinition definition) {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        if (salesProcessService != null) {
            return salesProcessService.stageStatus(definition);
        }
        return stageStatus(definition.getStageCode());
    }

    /**
     * 规范化目标阶段，优先使用租户销售流程，避免批量接口绕过阶段配置。
     */
    private TenantSalesProcessService.SalesStageDefinition normalizeOpportunityStage(Long tenantId, String pipelineCode,
                                                                                     Object value) {
        TenantSalesProcessService salesProcessService = currentSalesProcessService();
        if (salesProcessService != null) {
            try {
                return salesProcessService.normalizeStage(tenantId, pipelineCode, value);
            } catch (IllegalArgumentException ex) {
                TenantSalesProcessService.SalesStageDefinition semanticDefinition = semanticStageDefinition(
                        salesProcessService, tenantId, pipelineCode, optionalString(value));
                if (semanticDefinition != null) {
                    return semanticDefinition;
                }
                throw ex;
            }
        }
        String stage = normalizeBuiltInStage(value);
        return new TenantSalesProcessService.SalesStageDefinition(stage, stage, stageStatus(stage));
    }

    /**
     * 将内置 won/lost 语义映射到当前管道的自定义阶段编码，支持关闭无效等旧入口兼容租户阶段配置。
     */
    private TenantSalesProcessService.SalesStageDefinition semanticStageDefinition(
            TenantSalesProcessService salesProcessService, Long tenantId, String pipelineCode, String semanticStageType) {
        if (!"won".equals(semanticStageType) && !"lost".equals(semanticStageType)) {
            return null;
        }
        String effectivePipelineCode = salesProcessService.normalizePipelineCode(pipelineCode);
        Map<String, Object> process = salesProcessService.tenantSalesProcess(tenantId);
        for (Map<String, Object> pipeline : mapListValue(process.get("pipelines"))) {
            if (!effectivePipelineCode.equals(optionalString(pipeline.get("pipelineCode")))) {
                continue;
            }
            for (Map<String, Object> stage : mapListValue(pipeline.get("stages"))) {
                if (semanticStageType.equals(optionalString(stage.get("stageType")))) {
                    return new TenantSalesProcessService.SalesStageDefinition(
                            optionalString(stage.get("stageCode")),
                            optionalString(stage.get("stageName")),
                            semanticStageType,
                            stringListValue(stage.get("requiredFields")));
                }
            }
        }
        return null;
    }

    private String normalizeBuiltInStage(Object value) {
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
     * 校验阶段配置必填字段，批量入口与单条阶段推进保持同一准入口径。
     */
    private void validateStageRequiredFields(TenantSalesProcessService.SalesStageDefinition definition,
                                             String lossReason, LocalDate expectedCloseDate,
                                             LocalDateTime nextFollowAt) {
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
     * 校验输单复盘字段，批量输单和关闭无效都必须保留可复盘信息。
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
     * 组装批量关闭复盘草稿，关闭无效由服务端 forcedCloseType 固定为 invalid。
     */
    private CloseReviewDraft closeReviewDraft(String status, String forcedCloseType, Map<String, Object> body,
                                              String lossReason, String lostCompetitor,
                                              String lostReview, String lostNextStep) {
        String closeType = optionalString(forcedCloseType);
        if (closeType == null) {
            closeType = closeTypeForStatus(status);
        }
        if (closeType == null) {
            return CloseReviewDraft.empty();
        }
        boolean lostLike = "lost".equals(status) || "invalid".equals(closeType);
        Object reasonValue = lostLike
                ? firstPresentNonBlank(body, "closeReason", "lossReason", "reason")
                : firstPresentNonBlank(body, "closeReason", "winReason", "reason");
        Object competitorValue = lostLike
                ? firstPresentNonBlank(body, "closeCompetitor", "lostCompetitor")
                : firstPresentNonBlank(body, "closeCompetitor", "wonCompetitor");
        Object reviewValue = lostLike
                ? firstPresentNonBlank(body, "closeReview", "lostReview")
                : firstPresentNonBlank(body, "closeReview", "wonReview");
        Object nextStepValue = lostLike
                ? firstPresentNonBlank(body, "closeNextStep", "lostNextStep")
                : firstPresentNonBlank(body, "closeNextStep", "closeNextAction", "wonNextStep", "nextAction");
        return new CloseReviewDraft(closeType,
                normalizeCloseReviewField(reasonValue == null ? lossReason : reasonValue,
                        "关闭原因不能超过 255 个字符", 255),
                normalizeCloseReviewField(competitorValue == null ? lostCompetitor : competitorValue,
                        "关闭相关竞品不能超过 128 个字符", 128),
                normalizeCloseReviewField(reviewValue == null ? lostReview : reviewValue,
                        "关闭复盘说明不能超过 500 个字符", 500),
                normalizeCloseReviewField(nextStepValue == null ? lostNextStep : nextStepValue,
                        "关闭下一步动作不能超过 500 个字符", 500));
    }

    /**
     * 校验关闭复盘字段，批量赢单、输单和关闭无效都必须可用于后续复盘统计。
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

    private String closeTypeForStatus(String status) {
        if ("won".equals(status) || "lost".equals(status)) {
            return status;
        }
        return null;
    }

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

    private LocalDateTime optionalLocalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    private Object firstPresent(Map<String, Object> body, String firstKey, String secondKey) {
        return body.containsKey(firstKey) ? body.get(firstKey) : body.get(secondKey);
    }

    private Object firstPresentNonBlank(Map<String, Object> body, String... keys) {
        for (String key : keys) {
            if (body.containsKey(key) && optionalString(body.get(key)) != null) {
                return body.get(key);
            }
        }
        return null;
    }

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> mapListValue(Object value) {
        if (value instanceof List) {
            return (List<Map<String, Object>>) value;
        }
        return new ArrayList<>();
    }

    private List<String> stringListValue(Object value) {
        List<String> result = new ArrayList<>();
        if (!(value instanceof List)) {
            return result;
        }
        for (Object item : (List<?>) value) {
            String text = optionalString(item);
            if (text != null && !result.contains(text)) {
                result.add(text);
            }
        }
        return result;
    }

    private TenantSalesProcessService currentSalesProcessService() {
        return salesProcessServiceProvider == null ? null : salesProcessServiceProvider.getIfAvailable();
    }

    private void updateOpportunity(Long tenantId, Opportunity opportunity) {
        requireOpportunityMapper().update(opportunity, tenantScope(tenantId).opportunityQuery()
                .eq("id", opportunity.getId()));
    }

    private void recordHistory(Long tenantId, Long actorUserId, Opportunity opportunity,
                               String previousStage, String stage) {
        OpportunityStageHistoryMapper mapper = historyMapperProvider == null ? null : historyMapperProvider.getIfAvailable();
        if (mapper == null || (previousStage == null ? stage == null : previousStage.equals(stage))) {
            return;
        }
        mapper.insert(new OpportunityStageHistory(null, tenantId, opportunity.getCustomerId(), opportunity.getId(),
                previousStage, stage, actorUserId, opportunity.getCloseType(), opportunity.getCloseReason(),
                opportunity.getCloseCompetitor(), opportunity.getCloseReview(), opportunity.getCloseNextStep()));
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        AuditLog auditLog = new AuditLog(null, tenantId, actorUserId, action, detail);
        auditLog.markObject("opportunity", null, "high");
        auditLogMapper.insert(auditLog);
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private Map<String, Object> result(int success, List<Map<String, Object>> failures) {
        return row("successCount", success, "failureCount", failures.size(), "failures", failures);
    }

    private Map<String, Object> failure(Long id, String reason) {
        return row("id", id, "reason", reason);
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 批量关闭复盘草稿，保存每条商机关闭前已通过校验的结构化复盘字段。
     */
    private static class CloseReviewDraft {
        private final String closeType;
        private final String closeReason;
        private final String closeCompetitor;
        private final String closeReview;
        private final String closeNextStep;

        /**
         * 创建批量关闭复盘草稿，字段由服务端动作语义和请求体归一生成。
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
         * 创建推进中阶段的空复盘草稿，便于批量流程统一调用校验。
         */
        private static CloseReviewDraft empty() {
            return new CloseReviewDraft(null, null, null, null, null);
        }
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
