package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantSourceConversionReportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户来源转化报表服务测试，验证按线索来源贯穿客户、商机和赢单金额。
 */
class TenantSourceConversionReportServiceTest {

    /**
     * 验证来源转化报表按当前租户和负责人范围统计线索、客户、商机、赢单数和赢单金额。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSourceConversionRowsWithinTenantAndOwner() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Lead webLead = new Lead(301L, 88L, "官网线索", "官网", 20L);
        webLead.markConverted(401L);
        Lead webOpen = new Lead(302L, 88L, "官网未转化", "官网", 20L);
        Lead expoLead = new Lead(303L, 88L, "展会线索", "展会", 20L);
        expoLead.markConverted(402L);
        Lead otherOwner = new Lead(304L, 88L, "他人线索", "官网", 21L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(webLead, webOpen, expoLead, otherOwner));
        Customer webCustomer = new Customer(401L, 88L, "官网客户", 20L, 301L, "陈总");
        Customer expoCustomer = new Customer(402L, 88L, "展会客户", 20L, 303L, "李总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(webCustomer, expoCustomer));
        Opportunity webWon = new Opportunity(901L, 88L, 401L, "官网赢单", 20L,
                100000, "won", LocalDate.now(), null);
        webWon.changeStage("won", "won");
        Opportunity expoOpen = new Opportunity(902L, 88L, 402L, "展会商机", 20L,
                200000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(webWon, expoOpen));
        TenantSourceConversionReportService service = new TenantSourceConversionReportService(
                provider(leadMapper), provider(customerMapper), provider(opportunityMapper));

        List<Map<String, Object>> rows = service.tenantSourceConversionReport(88L, 20L, "member");

        assertEquals(2, rows.size());
        assertTrue(rows.stream().anyMatch(row -> "官网".equals(row.get("source"))
                && Integer.valueOf(2).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("customerCount"))
                && Integer.valueOf(50).equals(row.get("leadToCustomerConversionRatePercent"))
                && Integer.valueOf(1).equals(row.get("opportunityCount"))
                && Integer.valueOf(1).equals(row.get("wonOpportunityCount"))
                && Long.valueOf(100000L).equals(row.get("wonAmountCent"))));
        assertTrue(rows.stream().anyMatch(row -> "展会".equals(row.get("source"))
                && Integer.valueOf(1).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("customerCount"))
                && Integer.valueOf(1).equals(row.get("opportunityCount"))
                && Integer.valueOf(0).equals(row.get("wonOpportunityCount"))));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
