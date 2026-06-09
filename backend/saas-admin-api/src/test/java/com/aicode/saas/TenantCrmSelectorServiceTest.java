package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.HandoverBatchMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.HandoverBatch;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.TenantCrmSelectorService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CRM 选择器服务测试，验证客户、线索、商机等对象统一按租户和数据范围输出选项。
 */
class TenantCrmSelectorServiceTest {

    /**
     * 验证八类 CRM 对象都会输出稳定的选择器字段，便于前端统一渲染。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSelectorOptionsForSupportedCrmObjects() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        TenantImportJobMapper importJobMapper = mock(TenantImportJobMapper.class);
        HandoverBatchMapper handoverBatchMapper = mock(HandoverBatchMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        Opportunity opportunity = new Opportunity(701L, 88L, 501L, "续约商机", 20L,
                90000, "proposal", LocalDate.now().plusDays(30), null);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(501L, 88L, "C-001", "未来科技", 20L, null, "王经理")));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Lead(601L, 88L, "官网线索", "官网表单", 20L)));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(opportunity));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contract(801L, 88L, 501L, 701L, 901L, "HT-001", "年度合同",
                        90000L, LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1),
                        "active", 20L)));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Ticket(901L, 88L, "TK-001", 501L, null, "续约问题", "renewal",
                        "high", "open", 20L, null, "manual", 10L)));
        when(quoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Quote(1001L, 88L, 701L, "Q-001", "续约报价", "draft", 90000L, 20L)));
        when(importJobMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantImportJob(1101L, 88L, "customer", "客户导入.csv", 128L,
                        "digest", "previewed", "{}", null, 20L)));
        when(handoverBatchMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new HandoverBatch(1201L, 88L, 20L, 21L, 10L, "离职交接", 1, 2, 3, 4)));
        TenantCrmSelectorService service = service(customerMapper, leadMapper, opportunityMapper,
                contractMapper, ticketMapper, quoteMapper, importJobMapper, handoverBatchMapper, dataScopeResolver);

        List<String> objectTypes = Arrays.asList("customer", "lead", "opportunity", "contract",
                "ticket", "quote", "import_job", "handoff");
        for (String objectType : objectTypes) {
            List<Map<String, Object>> options = service.selectableOptions(88L, 10L, "tenant_admin",
                    objectType, map("limit", 10));

            assertEquals(1, options.size());
            assertEquals(objectType, options.get(0).get("objectType"));
            assertEquals(true, options.get(0).containsKey("id"));
            assertEquals(true, options.get(0).containsKey("label"));
            assertEquals(true, options.get(0).containsKey("subtitle"));
            assertEquals(true, options.get(0).containsKey("status"));
        }
    }

    /**
     * 验证普通成员、部门主管和租户管理员都只能看到数据范围允许的客户选项。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyRoleDataScopeToCustomerSelectors() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "本人客户", 10L, null, "本人联系人"),
                new Customer(502L, 88L, "部门客户", 20L, null, "部门联系人"),
                new Customer(503L, 88L, "跨部门客户", 30L, null, "跨部门联系人"),
                new Customer(504L, 99L, "其他租户客户", 10L, null, "其他联系人")
        ));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "department_manager", null))
                .thenReturn(Arrays.asList(10L, 20L));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", 20L))
                .thenReturn(Collections.emptyList());
        TenantCrmSelectorService service = service(customerMapper, mock(LeadMapper.class),
                mock(OpportunityMapper.class), mock(ContractMapper.class), mock(TicketMapper.class),
                mock(QuoteMapper.class), mock(TenantImportJobMapper.class), mock(HandoverBatchMapper.class),
                dataScopeResolver);

        assertEquals(1, service.selectableOptions(88L, 10L, "member", "customer", map()).size());
        assertEquals(2, service.selectableOptions(88L, 10L, "department_manager", "customer", map()).size());
        assertEquals(3, service.selectableOptions(88L, 10L, "tenant_admin", "customer", map()).size());
        assertEquals(0, service.selectableOptions(88L, 10L, "member", "customer",
                map("ownerUserId", 20L)).size());
    }

    /**
     * 验证各类 CRM 对象选择器都遵循普通成员、部门主管和租户管理员的数据范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyRoleDataScopeToAllCrmObjectSelectors() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        TenantImportJobMapper importJobMapper = mock(TenantImportJobMapper.class);
        HandoverBatchMapper handoverBatchMapper = mock(HandoverBatchMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "department_manager", null))
                .thenReturn(Arrays.asList(10L, 20L));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Customer(501L, 88L, "本人客户", 10L, null, "本人联系人"),
                new Customer(502L, 88L, "部门客户", 20L, null, "部门联系人"),
                new Customer(503L, 88L, "外部客户", 30L, null, "外部联系人")
        ));
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(601L, 88L, "本人线索", "官网", 10L),
                new Lead(602L, 88L, "部门线索", "官网", 20L),
                new Lead(603L, 88L, "外部线索", "官网", 30L)
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(701L, 88L, 501L, "本人商机", 10L, 1000, "proposal", LocalDate.now(), null),
                new Opportunity(702L, 88L, 502L, "部门商机", 20L, 1000, "proposal", LocalDate.now(), null),
                new Opportunity(703L, 88L, 503L, "外部商机", 30L, 1000, "proposal", LocalDate.now(), null)
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contract(801L, 88L, 501L, 701L, null, "HT-1", "本人合同",
                        1000L, LocalDate.now(), LocalDate.now(), LocalDate.now(), "active", 10L),
                new Contract(802L, 88L, 502L, 702L, null, "HT-2", "部门合同",
                        1000L, LocalDate.now(), LocalDate.now(), LocalDate.now(), "active", 20L),
                new Contract(803L, 88L, 503L, 703L, null, "HT-3", "外部合同",
                        1000L, LocalDate.now(), LocalDate.now(), LocalDate.now(), "active", 30L)
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(901L, 88L, "TK-1", 501L, null, "本人工单", "support", "normal", "open", 10L, null, "manual", 10L),
                new Ticket(902L, 88L, "TK-2", 502L, null, "部门工单", "support", "normal", "open", 20L, null, "manual", 20L),
                new Ticket(903L, 88L, "TK-3", 503L, null, "外部工单", "support", "normal", "open", 30L, null, "manual", 30L)
        ));
        when(quoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Quote(1001L, 88L, 701L, "Q-1", "本人报价", "draft", 1000L, 30L),
                new Quote(1002L, 88L, 702L, "Q-2", "部门报价", "draft", 1000L, 30L),
                new Quote(1003L, 88L, 703L, "Q-3", "外部报价", "draft", 1000L, 30L)
        ));
        when(importJobMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantImportJob(1101L, 88L, "customer", "本人导入.csv", 1L, "d1", "previewed", "{}", null, 10L),
                new TenantImportJob(1102L, 88L, "customer", "部门导入.csv", 1L, "d2", "previewed", "{}", null, 20L),
                new TenantImportJob(1103L, 88L, "customer", "外部导入.csv", 1L, "d3", "previewed", "{}", null, 30L)
        ));
        when(handoverBatchMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new HandoverBatch(1201L, 88L, 10L, 20L, 10L, "本人交接", 1, 1, 1, 1),
                new HandoverBatch(1202L, 88L, 20L, 30L, 20L, "部门交接", 1, 1, 1, 1),
                new HandoverBatch(1203L, 88L, 30L, 31L, 30L, "外部交接", 1, 1, 1, 1)
        ));
        TenantCrmSelectorService service = service(customerMapper, leadMapper, opportunityMapper,
                contractMapper, ticketMapper, quoteMapper, importJobMapper, handoverBatchMapper, dataScopeResolver);

        for (String objectType : Arrays.asList("customer", "lead", "opportunity", "contract",
                "ticket", "quote", "import_job", "handoff")) {
            assertEquals(1, service.selectableOptions(88L, 10L, "member", objectType, map()).size(), objectType);
            assertEquals(2, service.selectableOptions(88L, 10L, "department_manager", objectType, map()).size(), objectType);
            assertEquals(3, service.selectableOptions(88L, 10L, "tenant_admin", objectType, map()).size(), objectType);
        }
    }

    /**
     * 验证业务筛选条件会继续在权限范围内收敛，并拒绝不支持的对象类型。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterByKeywordCustomerStatusLimitAndRejectUnsupportedType() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        Opportunity match = new Opportunity(701L, 88L, 501L, "重点续约商机", 20L,
                90000, "proposal", LocalDate.now().plusDays(30), null);
        Opportunity blockedByCustomer = new Opportunity(702L, 88L, 502L, "重点扩容商机", 20L,
                120000, "proposal", LocalDate.now().plusDays(30), null);
        Opportunity blockedByStatus = new Opportunity(703L, 88L, 501L, "重点输单商机", 20L,
                120000, "proposal", LocalDate.now().plusDays(30), null);
        blockedByStatus.changeStage("closed", "lost");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                match, blockedByCustomer, blockedByStatus
        ));
        TenantCrmSelectorService service = service(mock(CustomerMapper.class), mock(LeadMapper.class),
                opportunityMapper, mock(ContractMapper.class), mock(TicketMapper.class), mock(QuoteMapper.class),
                mock(TenantImportJobMapper.class), mock(HandoverBatchMapper.class), dataScopeResolver);

        List<Map<String, Object>> options = service.selectableOptions(88L, 10L, "tenant_admin",
                "opportunity", map("keyword", "续约", "customerId", 501L, "status", "open", "limit", 1));

        assertEquals(1, options.size());
        assertEquals(701L, options.get(0).get("id"));
        assertThrows(IllegalArgumentException.class, () -> service.selectableOptions(88L, 10L,
                "tenant_admin", "unknown", map()));
    }

    /**
     * 验证报价选择器必须以关联商机负责人为准，不能因报价创建人是当前用户而绕过商机数据范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectQuoteWhenRelatedOpportunityIsOutsideReadableScope() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Opportunity(701L, 88L, 501L, "跨团队商机", 20L,
                        90000, "proposal", LocalDate.now().plusDays(30), null)
        ));
        when(quoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Quote(1001L, 88L, 701L, "Q-001", "跨团队报价", "draft", 90000L, 10L)
        ));
        TenantCrmSelectorService service = service(mock(CustomerMapper.class), mock(LeadMapper.class),
                opportunityMapper, mock(ContractMapper.class), mock(TicketMapper.class), quoteMapper,
                mock(TenantImportJobMapper.class), mock(HandoverBatchMapper.class), dataScopeResolver);

        List<Map<String, Object>> options = service.selectableOptions(88L, 10L, "member", "quote", map());

        assertEquals(0, options.size());
    }

    private TenantCrmSelectorService service(CustomerMapper customerMapper,
                                            LeadMapper leadMapper,
                                            OpportunityMapper opportunityMapper,
                                            ContractMapper contractMapper,
                                            TicketMapper ticketMapper,
                                            QuoteMapper quoteMapper,
                                            TenantImportJobMapper importJobMapper,
                                            HandoverBatchMapper handoverBatchMapper,
                                            CrmDataScopeResolver dataScopeResolver) {
        return new TenantCrmSelectorService(provider(customerMapper), provider(leadMapper),
                provider(opportunityMapper), provider(contractMapper), provider(ticketMapper),
                provider(quoteMapper), provider(importJobMapper), provider(handoverBatchMapper),
                provider(dataScopeResolver));
    }

    private <T> ObjectProvider<T> provider(T value) {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return value;
            }

            @Override
            public T getIfAvailable() {
                return value;
            }

            @Override
            public T getIfUnique() {
                return value;
            }

            @Override
            public T getObject() {
                return value;
            }
        };
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
