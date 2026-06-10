package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户公海服务，负责客户进入公海、领取和超期待回收的站内规则闭环。
 */
@Service
public class TenantCustomerPoolService {
    private static final int DEFAULT_CLAIM_LIMIT = 50;
    private static final int DEFAULT_PUBLIC_POOL_RECYCLE_DAYS = 15;
    private static final int DEFAULT_PUBLIC_POOL_RETAIN_DAYS = 7;
    private static final int DEFAULT_PUBLIC_POOL_OWNER_PROTECT_DAYS = 30;

    private final CustomerMapper customerMapper;
    private final TenantMemberMapper tenantMemberMapper;
    private final CustomerOwnerHistoryMapper customerOwnerHistoryMapper;
    private final AuditLogMapper auditLogMapper;
    private TenantBusinessRuleConfigService tenantBusinessRuleConfigService;

    /**
     * 注入客户池服务依赖，所有写入都复用当前租户边界和负责人历史。
     */
    public TenantCustomerPoolService(CustomerMapper customerMapper,
                                     TenantMemberMapper tenantMemberMapper,
                                     CustomerOwnerHistoryMapper customerOwnerHistoryMapper,
                                     AuditLogMapper auditLogMapper) {
        this.customerMapper = customerMapper;
        this.tenantMemberMapper = tenantMemberMapper;
        this.customerOwnerHistoryMapper = customerOwnerHistoryMapper;
        this.auditLogMapper = auditLogMapper;
    }

    /**
     * 注入租户业务规则服务，客户池自动回收天数从当前租户配置读取。
     */
    @Autowired(required = false)
    public void setTenantBusinessRuleConfigService(TenantBusinessRuleConfigService tenantBusinessRuleConfigService) {
        this.tenantBusinessRuleConfigService = tenantBusinessRuleConfigService;
    }

    /**
     * 将当前租户客户放入公海，清空负责人并记录回收原因，避免归属争议无据可查。
     */
    public Map<String, Object> enterPublicPool(Long tenantId, Long actorUserId, Long customerId, String reason) {
        ensureActiveTenantMember(tenantId, actorUserId);
        Customer customer = loadTenantCustomer(tenantId, customerId);
        Long previousOwnerUserId = customer.getOwnerUserId();
        String normalizedReason = safeReason(reason);
        if (previousOwnerUserId == null) {
            return row("changedCount", 0, "customerId", customerId, "poolStatus", "public_pool",
                    "poolReason", normalizedReason);
        }
        LocalDateTime retainUntil = LocalDateTime.now().plusDays(publicPoolRetainDays(tenantId));
        customer.enterPublicPool(normalizedReason, retainUntil);
        updateTenantCustomer(tenantId, customer);
        customerOwnerHistoryMapper.insert(new CustomerOwnerHistory(null, tenantId, customerId,
                previousOwnerUserId, null, actorUserId, publicPoolReason(normalizedReason)));
        writeAuditLog(tenantId, actorUserId, "customer.public_pool_entered", customerId,
                "客户 " + customerId + " 已进入公海，原因=" + normalizedReason);
        return row("changedCount", 1, "customerId", customerId, "poolStatus", "public_pool",
                "poolReason", normalizedReason, "retainUntil", retainUntil,
                "previousOwnerUserId", previousOwnerUserId);
    }

    /**
     * 从公海领取客户，领取人必须是当前租户可用成员且未超过站内领取上限。
     */
    public Map<String, Object> claimPublicCustomer(Long tenantId, Long actorUserId, Long customerId) {
        ensureActiveTenantMember(tenantId, actorUserId);
        ensureClaimLimitAvailable(tenantId, actorUserId);
        Customer customer = loadPublicCustomer(tenantId, customerId);
        if (isProtectedHistoricalOwner(tenantId, customerId, actorUserId)) {
            String reviewRemark = "历史负责人保护期内重新领取，需经理复核";
            customer.markPublicPoolReviewPending("历史负责人保护", reviewRemark);
            updateTenantCustomer(tenantId, customer);
            writeAuditLog(tenantId, actorUserId, "customer.public_pool_claim_review_pending", customerId,
                    "客户 " + customerId + " 触发历史负责人保护，领取人=" + actorUserId);
            return row("changedCount", 0, "customerId", customerId, "poolStatus", "review_pending",
                    "reviewStatus", "pending", "reviewRequired", true, "ownerUserId", null);
        }
        customer.claimPublicPool(actorUserId);
        updateTenantCustomer(tenantId, customer);
        customerOwnerHistoryMapper.insert(new CustomerOwnerHistory(null, tenantId, customerId,
                null, actorUserId, actorUserId, "客户公海领取"));
        writeAuditLog(tenantId, actorUserId, "customer.public_pool_claimed", customerId,
                "客户 " + customerId + " 已从公海领取，负责人=" + actorUserId);
        return row("changedCount", 1, "customerId", customerId, "poolStatus", "claimed",
                "ownerUserId", actorUserId);
    }

    /**
     * 标记长期未跟进的已分配客户为待回收，第一版只写站内状态和审计，不调用外部线索系统。
     */
    public Map<String, Object> markStaleCustomersPendingRecycle(Long tenantId, Long actorUserId, int staleDays) {
        ensureActiveTenantMember(tenantId, actorUserId);
        if (staleDays <= 0) {
            throw new IllegalArgumentException("超期天数必须大于 0");
        }
        LocalDateTime threshold = LocalDateTime.now().minusDays(staleDays);
        List<Customer> candidates = customerMapper.selectList(TenantScopedQueryFactory.forTenant(tenantId)
                .customerQuery()
                .isNotNull("owner_user_id"));
        List<Map<String, Object>> markedCustomers = new ArrayList<>();
        for (Customer customer : candidates) {
            if (!shouldMarkPendingRecycle(customer, threshold)) {
                continue;
            }
            String recycleReason = "长期未跟进 " + staleDays + " 天";
            LocalDateTime dueAt = LocalDateTime.now().plusDays(publicPoolRetainDays(tenantId));
            customer.markPublicPoolPendingRecycle(recycleReason, dueAt);
            updateTenantCustomer(tenantId, customer);
            writeAuditLog(tenantId, actorUserId, "customer.recycle_pending_marked", customer.getId(),
                    "客户 " + customer.getId() + " 超过 " + staleDays + " 天未跟进，已标记待回收");
            markedCustomers.add(row("customerId", customer.getId(), "ownerUserId", customer.getOwnerUserId(),
                    "recycleStatus", "pending_recycle", "poolReason", recycleReason, "dueAt", dueAt));
        }
        return row("markedCount", markedCustomers.size(), "staleDays", staleDays, "customers", markedCustomers);
    }

    /**
     * 按当前租户业务规则标记待回收客户，规则变更只影响后续执行结果。
     */
    public Map<String, Object> markStaleCustomersPendingRecycle(Long tenantId, Long actorUserId) {
        return markStaleCustomersPendingRecycle(tenantId, actorUserId, publicPoolRecycleDays(tenantId));
    }

    /**
     * 读取公海回收天数，规则服务缺失时回退平台默认值。
     */
    private int publicPoolRecycleDays(Long tenantId) {
        return intRule(tenantId, "public_pool_recycle_days", DEFAULT_PUBLIC_POOL_RECYCLE_DAYS);
    }

    /**
     * 读取公海保留天数，决定进入公海和待回收后的站内到期提醒时间。
     */
    private int publicPoolRetainDays(Long tenantId) {
        return intRule(tenantId, "public_pool_retain_days", DEFAULT_PUBLIC_POOL_RETAIN_DAYS);
    }

    /**
     * 读取公海领取上限，规则服务缺失时回退平台默认值。
     */
    private int publicPoolClaimLimit(Long tenantId) {
        return intRule(tenantId, "public_pool_claim_limit", DEFAULT_CLAIM_LIMIT);
    }

    /**
     * 读取历史负责人保护期，保护期内原负责人重新领取必须转经理复核。
     */
    private int publicPoolOwnerProtectDays(Long tenantId) {
        return intRule(tenantId, "public_pool_owner_protect_days", DEFAULT_PUBLIC_POOL_OWNER_PROTECT_DAYS);
    }

    /**
     * 统一读取数值型租户规则，避免客户池规则散落在多个默认常量分支中。
     */
    private int intRule(Long tenantId, String ruleKey, int defaultValue) {
        if (tenantBusinessRuleConfigService == null) {
            return defaultValue;
        }
        return tenantBusinessRuleConfigService.intValue(tenantId, ruleKey);
    }

    /**
     * 校验成员必须仍在当前租户启用，避免停用成员继续领取或回收客户。
     */
    private void ensureActiveTenantMember(Long tenantId, Long userId) {
        TenantMember member = tenantMemberMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId)
                .tenantMemberQuery()
                .eq("user_id", userId));
        if (member == null) {
            throw new IllegalArgumentException("成员不存在或不属于当前企业");
        }
        if (!"active".equals(member.getStatus())) {
            throw new IllegalStateException("成员已停用，不能执行客户公海动作");
        }
    }

    /**
     * 校验当前成员的站内领取上限，避免公海客户被单人一次性占用。
     */
    private void ensureClaimLimitAvailable(Long tenantId, Long actorUserId) {
        Long ownedCount = customerMapper.selectCount(TenantScopedQueryFactory.forTenant(tenantId)
                .customerQuery()
                .eq("owner_user_id", actorUserId));
        long count = ownedCount == null ? 0L : ownedCount;
        if (count >= publicPoolClaimLimit(tenantId)) {
            throw new IllegalStateException("当前成员已达到客户领取上限");
        }
    }

    /**
     * 按租户读取客户，公海写入不能只按主键命中其他租户数据。
     */
    private Customer loadTenantCustomer(Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId)
                .customerQuery()
                .eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 按公海语义读取未分配客户，已分配客户不能通过领取入口被抢占。
     */
    private Customer loadPublicCustomer(Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(TenantScopedQueryFactory.forTenant(tenantId)
                .customerQuery()
                .eq("id", customerId)
                .isNull("owner_user_id"));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在、已分配或不属于当前企业");
        }
        return customer;
    }

    /**
     * 以租户和客户双条件更新客户，防止前置读取后写入退化为跨租户主键更新。
     */
    private void updateTenantCustomer(Long tenantId, Customer customer) {
        customerMapper.update(null, new UpdateWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customer.getId())
                .set("owner_user_id", customer.getOwnerUserId())
                .set("lifecycle_stage", customer.getLifecycleStage())
                .set("public_pool_status", customer.getPublicPoolStatus())
                .set("public_pool_reason", customer.getPublicPoolReason())
                .set("public_pool_retain_until", customer.getPublicPoolRetainUntil())
                .set("public_pool_due_at", customer.getPublicPoolDueAt())
                .set("public_pool_review_status", customer.getPublicPoolReviewStatus())
                .set("public_pool_reviewed_by_user_id", customer.getPublicPoolReviewedByUserId())
                .set("public_pool_reviewed_at", customer.getPublicPoolReviewedAt())
                .set("public_pool_review_remark", customer.getPublicPoolReviewRemark()));
    }

    /**
     * 判断客户是否达到待回收条件，已是 risk 阶段的客户避免重复标记。
     */
    private boolean shouldMarkPendingRecycle(Customer customer, LocalDateTime threshold) {
        if ("risk".equals(customer.getLifecycleStage())) {
            return false;
        }
        LocalDateTime lastActivityAt = customer.getLastDealAt() == null ? customer.getCreatedAt() : customer.getLastDealAt();
        return lastActivityAt == null || lastActivityAt.isBefore(threshold);
    }

    /**
     * 判断领取人是否仍处于历史负责人保护期，防止客户刚入公海又被原负责人绕回。
     */
    private boolean isProtectedHistoricalOwner(Long tenantId, Long customerId, Long actorUserId) {
        int protectDays = publicPoolOwnerProtectDays(tenantId);
        if (protectDays <= 0) {
            return false;
        }
        LocalDateTime threshold = LocalDateTime.now().minusDays(protectDays);
        List<CustomerOwnerHistory> histories = customerOwnerHistoryMapper.selectList(
                TenantScopedQueryFactory.forTenant(tenantId)
                        .customerOwnerHistoryQuery(customerId)
                        .eq("from_owner_user_id", actorUserId));
        if (histories == null) {
            return false;
        }
        for (CustomerOwnerHistory history : histories) {
            if (history != null && history.getChangedAt() != null && history.getChangedAt().isAfter(threshold)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 写入客户池动作审计，保留对象类型和风险等级方便后续筛选。
     */
    private void writeAuditLog(Long tenantId, Long actorUserId, String action, Long customerId, String detail) {
        AuditLog auditLog = new AuditLog(null, tenantId, actorUserId, action, detail);
        auditLog.markObject("customer", customerId, "high");
        auditLogMapper.insert(auditLog);
    }

    /**
     * 规范化进入公海原因，空原因也保留稳定文案。
     */
    private String publicPoolReason(String reason) {
        return "客户进入公海：" + reason;
    }

    /**
     * 归一化原因字段，避免审计和历史出现空白说明。
     */
    private String safeReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            return "未填写";
        }
        return reason.trim();
    }

    /**
     * 构造返回给控制器和测试的稳定结构，避免每个方法重复创建 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
