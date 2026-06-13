package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户通用附件服务，统一处理客户、合同、工单和拜访资料的真实文件与元数据。
 */
@Service
public class TenantAttachmentService {
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final TenantFileStorageService fileStorageService;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<TenantAttachmentQuotaService> quotaServiceProvider;
    private ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider;
    private ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;

    /**
     * 注入附件服务依赖，附件读写始终先解析业务对象和客户数据范围。
     */
    public TenantAttachmentService(ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                   ObjectProvider<CustomerMapper> customerMapperProvider,
                                   ObjectProvider<ContractMapper> contractMapperProvider,
                                   ObjectProvider<TicketMapper> ticketMapperProvider,
                                   ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                   TenantFileStorageService fileStorageService) {
        this(attachmentMapperProvider, customerMapperProvider, contractMapperProvider, ticketMapperProvider,
                visitPlanMapperProvider, fileStorageService, null, null);
    }

    /**
     * 注入带审计和容量治理的附件服务依赖，上传、下载和删除均可留痕。
     */
    @Autowired
    public TenantAttachmentService(ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                   ObjectProvider<CustomerMapper> customerMapperProvider,
                                   ObjectProvider<ContractMapper> contractMapperProvider,
                                   ObjectProvider<TicketMapper> ticketMapperProvider,
                                   ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                   TenantFileStorageService fileStorageService,
                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                   ObjectProvider<TenantAttachmentQuotaService> quotaServiceProvider) {
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.fileStorageService = fileStorageService;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.quotaServiceProvider = quotaServiceProvider;
    }

    /**
     * 注入协作数据范围服务，附件读写沿用业务对象的负责人和共享可读范围。
     */
    @Autowired(required = false)
    public void setTenantDataScopeServiceProvider(ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider) {
        this.tenantDataScopeServiceProvider = tenantDataScopeServiceProvider;
    }

    /**
     * 注入套餐权益服务，附件上传入口会校验文件资料功能是否已开通。
     */
    @Autowired(required = false)
    public void setPlanEntitlementServiceProvider(ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 上传业务附件，文件路径由存储服务生成，前端只能提交文件名、类型和内容。
     */
    public Map<String, Object> upload(Long tenantId, Long actorUserId, String roleCode,
                                      String objectType, Long objectId, Map<String, Object> body) {
        String fileName = requiredString(body.get("fileName"), "文件名不能为空");
        String contentType = requiredString(body.get("contentType"), "文件类型不能为空");
        byte[] bytes = fileBytes(body.get("content"));
        return uploadStream(tenantId, actorUserId, roleCode, objectType, objectId, fileName, contentType,
                new ByteArrayInputStream(bytes), bytes.length);
    }

    /**
     * 流式上传业务附件，控制器传入 MultipartFile 流，服务端只保存元数据和安全 storageKey。
     */
    public Map<String, Object> uploadStream(Long tenantId, Long actorUserId, String roleCode,
                                            String objectType, Long objectId, String fileName, String contentType,
                                            InputStream inputStream, long fileSize) {
        ObjectScope scope = resolveScope(tenantId, actorUserId, roleCode, objectType, objectId);
        ensureFileFeatureEnabled(tenantId);
        String safeFileName = requiredString(fileName, "文件名不能为空");
        String declaredContentType = requiredString(contentType, "文件类型不能为空");
        TenantAttachmentQuotaService quotaService = optionalQuotaService();
        if (quotaService != null) {
            quotaService.assertTenantQuotaAvailable(tenantId, fileSize);
        }
        try (InputStream stream = inputStream) {
            TenantFileStorageService.StoredFile storedFile = fileStorageService.store(tenantId, scope.objectType,
                    scope.objectId, safeFileName, declaredContentType, stream, fileSize, LocalDate.now());
            Attachment attachment = new Attachment(null, tenantId, scope.objectType, scope.objectId, scope.customerId,
                    storedFile.getFileName(), storedFile.getContentType(), storedFile.getFileSize(),
                    storedFile.getStorageKey(), actorUserId);
            requireAttachmentMapper().insert(attachment);
            writeAudit(tenantId, actorUserId, "attachment.uploaded", scope.objectType, scope.objectId, "normal",
                    auditDetail(attachment));
            return attachmentRow(attachment);
        } catch (IOException ex) {
            throw new IllegalStateException("文件上传失败，请稍后重试", ex);
        }
    }

    /**
     * 校验文件资料功能权益，前端隐藏上传入口不能替代后端最终拦截。
     */
    private void ensureFileFeatureEnabled(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider == null
                ? null : planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureFeatureEnabled(tenantId, CommercialFeatureEntitlements.FILES_ENABLED);
        }
    }

    /**
     * 查询业务对象附件列表，只返回未软删除记录且不暴露 storageKey。
     */
    public List<Map<String, Object>> attachments(Long tenantId, Long currentUserId, String roleCode,
                                                 String objectType, Long objectId) {
        ObjectScope scope = resolveScope(tenantId, currentUserId, roleCode, objectType, objectId);
        List<Attachment> attachments = requireAttachmentMapper().selectList(new QueryWrapper<Attachment>()
                .eq("tenant_id", tenantId)
                .eq("object_type", scope.objectType)
                .eq("object_id", scope.objectId)
                .eq("deleted", false)
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (attachments == null) {
            return rows;
        }
        for (Attachment attachment : attachments) {
            if (isCurrentObjectAttachment(attachment, tenantId, scope)) {
                rows.add(attachmentRow(attachment));
            }
        }
        return rows;
    }

    /**
     * 下载业务附件，调用前会按对象范围鉴权，再用服务端保存的 storageKey 读取文件。
     */
    public Map<String, Object> download(Long tenantId, Long currentUserId, String roleCode,
                                        String objectType, Long objectId, Long attachmentId) {
        ObjectScope scope = resolveScope(tenantId, currentUserId, roleCode, objectType, objectId);
        Attachment attachment = loadAttachment(tenantId, scope, attachmentId);
        try {
            TenantFileStorageService.StoredFileContent content = fileStorageService.read(attachment.getStorageKey());
            writeAudit(tenantId, currentUserId, "attachment.downloaded", scope.objectType, scope.objectId, "normal",
                    auditDetail(attachment));
            return row("id", attachment.getId(), "fileName", attachment.getFileName(),
                    "contentType", attachment.getContentType(), "fileSize", attachment.getFileSize(),
                    "bytes", content.getBytes());
        } catch (RuntimeException exception) {
            writeAudit(tenantId, currentUserId, "attachment.download_failed", scope.objectType, scope.objectId, "high",
                    auditDetail(attachment));
            throw exception;
        }
    }

    /**
     * 流式下载业务附件，返回元数据和输入流，控制器负责写出 HTTP 响应并关闭流。
     */
    public DownloadFile downloadStream(Long tenantId, Long currentUserId, String roleCode,
                                       String objectType, Long objectId, Long attachmentId) {
        ObjectScope scope = resolveScope(tenantId, currentUserId, roleCode, objectType, objectId);
        Attachment attachment = loadAttachment(tenantId, scope, attachmentId);
        try {
            TenantFileStorageService.StoredFileStream content = fileStorageService.open(attachment.getStorageKey());
            writeAudit(tenantId, currentUserId, "attachment.downloaded", scope.objectType, scope.objectId, "normal",
                    auditDetail(attachment));
            return new DownloadFile(attachment.getId(), attachment.getFileName(), attachment.getContentType(),
                    content.getFileSize(), content.getInputStream());
        } catch (RuntimeException exception) {
            writeAudit(tenantId, currentUserId, "attachment.download_failed", scope.objectType, scope.objectId, "high",
                    auditDetail(attachment));
            throw exception;
        }
    }

    /**
     * 软删除业务附件元数据；控制器负责专用删除权限，上传人身份不绕过租户和对象数据范围。
     */
    public Map<String, Object> delete(Long tenantId, Long actorUserId, String roleCode,
                                      String objectType, Long objectId, Long attachmentId) {
        ObjectScope scope = resolveScope(tenantId, actorUserId, roleCode, objectType, objectId);
        Attachment attachment = loadAttachment(tenantId, scope, attachmentId);
        int updated = requireAttachmentMapper().update(null, new UpdateWrapper<Attachment>()
                .set("deleted", true)
                .set("deleted_at", LocalDateTime.now())
                .eq("tenant_id", tenantId)
                .eq("object_type", scope.objectType)
                .eq("object_id", scope.objectId)
                .eq("id", attachmentId)
                .eq("deleted", false));
        if (updated <= 0) {
            throw new IllegalStateException("附件删除失败，请稍后重试");
        }
        writeAudit(tenantId, actorUserId, "attachment.deleted", scope.objectType, scope.objectId, "normal",
                auditDetail(attachment));
        return row("attachmentId", attachmentId, "deleted", true);
    }

    /**
     * 读取附件元数据并限定租户、对象和未删除状态。
     */
    private Attachment loadAttachment(Long tenantId, ObjectScope scope, Long attachmentId) {
        Attachment attachment = requireAttachmentMapper().selectOne(new QueryWrapper<Attachment>()
                .eq("tenant_id", tenantId)
                .eq("object_type", scope.objectType)
                .eq("object_id", scope.objectId)
                .eq("id", attachmentId)
                .eq("deleted", false));
        if (attachment == null || !isCurrentObjectAttachment(attachment, tenantId, scope)) {
            throw new IllegalArgumentException("附件不存在或不属于当前对象");
        }
        return attachment;
    }

    /**
     * 将业务对象解析为可鉴权的客户范围，合同、工单和拜访都沿用客户范围。
     */
    private ObjectScope resolveScope(Long tenantId, Long userId, String roleCode, String objectType, Long objectId) {
        String normalized = normalizeObjectType(objectType);
        if ("customer".equals(normalized)) {
            Customer customer = loadCustomer(tenantId, objectId, userId, roleCode);
            return new ObjectScope(normalized, objectId, customer.getId());
        }
        if ("contract".equals(normalized)) {
            Contract contract = requireContractMapper().selectOne(new QueryWrapper<Contract>()
                    .eq("tenant_id", tenantId).eq("id", objectId));
            if (contract == null) {
                throw new IllegalArgumentException("合同不存在或不属于当前企业");
            }
            loadCustomer(tenantId, contract.getCustomerId(), userId, roleCode);
            return new ObjectScope(normalized, objectId, contract.getCustomerId());
        }
        if ("ticket".equals(normalized)) {
            Ticket ticket = requireTicketMapper().selectOne(new QueryWrapper<Ticket>()
                    .eq("tenant_id", tenantId).eq("id", objectId));
            if (ticket == null) {
                throw new IllegalArgumentException("工单不存在或不属于当前企业");
            }
            loadCustomer(tenantId, ticket.getCustomerId(), userId, roleCode);
            return new ObjectScope(normalized, objectId, ticket.getCustomerId());
        }
        VisitPlan plan = requireVisitPlanMapper().selectOne(new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId).eq("id", objectId));
        if (plan == null) {
            throw new IllegalArgumentException("拜访计划不存在或不属于当前企业");
        }
        loadCustomer(tenantId, plan.getCustomerId(), userId, roleCode);
        return new ObjectScope(normalized, objectId, plan.getCustomerId());
    }

    /**
     * 按角色读取客户，普通成员只能访问本人负责客户。
     */
    private Customer loadCustomer(Long tenantId, Long customerId, Long userId, String roleCode) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId).eq("id", customerId);
        Customer customer = requireCustomerMapper().selectOne(query);
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        TenantDataScopeService dataScopeService = optionalTenantDataScopeService();
        if (dataScopeService != null) {
            if (!dataScopeService.canReadObject(tenantId, userId, roleCode, "customer", customerId,
                    customer.getOwnerUserId())) {
                throw new IllegalArgumentException("客户不存在或不属于当前企业");
            }
            return customer;
        }
        if ("member".equals(roleCode) && !userId.equals(customer.getOwnerUserId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        return customer;
    }

    private TenantDataScopeService optionalTenantDataScopeService() {
        return tenantDataScopeServiceProvider == null ? null : tenantDataScopeServiceProvider.getIfAvailable();
    }

    /**
     * 规范化允许的附件对象类型，避免任意字符串参与业务分支和路径生成。
     */
    private String normalizeObjectType(String objectType) {
        if ("customer".equals(objectType) || "contract".equals(objectType) || "ticket".equals(objectType)
                || "visit_checkin".equals(objectType) || "visit_result".equals(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("附件对象类型无效");
    }

    /**
     * 从 JSON 请求中读取文件内容，兼容旧文本内容和浏览器文件选择器传入的字节数组。
     */
    private byte[] fileBytes(Object content) {
        if (content == null) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        if (content instanceof byte[]) {
            return (byte[]) content;
        }
        if (content instanceof Iterable) {
            ByteArrayOutputStream builder = new ByteArrayOutputStream();
            for (Object item : (Iterable<?>) content) {
                builder.write(byteValue(item));
            }
            return builder.toByteArray();
        }
        return String.valueOf(content).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 将 JSON 数字安全转换为单字节，拒绝越界值避免写入异常文件内容。
     */
    private byte byteValue(Object value) {
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException("文件内容不合法");
        }
        int number = ((Number) value).intValue();
        if (number < 0 || number > 255) {
            throw new IllegalArgumentException("文件内容不合法");
        }
        return (byte) number;
    }

    /**
     * 将附件元数据转换为接口行，刻意不返回 storageKey 或本地路径。
     */
    private Map<String, Object> attachmentRow(Attachment attachment) {
        return row("id", attachment.getId(), "tenantId", attachment.getTenantId(),
                "objectType", attachment.getObjectType(), "objectId", attachment.getObjectId(),
                "customerId", attachment.getCustomerId(), "fileName", attachment.getFileName(),
                "contentType", attachment.getContentType(), "fileSize", attachment.getFileSize(),
                "uploadedByUserId", attachment.getUploadedByUserId(), "createdAt", attachment.getCreatedAt());
    }

    /**
     * 对 Mapper 返回结果做二次对象边界过滤，防御异常桩或错误 SQL 返回越界记录。
     */
    private boolean isCurrentObjectAttachment(Attachment attachment, Long tenantId, ObjectScope scope) {
        return attachment != null
                && tenantId.equals(attachment.getTenantId())
                && scope.objectType.equals(attachment.getObjectType())
                && scope.objectId.equals(attachment.getObjectId())
                && !Boolean.TRUE.equals(attachment.getDeleted());
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private AttachmentMapper requireAttachmentMapper() {
        AttachmentMapper mapper = attachmentMapperProvider == null ? null : attachmentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("附件组件不可用");
        }
        return mapper;
    }

    /**
     * 获取可选容量服务，测试或早期启动未装配时不影响元数据兼容路径。
     */
    private TenantAttachmentQuotaService optionalQuotaService() {
        return quotaServiceProvider == null ? null : quotaServiceProvider.getIfAvailable();
    }

    /**
     * 写入附件审计，详情只包含文件名、大小和对象信息，不记录 storageKey 或绝对路径。
     */
    private void writeAudit(Long tenantId, Long actorUserId, String action, String objectType,
                            Long objectId, String riskLevel, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            AuditLog auditLog = new AuditLog(null, tenantId, actorUserId, action, detail);
            auditLog.markObject(objectType, objectId, riskLevel);
            mapper.insert(auditLog);
        }
    }

    /**
     * 构造附件审计摘要，不包含 storageKey、本地根目录或文件内容。
     */
    private String auditDetail(Attachment attachment) {
        return "文件=" + attachment.getFileName()
                + "，大小=" + attachment.getFileSize()
                + "，对象=" + attachment.getObjectType() + "#" + attachment.getObjectId()
                + "，附件=" + attachment.getId();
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

    private VisitPlanMapper requireVisitPlanMapper() {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访计划组件不可用");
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

    /**
     * 附件对象解析后的业务范围，后续下载鉴权和审计可复用。
     */
    private static class ObjectScope {
        private final String objectType;
        private final Long objectId;
        private final Long customerId;

        /**
         * 保存已解析对象和所属客户，避免后续重复查表。
         */
        private ObjectScope(String objectType, Long objectId, Long customerId) {
            this.objectType = objectType;
            this.objectId = objectId;
            this.customerId = customerId;
        }
    }

    /**
     * 附件下载结果，包含 HTTP 响应所需元数据和待写出的文件输入流。
     */
    public static class DownloadFile {
        private final Long id;
        private final String fileName;
        private final String contentType;
        private final long fileSize;
        private final InputStream inputStream;

        /**
         * 构造下载结果，输入流由控制器写出响应后关闭。
         */
        public DownloadFile(Long id, String fileName, String contentType, long fileSize, InputStream inputStream) {
            this.id = id;
            this.fileName = fileName;
            this.contentType = contentType;
            this.fileSize = fileSize;
            this.inputStream = inputStream;
        }

        /**
         * 返回附件元数据编号。
         */
        public Long getId() {
            return id;
        }

        /**
         * 返回服务端保存的安全文件名。
         */
        public String getFileName() {
            return fileName;
        }

        /**
         * 返回服务端判定后的安全 MIME 类型。
         */
        public String getContentType() {
            return contentType;
        }

        /**
         * 返回文件大小，用于设置下载响应长度。
         */
        public long getFileSize() {
            return fileSize;
        }

        /**
         * 返回文件输入流，调用方负责关闭。
         */
        public InputStream getInputStream() {
            return inputStream;
        }
    }
}
