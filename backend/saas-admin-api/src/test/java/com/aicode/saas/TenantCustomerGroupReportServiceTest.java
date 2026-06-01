package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.service.TenantCustomerGroupReportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 集团客户汇总服务测试，验证母子客户经营数据在租户边界内聚合。
 */
class TenantCustomerGroupReportServiceTest {

    /**
     * 验证集团汇总会合并子客户商机、合同、工单、回访和续约风险。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregateGroupCustomerBusinessMetrics() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        Customer group = new Customer(1L, 88L, "集团客户", 10L, null, "集团联系人");
        Customer child = new Customer(2L, 88L, "子公司", 11L, null, "子公司联系人");
        child.assignParentCustomer(1L);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(group);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(group, child,
                new Customer(3L, 99L, "其他租户", 12L, null, "外部")));
        Opportunity openOpportunity = new Opportunity(101L, 88L, 2L, "子公司采购", 11L,
                120000, "proposal", LocalDate.now().plusDays(20), null);
        Opportunity wonOpportunity = new Opportunity(102L, 88L, 1L, "集团续购", 10L,
                80000, "won", LocalDate.now(), null);
        wonOpportunity.changeStage("won", "won");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(openOpportunity, wonOpportunity));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contract(201L, 88L, 1L, 102L, null, "HT-1", "集团合同",
                        90000L, LocalDate.now(), LocalDate.now(), LocalDate.now().plusDays(15), "active", 10L),
                new Contract(202L, 88L, 2L, 101L, null, "HT-2", "子公司合同",
                        60000L, LocalDate.now(), LocalDate.now(), LocalDate.now().plusDays(90), "active", 11L)
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(301L, 88L, 2L, null, "服务问题", "service", "high", "open", 11L,
                        LocalDateTime.now().plusDays(1), "manual", 10L),
                new Ticket(302L, 88L, 1L, null, "已关闭问题", "service", "normal", "closed", 10L,
                        null, "manual", 10L)
        ));
        when(visitMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerSuccessVisit(401L, 88L, 1L, "customer", 1L, 5, "满意", "续费", 10L, LocalDateTime.now()),
                new CustomerSuccessVisit(402L, 88L, 2L, "customer", 2L, 4, "正常", "复盘", 11L, LocalDateTime.now())
        ));
        TenantCustomerGroupReportService service = new TenantCustomerGroupReportService(provider(customerMapper),
                provider(opportunityMapper), provider(contractMapper), provider(ticketMapper), provider(visitMapper));

        Map<String, Object> summary = service.groupSummary(88L, 1L, 10L, "tenant_admin");

        assertEquals(2, summary.get("customerCount"));
        assertEquals(200000L, summary.get("opportunityAmountCent"));
        assertEquals(150000L, summary.get("contractAmountCent"));
        assertEquals(1, summary.get("openTicketCount"));
        assertEquals(2, summary.get("successVisitCount"));
        assertEquals(1, summary.get("renewalRiskCount"));
        assertEquals(2, ((List<?>) summary.get("customers")).size());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
