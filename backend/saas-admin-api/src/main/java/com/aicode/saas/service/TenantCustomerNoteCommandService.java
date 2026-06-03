package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户客户备注命令服务，负责当前租户客户内部备注创建、读取权限校验和审计记录。
 */
@Service
public class TenantCustomerNoteCommandService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<CustomerNoteMapper> customerNoteMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private CustomerNoteMapper customerNoteMapper;

    /**
     * 注入客户备注命令所需 Mapper，备注写入必须在服务端租户和客户可见范围内完成。
     */
    @Autowired
    public TenantCustomerNoteCommandService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<CustomerNoteMapper> customerNoteMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.customerNoteMapperProvider = customerNoteMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 提供旧门面手动构造入口，备注 Mapper 由门面可选字段通过 setter 注入。
     */
    public TenantCustomerNoteCommandService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                            ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(customerMapperProvider, null, auditLogMapperProvider);
    }

    /**
     * 注入客户备注 Mapper，用于旧门面手动 new 场景兼容当前可选字段。
     */
    @Autowired(required = false)
    public void setCustomerNoteMapper(CustomerNoteMapper customerNoteMapper) {
        this.customerNoteMapper = customerNoteMapper;
    }

    /**
     * 新增客户内部备注，先复用客户读取权限守卫，确保只有 owner/admin 或客户负责人能沉淀协作内容。
     */
    public Map<String, Object> createTenantCustomerNote(Long tenantId, Long actorUserId,
                                                        String roleCode, Long customerId,
                                                        Map<String, Object> body) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, actorUserId, roleCode);
        String content = stringValue(body.get("content"), "备注内容不能为空");
        CustomerNote note = new CustomerNote(null, tenantId, customerId, actorUserId, content);
        requireCustomerNoteMapper().insert(note);
        writeTenantAuditLog(tenantId, actorUserId, "customer.note_created",
                "客户 " + customerId + " 新增内部备注");
        return customerNoteRow(note);
    }

    /**
     * 软删除客户内部备注，先校验客户可读范围，再只更新删除标记以保留误删恢复基础数据。
     */
    public Map<String, Object> deleteTenantCustomerNote(Long tenantId, Long actorUserId, String roleCode,
                                                        Long customerId, Long noteId) {
        CustomerMapper customerMapper = requireCustomerMapper();
        loadTenantCustomerForRead(customerMapper, tenantId, customerId, actorUserId, roleCode);
        CustomerNoteMapper noteMapper = requireCustomerNoteMapper();
        CustomerNote note = noteMapper.selectOne(tenantScope(tenantId).customerNoteQuery(customerId)
                .eq("id", noteId)
                .eq("deleted", 0));
        if (note == null) {
            throw new IllegalArgumentException("客户备注不存在或已删除");
        }
        CustomerNote deletedNote = new CustomerNote();
        deletedNote.markDeleted(actorUserId, LocalDateTime.now());
        noteMapper.update(deletedNote, tenantScope(tenantId).customerNoteQuery(customerId)
                .eq("id", noteId)
                .eq("deleted", 0));
        writeTenantAuditLog(tenantId, actorUserId, "customer.note_deleted",
                "客户 " + customerId + " 删除内部备注 " + noteId);
        return row("noteId", noteId, "customerId", customerId, "deleted", true);
    }

    /**
     * 按最小 CRM 数据权限读取客户，普通成员必须同时命中本人负责人条件，owner/admin 可读租户内全部客户。
     */
    private Customer loadTenantCustomerForRead(CustomerMapper customerMapper, Long tenantId, Long customerId,
                                               Long currentUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(currentUserId, roleCode, null);
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        Customer customer = customerMapper.selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        ensureCrmOwnerReadable(customer.getOwnerUserId(), currentUserId, roleCode);
        return customer;
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可使用请求筛选，其他租户角色只能使用当前登录用户编号。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回了不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long currentUserId, String roleCode) {
        if (canReadAllCrm(roleCode)) {
            return;
        }
        if (currentUserId == null || ownerUserId == null || !currentUserId.equals(ownerUserId)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 将客户内部备注转换为接口字段，只返回协作内容和操作者编号，不暴露任何账号凭证信息。
     */
    private Map<String, Object> customerNoteRow(CustomerNote note) {
        return row(
                "id", note.getId(),
                "tenantId", note.getTenantId(),
                "customerId", note.getCustomerId(),
                "actorUserId", note.getActorUserId(),
                "content", note.getContent(),
                "createdAt", note.getCreatedAt()
        );
    }

    /**
     * 获取客户 Mapper，备注创建前必须先校验客户真实属于当前租户和当前可见范围。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
    }

    /**
     * 获取客户内部备注 Mapper，客户协作备注必须真实落库并进入时间线。
     */
    private CustomerNoteMapper requireCustomerNoteMapper() {
        CustomerNoteMapper mapper = customerNoteMapper;
        if (mapper == null && customerNoteMapperProvider != null) {
            mapper = customerNoteMapperProvider.getIfAvailable();
        }
        if (mapper == null) {
            throw new IllegalStateException("客户备注组件不可用");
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
     * 按顺序构造接口返回行，保持旧控制台接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
