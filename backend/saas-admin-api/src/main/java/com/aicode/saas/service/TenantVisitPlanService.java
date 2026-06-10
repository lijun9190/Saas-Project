package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户拜访计划服务，负责创建外勤拜访计划和查询移动端今日拜访清单。
 */
@Service
public class TenantVisitPlanService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantNumberingRuleService tenantNumberingRuleService;
    private TenantActivitySyncService tenantActivitySyncService;
    private TenantCustomerObjectAccessService customerObjectAccessService;

    /**
     * 注入拜访计划依赖，计划创建前必须校验客户属于当前租户和当前可见范围。
     */
    @Autowired
    public TenantVisitPlanService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                  ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                  ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入编号规则服务，用于拜访计划创建前生成租户内唯一拜访编号。
     */
    @Autowired(required = false)
    public void setTenantNumberingRuleService(TenantNumberingRuleService tenantNumberingRuleService) {
        this.tenantNumberingRuleService = tenantNumberingRuleService;
    }

    /**
     * 注入统一活动同步服务，拜访计划创建后进入活动日程。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 注入统一客户对象访问服务，拜访计划读写继承客户权限。
     */
    @Autowired(required = false)
    public void setCustomerObjectAccessService(TenantCustomerObjectAccessService customerObjectAccessService) {
        this.customerObjectAccessService = customerObjectAccessService;
    }

    /**
     * 创建拜访计划，负责人缺省时优先使用客户负责人，便于客户详情直接发起拜访。
     */
    public Map<String, Object> createPlan(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long customerId = requiredLong(body.get("customerId"), "客户ID不能为空");
        Customer customer = loadWritableCustomer(tenantId, customerId, actorUserId, roleCode);
        Long ownerUserId = optionalLong(body.get("ownerUserId"));
        if (ownerUserId == null) {
            ownerUserId = customer.getOwnerUserId() == null ? actorUserId : customer.getOwnerUserId();
        }
        String visitNo = optionalString(body.get("visitNo"));
        if (visitNo == null) {
            visitNo = nextBusinessNumber(tenantId, "visit_plan");
        }
        visitNo = requiredString(visitNo, "拜访计划编号不能为空");
        VisitPlan plan = new VisitPlan(null, tenantId, visitNo, customerId, optionalLong(body.get("contactId")), ownerUserId,
                requiredDateTime(body.get("plannedAt"), "计划时间不能为空"),
                requiredString(body.get("purpose"), "拜访目的不能为空"), "planned", actorUserId);
        requireVisitPlanMapper().insert(plan);
        syncVisitPlan(plan);
        writeAudit(tenantId, actorUserId, "visit_plan.created", "客户 " + customerId + " 新增拜访计划");
        return planRow(plan);
    }

    /**
     * 查询今日拜访，普通成员只能看到自己负责的计划。
     */
    public List<Map<String, Object>> todayPlans(Long tenantId, Long currentUserId, String roleCode, LocalDateTime now) {
        LocalDateTime start = now.toLocalDate().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        QueryWrapper<VisitPlan> query = new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId)
                .ge("planned_at", start)
                .lt("planned_at", end)
                .orderByAsc("planned_at");
        if ("member".equals(roleCode)) {
            query.eq("owner_user_id", currentUserId);
        }
        return planRows(requireVisitPlanMapper().selectList(query), tenantId, "member".equals(roleCode) ? currentUserId : null);
    }

    /**
     * 查询客户拜访计划，客户详情用于展示即将到来的拜访安排。
     */
    public List<Map<String, Object>> customerPlans(Long tenantId, Long currentUserId,
                                                   String roleCode, Long customerId) {
        loadReadableCustomer(tenantId, customerId, currentUserId, roleCode);
        return planRows(requireVisitPlanMapper().selectList(new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("planned_at")), tenantId, null);
    }

    private List<Map<String, Object>> planRows(List<VisitPlan> plans, Long tenantId, Long ownerUserId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (plans == null) {
            return rows;
        }
        for (VisitPlan plan : plans) {
            if (plan == null || !tenantId.equals(plan.getTenantId())) {
                continue;
            }
            if (ownerUserId != null && !ownerUserId.equals(plan.getOwnerUserId())) {
                continue;
            }
            rows.add(planRow(plan));
        }
        return rows;
    }

    private Customer loadWritableCustomer(Long tenantId, Long customerId, Long actorUserId, String roleCode) {
        if (customerObjectAccessService != null) {
            return customerObjectAccessService.requireWritableCustomer(tenantId, actorUserId, roleCode, customerId);
        }
        return loadCustomerLegacy(tenantId, customerId, actorUserId, roleCode);
    }

    /**
     * 加载可读客户，客户详情中的拜访计划不能仅凭 customerId 查询。
     */
    private Customer loadReadableCustomer(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        if (customerObjectAccessService != null) {
            return customerObjectAccessService.requireReadableCustomer(tenantId, currentUserId, roleCode, customerId);
        }
        return loadCustomerLegacy(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 兼容轻量单元测试的旧客户加载逻辑，完整应用统一使用对象访问服务。
     */
    private Customer loadCustomerLegacy(Long tenantId, Long customerId, Long actorUserId, String roleCode) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", customerId);
        if ("member".equals(roleCode)) {
            query.eq("owner_user_id", actorUserId);
        }
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private Map<String, Object> planRow(VisitPlan plan) {
        return row("id", plan.getId(), "tenantId", plan.getTenantId(), "visitNo", plan.getVisitNo(),
                "customerId", plan.getCustomerId(),
                "contactId", plan.getContactId(), "ownerUserId", plan.getOwnerUserId(),
                "plannedAt", plan.getPlannedAt(), "purpose", plan.getPurpose(),
                "visitStatus", plan.getVisitStatus(), "createdByUserId", plan.getCreatedByUserId());
    }

    /**
     * 同步拜访计划活动，组件缺失时保持拜访计划主流程兼容。
     */
    private void syncVisitPlan(VisitPlan plan) {
        if (tenantActivitySyncService != null) {
            tenantActivitySyncService.syncVisitPlan(plan);
        }
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private VisitPlanMapper requireVisitPlanMapper() {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访计划组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    /**
     * 生成业务对象编号，编号服务未注入时仍允许旧调用方显式传入编号。
     */
    private String nextBusinessNumber(Long tenantId, String objectType) {
        if (tenantNumberingRuleService == null) {
            return null;
        }
        return tenantNumberingRuleService.nextNumber(tenantId, objectType, LocalDate.now());
    }

    private Long requiredLong(Object value, String message) {
        Long parsed = optionalLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private Long optionalLong(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value).trim());
    }

    private LocalDateTime requiredDateTime(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return LocalDateTime.parse(String.valueOf(value).trim());
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
