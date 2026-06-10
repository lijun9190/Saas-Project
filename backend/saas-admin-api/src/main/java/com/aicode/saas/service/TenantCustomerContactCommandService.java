package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户客户联系人命令服务，负责当前租户客户联系人创建、编辑、删除和主联系人唯一性处理。
 */
@Service
public class TenantCustomerContactCommandService {
    private static final Logger log = LoggerFactory.getLogger(TenantCustomerContactCommandService.class);

    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private ContactMapper contactMapper;
    private TenantDataScopeService tenantDataScopeService;

    /**
     * 注入客户联系人命令所需 Mapper，联系人写操作必须在服务端租户和路径客户边界内完成。
     */
    @Autowired
    public TenantCustomerContactCommandService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                               ObjectProvider<ContactMapper> contactMapperProvider,
                                               ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 提供旧门面手动构造入口，联系人 Mapper 由门面可选字段通过 setter 注入。
     */
    public TenantCustomerContactCommandService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                               ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(customerMapperProvider, null, auditLogMapperProvider);
    }

    /**
     * 注入联系人 Mapper，用于旧门面手动 new 场景兼容当前可选字段。
     */
    @Autowired(required = false)
    public void setContactMapper(ContactMapper contactMapper) {
        this.contactMapper = contactMapper;
    }

    /**
     * 注入客户数据范围服务，联系人决策字段写入必须继承所属客户的写权限。
     */
    @Autowired(required = false)
    public void setTenantDataScopeService(TenantDataScopeService tenantDataScopeService) {
        this.tenantDataScopeService = tenantDataScopeService;
    }

    /**
     * 新增当前租户客户联系人，客户归属必须在当前租户内校验通过，前端 tenantId 和 customerId 不参与归属判断。
     */
    @Transactional
    public Map<String, Object> createTenantCustomerContact(Long tenantId, Long actorUserId,
                                                           String roleCode, Long customerId,
                                                           Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForWrite(customerMapper, tenantId, customerId, actorUserId, roleCode);
        String name = stringValue(body.get("name"), "联系人姓名不能为空");
        String title = optionalString(body.get("title"));
        String phone = optionalString(body.get("phone"));
        String email = optionalString(body.get("email"));
        Boolean primaryContact = optionalBooleanValue(body.get("primary"));
        ContactDecisionInput decisionInput = contactDecisionInput(body);
        ContactMapper mapper = requireContactMapper();
        clearOtherPrimaryContactsWhenNeeded(mapper, tenantId, customerId, primaryContact);
        Contact contact = new Contact(null, tenantId, customerId, name, title, phone, email, primaryContact);
        contact.updateDecisionInfo(decisionInput.decisionRole, decisionInput.decisionRelation,
                decisionInput.influenceLevel, decisionInput.keyContact, decisionInput.department,
                decisionInput.remark);
        insertContactWithPrimaryConflictHandling(mapper, contact);
        writeTenantAuditLog(tenantId, actorUserId, "contact.created",
                "客户 " + customerId + " 新增联系人 " + name);
        return contactRow(contact);
    }

    /**
     * 编辑当前租户客户联系人，客户和联系人都必须先在当前租户边界内命中，避免前端伪造编号跨租户更新。
     */
    @Transactional
    public Map<String, Object> updateTenantCustomerContact(Long tenantId, Long actorUserId,
                                                           String roleCode, Long customerId, Long contactId,
                                                           Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForWrite(customerMapper, tenantId, customerId, actorUserId, roleCode);
        ContactMapper mapper = requireContactMapper();
        Contact contact = loadTenantCustomerContactWithinTenant(mapper, tenantId, customerId, contactId);
        String name = stringValue(body.get("name"), "联系人姓名不能为空");
        String title = optionalString(body.get("title"));
        String phone = optionalString(body.get("phone"));
        String email = optionalString(body.get("email"));
        Boolean primaryContact = optionalBooleanValue(body.get("primary"));
        ContactDecisionInput decisionInput = contactDecisionInput(body);
        clearOtherPrimaryContactsWhenNeeded(mapper, tenantId, customerId, primaryContact);
        contact.updateBasicInfo(name, title, phone, email, primaryContact);
        contact.updateDecisionInfo(decisionInput.decisionRole, decisionInput.decisionRelation,
                decisionInput.influenceLevel, decisionInput.keyContact, decisionInput.department,
                decisionInput.remark);
        updateContactWithPrimaryConflictHandling(mapper, tenantId, customerId, contact);
        writeTenantAuditLog(tenantId, actorUserId, "contact.updated",
                "客户 " + customerId + " 更新联系人 " + contactId + " 为 " + name);
        return contactRow(contact);
    }

    /**
     * 删除当前租户客户联系人，删除条件同时包含租户、客户和联系人编号，避免只按全局 ID 误删。
     */
    @Transactional
    public Map<String, Object> deleteTenantCustomerContact(Long tenantId, Long actorUserId,
                                                           String roleCode, Long customerId, Long contactId) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForWrite(customerMapper, tenantId, customerId, actorUserId, roleCode);
        ContactMapper mapper = requireContactMapper();
        Contact contact = loadTenantCustomerContactWithinTenant(mapper, tenantId, customerId, contactId);
        int deleted = mapper.delete(contactIdentityQuery(tenantId, customerId, contactId));
        if (deleted <= 0) {
            throw new IllegalStateException("联系人删除失败，请稍后重试");
        }
        writeTenantAuditLog(tenantId, actorUserId, "contact.deleted",
                "客户 " + customerId + " 删除联系人 " + contact.getName());
        return row(
                "tenantId", tenantId,
                "customerId", customerId,
                "contactId", contactId,
                "deleted", true
        );
    }

    /**
     * 按当前租户和客户编号读取客户，确保联系人命令不能落到其他企业客户下。
     */
    private Customer loadTenantCustomerWithinTenant(CustomerMapper customerMapper, Long tenantId, Long customerId) {
        Customer customer = customerMapper.selectOne(tenantScope(tenantId).customerQuery()
                .eq("id", customerId));
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    /**
     * 加载路径客户并校验写权限，防止伪造 customerId 修改其他负责人客户的联系人和决策字段。
     */
    private Customer loadTenantCustomerForWrite(CustomerMapper customerMapper, Long tenantId, Long customerId,
                                                 Long actorUserId, String roleCode) {
        Customer customer = loadTenantCustomerWithinTenant(customerMapper, tenantId, customerId);
        boolean allowed = tenantDataScopeService != null
                ? tenantDataScopeService.canWriteObject(tenantId, actorUserId, roleCode, "customer",
                customerId, customer.getOwnerUserId())
                : fallbackWriteAccess(actorUserId, roleCode, customer.getOwnerUserId());
        if (!allowed) {
            throw new IllegalArgumentException("无权修改该 CRM 数据");
        }
        return customer;
    }

    /**
     * 数据范围服务缺失时仅允许管理员或客户负责人，避免兼容路径意外扩大权限。
     */
    private boolean fallbackWriteAccess(Long actorUserId, String roleCode, Long ownerUserId) {
        return "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)
                || (actorUserId != null && actorUserId.equals(ownerUserId));
    }

    /**
     * 按当前租户、客户和联系人编号读取联系人，所有编辑删除动作必须先通过该租户边界校验。
     */
    private Contact loadTenantCustomerContactWithinTenant(ContactMapper mapper,
                                                          Long tenantId,
                                                          Long customerId,
                                                          Long contactId) {
        Contact contact = mapper.selectOne(contactIdentityQuery(tenantId, customerId, contactId));
        if (contact == null) {
            throw new IllegalArgumentException("联系人不存在或不属于当前客户");
        }
        return contact;
    }

    /**
     * 构造联系人身份查询条件，统一绑定 tenant_id、customer_id 和联系人 id，避免不同入口条件漂移。
     */
    private QueryWrapper<Contact> contactIdentityQuery(Long tenantId, Long customerId, Long contactId) {
        return tenantScope(tenantId).contactQuery(customerId)
                .eq("id", contactId);
    }

    /**
     * 当新建或编辑联系人被设为主要联系人时，先取消同一客户下其他联系人主标记。
     */
    private void clearOtherPrimaryContactsWhenNeeded(ContactMapper mapper,
                                                     Long tenantId,
                                                     Long customerId,
                                                     Boolean primaryContact) {
        if (!Boolean.TRUE.equals(primaryContact)) {
            return;
        }
        mapper.update(null, new UpdateWrapper<Contact>()
                .set("is_primary", false)
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("is_primary", true));
    }

    /**
     * 新增联系人时将数据库主联系人唯一约束冲突转换为稳定业务错误，避免 SQL 或索引名暴露给前端。
     */
    private void insertContactWithPrimaryConflictHandling(ContactMapper mapper, Contact contact) {
        try {
            mapper.insert(contact);
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException(ex);
        }
    }

    /**
     * 更新联系人时按当前租户、客户和联系人编号执行最终写入，并统一处理主联系人唯一约束冲突。
     */
    private void updateContactWithPrimaryConflictHandling(ContactMapper mapper,
                                                          Long tenantId,
                                                          Long customerId,
                                                          Contact contact) {
        try {
            int updated = mapper.update(contact, contactIdentityQuery(tenantId, customerId, contact.getId()));
            if (updated <= 0) {
                throw new IllegalStateException("联系人更新失败，请稍后重试");
            }
        } catch (DataIntegrityViolationException ex) {
            throw contactPrimaryConflictException(ex);
        }
    }

    /**
     * 将底层唯一索引冲突降级为中文业务提示，不把驱动异常、SQL 片段或表结构传给调用方。
     */
    private IllegalStateException contactPrimaryConflictException(DataIntegrityViolationException ex) {
        log.warn("主联系人唯一约束冲突，已转换为业务错误: errorType={}", ex.getClass().getSimpleName());
        return new IllegalStateException("当前客户已存在主要联系人，请刷新后重试");
    }

    /**
     * 将联系人实体转换为租户 CRM 展示字段，只返回业务联系方式，不携带任何账号凭证信息。
     */
    private Map<String, Object> contactRow(Contact contact) {
        return row(
                "id", contact.getId(),
                "tenantId", contact.getTenantId(),
                "customerId", contact.getCustomerId(),
                "name", contact.getName(),
                "title", contact.getTitle(),
                "phone", contact.getPhone(),
                "email", contact.getEmail(),
                "decisionRole", contact.getDecisionRole(),
                "decisionRelation", contact.getDecisionRelation(),
                "influenceLevel", contact.getInfluenceLevel(),
                "keyContact", contact.getKeyContact(),
                "department", contact.getDepartment(),
                "remark", contact.getRemark(),
                "primary", contact.getPrimaryContact()
        );
    }

    /**
     * 读取联系人决策链字段，空白字段统一为 null，关键联系人未传时按 false 处理。
     */
    private ContactDecisionInput contactDecisionInput(Map<String, Object> body) {
        return new ContactDecisionInput(
                optionalString(body.get("decisionRole")),
                optionalString(body.get("decisionRelation")),
                optionalString(body.get("influenceLevel")),
                optionalBooleanValue(body.get("keyContact")),
                optionalString(body.get("department")),
                optionalString(body.get("remark"))
        );
    }

    /**
     * 获取客户 Mapper，联系人命令必须先校验客户真实属于当前租户。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
    }

    /**
     * 获取联系人 Mapper，联系人命令必须真实读写联系人表。
     */
    private ContactMapper requireContactMapper() {
        ContactMapper mapper = contactMapper;
        if (mapper == null && contactMapperProvider != null) {
            mapper = contactMapperProvider.getIfAvailable();
        }
        if (mapper == null) {
            throw new IllegalStateException("联系人查询组件不可用");
        }
        return mapper;
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取必填文本参数，统一处理空白值并返回稳定业务错误。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选布尔字段，联系人主标记未传入时按 false 处理，避免前端旧版本提交被误拒。
     */
    private Boolean optionalBooleanValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return false;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException("布尔字段格式不正确");
    }

    /**
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 联系人决策链输入值对象，避免创建和编辑路径重复解析同一组字段。
     */
    private static class ContactDecisionInput {
        private final String decisionRole;
        private final String decisionRelation;
        private final String influenceLevel;
        private final Boolean keyContact;
        private final String department;
        private final String remark;

        private ContactDecisionInput(String decisionRole, String decisionRelation, String influenceLevel,
                                     Boolean keyContact, String department, String remark) {
            this.decisionRole = decisionRole;
            this.decisionRelation = decisionRelation;
            this.influenceLevel = influenceLevel;
            this.keyContact = keyContact;
            this.department = department;
            this.remark = remark;
        }
    }
}
