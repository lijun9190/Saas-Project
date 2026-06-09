package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户拜访签到服务，负责移动端签到写入和客户 360 时间线数据读取。
 */
@Service
public class TenantVisitCheckinService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantActivitySyncService tenantActivitySyncService;

    /**
     * 注入签到依赖，签到前必须校验计划和客户同属当前租户。
     */
    @Autowired
    public TenantVisitCheckinService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                     ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                     ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.visitCheckinMapperProvider = visitCheckinMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入统一活动同步服务，拜访签到成功后进入客户活动时间线。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 创建拜访签到，位置字段只保存文本和经纬度，不依赖真实地图服务。
     */
    public Map<String, Object> checkin(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long customerId = requiredLong(body.get("customerId"), "客户ID不能为空");
        Long visitPlanId = requiredLong(body.get("visitPlanId"), "拜访计划ID不能为空");
        loadCustomer(tenantId, customerId, actorUserId, roleCode);
        VisitPlan plan = requireVisitPlanMapper().selectOne(new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId)
                .eq("id", visitPlanId)
                .eq("customer_id", customerId));
        if (plan == null || !tenantId.equals(plan.getTenantId()) || !customerId.equals(plan.getCustomerId())) {
            throw new IllegalArgumentException("拜访计划不存在或不属于当前客户");
        }
        VisitCheckin checkin = new VisitCheckin(null, tenantId, visitPlanId, customerId, actorUserId,
                requiredString(body.get("locationText"), "签到位置不能为空"),
                optionalString(body.get("longitude")), optionalString(body.get("latitude")),
                optionalString(body.get("remark")), optionalString(body.get("attachmentMeta")),
                optionalDateTime(body.get("checkedInAt")));
        requireVisitCheckinMapper().insert(checkin);
        syncVisitCheckin(plan, checkin);
        writeAudit(tenantId, actorUserId, "visit_checkin.created", "客户 " + customerId + " 完成拜访签到");
        return checkinRow(checkin);
    }

    /**
     * 查询客户签到记录，客户时间线使用当前租户和客户编号双重过滤。
     */
    public List<Map<String, Object>> customerCheckins(Long tenantId, Long customerId) {
        List<VisitCheckin> checkins = requireVisitCheckinMapper().selectList(new QueryWrapper<VisitCheckin>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("checked_in_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (checkins == null) {
            return rows;
        }
        for (VisitCheckin checkin : checkins) {
            if (checkin != null && tenantId.equals(checkin.getTenantId()) && customerId.equals(checkin.getCustomerId())) {
                rows.add(checkinRow(checkin));
            }
        }
        return rows;
    }

    private Customer loadCustomer(Long tenantId, Long customerId, Long actorUserId, String roleCode) {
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

    private Map<String, Object> checkinRow(VisitCheckin checkin) {
        return row("id", checkin.getId(), "tenantId", checkin.getTenantId(), "visitPlanId", checkin.getVisitPlanId(),
                "customerId", checkin.getCustomerId(), "actorUserId", checkin.getActorUserId(),
                "locationText", checkin.getLocationText(), "longitude", checkin.getLongitude(),
                "latitude", checkin.getLatitude(), "remark", checkin.getRemark(),
                "attachmentMeta", checkin.getAttachmentMeta(), "checkedInAt", checkin.getCheckedInAt());
    }

    /**
     * 同步拜访签到活动，组件缺失时保持签到主流程兼容。
     */
    private void syncVisitCheckin(VisitPlan plan, VisitCheckin checkin) {
        if (tenantActivitySyncService != null) {
            tenantActivitySyncService.syncVisitCheckin(plan, checkin);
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

    private VisitCheckinMapper requireVisitCheckinMapper() {
        VisitCheckinMapper mapper = visitCheckinMapperProvider == null ? null : visitCheckinMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访签到组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Long requiredLong(Object value, String message) {
        Long parsed = value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value).trim());
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private LocalDateTime optionalDateTime(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : LocalDateTime.parse(String.valueOf(value).trim());
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
