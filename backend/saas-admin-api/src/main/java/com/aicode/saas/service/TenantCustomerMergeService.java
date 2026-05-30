package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerBusinessRecordMapper;
import com.aicode.saas.module.crm.mapper.CustomerCommunicationMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.ObjectTagMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.aicode.saas.module.crm.model.CustomerBusinessRecord;
import com.aicode.saas.module.crm.model.CustomerCommunication;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.ObjectTag;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户合并服务，负责重复客户识别、关联对象迁移和合并审计。
 */
@Service
public class TenantCustomerMergeService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private CustomerNoteMapper customerNoteMapper;
    private CustomerCommunicationMapper customerCommunicationMapper;
    private CustomerBusinessRecordMapper customerBusinessRecordMapper;
    private CustomerAttachmentMapper customerAttachmentMapper;
    private OpportunityMapper opportunityMapper;
    private FollowTaskMapper followTaskMapper;
    private ObjectTagMapper objectTagMapper;

    /**
     * 注入客户合并核心 Mapper，客户合并必须始终从服务端租户边界读取客户和联系人。
     */
    @Autowired
    public TenantCustomerMergeService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<ContactMapper> contactMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入客户备注 Mapper，用于合并时迁移内部备注。
     */
    @Autowired(required = false)
    public void setCustomerNoteMapper(CustomerNoteMapper customerNoteMapper) {
        this.customerNoteMapper = customerNoteMapper;
    }

    /**
     * 注入客户沟通 Mapper，用于合并时迁移沟通记录。
     */
    @Autowired(required = false)
    public void setCustomerCommunicationMapper(CustomerCommunicationMapper customerCommunicationMapper) {
        this.customerCommunicationMapper = customerCommunicationMapper;
    }

    /**
     * 注入客户业务记录 Mapper，用于合并时迁移合同或服务记录。
     */
    @Autowired(required = false)
    public void setCustomerBusinessRecordMapper(CustomerBusinessRecordMapper customerBusinessRecordMapper) {
        this.customerBusinessRecordMapper = customerBusinessRecordMapper;
    }

    /**
     * 注入客户附件 Mapper，用于合并时迁移附件元数据。
     */
    @Autowired(required = false)
    public void setCustomerAttachmentMapper(CustomerAttachmentMapper customerAttachmentMapper) {
        this.customerAttachmentMapper = customerAttachmentMapper;
    }

    /**
     * 注入商机 Mapper，用于合并时迁移客户下商机。
     */
    @Autowired(required = false)
    public void setOpportunityMapper(OpportunityMapper opportunityMapper) {
        this.opportunityMapper = opportunityMapper;
    }

    /**
     * 注入跟进任务 Mapper，用于合并时迁移客户跟进任务。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 注入对象标签 Mapper，用于合并客户时保留被合并客户标签。
     */
    @Autowired(required = false)
    public void setObjectTagMapper(ObjectTagMapper objectTagMapper) {
        this.objectTagMapper = objectTagMapper;
    }

    /**
     * 查找当前租户重复客户候选组，支持名称、电话、邮箱及名称组合规则。
     */
    public List<Map<String, Object>> findDuplicateTenantCustomers(Long tenantId, String duplicateType) {
        String type = normalizeCustomerDuplicateType(duplicateType);
        List<Customer> customers = requireCustomerMapper().selectList(tenantScope(tenantId).customerQuery());
        Map<Long, Contact> primaryContacts = primaryContactsByCustomerId(tenantId);
        Map<String, List<Customer>> groups = new LinkedHashMap<>();
        for (Customer customer : customers) {
            String value = duplicateCustomerValue(customer, primaryContacts.get(customer.getId()), type);
            if (value == null) {
                continue;
            }
            if (!groups.containsKey(value)) {
                groups.put(value, new ArrayList<Customer>());
            }
            groups.get(value).add(customer);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, List<Customer>> entry : groups.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            rows.add(row("duplicateType", type, "duplicateValue", entry.getKey(),
                    "customers", customerRows(entry.getValue())));
        }
        return rows;
    }

    /**
     * 合并当前租户内重复客户，保留主客户并迁移被合并客户关联数据。
     */
    @Transactional
    public Map<String, Object> mergeTenantCustomers(Long tenantId, Long actorUserId, String roleCode,
                                                    Map<String, Object> body) {
        if ("member".equals(roleCode) || roleCode == null) {
            throw new IllegalStateException("普通成员不能合并客户");
        }
        Long masterCustomerId = longValue(body.get("masterCustomerId"), "主客户不能为空");
        List<Long> mergedCustomerIds = mergedCustomerIdsValue(body.get("mergedCustomerIds"), masterCustomerId);
        String duplicateType = normalizeCustomerDuplicateType(optionalString(body.get("duplicateType")));
        CustomerMapper customerMapper = requireCustomerMapper();
        Customer masterCustomer = loadTenantCustomer(customerMapper, tenantId, masterCustomerId);
        Map<Long, Contact> primaryContacts = primaryContactsByCustomerId(tenantId);
        for (Long mergedCustomerId : mergedCustomerIds) {
            Customer mergedCustomer = loadTenantCustomer(customerMapper, tenantId, mergedCustomerId);
            ensureDuplicateCustomerValue(masterCustomer, mergedCustomer, duplicateType, primaryContacts);
        }
        migrateRelatedRecords(tenantId, actorUserId, masterCustomerId, mergedCustomerIds);
        customerMapper.delete(tenantScope(tenantId).customerQuery().in("id", mergedCustomerIds));
        writeTenantAuditLog(tenantId, actorUserId, "customer.merged",
                "合并重复客户，主客户=" + masterCustomerId + "，被合并客户=" + mergedCustomerIds
                        + "，重复原因=" + duplicateType);
        return row("tenantId", tenantId, "masterCustomerId", masterCustomerId,
                "mergedCustomerIds", mergedCustomerIds, "mergedCount", mergedCustomerIds.size(),
                "duplicateReason", duplicateType);
    }

    /**
     * 迁移被合并客户关联对象，所有更新都使用当前租户和被合并客户编号作为边界。
     */
    private void migrateRelatedRecords(Long tenantId, Long actorUserId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        ContactMapper contactMapper = requireContactMapper();
        contactMapper.update((Contact) null, new UpdateWrapper<Contact>()
                .set("is_primary", false)
                .eq("tenant_id", tenantId)
                .in("customer_id", mergedCustomerIds)
                .eq("is_primary", true));
        contactMapper.update((Contact) null, new UpdateWrapper<Contact>()
                .set("customer_id", masterCustomerId)
                .eq("tenant_id", tenantId)
                .in("customer_id", mergedCustomerIds));
        updateCustomerId(customerNoteMapper, tenantId, masterCustomerId, mergedCustomerIds);
        updateCustomerId(customerCommunicationMapper, tenantId, masterCustomerId, mergedCustomerIds);
        updateCustomerId(customerBusinessRecordMapper, tenantId, masterCustomerId, mergedCustomerIds);
        updateCustomerId(customerAttachmentMapper, tenantId, masterCustomerId, mergedCustomerIds);
        updateCustomerId(opportunityMapper, tenantId, masterCustomerId, mergedCustomerIds);
        if (followTaskMapper != null) {
            followTaskMapper.update((FollowTask) null, new UpdateWrapper<FollowTask>()
                    .set("source_id", masterCustomerId)
                    .eq("tenant_id", tenantId)
                    .eq("source_type", "customer")
                    .in("source_id", mergedCustomerIds));
        }
        migrateCustomerTags(tenantId, actorUserId, masterCustomerId, mergedCustomerIds);
    }

    /**
     * 迁移客户标签时先补齐主客户缺失标签，再删除被合并客户标签，避免唯一键冲突。
     */
    private void migrateCustomerTags(Long tenantId, Long actorUserId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        if (objectTagMapper == null) {
            return;
        }
        List<ObjectTag> mergedTags = objectTagMapper.selectList(new QueryWrapper<ObjectTag>()
                .eq("tenant_id", tenantId)
                .eq("object_type", "customer")
                .in("object_id", mergedCustomerIds));
        for (ObjectTag tag : mergedTags) {
            if (tag == null || tag.getTagId() == null) {
                continue;
            }
            Long existing = objectTagMapper.selectCount(new QueryWrapper<ObjectTag>()
                    .eq("tenant_id", tenantId)
                    .eq("object_type", "customer")
                    .eq("object_id", masterCustomerId)
                    .eq("tag_id", tag.getTagId()));
            if (existing == null || existing == 0L) {
                objectTagMapper.insert(new ObjectTag(null, tenantId, "customer", masterCustomerId,
                        tag.getTagId(), actorUserId));
            }
        }
        objectTagMapper.delete(new QueryWrapper<ObjectTag>()
                .eq("tenant_id", tenantId)
                .eq("object_type", "customer")
                .in("object_id", mergedCustomerIds));
    }

    private void updateCustomerId(CustomerNoteMapper mapper, Long tenantId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        if (mapper != null) {
            mapper.update((CustomerNote) null, customerIdUpdate(tenantId, masterCustomerId, mergedCustomerIds));
        }
    }

    private void updateCustomerId(CustomerCommunicationMapper mapper, Long tenantId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        if (mapper != null) {
            mapper.update((CustomerCommunication) null, customerIdUpdate(tenantId, masterCustomerId, mergedCustomerIds));
        }
    }

    private void updateCustomerId(CustomerBusinessRecordMapper mapper, Long tenantId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        if (mapper != null) {
            mapper.update((CustomerBusinessRecord) null, customerIdUpdate(tenantId, masterCustomerId, mergedCustomerIds));
        }
    }

    private void updateCustomerId(CustomerAttachmentMapper mapper, Long tenantId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        if (mapper != null) {
            mapper.update((CustomerAttachment) null, customerIdUpdate(tenantId, masterCustomerId, mergedCustomerIds));
        }
    }

    private void updateCustomerId(OpportunityMapper mapper, Long tenantId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        if (mapper != null) {
            mapper.update((Opportunity) null, customerIdUpdate(tenantId, masterCustomerId, mergedCustomerIds));
        }
    }

    /**
     * 构造客户编号迁移条件，复用 tenant_id 和 customer_id in 防止跨租户迁移。
     */
    private <T> UpdateWrapper<T> customerIdUpdate(Long tenantId, Long masterCustomerId, List<Long> mergedCustomerIds) {
        return new UpdateWrapper<T>()
                .set("customer_id", masterCustomerId)
                .eq("tenant_id", tenantId)
                .in("customer_id", mergedCustomerIds);
    }

    /**
     * 校验主客户和被合并客户在指定维度上确实重复。
     */
    private void ensureDuplicateCustomerValue(Customer masterCustomer, Customer mergedCustomer, String duplicateType,
                                              Map<Long, Contact> primaryContacts) {
        String masterValue = duplicateCustomerValue(masterCustomer, primaryContacts.get(masterCustomer.getId()), duplicateType);
        String mergedValue = duplicateCustomerValue(mergedCustomer, primaryContacts.get(mergedCustomer.getId()), duplicateType);
        if (masterValue == null || mergedValue == null || !masterValue.equals(mergedValue)) {
            throw new IllegalArgumentException("只能合并相同重复维度的客户");
        }
    }

    /**
     * 按重复规则读取客户比较值，联系人值只用于重复识别候选组。
     */
    private String duplicateCustomerValue(Customer customer, Contact primaryContact, String duplicateType) {
        String name = optionalString(customer.getName());
        String phone = primaryContact == null ? null : normalizePhone(primaryContact.getPhone());
        String email = primaryContact == null ? null : normalizeEmail(primaryContact.getEmail());
        if ("phone".equals(duplicateType)) {
            return phone;
        }
        if ("email".equals(duplicateType)) {
            return email;
        }
        if ("name_phone".equals(duplicateType) && name != null && phone != null) {
            return name + " / " + phone;
        }
        if ("name_email".equals(duplicateType) && name != null && email != null) {
            return name + " / " + email;
        }
        return name;
    }

    private Map<Long, Contact> primaryContactsByCustomerId(Long tenantId) {
        Map<Long, Contact> rows = new LinkedHashMap<>();
        ContactMapper mapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (mapper == null) {
            return rows;
        }
        List<Contact> contacts = mapper.selectList(new QueryWrapper<Contact>()
                .eq("tenant_id", tenantId)
                .eq("is_primary", true));
        for (Contact contact : contacts) {
            if (contact != null && contact.getCustomerId() != null && !rows.containsKey(contact.getCustomerId())) {
                rows.put(contact.getCustomerId(), contact);
            }
        }
        return rows;
    }

    private List<Map<String, Object>> customerRows(List<Customer> customers) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            rows.add(row("id", customer.getId(), "name", customer.getName(),
                    "ownerUserId", customer.getOwnerUserId()));
        }
        return rows;
    }

    private Customer loadTenantCustomer(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(tenantScope(tenantId).customerQuery().eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private List<Long> mergedCustomerIdsValue(Object value, Long masterCustomerId) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("请选择要合并的客户");
        }
        List<?> rawIds = (List<?>) value;
        if (rawIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要合并的客户");
        }
        List<Long> ids = new ArrayList<>();
        for (Object rawId : rawIds) {
            Long id = longValue(rawId, "客户编号格式无效");
            if (masterCustomerId.equals(id)) {
                throw new IllegalArgumentException("主客户不能同时作为被合并客户");
            }
            if (ids.contains(id)) {
                throw new IllegalArgumentException("被合并客户编号不能重复");
            }
            ids.add(id);
        }
        return ids;
    }

    private String normalizeCustomerDuplicateType(String value) {
        String type = optionalString(value);
        if (type == null) {
            return "name";
        }
        if ("name".equals(type) || "phone".equals(type) || "email".equals(type)
                || "name_phone".equals(type) || "name_email".equals(type)) {
            return type;
        }
        throw new IllegalArgumentException("重复客户识别维度不支持");
    }

    private String normalizePhone(String value) {
        String phone = optionalString(value);
        return phone == null ? null : phone.replaceAll("[\\s\\-()（）]", "");
    }

    private String normalizeEmail(String value) {
        String email = optionalString(value);
        return email == null ? null : email.toLowerCase();
    }

    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return mapper;
    }

    private ContactMapper requireContactMapper() {
        ContactMapper mapper = contactMapperProvider == null ? null : contactMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("联系人查询组件不可用");
        }
        return mapper;
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
