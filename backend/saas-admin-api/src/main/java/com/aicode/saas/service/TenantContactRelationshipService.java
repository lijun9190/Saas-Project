package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContactRelationshipMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.ContactRelationship;
import com.aicode.saas.module.crm.model.Customer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户联系人关系网络服务，负责维护客户决策链中的联系人关系。
 */
@Service
public class TenantContactRelationshipService {
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<ContactRelationshipMapper> relationshipMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private ObjectProvider<CustomerMapper> customerMapperProvider;
    private TenantDataScopeService tenantDataScopeService;

    /**
     * 注入联系人关系依赖，写入前必须校验联系人属于当前客户。
     */
    @Autowired
    public TenantContactRelationshipService(ObjectProvider<ContactMapper> contactMapperProvider,
                                            ObjectProvider<ContactRelationshipMapper> relationshipMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.contactMapperProvider = contactMapperProvider;
        this.relationshipMapperProvider = relationshipMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入客户 Mapper，决策链入口必须先加载路径客户并取得可信负责人。
     */
    @Autowired(required = false)
    public void setCustomerMapperProvider(ObjectProvider<CustomerMapper> customerMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
    }

    /**
     * 注入数据范围服务，联系人关系继承路径客户的读写权限。
     */
    @Autowired(required = false)
    public void setTenantDataScopeService(TenantDataScopeService tenantDataScopeService) {
        this.tenantDataScopeService = tenantDataScopeService;
    }

    /**
     * 创建联系人关系，支持汇报、影响、推荐和阻碍四类决策链关系。
     */
    public Map<String, Object> createRelationship(Long tenantId, Long actorUserId, String roleCode,
                                                   Long customerId, Map<String, Object> body) {
        loadCustomerForAccess(tenantId, actorUserId, roleCode, customerId, true);
        Long fromContactId = longValue(body.get("fromContactId"), "来源联系人不能为空");
        Long toContactId = longValue(body.get("toContactId"), "目标联系人不能为空");
        if (fromContactId.equals(toContactId)) {
            throw new IllegalArgumentException("联系人关系两端不能相同");
        }
        loadContact(tenantId, customerId, fromContactId);
        loadContact(tenantId, customerId, toContactId);
        String relationType = relationType(body.get("relationType"));
        ContactRelationship relationship = new ContactRelationship(null, tenantId, customerId,
                fromContactId, toContactId, relationType, optional(body.get("remark")), actorUserId);
        requireRelationshipMapper().insert(relationship);
        writeAudit(tenantId, actorUserId, "contact_relationship.created",
                "新增联系人关系 " + fromContactId + " -> " + toContactId + " " + relationType);
        return relationshipRow(relationship);
    }

    /**
     * 查询当前客户下联系人关系网络，用于客户 360 决策链展示。
     */
    public List<Map<String, Object>> relationships(Long tenantId, Long currentUserId,
                                                   String roleCode, Long customerId) {
        loadCustomerForAccess(tenantId, currentUserId, roleCode, customerId, false);
        List<ContactRelationship> rows = requireRelationshipMapper().selectList(new QueryWrapper<ContactRelationship>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ContactRelationship relationship : rows) {
            if (relationship != null && tenantId.equals(relationship.getTenantId()) && customerId.equals(relationship.getCustomerId())) {
                result.add(relationshipRow(relationship));
            }
        }
        return result;
    }

    /**
     * 修改联系人决策链关系，路径客户、关系记录和两端联系人都必须处于当前主体写范围。
     */
    public Map<String, Object> updateRelationship(Long tenantId, Long actorUserId, String roleCode,
                                                   Long customerId, Long relationshipId,
                                                   Map<String, Object> body) {
        loadCustomerForAccess(tenantId, actorUserId, roleCode, customerId, true);
        Long fromContactId = longValue(body.get("fromContactId"), "来源联系人不能为空");
        Long toContactId = longValue(body.get("toContactId"), "目标联系人不能为空");
        if (fromContactId.equals(toContactId)) {
            throw new IllegalArgumentException("联系人关系两端不能相同");
        }
        loadContact(tenantId, customerId, fromContactId);
        loadContact(tenantId, customerId, toContactId);
        ContactRelationship relationship = requireRelationshipMapper().selectOne(
                new QueryWrapper<ContactRelationship>()
                        .eq("tenant_id", tenantId)
                        .eq("customer_id", customerId)
                        .eq("id", relationshipId));
        if (relationship == null || !tenantId.equals(relationship.getTenantId())
                || !customerId.equals(relationship.getCustomerId())) {
            throw new IllegalArgumentException("联系人关系不存在或不属于当前客户");
        }
        String normalizedType = relationType(body.get("relationType"));
        relationship.updateRelationship(fromContactId, toContactId, normalizedType, optional(body.get("remark")));
        int updated = requireRelationshipMapper().update(relationship, new UpdateWrapper<ContactRelationship>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("id", relationshipId));
        if (updated <= 0) {
            throw new IllegalStateException("联系人关系更新失败，请稍后重试");
        }
        writeAudit(tenantId, actorUserId, "contact_relationship.updated",
                "更新联系人关系 " + relationshipId + " " + normalizedType);
        return relationshipRow(relationship);
    }

    /**
     * 合并联系人后迁移关系两端编号，避免决策链断裂。
     */
    public Map<String, Object> moveRelationshipsForMerge(Long tenantId, Long actorUserId, String roleCode,
                                                         Long customerId, Long mergedContactId,
                                                         Long targetContactId) {
        loadCustomerForAccess(tenantId, actorUserId, roleCode, customerId, true);
        loadContact(tenantId, customerId, mergedContactId);
        loadContact(tenantId, customerId, targetContactId);
        int fromMoved = requireRelationshipMapper().update(null, new UpdateWrapper<ContactRelationship>()
                .set("from_contact_id", targetContactId)
                .eq("tenant_id", tenantId).eq("customer_id", customerId).eq("from_contact_id", mergedContactId));
        int toMoved = requireRelationshipMapper().update(null, new UpdateWrapper<ContactRelationship>()
                .set("to_contact_id", targetContactId)
                .eq("tenant_id", tenantId).eq("customer_id", customerId).eq("to_contact_id", mergedContactId));
        return row("tenantId", tenantId, "customerId", customerId, "mergedContactId", mergedContactId,
                "targetContactId", targetContactId, "movedUpdates", fromMoved + toMoved);
    }

    /**
     * 加载路径客户并校验当前主体权限，避免关系和联系人编号绕过客户数据范围。
     */
    private Customer loadCustomerForAccess(Long tenantId, Long currentUserId, String roleCode,
                                           Long customerId, boolean writeRequired) {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        Customer customer = mapper.selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId).eq("id", customerId));
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        boolean allowed = tenantDataScopeService != null
                ? (writeRequired
                ? tenantDataScopeService.canWriteObject(tenantId, currentUserId, roleCode, "customer",
                customerId, customer.getOwnerUserId())
                : tenantDataScopeService.canReadObject(tenantId, currentUserId, roleCode, "customer",
                customerId, customer.getOwnerUserId()))
                : fallbackAccess(currentUserId, roleCode, customer.getOwnerUserId());
        if (!allowed) {
            throw new IllegalArgumentException(writeRequired ? "无权修改该 CRM 数据" : "无权读取该 CRM 数据");
        }
        return customer;
    }

    /**
     * 数据范围服务缺失时仅允许管理员或客户负责人，保持安全降级。
     */
    private boolean fallbackAccess(Long currentUserId, String roleCode, Long ownerUserId) {
        return "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)
                || (currentUserId != null && currentUserId.equals(ownerUserId));
    }

    private Contact loadContact(Long tenantId, Long customerId, Long contactId) {
        Contact contact = requireContactMapper().selectOne(new QueryWrapper<Contact>()
                .eq("tenant_id", tenantId).eq("customer_id", customerId).eq("id", contactId));
        if (contact == null || !tenantId.equals(contact.getTenantId()) || !customerId.equals(contact.getCustomerId())) {
            throw new IllegalArgumentException("联系人不存在或不属于当前客户");
        }
        return contact;
    }

    private String relationType(Object value) {
        String relationType = required(value, "关系类型不能为空");
        if (!Arrays.asList("report_to", "influence", "referral", "blocker").contains(relationType)) {
            throw new IllegalArgumentException("联系人关系类型不支持");
        }
        return relationType;
    }

    private Map<String, Object> relationshipRow(ContactRelationship relationship) {
        return row("id", relationship.getId(), "tenantId", relationship.getTenantId(), "customerId", relationship.getCustomerId(),
                "fromContactId", relationship.getFromContactId(), "toContactId", relationship.getToContactId(),
                "relationType", relationship.getRelationType(), "remark", relationship.getRemark());
    }

    private ContactMapper requireContactMapper() {
        ContactMapper mapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("联系人数据源不可用");
        }
        return mapper;
    }

    private ContactRelationshipMapper requireRelationshipMapper() {
        ContactRelationshipMapper mapper = relationshipMapperProvider == null ? null : relationshipMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("联系人关系组件不可用");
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
