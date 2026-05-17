package com.aicode.saas.service;

import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * SaaS MVP 领域服务，集中表达租户隔离、CRM 流转、套餐权益和支付幂等规则。
 */
public class SaasMvpService {
    private final AtomicLong idGenerator = new AtomicLong(0L);
    private final Map<Long, UserAccount> users = new LinkedHashMap<>();
    private final Map<Long, Tenant> tenants = new LinkedHashMap<>();
    private final Map<Long, TenantMember> members = new LinkedHashMap<>();
    private final Map<String, Plan> plans = new LinkedHashMap<>();
    private final Map<Long, Subscription> subscriptions = new LinkedHashMap<>();
    private final Map<Long, Lead> leads = new LinkedHashMap<>();
    private final Map<Long, Customer> customers = new LinkedHashMap<>();
    private final Map<Long, Order> orders = new LinkedHashMap<>();
    private final Map<String, Long> orderNoIndex = new HashMap<>();
    private final Set<String> processedPaymentTrades = new HashSet<>();
    private final List<AuditLog> auditLogs = new ArrayList<>();

    /**
     * 初始化领域服务并注册默认套餐，便于空库启动时具备基础商业化能力。
     */
    public SaasMvpService() {
        plans.put("free", new Plan("free", "免费版", 0, 3, 20, false, false));
        plans.put("basic", new Plan("basic", "基础版", 9900, 20, 500, true, false));
        plans.put("professional", new Plan("professional", "专业版", 29900, 100, 5000, true, true));
    }

    /**
     * 注册用户，密码仅保存模拟摘要，真实落库时应替换为 BCrypt 等安全哈希。
     */
    public UserAccount registerUser(String name, String email, String password) {
        requireText(name, "用户姓名不能为空");
        requireText(email, "邮箱不能为空");
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("密码长度不能少于 6 位");
        }
        String normalizedEmail = email.trim().toLowerCase();
        boolean exists = users.values().stream().anyMatch(user -> user.getEmail().equals(normalizedEmail));
        if (exists) {
            throw new IllegalStateException("邮箱已注册");
        }
        UserAccount user = new UserAccount(nextId(), name.trim(), normalizedEmail, "HASHED:" + password.length());
        users.put(user.getId(), user);
        audit(0L, user.getId(), "user.registered", "用户完成注册");
        return user;
    }

    /**
     * 创建企业租户，创建者自动成为超级管理员并绑定免费套餐。
     */
    public Tenant createTenant(Long ownerUserId, String name) {
        requireUser(ownerUserId);
        requireText(name, "企业名称不能为空");
        Tenant tenant = new Tenant(nextId(), name.trim());
        tenants.put(tenant.getId(), tenant);
        TenantMember owner = new TenantMember(nextId(), tenant.getId(), ownerUserId, "owner");
        members.put(owner.getId(), owner);
        subscriptions.put(tenant.getId(), new Subscription(nextId(), tenant.getId(), "free", "system_default"));
        audit(tenant.getId(), ownerUserId, "tenant.created", "创建企业空间");
        return tenant;
    }

    /**
     * 邀请成员加入企业，邀请人必须具备成员管理权限且套餐成员容量未超限。
     */
    public TenantMember inviteMember(Long tenantId, Long inviterUserId, Long inviteeUserId, String roleCode) {
        requirePermission(tenantId, inviterUserId, "member.manage");
        requireUser(inviteeUserId);
        if (!"owner".equals(roleCode) && !"admin".equals(roleCode) && !"member".equals(roleCode)) {
            throw new IllegalArgumentException("角色不存在");
        }
        ensureMemberLimit(tenantId);
        TenantMember member = new TenantMember(nextId(), tenantId, inviteeUserId, roleCode);
        members.put(member.getId(), member);
        audit(tenantId, inviterUserId, "member.invited", "邀请成员加入企业");
        return member;
    }

    /**
     * 查询企业成员，运营后台和企业管理页可用该结果展示成员与角色。
     */
    public List<TenantMember> listMembers(Long tenantId) {
        requireTenant(tenantId);
        return members.values().stream()
                .filter(member -> member.getTenantId().equals(tenantId))
                .collect(Collectors.toList());
    }

    /**
     * 新增销售线索，并在写入前校验租户成员权限和套餐客户容量。
     */
    public Lead createLead(Long tenantId, Long actorUserId, String name, String source, Long ownerUserId) {
        requireCrmWriteAccess(tenantId, actorUserId, ownerUserId);
        requireActiveMember(tenantId, ownerUserId);
        ensureCustomerLimit(tenantId);
        Lead lead = new Lead(nextId(), tenantId, name, source, ownerUserId);
        leads.put(lead.getId(), lead);
        audit(tenantId, actorUserId, "lead.created", "新增销售线索");
        return lead;
    }

    /**
     * 查询当前用户可见线索，管理员看全企业，普通成员只看自己负责的数据。
     */
    public List<Lead> visibleLeads(Long tenantId, Long userId) {
        TenantMember member = requireActiveMember(tenantId, userId);
        return leads.values().stream()
                .filter(lead -> lead.getTenantId().equals(tenantId))
                .filter(lead -> canManageCrm(member.getRoleCode()) || lead.getOwnerUserId().equals(userId))
                .collect(Collectors.toList());
    }

    /**
     * 将线索转化为客户，线索和客户都保留在同一租户边界内。
     */
    public Customer convertLeadToCustomer(Long tenantId, Long actorUserId, Long leadId, String contactName) {
        Lead lead = requireLeadInTenant(tenantId, leadId);
        requireCrmWriteAccess(tenantId, actorUserId, lead.getOwnerUserId());
        if ("converted".equals(lead.getStatus())) {
            throw new IllegalStateException("线索已转化");
        }
        Customer customer = new Customer(nextId(), tenantId, lead.getName(), lead.getOwnerUserId(), lead.getId(), contactName);
        customers.put(customer.getId(), customer);
        lead.markConverted(customer.getId());
        audit(tenantId, actorUserId, "lead.converted", "线索转化为客户");
        return customer;
    }

    /**
     * 创建套餐订单，订单金额从服务端套餐读取，避免客户端篡改价格。
     */
    public Order createOrder(Long tenantId, Long actorUserId, String planCode, String channel) {
        requirePermission(tenantId, actorUserId, "billing.manage");
        Plan plan = requirePlan(planCode);
        Order order = new Order(nextId(), tenantId, "SO" + System.currentTimeMillis() + idGenerator.get(), planCode, channel, plan.getPriceCent());
        orders.put(order.getId(), order);
        orderNoIndex.put(order.getOrderNo(), order.getId());
        audit(tenantId, actorUserId, "order.created", "创建套餐订单");
        return order;
    }

    /**
     * 处理微信或支付宝支付回调，用平台流水号保证重复通知不会重复开通。
     */
    public Order processPaymentCallback(String orderNo, String providerTradeNo, String paymentStatus) {
        requireText(providerTradeNo, "支付流水号不能为空");
        Long orderId = orderNoIndex.get(orderNo);
        if (orderId == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        Order order = orders.get(orderId);
        if (processedPaymentTrades.contains(providerTradeNo)) {
            return order;
        }
        processedPaymentTrades.add(providerTradeNo);
        if (!"paid".equals(paymentStatus)) {
            audit(order.getTenantId(), 0L, "payment.failed", "支付失败回调");
            return order;
        }
        order.markPaid(providerTradeNo);
        activateSubscription(order.getTenantId(), order.getPlanCode(), 0L, "payment", "支付成功开通订阅");
        return order;
    }

    /**
     * 运营后台手动开通或调整订阅，必须传入原因并写入审计日志。
     */
    public Subscription manualActivateSubscription(Long tenantId, Long operatorUserId, String planCode, String reason) {
        requireTenant(tenantId);
        requirePlan(planCode);
        requireText(reason, "手动调整原因不能为空");
        activateSubscription(tenantId, planCode, operatorUserId, "manual", reason);
        audit(tenantId, operatorUserId, "subscription.manual_adjusted", reason);
        return subscriptions.get(tenantId);
    }

    /**
     * 获取企业当前订阅，用于套餐权益判断和前端套餐状态展示。
     */
    public Subscription getSubscription(Long tenantId) {
        return subscriptions.get(tenantId);
    }

    /**
     * 获取线索详情，用于测试和详情页展示线索状态。
     */
    public Lead getLead(Long leadId) {
        return leads.get(leadId);
    }

    /**
     * 获取订单详情，用于支付结果页和运营后台订单查询。
     */
    public Order getOrder(Long orderId) {
        return orders.get(orderId);
    }

    /**
     * 查询租户审计日志，用于运营追踪和企业管理员自查。
     */
    public List<AuditLog> listAuditLogs(Long tenantId) {
        return auditLogs.stream()
                .filter(log -> log.getTenantId().equals(tenantId))
                .collect(Collectors.toList());
    }

    /**
     * 统计某类审计动作次数，用于验证支付回调等关键流程是否幂等。
     */
    public long countAuditAction(Long tenantId, String action) {
        return auditLogs.stream()
                .filter(log -> log.getTenantId().equals(tenantId))
                .filter(log -> log.getAction().equals(action))
                .count();
    }

    private Long nextId() {
        return idGenerator.incrementAndGet();
    }

    private void requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
    }

    private UserAccount requireUser(Long userId) {
        UserAccount user = users.get(userId);
        if (user == null || !"active".equals(user.getStatus())) {
            throw new IllegalArgumentException("用户不存在或已停用");
        }
        return user;
    }

    private Tenant requireTenant(Long tenantId) {
        Tenant tenant = tenants.get(tenantId);
        if (tenant == null || !"active".equals(tenant.getStatus())) {
            throw new IllegalArgumentException("企业不存在或已停用");
        }
        return tenant;
    }

    private Plan requirePlan(String planCode) {
        Plan plan = plans.get(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        return plan;
    }

    private TenantMember requireActiveMember(Long tenantId, Long userId) {
        requireTenant(tenantId);
        requireUser(userId);
        return members.values().stream()
                .filter(member -> member.getTenantId().equals(tenantId))
                .filter(member -> member.getUserId().equals(userId))
                .filter(member -> "active".equals(member.getStatus()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("用户不属于当前企业"));
    }

    private void requirePermission(Long tenantId, Long userId, String permission) {
        TenantMember member = requireActiveMember(tenantId, userId);
        if ("member.manage".equals(permission) && !canManageMember(member.getRoleCode())) {
            throw new IllegalStateException("权限不足");
        }
        if ("billing.manage".equals(permission) && !canManageBilling(member.getRoleCode())) {
            throw new IllegalStateException("权限不足");
        }
    }

    private void requireCrmWriteAccess(Long tenantId, Long actorUserId, Long ownerUserId) {
        TenantMember member = requireActiveMember(tenantId, actorUserId);
        if (canManageCrm(member.getRoleCode())) {
            return;
        }
        if ("member".equals(member.getRoleCode()) && actorUserId.equals(ownerUserId)) {
            return;
        }
        throw new IllegalStateException("权限不足");
    }

    private boolean canManageMember(String roleCode) {
        return "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    private boolean canManageBilling(String roleCode) {
        return "owner".equals(roleCode);
    }

    private boolean canManageCrm(String roleCode) {
        return "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    private void ensureMemberLimit(Long tenantId) {
        Plan plan = requirePlan(subscriptions.get(tenantId).getPlanCode());
        long activeCount = members.values().stream()
                .filter(member -> member.getTenantId().equals(tenantId))
                .filter(member -> "active".equals(member.getStatus()))
                .count();
        if (activeCount >= plan.getMemberLimit()) {
            throw new IllegalStateException("当前套餐成员容量不足");
        }
    }

    private void ensureCustomerLimit(Long tenantId) {
        Plan plan = requirePlan(subscriptions.get(tenantId).getPlanCode());
        long leadCount = leads.values().stream().filter(lead -> lead.getTenantId().equals(tenantId)).count();
        long customerCount = customers.values().stream().filter(customer -> customer.getTenantId().equals(tenantId)).count();
        if (leadCount + customerCount >= plan.getCustomerLimit()) {
            throw new IllegalStateException("当前套餐客户容量不足");
        }
    }

    private Lead requireLeadInTenant(Long tenantId, Long leadId) {
        Lead lead = leads.get(leadId);
        if (lead == null || !lead.getTenantId().equals(tenantId)) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        return lead;
    }

    private void activateSubscription(Long tenantId, String planCode, Long actorUserId, String source, String detail) {
        Subscription current = subscriptions.get(tenantId);
        Long subscriptionId = current == null ? nextId() : current.getId();
        subscriptions.put(tenantId, new Subscription(subscriptionId, tenantId, planCode, source));
        audit(tenantId, actorUserId, "subscription.activated", detail);
    }

    private void audit(Long tenantId, Long actorUserId, String action, String detail) {
        auditLogs.add(new AuditLog(nextId(), tenantId, actorUserId, action, detail));
    }
}
