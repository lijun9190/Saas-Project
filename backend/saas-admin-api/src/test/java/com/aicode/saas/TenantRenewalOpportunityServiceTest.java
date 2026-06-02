package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantRenewalOpportunityService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 续约商机建议服务测试，验证临期合同建议、确认创建和来源合同幂等。
 */
class TenantRenewalOpportunityServiceTest {

    /**
     * 验证临期有效合同在没有来源续约商机时会返回创建建议。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSuggestRenewalOpportunityForExpiringContractWithoutSourceOpportunity() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Contract contract = contract(301L, 501L, LocalDate.now().plusDays(12));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(contract));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        TenantRenewalOpportunityService service = new TenantRenewalOpportunityService(
                provider(contractMapper), provider(opportunityMapper));

        List<Map<String, Object>> suggestions = service.renewalOpportunitySuggestions(88L, 10L, "tenant_admin", map());

        assertEquals(1, suggestions.size());
        assertEquals(301L, suggestions.get(0).get("sourceContractId"));
        assertEquals(501L, suggestions.get(0).get("sourceCustomerId"));
        assertEquals("临期合同缺少续约商机", suggestions.get(0).get("suggestionReason"));
    }

    /**
     * 验证确认创建续约商机时写入来源字段，重复确认直接返回已有商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalOpportunityWithSourceFieldsAndSkipDuplicate() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Contract contract = contract(301L, 501L, LocalDate.now().plusDays(12));
        Opportunity existing = new Opportunity(901L, 88L, 501L, "年度服务合同续约商机", 20L,
                100000, "renewal_check", LocalDate.now().plusDays(42), null);
        existing.markRenewalSource(301L, 501L, "临期合同缺少续约商机");
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(contract);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null, existing);
        TenantRenewalOpportunityService service = new TenantRenewalOpportunityService(
                provider(contractMapper), provider(opportunityMapper));

        Map<String, Object> created = service.createSuggestedRenewalOpportunity(88L, 20L, 301L);
        Map<String, Object> duplicated = service.createSuggestedRenewalOpportunity(88L, 20L, 301L);

        assertEquals(false, created.get("duplicated"));
        assertEquals(true, duplicated.get("duplicated"));
        ArgumentCaptor<Opportunity> captor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).insert(captor.capture());
        assertEquals(301L, captor.getValue().getSourceContractId());
        assertEquals(501L, captor.getValue().getSourceCustomerId());
        assertEquals("临期合同缺少续约商机", captor.getValue().getSuggestionReason());
    }

    /**
     * 验证已有来源合同续约商机时不会重复给出建议。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipSuggestionWhenSourceOpportunityExists() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Contract contract = contract(301L, 501L, LocalDate.now().plusDays(12));
        Opportunity existing = new Opportunity(901L, 88L, 501L, "年度服务合同续约商机", 20L,
                100000, "renewal_check", LocalDate.now().plusDays(42), null);
        existing.markRenewalSource(301L, 501L, "临期合同缺少续约商机");
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(contract));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(existing));
        TenantRenewalOpportunityService service = new TenantRenewalOpportunityService(
                provider(contractMapper), provider(opportunityMapper));

        List<Map<String, Object>> suggestions = service.renewalOpportunitySuggestions(88L, 10L, "tenant_admin", map());

        assertEquals(0, suggestions.size());
        verify(opportunityMapper, never()).insert(any(Opportunity.class));
    }

    private Contract contract(Long id, Long customerId, LocalDate expireDate) {
        return new Contract(id, 88L, customerId, 901L, null, "HT-001", "年度服务合同",
                100000L, null, null, expireDate, "active", 10L);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
