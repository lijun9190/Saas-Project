package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.aicode.saas.module.crm.model.Ticket;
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
 * 租户客户成功回访服务，负责站内回访记录创建、满意度趋势和客户 360 回访摘要。
 */
@Service
public class TenantCustomerSuccessService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<CustomerSuccessVisitMapper> visitMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantCustomerObjectAccessService customerObjectAccessService;

    /**
     * 注入回访服务依赖，所有回访目标都在服务端校验租户和客户边界。
     */
    @Autowired
    public TenantCustomerSuccessService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                        ObjectProvider<ContractMapper> contractMapperProvider,
                                        ObjectProvider<TicketMapper> ticketMapperProvider,
                                        ObjectProvider<CustomerSuccessVisitMapper> visitMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.visitMapperProvider = visitMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入统一客户对象访问服务，回访读写使用客户真实数据范围。
     */
    @Autowired(required = false)
    public void setCustomerObjectAccessService(TenantCustomerObjectAccessService customerObjectAccessService) {
        this.customerObjectAccessService = customerObjectAccessService;
    }

    /**
     * 创建客户成功回访，支持客户、合同和工单三类站内目标。
     */
    public Map<String, Object> createVisit(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long customerId = requiredLong(body.get("customerId"), "客户ID不能为空");
        Customer customer = loadWritableCustomer(tenantId, customerId, actorUserId, roleCode);
        String targetType = normalizeTargetType(body.get("targetType"));
        Long targetId = optionalLong(body.get("targetId"));
        if (targetId == null) {
            targetId = customerId;
        }
        ensureTargetBelongsToCustomer(tenantId, customerId, targetType, targetId);
        CustomerSuccessVisit visit = new CustomerSuccessVisit(null, tenantId, customerId, targetType, targetId,
                satisfactionScore(body.get("satisfactionScore")), stringValue(body.get("issueSummary"), "问题摘要不能为空"),
                stringValue(body.get("nextAction"), "下一步动作不能为空"),
                optionalLong(body.get("visitorUserId")) == null ? actorUserId : optionalLong(body.get("visitorUserId")),
                optionalDateTime(body.get("visitedAt")));
        requireVisitMapper().insert(visit);
        writeAudit(tenantId, actorUserId, "customer_success.visit_created",
                "客户 " + customer.getId() + " 新增回访，满意度=" + visit.getSatisfactionScore());
        return visitRow(visit);
    }

    /**
     * 查询客户最近回访，客户 360 只展示当前租户当前客户的数据。
     */
    public List<Map<String, Object>> customerVisits(Long tenantId, Long currentUserId,
                                                    String roleCode, Long customerId) {
        loadReadableCustomer(tenantId, customerId, currentUserId, roleCode);
        List<CustomerSuccessVisit> visits = requireVisitMapper().selectList(new QueryWrapper<CustomerSuccessVisit>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("visited_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (visits == null) {
            return rows;
        }
        for (CustomerSuccessVisit visit : visits) {
            if (isCurrentCustomerVisit(visit, tenantId, customerId)) {
                rows.add(visitRow(visit));
            }
        }
        return rows;
    }

    /**
     * 计算客户满意度趋势，返回最近评分、平均分和记录数供客户 360 展示。
     */
    public Map<String, Object> satisfactionTrend(Long tenantId, Long currentUserId,
                                                 String roleCode, Long customerId) {
        List<Map<String, Object>> visits = customerVisits(tenantId, currentUserId, roleCode, customerId);
        int total = 0;
        Integer latest = null;
        int count = 0;
        for (Map<String, Object> visit : visits) {
            Integer score = (Integer) visit.get("satisfactionScore");
            if (score == null) {
                continue;
            }
            if (latest == null) {
                latest = score;
            }
            total += score;
            count++;
        }
        return row("latestScore", latest, "averageScore", count == 0 ? null : Math.round(total * 1.0f / count),
                "visitCount", count);
    }

    private Customer loadWritableCustomer(Long tenantId, Long customerId, Long actorUserId, String roleCode) {
        if (customerObjectAccessService != null) {
            return customerObjectAccessService.requireWritableCustomer(tenantId, actorUserId, roleCode, customerId);
        }
        return loadCustomerLegacy(tenantId, customerId, actorUserId, roleCode);
    }

    /**
     * 加载当前用户可读客户，满意度和回访列表不得绕过客户权限。
     */
    private Customer loadReadableCustomer(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        if (customerObjectAccessService != null) {
            return customerObjectAccessService.requireReadableCustomer(tenantId, currentUserId, roleCode, customerId);
        }
        return loadCustomerLegacy(tenantId, customerId, currentUserId, roleCode);
    }

    /**
     * 兼容轻量单元测试的旧客户加载逻辑。
     */
    private Customer loadCustomerLegacy(Long tenantId, Long customerId, Long actorUserId, String roleCode) {
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customerId));
        if (customer == null || ("member".equals(roleCode) && !actorUserId.equals(customer.getOwnerUserId()))) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private void ensureTargetBelongsToCustomer(Long tenantId, Long customerId, String targetType, Long targetId) {
        if ("customer".equals(targetType)) {
            if (!customerId.equals(targetId)) {
                throw new IllegalArgumentException("回访客户目标不匹配");
            }
            return;
        }
        if ("contract".equals(targetType)) {
            Contract contract = requireContractMapper().selectOne(new QueryWrapper<Contract>()
                    .eq("tenant_id", tenantId)
                    .eq("customer_id", customerId)
                    .eq("id", targetId));
            if (contract == null) {
                throw new IllegalArgumentException("合同不存在或不属于当前客户");
            }
            return;
        }
        Ticket ticket = requireTicketMapper().selectOne(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("id", targetId));
        if (ticket == null) {
            throw new IllegalArgumentException("工单不存在或不属于当前客户");
        }
    }

    private Map<String, Object> visitRow(CustomerSuccessVisit visit) {
        return row("id", visit.getId(), "tenantId", visit.getTenantId(), "customerId", visit.getCustomerId(),
                "targetType", visit.getTargetType(), "targetId", visit.getTargetId(),
                "satisfactionScore", visit.getSatisfactionScore(), "issueSummary", visit.getIssueSummary(),
                "nextAction", visit.getNextAction(), "visitorUserId", visit.getVisitorUserId(),
                "visitedAt", visit.getVisitedAt(), "createdAt", visit.getCreatedAt());
    }

    private boolean isCurrentCustomerVisit(CustomerSuccessVisit visit, Long tenantId, Long customerId) {
        return visit != null && tenantId.equals(visit.getTenantId()) && customerId.equals(visit.getCustomerId());
    }

    private String normalizeTargetType(Object value) {
        String targetType = optionalString(value);
        if (targetType == null) {
            return "customer";
        }
        if ("customer".equals(targetType) || "contract".equals(targetType) || "ticket".equals(targetType)) {
            return targetType;
        }
        throw new IllegalArgumentException("回访目标类型无效");
    }

    private Integer satisfactionScore(Object value) {
        Long score = requiredLong(value, "满意度不能为空");
        if (score < 1 || score > 5) {
            throw new IllegalArgumentException("满意度必须在 1 到 5 之间");
        }
        return score.intValue();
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

    private LocalDateTime optionalDateTime(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : LocalDateTime.parse(String.valueOf(value).trim());
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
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

    private TicketMapper requireTicketMapper() {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("工单组件不可用");
        }
        return mapper;
    }

    private CustomerSuccessVisitMapper requireVisitMapper() {
        CustomerSuccessVisitMapper mapper = visitMapperProvider == null ? null : visitMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户成功回访组件不可用");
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
