package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerCommunicationMapper;
import com.aicode.saas.module.crm.mapper.CustomerBusinessRecordMapper;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerScoreHistoryMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.ObjectTagMapper;
import com.aicode.saas.module.crm.mapper.TagMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.aicode.saas.module.crm.model.CustomerCommunication;
import com.aicode.saas.module.crm.model.CustomerBusinessRecord;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.ObjectTag;
import com.aicode.saas.module.crm.model.Tag;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.service.support.ConsoleCsvExporter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户查询服务，负责当前租户客户列表、分页和详情读取的数据边界与展示字段组装。
 */
@Service
public class TenantCustomerQueryService {
    private static final int DEFAULT_STALE_CUSTOMER_DAYS = 30;
    private static final int DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT = 65;
    private static final int DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT = 20;
    private static final int DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT = 35;

    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<ContactMapper> contactMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<CustomerOwnerHistoryMapper> customerOwnerHistoryMapperProvider;
    private final ObjectProvider<CustomerNoteMapper> customerNoteMapperProvider;
    private final ObjectProvider<CustomerScoreHistoryMapper> customerScoreHistoryMapperProvider;
    private final ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private ObjectProvider<CustomerCommunicationMapper> customerCommunicationMapperProvider;
    private ObjectProvider<CustomerBusinessRecordMapper> customerBusinessRecordMapperProvider;
    private ObjectProvider<CustomerLifecycleHistoryMapper> customerLifecycleHistoryMapperProvider;
    private ObjectProvider<CustomerAttachmentMapper> customerAttachmentMapperProvider;
    private ObjectProvider<ObjectTagMapper> objectTagMapperProvider;
    private ObjectProvider<TagMapper> tagMapperProvider;
    private ObjectProvider<ContractMapper> contractMapperProvider;
    private ObjectProvider<TenantTicketService> tenantTicketServiceProvider;
    private ObjectProvider<TenantCustomerSuccessService> tenantCustomerSuccessServiceProvider;
    private ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;
    private ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider;
    private ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider;

    /**
     * 注入客户查询依赖，所有客户读路径都必须从服务端租户和当前角色范围构造查询条件。
     */
    @Autowired
    public TenantCustomerQueryService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                      ObjectProvider<ContactMapper> contactMapperProvider,
                                      ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                      ObjectProvider<LeadMapper> leadMapperProvider,
                                      ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                      ObjectProvider<CustomerOwnerHistoryMapper> customerOwnerHistoryMapperProvider,
                                      ObjectProvider<CustomerNoteMapper> customerNoteMapperProvider,
                                      ObjectProvider<CustomerScoreHistoryMapper> customerScoreHistoryMapperProvider,
                                      ObjectProvider<OpportunityStageHistoryMapper> opportunityStageHistoryMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.contactMapperProvider = contactMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.customerOwnerHistoryMapperProvider = customerOwnerHistoryMapperProvider;
        this.customerNoteMapperProvider = customerNoteMapperProvider;
        this.customerScoreHistoryMapperProvider = customerScoreHistoryMapperProvider;
        this.opportunityStageHistoryMapperProvider = opportunityStageHistoryMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 保留基础客户查询测试构造器，未注入时间线依赖时只启用客户基础读能力。
     */
    public TenantCustomerQueryService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider) {
        this(customerMapperProvider, userAccountMapperProvider, null, null, null, null,
                null, null, null, null, null, null);
    }

    /**
     * 注入客户查询和导入导出依赖，审计和套餐权益缺失时保持无数据库测试兼容。
     */
    public TenantCustomerQueryService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                      ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this(customerMapperProvider, userAccountMapperProvider, null, null, null, null,
                null, null, null, null, auditLogMapperProvider, planEntitlementServiceProvider);
    }

    /**
     * 查询租户客户列表，可在当前租户范围内按客户名称或联系人做关键字搜索。
     */
    public List<Map<String, Object>> tenantCustomers(Long tenantId, String keyword,
                                                     Long currentUserId, String roleCode) {
        QueryWrapper<Customer> query = tenantCustomerQuery(tenantId, keyword, null,
                effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null),
                sharedObjectIds(tenantId, currentUserId, "customer")).orderByDesc("created_at");
        List<Customer> customers = requireCustomerMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            rows.add(customerRow(customer));
        }
        return rows;
    }

    /**
     * 分页查询当前租户客户，普通成员只能看到本人负责客户，优先级筛选不能扩大租户边界。
     */
    public Map<String, Object> tenantCustomersPage(Long tenantId, String keyword, String priority, long page,
                                                   long pageSize, Long currentUserId, String roleCode) {
        long normalizedPage = normalizePageNumber(page);
        long normalizedPageSize = normalizePageSize(pageSize);
        QueryWrapper<Customer> query = tenantCustomerQuery(tenantId, keyword, priority,
                effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null),
                sharedObjectIds(tenantId, currentUserId, "customer")).orderByDesc("created_at");
        Page<Customer> pageResult = requireCustomerMapper()
                .selectPage(new Page<Customer>(normalizedPage, normalizedPageSize), query);
        List<Map<String, Object>> records = new ArrayList<>();
        for (Customer customer : pageResult.getRecords()) {
            records.add(customerRow(customer));
        }
        return row(
                "records", records,
                "total", pageResult.getTotal(),
                "page", pageResult.getCurrent(),
                "pageSize", pageResult.getSize()
        );
    }

    /**
     * 查询当前租户客户详情，普通成员只能读取本人负责客户，owner/admin 可读取租户内全部客户。
     */
    public Map<String, Object> tenantCustomerDetail(Long tenantId, Long customerId,
                                                    Long currentUserId, String roleCode) {
        Customer customer = loadTenantCustomerForRead(requireCustomerMapper(), tenantId, customerId,
                currentUserId, roleCode);
        Map<String, Object> detail = customerRow(customer);
        List<Map<String, Object>> contacts = customer360Contacts(tenantId, customerId);
        List<Map<String, Object>> notes = customer360Notes(tenantId, customerId);
        List<Map<String, Object>> followTasks = customer360FollowTasks(tenantId, customerId);
        List<Map<String, Object>> opportunities = customer360Opportunities(tenantId, customerId);
        List<Map<String, Object>> ownerHistories = customer360OwnerHistories(tenantId, customerId);
        List<Map<String, Object>> businessRecords = customer360BusinessRecords(tenantId, customerId);
        List<Map<String, Object>> attachments = customer360Attachments(tenantId, customerId);
        List<Map<String, Object>> tags = customer360Tags(tenantId, customerId);
        List<Map<String, Object>> contracts = customer360Contracts(tenantId, customerId);
        List<Map<String, Object>> tickets = customer360Tickets(tenantId, customerId);
        List<Map<String, Object>> successVisits = customer360SuccessVisits(tenantId, customerId);
        Map<String, Object> satisfactionTrend = customer360SatisfactionTrend(tenantId, customerId);
        detail.put("contacts", contacts);
        detail.put("notes", notes);
        detail.put("followTasks", followTasks);
        detail.put("opportunities", opportunities);
        detail.put("sourceLead", customer360SourceLead(tenantId, customer));
        detail.put("ownerHistories", ownerHistories);
        detail.put("businessRecords", businessRecords);
        detail.put("attachments", attachments);
        detail.put("tags", tags);
        detail.put("contracts", contracts);
        detail.put("tickets", tickets);
        detail.put("successVisits", successVisits);
        detail.put("satisfactionTrend", satisfactionTrend);
        detail.put("customer360Summary", customer360Summary(contacts, notes, followTasks, opportunities,
                ownerHistories, attachments, tags, contracts, tickets, successVisits, satisfactionTrend));
        return detail;
    }

    /**
     * 注入 CRM 数据范围依赖，按角色数据范围和部门结构收敛客户、商机等读取路径。
     */
    @Autowired(required = false)
    public void setDataScopeDependencies(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                         ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                         ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
    }

    /**
     * 注入协作数据范围服务，客户读取在负责人范围外允许显式共享对象补充放行。
     */
    @Autowired(required = false)
    public void setTenantDataScopeServiceProvider(ObjectProvider<TenantDataScopeService> tenantDataScopeServiceProvider) {
        this.tenantDataScopeServiceProvider = tenantDataScopeServiceProvider;
    }

    /**
     * 注入客户业务记录 Mapper，用于客户 360 详情展示合同或服务记录摘要。
     */
    @Autowired(required = false)
    public void setCustomerBusinessRecordMapperProvider(ObjectProvider<CustomerBusinessRecordMapper> customerBusinessRecordMapperProvider) {
        this.customerBusinessRecordMapperProvider = customerBusinessRecordMapperProvider;
    }

    /**
     * 注入客户生命周期历史 Mapper，用于客户时间线展示生命周期调整轨迹。
     */
    @Autowired(required = false)
    public void setCustomerLifecycleHistoryMapperProvider(ObjectProvider<CustomerLifecycleHistoryMapper> customerLifecycleHistoryMapperProvider) {
        this.customerLifecycleHistoryMapperProvider = customerLifecycleHistoryMapperProvider;
    }

    /**
     * 注入客户 360 扩展 Mapper，用于详情聚合附件、标签和合同。
     */
    @Autowired(required = false)
    public void setCustomer360ExtensionProviders(ObjectProvider<CustomerAttachmentMapper> customerAttachmentMapperProvider,
                                                 ObjectProvider<ObjectTagMapper> objectTagMapperProvider,
                                                 ObjectProvider<TagMapper> tagMapperProvider,
                                                 ObjectProvider<ContractMapper> contractMapperProvider) {
        this.customerAttachmentMapperProvider = customerAttachmentMapperProvider;
        this.objectTagMapperProvider = objectTagMapperProvider;
        this.tagMapperProvider = tagMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
    }

    /**
     * 注入工单服务，用于客户 360 展示未关闭工单和最近工单。
     */
    @Autowired(required = false)
    public void setTenantTicketServiceProvider(ObjectProvider<TenantTicketService> tenantTicketServiceProvider) {
        this.tenantTicketServiceProvider = tenantTicketServiceProvider;
    }

    /**
     * 注入客户成功回访服务，用于客户 360 展示满意度趋势和最近回访。
     */
    @Autowired(required = false)
    public void setTenantCustomerSuccessServiceProvider(ObjectProvider<TenantCustomerSuccessService> tenantCustomerSuccessServiceProvider) {
        this.tenantCustomerSuccessServiceProvider = tenantCustomerSuccessServiceProvider;
    }

    /**
     * 聚合客户联系人摘要，详情页只消费当前租户当前客户下的数据。
     */
    private List<Map<String, Object>> customer360Contacts(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        ContactMapper mapper = optionalMapper(contactMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<Contact> contacts = mapper.selectList(tenantScope(tenantId).contactQuery(customerId).orderByDesc("is_primary"));
        if (contacts == null) {
            return rows;
        }
        for (Contact contact : contacts) {
            if (contact != null && tenantId.equals(contact.getTenantId()) && customerId.equals(contact.getCustomerId())) {
                rows.add(row("id", contact.getId(), "name", contact.getName(), "title", contact.getTitle(),
                        "phone", contact.getPhone(), "email", contact.getEmail(),
                        "primary", Boolean.TRUE.equals(contact.getPrimaryContact()),
                        "createdAt", contact.getCreatedAt()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户内部备注摘要，跨客户或跨租户返回会被二次过滤。
     */
    private List<Map<String, Object>> customer360Notes(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        CustomerNoteMapper mapper = optionalMapper(customerNoteMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<CustomerNote> notes = mapper.selectList(tenantScope(tenantId).customerNoteQuery(customerId)
                .orderByDesc("created_at"));
        if (notes == null) {
            return rows;
        }
        for (CustomerNote note : notes) {
            if (note != null && tenantId.equals(note.getTenantId()) && customerId.equals(note.getCustomerId())) {
                rows.add(row("id", note.getId(), "actorUserId", note.getActorUserId(),
                        "content", note.getContent(), "createdAt", note.getCreatedAt()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户来源的跟进任务，用于详情页直接看到待办和历史动作。
     */
    private List<Map<String, Object>> customer360FollowTasks(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        FollowTaskMapper mapper = optionalMapper(followTaskMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<FollowTask> tasks = mapper.selectList(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customerId)
                .orderByDesc("due_at"));
        if (tasks == null) {
            return rows;
        }
        for (FollowTask task : tasks) {
            if (task != null && tenantId.equals(task.getTenantId())
                    && "customer".equals(task.getSourceType()) && customerId.equals(task.getSourceId())) {
                rows.add(row("id", task.getId(), "ownerUserId", task.getOwnerUserId(),
                        "title", task.getTitle(), "content", task.getContent(), "dueAt", task.getDueAt(),
                        "status", task.getStatus(), "completedAt", task.getCompletedAt()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户关联商机，开放商机和历史商机都进入客户 360 基础视图。
     */
    private List<Map<String, Object>> customer360Opportunities(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        OpportunityMapper mapper = optionalMapper(opportunityMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<Opportunity> opportunities = mapper.selectList(tenantScope(tenantId).opportunityQuery()
                .eq("customer_id", customerId)
                .orderByDesc("updated_at"));
        if (opportunities == null) {
            return rows;
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && tenantId.equals(opportunity.getTenantId())
                    && customerId.equals(opportunity.getCustomerId())) {
                rows.add(row("id", opportunity.getId(), "name", opportunity.getName(),
                        "ownerUserId", opportunity.getOwnerUserId(), "amountCent", safeAmountCent(opportunity),
                        "pipelineCode", opportunity.getPipelineCode(), "stage", opportunity.getStage(),
                        "stageName", opportunityStageName(opportunity.getStage()), "status", opportunity.getStatus(),
                        "expectedCloseDate", opportunity.getExpectedCloseDate(), "nextFollowAt", opportunity.getNextFollowAt()));
            }
        }
        return rows;
    }

    /**
     * 读取客户来源线索，来源为空或组件缺失时返回空对象，避免详情页额外失败。
     */
    private Map<String, Object> customer360SourceLead(Long tenantId, Customer customer) {
        if (customer.getSourceLeadId() == null) {
            return null;
        }
        LeadMapper mapper = optionalMapper(leadMapperProvider);
        if (mapper == null) {
            return null;
        }
        Lead lead = mapper.selectOne(tenantScope(tenantId).leadQuery().eq("id", customer.getSourceLeadId()));
        if (lead == null || !tenantId.equals(lead.getTenantId()) || !customer.getSourceLeadId().equals(lead.getId())) {
            return null;
        }
        return row("id", lead.getId(), "name", lead.getName(), "source", lead.getSource(),
                "ownerUserId", lead.getOwnerUserId(), "status", lead.getStatus(), "createdAt", lead.getCreatedAt());
    }

    /**
     * 聚合客户负责人历史，先按租户客户查询，再二次过滤异常数据。
     */
    private List<Map<String, Object>> customer360OwnerHistories(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        CustomerOwnerHistoryMapper mapper = optionalMapper(customerOwnerHistoryMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<CustomerOwnerHistory> histories = mapper.selectList(tenantScope(tenantId)
                .customerOwnerHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        if (histories == null) {
            return rows;
        }
        for (CustomerOwnerHistory history : histories) {
            if (history != null && tenantId.equals(history.getTenantId()) && customerId.equals(history.getCustomerId())) {
                rows.add(row("id", history.getId(), "fromOwnerUserId", history.getFromOwnerUserId(),
                        "toOwnerUserId", history.getToOwnerUserId(), "actorUserId", history.getActorUserId(),
                        "transferReason", history.getTransferReason(), "changedAt", history.getChangedAt()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户业务记录摘要，详情页用它展示合同金额、状态和周期。
     */
    private List<Map<String, Object>> customer360BusinessRecords(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        CustomerBusinessRecordMapper mapper = optionalMapper(customerBusinessRecordMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<CustomerBusinessRecord> records = mapper.selectList(tenantScope(tenantId)
                .customerBusinessRecordQuery(customerId)
                .orderByDesc("created_at"));
        if (records == null) {
            return rows;
        }
        for (CustomerBusinessRecord record : records) {
            if (record != null && tenantId.equals(record.getTenantId()) && customerId.equals(record.getCustomerId())) {
                rows.add(row("id", record.getId(), "opportunityId", record.getOpportunityId(),
                        "recordName", record.getRecordName(), "amountCent", record.getAmountCent(),
                        "recordStatus", record.getRecordStatus(), "startDate", record.getStartDate(),
                        "endDate", record.getEndDate(), "createdByUserId", record.getCreatedByUserId(),
                        "createdAt", record.getCreatedAt()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户附件元数据，客户 360 只展示文件元信息和存储键，不读取真实文件内容。
     */
    private List<Map<String, Object>> customer360Attachments(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        CustomerAttachmentMapper mapper = optionalMapper(customerAttachmentMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<CustomerAttachment> attachments = mapper.selectList(tenantScope(tenantId)
                .customerAttachmentQuery(customerId)
                .orderByDesc("created_at"));
        if (attachments == null) {
            return rows;
        }
        for (CustomerAttachment attachment : attachments) {
            if (attachment != null && tenantId.equals(attachment.getTenantId()) && customerId.equals(attachment.getCustomerId())) {
                rows.add(row("id", attachment.getId(), "fileName", attachment.getFileName(),
                        "contentType", attachment.getContentType(), "fileSize", attachment.getFileSize(),
                        "storageKey", attachment.getStorageKey(), "uploadedByUserId", attachment.getUploadedByUserId(),
                        "createdAt", attachment.getCreatedAt()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户标签，先读取对象标签关系，再按当前租户过滤标签定义。
     */
    private List<Map<String, Object>> customer360Tags(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        ObjectTagMapper objectTagMapper = optionalMapper(objectTagMapperProvider);
        TagMapper tagMapper = optionalMapper(tagMapperProvider);
        if (objectTagMapper == null || tagMapper == null) {
            return rows;
        }
        List<ObjectTag> objectTags = objectTagMapper.selectList(new QueryWrapper<ObjectTag>()
                .eq("tenant_id", tenantId)
                .eq("object_type", "customer")
                .eq("object_id", customerId));
        if (objectTags == null) {
            return rows;
        }
        for (ObjectTag objectTag : objectTags) {
            if (objectTag == null || !tenantId.equals(objectTag.getTenantId()) || !customerId.equals(objectTag.getObjectId())) {
                continue;
            }
            Tag tag = tagMapper.selectOne(new QueryWrapper<Tag>()
                    .eq("tenant_id", tenantId)
                    .eq("id", objectTag.getTagId())
                    .eq("status", "active"));
            if (tag != null && tenantId.equals(tag.getTenantId())) {
                rows.add(row("id", tag.getId(), "tagName", tag.getTagName(), "color", tag.getColor()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户合同记录，让合同能反向进入客户 360 详情。
     */
    private List<Map<String, Object>> customer360Contracts(Long tenantId, Long customerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        ContractMapper mapper = optionalMapper(contractMapperProvider);
        if (mapper == null) {
            return rows;
        }
        List<Contract> contracts = mapper.selectList(new QueryWrapper<Contract>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("created_at"));
        if (contracts == null) {
            return rows;
        }
        for (Contract contract : contracts) {
            if (contract != null && tenantId.equals(contract.getTenantId()) && customerId.equals(contract.getCustomerId())) {
                rows.add(row("id", contract.getId(), "contractNo", contract.getContractNo(),
                        "contractName", contract.getContractName(), "amountCent", contract.getAmountCent(),
                        "contractStatus", contract.getContractStatus(), "signedDate", contract.getSignedDate(),
                        "effectiveDate", contract.getEffectiveDate(), "expireDate", contract.getExpireDate()));
            }
        }
        return rows;
    }

    /**
     * 聚合客户工单记录，组件缺失时返回空列表以兼容旧部署。
     */
    private List<Map<String, Object>> customer360Tickets(Long tenantId, Long customerId) {
        TenantTicketService service = tenantTicketServiceProvider == null ? null : tenantTicketServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.customerTickets(tenantId, customerId);
    }

    /**
     * 聚合客户成功回访记录，组件缺失时返回空列表以兼容未启用客户成功模块的租户。
     */
    private List<Map<String, Object>> customer360SuccessVisits(Long tenantId, Long customerId) {
        TenantCustomerSuccessService service = tenantCustomerSuccessServiceProvider == null
                ? null : tenantCustomerSuccessServiceProvider.getIfAvailable();
        return service == null ? new ArrayList<Map<String, Object>>() : service.customerVisits(tenantId, customerId);
    }

    /**
     * 聚合客户满意度趋势，组件缺失时返回空指标避免详情接口中断。
     */
    private Map<String, Object> customer360SatisfactionTrend(Long tenantId, Long customerId) {
        TenantCustomerSuccessService service = tenantCustomerSuccessServiceProvider == null
                ? null : tenantCustomerSuccessServiceProvider.getIfAvailable();
        return service == null ? row("latestScore", null, "averageScore", null, "visitCount", 0)
                : service.satisfactionTrend(tenantId, customerId);
    }

    /**
     * 汇总客户 360 顶部指标，帮助前端快速展示当前客户关系完整度和推进规模。
     */
    private Map<String, Object> customer360Summary(List<Map<String, Object>> contacts,
                                                   List<Map<String, Object>> notes,
                                                   List<Map<String, Object>> followTasks,
                                                   List<Map<String, Object>> opportunities,
                                                   List<Map<String, Object>> ownerHistories,
                                                   List<Map<String, Object>> attachments,
                                                   List<Map<String, Object>> tags,
                                                   List<Map<String, Object>> contracts,
                                                   List<Map<String, Object>> tickets,
                                                   List<Map<String, Object>> successVisits,
                                                   Map<String, Object> satisfactionTrend) {
        int openOpportunityCount = 0;
        long openOpportunityAmountCent = 0L;
        for (Map<String, Object> opportunity : opportunities) {
            if ("open".equals(opportunity.get("status"))) {
                openOpportunityCount++;
                openOpportunityAmountCent += safeLong(opportunity.get("amountCent"));
            }
        }
        int openTicketCount = 0;
        for (Map<String, Object> ticket : tickets) {
            if (!"resolved".equals(ticket.get("ticketStatus")) && !"closed".equals(ticket.get("ticketStatus"))) {
                openTicketCount++;
            }
        }
        return row("contactCount", contacts.size(), "noteCount", notes.size(),
                "followTaskCount", followTasks.size(), "opportunityCount", opportunities.size(),
                "openOpportunityCount", openOpportunityCount,
                "openOpportunityAmountCent", openOpportunityAmountCent,
                "ownerHistoryCount", ownerHistories.size(),
                "attachmentCount", attachments.size(), "tagCount", tags.size(),
                "contractCount", contracts.size(),
                "ticketCount", tickets.size(), "openTicketCount", openTicketCount,
                "successVisitCount", successVisits.size(),
                "latestSatisfactionScore", satisfactionTrend.get("latestScore"),
                "averageSatisfactionScore", satisfactionTrend.get("averageScore"));
    }

    /**
     * 查询客户时间线，先复用客户读取权限守卫，再在当前租户边界内聚合客户生命周期事件。
     */
    public List<Map<String, Object>> tenantCustomerTimeline(Long tenantId, Long customerId,
                                                            Long currentUserId, String roleCode) {
        Customer customer = loadTenantCustomerForRead(requireCustomerMapper(), tenantId, customerId,
                currentUserId, roleCode);
        List<Map<String, Object>> events = new ArrayList<>();
        addCustomerCreatedTimelineEvent(events, customer);
        addSourceLeadTimelineEvent(events, tenantId, customer);
        addContactTimelineEvents(events, tenantId, customerId);
        addOpportunityTimelineEvents(events, tenantId, customerId);
        addCustomerFollowTaskTimelineEvents(events, tenantId, customerId);
        addCustomerOwnerTimelineEvents(events, tenantId, customerId);
        addCustomerLifecycleTimelineEvents(events, tenantId, customerId);
        addCustomerNoteTimelineEvents(events, tenantId, customerId);
        addCustomerCommunicationTimelineEvents(events, tenantId, customerId);
        addCustomerScoreTimelineEvents(events, tenantId, customerId);
        addVisitCheckinTimelineEvents(events, tenantId, customerId);
        addOpportunityStageTimelineEvents(events, tenantId, customerId);
        addCustomerMergeTimelineEvents(events, tenantId, customerId);
        events.sort(Comparator.comparing(this::timelineOccurredAtForSort).reversed());
        return events;
    }

    /**
     * 注入客户沟通记录 Mapper，用于客户时间线补充电话、邮件、会议、IM 等互动历史。
     */
    @Autowired(required = false)
    public void setCustomerCommunicationMapperProvider(ObjectProvider<CustomerCommunicationMapper> customerCommunicationMapperProvider) {
        this.customerCommunicationMapperProvider = customerCommunicationMapperProvider;
    }

    /**
     * 注入拜访签到 Mapper，用于客户时间线展示移动外勤到访记录。
     */
    @Autowired(required = false)
    public void setVisitCheckinMapperProvider(ObjectProvider<VisitCheckinMapper> visitCheckinMapperProvider) {
        this.visitCheckinMapperProvider = visitCheckinMapperProvider;
    }

    /**
     * 查询当前租户重点客户视图，只返回当前角色可见范围内的 high/vip 客户，并补充推进中商机摘要。
     */
    public List<Map<String, Object>> tenantPriorityCustomers(Long tenantId, Long currentUserId, String roleCode) {
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null);
        List<Customer> customers = filterReadableCustomers(requireCustomerMapper()
                .selectList(tenantCustomerQuery(tenantId, null, null, ownerScope)), tenantId, ownerScope);
        List<Opportunity> opportunities = loadReadableOpportunities(tenantId, ownerScope);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            String priority = customerPriority(customer);
            if (!"vip".equals(priority) && !"high".equals(priority)) {
                continue;
            }
            Map<String, Object> opportunitySummary = priorityCustomerOpportunitySummary(customer, opportunities);
            Map<String, Object> row = priorityCustomerRow(customer,
                    safeLong(opportunitySummary.get("openOpportunityAmountCent")));
            row.putAll(opportunitySummary);
            rows.add(row);
        }
        rows.sort((left, right) -> priorityCustomerSortScore(right) - priorityCustomerSortScore(left));
        return rows;
    }

    /**
     * 导出当前租户客户，先校验套餐导出权益，再按当前角色范围生成 CSV 并记录审计。
     */
    public Map<String, Object> exportTenantCustomers(Long tenantId, Long actorUserId, String roleCode) {
        ensureExportFeatureEnabled(tenantId);
        consumeMonthlyExportQuota(tenantId);
        List<Customer> customers = requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, null, null,
                effectiveCrmOwnerScope(tenantId, actorUserId, roleCode, null)).orderByDesc("created_at"));
        writeTenantAuditLog(tenantId, actorUserId, "customer.exported",
                "导出客户 " + customers.size() + " 条");
        return row(
                "filename", "customers-" + tenantId + ".csv",
                "content", customerExportCsv(customers),
                "count", customers.size()
        );
    }

    /**
     * 导入当前租户客户 CSV，先完整校验所有行再写入，租户和负责人强制来自服务端登录态。
     */
    @Transactional
    public Map<String, Object> importTenantCustomers(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String content = stringValue(body == null ? null : body.get("content"), "导入 CSV 内容不能为空");
        List<Customer> customers = parseCustomerImportCsv(tenantId, actorUserId, content);
        if (customers.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要一条客户数据");
        }
        CustomerMapper customerMapper = requireCustomerMapper();
        try {
            for (Customer customer : customers) {
                customerMapper.insert(customer);
            }
        } catch (RuntimeException ex) {
            // 导入异常只返回业务可理解的通用提示，避免 SQL、驱动堆栈或表结构细节暴露给前端。
            throw new IllegalStateException("客户导入失败，请稍后重试");
        }
        writeTenantAuditLog(tenantId, actorUserId, "customer.imported",
                "导入客户 " + customers.size() + " 条");
        return row("tenantId", tenantId, "count", customers.size());
    }

    /**
     * 按最小 CRM 数据权限读取客户，普通成员必须同时命中本人负责人条件。
     */
    private Customer loadTenantCustomerForRead(CustomerMapper customerMapper, Long tenantId, Long customerId,
                                               Long currentUserId, String roleCode) {
        List<Long> ownerScope = effectiveCrmOwnerScope(tenantId, currentUserId, roleCode, null);
        List<Long> sharedObjectIds = sharedObjectIds(tenantId, currentUserId, "customer");
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery().eq("id", customerId);
        applyOwnerOrSharedScope(query, ownerScope, sharedObjectIds);
        Customer customer = customerMapper.selectOne(query);
        if (customer == null) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        ensureCrmObjectReadable("customer", customer.getId(), customer.getOwnerUserId(),
                tenantId, currentUserId, roleCode);
        return customer;
    }

    /**
     * 构造客户查询条件，列表、分页和详情入口共用同一套租户隔离和关键字搜索语义。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, String keyword,
                                                       String priority, List<Long> ownerUserIds) {
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQueryWithOwners(ownerUserIds);
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (!normalizedKeyword.isEmpty()) {
            // 搜索条件必须附着在当前租户条件之后，避免关键字查询扩大到其他企业客户。
            query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("contact_name", normalizedKeyword));
        }
        String normalizedPriority = normalizeCustomerPriorityFilter(priority);
        if (normalizedPriority != null) {
            query.eq("priority", normalizedPriority);
        }
        return query;
    }

    /**
     * 构造客户查询条件，负责人范围之外追加显式共享客户 ID，保证协作人能进入业务列表。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, String keyword,
                                                       String priority, List<Long> ownerUserIds,
                                                       List<Long> sharedObjectIds) {
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery();
        applyOwnerOrSharedScope(query, ownerUserIds, sharedObjectIds);
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (!normalizedKeyword.isEmpty()) {
            query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("contact_name", normalizedKeyword));
        }
        String normalizedPriority = normalizeCustomerPriorityFilter(priority);
        if (normalizedPriority != null) {
            query.eq("priority", normalizedPriority);
        }
        return query;
    }

    /**
     * 将客户实体转换为租户 CRM 列表字段，保留旧控制台入口返回字段兼容前端。
     */
    private Map<String, Object> customerRow(Customer customer) {
        String priority = customerPriority(customer);
        return row(
                "id", customer.getId(),
                "tenantId", customer.getTenantId(),
                "name", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(),
                "owner", actorName(customer.getOwnerUserId()),
                "sourceLeadId", customer.getSourceLeadId(),
                "contactName", customer.getContactName(),
                "priority", priority,
                "priorityName", customerPriorityName(priority),
                "industry", customer.getIndustry(),
                "region", customer.getRegion(),
                "companySize", customer.getCompanySize(),
                "customerType", customer.getCustomerType(),
                "lifecycleStage", customer.getLifecycleStage(),
                "source", customer.getSource(),
                "lastDealAt", customer.getLastDealAt(),
                "healthStatus", customer.getHealthStatus(),
                "createdAt", customer.getCreatedAt(),
                "lastFollowAt", null,
                "unfollowedDays", unfollowedDays(customer.getCreatedAt()),
                "activityStatus", "normal",
                "activityStatusName", "正常跟进",
                "customerScore", customerScore(priority),
                "customerScoreLevel", customerScoreLevel(customerScore(priority)),
                "customerScoreFactors", customerScoreFactors(priority)
        );
    }

    /**
     * 将重点客户转换为销售工作台专用展示字段，客户评分只作为派生指标返回。
     */
    private Map<String, Object> priorityCustomerRow(Customer customer, long openOpportunityAmountCent) {
        Map<String, Object> activity = priorityCustomerActivitySummary(customer);
        int score = priorityCustomerScore(customer, safeLong(activity.get("unfollowedDays")), openOpportunityAmountCent);
        String priority = customerPriority(customer);
        return row(
                "id", customer.getId(),
                "tenantId", customer.getTenantId(),
                "name", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(),
                "owner", actorName(customer.getOwnerUserId()),
                "sourceLeadId", customer.getSourceLeadId(),
                "contactName", customer.getContactName(),
                "priority", priority,
                "priorityName", priorityCustomerPriorityName(priority),
                "industry", customer.getIndustry(),
                "region", customer.getRegion(),
                "companySize", customer.getCompanySize(),
                "customerType", customer.getCustomerType(),
                "lifecycleStage", customer.getLifecycleStage(),
                "source", customer.getSource(),
                "lastDealAt", customer.getLastDealAt(),
                "healthStatus", customer.getHealthStatus(),
                "createdAt", customer.getCreatedAt(),
                "lastFollowAt", activity.get("lastFollowAt"),
                "unfollowedDays", activity.get("unfollowedDays"),
                "activityStatus", activity.get("activityStatus"),
                "activityStatusName", activity.get("activityStatusName"),
                "customerScore", score,
                "customerScoreLevel", priorityCustomerScoreLevel(score),
                "customerScoreFactors", priorityCustomerScoreFactors(customer, safeLong(activity.get("unfollowedDays")),
                        openOpportunityAmountCent)
        );
    }

    /**
     * 汇总单个重点客户的推进中商机数量、金额和最近预计成交日期。
     */
    private Map<String, Object> priorityCustomerOpportunitySummary(Customer customer, List<Opportunity> opportunities) {
        int openCount = 0;
        long openAmountCent = 0L;
        LocalDate nearestExpectedCloseDate = null;
        for (Opportunity opportunity : opportunities) {
            if (opportunity == null || !customer.getId().equals(opportunity.getCustomerId())
                    || !"open".equals(opportunity.getStatus())) {
                continue;
            }
            openCount++;
            openAmountCent += safeAmountCent(opportunity);
            LocalDate expectedCloseDate = opportunity.getExpectedCloseDate();
            if (expectedCloseDate != null
                    && (nearestExpectedCloseDate == null || expectedCloseDate.isBefore(nearestExpectedCloseDate))) {
                nearestExpectedCloseDate = expectedCloseDate;
            }
        }
        return row(
                "openOpportunityCount", openCount,
                "openOpportunityAmountCent", openAmountCent,
                "nearestExpectedCloseDate", nearestExpectedCloseDate
        );
    }

    /**
     * 计算重点客户排序分值，先展示 vip，再按推进中商机金额和未跟进天数排序。
     */
    private int priorityCustomerSortScore(Map<String, Object> row) {
        int score = "vip".equals(row.get("priority")) ? 100000000 : 50000000;
        score += (int) Math.min(safeLong(row.get("openOpportunityAmountCent")) / 100, 40000000L);
        score += (int) Math.min(safeLong(row.get("unfollowedDays")), 1000L);
        return score;
    }

    /**
     * 读取当前租户和负责人范围内的商机，Mapper 缺失时返回空摘要而不扩大客户可见范围。
     */
    private List<Opportunity> loadReadableOpportunities(Long tenantId, List<Long> ownerScope) {
        OpportunityMapper mapper = optionalMapper(opportunityMapperProvider);
        if (mapper == null) {
            return new ArrayList<>();
        }
        QueryWrapper<Opportunity> query = tenantScope(tenantId).opportunityQuery();
        applyOwnerScope(query, ownerScope);
        return filterReadableOpportunities(mapper.selectList(query), tenantId, ownerScope);
    }

    /**
     * 对客户列表做服务层二次过滤，避免异常 Mapper 返回导致普通成员看到他人客户。
     */
    private List<Customer> filterReadableCustomers(List<Customer> customers, Long tenantId, List<Long> ownerScope) {
        List<Customer> rows = new ArrayList<>();
        if (customers == null) {
            return rows;
        }
        for (Customer customer : customers) {
            if (customer == null || !tenantId.equals(customer.getTenantId())) {
                continue;
            }
            if (ownerScope != null && !ownerScope.contains(customer.getOwnerUserId())) {
                continue;
            }
            rows.add(customer);
        }
        return rows;
    }

    /**
     * 对商机列表做服务层二次过滤，确保重点客户摘要只使用当前租户和负责人范围内商机。
     */
    private List<Opportunity> filterReadableOpportunities(List<Opportunity> opportunities, Long tenantId, List<Long> ownerScope) {
        List<Opportunity> rows = new ArrayList<>();
        if (opportunities == null) {
            return rows;
        }
        for (Opportunity opportunity : opportunities) {
            if (opportunity == null || !tenantId.equals(opportunity.getTenantId())) {
                continue;
            }
            if (ownerScope != null && !ownerScope.contains(opportunity.getOwnerUserId())) {
                continue;
            }
            rows.add(opportunity);
        }
        return rows;
    }

    /**
     * 汇总重点客户最近跟进状态，先复用已完成客户来源跟进任务作为过程数据。
     */
    private Map<String, Object> priorityCustomerActivitySummary(Customer customer) {
        LocalDateTime lastFollowAt = latestCompletedCustomerFollowAt(customer);
        LocalDateTime baseline = lastFollowAt == null ? customer.getCreatedAt() : lastFollowAt;
        Long days = baseline == null ? null
                : java.time.temporal.ChronoUnit.DAYS.between(baseline.toLocalDate(), java.time.LocalDate.now());
        String status = priorityCustomerActivityStatus(lastFollowAt, days);
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", days,
                "activityStatus", status,
                "activityStatusName", priorityCustomerActivityStatusName(status)
        );
    }

    /**
     * 查询当前客户最近一次已完成跟进，所有条件都绑定租户和客户编号。
     */
    private LocalDateTime latestCompletedCustomerFollowAt(Customer customer) {
        FollowTaskMapper mapper = optionalMapper(followTaskMapperProvider);
        if (mapper == null || customer.getId() == null) {
            return null;
        }
        List<FollowTask> tasks = mapper.selectList(tenantScope(customer.getTenantId())
                .followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customer.getId())
                .eq("status", "completed")
                .orderByDesc("completed_at"));
        if (tasks == null) {
            return null;
        }
        for (FollowTask task : tasks) {
            if (isCompletedCurrentCustomerFollowTask(task, customer.getTenantId(), customer.getId())) {
                return task.getCompletedAt();
            }
        }
        return null;
    }

    /**
     * 按默认阈值判断长期未跟进，迁移切片先保持历史 30 天口径。
     */
    private String priorityCustomerActivityStatus(LocalDateTime lastFollowAt, Long unfollowedDays) {
        if (lastFollowAt == null) {
            return "none";
        }
        if (unfollowedDays != null && unfollowedDays >= DEFAULT_STALE_CUSTOMER_DAYS) {
            return "stale";
        }
        return "recent";
    }

    /**
     * 将客户活跃度状态转换为前端可直接展示的中文文案。
     */
    private String priorityCustomerActivityStatusName(String status) {
        if ("recent".equals(status)) {
            return "近期跟进";
        }
        if ("stale".equals(status)) {
            return "长期未跟进";
        }
        return "暂无跟进";
    }

    /**
     * 计算重点客户评分，优先级决定基础分，未跟进天数和推进中商机金额用于上调处理优先级。
     */
    private int priorityCustomerScore(Customer customer, long unfollowedDays, long openOpportunityAmountCent) {
        int score;
        String priority = customerPriority(customer);
        if ("vip".equals(priority)) {
            score = DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT;
        } else if ("high".equals(priority)) {
            score = Math.round(DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT * 0.7f);
        } else {
            score = Math.round(DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT * 0.3f);
        }
        score += (int) Math.min(Math.max(unfollowedDays, 0L), DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT);
        score += (int) Math.min(openOpportunityAmountCent / 10000L, DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT);
        return Math.min(score, 100);
    }

    /**
     * 拆解重点客户评分构成，所有因素均来自服务端当前租户客户数据。
     */
    private List<Map<String, Object>> priorityCustomerScoreFactors(Customer customer, long unfollowedDays,
                                                                   long openOpportunityAmountCent) {
        String priority = customerPriority(customer);
        int priorityScore;
        if ("vip".equals(priority)) {
            priorityScore = DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT;
        } else if ("high".equals(priority)) {
            priorityScore = Math.round(DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT * 0.7f);
        } else {
            priorityScore = Math.round(DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT * 0.3f);
        }
        int unfollowedScore = (int) Math.min(Math.max(unfollowedDays, 0L), DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT);
        int opportunityScore = (int) Math.min(openOpportunityAmountCent / 10000L,
                DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT);
        List<Map<String, Object>> factors = new ArrayList<>();
        factors.add(row("code", "priority", "label", priorityCustomerPriorityName(priority),
                "score", priorityScore, "detail", "客户优先级权重贡献"));
        factors.add(row("code", "unfollowed_days", "label", "未跟进天数",
                "score", unfollowedScore, "detail", "已 " + Math.max(unfollowedDays, 0L) + " 天未跟进"));
        factors.add(row("code", "open_opportunity_amount", "label", "推进中商机金额",
                "score", opportunityScore, "detail", "推进中商机金额=" + openOpportunityAmountCent + "分"));
        return factors;
    }

    /**
     * 将重点客户优先级转换为旧接口文案，保持前端重点客户页展示兼容。
     */
    private String priorityCustomerPriorityName(String priority) {
        if ("vip".equals(priority)) {
            return "重点客户";
        }
        if ("high".equals(priority)) {
            return "高优先级";
        }
        return "普通";
    }

    /**
     * 将客户评分转换为销售可理解的处理等级。
     */
    private String priorityCustomerScoreLevel(int score) {
        if (score >= 85) {
            return "高价值";
        }
        if (score >= 60) {
            return "重点关注";
        }
        if (score >= 30) {
            return "跟进培育";
        }
        return "普通维护";
    }

    /**
     * 记录客户创建事件，作为时间线最基础的客户资产沉淀节点。
     */
    private void addCustomerCreatedTimelineEvent(List<Map<String, Object>> events, Customer customer) {
        events.add(timelineEvent("customer_created", "客户创建",
                "客户 " + customer.getName() + " 进入客户库",
                customer.getCreatedAt(), customer.getId(), "customer"));
    }

    /**
     * 记录来源线索转化事件，来源线索 Mapper 未注入时跳过该扩展事件以兼容窄范围单元测试。
     */
    private void addSourceLeadTimelineEvent(List<Map<String, Object>> events, Long tenantId, Customer customer) {
        LeadMapper leadMapper = optionalMapper(leadMapperProvider);
        if (leadMapper == null || customer.getSourceLeadId() == null) {
            return;
        }
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery().eq("id", customer.getSourceLeadId()));
        if (lead == null || !tenantId.equals(lead.getTenantId())) {
            return;
        }
        events.add(timelineEvent("lead_converted", "来源线索转化",
                "由线索 " + lead.getName() + " 转化，来源=" + lead.getSource(),
                lead.getCreatedAt(), lead.getId(), "lead"));
    }

    /**
     * 记录客户联系人事件，联系人只从当前租户和当前客户编号范围读取。
     */
    private void addContactTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        ContactMapper contactMapper = optionalMapper(contactMapperProvider);
        if (contactMapper == null) {
            return;
        }
        List<Contact> contacts = contactMapper.selectList(tenantScope(tenantId)
                .contactQuery(customerId)
                .orderByDesc("is_primary")
                .orderByDesc("created_at"));
        for (Contact contact : contacts) {
            if (!isCurrentCustomerContact(contact, tenantId, customerId)) {
                continue;
            }
            String title = contact.getTitle() == null ? "" : "（" + contact.getTitle() + "）";
            events.add(timelineEvent("contact", "新增联系人",
                    "新增联系人 " + contact.getName() + title,
                    contact.getCreatedAt(), contact.getId(), "contact"));
        }
    }

    /**
     * 对联系人查询结果做租户和客户防御校验，避免异常 Mapper 返回导致客户时间线串数。
     */
    private boolean isCurrentCustomerContact(Contact contact, Long tenantId, Long customerId) {
        return contact != null
                && tenantId.equals(contact.getTenantId())
                && customerId.equals(contact.getCustomerId());
    }

    /**
     * 记录客户下商机事件，商机查询必须同时绑定租户和客户，避免同编号客户跨租户串读。
     */
    private void addOpportunityTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        OpportunityMapper opportunityMapper = optionalMapper(opportunityMapperProvider);
        if (opportunityMapper == null) {
            return;
        }
        List<Opportunity> opportunities = opportunityMapper.selectList(tenantScope(tenantId)
                .opportunityQuery()
                .eq("customer_id", customerId)
                .orderByDesc("updated_at"));
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentCustomerOpportunity(opportunity, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("opportunity", "新增商机",
                    "商机 " + opportunity.getName() + "，阶段=" + opportunityStageName(opportunity.getStage()),
                    opportunity.getCreatedAt(), opportunity.getId(), "opportunity"));
        }
    }

    /**
     * 对商机查询结果做租户和客户防御校验，确保客户时间线只展示当前客户过程。
     */
    private boolean isCurrentCustomerOpportunity(Opportunity opportunity, Long tenantId, Long customerId) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && customerId.equals(opportunity.getCustomerId());
    }

    /**
     * 记录客户来源的已完成跟进任务，未注入任务 Mapper 时跳过以保留基础客户查询测试兼容性。
     */
    private void addCustomerFollowTaskTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        FollowTaskMapper followTaskMapper = optionalMapper(followTaskMapperProvider);
        if (followTaskMapper == null) {
            return;
        }
        List<FollowTask> tasks = followTaskMapper.selectList(tenantScope(tenantId)
                .followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customerId)
                .eq("status", "completed")
                .orderByDesc("completed_at"));
        for (FollowTask task : tasks) {
            if (!isCompletedCurrentCustomerFollowTask(task, tenantId, customerId)) {
                continue;
            }
            String detail = "完成跟进任务：" + task.getTitle();
            if (task.getContent() != null && !task.getContent().trim().isEmpty()) {
                detail += "，结果=" + task.getContent();
            }
            events.add(timelineEvent("customer_follow", "客户跟进完成",
                    detail, task.getCompletedAt(), task.getId(), "follow_task"));
        }
    }

    /**
     * 对任务查询结果做防御校验，避免其他租户、其他客户或未完成任务混入客户时间线。
     */
    private boolean isCompletedCurrentCustomerFollowTask(FollowTask task, Long tenantId, Long customerId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "customer".equals(task.getSourceType())
                && customerId.equals(task.getSourceId())
                && "completed".equals(task.getStatus())
                && task.getCompletedAt() != null;
    }

    /**
     * 记录客户负责人交接事件，负责人历史只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerOwnerTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        CustomerOwnerHistoryMapper mapper = optionalMapper(customerOwnerHistoryMapperProvider);
        if (mapper == null) {
            return;
        }
        List<CustomerOwnerHistory> histories = mapper.selectList(tenantScope(tenantId)
                .customerOwnerHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (CustomerOwnerHistory history : histories) {
            if (!isCurrentCustomerOwnerHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_owner_changed", "客户负责人变更",
                    "负责人由用户" + history.getFromOwnerUserId() + "变更为用户" + history.getToOwnerUserId()
                            + "，操作人=用户" + history.getActorUserId() + customerOwnerTransferReasonText(history),
                    history.getChangedAt(), history.getId(), "customer_owner_history"));
        }
    }

    /**
     * 将客户转移原因补充到时间线描述，普通编辑产生的旧历史为空时保持兼容。
     */
    private String customerOwnerTransferReasonText(CustomerOwnerHistory history) {
        String reason = history.getTransferReason();
        if (reason == null || reason.trim().isEmpty()) {
            return "";
        }
        return "，原因=" + reason.trim();
    }

    /**
     * 对负责人历史查询结果做租户和客户防御校验，避免异常 Mapper 返回导致时间线串数。
     */
    private boolean isCurrentCustomerOwnerHistory(CustomerOwnerHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 记录客户生命周期变化事件，阶段变化必须来自当前租户当前客户历史表。
     */
    private void addCustomerLifecycleTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        CustomerLifecycleHistoryMapper mapper = optionalMapper(customerLifecycleHistoryMapperProvider);
        if (mapper == null) {
            return;
        }
        List<CustomerLifecycleHistory> histories = mapper.selectList(tenantScope(tenantId)
                .customerLifecycleHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (CustomerLifecycleHistory history : histories) {
            if (!isCurrentCustomerLifecycleHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_lifecycle_changed", "客户生命周期变更",
                    "生命周期由" + customerLifecycleStageName(history.getFromStage()) + "变更为"
                            + customerLifecycleStageName(history.getToStage()) + "，原因="
                            + history.getChangeReason() + "，操作人=用户" + history.getActorUserId(),
                    history.getChangedAt(), history.getId(), "customer_lifecycle_history"));
        }
    }

    /**
     * 对客户生命周期历史查询结果做租户和客户防御校验，避免其他客户阶段混入时间线。
     */
    private boolean isCurrentCustomerLifecycleHistory(CustomerLifecycleHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 记录客户内部备注事件，备注只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerNoteTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        CustomerNoteMapper mapper = optionalMapper(customerNoteMapperProvider);
        if (mapper == null) {
            return;
        }
        List<CustomerNote> notes = mapper.selectList(tenantScope(tenantId)
                .customerNoteQuery(customerId)
                .orderByDesc("created_at"));
        for (CustomerNote note : notes) {
            if (!isCurrentCustomerNote(note, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_note", "内部备注",
                    note.getContent() + "，操作人=用户" + note.getActorUserId(),
                    note.getCreatedAt(), note.getId(), "customer_note"));
        }
    }

    /**
     * 记录客户沟通事件，沟通记录只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerCommunicationTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        CustomerCommunicationMapper mapper = optionalMapper(customerCommunicationMapperProvider);
        if (mapper == null) {
            return;
        }
        List<CustomerCommunication> communications = mapper.selectList(tenantScope(tenantId)
                .customerCommunicationQuery(customerId)
                .orderByDesc("communicated_at"));
        if (communications == null) {
            return;
        }
        for (CustomerCommunication communication : communications) {
            if (communication == null || !tenantId.equals(communication.getTenantId())
                    || !customerId.equals(communication.getCustomerId())) {
                continue;
            }
            events.add(timelineEvent("customer_communication",
                    "客户沟通：" + communicationTypeName(communication.getCommunicationType()),
                    communication.getContent() + "，记录人=用户" + communication.getActorUserId(),
                    communication.getCommunicatedAt(), communication.getId(), "customer_communication"));
        }
    }

    /**
     * 将沟通类型转换为客户时间线标题。
     */
    private String communicationTypeName(String type) {
        if ("phone".equals(type)) {
            return "电话";
        }
        if ("email".equals(type)) {
            return "邮件";
        }
        if ("meeting".equals(type)) {
            return "会议";
        }
        if ("im".equals(type)) {
            return "IM";
        }
        return "其他";
    }

    /**
     * 对客户备注查询结果做租户和客户防御校验，避免异常 Mapper 返回导致协作内容串数。
     */
    private boolean isCurrentCustomerNote(CustomerNote note, Long tenantId, Long customerId) {
        return note != null
                && tenantId.equals(note.getTenantId())
                && customerId.equals(note.getCustomerId());
    }

    /**
     * 记录客户评分变化事件，评分历史只从当前租户和当前客户编号范围读取。
     */
    private void addCustomerScoreTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        CustomerScoreHistoryMapper mapper = optionalMapper(customerScoreHistoryMapperProvider);
        if (mapper == null) {
            return;
        }
        List<CustomerScoreHistory> histories = mapper.selectList(tenantScope(tenantId)
                .customerScoreHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (CustomerScoreHistory history : histories) {
            if (!isCurrentCustomerScoreHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("customer_score_changed", "客户评分变化",
                    "评分由" + history.getOldScore() + "（" + history.getOldLevel() + "）变为"
                            + history.getNewScore() + "（" + history.getNewLevel() + "），原因="
                            + history.getChangeReason() + "，操作人=用户" + history.getActorUserId(),
                    history.getChangedAt(), history.getId(), "customer_score_history"));
        }
    }

    /**
     * 对客户评分历史查询结果做租户和客户防御校验，避免评分过程串入其他客户。
     */
    private boolean isCurrentCustomerScoreHistory(CustomerScoreHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 记录客户下商机阶段变化事件，赢单和输单仍以阶段历史形式进入同一条客户时间线。
     */
    private void addOpportunityStageTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        OpportunityStageHistoryMapper mapper = optionalMapper(opportunityStageHistoryMapperProvider);
        if (mapper == null) {
            return;
        }
        List<OpportunityStageHistory> histories = mapper.selectList(tenantScope(tenantId)
                .opportunityStageHistoryQuery(customerId)
                .orderByDesc("changed_at"));
        for (OpportunityStageHistory history : histories) {
            if (!isCurrentOpportunityStageHistory(history, tenantId, customerId)) {
                continue;
            }
            events.add(timelineEvent("opportunity_stage_changed", opportunityStageTimelineTitle(history.getToStage()),
                    "商机 " + history.getOpportunityId() + " 阶段由" + opportunityStageName(history.getFromStage())
                            + "变更为" + opportunityStageName(history.getToStage())
                            + "，操作人=用户" + history.getActorUserId(),
                    history.getChangedAt(), history.getId(), "opportunity_stage_history"));
        }
    }

    /**
     * 将客户合并审计补充到主客户时间线，便于客户 360 内追溯重复客户治理动作。
     */
    private void addCustomerMergeTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            return;
        }
        List<AuditLog> logs = mapper.selectList(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .eq("action", "customer.merged")
                .like("detail", "主客户=" + customerId));
        for (AuditLog log : logs) {
            if (log == null || !tenantId.equals(log.getTenantId()) || !"customer.merged".equals(log.getAction())) {
                continue;
            }
            events.add(timelineEvent("customer_merged", "客户合并",
                    log.getDetail(), log.getCreatedAt(), log.getId(), "audit_log"));
        }
    }

    /**
     * 对商机阶段历史查询结果做租户和客户防御校验，避免客户过程串入其他客户。
     */
    private boolean isCurrentOpportunityStageHistory(OpportunityStageHistory history, Long tenantId, Long customerId) {
        return history != null
                && tenantId.equals(history.getTenantId())
                && customerId.equals(history.getCustomerId());
    }

    /**
     * 记录拜访签到事件，签到记录进入客户时间线供销售复盘外勤过程。
     */
    private void addVisitCheckinTimelineEvents(List<Map<String, Object>> events, Long tenantId, Long customerId) {
        VisitCheckinMapper mapper = optionalMapper(visitCheckinMapperProvider);
        if (mapper == null) {
            return;
        }
        List<VisitCheckin> checkins = mapper.selectList(new QueryWrapper<VisitCheckin>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("checked_in_at"));
        if (checkins == null) {
            return;
        }
        for (VisitCheckin checkin : checkins) {
            if (checkin == null || !tenantId.equals(checkin.getTenantId()) || !customerId.equals(checkin.getCustomerId())) {
                continue;
            }
            events.add(timelineEvent("visit_checkin", "拜访签到",
                    "位置=" + checkin.getLocationText() + visitCheckinRemarkText(checkin),
                    checkin.getCheckedInAt(), checkin.getId(), "visit_checkin"));
        }
    }

    /**
     * 将签到备注补充到时间线描述，空备注不展示额外标点。
     */
    private String visitCheckinRemarkText(VisitCheckin checkin) {
        if (checkin.getRemark() == null || checkin.getRemark().trim().isEmpty()) {
            return "";
        }
        return "，备注=" + checkin.getRemark().trim();
    }

    /**
     * 根据目标阶段生成客户时间线标题，突出赢单和输单等关键销售结果。
     */
    private String opportunityStageTimelineTitle(String stage) {
        if ("won".equals(stage)) {
            return "商机赢单";
        }
        if ("lost".equals(stage)) {
            return "商机输单";
        }
        return "商机阶段变更";
    }

    /**
     * 组装统一时间线事件结构，字段名面向前端时间线组件稳定展示。
     */
    private Map<String, Object> timelineEvent(String type, String title, String detail,
                                              LocalDateTime occurredAt, Long sourceId, String sourceType) {
        return row(
                "type", type,
                "title", title,
                "detail", detail,
                "occurredAt", occurredAt,
                "sourceId", sourceId,
                "sourceType", sourceType
        );
    }

    /**
     * 时间线排序对历史脏数据做空时间兜底，保证接口不会因为缺少 created_at 中断。
     */
    private LocalDateTime timelineOccurredAtForSort(Map<String, Object> event) {
        Object occurredAt = event.get("occurredAt");
        if (occurredAt instanceof LocalDateTime) {
            return (LocalDateTime) occurredAt;
        }
        return LocalDateTime.MIN;
    }

    /**
     * 计算 CRM 读取负责人范围：全租户角色返回 null，其余角色返回服务端可信负责人集合。
     */
    private List<Long> effectiveCrmOwnerScope(Long tenantId, Long currentUserId, String roleCode,
                                              Long requestedOwnerUserId) {
        return dataScopeResolver().readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
    }

    /**
     * 对已加载实体再做负责人校验，避免异常 Mapper 或测试桩返回不符合查询条件的数据。
     */
    private void ensureCrmOwnerReadable(Long ownerUserId, Long tenantId, Long currentUserId, String roleCode) {
        if (!dataScopeResolver().canReadOwner(ownerUserId, tenantId, currentUserId, roleCode)) {
            throw new IllegalStateException("无权读取该 CRM 数据");
        }
    }

    /**
     * 校验 CRM 对象读取权限，优先使用协作范围服务，缺失时退回原负责人校验。
     */
    private void ensureCrmObjectReadable(String objectType, Long objectId, Long ownerUserId,
                                         Long tenantId, Long currentUserId, String roleCode) {
        TenantDataScopeService service = optionalTenantDataScopeService();
        if (service != null) {
            if (!service.canReadObject(tenantId, currentUserId, roleCode, objectType, objectId, ownerUserId)) {
                throw new IllegalStateException("无权读取该 CRM 数据");
            }
            return;
        }
        ensureCrmOwnerReadable(ownerUserId, tenantId, currentUserId, roleCode);
    }

    /**
     * 获取数据范围解析器，集中复用角色数据范围和组织结构计算逻辑。
     */
    private CrmDataScopeResolver dataScopeResolver() {
        return new CrmDataScopeResolver(rbacPermissionServiceProvider, tenantMemberMapperProvider,
                tenantDepartmentMapperProvider);
    }

    /**
     * 对已创建查询追加负责人集合条件，null 表示全量，空集合表示无可读数据。
     */
    private <T> void applyOwnerScope(QueryWrapper<T> query, List<Long> ownerUserIds) {
        if (ownerUserIds == null) {
            return;
        }
        if (ownerUserIds.isEmpty()) {
            query.apply("1 = 0");
        } else if (ownerUserIds.size() == 1) {
            query.eq("owner_user_id", ownerUserIds.get(0));
        } else {
            query.in("owner_user_id", ownerUserIds);
        }
    }

    /**
     * 对查询追加负责人或共享对象条件，空负责人且无共享对象时返回空结果。
     */
    private <T> void applyOwnerOrSharedScope(QueryWrapper<T> query, List<Long> ownerUserIds, List<Long> sharedObjectIds) {
        if (ownerUserIds == null) {
            return;
        }
        boolean hasOwners = !ownerUserIds.isEmpty();
        boolean hasShared = sharedObjectIds != null && !sharedObjectIds.isEmpty();
        if (!hasOwners && !hasShared) {
            query.apply("1 = 0");
            return;
        }
        query.and(wrapper -> {
            if (hasOwners) {
                wrapper.in("owner_user_id", ownerUserIds);
            }
            if (hasShared) {
                if (hasOwners) {
                    wrapper.or();
                }
                wrapper.in("id", sharedObjectIds);
            }
        });
    }

    /**
     * 读取当前用户被共享的对象编号，协作服务未装配时保持旧权限行为。
     */
    private List<Long> sharedObjectIds(Long tenantId, Long currentUserId, String objectType) {
        TenantDataScopeService service = optionalTenantDataScopeService();
        if (service == null) {
            return new ArrayList<>();
        }
        return service.sharedObjectIds(tenantId, currentUserId, objectType);
    }

    private TenantDataScopeService optionalTenantDataScopeService() {
        return tenantDataScopeServiceProvider == null ? null : tenantDataScopeServiceProvider.getIfAvailable();
    }

    /**
     * 规范化客户优先级筛选，非法枚举直接作为业务参数错误返回。
     */
    private String normalizeCustomerPriorityFilter(String priority) {
        String normalized = optionalString(priority);
        if (normalized == null) {
            return null;
        }
        if ("normal".equals(normalized) || "high".equals(normalized) || "vip".equals(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("客户优先级只能是 normal、high 或 vip");
    }

    /**
     * 获取客户 Mapper，客户读路径必须真实读取客户表。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 读取可选 Mapper，兼容拆分迁移期间的窄范围单元测试构造器。
     */
    private <T> T optionalMapper(ObjectProvider<T> provider) {
        return provider == null ? null : provider.getIfAvailable();
    }

    /**
     * 校验当前套餐是否允许导出功能，权益服务缺失时兼容旧测试环境。
     */
    private void ensureExportFeatureEnabled(Long tenantId) {
        PlanEntitlementService service = planEntitlementServiceProvider == null
                ? null : planEntitlementServiceProvider.getIfAvailable();
        if (service != null) {
            service.ensureFeatureEnabled(tenantId, "export");
        }
    }

    /**
     * 扣减月度导出额度，额度耗尽时由权益服务抛出业务异常。
     */
    private void consumeMonthlyExportQuota(Long tenantId) {
        PlanEntitlementService service = planEntitlementServiceProvider == null
                ? null : planEntitlementServiceProvider.getIfAvailable();
        if (service != null) {
            service.consumeMonthlyExportQuota(tenantId);
        }
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 生成客户导出 CSV，字段限定为 CRM 基础信息，避免输出账号密码、Token 等敏感数据。
     */
    private String customerExportCsv(List<Customer> customers) {
        StringBuilder content = new StringBuilder("客户ID,客户名称,联系人,优先级,行业,地区,规模,客户类型,生命周期,客户来源,最近成交时间,健康状态,负责人ID,来源线索ID\n");
        for (Customer customer : customers) {
            content.append(ConsoleCsvExporter.csvValue(customer.getId())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getName())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getContactName())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customerPriorityName(customerPriority(customer)))).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getIndustry())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getRegion())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getCompanySize())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getCustomerType())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getLifecycleStage())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getSource())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getLastDealAt())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getHealthStatus())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getOwnerUserId())).append(',')
                    .append(ConsoleCsvExporter.csvValue(customer.getSourceLeadId())).append('\n');
        }
        return content.toString();
    }

    /**
     * 解析客户导入 CSV，支持英文或中文表头，并忽略前端伪造的租户和负责人字段。
     */
    private List<Customer> parseCustomerImportCsv(Long tenantId, Long actorUserId, String content) {
        List<String> lines = csvLines(content);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("导入 CSV 至少需要表头");
        }
        Map<String, Integer> headerIndexes = customerImportHeaderIndexes(csvColumns(lines.get(0)));
        List<Customer> customers = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int lineNumber = i + 1;
            List<String> columns = csvColumns(lines.get(i));
            if (isBlankCsvRow(columns)) {
                continue;
            }
            String name = requiredCsvColumn(columns, headerIndexes.get("name"), lineNumber, "客户名称不能为空");
            String contactName = requiredCsvColumn(columns, headerIndexes.get("contactName"), lineNumber,
                    "联系人姓名不能为空");
            customers.add(new Customer(null, tenantId, name, actorUserId, null, contactName));
        }
        return customers;
    }

    /**
     * 建立客户导入表头映射，支持中英文表头以兼容运营人员手工整理的 CSV。
     */
    private Map<String, Integer> customerImportHeaderIndexes(List<String> headers) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i).trim();
            if ("name".equalsIgnoreCase(header) || "客户名称".equals(header)) {
                indexes.put("name", i);
            }
            if ("contactName".equalsIgnoreCase(header) || "联系人".equals(header) || "联系人姓名".equals(header)) {
                indexes.put("contactName", i);
            }
        }
        if (!indexes.containsKey("name")) {
            throw new IllegalArgumentException("导入 CSV 缺少客户名称列");
        }
        if (!indexes.containsKey("contactName")) {
            throw new IllegalArgumentException("导入 CSV 缺少联系人列");
        }
        return indexes;
    }

    /**
     * 读取必填 CSV 字段并带上行号，避免运营人员定位脏数据困难。
     */
    private String requiredCsvColumn(List<String> columns, Integer index, int lineNumber, String message) {
        String value = index == null || index >= columns.size() ? null : optionalString(columns.get(index));
        if (value == null) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行" + message);
        }
        return value;
    }

    /**
     * 解析 CSV 行，当前导入模板只支持基础逗号分隔和双引号转义。
     */
    private List<String> csvColumns(String line) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                columns.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        columns.add(current.toString().trim());
        return columns;
    }

    /**
     * 按行读取 CSV 内容，过滤文件末尾空白行。
     */
    private List<String> csvLines(String content) {
        List<String> lines = new ArrayList<>();
        for (String line : content.split("\\r?\\n")) {
            if (!line.trim().isEmpty()) {
                lines.add(line);
            }
        }
        return lines;
    }

    /**
     * 判断 CSV 数据行是否为空行，避免空白行被当作缺字段错误。
     */
    private boolean isBlankCsvRow(List<String> columns) {
        for (String column : columns) {
            if (optionalString(column) != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 查询负责人姓名，账号缺失时保留用户编号便于排查数据。
     */
    private String actorName(Long userId) {
        UserAccountMapper mapper = userAccountMapperProvider == null ? null : userAccountMapperProvider.getIfAvailable();
        UserAccount account = mapper == null ? null : mapper.selectById(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 读取客户优先级，历史空值统一按 normal 展示。
     */
    private String customerPriority(Customer customer) {
        String priority = customer.getPriority();
        if ("vip".equals(priority) || "high".equals(priority) || "normal".equals(priority)) {
            return priority;
        }
        return "normal";
    }

    /**
     * 将客户优先级转换为中文展示名。
     */
    private String customerPriorityName(String priority) {
        if ("vip".equals(priority)) {
            return "VIP客户";
        }
        if ("high".equals(priority)) {
            return "高优先级";
        }
        return "普通";
    }

    /**
     * 将客户生命周期阶段转换为中文名称，时间线和详情保持同一展示口径。
     */
    private String customerLifecycleStageName(String stage) {
        if ("prospect".equals(stage)) {
            return "潜在客户";
        }
        if ("active".equals(stage)) {
            return "活跃客户";
        }
        if ("dormant".equals(stage)) {
            return "沉默客户";
        }
        if ("risk".equals(stage)) {
            return "流失风险";
        }
        if ("lost".equals(stage)) {
            return "已流失";
        }
        if ("won".equals(stage)) {
            return "已成交客户";
        }
        return "未设置";
    }

    /**
     * 将商机阶段转换为中文名称，客户时间线和后续工作台统计保持同一展示口径。
     */
    private String opportunityStageName(String stage) {
        if ("qualified".equals(stage)) {
            return "需求确认";
        }
        if ("proposal".equals(stage)) {
            return "报价方案";
        }
        if ("negotiation".equals(stage)) {
            return "谈判推进";
        }
        if ("won".equals(stage)) {
            return "赢单";
        }
        if ("lost".equals(stage)) {
            return "输单";
        }
        return "未知阶段";
    }

    /**
     * 计算基础客户评分，基础查询服务只使用客户优先级，不额外扩展到时间线和商机聚合。
     */
    private int customerScore(String priority) {
        if ("vip".equals(priority)) {
            return 65;
        }
        if ("high".equals(priority)) {
            return 46;
        }
        return 20;
    }

    /**
     * 将客户评分转换为销售可理解的处理等级。
     */
    private String customerScoreLevel(int score) {
        if (score >= 85) {
            return "高价值";
        }
        if (score >= 60) {
            return "重点推进";
        }
        if (score >= 40) {
            return "跟进培育";
        }
        return "普通维护";
    }

    /**
     * 拆解客户基础评分构成，基础查询切片先保留优先级因素，深度评分继续由工作台切片承接。
     */
    private List<Map<String, Object>> customerScoreFactors(String priority) {
        return java.util.Collections.singletonList(row(
                "code", "priority",
                "label", customerPriorityName(priority),
                "score", customerScore(priority),
                "detail", "客户优先级权重贡献"
        ));
    }

    /**
     * 计算创建后未跟进天数，创建时间缺失时不展示天数。
     */
    private Long unfollowedDays(LocalDateTime createdAt) {
        if (createdAt == null) {
            return null;
        }
        return java.time.temporal.ChronoUnit.DAYS.between(createdAt.toLocalDate(), java.time.LocalDate.now());
    }

    /**
     * 规范化分页页码，避免前端传入 0 或负数导致分页插件行为不可控。
     */
    private long normalizePageNumber(long page) {
        return page < 1 ? 1 : page;
    }

    /**
     * 规范化分页大小，限制最大 100 条，避免单次请求拉取过多租户业务数据。
     */
    private long normalizePageSize(long pageSize) {
        if (pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 100);
    }

    /**
     * 创建当前租户的查询工厂，CRM 读取入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 读取可选文本参数，空字符串视为未传值。
     */
    private String optionalString(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空导入内容进入 CSV 解析流程。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value);
    }

    /**
     * 安全读取长整型数值，空值或非数字值按 0 处理，避免派生指标计算中断接口。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 安全读取商机金额，历史空金额按 0 汇总。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent();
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
