package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerRelationshipMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerRelationship;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户关系图谱服务，负责客户之间的合作、竞争和渠道等关系维护。
 */
@Service
public class TenantCustomerRelationshipService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<CustomerRelationshipMapper> relationshipMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入客户关系依赖，写入关系前必须校验两端客户都在当前租户内。
     */
    @Autowired
    public TenantCustomerRelationshipService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                             ObjectProvider<CustomerRelationshipMapper> relationshipMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.relationshipMapperProvider = relationshipMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 创建客户关系，并写入租户审计用于关系变更追踪。
     */
    public Map<String, Object> createRelationship(Long tenantId, Long actorUserId, Map<String, Object> body) {
        Long fromCustomerId = longValue(body.get("fromCustomerId"), "来源客户不能为空");
        Long toCustomerId = longValue(body.get("toCustomerId"), "目标客户不能为空");
        if (fromCustomerId.equals(toCustomerId)) {
            throw new IllegalArgumentException("客户关系两端不能相同");
        }
        String relationType = relationType(body.get("relationType"));
        loadCustomer(tenantId, fromCustomerId);
        loadCustomer(tenantId, toCustomerId);
        CustomerRelationship relationship = new CustomerRelationship(null, tenantId, fromCustomerId, toCustomerId,
                relationType, optional(body.get("remark")), actorUserId);
        requireRelationshipMapper().insert(relationship);
        writeAudit(tenantId, actorUserId, "customer_relationship.created",
                "新增客户关系 " + fromCustomerId + " -> " + toCustomerId + " " + relationType);
        return relationshipRow(relationship, null);
    }

    /**
     * 查询当前客户的双向关系，客户 360 可据此展示关系图谱。
     */
    public List<Map<String, Object>> relationships(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        loadCustomer(tenantId, customerId);
        List<CustomerRelationship> rows = requireRelationshipMapper().selectList(new QueryWrapper<CustomerRelationship>().eq("tenant_id", tenantId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (CustomerRelationship relationship : rows) {
            if (relationship == null || !tenantId.equals(relationship.getTenantId())) {
                continue;
            }
            if (customerId.equals(relationship.getFromCustomerId())) {
                result.add(relationshipRow(relationship, "outbound"));
            } else if (customerId.equals(relationship.getToCustomerId())) {
                result.add(relationshipRow(relationship, "inbound"));
            }
        }
        return result;
    }

    private Customer loadCustomer(Long tenantId, Long customerId) {
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", customerId));
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private String relationType(Object value) {
        String relationType = required(value, "关系类型不能为空");
        if (!Arrays.asList("partner", "competitor", "channel", "supplier", "affiliate").contains(relationType)) {
            throw new IllegalArgumentException("客户关系类型不支持");
        }
        return relationType;
    }

    private Map<String, Object> relationshipRow(CustomerRelationship relationship, String direction) {
        return row("id", relationship.getId(), "tenantId", relationship.getTenantId(),
                "fromCustomerId", relationship.getFromCustomerId(), "toCustomerId", relationship.getToCustomerId(),
                "relationType", relationship.getRelationType(), "remark", relationship.getRemark(),
                "direction", direction);
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return mapper;
    }

    private CustomerRelationshipMapper requireRelationshipMapper() {
        CustomerRelationshipMapper mapper = relationshipMapperProvider == null ? null : relationshipMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户关系组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return Long.valueOf(String.valueOf(value));
    }

    private String required(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optional(Object value) {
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
