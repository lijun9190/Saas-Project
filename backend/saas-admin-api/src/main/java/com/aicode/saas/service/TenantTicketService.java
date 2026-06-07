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
     * 创建当前租户客户工单，默认进入 open 状态并写入创建记录。
     */
    public Map<String, Object> createTicket(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long customerId = requiredLong(body.get("customerId"), "客户ID不能为空");
        Customer customer = requireCustomerMapper().selectOne(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("id", customerId));
        if (customer == null || ("member".equals(roleCode) && !actorUserId.equals(customer.getOwnerUserId()))) {
            throw new IllegalArgumentException("客户不存在或不属于当前企业");
        }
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
        requireTicketMapper().insert(ticket);
        writeRecord(tenantId, ticket.getId(), actorUserId, "create", null, "open", "创建工单");
        writeAudit(tenantId, actorUserId, "ticket.created", "客户 " + customerId + " 创建工单 " + ticket.getTitle());
        return ticketRow(ticket);
    }

    /**
     * 更新工单状态，状态变化会追加处理记录并写入审计。
     */
    public Map<String, Object> updateTicketStatus(Long tenantId, Long actorUserId, Long ticketId,
                                                  String status, String content) {
        String normalized = normalizeStatus(status);
        int updated = requireTicketMapper().update(null, new UpdateWrapper<Ticket>()
                .set("ticket_status", normalized)
                .eq("tenant_id", tenantId)
                .eq("id", ticketId));
        if (updated <= 0) {
            throw new IllegalArgumentException("工单不存在或不属于当前企业");
        }
        writeRecord(tenantId, ticketId, actorUserId, "status_changed", null, normalized,
                optionalString(content, "状态更新为 " + normalized));
        writeAudit(tenantId, actorUserId, "ticket.status_changed", "工单 " + ticketId + " 状态更新为 " + normalized);
        return row("id", ticketId, "tenantId", tenantId, "ticketStatus", normalized);
    }

    /**
     * 查询客户工单列表，客户 360 使用当前租户和客户编号双重过滤。
     */
    public List<Map<String, Object>> customerTickets(Long tenantId, Long customerId) {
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

    private Map<String, Object> ticketRow(Ticket ticket) {
        return row("id", ticket.getId(), "tenantId", ticket.getTenantId(),
                "ticketNo", ticket.getTicketNo(), "customerId", ticket.getCustomerId(), "contactId", ticket.getContactId(),
                "title", ticket.getTitle(), "issueType", ticket.getIssueType(),
                "priority", ticket.getPriority(), "ticketStatus", ticket.getTicketStatus(),
                "ownerUserId", ticket.getOwnerUserId(), "resolveDueAt", ticket.getResolveDueAt(),
                "source", ticket.getSource(), "createdByUserId", ticket.getCreatedByUserId(),
                "createdAt", ticket.getCreatedAt(), "updatedAt", ticket.getUpdatedAt());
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

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
