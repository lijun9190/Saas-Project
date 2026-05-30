package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerBusinessRecordMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerBusinessRecord;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantCustomerBusinessRecordService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户业务记录服务测试，验证合同类记录只能挂在当前租户当前客户和其商机下。
 */
class TenantCustomerBusinessRecordServiceTest {

    /**
     * 验证新增业务记录会校验客户归属、关联商机归属，并按当前租户客户写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateBusinessRecordForTenantCustomerAndOpportunity() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerBusinessRecordMapper recordMapper = mock(CustomerBusinessRecordMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "合同客户", 20L, null, "陈总"));
        when(opportunityMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Opportunity(901L, 88L, 501L, "年度商机", 20L,
                        1200000, "contract", LocalDate.of(2026, 6, 30), null));
        TenantCustomerBusinessRecordService service = new TenantCustomerBusinessRecordService(
                provider(customerMapper), provider(opportunityMapper), provider(recordMapper));

        Map<String, Object> result = service.createBusinessRecord(88L, 10L, "admin", 501L, map(
                "recordName", "2026 年服务合同",
                "amountCent", 1200000L,
                "recordStatus", "active",
                "startDate", "2026-06-01",
                "endDate", "2027-05-31",
                "opportunityId", 901L
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(501L, result.get("customerId"));
        assertEquals(901L, result.get("opportunityId"));
        ArgumentCaptor<CustomerBusinessRecord> recordCaptor = ArgumentCaptor.forClass(CustomerBusinessRecord.class);
        verify(recordMapper).insert(recordCaptor.capture());
        assertEquals("2026 年服务合同", recordCaptor.getValue().getRecordName());
        assertEquals(1200000L, recordCaptor.getValue().getAmountCent());
        assertEquals("active", recordCaptor.getValue().getRecordStatus());
    }

    /**
     * 验证关联商机必须属于当前客户，避免合同记录挂到同租户其他客户商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectOpportunityOutsideCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CustomerBusinessRecordMapper recordMapper = mock(CustomerBusinessRecordMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "合同客户", 20L, null, "陈总"));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantCustomerBusinessRecordService service = new TenantCustomerBusinessRecordService(
                provider(customerMapper), provider(opportunityMapper), provider(recordMapper));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createBusinessRecord(88L, 10L, "admin", 501L, map(
                        "recordName", "跨客户合同",
                        "recordStatus", "draft",
                        "opportunityId", 902L
                )));

        assertEquals("关联商机不存在或不属于当前客户", exception.getMessage());
    }

    /**
     * 验证查询业务记录只返回当前租户当前客户的数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListBusinessRecordsWithinTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerBusinessRecordMapper recordMapper = mock(CustomerBusinessRecordMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "合同客户", 20L, null, "陈总"));
        when(recordMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new CustomerBusinessRecord(701L, 88L, 501L, 901L, "年度合同", 1200000L,
                        "active", LocalDate.of(2026, 6, 1), LocalDate.of(2027, 5, 31), 10L)
        ));
        TenantCustomerBusinessRecordService service = new TenantCustomerBusinessRecordService(
                provider(customerMapper), missingProvider(), provider(recordMapper));

        Map<String, Object> row = service.businessRecords(88L, 10L, "admin", 501L).get(0);

        assertEquals(701L, row.get("id"));
        assertEquals("年度合同", row.get("recordName"));
        assertTrue(row.containsKey("amountCent"));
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
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
