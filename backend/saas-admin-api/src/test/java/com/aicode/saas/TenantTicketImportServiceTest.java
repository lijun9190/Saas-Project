package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.TicketRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.TicketRecord;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantDictionaryConfigService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantStageConfigService;
import com.aicode.saas.service.TenantTicketImportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户工单导入服务测试，验证历史工单导入的客户、类型、状态、负责人和处理结果边界。
 */
class TenantTicketImportServiceTest {

    /**
     * 验证工单预检会叠加客户关联、类型、状态和负责人校验，且不写工单表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewTicketImportWithCustomerTypeStatusAndOwnerErrorsWithoutWriting() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantDictionaryConfigService dictionaryService = mock(TenantDictionaryConfigService.class);
        TenantStageConfigService stageConfigService = mock(TenantStageConfigService.class);
        String csv = "工单标题,客户名称,类型,状态,负责人,创建时间,处理结果,优先级\n"
                + "登录异常,未来科技,after_sale,open,20,2026-06-01 10:00:00,已处理,normal\n"
                + "客户缺失,不存在客户,after_sale,open,20,2026-06-01 10:00:00,无,normal\n"
                + "类型异常,未来科技,bad_type,open,20,2026-06-01 10:00:00,无,normal\n"
                + "状态异常,未来科技,after_sale,bad_status,20,2026-06-01 10:00:00,无,normal\n"
                + "负责人异常,未来科技,after_sale,open,999,2026-06-01 10:00:00,无,normal\n";
        when(previewService.previewCsv(88L, "ticket", map("content", csv))).thenReturn(basePreview(5, 5, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            return query.getParamNameValuePairs().containsValue(999L)
                    ? null : new TenantMember(1L, 88L, 20L, "member");
        });
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "客服A", "a@example.com", "hash"));
        when(dictionaryService.dictionaryItems(88L, "ticket_type")).thenReturn(Collections.singletonList(
                map("itemCode", "after_sale", "enabled", true)
        ));
        when(stageConfigService.stages(88L, "ticket_status")).thenReturn(Collections.singletonList(
                map("stageCode", "open", "enabled", true)
        ));
        TenantTicketImportService service = service(previewService, customerMapper, ticketMapper, recordMapper,
                memberMapper, userAccountMapper, mock(TenantNumberingRuleService.class), dictionaryService, stageConfigService);

        Map<String, Object> result = service.previewTickets(88L, 10L, "tenant_admin", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(1, summary.get("validRows"));
        assertEquals(4, summary.get("errorRows"));
        assertTrue(errors.stream().anyMatch(error -> String.valueOf(error.get("reason")).contains("客户不存在")));
        assertTrue(errors.stream().anyMatch(error -> String.valueOf(error.get("reason")).contains("工单类型无效")));
        assertTrue(errors.stream().anyMatch(error -> String.valueOf(error.get("reason")).contains("工单状态无效")));
        assertTrue(errors.stream().anyMatch(error -> String.valueOf(error.get("reason")).contains("负责人无效")));
        verify(ticketMapper, never()).insert(any(Ticket.class));
    }

    /**
     * 验证正式导入写入历史创建时间的工单，并将处理结果写入工单处理记录。
     */
    @Test
    void shouldImportTicketAndPersistResultRecordWithoutTriggeringExternalSideEffects() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        TicketRecordMapper recordMapper = mock(TicketRecordMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        TenantDictionaryConfigService dictionaryService = mock(TenantDictionaryConfigService.class);
        TenantStageConfigService stageConfigService = mock(TenantStageConfigService.class);
        String csv = "工单标题,客户名称,类型,状态,负责人,创建时间,处理结果,优先级\n"
                + "登录异常,未来科技,after_sale,open,20,2026-06-01 10:00:00,已远程协助处理,normal\n";
        when(previewService.previewCsv(88L, "ticket", map("content", csv))).thenReturn(basePreview(1, 1, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "客服A", "a@example.com", "hash"));
        when(numberingRuleService.nextNumber(88L, "ticket", LocalDate.of(2026, 6, 1))).thenReturn("TK2026060001");
        when(dictionaryService.dictionaryItems(88L, "ticket_type")).thenReturn(Collections.singletonList(
                map("itemCode", "after_sale", "enabled", true)
        ));
        when(stageConfigService.stages(88L, "ticket_status")).thenReturn(Collections.singletonList(
                map("stageCode", "open", "enabled", true)
        ));
        TenantTicketImportService service = service(previewService, customerMapper, ticketMapper, recordMapper,
                memberMapper, userAccountMapper, numberingRuleService, dictionaryService, stageConfigService);

        Map<String, Object> result = service.importTickets(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(1, result.get("createdCount"));
        ArgumentCaptor<Ticket> ticketCaptor = ArgumentCaptor.forClass(Ticket.class);
        ArgumentCaptor<TicketRecord> recordCaptor = ArgumentCaptor.forClass(TicketRecord.class);
        verify(ticketMapper).insert(ticketCaptor.capture());
        verify(recordMapper).insert(recordCaptor.capture());
        Ticket ticket = ticketCaptor.getValue();
        assertEquals("TK2026060001", ticket.getTicketNo());
        assertEquals(501L, ticket.getCustomerId());
        assertEquals("after_sale", ticket.getIssueType());
        assertEquals("open", ticket.getTicketStatus());
        assertEquals(LocalDateTime.of(2026, 6, 1, 10, 0), ticket.getCreatedAt());
        assertEquals("已远程协助处理", recordCaptor.getValue().getContent());
    }

    private TenantTicketImportService service(TenantImportPreviewService previewService, CustomerMapper customerMapper,
                                             TicketMapper ticketMapper, TicketRecordMapper recordMapper,
                                             TenantMemberMapper memberMapper, UserAccountMapper userAccountMapper,
                                             TenantNumberingRuleService numberingRuleService,
                                             TenantDictionaryConfigService dictionaryService,
                                             TenantStageConfigService stageConfigService) {
        return new TenantTicketImportService(provider(previewService), provider(customerMapper), provider(ticketMapper),
                provider(recordMapper), provider(memberMapper), provider(userAccountMapper), provider(numberingRuleService),
                provider(dictionaryService), provider(stageConfigService));
    }

    private Map<String, Object> basePreview(int totalRows, int validRows, int errorRows) {
        return map("imported", false, "summary", map(
                "totalRows", totalRows, "validRows", validRows, "errorRows", errorRows, "skippedRows", 0,
                "recognizedFields", Arrays.asList("title", "customerName", "ticketType", "ticketStatus",
                        "ownerUserId", "createdAt", "result", "priority"),
                "headerErrors", Collections.emptyList(), "rowErrors", Collections.emptyList()));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
