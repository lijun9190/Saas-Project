package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantTicketService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户工单服务测试，验证工单创建、流转和租户边界。
 */
class TenantTicketServiceTest {

    /**
     * 验证创建工单时校验当前租户客户并写入处理记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTicketWithinTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        when(numberingRuleService.nextNumber(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq("ticket"), any()))
                .thenReturn("TICKET202606070001");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "售后客户", 10L, null, "陈总"));
        when(ticketMapper.insert(any(Ticket.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 900L);
            return 1;
        });
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());
        service.setTenantNumberingRuleService(numberingRuleService);

        Map<String, Object> row = service.createTicket(88L, 10L, "tenant_admin", map(
                "customerId", 501L, "title", "交付延期咨询", "issueType", "delivery",
                "priority", "high", "ownerUserId", 20L, "source", "manual"));

        assertEquals(900L, row.get("id"));
        assertEquals("TICKET202606070001", row.get("ticketNo"));
        assertEquals("open", row.get("ticketStatus"));
        verify(recordMapper).insert(any());
    }

    /**
     * 验证工单状态流转只更新当前租户记录并追加处理记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMoveTicketStatusWithinTenant() {
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        when(ticketMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantTicketService service = new TenantTicketService(missingProvider(), provider(ticketMapper),
                provider(recordMapper), missingProvider());

        Map<String, Object> row = service.updateTicketStatus(88L, 10L, 900L, "waiting_customer", "等待客户确认");

        assertEquals("waiting_customer", row.get("ticketStatus"));
        verify(recordMapper).insert(any());
    }

    /**
     * 验证客户 360 只展示当前租户当前客户工单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerTicketsWithinTenant() {
        TicketMapper ticketMapper = mock(TicketMapper.class);
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(900L, 88L, 501L, null, "交付延期咨询", "delivery", "high", "open", 20L,
                        LocalDateTime.now().plusHours(2), "manual", 10L),
                new Ticket(901L, 99L, 501L, null, "外部工单", "delivery", "high", "open", 20L,
                        LocalDateTime.now().plusHours(2), "manual", 10L)
        ));
        TenantTicketService service = new TenantTicketService(missingProvider(), provider(ticketMapper),
                missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.customerTickets(88L, 501L);

        assertEquals(1, rows.size());
        assertEquals("交付延期咨询", rows.get(0).get("title"));
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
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

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
