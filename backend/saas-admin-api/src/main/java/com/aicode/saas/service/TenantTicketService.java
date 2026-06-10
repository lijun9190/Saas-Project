package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.TicketRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户工单服务，负责工单创建、状态流转和客户 360 工单摘要。
 */
@Service
public class TenantTicketService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;
    private final ObjectProvider<TicketRecordMapper> ticketRecordMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantNumberingRuleService tenantNumberingRuleService;
    private TenantDataScopeService tenantDataScopeService;

    /**
     * 注入工单服务依赖，所有工单写入都先校验客户租户边界。
     */
    @Autowired
    public TenantTicketService(ObjectProvider<CustomerMapper> customerMapperProvider,
                               ObjectProvider<TicketMapper> ticketMapperProvider,
                               ObjectProvider<TicketRecordMapper> ticketRecordMapperProvider,
                               ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
        this.ticketRecordMapperProvider = ticketRecordMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入编号规则服务，用于工单创建前生成租户内唯一工单编号。
     */
    @Autowired(required = false)
    public void setTenantNumberingRuleService(TenantNumberingRuleService tenantNumberingRuleService) {
        this.tenantNumberingRuleService = tenantNumberingRuleService;
    }

    /**
     * 注入客户数据范围服务，工单读写必须继承所属客户的可读和可写边界。
     */
    @Autowired(required = false)
    public void setTenantDataScopeService(TenantDataScopeService tenantDataScopeService) {
        this.tenantDataScopeService = tenantDataScopeService;
    }

    /**
     * 创建当前租户客户工单，默认进入 open 状态并写入创建记录。
     */
    public Map<String, Object> createTicket(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long customerId = requiredLong(body.get("customerId"), "客户ID不能为空");
        Customer customer = loadCustomerForAccess(tenantId, actorUserId, roleCode, customerId, true);
        Long ownerUserId = optionalLong(body.get("ownerUserId"));
        if (ownerUserId == null) {
            ownerUserId = customer.getOwnerUserId() == null ? actorUserId : customer.getOwnerUserId();
        }
        String ticketNo = optionalString(body.get("ticketNo"), null);
        if (ticketNo == null) {
            ticketNo = nextBusinessNumber(tenantId, "ticket");
        }
        ticketNo = stringValue(ticketNo, "工单编号不能为空");
        Ticket ticket = new Ticket(null, tenantId, ticketNo, customerId, optionalLong(body.get("contactId")),
                stringValue(body.get("title"), "工单标题不能为空"),
                optionalString(body.get("issueType"), "general"),
                optionalString(body.get("priority"), "normal"),
                "open", ownerUserId, optionalDateTime(body.get("resolveDueAt")),
                optionalString(body.get("source"), "manual"), actorUserId);
        ticket.configureOperations(optionalString(body.get("queueCode"), "default"),
                optionalDateTime(body.get("firstResponseDueAt")), optionalDateTime(body.get("resolveDueAt")));
        requireTicketMapper().insert(ticket);
        writeRecord(tenantId, ticket.getId(), actorUserId, "create", null, "open", "创建工单");
        writeAudit(tenantId, actorUserId, "ticket.created", "客户 " + customerId + " 创建工单 " + ticket.getTitle());
        return ticketRow(ticket);
    }

    /**
     * 更新工单状态，状态变化会追加处理记录并写入审计。
     */
    public Map<String, Object> updateTicketStatus(Long tenantId, Long actorUserId, String roleCode, Long ticketId,
                                                  String status, String content) {
        String normalized = normalizeStatus(status);
        Ticket ticket = requireTicketMapper().selectOne(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId)
                .eq("id", ticketId));
        if (ticket == null || ticket.getCustomerId() == null) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        loadCustomerForAccess(tenantId, actorUserId, roleCode, ticket.getCustomerId(), true);
        int updated = requireTicketMapper().update(null, new UpdateWrapper<Ticket>()
                .set("ticket_status", normalized)
                .eq("tenant_id", tenantId)
                .eq("id", ticketId)
                .eq("customer_id", ticket.getCustomerId()));
        if (updated <= 0) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        writeRecord(tenantId, ticketId, actorUserId, "status_changed", null, normalized,
                optionalString(content, "状态更新为 " + normalized));
        writeAudit(tenantId, actorUserId, "ticket.status_changed", "工单 " + ticketId + " 状态更新为 " + normalized);
        return row("id", ticketId, "tenantId", tenantId, "ticketStatus", normalized);
    }

    /**
     * 关闭工单，关闭原因必须结构化记录，便于客户成功复盘问题类型。
     */
    public Map<String, Object> closeTicket(Long tenantId, Long actorUserId, String roleCode, Long ticketId,
                                           String closeReason, String content) {
        String reason = stringValue(closeReason, "关闭原因不能为空");
        Ticket ticket = loadTicketForWrite(tenantId, actorUserId, roleCode, ticketId);
        int updated = requireTicketMapper().update(null, ticketUpdate(ticketId, tenantId)
                .set("ticket_status", "closed")
                .set("close_reason", reason));
        if (updated <= 0) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        writeRecord(tenantId, ticketId, actorUserId, "close", ticket.getTicketStatus(), "closed", reason);
        writeAudit(tenantId, actorUserId, "ticket.closed", "工单 " + ticketId + " 关闭原因 " + reason);
        return row("id", ticketId, "tenantId", tenantId, "ticketStatus", "closed", "closeReason", reason,
                "content", optionalString(content, reason));
    }

    /**
     * 复开工单，复开后重新进入处理中并累计复开次数。
     */
    public Map<String, Object> reopenTicket(Long tenantId, Long actorUserId, String roleCode, Long ticketId,
                                            String reopenReason, String content) {
        String reason = stringValue(reopenReason, "复开原因不能为空");
        Ticket ticket = loadTicketForWrite(tenantId, actorUserId, roleCode, ticketId);
        int reopenCount = ticket.getReopenCount() == null ? 1 : ticket.getReopenCount() + 1;
        int updated = requireTicketMapper().update(null, ticketUpdate(ticketId, tenantId)
                .set("ticket_status", "processing")
                .set("reopen_reason", reason)
                .set("reopen_count", reopenCount));
        if (updated <= 0) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        writeRecord(tenantId, ticketId, actorUserId, "reopen", ticket.getTicketStatus(), "processing",
                optionalString(content, reason));
        writeAudit(tenantId, actorUserId, "ticket.reopened", "工单 " + ticketId + " 复开原因 " + reason);
        return row("id", ticketId, "tenantId", tenantId, "ticketStatus", "processing",
                "reopenReason", reason, "reopenCount", reopenCount);
    }

    /**
     * 升级工单并记录升级原因，升级级别由服务端递增避免前端伪造。
     */
    public Map<String, Object> escalateTicket(Long tenantId, Long actorUserId, String roleCode, Long ticketId,
                                              String escalationReason, String targetQueueCode) {
        String reason = stringValue(escalationReason, "升级原因不能为空");
        Ticket ticket = loadTicketForWrite(tenantId, actorUserId, roleCode, ticketId);
        int level = ticket.getEscalationLevel() == null ? 1 : ticket.getEscalationLevel() + 1;
        int updated = requireTicketMapper().update(null, ticketUpdate(ticketId, tenantId)
                .set("escalation_level", level)
                .set("escalation_reason", reason)
                .set("queue_code", optionalString(targetQueueCode, ticket.getQueueCode())));
        if (updated <= 0) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        writeRecord(tenantId, ticketId, actorUserId, "escalate", ticket.getTicketStatus(), ticket.getTicketStatus(), reason);
        writeAudit(tenantId, actorUserId, "ticket.escalated", "工单 " + ticketId + " 升级原因 " + reason);
        return row("id", ticketId, "tenantId", tenantId, "escalationLevel", level,
                "escalationReason", reason, "queueCode", optionalString(targetQueueCode, ticket.getQueueCode()));
    }

    /**
     * 套用处理模板，模板编码进入处理记录，实际回复仍由站内人工处理。
     */
    public Map<String, Object> applyHandlingTemplate(Long tenantId, Long actorUserId, String roleCode, Long ticketId,
                                                     String templateCode) {
        String code = stringValue(templateCode, "处理模板不能为空");
        Ticket ticket = loadTicketForWrite(tenantId, actorUserId, roleCode, ticketId);
        int updated = requireTicketMapper().update(null, ticketUpdate(ticketId, tenantId)
                .set("handling_template_code", code));
        if (updated <= 0) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        writeRecord(tenantId, ticketId, actorUserId, "template_applied", ticket.getTicketStatus(), ticket.getTicketStatus(), code);
        writeAudit(tenantId, actorUserId, "ticket.template_applied", "工单 " + ticketId + " 套用模板 " + code);
        return row("id", ticketId, "tenantId", tenantId, "templateCode", code);
    }

    /**
     * 查询客户工单列表，客户 360 使用当前租户和客户编号双重过滤。
     */
    public List<Map<String, Object>> customerTickets(Long tenantId, Long currentUserId,
                                                     String roleCode, Long customerId) {
        loadCustomerForAccess(tenantId, currentUserId, roleCode, customerId, false);
        List<Ticket> tickets = requireTicketMapper().selectList(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tickets == null) {
            return rows;
        }
        for (Ticket ticket : tickets) {
            if (ticket != null && tenantId.equals(ticket.getTenantId()) && customerId.equals(ticket.getCustomerId())) {
                rows.add(ticketRow(ticket));
            }
        }
        return rows;
    }

    /**
     * 查询工单详情，先按租户加载工单，再以工单真实客户校验读取范围。
     */
    public Map<String, Object> ticketDetail(Long tenantId, Long currentUserId, String roleCode, Long ticketId) {
        return ticketRow(loadTicketForRead(tenantId, currentUserId, roleCode, ticketId));
    }

    /**
     * 查询工单处理记录，记录查询必须建立在已授权工单之上并绑定租户与工单编号。
     */
    public List<Map<String, Object>> ticketRecords(Long tenantId, Long currentUserId,
                                                   String roleCode, Long ticketId) {
        loadTicketForRead(tenantId, currentUserId, roleCode, ticketId);
        List<TicketRecord> records = requireTicketRecordMapper().selectList(new QueryWrapper<TicketRecord>()
                .eq("tenant_id", tenantId)
                .eq("ticket_id", ticketId)
                .orderByAsc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (records == null) {
            return rows;
        }
        for (TicketRecord record : records) {
            if (record != null && tenantId.equals(record.getTenantId()) && ticketId.equals(record.getTicketId())) {
                rows.add(recordRow(record));
            }
        }
        return rows;
    }

    /**
     * 加载可读工单并按其真实客户执行权限校验，防止伪造 ticketId 横向读取。
     */
    private Ticket loadTicketForRead(Long tenantId, Long currentUserId, String roleCode, Long ticketId) {
        Ticket ticket = requireTicketMapper().selectOne(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId)
                .eq("id", ticketId));
        if (ticket == null || ticket.getCustomerId() == null || !tenantId.equals(ticket.getTenantId())) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        loadCustomerForAccess(tenantId, currentUserId, roleCode, ticket.getCustomerId(), false);
        return ticket;
    }

    /**
     * 加载可写工单并按所属客户执行写权限校验，所有运营动作复用同一边界。
     */
    private Ticket loadTicketForWrite(Long tenantId, Long currentUserId, String roleCode, Long ticketId) {
        Ticket ticket = requireTicketMapper().selectOne(new QueryWrapper<Ticket>()
                .eq("tenant_id", tenantId)
                .eq("id", ticketId));
        if (ticket == null || ticket.getCustomerId() == null || !tenantId.equals(ticket.getTenantId())) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        loadCustomerForAccess(tenantId, currentUserId, roleCode, ticket.getCustomerId(), true);
        return ticket;
    }

    /**
     * 将处理记录转换为接口字段，避免直接暴露持久化模型。
     */
    private Map<String, Object> recordRow(TicketRecord record) {
        return row("id", record.getId(), "tenantId", record.getTenantId(), "ticketId", record.getTicketId(),
                "actorUserId", record.getActorUserId(), "actionType", record.getActionType(),
                "fromStatus", record.getFromStatus(), "toStatus", record.getToStatus(),
                "content", record.getContent(), "createdAt", record.getCreatedAt());
    }

    /**
     * 加载工单所属客户并执行数据范围校验，写操作只接受负责人范围或可写共享权限。
     */
    private Customer loadCustomerForAccess(Long tenantId, Long currentUserId, String roleCode,
                                           Long customerId, boolean writeRequired) {
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customerId));
        if (customer == null || !tenantId.equals(customer.getTenantId())) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
        TenantDataScopeService scopeService = tenantDataScopeService;
        boolean allowed = scopeService != null
                ? (writeRequired
                ? scopeService.canWriteObject(tenantId, currentUserId, roleCode, "customer",
                customerId, customer.getOwnerUserId())
                : scopeService.canReadObject(tenantId, currentUserId, roleCode, "customer",
                customerId, customer.getOwnerUserId()))
                : fallbackAccess(currentUserId, roleCode, customer.getOwnerUserId());
        if (!allowed) {
            throw new IllegalArgumentException(writeRequired ? "无权修改该 CRM 数据" : "无权读取该 CRM 数据");
        }
        return customer;
    }

    /**
     * 数据范围组件缺失时仅允许管理员或客户负责人，避免测试和降级场景扩大权限。
     */
    private boolean fallbackAccess(Long currentUserId, String roleCode, Long ownerUserId) {
        return "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)
                || (currentUserId != null && currentUserId.equals(ownerUserId));
    }

    private Map<String, Object> ticketRow(Ticket ticket) {
        return row("id", ticket.getId(), "tenantId", ticket.getTenantId(),
                "ticketNo", ticket.getTicketNo(), "customerId", ticket.getCustomerId(), "contactId", ticket.getContactId(),
                "title", ticket.getTitle(), "issueType", ticket.getIssueType(),
                "priority", ticket.getPriority(), "ticketStatus", ticket.getTicketStatus(),
                "ownerUserId", ticket.getOwnerUserId(), "queueCode", ticket.getQueueCode(),
                "firstResponseDueAt", ticket.getFirstResponseDueAt(), "resolveDueAt", ticket.getResolveDueAt(),
                "slaPaused", Boolean.TRUE.equals(ticket.getSlaPaused()), "slaPauseReason", ticket.getSlaPauseReason(),
                "slaBreached", Boolean.TRUE.equals(ticket.getSlaBreached()),
                "escalationLevel", ticket.getEscalationLevel(), "escalationReason", ticket.getEscalationReason(),
                "handlingTemplateCode", ticket.getHandlingTemplateCode(), "closeReason", ticket.getCloseReason(),
                "reopenReason", ticket.getReopenReason(), "reopenCount", ticket.getReopenCount(),
                "source", ticket.getSource(), "createdByUserId", ticket.getCreatedByUserId(),
                "createdAt", ticket.getCreatedAt(), "updatedAt", ticket.getUpdatedAt());
    }

    private UpdateWrapper<Ticket> ticketUpdate(Long ticketId, Long tenantId) {
        return new UpdateWrapper<Ticket>().eq("tenant_id", tenantId).eq("id", ticketId);
    }

    private void writeRecord(Long tenantId, Long ticketId, Long actorUserId, String actionType,
                             String fromStatus, String toStatus, String content) {
        TicketRecordMapper mapper = ticketRecordMapperProvider == null ? null : ticketRecordMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new TicketRecord(null, tenantId, ticketId, actorUserId, actionType, fromStatus, toStatus, content));
        }
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    /**
     * 生成业务对象编号，编号服务未注入时仍允许旧调用方显式传入编号。
     */
    private String nextBusinessNumber(Long tenantId, String objectType) {
        if (tenantNumberingRuleService == null) {
            return null;
        }
        return tenantNumberingRuleService.nextNumber(tenantId, objectType, LocalDate.now());
    }

    private String normalizeStatus(String status) {
        if (!"open".equals(status) && !"processing".equals(status) && !"waiting_customer".equals(status)
                && !"resolved".equals(status) && !"closed".equals(status)) {
            throw new IllegalArgumentException("工单状态无效");
        }
        return status;
    }

    private Long requiredLong(Object value, String message) {
        Long parsed = optionalLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private Long optionalLong(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value).trim());
    }

    private LocalDateTime optionalDateTime(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : LocalDateTime.parse(String.valueOf(value).trim());
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value, String fallback) {
        return value == null || String.valueOf(value).trim().isEmpty() ? fallback : String.valueOf(value).trim();
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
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

    /**
     * 获取工单处理记录 Mapper，详情记录入口不可在组件缺失时静默返回未授权空数据。
     */
    private TicketRecordMapper requireTicketRecordMapper() {
        TicketRecordMapper mapper = ticketRecordMapperProvider == null
                ? null : ticketRecordMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("工单处理记录组件不可用");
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
}
