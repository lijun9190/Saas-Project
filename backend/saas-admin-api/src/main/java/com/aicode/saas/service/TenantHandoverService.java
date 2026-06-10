package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.HandoverBatchMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.HandoverBatch;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户批量交接服务，负责成员停用前将其负责的 CRM 数据交接给可用成员。
 */
@Service
public class TenantHandoverService {
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<HandoverBatchMapper> handoverBatchMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private LeadAssignmentHistoryMapper leadAssignmentHistoryMapper;
    private CustomerOwnerHistoryMapper customerOwnerHistoryMapper;
    private AuditLogMapper auditLogMapper;

    /**
     * 注入交接所需 Mapper，所有批量更新都必须绑定当前租户和旧负责人条件。
     */
    public TenantHandoverService(ObjectProvider<LeadMapper> leadMapperProvider,
                                 ObjectProvider<CustomerMapper> customerMapperProvider,
                                 ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                 ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                 ObjectProvider<HandoverBatchMapper> handoverBatchMapperProvider,
                                 ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                 ObjectProvider<UserAccountMapper> userAccountMapperProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.handoverBatchMapperProvider = handoverBatchMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
    }

    /**
     * 注入线索负责人历史 Mapper，交接动作需要保留线索负责人变更的审计链路。
     */
    @Autowired(required = false)
    public void setLeadAssignmentHistoryMapper(LeadAssignmentHistoryMapper leadAssignmentHistoryMapper) {
        this.leadAssignmentHistoryMapper = leadAssignmentHistoryMapper;
    }

    /**
     * 注入客户负责人历史 Mapper，客户交接必须进入客户时间线便于后续追溯。
     */
    @Autowired(required = false)
    public void setCustomerOwnerHistoryMapper(CustomerOwnerHistoryMapper customerOwnerHistoryMapper) {
        this.customerOwnerHistoryMapper = customerOwnerHistoryMapper;
    }

    /**
     * 注入租户审计 Mapper，交接属于高风险批量负责人变更，需要记录审计摘要。
     */
    @Autowired(required = false)
    public void setAuditLogMapper(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    /**
     * 批量交接成员负责的线索、客户、开放商机和未完成任务，并记录交接批次摘要。
     */
    @Transactional
    public Map<String, Object> handoverMemberCrmData(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Long fromOwnerUserId = longValue(body == null ? null : body.get("fromOwnerUserId"), "原负责人不能为空");
        Long toOwnerUserId = longValue(body == null ? null : body.get("toOwnerUserId"), "接收负责人不能为空");
        String reason = stringValue(body == null ? null : body.get("reason"), "交接原因不能为空");
        if (fromOwnerUserId.equals(toOwnerUserId)) {
            throw new IllegalArgumentException("接收负责人不能与原负责人相同");
        }
        ensureTenantMemberExists(tenantId, fromOwnerUserId, "原负责人不存在或不属于当前企业");
        ensureAssignableTenantMember(tenantId, toOwnerUserId);

        int leadCount = count(requireLeadMapper().selectCount(leadOwnerQuery(tenantId, fromOwnerUserId)));
        int customerCount = count(requireCustomerMapper().selectCount(customerOwnerQuery(tenantId, fromOwnerUserId)));
        int opportunityCount = count(requireOpportunityMapper().selectCount(opportunityOwnerQuery(tenantId, fromOwnerUserId)
                .eq("status", "open")));
        int taskCount = count(requireFollowTaskMapper().selectCount(followTaskOwnerQuery(tenantId, fromOwnerUserId)
                .eq("status", "pending")));

        requireLeadMapper().update(null, leadOwnerUpdate(tenantId, fromOwnerUserId, toOwnerUserId));
        requireCustomerMapper().update(null, customerOwnerUpdate(tenantId, fromOwnerUserId, toOwnerUserId));
        requireOpportunityMapper().update(null, opportunityOwnerUpdate(tenantId, fromOwnerUserId, toOwnerUserId)
                .eq("status", "open"));
        requireFollowTaskMapper().update(null, followTaskOwnerUpdate(tenantId, fromOwnerUserId, toOwnerUserId)
                .eq("status", "pending"));

        HandoverBatch batch = new HandoverBatch(null, tenantId, fromOwnerUserId, toOwnerUserId,
                actorUserId, reason, leadCount, customerCount, opportunityCount, taskCount);
        requireHandoverBatchMapper().insert(batch);
        writeHandoverHistories(tenantId, actorUserId, fromOwnerUserId, toOwnerUserId, reason);
        writeHandoverAudit(tenantId, actorUserId, batch, reason);
        return row("tenantId", tenantId, "handoverId", batch.getId(), "fromOwnerUserId", fromOwnerUserId,
                "toOwnerUserId", toOwnerUserId, "actorUserId", actorUserId,
                "reason", reason, "leadCount", (long) leadCount, "customerCount", (long) customerCount,
                "opportunityCount", (long) opportunityCount, "taskCount", (long) taskCount,
                "status", "pending");
    }

    /**
     * 确认交接批次，确认动作只更新当前租户内待确认的交接记录并保留复核备注。
     */
    public Map<String, Object> confirmHandover(Long tenantId, Long actorUserId, Long handoverId, Map<String, Object> body) {
        return reviewHandover(tenantId, actorUserId, handoverId, body, "confirmed");
    }

    /**
     * 退回交接批次，退回原因用于后续重新发起交接前复核。
     */
    public Map<String, Object> rejectHandover(Long tenantId, Long actorUserId, Long handoverId, Map<String, Object> body) {
        return reviewHandover(tenantId, actorUserId, handoverId, body, "rejected");
    }

    /**
     * 更新交接复核状态，条件绑定租户、批次和待确认状态，避免重复确认或跨租户改写。
     */
    private Map<String, Object> reviewHandover(Long tenantId, Long actorUserId, Long handoverId,
                                               Map<String, Object> body, String status) {
        String remark = String.valueOf(body == null ? "" : body.getOrDefault("remark", "")).trim();
        int updated = requireHandoverBatchMapper().update(null, new UpdateWrapper<HandoverBatch>()
                .set("status", status)
                .set("review_remark", remark.isEmpty() ? null : remark)
                .set("reviewed_by_user_id", actorUserId)
                .set("reviewed_at", LocalDateTime.now())
                .eq("tenant_id", tenantId)
                .eq("id", handoverId)
                .eq("status", "pending"));
        if (updated <= 0) {
            throw new IllegalStateException("交接批次不存在或已复核");
        }
        return row("tenantId", tenantId, "handoverId", handoverId, "status", status,
                "reviewedByUserId", actorUserId, "reviewRemark", remark);
    }

    /**
     * 预检成员停用前的 CRM 数据归属数量，只统计不更新，用于提示是否必须先交接。
     */
    public Map<String, Object> previewMemberHandover(Long tenantId, Long ownerUserId) {
        ensureTenantMemberExists(tenantId, ownerUserId, "成员不存在或不属于当前企业");
        int leadCount = count(requireLeadMapper().selectCount(leadOwnerQuery(tenantId, ownerUserId)));
        int customerCount = count(requireCustomerMapper().selectCount(customerOwnerQuery(tenantId, ownerUserId)));
        int opportunityCount = count(requireOpportunityMapper().selectCount(opportunityOwnerQuery(tenantId, ownerUserId)
                .eq("status", "open")));
        int taskCount = count(requireFollowTaskMapper().selectCount(followTaskOwnerQuery(tenantId, ownerUserId)
                .eq("status", "pending")));
        int total = leadCount + customerCount + opportunityCount + taskCount;
        return row("tenantId", tenantId, "ownerUserId", ownerUserId,
                "leadCount", (long) leadCount, "customerCount", (long) customerCount,
                "opportunityCount", (long) opportunityCount, "taskCount", (long) taskCount,
                "handoverRequired", total > 0);
    }

    /**
     * 构造按租户和负责人统计的查询条件，交接前统计必须与后续更新范围一致。
     */
    private QueryWrapper<Lead> leadOwnerQuery(Long tenantId, Long ownerUserId) {
        return new QueryWrapper<Lead>().eq("tenant_id", tenantId).eq("owner_user_id", ownerUserId);
    }

    private QueryWrapper<Customer> customerOwnerQuery(Long tenantId, Long ownerUserId) {
        return new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("owner_user_id", ownerUserId);
    }

    private QueryWrapper<Opportunity> opportunityOwnerQuery(Long tenantId, Long ownerUserId) {
        return new QueryWrapper<Opportunity>().eq("tenant_id", tenantId).eq("owner_user_id", ownerUserId);
    }

    private QueryWrapper<FollowTask> followTaskOwnerQuery(Long tenantId, Long ownerUserId) {
        return new QueryWrapper<FollowTask>().eq("tenant_id", tenantId).eq("owner_user_id", ownerUserId);
    }

    /**
     * 构造按租户和旧负责人更新为新负责人的条件，避免批量更新跨租户或覆盖其他负责人。
     */
    private UpdateWrapper<Lead> leadOwnerUpdate(Long tenantId, Long fromOwnerUserId, Long toOwnerUserId) {
        return ownerUpdate(tenantId, fromOwnerUserId, toOwnerUserId);
    }

    private UpdateWrapper<Customer> customerOwnerUpdate(Long tenantId, Long fromOwnerUserId, Long toOwnerUserId) {
        return ownerUpdate(tenantId, fromOwnerUserId, toOwnerUserId);
    }

    private UpdateWrapper<Opportunity> opportunityOwnerUpdate(Long tenantId, Long fromOwnerUserId, Long toOwnerUserId) {
        return ownerUpdate(tenantId, fromOwnerUserId, toOwnerUserId);
    }

    private UpdateWrapper<FollowTask> followTaskOwnerUpdate(Long tenantId, Long fromOwnerUserId, Long toOwnerUserId) {
        return ownerUpdate(tenantId, fromOwnerUserId, toOwnerUserId);
    }

    /**
     * 构造按租户和旧负责人更新为新负责人的条件，避免批量更新跨租户或覆盖其他负责人。
     */
    private <T> UpdateWrapper<T> ownerUpdate(Long tenantId, Long fromOwnerUserId, Long toOwnerUserId) {
        return new UpdateWrapper<T>().set("owner_user_id", toOwnerUserId)
                .eq("tenant_id", tenantId)
                .eq("owner_user_id", fromOwnerUserId);
    }

    /**
     * 校验成员属于当前租户，原负责人即使已停用也允许作为交接来源。
     */
    private TenantMember ensureTenantMemberExists(Long tenantId, Long userId, String message) {
        TenantMember member = requireTenantMemberMapper().selectOne(tenantScope(tenantId).tenantMemberQuery()
                .eq("user_id", userId));
        if (member == null) {
            throw new IllegalArgumentException(message);
        }
        return member;
    }

    /**
     * 校验接收人必须是当前租户 active 成员且账号可用，避免交接给停用账号。
     */
    private void ensureAssignableTenantMember(Long tenantId, Long ownerUserId) {
        TenantMember member = ensureTenantMemberExists(tenantId, ownerUserId, "接收负责人不存在或不属于当前企业");
        if (!"active".equals(member.getStatus())) {
            throw new IllegalStateException("接收负责人不可用");
        }
        UserAccount account = loadUserAccount(ownerUserId);
        if (account == null || !"active".equals(account.getStatus())) {
            throw new IllegalStateException("接收负责人账号不可用");
        }
    }

    /**
     * 读取必填数字参数，交接负责人编号必须来自服务端校验后的业务请求。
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
     * 读取必填文本参数，交接原因用于后续审计和成员停用前复核。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private int count(Long value) {
        return value == null ? 0 : value.intValue();
    }

    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
        }
        return mapper;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
        }
        return mapper;
    }

    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("任务组件不可用");
        }
        return mapper;
    }

    private HandoverBatchMapper requireHandoverBatchMapper() {
        HandoverBatchMapper mapper = handoverBatchMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("交接批次组件不可用");
        }
        return mapper;
    }

    private TenantMemberMapper requireTenantMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("成员组件不可用");
        }
        return mapper;
    }

    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper mapper = userAccountMapperProvider.getIfAvailable();
        return mapper == null ? null : mapper.selectById(userId);
    }

    /**
     * 写入交接负责人历史摘要，批量交接当前只记录批次级历史，真实更新范围由租户和旧负责人条件限定。
     */
    private void writeHandoverHistories(Long tenantId, Long actorUserId, Long fromOwnerUserId,
                                        Long toOwnerUserId, String reason) {
        if (leadAssignmentHistoryMapper != null) {
            leadAssignmentHistoryMapper.insert(new LeadAssignmentHistory(null, tenantId, null,
                    fromOwnerUserId, toOwnerUserId, actorUserId));
        }
        if (customerOwnerHistoryMapper != null) {
            customerOwnerHistoryMapper.insert(new CustomerOwnerHistory(null, tenantId, null,
                    fromOwnerUserId, toOwnerUserId, actorUserId, reason));
        }
    }

    /**
     * 写入交接高风险审计，详情只包含批次数量和负责人编号，不记录客户或线索敏感明细。
     */
    private void writeHandoverAudit(Long tenantId, Long actorUserId, HandoverBatch batch, String reason) {
        if (auditLogMapper == null) {
            return;
        }
        AuditLog auditLog = new AuditLog(null, tenantId, actorUserId, "crm.handover.created",
                "创建 CRM 负责人交接：from=" + batch.getFromOwnerUserId()
                        + ", to=" + batch.getToOwnerUserId()
                        + ", leads=" + batch.getLeadCount()
                        + ", customers=" + batch.getCustomerCount()
                        + ", opportunities=" + batch.getOpportunityCount()
                        + ", tasks=" + batch.getTaskCount()
                        + ", reason=" + reason);
        auditLog.markObject("handover", batch.getId(), "high");
        auditLogMapper.insert(auditLog);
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
