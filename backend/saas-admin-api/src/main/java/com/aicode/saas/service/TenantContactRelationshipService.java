package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContactRelationshipMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.ContactRelationship;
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
     * 创建联系人关系，支持汇报、影响、推荐和阻碍四类决策链关系。
     */
    public Map<String, Object> createRelationship(Long tenantId, Long actorUserId, Long customerId, Map<String, Object> body) {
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
    public List<Map<String, Object>> relationships(Long tenantId, Long customerId) {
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
     * 合并联系人后迁移关系两端编号，避免决策链断裂。
     */
    public Map<String, Object> moveRelationshipsForMerge(Long tenantId, Long customerId, Long mergedContactId, Long targetContactId) {
        int fromMoved = requireRelationshipMapper().update(null, new UpdateWrapper<ContactRelationship>()
                .set("from_contact_id", targetContactId)
                .eq("tenant_id", tenantId).eq("customer_id", customerId).eq("from_contact_id", mergedContactId));
        int toMoved = requireRelationshipMapper().update(null, new UpdateWrapper<ContactRelationship>()
                .set("to_contact_id", targetContactId)
                .eq("tenant_id", tenantId).eq("customer_id", customerId).eq("to_contact_id", mergedContactId));
        return row("tenantId", tenantId, "customerId", customerId, "mergedContactId", mergedContactId,
                "targetContactId", targetContactId, "movedUpdates", fromMoved + toMoved);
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
