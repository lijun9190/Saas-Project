package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerCollaboratorMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerCollaborator;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户协作人服务，负责负责人外协作成员的授权和详情展示。
 */
@Service
public class TenantCustomerCollaboratorService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<CustomerCollaboratorMapper> collaboratorMapperProvider;
    private TenantCustomerObjectAccessService customerObjectAccessService;

    /**
     * 注入客户和协作人 Mapper，所有读写都必须绑定当前租户和客户。
     */
    @Autowired
    public TenantCustomerCollaboratorService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                             ObjectProvider<CustomerCollaboratorMapper> collaboratorMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.collaboratorMapperProvider = collaboratorMapperProvider;
    }

    /**
     * 注入统一客户对象访问服务，协作人读写继承客户数据范围。
     */
    @Autowired(required = false)
    public void setCustomerObjectAccessService(TenantCustomerObjectAccessService customerObjectAccessService) {
        this.customerObjectAccessService = customerObjectAccessService;
    }

    /**
     * 新增客户协作人，协作权限只允许查看或跟进，不能替代负责人转移和删除权限。
     */
    public Map<String, Object> addCollaborator(Long tenantId, Long actorUserId, String roleCode, Long customerId,
                                               Map<String, Object> body) {
        requireWritableCustomer(tenantId, actorUserId, roleCode, customerId);
        Long userId = longValue(body == null ? null : body.get("userId"), "协作成员不能为空");
        String permission = normalizePermission(body == null ? null : body.get("permission"));
        Long existing = requireCollaboratorMapper().selectCount(new QueryWrapper<CustomerCollaborator>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("user_id", userId)
                .eq("status", "active"));
        if (existing != null && existing > 0) {
            throw new IllegalStateException("客户协作人已存在");
        }
        CustomerCollaborator collaborator = new CustomerCollaborator(null, tenantId, customerId,
                userId, permission, actorUserId);
        requireCollaboratorMapper().insert(collaborator);
        return collaboratorRow(collaborator);
    }

    /**
     * 查询客户 active 协作人列表，客户详情页可展示负责人之外的协作成员。
     */
    public List<Map<String, Object>> customerCollaborators(Long tenantId, Long currentUserId,
                                                            String roleCode, Long customerId) {
        requireReadableCustomer(tenantId, currentUserId, roleCode, customerId);
        List<CustomerCollaborator> collaborators = requireCollaboratorMapper().selectList(
                new QueryWrapper<CustomerCollaborator>()
                        .eq("tenant_id", tenantId)
                        .eq("customer_id", customerId)
                        .eq("status", "active")
                        .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (collaborators != null) {
            for (CustomerCollaborator collaborator : collaborators) {
                if (collaborator != null && tenantId.equals(collaborator.getTenantId())
                        && customerId.equals(collaborator.getCustomerId())) {
                    rows.add(collaboratorRow(collaborator));
                }
            }
        }
        return rows;
    }

    /**
     * 校验客户属于当前租户，避免协作授权跨租户写入。
     */
    private void ensureTenantCustomer(Long tenantId, Long customerId) {
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
    }

    /**
     * 通过统一入口校验客户可读范围，兼容未装配完整 Spring 容器的旧单元测试。
     */
    private void requireReadableCustomer(Long tenantId, Long currentUserId, String roleCode, Long customerId) {
        if (customerObjectAccessService != null) {
            customerObjectAccessService.requireReadableCustomer(tenantId, currentUserId, roleCode, customerId);
            return;
        }
        ensureTenantCustomer(tenantId, customerId);
    }

    /**
     * 通过统一入口校验客户可写范围，禁止只读共享成员授予新的协作权限。
     */
    private void requireWritableCustomer(Long tenantId, Long currentUserId, String roleCode, Long customerId) {
        if (customerObjectAccessService != null) {
            customerObjectAccessService.requireWritableCustomer(tenantId, currentUserId, roleCode, customerId);
            return;
        }
        ensureTenantCustomer(tenantId, customerId);
    }

    /**
     * 规范化协作权限，follow 可以跟进，read 仅可查看。
     */
    private String normalizePermission(Object value) {
        String permission = value == null ? "read" : String.valueOf(value).trim();
        if ("read".equals(permission) || "follow".equals(permission)) {
            return permission;
        }
        throw new IllegalArgumentException("协作权限只能是 read 或 follow");
    }

    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return Long.valueOf(String.valueOf(value));
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private CustomerCollaboratorMapper requireCollaboratorMapper() {
        CustomerCollaboratorMapper mapper = collaboratorMapperProvider == null ? null : collaboratorMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户协作人组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> collaboratorRow(CustomerCollaborator collaborator) {
        return row("id", collaborator.getId(), "tenantId", collaborator.getTenantId(),
                "customerId", collaborator.getCustomerId(), "userId", collaborator.getUserId(),
                "permission", collaborator.getPermission(), "status", collaborator.getStatus(),
                "createdBy", collaborator.getCreatedBy(), "createdAt", collaborator.getCreatedAt());
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
