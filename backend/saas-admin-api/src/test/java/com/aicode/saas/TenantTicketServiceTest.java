package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.TicketRecord;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantDataScopeService;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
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
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Ticket(900L, 88L, 501L, null, "交付延期咨询", "delivery", "high", "open", 10L,
                        LocalDateTime.now().plusHours(2), "manual", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "售后客户", 10L, null, "陈总"));
        when(ticketMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());

        Map<String, Object> row = service.updateTicketStatus(88L, 10L, "member", 900L,
                "waiting_customer", "等待客户确认");

        assertEquals("waiting_customer", row.get("ticketStatus"));
        verify(recordMapper).insert(any());
    }

    /**
     * 验证客户 360 只展示当前租户当前客户工单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerTicketsWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        Customer customer = new Customer(501L, 88L, "售后客户", 30L, null, "陈总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(true);
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(900L, 88L, 501L, null, "交付延期咨询", "delivery", "high", "open", 20L,
                        LocalDateTime.now().plusHours(2), "manual", 10L),
                new Ticket(901L, 99L, 501L, null, "外部工单", "delivery", "high", "open", 20L,
                        LocalDateTime.now().plusHours(2), "manual", 10L)
        ));
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                missingProvider(), missingProvider());
        service.setTenantDataScopeService(dataScopeService);

        List<Map<String, Object>> rows = service.customerTickets(88L, 10L, "member", 501L);

        assertEquals(1, rows.size());
        assertEquals("交付延期咨询", rows.get(0).get("title"));
    }

    /**
     * 验证普通成员不能借用同租户其他客户编号创建工单。
     */
    @Test
    void shouldRejectCreatingTicketForUnreadableCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        Customer customer = new Customer(501L, 88L, "其他客户", 30L, null, "陈总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(false);
        TenantTicketService service = new TenantTicketService(provider(customerMapper), missingProvider(),
                missingProvider(), missingProvider());
        service.setTenantDataScopeService(dataScopeService);

        assertThrows(IllegalArgumentException.class, () -> service.createTicket(88L, 10L, "member",
                map("customerId", 501L, "title", "越权工单")));
    }

    /**
     * 验证状态变更必须按工单真实客户校验写范围，不能仅凭工单编号更新。
     */
    @Test
    void shouldRejectStatusChangeForTicketOutsideCustomerWriteScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        Ticket ticket = new Ticket(900L, 88L, 501L, null, "其他工单", "delivery", "high", "open", 30L,
                LocalDateTime.now().plusHours(2), "manual", 30L);
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(ticket);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "其他客户", 30L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(false);
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                missingProvider(), missingProvider());
        service.setTenantDataScopeService(dataScopeService);

        assertThrows(IllegalArgumentException.class,
                () -> service.updateTicketStatus(88L, 10L, "member", 900L, "closed", "伪造编号"));
    }

    /**
     * 验证工单详情和处理记录都通过工单真实客户执行读取范围校验。
     */
    @Test
    void shouldReadTicketDetailAndRecordsWithinCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        Ticket ticket = new Ticket(900L, 88L, 501L, null, "授权工单", "delivery", "high", "open", 30L,
                LocalDateTime.now().plusHours(2), "manual", 30L);
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(ticket);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "共享客户", 30L, null, "陈总"));
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(true);
        when(recordMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TicketRecord(1L, 88L, 900L, 30L, "create", null, "open", "创建工单")
        ));
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());
        service.setTenantDataScopeService(dataScopeService);

        Map<String, Object> detail = service.ticketDetail(88L, 10L, "member", 900L);
        List<Map<String, Object>> records = service.ticketRecords(88L, 10L, "member", 900L);

        assertEquals("授权工单", detail.get("title"));
        assertEquals(1, records.size());
        assertEquals("create", records.get(0).get("actionType"));
    }

    /**
     * 验证创建工单时写入队列、首次响应期限、解决期限和 SLA 暂停状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTicketWithQueueAndSlaFields() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "售后客户", 10L, null, "陈总"));
        when(ticketMapper.insert(any(Ticket.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 900L);
            return 1;
        });
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());

        Map<String, Object> row = service.createTicket(88L, 10L, "tenant_admin", map(
                "customerId", 501L, "ticketNo", "TK-900", "title", "严重交付问题",
                "priority", "urgent", "queueCode", "vip_support",
                "firstResponseDueAt", "2026-06-05T18:00:00",
                "resolveDueAt", "2026-06-08T17:00:00"));

        assertEquals("vip_support", row.get("queueCode"));
        assertEquals(LocalDateTime.parse("2026-06-05T18:00:00"), row.get("firstResponseDueAt"));
        assertEquals(false, row.get("slaPaused"));
        assertEquals(false, row.get("slaBreached"));
    }

    /**
     * 验证关闭工单必须填写原因，关闭记录和审计都保留结构化关闭信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseTicketWithReasonAndRecord() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Ticket(900L, 88L, 501L, null, "交付延期咨询", "delivery", "high", "resolved", 10L,
                        LocalDateTime.now().plusHours(2), "manual", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "售后客户", 10L, null, "陈总"));
        when(ticketMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());

        Map<String, Object> row = service.closeTicket(88L, 10L, "member", 900L,
                "solution_confirmed", "客户确认解决");

        assertEquals("closed", row.get("ticketStatus"));
        assertEquals("solution_confirmed", row.get("closeReason"));
        verify(recordMapper).insert(argThat(record -> "close".equals(record.getActionType())
                && "solution_confirmed".equals(record.getContent())));
    }

    /**
     * 验证复开工单会记录复开原因、增加复开次数并重新进入处理中。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReopenTicketWithReasonAndCount() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        Ticket closed = new Ticket(900L, 88L, 501L, null, "交付延期咨询", "delivery", "high", "closed", 10L,
                LocalDateTime.now().plusHours(2), "manual", 10L);
        closed.closeWithReason("solution_confirmed");
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(closed);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "售后客户", 10L, null, "陈总"));
        when(ticketMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());

        Map<String, Object> row = service.reopenTicket(88L, 10L, "member", 900L,
                "issue_reappeared", "问题复现");

        assertEquals("processing", row.get("ticketStatus"));
        assertEquals("issue_reappeared", row.get("reopenReason"));
        assertEquals(1, row.get("reopenCount"));
        verify(recordMapper).insert(argThat(record -> "reopen".equals(record.getActionType())));
    }

    /**
     * 验证升级和模板动作会写入工单处理记录，便于运营复盘。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldEscalateTicketAndApplyTemplateWithRecords() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Ticket(900L, 88L, 501L, null, "交付延期咨询", "delivery", "urgent", "processing", 10L,
                        LocalDateTime.now().minusHours(2), "manual", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "售后客户", 10L, null, "陈总"));
        when(ticketMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantTicketService service = new TenantTicketService(provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), missingProvider());

        Map<String, Object> escalated = service.escalateTicket(88L, 10L, "member", 900L,
                "sla_overdue", "manager_review");
        Map<String, Object> templated = service.applyHandlingTemplate(88L, 10L, "member", 900L,
                "delivery_delay_reply");

        assertEquals(1, escalated.get("escalationLevel"));
        assertEquals("sla_overdue", escalated.get("escalationReason"));
        assertEquals("delivery_delay_reply", templated.get("templateCode"));
        verify(recordMapper).insert(argThat(record -> "escalate".equals(record.getActionType())));
        verify(recordMapper).insert(argThat(record -> "template_applied".equals(record.getActionType())));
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
