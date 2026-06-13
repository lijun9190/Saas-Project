package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ApprovalActionRecordMapper;
import com.aicode.saas.module.crm.mapper.ApprovalDefinitionMapper;
import com.aicode.saas.module.crm.mapper.ApprovalInstanceMapper;
import com.aicode.saas.module.crm.mapper.ApprovalNodeMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.ApprovalActionRecord;
import com.aicode.saas.module.crm.model.ApprovalDefinition;
import com.aicode.saas.module.crm.model.ApprovalInstance;
import com.aicode.saas.module.crm.model.ApprovalNode;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.common.ConcurrentModificationException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 租户审批流服务，负责提交审批、审批处理和关键业务对象状态联动。
 */
@Service
public class TenantApprovalService {
    private final ObjectProvider<ApprovalDefinitionMapper> definitionMapperProvider;
    private final ObjectProvider<ApprovalInstanceMapper> instanceMapperProvider;
    private final ObjectProvider<ApprovalNodeMapper> nodeMapperProvider;
    private final ObjectProvider<ApprovalActionRecordMapper> actionRecordMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantNotificationService tenantNotificationService;

    /**
     * 注入审批流依赖，审批服务通过可选业务 Mapper 联动报价和合同状态。
     */
    @Autowired
    public TenantApprovalService(ObjectProvider<ApprovalDefinitionMapper> definitionMapperProvider,
                                 ObjectProvider<ApprovalInstanceMapper> instanceMapperProvider,
                                 ObjectProvider<ApprovalNodeMapper> nodeMapperProvider,
                                 ObjectProvider<ApprovalActionRecordMapper> actionRecordMapperProvider,
                                 ObjectProvider<QuoteMapper> quoteMapperProvider,
                                 ObjectProvider<ContractMapper> contractMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.definitionMapperProvider = definitionMapperProvider;
        this.instanceMapperProvider = instanceMapperProvider;
        this.nodeMapperProvider = nodeMapperProvider;
        this.actionRecordMapperProvider = actionRecordMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入站内通知服务，审批状态变化只写站内通知，不接外部 IM、短信或邮件。
     */
    @Autowired(required = false)
    public void setTenantNotificationService(TenantNotificationService tenantNotificationService) {
        this.tenantNotificationService = tenantNotificationService;
    }

    /**
     * 为当前租户业务对象发起审批，找不到配置时创建租户默认审批定义。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> startApproval(Long tenantId, Long actorUserId, String objectType,
                                             Long objectId, String title) {
        String normalizedObjectType = normalizeObjectType(objectType);
        ApprovalDefinition definition = loadOrCreateDefaultDefinition(tenantId, actorUserId, normalizedObjectType);
        ApprovalInstance instance = new ApprovalInstance(null, tenantId, definition.getId(), normalizedObjectType,
                objectId, actorUserId, "pending", definition.getApproverRoleCode());
        requireInstanceMapper().insert(instance);
        requireNodeMapper().insert(new ApprovalNode(null, tenantId, instance.getId(), 1,
                definition.getApproverRoleCode(), "pending"));
        writeAction(tenantId, instance.getId(), actorUserId, "submit", safeComment(title), null, "pending");
        writeAudit(tenantId, actorUserId, "approval.submitted",
                normalizedObjectType + " " + objectId + " 提交审批");
        writeApprovalNotification(tenantId, actorUserId, "approval_submitted", "审批已提交",
                "审批已提交：" + defaultDefinitionName(normalizedObjectType), instance);
        return approvalRow(instance);
    }

    /**
     * 审批通过当前实例，并根据对象类型同步更新报价或合同终态。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> approve(Long tenantId, Long actorUserId, String actorRoleCode,
                                       Long instanceId, String comment) {
        return finishApproval(tenantId, actorUserId, actorRoleCode, instanceId, "approve", "approved", comment);
    }

    /**
     * 审批拒绝当前实例，并根据对象类型同步更新报价或合同为拒绝状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reject(Long tenantId, Long actorUserId, String actorRoleCode,
                                      Long instanceId, String comment) {
        return finishApproval(tenantId, actorUserId, actorRoleCode, instanceId, "reject", "rejected", comment);
    }

    /**
     * 发起高风险动作审批，业务对象保持原状态，审批通过后再由对应服务执行最终动作。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> submitHighRiskAction(Long tenantId, Long actorUserId, String actionType,
                                                    Long objectId, String reason) {
        String normalizedActionType = normalizeObjectType(actionType);
        ApprovalInstance pending = requireInstanceMapper().selectOne(new QueryWrapper<ApprovalInstance>()
                .eq("tenant_id", tenantId)
                .eq("object_type", normalizedActionType)
                .eq("object_id", objectId)
                .eq("instance_status", "pending"));
        if (pending != null) {
            throw new IllegalArgumentException("该高风险动作已在审批中");
        }
        return startApproval(tenantId, actorUserId, normalizedActionType, objectId,
                safeComment(reason));
    }

    /**
     * 撤回本人发起且仍待处理的审批单，撤回会保留操作记录和审计日志。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> withdraw(Long tenantId, Long actorUserId, Long instanceId, String comment) {
        ApprovalInstance instance = loadPendingInstance(tenantId, instanceId);
        if (!actorUserId.equals(instance.getInitiatorUserId())) {
            throw new IllegalArgumentException("只能撤回本人发起的审批");
        }
        int updated = requireInstanceMapper().update(null, new UpdateWrapper<ApprovalInstance>()
                .set("instance_status", "withdrawn")
                .eq("tenant_id", tenantId)
                .eq("id", instanceId)
                .eq("instance_status", "pending"));
        if (updated <= 0) {
            throw new IllegalArgumentException("审批实例已结束");
        }
        writeAction(tenantId, instanceId, actorUserId, "withdraw", safeComment(comment),
                instance.getInstanceStatus(), "withdrawn");
        writeAudit(tenantId, actorUserId, "approval.withdrawn",
                instance.getObjectType() + " " + instance.getObjectId() + " 撤回审批");
        writeApprovalNotification(tenantId, instance.getInitiatorUserId(), "approval_withdrawn", "审批已撤回",
                "审批已撤回：" + instance.getObjectType() + " #" + instance.getObjectId(), instance);
        return row("id", instanceId, "tenantId", tenantId, "objectType", instance.getObjectType(),
                "objectId", instance.getObjectId(), "instanceStatus", "withdrawn");
    }

    /**
     * 查询审批中心列表，普通成员只能查看自己发起的审批，待办按角色由后续权限服务扩展。
     */
    public List<Map<String, Object>> approvalCenterRows(Long tenantId, Long currentUserId,
                                                        String roleCode, String scope) {
        QueryWrapper<ApprovalInstance> query = new QueryWrapper<ApprovalInstance>()
                .eq("tenant_id", tenantId)
                .orderByDesc("created_at");
        if ("pending".equals(scope)) {
            query.eq("instance_status", "pending");
        } else if ("initiated".equals(scope)) {
            query.eq("initiator_user_id", currentUserId);
        } else if ("completed".equals(scope)) {
            query.ne("instance_status", "pending");
        }
        List<ApprovalInstance> instances = requireInstanceMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (instances == null) {
            return rows;
        }
        for (ApprovalInstance instance : instances) {
            if (instance != null && tenantId.equals(instance.getTenantId())
                    && canViewApproval(instance, currentUserId, roleCode)) {
                rows.add(approvalRow(instance));
            }
        }
        return rows;
    }

    private Map<String, Object> finishApproval(Long tenantId, Long actorUserId, String actorRoleCode, Long instanceId,
                                               String actionType, String targetStatus, String comment) {
        ApprovalInstance instance = loadPendingInstance(tenantId, instanceId);
        requireApprovalQualification(tenantId, instance, actorRoleCode);
        int updated = requireInstanceMapper().update(null, new UpdateWrapper<ApprovalInstance>()
                .set("instance_status", targetStatus)
                .setSql("concurrency_version = concurrency_version + 1")
                .eq("tenant_id", tenantId)
                .eq("id", instanceId)
                .eq("instance_status", "pending")
                .eq("concurrency_version", instance.getConcurrencyVersion()));
        if (updated <= 0) {
            throw new ConcurrentModificationException("approval", instanceId);
        }
        ApprovalNodeMapper nodeMapper = nodeMapperProvider == null ? null : nodeMapperProvider.getIfAvailable();
        if (nodeMapper != null) {
            nodeMapper.update(null, new UpdateWrapper<ApprovalNode>()
                    .set("node_status", targetStatus)
                    .eq("tenant_id", tenantId)
                    .eq("instance_id", instanceId));
        }
        applyBusinessStatus(tenantId, instance.getObjectType(), instance.getObjectId(), targetStatus);
        writeAction(tenantId, instanceId, actorUserId, actionType, safeComment(comment),
                instance.getInstanceStatus(), targetStatus);
        writeAudit(tenantId, actorUserId, "approval." + actionType,
                instance.getObjectType() + " " + instance.getObjectId() + " 审批" + ("approved".equals(targetStatus) ? "通过" : "拒绝"));
        writeApprovalNotification(tenantId, instance.getInitiatorUserId(),
                "approved".equals(targetStatus) ? "approval_approved" : "approval_rejected",
                "approved".equals(targetStatus) ? "审批已通过" : "审批已拒绝",
                instance.getObjectType() + " #" + instance.getObjectId() + " 审批"
                        + ("approved".equals(targetStatus) ? "通过" : "拒绝"), instance);
        return row("id", instanceId, "tenantId", tenantId, "objectType", instance.getObjectType(),
                "objectId", instance.getObjectId(), "instanceStatus", targetStatus);
    }

    /**
     * 校验当前用户角色是否匹配待处理节点，租户所有者和管理员可承担默认管理审批角色。
     */
    private void requireApprovalQualification(Long tenantId, ApprovalInstance instance, String actorRoleCode) {
        ApprovalNodeMapper nodeMapper = nodeMapperProvider == null ? null : nodeMapperProvider.getIfAvailable();
        ApprovalNode node = nodeMapper == null ? null : nodeMapper.selectOne(new QueryWrapper<ApprovalNode>()
                .eq("tenant_id", tenantId)
                .eq("instance_id", instance.getId())
                .eq("node_status", "pending")
                .orderByAsc("node_order")
                .last("limit 1"));
        String requiredRoleCode = node == null ? instance.getCurrentApproverRoleCode() : node.getApproverRoleCode();
        if (!matchesApproverRole(actorRoleCode, requiredRoleCode)) {
            throw new AccessDeniedException("当前用户不具备该审批节点的处理资格");
        }
    }

    /**
     * 收敛审批中心可见范围：本人发起的数据始终可见，待办仅对实际审批角色开放。
     */
    private boolean canViewApproval(ApprovalInstance instance, Long currentUserId, String roleCode) {
        if (currentUserId != null && currentUserId.equals(instance.getInitiatorUserId())) {
            return true;
        }
        return "pending".equals(instance.getInstanceStatus())
                && matchesApproverRole(roleCode, instance.getCurrentApproverRoleCode());
    }

    /**
     * 判断登录角色是否满足审批角色，所有者和管理员承担租户默认管理审批职责。
     */
    private boolean matchesApproverRole(String actorRoleCode, String requiredRoleCode) {
        if (actorRoleCode == null || requiredRoleCode == null) {
            return false;
        }
        return actorRoleCode.equals(requiredRoleCode)
                || "owner".equals(actorRoleCode)
                || "admin".equals(actorRoleCode)
                || "tenant_admin".equals(actorRoleCode);
    }

    private ApprovalDefinition loadOrCreateDefaultDefinition(Long tenantId, Long actorUserId, String objectType) {
        ApprovalDefinitionMapper mapper = requireDefinitionMapper();
        ApprovalDefinition definition = mapper.selectOne(new QueryWrapper<ApprovalDefinition>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("active", true));
        if (definition != null) {
            return definition;
        }
        ApprovalDefinition created = new ApprovalDefinition(null, tenantId, objectType,
                defaultDefinitionName(objectType), "sales_manager", true, actorUserId);
        mapper.insert(created);
        return created;
    }

    private ApprovalInstance loadPendingInstance(Long tenantId, Long instanceId) {
        ApprovalInstance instance = requireInstanceMapper().selectOne(new QueryWrapper<ApprovalInstance>()
                .eq("tenant_id", tenantId)
                .eq("id", instanceId));
        if (instance == null) {
            throw new IllegalArgumentException("审批实例不存在或不属于当前企业");
        }
        if (!"pending".equals(instance.getInstanceStatus())) {
            throw new IllegalArgumentException("审批实例已结束");
        }
        return instance;
    }

    private void applyBusinessStatus(Long tenantId, String objectType, Long objectId, String approvalStatus) {
        if ("quote".equals(objectType)) {
            int updated = requireQuoteMapper().update(null, new UpdateWrapper<Quote>()
                    .set("quote_status", "approved".equals(approvalStatus) ? "confirmed" : "rejected")
                    .setSql("concurrency_version = concurrency_version + 1")
                    .eq("tenant_id", tenantId)
                    .eq("id", objectId)
                    .eq("quote_status", "submitted"));
            if (updated != 1) {
                throw new ConcurrentModificationException("quote", objectId);
            }
            return;
        }
        if ("contract".equals(objectType)) {
            int updated = requireContractMapper().update(null, new UpdateWrapper<Contract>()
                    .set("contract_status", "approved".equals(approvalStatus) ? "active" : "rejected")
                    .set("approval_status", approvalStatus)
                    .setSql("concurrency_version = concurrency_version + 1")
                    .eq("tenant_id", tenantId)
                    .eq("id", objectId)
                    .eq("contract_status", "pending_approval"));
            if (updated != 1) {
                throw new ConcurrentModificationException("contract", objectId);
            }
        }
    }

    private String normalizeObjectType(String objectType) {
        if (!"quote".equals(objectType) && !"contract".equals(objectType)
                && !"contract_void".equals(objectType) && !"customer_transfer".equals(objectType)
                && !"handover_review".equals(objectType) && !"quote_discount".equals(objectType)
                && !"bulk_operation".equals(objectType)) {
            throw new IllegalArgumentException("审批对象类型无效");
        }
        return objectType;
    }

    private String defaultDefinitionName(String objectType) {
        if ("quote".equals(objectType)) {
            return "报价审批";
        }
        if ("contract".equals(objectType)) {
            return "合同审批";
        }
        if ("contract_void".equals(objectType)) {
            return "合同作废审批";
        }
        if ("customer_transfer".equals(objectType)) {
            return "客户转移审批";
        }
        if ("handover_review".equals(objectType)) {
            return "交接复核审批";
        }
        if ("quote_discount".equals(objectType)) {
            return "折扣审批";
        }
        return "批量操作审批";
    }

    private String safeComment(String comment) {
        return comment == null || comment.trim().isEmpty() ? "无备注" : comment.trim();
    }

    private Map<String, Object> approvalRow(ApprovalInstance instance) {
        return row("id", instance.getId(), "tenantId", instance.getTenantId(),
                "definitionId", instance.getDefinitionId(), "objectType", instance.getObjectType(),
                "objectId", instance.getObjectId(), "initiatorUserId", instance.getInitiatorUserId(),
                "instanceStatus", instance.getInstanceStatus(),
                "approvalStatus", instance.getInstanceStatus(),
                "currentApproverRoleCode", instance.getCurrentApproverRoleCode(),
                "concurrencyVersion", instance.getConcurrencyVersion(),
                "objectSummary", instance.getObjectType() + " #" + instance.getObjectId(),
                "overdue", isApprovalOverdue(instance),
                "createdAt", instance.getCreatedAt(), "updatedAt", instance.getUpdatedAt());
    }

    /**
     * 待审批超过 24 小时标记为超时，供审批中心做站内提示。
     */
    private boolean isApprovalOverdue(ApprovalInstance instance) {
        return instance != null && "pending".equals(instance.getInstanceStatus())
                && instance.getCreatedAt() != null
                && Duration.between(instance.getCreatedAt(), java.time.LocalDateTime.now()).toHours() >= 24;
    }

    private void writeAction(Long tenantId, Long instanceId, Long actorUserId, String actionType,
                             String comment, String fromStatus, String toStatus) {
        ApprovalActionRecordMapper mapper = requireActionRecordMapper();
        mapper.insert(new ApprovalActionRecord(null, tenantId, instanceId, actorUserId,
                actionType, comment, fromStatus, toStatus));
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    /**
     * 写入审批站内通知，通知失败不阻断审批主流程，避免旁路组件影响核心状态。
     */
    private void writeApprovalNotification(Long tenantId, Long recipientUserId, String notificationType,
                                           String title, String content, ApprovalInstance instance) {
        if (tenantNotificationService == null || recipientUserId == null || instance == null) {
            return;
        }
        TransactionAfterCommitExecutor.execute(() -> {
            try {
                tenantNotificationService.createTenantNotification(tenantId, recipientUserId, row(
                        "notificationType", notificationType,
                        "title", title,
                        "content", content,
                        "sourceType", "approval",
                        "sourceId", instance.getId()
                ));
            } catch (RuntimeException ignored) {
                // 通知失败不回写主事务，失败信息由通知通道自身监控和补偿。
            }
        });
    }

    private ApprovalDefinitionMapper requireDefinitionMapper() {
        ApprovalDefinitionMapper mapper = definitionMapperProvider == null ? null : definitionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("审批定义组件不可用");
        }
        return mapper;
    }

    private ApprovalInstanceMapper requireInstanceMapper() {
        ApprovalInstanceMapper mapper = instanceMapperProvider == null ? null : instanceMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("审批实例组件不可用");
        }
        return mapper;
    }

    private ApprovalNodeMapper requireNodeMapper() {
        ApprovalNodeMapper mapper = nodeMapperProvider == null ? null : nodeMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("审批节点组件不可用");
        }
        return mapper;
    }

    private ApprovalActionRecordMapper requireActionRecordMapper() {
        ApprovalActionRecordMapper mapper = actionRecordMapperProvider == null ? null : actionRecordMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("审批操作记录组件不可用");
        }
        return mapper;
    }

    private QuoteMapper requireQuoteMapper() {
        QuoteMapper mapper = quoteMapperProvider == null ? null : quoteMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报价单组件不可用");
        }
        return mapper;
    }

    private ContractMapper requireContractMapper() {
        ContractMapper mapper = contractMapperProvider == null ? null : contractMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("合同组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
