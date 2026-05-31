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

    /**
     * 注入批量操作依赖，批量写入必须逐条按租户和数据范围校验。
     */
    @Autowired
    public TenantOpportunityBulkOperationService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                                 ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                                 ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                 ObjectProvider<OpportunityStageHistoryMapper> historyMapperProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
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
        List<Map<String, Object>> failures = new ArrayList<>();
        int success = 0;
        for (Opportunity opportunity : loadOpportunities(tenantId, opportunityIds)) {
            if (!canOperate(tenantId, opportunity, actorUserId, roleCode)) {
                failures.add(failure(opportunity.getId(), "无权操作该商机"));
                continue;
            }
            String previousStage = opportunity.getStage();
            opportunity.changeStage(stage, stageStatus(stage));
            updateOpportunity(tenantId, opportunity);
            recordHistory(tenantId, actorUserId, opportunity, previousStage, stage);
            success++;
        }
        writeAudit(tenantId, actorUserId, "opportunity.bulk_stage_changed",
                "批量更新商机阶段，数量=" + success + "，阶段=" + stage);
        return result(success, failures);
    }

    /**
     * 批量关闭无效商机，当前以输单状态承接无效关闭口径。
     */
    public Map<String, Object> bulkCloseInvalid(Long tenantId, Long actorUserId, String roleCode,
                                                List<Long> opportunityIds, String lossReason) {
        return bulkChangeStage(tenantId, actorUserId, roleCode, opportunityIds, "lost");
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
        return opportunity != null && opportunity.getTenantId() != null
                && tenantId.equals(opportunity.getTenantId())
                && (canReadAllCrm(roleCode) || opportunity.getOwnerUserId().equals(actorUserId));
    }

    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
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
                previousStage, stage, actorUserId));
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

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
