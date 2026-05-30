package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户附件服务，负责客户附件元数据新增、查询和删除，不处理真实文件上传。
 */
@Service
public class TenantCustomerAttachmentService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<CustomerAttachmentMapper> customerAttachmentMapperProvider;

    /**
     * 注入客户和附件 Mapper，所有附件操作都先校验客户租户和负责人边界。
     */
    @Autowired
    public TenantCustomerAttachmentService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                           ObjectProvider<CustomerAttachmentMapper> customerAttachmentMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.customerAttachmentMapperProvider = customerAttachmentMapperProvider;
    }

    /**
     * 新增客户附件元数据，租户、客户和上传人由服务端上下文决定，前端伪造字段会被忽略。
     */
    public Map<String, Object> createAttachment(Long tenantId, Long actorUserId,
                                                Long customerId, Map<String, Object> body) {
        loadTenantCustomerForRead(tenantId, customerId, actorUserId, "owner");
        String fileName = stringValue(body.get("fileName"), "文件名不能为空");
        String storageKey = stringValue(body.get("storageKey"), "外部存储键不能为空");
        String contentType = optionalString(body.get("contentType"));
        Long fileSize = nonNegativeLong(body.get("fileSize"), "文件大小不能小于 0");
        CustomerAttachment attachment = new CustomerAttachment(null, tenantId, customerId, fileName,
                contentType, fileSize, storageKey, actorUserId);
        requireCustomerAttachmentMapper().insert(attachment);
        return attachmentRow(attachment);
    }

    /**
     * 查询当前租户当前客户附件列表，普通成员只能读取本人负责客户的附件。
     */
    public List<Map<String, Object>> attachments(Long tenantId, Long currentUserId,
                                                 String roleCode, Long customerId) {
        loadTenantCustomerForRead(tenantId, customerId, currentUserId, roleCode);
        List<CustomerAttachment> attachments = requireCustomerAttachmentMapper()
                .selectList(tenantScope(tenantId).customerAttachmentQuery(customerId).orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (attachments == null) {
            return rows;
        }
        for (CustomerAttachment attachment : attachments) {
            if (isCurrentCustomerAttachment(attachment, tenantId, customerId)) {
                rows.add(attachmentRow(attachment));
            }
        }
        return rows;
    }

    /**
     * 删除当前租户当前客户附件元数据，删除条件同时绑定租户、客户和附件编号。
     */
    public Map<String, Object> deleteAttachment(Long tenantId, Long actorUserId,
                                                String roleCode, Long customerId, Long attachmentId) {
        loadTenantCustomerForRead(tenantId, customerId, actorUserId, roleCode);
        CustomerAttachmentMapper mapper = requireCustomerAttachmentMapper();
        CustomerAttachment attachment = mapper.selectOne(attachmentIdentityQuery(tenantId, customerId, attachmentId));
        if (attachment == null) {
            throw new IllegalArgumentException("附件不存在或不属于当前客户");
        }
        int deleted = mapper.delete(attachmentIdentityQuery(tenantId, customerId, attachmentId));
        if (deleted <= 0) {
            throw new IllegalStateException("附件删除失败，请稍后重试");
        }
        return row("tenantId", tenantId, "customerId", customerId, "attachmentId", attachmentId, "deleted", true);
    }

    /**
     * 按当前租户和负责人范围读取客户，避免附件挂载或读取到无权客户。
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
     * 判断当前角色是否可读取租户内全部 CRM 客户。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode)
                || "admin".equals(roleCode) || "tenant_admin".equals(roleCode);
    }

    /**
     * 构造附件身份查询条件，所有删除和加载都必须包含租户、客户和附件编号。
     */
    private QueryWrapper<CustomerAttachment> attachmentIdentityQuery(Long tenantId, Long customerId, Long attachmentId) {
        return tenantScope(tenantId).customerAttachmentQuery(customerId).eq("id", attachmentId);
    }

    /**
     * 对附件查询结果做租户和客户二次过滤，防御异常 Mapper 返回越界数据。
     */
    private boolean isCurrentCustomerAttachment(CustomerAttachment attachment, Long tenantId, Long customerId) {
        return attachment != null
                && tenantId.equals(attachment.getTenantId())
                && customerId.equals(attachment.getCustomerId());
    }

    /**
     * 将附件元数据转换为接口字段，不返回任何真实文件内容。
     */
    private Map<String, Object> attachmentRow(CustomerAttachment attachment) {
        return row("id", attachment.getId(), "tenantId", attachment.getTenantId(),
                "customerId", attachment.getCustomerId(), "fileName", attachment.getFileName(),
                "contentType", attachment.getContentType(), "fileSize", attachment.getFileSize(),
                "storageKey", attachment.getStorageKey(),
                "uploadedByUserId", attachment.getUploadedByUserId(),
                "createdAt", attachment.getCreatedAt());
    }

    /**
     * 获取客户 Mapper，附件操作必须先确认客户真实属于当前租户。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取附件 Mapper，附件元数据必须真实读写附件表。
     */
    private CustomerAttachmentMapper requireCustomerAttachmentMapper() {
        CustomerAttachmentMapper mapper = customerAttachmentMapperProvider == null
                ? null : customerAttachmentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户附件组件不可用");
        }
        return mapper;
    }

    /**
     * 创建当前租户查询工厂，客户附件读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取必填文本参数，空白值返回稳定业务错误。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一按未填写处理。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取非负长整型字段，附件大小为空时按 0 保存。
     */
    private Long nonNegativeLong(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0L;
        }
        long parsed = Long.parseLong(String.valueOf(value));
        if (parsed < 0) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 按顺序构造接口返回行，保持响应字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
