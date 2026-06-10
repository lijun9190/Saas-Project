package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户线索转客户服务，负责当前租户线索转化、联系人沉淀、待办收口和转化审计。
 */
@Service
public class TenantLeadConvertService {
    private static final Logger log = LoggerFactory.getLogger(TenantLeadConvertService.class);

    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private ContactMapper contactMapper;
    private FollowTaskMapper followTaskMapper;

    /**
     * 注入线索转客户所需 Mapper 和套餐权益服务，转化动作必须在服务端租户边界内完成。
     */
    public TenantLeadConvertService(ObjectProvider<LeadMapper> leadMapperProvider,
                                    ObjectProvider<CustomerMapper> customerMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                    ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider) {
        this.leadMapperProvider = leadMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
    }

    /**
     * 注入联系人 Mapper，用于转化时把填写的联系人同步沉淀为客户主联系人。
     */
    @Autowired(required = false)
    public void setContactMapper(ContactMapper contactMapper) {
        this.contactMapper = contactMapper;
    }

    /**
     * 注入跟进任务 Mapper，用于关闭线索待办并创建客户后续跟进任务。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 将当前租户内的线索转化为客户，客户继承线索负责人和来源线索并回写线索状态。
     */
    @Transactional
    public Map<String, Object> convertTenantLead(Long tenantId, Long actorUserId, Long leadId,
                                                 Map<String, Object> body) {
        Map<String, Object> requestBody = body == null ? Collections.emptyMap() : body;
        ensureCustomerCapacity(tenantId);
        LeadMapper leadMapper = requireLeadMapper();
        CustomerMapper customerMapper = requireCustomerMapper();
        Lead lead = leadMapper.selectOne(tenantScope(tenantId).leadQuery().eq("id", leadId));
        if (lead == null) {
            throw new IllegalArgumentException("线索不存在或不属于当前企业");
        }
        if ("converted".equals(lead.getStatus())) {
            throw new IllegalStateException("线索已转化");
        }
        String contactName = optionalString(requestBody.get("contactName"));
        // 客户继承线索的租户、负责人和来源线索，保证 CRM 流转链路可审计。
        Customer customer = new Customer(null, tenantId, lead.getName(), lead.getOwnerUserId(),
                lead.getId(), contactName);
        customerMapper.insert(customer);
        createPrimaryContactIfNeeded(tenantId, actorUserId, leadId, customer, contactName);
        lead.markConverted(customer.getId());
        updateTenantLeadWithinTenant(leadMapper, tenantId, lead);
        closeConvertedLeadPendingTasks(tenantId, actorUserId, leadId);
        createConvertedCustomerFollowTaskIfNeeded(tenantId, actorUserId, lead, customer, requestBody);
        Map<String, Object> data = customerRow(customer);
        data.put("customerId", customer.getId());
        data.put("status", lead.getStatus());
        data.put("actorUserId", actorUserId);
        data.putAll(sourceLeadAttributionRow(lead));
        return data;
    }

    /**
     * 返回转化来源线索的归因摘要，供后续页面和报表追踪 Campaign 与培育结果。
     */
    private Map<String, Object> sourceLeadAttributionRow(Lead lead) {
        return row(
                "sourceLeadId", lead.getId(),
                "sourceLeadSource", lead.getSource(),
                "sourceLeadCampaignId", lead.getCampaignId(),
                "sourceLeadCampaign", lead.getCampaign(),
                "sourceLeadNurtureStage", lead.getNurtureStage(),
                "sourceLeadScore", lead.getLeadScore(),
                "sourceLeadFirstResponseAt", lead.getFirstResponseAt()
        );
    }

    /**
     * 转化时填写联系人后同步创建客户主联系人，避免销售在转化后重复录入基础联系人。
     */
    private void createPrimaryContactIfNeeded(Long tenantId, Long actorUserId, Long leadId,
                                              Customer customer, String contactName) {
        if (contactName == null) {
            return;
        }
        Contact contact = new Contact(null, tenantId, customer.getId(), contactName, null, null, null, true);
        insertContactWithPrimaryConflictHandling(requireContactMapper(), contact);
        writeTenantAuditLog(tenantId, actorUserId, "contact.created",
                "线索 " + leadId + " 转客户时新增主要联系人 " + contactName);
    }

    /**
     * 线索转客户后关闭当前线索仍未完成的待办，避免销售工作台继续提示已完成转化的线索。
     */
    private void closeConvertedLeadPendingTasks(Long tenantId, Long actorUserId, Long leadId) {
        FollowTaskMapper mapper = requireFollowTaskMapper();
        List<FollowTask> tasks = mapper.selectList(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "lead")
                .eq("source_id", leadId)
                .eq("status", "pending"));
        int closedCount = 0;
        for (FollowTask task : tasks) {
            if (!isCurrentPendingLeadTask(task, tenantId, leadId)) {
                continue;
            }
            task.close(LocalDateTime.now());
            updateTenantFollowTaskWithinTenant(mapper, tenantId, task);
            closedCount++;
        }
        if (closedCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.closed",
                    "线索 " + leadId + " 转客户后关闭未完成跟进任务 " + closedCount + " 条，触发来源=lead.converted");
        }
    }

    /**
     * 线索转客户请求显式设置下次跟进时间时，在新客户上创建承接任务，避免关闭线索任务后销售动作断档。
     */
    private void createConvertedCustomerFollowTaskIfNeeded(Long tenantId, Long actorUserId,
                                                           Lead lead, Customer customer,
                                                           Map<String, Object> body) {
        LocalDateTime nextFollowAt = optionalLocalDateTime(body.get("nextFollowAt"), "下次跟进时间格式无效");
        if (nextFollowAt == null || customer.getId() == null) {
            return;
        }
        Long ownerUserId = lead.getOwnerUserId() == null ? actorUserId : lead.getOwnerUserId();
        if (ownerUserId == null) {
            return;
        }
        FollowTask task = new FollowTask(null, tenantId, ownerUserId, "customer", customer.getId(),
                "跟进客户：" + customer.getName(), "线索转客户后自动创建客户后续跟进任务", nextFollowAt);
        requireFollowTaskMapper().insert(task);
        writeTenantAuditLog(tenantId, actorUserId, "follow_task.created",
                "线索 " + lead.getId() + " 转客户 " + customer.getId() + " 后创建客户跟进任务，触发来源=lead.converted");
    }

    /**
     * 对 Mapper 返回结果再做业务字段防御校验，避免异常桩或脏数据导致关闭其他租户、其他来源或历史任务。
     */
    private boolean isCurrentPendingLeadTask(FollowTask task, Long tenantId, Long leadId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "lead".equals(task.getSourceType())
                && leadId.equals(task.getSourceId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 在 CRM 写入客户相关数据前执行套餐容量校验，避免业务入口绕过套餐权益限制。
     */
    private void ensureCustomerCapacity(Long tenantId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService != null) {
            entitlementService.ensureCustomerCapacity(tenantId);
        }
    }

    /**
     * 按当前租户和线索编号执行线索更新，避免前置读取之后又退化为只按主键写入。
     */
    private void updateTenantLeadWithinTenant(LeadMapper leadMapper, Long tenantId, Lead lead) {
        leadMapper.update(lead, tenantScope(tenantId).leadQuery().eq("id", lead.getId()));
    }

    /**
     * 按当前租户和跟进任务编号执行任务更新，避免状态变更最终退化为只按主键更新。
     */
    private void updateTenantFollowTaskWithinTenant(FollowTaskMapper mapper, Long tenantId, FollowTask task) {
        mapper.update(task, tenantScope(tenantId).followTaskQuery().eq("id", task.getId()));
    }

    /**
     * 新增联系人时将数据库主联系人唯一约束冲突转换为稳定业务错误，避免 SQL 或索引名暴露给前端。
     */
    private void insertContactWithPrimaryConflictHandling(ContactMapper contactMapper, Contact contact) {
        try {
            contactMapper.insert(contact);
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
     * 将客户实体转换为转化结果字段，保留旧接口所需的客户编号、来源线索和基础展示信息。
     */
    private Map<String, Object> customerRow(Customer customer) {
        return row(
                "id", customer.getId(),
                "tenantId", customer.getTenantId(),
                "name", customer.getName(),
                "ownerUserId", customer.getOwnerUserId(),
                "owner", customer.getOwnerUserId() == null ? null : "用户-" + customer.getOwnerUserId(),
                "sourceLeadId", customer.getSourceLeadId(),
                "contactName", customer.getContactName(),
                "priority", customer.getPriority(),
                "priorityName", customerPriorityName(customer.getPriority()),
                "createdAt", customer.getCreatedAt()
        );
    }

    /**
     * 转换客户优先级展示名称，转化接口仅返回基础优先级，不在该流程计算评分。
     */
    private String customerPriorityName(String priority) {
        if ("high".equals(priority)) {
            return "高";
        }
        if ("low".equals(priority)) {
            return "低";
        }
        return "普通";
    }

    /**
     * 获取线索 Mapper，转化入口必须真实读取和更新线索表。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper leadMapper = leadMapperProvider.getIfAvailable();
        if (leadMapper == null) {
            throw new IllegalStateException("线索查询组件不可用");
        }
        return leadMapper;
    }

    /**
     * 获取客户 Mapper，线索转化必须真实写入客户池。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
    }

    /**
     * 获取联系人 Mapper，填写联系人姓名时必须同步写入客户联系人表。
     */
    private ContactMapper requireContactMapper() {
        if (contactMapper == null) {
            throw new IllegalStateException("联系人查询组件不可用");
        }
        return contactMapper;
    }

    /**
     * 获取跟进任务 Mapper，转化后必须关闭线索待办并可创建客户跟进任务。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        if (followTaskMapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return followTaskMapper;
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
     * 读取可选文本参数，空白值统一转换为 null，便于数据库表达未填写。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选日期时间，下次跟进时间用于今日待办和逾期统计。
     */
    private LocalDateTime optionalLocalDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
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
