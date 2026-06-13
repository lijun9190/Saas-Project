package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerScoreHistoryMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.common.ConcurrentModificationException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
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
 * 租户客户命令服务，负责当前租户客户创建、编辑、删除及相关负责人和评分历史记录。
 */
@Service
public class TenantCustomerCommandService {
    private static final Logger log = LoggerFactory.getLogger(TenantCustomerCommandService.class);
    private static final int DEFAULT_STALE_CUSTOMER_DAYS = 30;
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;
    private static final int DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS = 7;
    private static final int DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT = 65;
    private static final int DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT = 20;
    private static final int DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT = 35;

    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider;
    private CustomerOwnerHistoryMapper customerOwnerHistoryMapper;
    private CustomerLifecycleHistoryMapper customerLifecycleHistoryMapper;
    private CustomerScoreHistoryMapper customerScoreHistoryMapper;
    private OpportunityMapper opportunityMapper;
    private FollowTaskMapper followTaskMapper;
    private TenantCrmSettingMapper tenantCrmSettingMapper;
    private TenantNotificationService tenantNotificationService;
    private TenantFieldRuleService tenantFieldRuleService;
    private TenantApprovalService tenantApprovalService;
    private TenantNumberingRuleService tenantNumberingRuleService;

    /**
     * 注入客户命令所需 Mapper 和套餐权益服务，所有客户写操作都在服务端租户边界内完成。
     */
    public TenantCustomerCommandService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                        ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                        ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 注入客户负责人历史 Mapper，用于编辑客户负责人时记录交接轨迹。
     */
    @Autowired(required = false)
    public void setCustomerOwnerHistoryMapper(CustomerOwnerHistoryMapper customerOwnerHistoryMapper) {
        this.customerOwnerHistoryMapper = customerOwnerHistoryMapper;
    }

    /**
     * 注入客户生命周期历史 Mapper，用于手动调整生命周期时进入客户时间线。
     */
    @Autowired(required = false)
    public void setCustomerLifecycleHistoryMapper(CustomerLifecycleHistoryMapper customerLifecycleHistoryMapper) {
        this.customerLifecycleHistoryMapper = customerLifecycleHistoryMapper;
    }

    /**
     * 注入客户评分历史 Mapper，用于客户优先级或过程数据导致评分变化时留痕。
     */
    @Autowired(required = false)
    public void setCustomerScoreHistoryMapper(CustomerScoreHistoryMapper customerScoreHistoryMapper) {
        this.customerScoreHistoryMapper = customerScoreHistoryMapper;
    }

    /**
     * 注入商机 Mapper，用于计算客户当前推进中商机金额并参与客户评分。
     */
    @Autowired(required = false)
    public void setOpportunityMapper(OpportunityMapper opportunityMapper) {
        this.opportunityMapper = opportunityMapper;
    }

    /**
     * 注入跟进任务 Mapper，用于计算客户最近一次已完成跟进并参与活跃度与评分。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入租户 CRM 设置 Mapper，用于读取客户评分权重和长期未跟进阈值。
     */
    @Autowired(required = false)
    public void setTenantCrmSettingMapper(TenantCrmSettingMapper tenantCrmSettingMapper) {
        this.tenantCrmSettingMapper = tenantCrmSettingMapper;
    }

    /**
     * 注入站内通知服务，用于客户转移后通知接收负责人。
     */
    @Autowired(required = false)
    public void setTenantNotificationService(TenantNotificationService tenantNotificationService) {
        this.tenantNotificationService = tenantNotificationService;
    }

    /**
     * 注入字段规则服务，用于客户创建和编辑时执行服务端必填校验。
     */
    @Autowired(required = false)
    public void setTenantFieldRuleService(TenantFieldRuleService tenantFieldRuleService) {
        this.tenantFieldRuleService = tenantFieldRuleService;
    }

    /**
     * 注入编号规则服务，用于客户创建前生成租户内唯一客户编号。
     */
    @Autowired(required = false)
    public void setTenantNumberingRuleService(TenantNumberingRuleService tenantNumberingRuleService) {
        this.tenantNumberingRuleService = tenantNumberingRuleService;
    }

    /**
     * 注入审批服务，客户转移可按请求进入审批流程，审批通过前不改变负责人。
     */
    @Autowired(required = false)
    public void setTenantApprovalService(TenantApprovalService tenantApprovalService) {
        this.tenantApprovalService = tenantApprovalService;
    }

    /**
     * 注入正式商用限额守卫，客户新增入口需要在写库前统一校验客户数量。
     */
    @Autowired(required = false)
    public void setCommercialLimitGuardServiceProvider(ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider) {
        this.commercialLimitGuardServiceProvider = commercialLimitGuardServiceProvider;
    }

    /**
     * 直接新增当前租户客户，写入前校验套餐客户容量和负责人归属，避免前端伪造租户或负责人。
     */
    public Map<String, Object> createTenantCustomer(Long tenantId, Long actorUserId, Map<String, Object> body) {
        validateFieldRules(tenantId, "customer", optionalString(body.get("lifecycleStage")), null,
                "tenant_admin", body);
        String name = stringValue(body.get("name"), "客户名称不能为空");
        String contactName = optionalString(body.get("contactName"));
        String priority = normalizeCustomerPriority(body.get("priority"));
        CustomerProfileInput profile = customerProfileInput(body);
        Long ownerUserId = optionalLongValue(body.get("ownerUserId"), actorUserId);
        ensureCustomerCapacity(tenantId);
        ensureAssignableTenantMember(tenantId, ownerUserId);
        String customerNo = nextBusinessNumber(tenantId, "customer");
        Customer customer = new Customer(null, tenantId, customerNo, name, ownerUserId, null, contactName);
        customer.updatePriority(priority);
        customer.updateProfile(profile.industry, profile.region, profile.companySize, profile.customerType,
                profile.lifecycleStage, profile.source, profile.lastDealAt, profile.healthStatus);
        requireCustomerMapper().insert(customer);
        writeTenantAuditLog(tenantId, actorUserId, "customer.created",
                "新增客户 " + customer.getId() + "，名称=" + name + "，联系人=" + contactName
                        + "，负责人=" + ownerUserId + "，优先级=" + priority);
        return customerRow(customer);
    }

    /**
     * 编辑当前租户客户资料，按租户和客户编号读取后带租户条件更新，并记录负责人和评分变化。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateTenantCustomer(Long tenantId, Long actorUserId,
                                                    Long customerId, Map<String, Object> body) {
        validateFieldRules(tenantId, "customer", optionalString(body.get("lifecycleStage")), null,
                "tenant_admin", body);
        String name = stringValue(body.get("name"), "客户名称不能为空");
        String contactName = optionalString(body.get("contactName"));
        String priority = normalizeCustomerPriority(body.get("priority"));
        CustomerProfileInput profile = customerProfileInput(body);
        Long ownerUserId = longValue(body.get("ownerUserId"), "负责人不能为空");
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        ensureAssignableTenantMember(tenantId, ownerUserId);
        Long previousOwnerUserId = customer.getOwnerUserId();
        int oldScore = currentCustomerScore(customer);
        String oldLevel = customerScoreLevel(oldScore);
        String previousPriority = customerPriority(customer);
        String previousLifecycleStage = customer.getLifecycleStage();
        customer.updateBasicInfo(name, contactName);
        customer.updatePriority(priority);
        customer.updateProfile(profile.industry, profile.region, profile.companySize, profile.customerType,
                profile.lifecycleStage, profile.source, profile.lastDealAt, profile.healthStatus);
        customer.assignOwner(ownerUserId);
        updateTenantCustomerWithinTenant(customerMapper, tenantId, customer);
        recordCustomerOwnerHistoryIfChanged(tenantId, actorUserId, customerId, previousOwnerUserId, ownerUserId);
        recordCustomerLifecycleHistoryIfChanged(tenantId, actorUserId, customerId,
                previousLifecycleStage, customer.getLifecycleStage());
        recordCustomerScoreHistoryIfChanged(tenantId, actorUserId, customer, oldScore, oldLevel,
                customerScoreChangeReason(previousPriority, customerPriority(customer)));
        writeTenantAuditLog(tenantId, actorUserId, "customer.updated",
                "客户 " + customerId + " 更新为名称=" + name + "，联系人=" + contactName
                        + "，负责人=" + ownerUserId + "，优先级=" + priority);
        return customerRow(customer);
    }

    /**
     * 转移当前租户客户负责人，独立记录交接原因，普通成员不得把客户转给其他人。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> transferTenantCustomer(Long tenantId, Long actorUserId, String roleCode,
                                                      Long customerId, Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        Long toOwnerUserId = longValue(body.get("toOwnerUserId"), "接收负责人不能为空");
        String reason = stringValue(body.get("reason"), "转移原因不能为空");
        if (isTenantMemberRole(roleCode) && !actorUserId.equals(toOwnerUserId)) {
            throw new IllegalStateException("普通成员不能转移客户");
        }
        ensureAssignableTenantMember(tenantId, toOwnerUserId);
        Long fromOwnerUserId = customer.getOwnerUserId();
        if (fromOwnerUserId != null && fromOwnerUserId.equals(toOwnerUserId)) {
            throw new IllegalStateException("接收负责人不能与当前负责人相同");
        }
        if (approvalRequired(body)) {
            if (tenantApprovalService == null) {
                throw new IllegalStateException("审批组件不可用");
            }
            // 审批模式只创建客户转移审批单，避免未通过前直接改变客户负责人和历史。
            Map<String, Object> approval = tenantApprovalService.submitHighRiskAction(tenantId, actorUserId,
                    "customer_transfer", customerId, reason);
            writeTenantAuditLog(tenantId, actorUserId, "customer.transfer_submitted",
                    "客户 " + customerId + " 提交转移审批，目标负责人=" + toOwnerUserId + "，原因=" + reason);
            return row("tenantId", tenantId, "customerId", customerId,
                    "fromOwnerUserId", fromOwnerUserId, "toOwnerUserId", toOwnerUserId,
                    "actorUserId", actorUserId, "reason", reason,
                    "transferStatus", "pending_transfer_approval",
                    "approvalInstanceId", approval.get("id"),
                    "approvalStatus", approval.get("instanceStatus"));
        }
        customer.assignOwner(toOwnerUserId);
        updateTenantCustomerWithinTenant(customerMapper, tenantId, customer);
        requireCustomerOwnerHistoryMapper().insert(new CustomerOwnerHistory(null, tenantId, customerId,
                fromOwnerUserId, toOwnerUserId, actorUserId, reason));
        writeTenantAuditLog(tenantId, actorUserId, "customer.transferred",
                "客户 " + customerId + " 从负责人=" + fromOwnerUserId + " 转移给负责人=" + toOwnerUserId
                        + "，原因=" + reason);
        notifyCustomerTransferred(tenantId, actorUserId, customer, toOwnerUserId, reason);
        return row("tenantId", tenantId, "customerId", customerId,
                "fromOwnerUserId", fromOwnerUserId, "toOwnerUserId", toOwnerUserId,
                "actorUserId", actorUserId, "reason", reason);
    }

    /**
     * 读取客户转移是否需要审批，默认直接转移以兼容既有管理员交接入口。
     */
    private boolean approvalRequired(Map<String, Object> body) {
        return body != null && Boolean.TRUE.equals(body.get("approvalRequired"));
    }

    /**
     * 客户转移后通知接收负责人，操作者本人接收时跳过，避免自操作通知。
     */
    private void notifyCustomerTransferred(Long tenantId, Long actorUserId, Customer customer,
                                           Long toOwnerUserId, String reason) {
        if (tenantNotificationService == null || toOwnerUserId == null || toOwnerUserId.equals(actorUserId)) {
            return;
        }
        TransactionAfterCommitExecutor.execute(() -> tenantNotificationService.createTenantNotification(
                tenantId, toOwnerUserId, row(
                        "notificationType", "customer_transferred",
                        "title", "客户已转移给你",
                        "content", "客户已转移给你：" + customer.getName() + "，原因=" + reason,
                        "sourceType", "customer",
                        "sourceId", customer.getId()
                )));
    }

    /**
     * 领取未分配客户，只有客户池中的客户才能被当前成员接手并写入负责人历史。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> claimUnassignedTenantCustomer(Long tenantId, Long actorUserId, Long customerId) {
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadUnassignedTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        ensureAssignableTenantMember(tenantId, actorUserId);
        Long fromOwnerUserId = customer.getOwnerUserId();
        customer.assignOwner(actorUserId);
        updateTenantCustomerWithinTenant(customerMapper, tenantId, customer);
        requireCustomerOwnerHistoryMapper().insert(new CustomerOwnerHistory(null, tenantId, customerId,
                fromOwnerUserId, actorUserId, actorUserId, "客户池领取"));
        writeTenantAuditLog(tenantId, actorUserId, "customer.claimed",
                "客户 " + customerId + " 从客户池领取，负责人=" + actorUserId);
        return customerRow(customer);
    }

    /**
     * 自动化规则调整客户生命周期，仅允许写入服务端白名单阶段并保留生命周期历史。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> changeCustomerLifecycleByAutomation(Long tenantId, Long actorUserId,
                                                                   Long customerId, String lifecycleStage) {
        String normalizedStage = normalizeAutomationLifecycleStage(lifecycleStage);
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        String previousStage = customer.getLifecycleStage();
        if (previousStage == null ? normalizedStage == null : previousStage.equals(normalizedStage)) {
            return row("changedCount", 0, "skippedCount", 1, "customerId", customerId,
                    "lifecycleStage", normalizedStage);
        }
        customer.updateLifecycleStage(normalizedStage);
        updateTenantCustomerWithinTenant(customerMapper, tenantId, customer);
        recordCustomerLifecycleHistoryIfChanged(tenantId, actorUserId, customerId,
                previousStage, normalizedStage, "自动化规则调整客户生命周期");
        writeTenantAuditLog(tenantId, actorUserId, "customer.lifecycle_automated",
                "自动化调整客户 " + customerId + " 生命周期为 " + normalizedStage);
        return row("changedCount", 1, "skippedCount", 0, "customerId", customerId,
                "lifecycleStage", normalizedStage);
    }

    /**
     * 自动化规则分配客户负责人，负责人必须是当前租户可用成员，变化时写入交接历史。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> assignCustomerOwnerByAutomation(Long tenantId, Long actorUserId,
                                                               Long customerId, Long ownerUserId) {
        ensureAssignableTenantMember(tenantId, ownerUserId);
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        Long previousOwnerUserId = customer.getOwnerUserId();
        if (previousOwnerUserId == null ? ownerUserId == null : previousOwnerUserId.equals(ownerUserId)) {
            return row("changedCount", 0, "skippedCount", 1, "customerId", customerId,
                    "ownerUserId", ownerUserId);
        }
        customer.assignOwner(ownerUserId);
        updateTenantCustomerWithinTenant(customerMapper, tenantId, customer);
        requireCustomerOwnerHistoryMapper().insert(new CustomerOwnerHistory(null, tenantId, customerId,
                previousOwnerUserId, ownerUserId, actorUserId, "自动化规则分配客户负责人"));
        writeTenantAuditLog(tenantId, actorUserId, "customer.owner_automated",
                "自动化分配客户 " + customerId + " 负责人=" + ownerUserId);
        return row("changedCount", 1, "skippedCount", 0, "customerId", customerId,
                "ownerUserId", ownerUserId);
    }

    /**
     * 删除当前租户内直接新增客户，来源线索客户保留以避免破坏线索转化追溯链路。
     */
    public Map<String, Object> deleteTenantCustomer(Long tenantId, Long actorUserId, Long customerId) {
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        if (customer.getSourceLeadId() != null) {
            throw new IllegalStateException("来源线索客户不允许直接删除");
        }
        deleteTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        writeTenantAuditLog(tenantId, actorUserId, "customer.deleted", "客户 " + customerId + " 已删除");
        return row("customerId", customerId, "tenantId", tenantId, "deleted", true);
    }

    /**
     * 按当前租户和客户编号读取客户，确保客户命令不能读取或修改其他企业客户资料。
     */
    private Customer loadTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(tenantScope(tenantId).customerQuery()
                .eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 按客户池语义读取未分配客户，已分配客户不能通过领取入口重复抢占。
     */
    private Customer loadUnassignedTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId,
                                                             Long customerId) {
        Customer customer = customerMapper.selectOne(tenantScope(tenantId).customerQuery()
                .eq("id", customerId)
                .isNull("owner_user_id"));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在、已分配或不属于当前企业");
        }
        return customer;
    }

    /**
     * 按当前租户和客户编号执行客户更新，避免前置读取后最终写入退化为只按主键更新。
     */
    private void updateTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Customer customer) {
        int updated = customerMapper.update(customer, new UpdateWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customer.getId())
                .eq("concurrency_version", customer.getConcurrencyVersion())
                .setSql("concurrency_version = concurrency_version + 1"));
        if (updated != 1) {
            throw new ConcurrentModificationException("customer", customer.getId());
        }
    }

    /**
     * 按当前租户和客户编号执行客户删除，确保删除动作与读取动作使用同一个租户边界。
     */
    private void deleteTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        customerMapper.delete(tenantScope(tenantId).customerQuery().eq("id", customerId));
    }

    /**
     * 在 CRM 写入客户相关数据前执行套餐容量校验，避免业务入口绕过套餐权益限制。
     */
    private void ensureCustomerCapacity(Long tenantId) {
        CommercialLimitGuardService limitGuardService = commercialLimitGuardServiceProvider == null
                ? null : commercialLimitGuardServiceProvider.getIfAvailable();
        if (limitGuardService != null) {
            limitGuardService.assertQuotaAvailable(tenantId, "customer.create", 1L);
        }
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureCustomerCapacity(tenantId);
        }
    }

    /**
     * 校验客户负责人必须是当前租户内 active 成员，避免把业务数据分配给停用或外部账号。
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
     * 记录客户负责人变更历史，只有负责人实际变化时才写入，避免普通资料编辑污染时间线。
     */
    private void recordCustomerOwnerHistoryIfChanged(Long tenantId, Long actorUserId, Long customerId,
                                                     Long fromOwnerUserId, Long toOwnerUserId) {
        if (fromOwnerUserId == null ? toOwnerUserId == null : fromOwnerUserId.equals(toOwnerUserId)) {
            return;
        }
        requireCustomerOwnerHistoryMapper().insert(new CustomerOwnerHistory(null, tenantId, customerId,
                fromOwnerUserId, toOwnerUserId, actorUserId));
    }

    /**
     * 记录客户生命周期手动变化历史，只有阶段实际变化时才进入时间线和审计。
     */
    private void recordCustomerLifecycleHistoryIfChanged(Long tenantId, Long actorUserId, Long customerId,
                                                         String fromStage, String toStage) {
        recordCustomerLifecycleHistoryIfChanged(tenantId, actorUserId, customerId, fromStage, toStage,
                "手动调整客户生命周期");
    }

    /**
     * 按指定原因记录客户生命周期变化，自动化和手动调整共用同一历史表。
     */
    private void recordCustomerLifecycleHistoryIfChanged(Long tenantId, Long actorUserId, Long customerId,
                                                         String fromStage, String toStage, String changeReason) {
        if (fromStage == null ? toStage == null : fromStage.equals(toStage)) {
            return;
        }
        if (customerLifecycleHistoryMapper == null) {
            return;
        }
        customerLifecycleHistoryMapper.insert(new CustomerLifecycleHistory(null, tenantId, customerId,
                normalizeLifecycleStageForHistory(fromStage), normalizeLifecycleStageForHistory(toStage),
                actorUserId, changeReason));
    }

    /**
     * 判断当前角色是否为普通成员，只有管理员、主管或企业所有者可做跨负责人交接。
     */
    private boolean isTenantMemberRole(String roleCode) {
        return roleCode == null || "member".equals(roleCode);
    }

    /**
     * 记录客户评分变化历史，只有服务端重新计算后分数发生变化才写入，避免无效编辑污染时间线。
     */
    private void recordCustomerScoreHistoryIfChanged(Long tenantId, Long actorUserId, Customer customer,
                                                     int oldScore, String oldLevel, String changeReason) {
        if (customerScoreHistoryMapper == null) {
            return;
        }
        int newScore = currentCustomerScore(customer);
        if (oldScore == newScore) {
            return;
        }
        customerScoreHistoryMapper.insert(new CustomerScoreHistory(null, tenantId, customer.getId(),
                oldScore, newScore, oldLevel, customerScoreLevel(newScore), changeReason, actorUserId));
    }

    /**
     * 生成客户评分变化原因，当前客户命令入口先记录优先级调整，后续可扩展为权重、商机和跟进触发。
     */
    private String customerScoreChangeReason(String previousPriority, String currentPriority) {
        if (previousPriority == null ? currentPriority != null : !previousPriority.equals(currentPriority)) {
            return "客户优先级调整";
        }
        return "客户过程数据变化";
    }

    /**
     * 将客户实体转换为租户 CRM 列表字段，保留旧控制台入口返回字段兼容前端。
     */
    private Map<String, Object> customerRow(Customer customer) {
        UserAccount ownerAccount = loadUserAccount(customer.getOwnerUserId());
        Map<String, Object> activity = customerActivitySummary(customer);
        long openOpportunityAmountCent = customerOpenOpportunityAmountCent(customer);
        int customerScore = customerScore(customer, safeLong(activity.get("unfollowedDays")), openOpportunityAmountCent);
        return row(
                "id", customer.getId(),
                "tenantId", customer.getTenantId(),
                "customerNo", customer.getCustomerNo(),
                "name", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(),
                "owner", ownerAccount == null ? "用户-" + customer.getOwnerUserId() : ownerAccount.getName(),
                "sourceLeadId", customer.getSourceLeadId(),
                "contactName", customer.getContactName(),
                "priority", customerPriority(customer),
                "priorityName", customerPriorityName(customerPriority(customer)),
                "industry", customer.getIndustry(),
                "region", customer.getRegion(),
                "companySize", customer.getCompanySize(),
                "customerType", customer.getCustomerType(),
                "lifecycleStage", customer.getLifecycleStage(),
                "source", customer.getSource(),
                "lastDealAt", customer.getLastDealAt(),
                "healthStatus", customer.getHealthStatus(),
                "createdAt", customer.getCreatedAt(),
                "concurrencyVersion", customer.getConcurrencyVersion(),
                "lastFollowAt", activity.get("lastFollowAt"),
                "unfollowedDays", activity.get("unfollowedDays"),
                "activityStatus", activity.get("activityStatus"),
                "activityStatusName", activity.get("activityStatusName"),
                "customerScore", customerScore,
                "customerScoreLevel", customerScoreLevel(customerScore),
                "customerScoreFactors", customerScoreFactors(customer, safeLong(activity.get("unfollowedDays")),
                        openOpportunityAmountCent)
        );
    }

    /**
     * 汇总客户最近跟进状态，长期未跟进阈值由租户设置决定，避免所有企业固定 30 天口径。
     */
    private Map<String, Object> customerActivitySummary(Customer customer) {
        LocalDateTime lastFollowAt = latestCompletedCustomerFollowAt(customer);
        LocalDateTime baseline = lastFollowAt == null ? customer.getCreatedAt() : lastFollowAt;
        Long unfollowedDays = baseline == null ? null : ChronoUnit.DAYS.between(baseline.toLocalDate(), LocalDate.now());
        String status = customerActivityStatus(lastFollowAt, unfollowedDays, staleCustomerThresholdDays(customer.getTenantId()));
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", unfollowedDays,
                "activityStatus", status,
                "activityStatusName", customerActivityStatusName(status)
        );
    }

    /**
     * 查询当前客户最近一次已完成跟进，所有条件都绑定租户和客户编号，避免跨租户或跨客户数据混入列表。
     */
    private LocalDateTime latestCompletedCustomerFollowAt(Customer customer) {
        if (followTaskMapper == null || customer.getId() == null) {
            return null;
        }
        List<FollowTask> tasks = followTaskMapper.selectList(tenantScope(customer.getTenantId()).followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customer.getId())
                .eq("status", "completed")
                .orderByDesc("completed_at"));
        if (tasks == null) {
            return null;
        }
        for (FollowTask task : tasks) {
            if (isCompletedCurrentCustomerFollowTask(task, customer.getTenantId(), customer.getId())) {
                return task.getCompletedAt();
            }
        }
        return null;
    }

    /**
     * 对 Mapper 返回结果做防御校验，避免异常数据把其他租户、其他客户或未完成任务混入客户评分。
     */
    private boolean isCompletedCurrentCustomerFollowTask(FollowTask task, Long tenantId, Long customerId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "customer".equals(task.getSourceType())
                && customerId.equals(task.getSourceId())
                && "completed".equals(task.getStatus())
                && task.getCompletedAt() != null;
    }

    /**
     * 汇总客户当前推进中商机金额，客户评分使用当前租户和客户编号双重条件避免串数。
     */
    private long customerOpenOpportunityAmountCent(Customer customer) {
        if (opportunityMapper == null || customer.getId() == null) {
            return 0L;
        }
        List<Opportunity> opportunities = opportunityMapper.selectList(tenantScope(customer.getTenantId())
                .opportunityQuery()
                .eq("customer_id", customer.getId())
                .eq("status", "open"));
        if (opportunities == null) {
            return 0L;
        }
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if (isCurrentCustomerOpportunity(opportunity, customer.getTenantId(), customer.getId())
                    && "open".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 对商机查询结果做当前租户和当前客户防御校验，避免异常 Mapper 返回影响客户评分。
     */
    private boolean isCurrentCustomerOpportunity(Opportunity opportunity, Long tenantId, Long customerId) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && customerId.equals(opportunity.getCustomerId());
    }

    /**
     * 计算客户评分，优先级决定基础分，未跟进天数和推进中商机金额用于上调处理优先级。
     */
    private int customerScore(Customer customer, long unfollowedDays, long openOpportunityAmountCent) {
        TenantCrmSetting setting = loadTenantCrmSetting(customer.getTenantId());
        int priorityWeight = safeCustomerPriorityScoreWeight(setting);
        int unfollowedWeight = safeCustomerUnfollowedScoreWeight(setting);
        int opportunityWeight = safeCustomerOpportunityScoreWeight(setting);
        int score;
        String priority = customerPriority(customer);
        if ("vip".equals(priority)) {
            score = priorityWeight;
        } else if ("high".equals(priority)) {
            score = Math.round(priorityWeight * 0.7f);
        } else {
            score = Math.round(priorityWeight * 0.3f);
        }
        score += (int) Math.min(Math.max(unfollowedDays, 0L), unfollowedWeight);
        score += (int) Math.min(openOpportunityAmountCent / 10000L, opportunityWeight);
        return Math.min(score, 100);
    }

    /**
     * 拆解客户评分构成，所有因素均来自服务端当前租户客户数据，前端只负责展示解释。
     */
    private List<Map<String, Object>> customerScoreFactors(Customer customer, long unfollowedDays,
                                                          long openOpportunityAmountCent) {
        TenantCrmSetting setting = loadTenantCrmSetting(customer.getTenantId());
        int priorityWeight = safeCustomerPriorityScoreWeight(setting);
        int unfollowedWeight = safeCustomerUnfollowedScoreWeight(setting);
        int opportunityWeight = safeCustomerOpportunityScoreWeight(setting);
        String priority = customerPriority(customer);
        int priorityScore;
        if ("vip".equals(priority)) {
            priorityScore = priorityWeight;
        } else if ("high".equals(priority)) {
            priorityScore = Math.round(priorityWeight * 0.7f);
        } else {
            priorityScore = Math.round(priorityWeight * 0.3f);
        }
        int unfollowedScore = (int) Math.min(Math.max(unfollowedDays, 0L), unfollowedWeight);
        int opportunityScore = (int) Math.min(openOpportunityAmountCent / 10000L, opportunityWeight);
        List<Map<String, Object>> factors = new ArrayList<>();
        factors.add(row("code", "priority", "label", customerPriorityName(priority),
                "score", priorityScore, "detail", "客户优先级权重贡献"));
        factors.add(row("code", "unfollowed_days", "label", "未跟进天数",
                "score", unfollowedScore, "detail", "已 " + Math.max(unfollowedDays, 0L) + " 天未跟进"));
        factors.add(row("code", "open_opportunity_amount", "label", "推进中商机金额",
                "score", opportunityScore, "detail", "推进中商机金额=" + openOpportunityAmountCent + "分"));
        return factors;
    }

    /**
     * 基于当前服务端可见数据计算客户当前评分，评分历史记录不接收前端传入的分数。
     */
    private int currentCustomerScore(Customer customer) {
        Map<String, Object> activity = customerActivitySummary(customer);
        return customerScore(customer, safeLong(activity.get("unfollowedDays")),
                customerOpenOpportunityAmountCent(customer));
    }

    /**
     * 将客户评分转换为销售可理解的处理等级，前端可直接展示而不重复实现评分规则。
     */
    private String customerScoreLevel(int score) {
        if (score >= 85) {
            return "高价值";
        }
        if (score >= 60) {
            return "重点关注";
        }
        if (score >= 30) {
            return "跟进培育";
        }
        return "普通维护";
    }

    /**
     * 读取长期未跟进客户阈值，设置缺失或 Mapper 不可用时保持 30 天默认口径。
     */
    private int staleCustomerThresholdDays(Long tenantId) {
        TenantCrmSetting setting = loadTenantCrmSetting(tenantId);
        return setting.getStaleCustomerDays() == null ? DEFAULT_STALE_CUSTOMER_DAYS : setting.getStaleCustomerDays();
    }

    /**
     * 读取租户 CRM 设置，数据库不可用时返回内存默认对象，避免客户命令因配置表缺失中断。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        if (tenantCrmSettingMapper == null) {
            return defaultTenantCrmSetting(tenantId);
        }
        try {
            TenantCrmSetting setting = tenantCrmSettingMapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
            return setting == null ? defaultTenantCrmSetting(tenantId) : setting;
        } catch (RuntimeException ex) {
            log.warn("租户CRM设置读取失败，已回落默认配置: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
            return defaultTenantCrmSetting(tenantId);
        }
    }

    /**
     * 构造租户 CRM 设置默认值，客户命令使用与工作台一致的默认评分权重。
     */
    private TenantCrmSetting defaultTenantCrmSetting(Long tenantId) {
        return new TenantCrmSetting(null, tenantId, DEFAULT_STALE_CUSTOMER_DAYS, 0L,
                DEFAULT_DUE_SOON_TASK_HOURS, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS,
                DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT, DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT, null);
    }

    /**
     * 读取客户优先级评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerPriorityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerPriorityScoreWeight() == null
                ? DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT
                : setting.getCustomerPriorityScoreWeight();
    }

    /**
     * 读取客户未跟进评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerUnfollowedScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerUnfollowedScoreWeight() == null
                ? DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT
                : setting.getCustomerUnfollowedScoreWeight();
    }

    /**
     * 读取客户商机金额评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerOpportunityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerOpportunityScoreWeight() == null
                ? DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT
                : setting.getCustomerOpportunityScoreWeight();
    }

    /**
     * 按最近跟进天数归类客户活跃度，阈值来自租户设置，无跟进记录单独暴露录入缺口。
     */
    private String customerActivityStatus(LocalDateTime lastFollowAt, Long unfollowedDays, int staleCustomerThresholdDays) {
        if (lastFollowAt == null) {
            return "none";
        }
        if (unfollowedDays != null && unfollowedDays >= staleCustomerThresholdDays) {
            return "stale";
        }
        return "recent";
    }

    /**
     * 将客户活跃度状态转换为前端可直接展示的中文文案。
     */
    private String customerActivityStatusName(String status) {
        if ("recent".equals(status)) {
            return "近期跟进";
        }
        if ("stale".equals(status)) {
            return "长期未跟进";
        }
        return "暂无跟进";
    }

    /**
     * 规范化客户优先级，空值默认普通，避免旧前端未传字段导致客户创建失败。
     */
    private String normalizeCustomerPriority(Object value) {
        String priority = optionalString(value);
        if (priority == null) {
            return "normal";
        }
        if ("normal".equals(priority) || "high".equals(priority) || "vip".equals(priority)) {
            return priority;
        }
        throw new IllegalArgumentException("客户优先级只能是 normal、high 或 vip");
    }

    /**
     * 返回客户当前优先级，历史数据为空时按普通客户处理。
     */
    private String customerPriority(Customer customer) {
        String priority = optionalString(customer.getPriority());
        return priority == null ? "normal" : priority;
    }

    /**
     * 将客户优先级转换为中文展示名，列表、详情和命令结果复用同一口径。
     */
    private String customerPriorityName(String priority) {
        if ("vip".equals(priority)) {
            return "重点客户";
        }
        if ("high".equals(priority)) {
            return "高优先级";
        }
        return "普通客户";
    }

    /**
     * 生命周期历史允许旧值为空，统一标记为未设置便于时间线展示。
     */
    private String normalizeLifecycleStageForHistory(String stage) {
        return stage == null ? "unset" : stage;
    }

    /**
     * 校验自动化允许写入的客户生命周期阶段，避免规则配置写入任意脏值。
     */
    private String normalizeAutomationLifecycleStage(String stage) {
        String value = optionalString(stage);
        if ("prospect".equals(value) || "active".equals(value) || "dormant".equals(value)
                || "risk".equals(value) || "won".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("客户生命周期阶段无效");
    }

    /**
     * 从请求体读取客户画像字段，空白值统一按未填写处理，时间字段只接受 ISO 本地时间格式。
     */
    private CustomerProfileInput customerProfileInput(Map<String, Object> body) {
        return new CustomerProfileInput(
                optionalString(body.get("industry")),
                optionalString(body.get("region")),
                optionalString(body.get("companySize")),
                optionalString(body.get("customerType")),
                optionalString(body.get("lifecycleStage")),
                optionalString(body.get("source")),
                optionalDateTime(body.get("lastDealAt"), "最近成交时间格式无效"),
                optionalString(body.get("healthStatus"))
        );
    }

    /**
     * 读取可选时间参数，前端日期时间选择器提交空值时落库为 null。
     */
    private LocalDateTime optionalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 获取客户 Mapper，客户命令必须真实读写客户表。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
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
     * 获取客户负责人历史 Mapper，负责人变化必须结构化留痕。
     */
    private CustomerOwnerHistoryMapper requireCustomerOwnerHistoryMapper() {
        if (customerOwnerHistoryMapper == null) {
            throw new IllegalStateException("客户负责人历史组件不可用");
        }
        return customerOwnerHistoryMapper;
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
     * 执行字段必填规则，规则服务缺失时保持旧部署兼容。
     */
    private void validateFieldRules(Long tenantId, String objectType, String status, String stage,
                                    String roleCode, Map<String, Object> body) {
        if (tenantFieldRuleService != null) {
            tenantFieldRuleService.validateRequiredFields(tenantId, objectType, status, stage, roleCode, body);
        }
    }

    /**
     * 生成业务对象编号，编号服务缺失时保持旧测试场景兼容，真实 Spring 环境会注入编号服务。
     */
    private String nextBusinessNumber(Long tenantId, String objectType) {
        if (tenantNumberingRuleService == null) {
            return null;
        }
        return tenantNumberingRuleService.nextNumber(tenantId, objectType, LocalDate.now());
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取必填文本参数，统一处理空白值并返回稳定业务错误。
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
     * 读取可选数字参数，未传值时使用服务端默认编号，避免前端必须传入当前操作者编号。
     */
    private Long optionalLongValue(Object value, Long defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return longValue(value, "编号格式无效");
    }

    /**
     * 安全读取 long 派生值，客户评分中缺失的未跟进天数按 0 处理。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 安全读取商机金额，空金额按 0 处理，避免评分计算因历史数据缺失中断。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent();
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

    /**
     * 客户画像输入值对象，避免创建和编辑路径重复解析同一组字段。
     */
    private static class CustomerProfileInput {
        private final String industry;
        private final String region;
        private final String companySize;
        private final String customerType;
        private final String lifecycleStage;
        private final String source;
        private final LocalDateTime lastDealAt;
        private final String healthStatus;

        private CustomerProfileInput(String industry, String region, String companySize, String customerType,
                                     String lifecycleStage, String source, LocalDateTime lastDealAt,
                                     String healthStatus) {
            this.industry = industry;
            this.region = region;
            this.companySize = companySize;
            this.customerType = customerType;
            this.lifecycleStage = lifecycleStage;
            this.source = source;
            this.lastDealAt = lastDealAt;
            this.healthStatus = healthStatus;
        }
    }
}
