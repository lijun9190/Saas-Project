package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketSlaRuleMapper;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.TicketSlaRule;
import com.aicode.saas.service.TenantTicketSlaService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户工单 SLA 服务测试，验证优先级时限和逾期风险识别。
 */
class TenantTicketSlaServiceTest {

    /**
     * 验证工单按优先级配置计算响应和解决截止时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCalculateDueAtFromPriorityRule() {
        TicketSlaRuleMapper ruleMapper = mock(TicketSlaRuleMapper.class);
        when(ruleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TicketSlaRule(1L, 88L, "high", 2, 24, 10L));
        TenantTicketSlaService service = new TenantTicketSlaService(provider(ruleMapper), missingProvider());
        LocalDateTime createdAt = LocalDateTime.of(2026, 6, 1, 9, 0);

        Map<String, Object> row = service.calculateDueAt(88L, "high", createdAt);

        assertEquals(createdAt.plusHours(2), row.get("firstResponseDueAt"));
        assertEquals(createdAt.plusHours(24), row.get("resolveDueAt"));
    }

    /**
     * 验证启用业务时间后，SLA 截止时间只在工作日工作时段内累计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCalculateDueAtByBusinessHoursCalendar() {
        TicketSlaRuleMapper ruleMapper = mock(TicketSlaRuleMapper.class);
        TicketSlaRule rule = new TicketSlaRule(1L, 88L, "urgent", 2, 10, 10L);
        rule.enableBusinessCalendar("standard_9_18", 9, 18, false);
        when(ruleMapper.selectOne(any(QueryWrapper.class))).thenReturn(rule);
        TenantTicketSlaService service = new TenantTicketSlaService(provider(ruleMapper), missingProvider());
        LocalDateTime createdAt = LocalDateTime.of(2026, 6, 5, 16, 0);

        Map<String, Object> row = service.calculateDueAt(88L, "urgent", createdAt);

        assertEquals(LocalDateTime.of(2026, 6, 5, 18, 0), row.get("firstResponseDueAt"));
        assertEquals(LocalDateTime.of(2026, 6, 8, 17, 0), row.get("resolveDueAt"));
        assertEquals("standard_9_18", row.get("businessCalendarCode"));
    }

    /**
     * 验证工作台风险只返回当前租户未关闭且已逾期或即将逾期工单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnOverdueAndDueSoonTicketRisks() {
        TicketMapper ticketMapper = mock(TicketMapper.class);
        Ticket overdue = new Ticket(900L, 88L, 501L, null, "已逾期", "delivery", "high", "processing", 20L,
                LocalDateTime.now().minusHours(1), "manual", 10L);
        overdue.markSlaBreached();
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                overdue,
                new Ticket(901L, 88L, 502L, null, "即将逾期", "service", "normal", "open", 20L,
                        LocalDateTime.now().plusHours(3), "manual", 10L),
                new Ticket(902L, 88L, 503L, null, "已关闭", "service", "normal", "closed", 20L,
                        LocalDateTime.now().minusHours(3), "manual", 10L)
        ));
        TenantTicketSlaService service = new TenantTicketSlaService(missingProvider(), provider(ticketMapper));

        List<Map<String, Object>> rows = service.ticketRiskRows(88L, 20L, "member");

        assertEquals(2, rows.size());
        assertEquals("overdue", rows.get(0).get("riskType"));
        assertEquals(true, rows.get(0).get("slaBreached"));
        assertEquals("due_soon", rows.get(1).get("riskType"));
    }

    /**
     * 验证暂停中的工单不会进入 SLA 风险队列，并保留暂停原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipPausedTicketsFromSlaRiskRows() {
        TicketMapper ticketMapper = mock(TicketMapper.class);
        Ticket paused = new Ticket(900L, 88L, 501L, null, "等待客户", "delivery", "high", "waiting_customer", 20L,
                LocalDateTime.now().minusHours(1), "manual", 10L);
        paused.pauseSla("waiting_customer_feedback");
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(paused));
        TenantTicketSlaService service = new TenantTicketSlaService(missingProvider(), provider(ticketMapper));

        List<Map<String, Object>> rows = service.ticketRiskRows(88L, 20L, "member");

        assertEquals(0, rows.size());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
