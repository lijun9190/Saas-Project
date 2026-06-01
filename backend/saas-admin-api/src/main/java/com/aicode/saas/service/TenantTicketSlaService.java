package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketSlaRuleMapper;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.TicketSlaRule;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户工单 SLA 服务，负责计算工单时限并识别逾期风险。
 */
@Service
public class TenantTicketSlaService {
    private static final int DEFAULT_RESPONSE_HOURS = 4;
    private static final int DEFAULT_RESOLVE_HOURS = 48;
    private static final int DUE_SOON_HOURS = 24;

    private final ObjectProvider<TicketSlaRuleMapper> ticketSlaRuleMapperProvider;
    private final ObjectProvider<TicketMapper> ticketMapperProvider;

    /**
     * 注入 SLA 规则和工单读模型依赖，规则缺失时使用默认时限。
     */
    @Autowired
    public TenantTicketSlaService(ObjectProvider<TicketSlaRuleMapper> ticketSlaRuleMapperProvider,
                                  ObjectProvider<TicketMapper> ticketMapperProvider) {
        this.ticketSlaRuleMapperProvider = ticketSlaRuleMapperProvider;
        this.ticketMapperProvider = ticketMapperProvider;
    }

    /**
     * 按优先级计算首次响应和解决截止时间。
     */
    public Map<String, Object> calculateDueAt(Long tenantId, String priority, LocalDateTime createdAt) {
        TicketSlaRule rule = loadRule(tenantId, priority);
        LocalDateTime base = createdAt == null ? LocalDateTime.now() : createdAt;
        return row("firstResponseDueAt", base.plusHours(rule.getFirstResponseHours()),
                "resolveDueAt", base.plusHours(rule.getResolveHours()));
    }

    /**
     * 返回当前租户当前可见范围内的逾期和即将逾期工单。
     */
    public List<Map<String, Object>> ticketRiskRows(Long tenantId, Long currentUserId, String roleCode) {
        TicketMapper mapper = ticketMapperProvider == null ? null : ticketMapperProvider.getIfAvailable();
        List<Map<String, Object>> rows = new ArrayList<>();
        if (mapper == null) {
            return rows;
        }
        QueryWrapper<Ticket> query = new QueryWrapper<Ticket>().eq("tenant_id", tenantId);
        if ("member".equals(roleCode)) {
            query.eq("owner_user_id", currentUserId);
        }
        List<Ticket> tickets = mapper.selectList(query);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dueSoonLimit = now.plusHours(DUE_SOON_HOURS);
        if (tickets == null) {
            return rows;
        }
        for (Ticket ticket : tickets) {
            if (!isVisibleOpenTicket(ticket, tenantId, currentUserId, roleCode) || ticket.getResolveDueAt() == null) {
                continue;
            }
            if (ticket.getResolveDueAt().isBefore(now)) {
                rows.add(ticketRiskRow(ticket, "overdue"));
            } else if (!ticket.getResolveDueAt().isAfter(dueSoonLimit)) {
                rows.add(ticketRiskRow(ticket, "due_soon"));
            }
        }
        return rows;
    }

    private TicketSlaRule loadRule(Long tenantId, String priority) {
        TicketSlaRuleMapper mapper = ticketSlaRuleMapperProvider == null ? null : ticketSlaRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            return defaultRule(tenantId, priority);
        }
        TicketSlaRule rule = mapper.selectOne(new QueryWrapper<TicketSlaRule>()
                .eq("tenant_id", tenantId)
                .eq("priority", priority));
        return rule == null ? defaultRule(tenantId, priority) : rule;
    }

    private TicketSlaRule defaultRule(Long tenantId, String priority) {
        return new TicketSlaRule(null, tenantId, priority == null ? "normal" : priority,
                DEFAULT_RESPONSE_HOURS, DEFAULT_RESOLVE_HOURS, null);
    }

    private boolean isVisibleOpenTicket(Ticket ticket, Long tenantId, Long currentUserId, String roleCode) {
        return ticket != null
                && tenantId.equals(ticket.getTenantId())
                && !"closed".equals(ticket.getTicketStatus())
                && !"resolved".equals(ticket.getTicketStatus())
                && (!"member".equals(roleCode) || currentUserId.equals(ticket.getOwnerUserId()));
    }

    private Map<String, Object> ticketRiskRow(Ticket ticket, String riskType) {
        return row("id", ticket.getId(), "customerId", ticket.getCustomerId(), "title", ticket.getTitle(),
                "priority", ticket.getPriority(), "ticketStatus", ticket.getTicketStatus(),
                "ownerUserId", ticket.getOwnerUserId(), "resolveDueAt", ticket.getResolveDueAt(),
                "riskType", riskType);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
