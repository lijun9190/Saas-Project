package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台租户列表查询服务，负责租户列表聚合、套餐用量展示和脱敏查看审计。
 */
@Service
public class PlatformTenantListQueryService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final List<Map<String, Object>> demoTenants;

    /**
     * 注入租户、套餐、订阅、客户和审计依赖，真实 Mapper 缺失时保留演示数据兜底。
     */
    @Autowired
    public PlatformTenantListQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                          ObjectProvider<TenantMapper> tenantMapperProvider,
                                          ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                          ObjectProvider<CustomerMapper> customerMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(planMapperProvider, tenantMapperProvider, subscriptionMapperProvider, customerMapperProvider,
                auditLogMapperProvider, new ArrayList<>());
    }

    /**
     * 直接构造时传入演示租户兜底列表，兼容控制台服务单元测试直接 new 的场景。
     */
    public PlatformTenantListQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                          ObjectProvider<TenantMapper> tenantMapperProvider,
                                          ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                          ObjectProvider<CustomerMapper> customerMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                          List<Map<String, Object>> demoTenants) {
        this.planMapperProvider = planMapperProvider;
        this.tenantMapperProvider = tenantMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.demoTenants = demoTenants == null ? new ArrayList<>() : demoTenants;
    }

    /**
     * 查询平台租户列表，平台运营可跨租户查看但必须通过平台权限校验。
     */
    public List<Map<String, Object>> platformTenants() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper != null) {
            List<Tenant> persistedTenants = tenantMapper.selectList(new QueryWrapper<Tenant>().orderByDesc("created_at"));
            if (persistedTenants != null && !persistedTenants.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Tenant tenant : persistedTenants) {
                    rows.add(platformTenantRow(tenant));
                }
                return rows;
            }
        }
        return new ArrayList<>(demoTenants);
    }

    /**
     * 查询平台租户列表并写入脱敏查看审计，只记录数量和状态分布，避免租户名称进入审计详情。
     */
    public List<Map<String, Object>> platformTenants(Long actorUserId) {
        List<Map<String, Object>> rows = platformTenants();
        writePlatformAuditLog(actorUserId, "platform.tenant_list_viewed",
                "平台查看租户列表，" + platformTenantListAuditSummary(rows));
        return rows;
    }

    /**
     * 将真实租户记录转换为平台租户列表字段，并聚合当前订阅和客户用量。
     */
    public Map<String, Object> platformTenantRow(Tenant tenant) {
        Subscription subscription = loadActiveSubscription(tenant.getId());
        Plan plan = loadPlan(subscription);
        String planCode = subscription == null ? "free" : subscription.getPlanCode();
        int customerLimit = plan == null ? 20 : plan.getCustomerLimit();
        return row(
                "tenantId", tenant.getId(),
                "name", tenant.getName(),
                "planCode", planCode,
                "planName", plan == null ? "免费版" : plan.getName(),
                "status", tenant.getStatus(),
                "statusReason", tenant.getStatusReason(),
                "usage", countCustomers(tenant.getId()) + "/" + customerLimit
        );
    }

    /**
     * 汇总平台租户列表审计摘要，仅保留枚举和数量，避免跨租户列表中的企业名称、联系人或订单信息被写入审计。
     */
    private String platformTenantListAuditSummary(List<Map<String, Object>> rows) {
        int count = rows == null ? 0 : rows.size();
        long activeCount = 0;
        long inactiveCount = 0;
        long paidPlanCount = 0;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String status = optionalString(row.get("status"));
                if ("active".equals(status)) {
                    activeCount++;
                } else if ("inactive".equals(status)) {
                    inactiveCount++;
                }
                String planCode = optionalString(row.get("planCode"));
                if (planCode != null && !"free".equals(planCode)) {
                    paidPlanCount++;
                }
            }
        }
        return "count=" + count
                + "，activeCount=" + activeCount
                + "，inactiveCount=" + inactiveCount
                + "，paidPlanCount=" + paidPlanCount;
    }

    /**
     * 查询当前租户的生效订阅，套餐摘要以这条记录为准。
     */
    private Subscription loadActiveSubscription(Long tenantId) {
        SubscriptionMapper subscriptionMapper = subscriptionMapperProvider.getIfAvailable();
        if (subscriptionMapper == null) {
            return null;
        }
        return subscriptionMapper.selectOne(new QueryWrapper<Subscription>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
    }

    /**
     * 根据订阅套餐编码查询套餐权益，用于展示客户容量等额度。
     */
    private Plan loadPlan(Subscription subscription) {
        if (subscription == null) {
            return null;
        }
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            return null;
        }
        return planMapper.selectById(subscription.getPlanCode());
    }

    /**
     * 统计当前租户客户数量，用于展示套餐客户容量使用情况。
     */
    private Long countCustomers(Long tenantId) {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            return 0L;
        }
        return customerMapper.selectCount(new QueryWrapper<com.aicode.saas.module.crm.model.Customer>()
                .eq("tenant_id", tenantId));
    }

    /**
     * 写入平台侧关键操作审计日志，平台操作不绑定单一租户但必须保留操作者。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
    }

    /**
     * 将可选字段转为字符串，空字符串按空值处理，便于审计摘要统计。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
