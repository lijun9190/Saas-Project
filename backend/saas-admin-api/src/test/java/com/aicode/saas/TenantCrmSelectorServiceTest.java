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
