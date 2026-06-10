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
import java.time.LocalTime;
import java.time.DayOfWeek;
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
        LocalDateTime firstResponseDueAt = addSlaHours(base, rule.getFirstResponseHours(), rule);
        LocalDateTime resolveDueAt = addSlaHours(base, rule.getResolveHours(), rule);
        return row("firstResponseDueAt", firstResponseDueAt,
                "resolveDueAt", resolveDueAt,
                "businessCalendarCode", rule.getBusinessCalendarCode());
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
            if (!isVisibleOpenTicket(ticket, tenantId, currentUserId, roleCode) || ticket.getResolveDueAt() == null
                    || Boolean.TRUE.equals(ticket.getSlaPaused())) {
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
                "ownerUserId", ticket.getOwnerUserId(), "queueCode", ticket.getQueueCode(),
                "resolveDueAt", ticket.getResolveDueAt(), "slaBreached", Boolean.TRUE.equals(ticket.getSlaBreached()),
                "riskType", riskType);
    }

    /**
     * 按规则累计 SLA 小时，自然时间规则直接加小时，业务日历规则跳过非工作时段。
     */
    private LocalDateTime addSlaHours(LocalDateTime base, Integer hours, TicketSlaRule rule) {
        int remaining = hours == null ? 0 : hours;
        if (remaining <= 0) {
            return base;
        }
        if ("natural_hours".equals(rule.getBusinessCalendarCode())) {
            return base.plusHours(remaining);
        }
        LocalDateTime cursor = alignToBusinessTime(base, rule);
        while (remaining > 0) {
            cursor = alignToBusinessTime(cursor, rule);
            LocalDateTime end = cursor.toLocalDate().atTime(LocalTime.of(rule.getBusinessEndHour(), 0));
            long available = java.time.Duration.between(cursor, end).toHours();
            if (available >= remaining) {
                return cursor.plusHours(remaining);
            }
            remaining -= (int) Math.max(available, 0);
            cursor = nextBusinessStart(cursor.plusDays(1), rule);
        }
        return cursor;
    }

    /**
     * 将时间对齐到下一段可计费业务时间，避免周末和下班时间参与 SLA。
     */
    private LocalDateTime alignToBusinessTime(LocalDateTime time, TicketSlaRule rule) {
        LocalDateTime cursor = time;
        while (!isBusinessDay(cursor, rule)) {
            cursor = cursor.plusDays(1).toLocalDate().atTime(rule.getBusinessStartHour(), 0);
        }
        LocalDateTime start = cursor.toLocalDate().atTime(rule.getBusinessStartHour(), 0);
        LocalDateTime end = cursor.toLocalDate().atTime(rule.getBusinessEndHour(), 0);
        if (cursor.isBefore(start)) {
            return start;
        }
        if (!cursor.isBefore(end)) {
            return nextBusinessStart(cursor.plusDays(1), rule);
        }
        return cursor;
    }

    private LocalDateTime nextBusinessStart(LocalDateTime time, TicketSlaRule rule) {
        LocalDateTime cursor = time.toLocalDate().atTime(rule.getBusinessStartHour(), 0);
        while (!isBusinessDay(cursor, rule)) {
            cursor = cursor.plusDays(1);
        }
        return cursor;
    }

    private boolean isBusinessDay(LocalDateTime time, TicketSlaRule rule) {
        if (Boolean.TRUE.equals(rule.getIncludeWeekend())) {
            return true;
        }
        DayOfWeek day = time.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
