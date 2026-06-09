package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerCommunicationMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerCommunication;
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
 * 租户客户沟通记录服务，负责当前租户客户沟通记录新增和查询。
 */
@Service
public class TenantCustomerCommunicationService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<CustomerCommunicationMapper> customerCommunicationMapperProvider;
    private TenantActivitySyncService tenantActivitySyncService;

    /**
     * 注入客户和沟通记录 Mapper，沟通记录读写必须先通过客户可见范围校验。
     */
    @Autowired
    public TenantCustomerCommunicationService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                              ObjectProvider<CustomerCommunicationMapper> customerCommunicationMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.customerCommunicationMapperProvider = customerCommunicationMapperProvider;
    }

    /**
     * 注入统一活动同步服务，沟通记录写入后进入客户活动时间线。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 新增客户沟通记录，租户、客户和记录人均来自服务端登录态和路径参数。
     */
    public Map<String, Object> createCommunication(Long tenantId, Long actorUserId, String roleCode,
                                                   Long customerId, Map<String, Object> body) {
        Customer customer = loadTenantCustomerForRead(tenantId, customerId, actorUserId, roleCode);
        String communicationType = normalizeCommunicationType(body.get("communicationType"));
        String content = stringValue(body.get("content"), "沟通内容不能为空");
        LocalDateTime communicatedAt = dateTimeValue(body.get("communicatedAt"));
        CustomerCommunication communication = new CustomerCommunication(null, tenantId, customerId,
                communicationType, content, actorUserId, communicatedAt);
        requireCommunicationMapper().insert(communication);
        syncCustomerCommunication(customer, communication);
        return communicationRow(communication);
    }

    /**
     * 查询当前租户当前客户沟通记录，普通成员只能读取本人负责客户。
     */
    public List<Map<String, Object>> communications(Long tenantId, Long currentUserId,
                                                    String roleCode, Long customerId) {
        loadTenantCustomerForRead(tenantId, customerId, currentUserId, roleCode);
        List<CustomerCommunication> communications = requireCommunicationMapper()
                .selectList(tenantScope(tenantId).customerCommunicationQuery(customerId)
                        .orderByDesc("communicated_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (communications == null) {
            return rows;
        }
        for (CustomerCommunication communication : communications) {
            if (communication != null && tenantId.equals(communication.getTenantId())
                    && customerId.equals(communication.getCustomerId())) {
                rows.add(communicationRow(communication));
            }
        }
        return rows;
    }

    /**
     * 按当前租户和负责人范围读取客户，避免沟通记录挂到无权客户。
     */
    private Customer loadTenantCustomerForRead(Long tenantId, Long customerId, Long currentUserId, String roleCode) {
        Long ownerScope = canReadAllCrm(roleCode) ? null : currentUserId;
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        if (ownerScope != null && !ownerScope.equals(customer.getOwnerUserId())) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
        return customer;
    }

    /**
     * 同步客户沟通活动，组件缺失时保持旧客户沟通主流程兼容。
     */
    private void syncCustomerCommunication(Customer customer, CustomerCommunication communication) {
        if (tenantActivitySyncService != null) {
            tenantActivitySyncService.syncCustomerCommunication(customer, communication);
        }
    }

    /**
     * 判断角色是否可读取当前租户全部 CRM 客户。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode)
                || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
    }

    /**
     * 校验沟通类型，只允许产品定义的五类沟通方式。
     */
    private String normalizeCommunicationType(Object value) {
        String type = stringValue(value, "沟通类型不能为空");
        if ("phone".equals(type) || "email".equals(type) || "meeting".equals(type)
                || "im".equals(type) || "other".equals(type)) {
            return type;
        }
        throw new IllegalArgumentException("沟通类型只能是 phone、email、meeting、im 或 other");
    }

    /**
     * 将沟通记录转换为接口字段，前端按类型和时间展示客户互动历史。
     */
    private Map<String, Object> communicationRow(CustomerCommunication communication) {
        return row("id", communication.getId(), "tenantId", communication.getTenantId(),
                "customerId", communication.getCustomerId(),
                "communicationType", communication.getCommunicationType(),
                "content", communication.getContent(),
                "actorUserId", communication.getActorUserId(),
                "communicatedAt", communication.getCommunicatedAt(),
                "createdAt", communication.getCreatedAt());
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return mapper;
    }

    private CustomerCommunicationMapper requireCommunicationMapper() {
        CustomerCommunicationMapper mapper = customerCommunicationMapperProvider == null
                ? null : customerCommunicationMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户沟通记录组件不可用");
        }
        return mapper;
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private LocalDateTime dateTimeValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return LocalDateTime.now();
        }
        return LocalDateTime.parse(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
